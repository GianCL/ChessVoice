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
 * Modos configurables de confirmación hablada de jugadas por voz (AUT-CHESSVOICE-12D Sección 5):
 * - ALWAYS_CONFIRM: Reina pregunta antes de ejecutar cada jugada dictada por voz (predeterminado en perfeccionamiento).
 * - SMART_CONFIRM: Reina pregunta solo cuando exista ambigüedad, baja confianza o confusión fonética.
 * - DIRECT_MODE: ejecuta al instante jugadas legales e inequívocas de alta confianza; ante cualquier duda pregunta.
 * Los movimientos manuales por toque o arrastre NUNCA piden confirmación hablada.
 */
enum class VoiceConfirmationMode(val displayName: String, val summary: String) {
    ALWAYS_CONFIRM(
        "Siempre confirmar",
        "Reina confirma cada jugada por voz antes de mover (recomendado)."
    ),
    SMART_CONFIRM(
        "Confirmación inteligente",
        "Confirma cuando hay ambigüedad, incertidumbre o confusión fonética."
    ),
    DIRECT_MODE(
        "Modo directo",
        "Ejecuta al instante jugadas inequívocas de alta confianza; pregunta ante dudas."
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
