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
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.chessvoice.app.core.resources.AppResourceManager
import com.chessvoice.app.core.resources.ManagedSubsystemController
import com.chessvoice.app.core.resources.ManagedSubsystemId
import com.chessvoice.app.core.resources.ResourceLifecycleState
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.voice.HalfDuplexVoiceCoordinator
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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener as VoskRecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

enum class AsrBackendStatus(val displayLabel: String) {
    INITIALIZING("Preparando voz sin conexión…"),
    VOSK_OFFLINE("Vosk sin conexión (español)"),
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
    val availableSpanishVoices: List<String> = emptyList(),
    val micPermissionGranted: Boolean = false
)

/**
 * Puente completo de voz en español para Android:
 * - Prioriza Vosk 100 % offline con gramática dinámica de jugadas legales.
 * - Respaldo automático con Android SpeechRecognizer (preferencia offline).
 * - Síntesis de voz (TTS) en español con velocidad/tono/voz configurables.
 * - Coordinación Half-Duplex anti-eco mediante HalfDuplexVoiceCoordinator.
 */
class AndroidVoiceBridge(
    context: Context,
    private val resourceManager: AppResourceManager? = null,
    private val onUtteranceRecognized: (String) -> Unit
) : ManagedSubsystemController {

    override val id: ManagedSubsystemId = ManagedSubsystemId.VOSK_ASR
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }

    private val coordinator = HalfDuplexVoiceCoordinator(echoGuardMs = 380L)

    private val _state = MutableStateFlow(
        VoiceBridgeState(
            micPermissionGranted = hasRecordAudioPermission()
        )
    )
    val state: StateFlow<VoiceBridgeState> = _state.asStateFlow()

    private var voskModel: Model? = null
    private var voskSpeechService: SpeechService? = null
    private var androidRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

    private var currentGrammarJson: String? = null
    private var currentUserTurnActive: Boolean = false
    private var ttsEnabled: Boolean = true
    private var ttsRate: Float = 1.0f
    private var ttsPitch: Float = 1.0f
    private var preferredVoiceName: String? = null
    private var echoGuardJob: Job? = null
    private var voskInitJob: Job? = null
    private var lastFinalText: String = ""
    private var lastFinalTimestampMs: Long = 0L
    private var isDestroyed = false

    init {
        resourceManager?.registerSubsystem(this)
        coordinator.setInputMode(VoiceInputMode.MANUAL_PUSH_TO_TALK)
        initTts()
        // Diferir ligeramente la carga de Vosk (250 ms) para no competir con el primer frame de la UI
        initVoskOfflineAsync(initialDelayMs = 250L)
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

    /**
     * Libera el modelo nativo Vosk (~100 MiB) únicamente ante presión crítica de memoria
     * cuando no se está usando escucha activa; se recarga transparentemente al volver a voz.
     */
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
        ttsRate = speechRate.coerceIn(0.6f, 1.6f)
        ttsPitch = pitch.coerceIn(0.75f, 1.3f)
        preferredVoiceName = voiceName
        tts?.let { engine ->
            engine.setSpeechRate(ttsRate)
            engine.setPitch(ttsPitch)
            applyPreferredSpanishVoice(engine)
        }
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

    fun updatePositionContext(board: ChessBoard, isUserTurn: Boolean) {
        currentUserTurnActive = isUserTurn
        currentGrammarJson = SpanishChessGrammar.buildVoskGrammarJson(board)
        coordinator.updateTurnState(isUserTurn)
        _state.value = _state.value.copy(pipelineState = coordinator.state)

        if (!isUserTurn) {
            stopListeningInternal()
        } else if (coordinator.inputMode == VoiceInputMode.AUTO_ON_USER_TURN) {
            // Reinicia el reconocedor Vosk con la nueva gramática legal del turno actual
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
            // Si está hablando TTS, interrumpimos TTS de forma limpia y abrimos escucha tras una breve guarda anti-eco
            if (coordinator.state == VoicePipelineState.SPEAKING_TTS) {
                tts?.stop()
                echoGuardJob?.cancel()
                coordinator.onManualInterruptTts(shortEchoGuardMs = 180L)
                _state.value = _state.value.copy(
                    pipelineState = coordinator.state,
                    partialTranscript = ""
                )
                echoGuardJob = scope.launch {
                    delay(190L)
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

    fun speak(text: String, forceEvenIfDisabled: Boolean = false) {
        if (text.isBlank()) return
        if (!ttsEnabled && !forceEvenIfDisabled) return
        val engine = tts ?: return
        if (!_state.value.ttsReady) return

        stopListeningInternal()
        echoGuardJob?.cancel()
        coordinator.onTtsSpeechStarted()
        _state.value = _state.value.copy(pipelineState = coordinator.state)

        val utteranceId = "cv_${UUID.randomUUID()}"
        val params = Bundle()
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    fun destroy() {
        isDestroyed = true
        echoGuardJob?.cancel()
        stopListeningInternal()
        runCatching { androidRecognizer?.destroy() }
        androidRecognizer = null
        runCatching { voskModel?.close() }
        voskModel = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        scope.cancel()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            if (isDestroyed) return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val esEs = Locale.forLanguageTag("es-ES")
                val es = Locale.forLanguageTag("es")
                val res = engine.setLanguage(esEs)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(es)
                }
                engine.setSpeechRate(ttsRate)
                engine.setPitch(ttsPitch)

                val allSpanishVoices = runCatching {
                    engine.voices
                        ?.filter { it.locale?.language?.equals("es", ignoreCase = true) == true }
                        ?.sortedWith(compareBy<android.speech.tts.Voice> { it.isNetworkConnectionRequired }.thenBy { it.name })
                        .orEmpty()
                }.getOrDefault(emptyList())

                val offlineVoice = allSpanishVoices.firstOrNull { !it.isNetworkConnectionRequired }
                if (preferredVoiceName == null && offlineVoice != null) {
                    runCatching { engine.voice = offlineVoice }
                }
                val spanishVoices = allSpanishVoices.map { it.name }

                applyPreferredSpanishVoice(engine)

                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            if (isDestroyed) return@post
                            coordinator.onTtsSpeechStarted()
                            stopListeningInternal()
                            _state.value = _state.value.copy(pipelineState = coordinator.state)
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        onTtsFinishedInternal()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        onTtsFinishedInternal()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        onTtsFinishedInternal()
                    }
                })

                mainHandler.post {
                    resourceManager?.reportState(ManagedSubsystemId.ANDROID_TTS, ResourceLifecycleState.READY_IDLE)
                    _state.value = _state.value.copy(
                        ttsReady = true,
                        ttsOfflineAvailable = offlineVoice != null,
                        availableSpanishVoices = spanishVoices
                    )
                }
            } else {
                mainHandler.post {
                    _state.value = _state.value.copy(ttsReady = false)
                }
            }
        }
    }

    private fun applyPreferredSpanishVoice(engine: TextToSpeech) {
        val target = preferredVoiceName ?: return
        runCatching {
            val match = engine.voices?.firstOrNull { it.name == target }
            if (match != null) {
                engine.voice = match
            }
        }
    }

    private fun onTtsFinishedInternal() {
        mainHandler.post {
            if (isDestroyed) return@post
            coordinator.onTtsSpeechFinished()
            _state.value = _state.value.copy(pipelineState = coordinator.state)
            echoGuardJob?.cancel()
            echoGuardJob = scope.launch {
                val delayMs = coordinator.remainingEchoGuardDelayMs().coerceAtLeast(120L)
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
                    statusDetail = "Reconocimiento de voz 100 % sin conexión listo."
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
                    handleFinalVoskHypothesis(extractJsonField(hypothesis, "text"))
                }

                override fun onFinalResult(hypothesis: String?) {
                    handleFinalVoskHypothesis(extractJsonField(hypothesis, "text"))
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

    private fun handleFinalVoskHypothesis(text: String) {
        val cleaned = text.trim()
        if (cleaned.isBlank() || cleaned == "[unk]") return
        mainHandler.post {
            if (isDestroyed) return@post
            if (!coordinator.shouldAcceptAsrHypothesis()) return@post
            val now = System.currentTimeMillis()
            // Evitar reconocimientos duplicados accidentales en < 1.5 s
            if (cleaned.equals(lastFinalText, ignoreCase = true) && (now - lastFinalTimestampMs) < 1500L) {
                return@post
            }
            lastFinalText = cleaned
            lastFinalTimestampMs = now
            _state.value = _state.value.copy(
                partialTranscript = "",
                lastFinalTranscript = cleaned
            )
            if (coordinator.inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK) {
                coordinator.onManualListenStopped()
                stopListeningInternal()
                _state.value = _state.value.copy(pipelineState = coordinator.state)
            }
            onUtteranceRecognized(cleaned)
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
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty().trim()
                        if (coordinator.inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK) {
                            coordinator.onManualListenStopped()
                            _state.value = _state.value.copy(pipelineState = coordinator.state)
                        }
                        if (text.isNotBlank() && coordinator.shouldAcceptAsrHypothesis()) {
                            _state.value = _state.value.copy(
                                partialTranscript = "",
                                lastFinalTranscript = text
                            )
                            onUtteranceRecognized(text)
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
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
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

    private fun extractJsonField(raw: String?, field: String): String {
        if (raw.isNullOrBlank()) return ""
        return runCatching {
            json.parseToJsonElement(raw).jsonObject[field]?.jsonPrimitive?.content.orEmpty()
        }.getOrDefault("")
    }
}
