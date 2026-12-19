package com.chessvoice.app.core.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
import com.chessvoice.core.voice.AudioPipelineDiagnostics
import com.chessvoice.core.voice.HalfDuplexVoiceCoordinator
import com.chessvoice.core.voice.ReinaVoiceReadinessSpec
import com.chessvoice.core.voice.SpanishChessGrammar
import com.chessvoice.core.voice.VoiceInputMode
import com.chessvoice.core.voice.VoicePipelineState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.exp

enum class AsrBackendStatus(val displayLabel: String) {
    STANDBY_OFFLINE("Chess Voice ES · Bajo demanda"),
    INITIALIZING("Preparando voz sin conexión…"),
    VOSK_OFFLINE("Vosk sin conexión (gramática ES optimizada)"),
    ANDROID_FALLBACK("Reconocimiento local del sistema (respaldo)"),
    UNAVAILABLE("Voz no disponible (usa el tablero táctil)")
}

data class VoiceBridgeState(
    val asrStatus: AsrBackendStatus = AsrBackendStatus.STANDBY_OFFLINE,
    val statusDetail: String = "Voz sin conexión lista bajo demanda (0 MB en reposo).",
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
 * Puente de voz offline optimizado para baja latencia, bajo calor y gama baja primero (AUT-CHESSVOICE-12C):
 * - Carga 100 % BAJO DEMANDA: no carga Vosk ni vincula TTS al abrir la pantalla de Inicio (0 MB / 0 % CPU).
 * - Compila el FST compacto universal de 64 casillas UNA SOLA VEZ por sesión y reutiliza el `Recognizer`
 *   con `reset()` (< 1 ms) fuera del hilo principal (`voiceIoDispatcher`), evitando bloqueos de UI.
 * - Aísla `audioDiagnostics` en su propio `StateFlow` (y solo lo emite en la pantalla de calibración),
 *   eliminando por completo las recomposiciones de Compose a 7 Hz durante las partidas.
 * - Expone `VoicePipelineState.PREPARING_MIC` hasta que `AudioRecord.startRecording()` está realmente activo,
 *   para que el usuario sepa exactamente cuándo empezar a hablar.
 * - Mantiene rechazo estricto de jugadas ilegales, 0 sustituciones silenciosas y protección Half-Duplex anti-eco.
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
    @OptIn(ExperimentalCoroutinesApi::class)
    private val voiceIoDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val json = Json { ignoreUnknownKeys = true }

    private val coordinator = HalfDuplexVoiceCoordinator(echoGuardMs = 280L)
    private val hasBundledVoskAsset: Boolean = runCatching {
        appContext.assets.open("vosk-model-small-es/uuid").close()
        true
    }.getOrDefault(false)

    private val _state = MutableStateFlow(
        VoiceBridgeState(
            asrStatus = if (hasBundledVoskAsset) AsrBackendStatus.STANDBY_OFFLINE else AsrBackendStatus.INITIALIZING,
            statusDetail = if (hasBundledVoskAsset) {
                "Voz offline lista bajo demanda (se carga solo al usar voz)."
            } else {
                "Verificando reconocimiento de voz del dispositivo…"
            },
            micPermissionGranted = hasRecordAudioPermission()
        )
    )
    val state: StateFlow<VoiceBridgeState> = _state.asStateFlow()

    /**
     * Telemetría acústica aislada del estado principal de voz para evitar recomposiciones globales.
     * Solo se actualiza cuando la pantalla de calibración/diagnóstico está activa.
     */
    private val _audioDiagnostics = MutableStateFlow(AudioPipelineDiagnostics())
    val audioDiagnostics: StateFlow<AudioPipelineDiagnostics> = _audioDiagnostics.asStateFlow()

    @Volatile private var voskModel: Model? = null
    @Volatile private var cachedChessRecognizer: Recognizer? = null
    @Volatile private var cachedConfirmRecognizer: Recognizer? = null
    @Volatile private var voskAudioEngine: HighPrecisionVoskAudioEngine? = null
    private var androidRecognizer: SpeechRecognizer? = null
    private var calibrationHypothesisCallback: ((List<AsrHypothesis>, Long) -> Unit)? = null

    private val androidTts: AndroidSystemTtsSynthesizer
    val synthesizer: ReinaReadyVoiceSynthesizer

    private var useConfirmationOnlyGrammar: Boolean = false
    private var currentUserTurnActive: Boolean = false
    private var ttsEnabled: Boolean = true
    private var echoGuardJob: Job? = null
    private var voskInitJob: Job? = null
    private var lastFinalText: String = ""
    private var lastFinalTimestampMs: Long = 0L
    private var lastSpokenText: String = ""
    private var lastSpokenTimestampMs: Long = 0L
    private var consecutiveFallbackErrors: Int = 0
    private val listenGeneration = AtomicLong(0L)
    @Volatile private var isDestroyed = false

    init {
        resourceManager?.registerSubsystem(this)
        coordinator.setInputMode(VoiceInputMode.MANUAL_PUSH_TO_TALK)
        androidTts = AndroidSystemTtsSynthesizer(appContext, eagerInit = false) { ready, offline, voices ->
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
        // AUT-CHESSVOICE-12C: NO cargar Vosk ni vincular TTS al abrir Inicio. Carga estrictamente bajo demanda.
        resourceManager?.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.OFF)
    }

    override fun cancelActiveWork() {
        stopListening()
    }

    override fun releaseResources() {
        releaseModelUnderMemoryPressure()
    }

    /** Inicializa el sintetizador TTS de forma diferida solo cuando se entra a Ajustes o a una modalidad con voz. */
    fun ensureTtsReadyIfNeeded() {
        if (isDestroyed) return
        androidTts.ensureInitialized()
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
        if (isDestroyed) return
        listenGeneration.incrementAndGet()
        voskInitJob?.cancel()
        voskInitJob = null
        scope.launch(voiceIoDispatcher) {
            stopAudioEngineOnWorker()
            closeCachedRecognizersOnWorker()
            val m = voskModel
            voskModel = null
            if (m != null) {
                runCatching { m.close() }
                resourceManager?.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.SUSPENDED)
            }
            mainHandler.post {
                if (isDestroyed) return@post
                runCatching { androidRecognizer?.cancel() }
                _state.value = _state.value.copy(
                    asrStatus = if (hasBundledVoskAsset) AsrBackendStatus.STANDBY_OFFLINE else _state.value.asrStatus,
                    statusDetail = "Modelo de voz en espera (se reactiva automáticamente al usar el micrófono).",
                    pipelineState = VoicePipelineState.IDLE,
                    partialTranscript = ""
                )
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
            ensureVoskReadyIfNeeded()
            syncListeningWithCoordinator()
        }
    }

    /**
     * Actualiza el estado de turno sin recompilar ni reiniciar el FST de Vosk entre jugadas.
     * Si `willSpeakImmediately = true`, evita arrancar `AudioRecord` durante 1 ms justo antes de `speak()`.
     */
    fun updatePositionContext(
        @Suppress("UNUSED_PARAMETER") board: ChessBoard,
        isUserTurn: Boolean,
        @Suppress("UNUSED_PARAMETER") includeConfirmationPhrases: Boolean = false,
        willSpeakImmediately: Boolean = false
    ) {
        currentUserTurnActive = isUserTurn
        val grammarChanged = useConfirmationOnlyGrammar
        useConfirmationOnlyGrammar = false
        coordinator.updateTurnState(isUserTurn)

        if (!isUserTurn) {
            _state.value = _state.value.copy(pipelineState = coordinator.state, partialTranscript = "")
            stopListeningInternal()
        } else if (willSpeakImmediately) {
            // El TTS está a punto de hablar: no encender el micrófono para apagarlo inmediatamente después
            _state.value = _state.value.copy(pipelineState = VoicePipelineState.IDLE, partialTranscript = "")
        } else if (coordinator.inputMode == VoiceInputMode.AUTO_ON_USER_TURN) {
            ensureVoskReadyIfNeeded()
            if (grammarChanged || voskAudioEngine == null) {
                syncListeningWithCoordinator()
            } else {
                // El Recognizer universal sigue escuchando sin recompilar ni reiniciar AudioRecord!
                _state.value = _state.value.copy(pipelineState = coordinator.state)
            }
        } else {
            _state.value = _state.value.copy(pipelineState = coordinator.state)
        }
    }

    /**
     * Notifica al coordinador Half-Duplex que se acaba de reproducir un efecto sonoro breve del tablero
     * para descartar frames del micrófono durante ese lapso sin reiniciar Vosk ni AudioRecord.
     */
    fun notifyBoardSoundPlayed(durationMs: Long) {
        coordinator.onSoundEffectPlayed(durationMs)
    }

    /** Reinicia el filtro anti-duplicados entre turnos (útil tras confirmar o ejecutar una jugada). */
    fun clearDuplicateGuard() {
        lastFinalText = ""
        lastFinalTimestampMs = 0L
    }

    fun updateConfirmationOnlyContext(
        active: Boolean,
        willSpeakImmediately: Boolean = false,
        allowMoveCorrection: Boolean = false
    ) {
        if (!active) return
        currentUserTurnActive = true
        val desiredConfirmOnly = !allowMoveCorrection
        val changed = useConfirmationOnlyGrammar != desiredConfirmOnly
        useConfirmationOnlyGrammar = desiredConfirmOnly
        coordinator.updateTurnState(true)
        if (willSpeakImmediately) {
            _state.value = _state.value.copy(pipelineState = VoicePipelineState.IDLE)
            return
        }
        if (coordinator.inputMode == VoiceInputMode.AUTO_ON_USER_TURN) {
            ensureVoskReadyIfNeeded()
            if (changed || voskAudioEngine == null) {
                restartVoskIfActiveOrSync()
            }
        } else {
            _state.value = _state.value.copy(pipelineState = coordinator.state)
        }
    }

    /**
     * Activa escucha dedicada para una muestra corta de calibración voluntaria con telemetría en vivo.
     */
    fun startCalibrationSampleListen(onSampleResult: (List<AsrHypothesis>, Long) -> Unit): Boolean {
        refreshPermissionState()
        if (!_state.value.micPermissionGranted) return false
        if (_state.value.asrStatus == AsrBackendStatus.UNAVAILABLE) return false

        synthesizer.stop()
        echoGuardJob?.cancel()
        calibrationHypothesisCallback = onSampleResult
        currentUserTurnActive = true
        useConfirmationOnlyGrammar = false
        coordinator.onManualInterruptTts(shortEchoGuardMs = 0L)
        coordinator.onManualListenRequested()
        _state.value = _state.value.copy(
            pipelineState = VoicePipelineState.PREPARING_MIC,
            partialTranscript = ""
        )
        if (voskModel == null) {
            ensureVoskReadyIfNeeded()
        } else {
            startListeningInternal()
        }
        return true
    }

    fun stopCalibrationListen() {
        calibrationHypothesisCallback = null
        stopListening()
    }

    fun toggleManualListen(): Boolean {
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

        if ((coordinator.state == VoicePipelineState.LISTENING_USER ||
                _state.value.pipelineState == VoicePipelineState.PREPARING_MIC) &&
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
                coordinator.onManualInterruptTts(shortEchoGuardMs = 180L)
                _state.value = _state.value.copy(
                    pipelineState = VoicePipelineState.PREPARING_MIC,
                    partialTranscript = ""
                )
                echoGuardJob = scope.launch {
                    delay(190L)
                    if (isDestroyed) return@launch
                    if (coordinator.onManualListenRequested()) {
                        if (voskModel == null && hasBundledVoskAsset) {
                            ensureVoskReadyIfNeeded()
                        } else {
                            startListeningInternal()
                        }
                    }
                }
                return true
            }
            return false
        }

        _state.value = _state.value.copy(
            pipelineState = VoicePipelineState.PREPARING_MIC,
            partialTranscript = ""
        )
        if (voskModel == null && hasBundledVoskAsset) {
            ensureVoskReadyIfNeeded()
        } else {
            startListeningInternal()
        }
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

    fun speak(
        text: String,
        forceEvenIfDisabled: Boolean = false,
        queueAdd: Boolean = false
    ) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        if (!ttsEnabled && !forceEvenIfDisabled) return
        ensureTtsReadyIfNeeded()
        if (!synthesizer.isReady) return

        // Evitar anuncios duplicados consecutivos (< 800 ms) salvo petición explícita ("Repite la jugada")
        val nowMs = SystemClock.elapsedRealtime()
        if (!forceEvenIfDisabled && trimmed.equals(lastSpokenText, ignoreCase = true) && (nowMs - lastSpokenTimestampMs) < 800L) {
            return
        }
        lastSpokenText = trimmed
        lastSpokenTimestampMs = nowMs

        stopListeningInternal()
        echoGuardJob?.cancel()
        coordinator.onTtsSpeechStarted(spokenText = trimmed, queuedAdditional = queueAdd)
        _state.value = _state.value.copy(pipelineState = coordinator.state)

        val accepted = synthesizer.speak(
            text = trimmed,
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
        listenGeneration.incrementAndGet()
        echoGuardJob?.cancel()
        voskInitJob?.cancel()
        runCatching { voskAudioEngine?.stop(waitJoinMs = 180L) }
        voskAudioEngine = null
        runCatching { cachedChessRecognizer?.close() }
        cachedChessRecognizer = null
        runCatching { cachedConfirmRecognizer?.close() }
        cachedConfirmRecognizer = null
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
                return@post
            }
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
            _state.value = _state.value.copy(
                asrStatus = AsrBackendStatus.INITIALIZING,
                statusDetail = "Cargando modelo de voz offline en español…"
            )
            resourceManager?.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.LOADING)
            val loadedModel = withContext(voiceIoDispatcher) {
                runCatching {
                    val targetDir = ensureVoskModelExtracted()
                    val m = Model(targetDir.absolutePath)
                    // Precompilar el FST universal compacto UNA SOLA VEZ aquí en segundo plano (0 ms al pulsar mic)
                    val rec = Recognizer(m, 16000.0f, SpanishChessGrammar.buildCompactRuntimeChessGrammarJson())
                    runCatching { rec.setMaxAlternatives(5) }
                    cachedChessRecognizer = rec
                    m
                }.getOrNull()
            }
            if (isDestroyed) {
                withContext(voiceIoDispatcher) {
                    closeCachedRecognizersOnWorker()
                    runCatching { loadedModel?.close() }
                }
                return@launch
            }
            if (loadedModel != null) {
                voskModel = loadedModel
                consecutiveFallbackErrors = 0
                resourceManager?.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.READY_IDLE)
                _state.value = _state.value.copy(
                    asrStatus = AsrBackendStatus.VOSK_OFFLINE,
                    statusDetail = "Voz 100 % sin conexión lista (FST compacto reutilizable + N-best)."
                )
                syncListeningWithCoordinator()
            } else if (isOfflineAndroidSpeechAvailable()) {
                resourceManager?.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.READY_IDLE)
                _state.value = _state.value.copy(
                    asrStatus = AsrBackendStatus.ANDROID_FALLBACK,
                    statusDetail = "Usando reconocimiento local del sistema (respaldo sin conexión)."
                )
                syncListeningWithCoordinator()
            } else {
                resourceManager?.reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.OFF)
                _state.value = _state.value.copy(
                    asrStatus = AsrBackendStatus.UNAVAILABLE,
                    statusDetail = "Reconocimiento sin conexión no disponible. Usa el tablero táctil.",
                    pipelineState = VoicePipelineState.IDLE
                )
            }
        }
    }

    private fun isOfflineAndroidSpeechAvailable(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        } else {
            SpeechRecognizer.isRecognitionAvailable(appContext)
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
            AsrBackendStatus.VOSK_OFFLINE -> startVoskListeningAsync()
            AsrBackendStatus.STANDBY_OFFLINE, AsrBackendStatus.INITIALIZING -> {
                _state.value = _state.value.copy(pipelineState = VoicePipelineState.PREPARING_MIC)
                ensureVoskReadyIfNeeded()
            }
            AsrBackendStatus.ANDROID_FALLBACK -> startAndroidFallbackListening()
            AsrBackendStatus.UNAVAILABLE -> Unit
        }
    }

    private fun startVoskListeningAsync() {
        val model = voskModel ?: run {
            ensureVoskReadyIfNeeded()
            return
        }
        val gen = listenGeneration.incrementAndGet()
        val requestTs = SystemClock.elapsedRealtime()
        val confirmOnly = useConfirmationOnlyGrammar
        val wantDiagnostics = calibrationHypothesisCallback != null
        val budget = resourceManager?.currentBudget()
        val audioProfile = if (budget?.useLightweightAudioPipeline != false) {
            AudioCaptureProfile.LIGHTWEIGHT
        } else {
            AudioCaptureProfile.NOISE_SUPPRESSED
        }

        _state.value = _state.value.copy(
            pipelineState = VoicePipelineState.PREPARING_MIC,
            partialTranscript = ""
        )

        // Todo el ciclo de Recognizer + AudioRecord corre serializado en voiceIoDispatcher (0 ms bloqueo en UI)
        scope.launch(voiceIoDispatcher) {
            if (isDestroyed || gen != listenGeneration.get()) return@launch
            stopAudioEngineOnWorker()
            if (isDestroyed || gen != listenGeneration.get()) return@launch

            val recognizerResult = runCatching {
                getOrCreateRecognizerOnWorker(model, confirmOnly)
            }
            val recognizer = recognizerResult.getOrNull()
            if (recognizer == null || isDestroyed || gen != listenGeneration.get()) {
                val err = recognizerResult.exceptionOrNull()
                if (err != null && !isDestroyed && gen == listenGeneration.get()) {
                    mainHandler.post {
                        _state.value = _state.value.copy(
                            statusDetail = "No se pudo preparar el micrófono offline: ${err.message}",
                            pipelineState = VoicePipelineState.IDLE
                        )
                    }
                }
                return@launch
            }

            val engine = HighPrecisionVoskAudioEngine(
                recognizer = recognizer,
                profile = audioProfile,
                emitDiagnostics = wantDiagnostics,
                isSoundEffectGuardActive = { coordinator.isSoundEffectGuardActive() },
                onAudioReady = { startLatencyMs ->
                    mainHandler.post {
                        if (!isDestroyed && gen == listenGeneration.get()) {
                            if (wantDiagnostics) {
                                _audioDiagnostics.value = _audioDiagnostics.value.copy(
                                    audioStartLatencyMs = startLatencyMs,
                                    profileLabel = audioProfile.label
                                )
                            }
                            _state.value = _state.value.copy(pipelineState = VoicePipelineState.LISTENING_USER)
                        }
                    }
                },
                onPartial = { hypothesis ->
                    val partial = extractJsonField(hypothesis, "partial")
                    if (partial.isNotBlank() && partial != "[unk]") {
                        mainHandler.post {
                            if (!isDestroyed && gen == listenGeneration.get() &&
                                (calibrationHypothesisCallback != null || coordinator.shouldAcceptAsrHypothesis())
                            ) {
                                _state.value = _state.value.copy(partialTranscript = partial)
                            }
                        }
                    }
                },
                onFinal = { rawJson, decodeLatencyMs ->
                    if (gen == listenGeneration.get()) {
                        handleFinalHypotheses(parseVoskHypotheses(rawJson), decodeLatencyMs)
                    }
                },
                onDiagnostics = { diag ->
                    if (wantDiagnostics && !isDestroyed && gen == listenGeneration.get()) {
                        _audioDiagnostics.value = diag
                    }
                },
                onError = { exception ->
                    mainHandler.post {
                        if (isDestroyed || gen != listenGeneration.get()) return@post
                        _state.value = _state.value.copy(
                            statusDetail = "Error de micrófono: ${exception.message ?: "reintenta"}",
                            partialTranscript = ""
                        )
                        if (coordinator.inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK || calibrationHypothesisCallback != null) {
                            calibrationHypothesisCallback = null
                            coordinator.onManualListenStopped()
                            stopListeningInternal()
                            _state.value = _state.value.copy(pipelineState = coordinator.state)
                        }
                    }
                }
            )
            voskAudioEngine = engine
            engine.start(requestStartedAtMs = requestTs)
        }
    }

    private fun getOrCreateRecognizerOnWorker(model: Model, confirmOnly: Boolean): Recognizer {
        if (confirmOnly) {
            cachedConfirmRecognizer?.let { return it }
            return Recognizer(model, 16000.0f, SpanishChessGrammar.buildConfirmationGrammarJson()).apply {
                runCatching { setMaxAlternatives(3) }
                cachedConfirmRecognizer = this
            }
        }
        cachedChessRecognizer?.let { return it }
        return Recognizer(model, 16000.0f, SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()).apply {
            runCatching { setMaxAlternatives(5) }
            cachedChessRecognizer = this
        }
    }

    private fun stopAudioEngineOnWorker() {
        val current = voskAudioEngine
        voskAudioEngine = null
        runCatching { current?.stop(waitJoinMs = 220L) }
    }

    private fun closeCachedRecognizersOnWorker() {
        runCatching { cachedChessRecognizer?.close() }
        cachedChessRecognizer = null
        runCatching { cachedConfirmRecognizer?.close() }
        cachedConfirmRecognizer = null
    }

    private fun handleFinalHypotheses(hypotheses: List<AsrHypothesis>, decodeLatencyMs: Long = 0L) {
        val valid = hypotheses.filter { it.text.isNotBlank() && it.text != "[unk]" }
        if (valid.isEmpty()) return
        val topText = valid.first().text.trim()
        mainHandler.post {
            if (isDestroyed) return@post

            val calCb = calibrationHypothesisCallback
            if (calCb != null) {
                calibrationHypothesisCallback = null
                coordinator.onManualListenStopped()
                stopListeningInternal()
                _state.value = _state.value.copy(
                    pipelineState = coordinator.state,
                    partialTranscript = "",
                    lastFinalTranscript = topText
                )
                calCb(valid, decodeLatencyMs)
                return@post
            }

            if (!coordinator.shouldAcceptAsrHypothesis()) return@post
            if (coordinator.isAcousticSelfEcho(topText)) {
                _state.value = _state.value.copy(
                    partialTranscript = "",
                    selfEchoBlockedCount = coordinator.selfEchoBlockedCount
                )
                return@post
            }
            val now = System.currentTimeMillis()
            val isUndoOrRepeat = topText.equals("retrocede", ignoreCase = true) ||
                topText.equals("atrás", ignoreCase = true) ||
                topText.equals("deshacer", ignoreCase = true) ||
                topText.equals("repite", ignoreCase = true)
            val dedupWindowMs = if (isUndoOrRepeat) 450L else 900L
            if (topText.equals(lastFinalText, ignoreCase = true) && (now - lastFinalTimestampMs) < dedupWindowMs) {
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
        val gen = listenGeneration.incrementAndGet()
        mainHandler.post {
            if (isDestroyed || gen != listenGeneration.get()) return@post
            stopListeningInternal()
            runCatching {
                val sr = androidRecognizer ?: run {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
                    ) {
                        SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
                    } else {
                        SpeechRecognizer.createSpeechRecognizer(appContext)
                    }
                }.also { androidRecognizer = it }
                sr.setRecognitionListener(object : AndroidRecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = _state.value.copy(pipelineState = VoicePipelineState.LISTENING_USER)
                    }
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
                        consecutiveFallbackErrors = 0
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
                                delay(350L)
                                syncListeningWithCoordinator()
                            }
                        }
                    }

                    override fun onError(error: Int) {
                        _state.value = _state.value.copy(partialTranscript = "")
                        consecutiveFallbackErrors++
                        // Evitar bucles infinitos de reintento que calientan el dispositivo
                        if (coordinator.inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK || consecutiveFallbackErrors >= 2) {
                            coordinator.onManualListenStopped()
                            _state.value = _state.value.copy(
                                pipelineState = coordinator.state,
                                statusDetail = if (consecutiveFallbackErrors >= 2) {
                                    "Reconocimiento del sistema pausado tras errores repetidos. Pulsa el micrófono para reintentar."
                                } else {
                                    _state.value.statusDetail
                                }
                            )
                        } else if (coordinator.state == VoicePipelineState.LISTENING_USER) {
                            scope.launch {
                                delay(800L)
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
        listenGeneration.incrementAndGet()
        if (voskAudioEngine != null) {
            scope.launch(voiceIoDispatcher) {
                stopAudioEngineOnWorker()
            }
        }
        if (androidRecognizer != null) {
            mainHandler.post {
                runCatching { androidRecognizer?.cancel() }
            }
        }
    }

    internal fun parseVoskHypotheses(raw: String?): List<AsrHypothesis> {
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
                val allUnitProb = parsed.all { it.second in 0f..1f } && parsed.maxOf { it.second } <= 1f
                if (allUnitProb) {
                    return@runCatching parsed.map { (t, c) -> AsrHypothesis(t, c) }
                }
                val maxScore = parsed.maxOf { it.second }.toDouble()
                val temperature = 8.0
                val weights = parsed.map { (_, sc) -> exp(((sc.toDouble() - maxScore) / temperature).coerceIn(-20.0, 0.0)) }
                val sumW = weights.sum().coerceAtLeast(1e-9)
                parsed.mapIndexed { idx, (t, _) ->
                    val prob = (weights[idx] / sumW).toFloat().coerceIn(0.01f, 1.0f)
                    AsrHypothesis(t, prob)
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
