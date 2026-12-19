package com.chessvoice.app.core.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener as AndroidRecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.chessvoice.app.core.resources.AppResourceManager
import com.chessvoice.app.core.resources.ManagedSubsystemController
import com.chessvoice.app.core.resources.ManagedSubsystemId
import com.chessvoice.app.core.resources.ResourceLifecycleState
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.voice.AsrHypothesis
import com.chessvoice.core.voice.HalfDuplexVoiceCoordinator
import com.chessvoice.core.voice.ReinaVoiceReadinessSpec
import com.chessvoice.core.voice.SpanishChessGrammar
import com.chessvoice.core.voice.VoiceInputMode
import com.chessvoice.core.voice.VoicePipelineState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener as VoskRecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.FileOutputStream

enum class AsrBackendStatus(val displayLabel: String) {
    INITIALIZING("Preparando voz sin conexión…"),
    VOSK_OFFLINE("Vosk sin conexión (gramática dinámica ES)"),
    ANDROID_FALLBACK("Reconocimiento del sistema (respaldo)"),
    UNAVAILABLE("Voz no disponible (usa el tablero táctil)")
}

data class VoiceBridgeState(
    val asrStatus: AsrBackendStatus = AsrBackendStatus.INITIALIZING,
    val statusDetail: String = "Cargando modelo de voz offline en español…",
    val pipelineState: VoicePipelineState = VoicePipelineState.IDLE,
    val inputMode: VoiceInputMode = VoiceInputMode.MANUAL_PUSH_TO_TALK,
    val partialTranscript: String = "",
    val lastFinalTranscript: String = "",
    val ttsReady: Boolean = false,
    val ttsOfflineAvailable: Boolean = false,
    val ttsBackendLabel: String = "TTS local Android · Reina lista",
    val availableSpanishVoices: List<String> = emptyList(),
    val micPermissionGranted: Boolean = false,
    val selfEchoBlockedCount: Int = 0
)

/**
 * Puente avanzado de voz en español para Android (AUT-CHESSVOICE-12):
 * - Prioriza Vosk 100 % offline con gramática legal dinámica por posición y `setMaxAlternatives(5)` N-best.
 * - Respaldo automático con Android SpeechRecognizer (N-best + prioridad offline).
 * - Síntesis desacoplada mediante [ReinaReadyVoiceSynthesizer] (Android TTS activo con prioridad es-419,
 *   listo para Supertonic 3 / Sarah «Reina» opcional, con cola `QUEUE_ADD` para confirmación dual).
 * - Doble protección anti-autoeco: máquina de estados Half-Duplex (`450 ms` cooldown) + filtro textual
 *   acústico (`isAcousticSelfEcho`) para evitar que el micrófono interprete la propia voz de la app.
 */
