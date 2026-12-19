package com.chessvoice.core.voice

import com.chessvoice.core.chess.Move

/**
 * Contratos preparados para el pipeline de voz offline (modo automático en turno y manual por botón),
 * reconocimiento N-best con alternativas y arquitectura desacoplada TTS lista para Reina (Supertonic 3).
 */
enum class VoiceInputMode {
    AUTO_ON_USER_TURN,
    MANUAL_PUSH_TO_TALK
}

/**
 * Modos configurables de confirmación hablada de jugadas por voz (AUT-CHESSVOICE-12F):
 * - DIRECT_MODE (predeterminado): ejecuta inmediatamente jugadas legales reconocidas con confianza;
 *   ante ambigüedad o duda pide «Repite» sin preguntas de Sí/No.
 * - SMART_CONFIRM (secundario): ejecuta directo jugadas claras; pide confirmación Sí/No solo ante dudas.
 * - ALWAYS_CONFIRM (secundario): pregunta antes de ejecutar cada jugada dictada por voz.
 * Los movimientos manuales por toque o arrastre NUNCA piden confirmación hablada.
 */
enum class VoiceConfirmationMode(val displayName: String, val summary: String) {
    DIRECT_MODE(
        "Modo directo",
        "Predeterminado: ejecuta al instante jugadas legales claras; ante duda pide «Repite» sin Sí/No."
    ),
    SMART_CONFIRM(
        "Confirmación inteligente",
        "Ejecuta directo jugadas seguras; pide confirmación Sí/No solo ante incertidumbre o ambigüedad."
    ),
    ALWAYS_CONFIRM(
        "Siempre confirmar",
        "Pregunta antes de ejecutar cada jugada por voz."
    )
}

enum class VoicePipelineState {
    IDLE,
    PREPARING_MIC,
    SPEAKING_TTS,
    ECHO_GUARD_COOLDOWN,
    LISTENING_USER
}

enum class VoiceErrorCategory {
    /** Jugada bien entendida por voz pero ilegal en la posición real del tablero (error de ajedrez). */
    CHESS_ERROR,
    /** Audio no entendido, ruido o confusión fonética no resuelta (error de reconocimiento). */
    RECOGNITION_ERROR
}

/**
 * Hipótesis individual devuelta por el motor ASR (Vosk N-best o respaldo Android SpeechRecognizer).
 */
data class AsrHypothesis(
    val text: String,
    val confidence: Float = 1.0f
)

/**
 * Telemetría en tiempo real de la tubería acústica (AUT-CHESSVOICE-12B):
 * permite diagnosticar captura de micrófono, ruido ambiental, pérdida de muestras,
 * detección de inicio/fin de voz (VAD), eco hardware (AEC/NS/AGC) y latencia real.
 */
data class AudioPipelineDiagnostics(
    val sampleRateHz: Int = 16_000,
    val rmsDb: Float = -60f,
    val noiseFloorDb: Float = -56f,
    val speechActive: Boolean = false,
    val aecActive: Boolean = false,
    val nsActive: Boolean = false,
    val agcActive: Boolean = false,
    val droppedReads: Int = 0,
    val clippingFrames: Int = 0,
    val lastDecodeLatencyMs: Long = 0L,
    val audioStartLatencyMs: Long = 0L,
    val profileLabel: String = "Ligero"
)

/**
 * Diagnóstico local y ligero de continuidad con pantalla apagada/bloqueada (AUT-CHESSVOICE-12G).
 * NO almacena grabaciones ni envía audio a ningún servidor.
 */
data class VoiceRuntimeDiagnostics(
    val serviceForegroundActive: Boolean = false,
    val wakeLockHeld: Boolean = false,
    val audioRecordingActive: Boolean = false,
    val clientSilencedByOs: Boolean = false,
    val digitalSilenceDetected: Boolean = false,
    val signalHealthLabel: String = "En espera",
    val screenStateLabel: String = "Encendida",
    val audioFocusLabel: String = "Libre",
    val pcmFramesReceived: Long = 0L,
    val lastFrameEpochMs: Long = 0L,
    val lastRmsDb: Float = -60f,
    val audioReadErrors: Long = 0L,
    val recoveryAttempts: Int = 0,
    val ttsWatchdogRecoveries: Int = 0,
    val lastRestartReason: String = "—",
    val lastErrorSummary: String = ""
)

sealed interface VoiceMoveParseResult {
    data class Matched(val move: Move) : VoiceMoveParseResult
    data class Ambiguous(val spokenInput: String, val candidates: List<Move>) : VoiceMoveParseResult
    data class Unrecognized(val spokenInput: String) : VoiceMoveParseResult
}

interface OfflineVoiceController {
    val inputMode: VoiceInputMode
    val pipelineState: VoicePipelineState
    fun setInputMode(mode: VoiceInputMode)
    fun onUserTurnStarted(legalMoves: List<Move>)
    fun onManualListenPressed(legalMoves: List<Move>)
    fun speakMoveAndSuspendAsr(spokenText: String)
}

/**
 * Contrato desacoplado de síntesis de voz (TTS) para Reyes del Ajedrez:
 * - Implementación activa actual: `AndroidSystemTtsSynthesizer` (Android TTS offline, prioridad es-419).
 * - Futura implementación descargable opcional: `ReinaSupertonicSynthesizer` (Supertonic 3 · voz Sarah),
 *   con respaldo automático a Android TTS si el paquete neuronal no está instalado o falla.
 */
interface ChessVoiceSynthesizer {
    val backendId: String
    val displayName: String
    val isReady: Boolean
    val isOfflineAvailable: Boolean
    val supportsNeuralVoice: Boolean
    val availableSpanishVoices: List<String>

    fun configure(
        speechRate: Float,
        pitch: Float,
        preferredVoiceName: String?,
        preferredLocaleTag: String = "es-419"
    )

    fun speak(
        text: String,
        flushQueue: Boolean = true,
        onUtteranceStarted: () -> Unit = {},
        onUtteranceFinished: () -> Unit = {}
    ): Boolean

    fun stop()
    fun shutdown()
}

/**
 * Especificación contractual verificada para la futura integración opcional de Reina (AUT-13+).
 * No añade modelos pesados al APK en AUT-12.
 */
object ReinaVoiceReadinessSpec {
    const val ASSISTANT_COMMERCIAL_NAME = "Reina"
    const val CANDIDATE_ENGINE = "Supertonic 3 (ONNX Runtime CPU offline)"
    const val TARGET_VOICE_PRESET = "Sarah"
    const val PREFERRED_LOCALE_TAG = "es-419"
    const val LICENSE_NAME = "OpenRAIL-M"
    const val DISTRIBUTION_MODEL = "Paquete descargable opcional con verificación SHA-256"
    const val FALLBACK_ENGINE = "Android System TTS offline (es-419 / es-ES)"
}