class AndroidVoiceBridge(
    context: Context,
    private val resourceManager: AppResourceManager? = null,
    private val onHypothesesRecognized: (List<AsrHypothesis>) -> Unit
) : ManagedSubsystemController {

    override val id: ManagedSubsystemId = ManagedSubsystemId.VOSK_ASR
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }

    private val coordinator = HalfDuplexVoiceCoordinator(echoGuardMs = 450L)

    private val _state = MutableStateFlow(
        VoiceBridgeState(
            micPermissionGranted = hasRecordAudioPermission()
        )
    )
    val state: StateFlow<VoiceBridgeState> = _state.asStateFlow()

    private var voskModel: Model? = null
    private var voskSpeechService: SpeechService? = null
    private var androidRecognizer: SpeechRecognizer? = null

    val synthesizer: ReinaReadyVoiceSynthesizer

    private var currentGrammarJson: String? = null
    private var currentUserTurnActive: Boolean = false
    private var ttsEnabled: Boolean = true
    private var echoGuardJob: Job? = null
    private var voskInitJob: Job? = null
    private var lastFinalText: String = ""
    private var lastFinalTimestampMs: Long = 0L
    private var isDestroyed = false

    init {
        resourceManager?.registerSubsystem(this)
        coordinator.setInputMode(VoiceInputMode.MANUAL_PUSH_TO_TALK)
        val androidTts = AndroidSystemTtsSynthesizer(appContext) { ready, offline, voices ->
            if (isDestroyed) return@AndroidSystemTtsSynthesizer
            if (ready) {
                resourceManager?.reportState(ManagedSubsystemId.ANDROID_TTS, ResourceLifecycleState.READY_IDLE)
            }
            _state.value = _state.value.copy(
                ttsReady = ready,
                ttsOfflineAvailable = offline,
                ttsBackendLabel = synthesizer.displayName,
                availableSpanishVoices = voices
            )
        }
        synthesizer = ReinaReadyVoiceSynthesizer(fallbackSynthesizer = androidTts)
        initVoskOfflineAsync(initialDelayMs = 1200L)
    }

    override fun cancelActiveWork() {
        stopListening()
    }

    override fun releaseResources() {
        releaseModelUnderMemoryPressure()
    }

    fun ensureVoskReadyIfNeeded() {
        if (isDestroyed) return
        if (voskModel == null && voskInitJob?.isActive != true &&
            _state.value.asrStatus != AsrBackendStatus.UNAVAILABLE
        ) {
            initVoskOfflineAsync(initialDelayMs = 0L)
        }
    }

    fun releaseModelUnderMemoryPressure() {
        mainHandler.post {
            if (isDestroyed) return@post
            stopListeningInternal()
            voskInitJob?.cancel()
            voskInitJob = null
            val m = voskModel
            voskModel = null
            if (m != null) {
                runCatching { m.close() }
                resourceManager?.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.SUSPENDED)
            }
        }
    }

    fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun refreshPermissionState() {
        val granted = hasRecordAudioPermission()
        _state.value = _state.value.copy(micPermissionGranted = granted)
        if (!granted) {
            stopListeningInternal()
        } else if (coordinator.inputMode == VoiceInputMode.AUTO_ON_USER_TURN && currentUserTurnActive) {
            syncListeningWithCoordinator()
        }
    }

    fun configureTts(
        enabled: Boolean,
        speechRate: Float,
        pitch: Float,
        voiceName: String?
    ) {
        ttsEnabled = enabled
        synthesizer.configure(
            speechRate = speechRate,
            pitch = pitch,
            preferredVoiceName = voiceName,
            preferredLocaleTag = ReinaVoiceReadinessSpec.PREFERRED_LOCALE_TAG
        )
    }

    fun setInputMode(mode: VoiceInputMode) {
        coordinator.setInputMode(mode)
        _state.value = _state.value.copy(
            inputMode = mode,
            pipelineState = coordinator.state
        )
        if (mode == VoiceInputMode.MANUAL_PUSH_TO_TALK) {
            stopListeningInternal()
        } else {
            syncListeningWithCoordinator()
        }
    }

    fun updatePositionContext(
        board: ChessBoard,
        isUserTurn: Boolean,
        includeConfirmationPhrases: Boolean = false
    ) {
        currentUserTurnActive = isUserTurn
        currentGrammarJson = SpanishChessGrammar.buildVoskGrammarJson(
            board = board,
            includeConfirmationPhrases = includeConfirmationPhrases
        )
        coordinator.updateTurnState(isUserTurn)
        _state.value = _state.value.copy(pipelineState = coordinator.state)

        if (!isUserTurn) {
            stopListeningInternal()
        } else if (coordinator.inputMode == VoiceInputMode.AUTO_ON_USER_TURN) {
            restartVoskIfActiveOrSync()
        }
    }

    fun updateConfirmationOnlyContext(active: Boolean) {
        if (!active) return
        currentUserTurnActive = true
        currentGrammarJson = SpanishChessGrammar.buildConfirmationGrammarJson()
        coordinator.updateTurnState(true)
        _state.value = _state.value.copy(pipelineState = coordinator.state)
        if (coordinator.inputMode == VoiceInputMode.AUTO_ON_USER_TURN) {
            restartVoskIfActiveOrSync()
        }
    }

    fun toggleManualListen(): Boolean {
        ensureVoskReadyIfNeeded()
        refreshPermissionState()
        if (!_state.value.micPermissionGranted) {
            _state.value = _state.value.copy(
                statusDetail = "Permiso de micrófono no concedido. Puedes seguir jugando en el tablero táctil."
            )
            return false
        }
        if (_state.value.asrStatus == AsrBackendStatus.UNAVAILABLE) {
            _state.value = _state.value.copy(
                statusDetail = "Reconocimiento de voz no disponible en este dispositivo. Usa el tablero táctil."
            )
            return false
        }

        if (coordinator.state == VoicePipelineState.LISTENING_USER &&
            coordinator.inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK
        ) {
            coordinator.onManualListenStopped()
            stopListeningInternal()
            _state.value = _state.value.copy(
                pipelineState = coordinator.state,
                partialTranscript = ""
            )
            return false
        }

        val allowed = coordinator.onManualListenRequested()
        if (!allowed) {
            if (coordinator.state == VoicePipelineState.SPEAKING_TTS) {
                synthesizer.stop()
                echoGuardJob?.cancel()
                coordinator.onManualInterruptTts(shortEchoGuardMs = 200L)
                _state.value = _state.value.copy(
                    pipelineState = coordinator.state,
                    partialTranscript = ""
                )
                echoGuardJob = scope.launch {
                    delay(210L)
                    if (isDestroyed) return@launch
                    if (coordinator.onManualListenRequested()) {
                        _state.value = _state.value.copy(pipelineState = coordinator.state)
                        startListeningInternal()
                    }
                }
                return true
            }
            return false
        }
        _state.value = _state.value.copy(
            pipelineState = coordinator.state,
            partialTranscript = ""
        )
        startListeningInternal()
        return true
    }

    fun stopListening() {
        coordinator.onManualListenStopped()
        stopListeningInternal()
        _state.value = _state.value.copy(
            pipelineState = coordinator.state,
            partialTranscript = ""
        )
    }

    /**
     * Emite una locución suspendiendo el micrófono durante toda su duración más cooldown anti-eco.
     * Si `queueAdd = true`, encadena la frase tras la anterior sin cortarla (p. ej. confirmación
     * de jugada del usuario seguida inmediatamente por la respuesta del rival).
     */
    fun speak(
        text: String,
        forceEvenIfDisabled: Boolean = false,
        queueAdd: Boolean = false
    ) {
        if (text.isBlank()) return
        if (!ttsEnabled && !forceEvenIfDisabled) return
        if (!synthesizer.isReady) return

        stopListeningInternal()
        echoGuardJob?.cancel()
        coordinator.onTtsSpeechStarted(spokenText = text, queuedAdditional = queueAdd)
        _state.value = _state.value.copy(pipelineState = coordinator.state)

        val accepted = synthesizer.speak(
            text = text,
            flushQueue = !queueAdd,
            onUtteranceStarted = {
                if (isDestroyed) return@speak
                stopListeningInternal()
                _state.value = _state.value.copy(pipelineState = coordinator.state)
            },
            onUtteranceFinished = {
                onTtsFinishedInternal()
            }
        )
        if (!accepted) {
            onTtsFinishedInternal()
        }
    }

    fun destroy() {
        isDestroyed = true
        echoGuardJob?.cancel()
        stopListeningInternal()
        runCatching { androidRecognizer?.destroy() }
        androidRecognizer = null
        runCatching { voskModel?.close() }
        voskModel = null
        runCatching { synthesizer.shutdown() }
        scope.cancel()
    }

    private fun onTtsFinishedInternal() {
        mainHandler.post {
            if (isDestroyed) return@post
            coordinator.onTtsSpeechFinished()
            _state.value = _state.value.copy(pipelineState = coordinator.state)
            if (coordinator.state == VoicePipelineState.SPEAKING_TTS) {
                // Todavía quedan frases encadenadas en la cola TTS (confirmación dual)
                return@post
            }
            echoGuardJob?.cancel()
            echoGuardJob = scope.launch {
                val delayMs = coordinator.remainingEchoGuardDelayMs().coerceAtLeast(150L)
                delay(delayMs)
                if (isDestroyed) return@launch
                coordinator.onEchoGuardTimerElapsed()
                _state.value = _state.value.copy(pipelineState = coordinator.state)
                syncListeningWithCoordinator()
            }
        }
    }

    private fun initVoskOfflineAsync(initialDelayMs: Long = 0L) {
        voskInitJob?.cancel()
        voskInitJob = scope.launch {
            if (initialDelayMs > 0L) delay(initialDelayMs)
            if (isDestroyed) return@launch
            resourceManager?.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.LOADING)
            val loadedModel = withContext(Dispatchers.IO) {
                runCatching {
                    val targetDir = ensureVoskModelExtracted()
                    Model(targetDir.absolutePath)
                }.getOrNull()
            }
            if (isDestroyed) {
                runCatching { loadedModel?.close() }
                return@launch
            }
            if (loadedModel != null) {
                voskModel = loadedModel
                resourceManager?.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.READY_IDLE)
                _state.value = _state.value.copy(
                    asrStatus = AsrBackendStatus.VOSK_OFFLINE,
                    statusDetail = "Reconocimiento de voz 100 % sin conexión listo (gramática dinámica + N-best)."
                )
                syncListeningWithCoordinator()
            } else if (SpeechRecognizer.isRecognitionAvailable(appContext)) {
                resourceManager?.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.READY_IDLE)
                _state.value = _state.value.copy(
                    asrStatus = AsrBackendStatus.ANDROID_FALLBACK,
                    statusDetail = "Modelo offline no cargado; usando reconocimiento del sistema con prioridad sin conexión."
                )
                syncListeningWithCoordinator()
            } else {
                resourceManager?.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.OFF)
                _state.value = _state.value.copy(
                    asrStatus = AsrBackendStatus.UNAVAILABLE,
                    statusDetail = "Reconocimiento sin conexión no disponible en este dispositivo. Usa el tablero táctil."
                )
            }
        }
    }

    private fun ensureVoskModelExtracted(): File {
        val assetRoot = "vosk-model-small-es"
        val outDir = File(appContext.filesDir, assetRoot)
        val expectedUuid = appContext.assets.open("$assetRoot/uuid").bufferedReader().use { it.readText().trim() }
        val existingUuidFile = File(outDir, "uuid")
        if (existingUuidFile.exists() && existingUuidFile.readText().trim() == expectedUuid) {
            return outDir
        }
        if (outDir.exists()) outDir.deleteRecursively()
        copyAssetFolder(assetRoot, outDir)
        return outDir
    }

    private fun copyAssetFolder(assetPath: String, destDir: File) {
        val entries = appContext.assets.list(assetPath).orEmpty()
        if (entries.isEmpty()) {
            destDir.parentFile?.mkdirs()
            appContext.assets.open(assetPath).use { input ->
                FileOutputStream(destDir).use { output ->
                    input.copyTo(output)
                }
            }
        } else {
            destDir.mkdirs()
            for (child in entries) {
                copyAssetFolder("$assetPath/$child", File(destDir, child))
            }
        }
    }

    private fun restartVoskIfActiveOrSync() {
        if (coordinator.state == VoicePipelineState.LISTENING_USER &&
            _state.value.asrStatus == AsrBackendStatus.VOSK_OFFLINE
        ) {
            stopListeningInternal()
            startListeningInternal()
        } else {
            syncListeningWithCoordinator()
        }
    }

    private fun syncListeningWithCoordinator() {
        if (isDestroyed) return
        if (!_state.value.micPermissionGranted) return
        if (coordinator.state == VoicePipelineState.LISTENING_USER) {
            startListeningInternal()
        } else {
            stopListeningInternal()
        }
    }

    private fun startListeningInternal() {
        if (isDestroyed || !_state.value.micPermissionGranted) return
        when (_state.value.asrStatus) {
            AsrBackendStatus.VOSK_OFFLINE -> startVoskListening()
            AsrBackendStatus.ANDROID_FALLBACK -> startAndroidFallbackListening()
            else -> Unit
        }
    }

    private fun startVoskListening() {
        val model = voskModel ?: return
        stopListeningInternal()
        runCatching {
            val grammar = currentGrammarJson
            val recognizer = if (!grammar.isNullOrBlank()) {
                Recognizer(model, 16000.0f, grammar)
            } else {
                Recognizer(model, 16000.0f)
            }
            // AUT-CHESSVOICE-12: habilitar lista N-best de 5 alternativas con confianza
            runCatching { recognizer.setMaxAlternatives(5) }

            val service = SpeechService(recognizer, 16000.0f)
            voskSpeechService = service
            service.startListening(object : VoskRecognitionListener {
                override fun onPartialResult(hypothesis: String?) {
                    val partial = extractJsonField(hypothesis, "partial")
                    if (partial.isNotBlank() && partial != "[unk]") {
                        mainHandler.post {
                            if (!isDestroyed && coordinator.shouldAcceptAsrHypothesis()) {
                                _state.value = _state.value.copy(partialTranscript = partial)
                            }
                        }
                    }
                }

                override fun onResult(hypothesis: String?) {
                    handleFinalHypotheses(parseVoskHypotheses(hypothesis))
                }

                override fun onFinalResult(hypothesis: String?) {
                    handleFinalHypotheses(parseVoskHypotheses(hypothesis))
                }

                override fun onError(exception: Exception?) {
                    mainHandler.post {
                        if (isDestroyed) return@post
                        _state.value = _state.value.copy(
                            statusDetail = "Error de micrófono: ${exception?.message ?: "reintenta"}",
                            partialTranscript = ""
                        )
                        if (coordinator.inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK) {
                            coordinator.onManualListenStopped()
                            stopListeningInternal()
                            _state.value = _state.value.copy(pipelineState = coordinator.state)
                        }
                    }
                }

                override fun onTimeout() {
                    mainHandler.post {
                        if (isDestroyed) return@post
                        if (coordinator.inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK) {
                            coordinator.onManualListenStopped()
                            stopListeningInternal()
                            _state.value = _state.value.copy(pipelineState = coordinator.state)
                        }
                    }
                }
            })
        }.onFailure { err ->
            _state.value = _state.value.copy(
                statusDetail = "No se pudo iniciar el micrófono offline: ${err.message}"
            )
            stopListeningInternal()
        }
    }

    private fun handleFinalHypotheses(hypotheses: List<AsrHypothesis>) {
        val valid = hypotheses.filter { it.text.isNotBlank() && it.text != "[unk]" }
        if (valid.isEmpty()) return
        val topText = valid.first().text.trim()
        mainHandler.post {
            if (isDestroyed) return@post
            if (!coordinator.shouldAcceptAsrHypothesis()) return@post
            // Segunda barrera anti-autoeco: descartar si coincide con la voz recién emitida por la app
            if (coordinator.isAcousticSelfEcho(topText)) {
                _state.value = _state.value.copy(
                    partialTranscript = "",
                    selfEchoBlockedCount = coordinator.selfEchoBlockedCount
                )
                return@post
            }
            val now = System.currentTimeMillis()
            if (topText.equals(lastFinalText, ignoreCase = true) && (now - lastFinalTimestampMs) < 1500L) {
                return@post
            }
            lastFinalText = topText
            lastFinalTimestampMs = now
            _state.value = _state.value.copy(
                partialTranscript = "",
                lastFinalTranscript = topText
            )
            if (coordinator.inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK) {
                coordinator.onManualListenStopped()
                stopListeningInternal()
                _state.value = _state.value.copy(pipelineState = coordinator.state)
            }
            onHypothesesRecognized(valid)
        }
    }

    private fun startAndroidFallbackListening() {
        mainHandler.post {
            if (isDestroyed) return@post
            stopListeningInternal()
            runCatching {
                val sr = androidRecognizer ?: SpeechRecognizer.createSpeechRecognizer(appContext).also {
                    androidRecognizer = it
                }
                sr.setRecognitionListener(object : AndroidRecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit

                    override fun onPartialResults(partialResults: Bundle?) {
                        val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty()
                        if (text.isNotBlank() && coordinator.shouldAcceptAsrHypothesis()) {
                            _state.value = _state.value.copy(partialTranscript = text)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                        val hyps = list.mapIndexedNotNull { idx, raw ->
                            val clean = raw.trim()
                            if (clean.isBlank()) null
                            else {
                                val conf = scores?.getOrNull(idx)?.takeIf { it >= 0f } ?: (1.0f - idx * 0.12f).coerceAtLeast(0.1f)
                                AsrHypothesis(clean, conf)
                            }
                        }
                        if (coordinator.inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK) {
                            coordinator.onManualListenStopped()
                            _state.value = _state.value.copy(pipelineState = coordinator.state)
                        }
                        if (hyps.isNotEmpty() && coordinator.shouldAcceptAsrHypothesis() &&
                            !coordinator.isAcousticSelfEcho(hyps.first().text)
                        ) {
                            _state.value = _state.value.copy(
                                partialTranscript = "",
                                lastFinalTranscript = hyps.first().text
                            )
                            onHypothesesRecognized(hyps)
                        } else if (coordinator.inputMode == VoiceInputMode.AUTO_ON_USER_TURN &&
                            coordinator.state == VoicePipelineState.LISTENING_USER
                        ) {
                            scope.launch {
                                delay(300L)
                                syncListeningWithCoordinator()
                            }
                        }
                    }

                    override fun onError(error: Int) {
                        _state.value = _state.value.copy(partialTranscript = "")
                        if (coordinator.inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK) {
                            coordinator.onManualListenStopped()
                            _state.value = _state.value.copy(pipelineState = coordinator.state)
                        } else if (coordinator.state == VoicePipelineState.LISTENING_USER) {
                            scope.launch {
                                delay(600L)
                                syncListeningWithCoordinator()
                            }
                        }
                    }
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-419")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
                sr.startListening(intent)
            }
        }
    }

    private fun stopListeningInternal() {
        runCatching {
            voskSpeechService?.stop()
            voskSpeechService?.shutdown()
        }
        voskSpeechService = null
        mainHandler.post {
            runCatching { androidRecognizer?.cancel() }
        }
    }

    /**
     * Extrae hipótesis N-best de Vosk (`alternatives: [{confidence, text}]`) o fallback a `text`.
     * Normaliza las puntuaciones log/lineales de Vosk a un rango relativo [0..1] para comparar empates.
     */
    private fun parseVoskHypotheses(raw: String?): List<AsrHypothesis> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = json.parseToJsonElement(raw).jsonObject
            val alts = root["alternatives"]?.jsonArray
            if (alts != null && alts.isNotEmpty()) {
                val parsed = alts.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val text = obj["text"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val conf = obj["confidence"]?.jsonPrimitive?.floatOrNull ?: 0f
                    if (text.isBlank()) null else text to conf
                }
                if (parsed.isEmpty()) return emptyList()
                val maxConf = parsed.maxOf { it.second }
                val minConf = parsed.minOf { it.second }
                val span = (maxConf - minConf).takeIf { it > 1e-4f } ?: 1f
                parsed.mapIndexed { idx, (t, rawC) ->
                    val norm = if (rawC in 0f..1f && maxConf <= 1f) {
                        rawC
                    } else {
                        // Vosk suele devolver log-likelihoods o escalas > 1; normalizamos relativo a top-1
                        (1.0f - ((maxConf - rawC) / span) * 0.55f - idx * 0.04f).coerceIn(0.1f, 1.0f)
                    }
                    AsrHypothesis(t, norm)
                }
            } else {
                val text = root["text"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (text.isBlank()) emptyList() else listOf(AsrHypothesis(text, 1.0f))
            }
        }.getOrDefault(emptyList())
    }

    private fun extractJsonField(raw: String?, field: String): String {
        if (raw.isNullOrBlank()) return ""
        return runCatching {
            json.parseToJsonElement(raw).jsonObject[field]?.jsonPrimitive?.content.orEmpty()
        }.getOrDefault("")
    }
}
