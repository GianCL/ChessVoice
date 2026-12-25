package com.chessvoice.core.data

import kotlin.math.roundToInt

/**
 * Tokens centralizados de movimiento (`AUT-33-APP-WIDE-MOTION-SAFE-DEX`).
 * Duraciones cortas (140–220 ms) con soporte para escala reducida de animaciones del sistema.
 */
object MotionTokens {
    const val FAST_MS: Int = 140
    const val BASE_MS: Int = 180
    const val SLOW_MS: Int = 220
    const val MIC_PULSE_MS: Int = 850
    const val MAX_STAGGER_ITEMS: Int = 6
    const val STAGGER_STEP_MS: Int = 24
    const val REDUCED_MOTION_THRESHOLD: Float = 0.05f

    fun isReducedMotion(systemScale: Float): Boolean =
        !systemScale.isFinite() || systemScale <= REDUCED_MOTION_THRESHOLD

    fun scaledDurationMs(baseMs: Int, systemScale: Float): Int {
        if (baseMs <= 0 || isReducedMotion(systemScale)) return 0
        val clampedScale = systemScale.coerceIn(0f, 2f)
        return (baseMs * clampedScale).roundToInt().coerceAtLeast(0)
    }

    fun staggerDelayMs(index: Int, systemScale: Float): Int {
        if (index <= 0 || isReducedMotion(systemScale)) return 0
        val capped = index.coerceAtMost(MAX_STAGGER_ITEMS)
        return scaledDurationMs(capped * STAGGER_STEP_MS, systemScale)
    }
}

enum class VoiceMotionMode {
    IDLE,
    LISTENING_PULSE,
    SPEAKING_WAVE,
    PAUSED
}

/**
 * Decide el estado animado del indicador de micrófono/TTS garantizando que se detenga
 * en `ON_PAUSE`, durante reproducción PGN y con animaciones reducidas del sistema.
 */
object VoiceMotionPolicy {
    fun resolve(
        pipelineStateName: String,
        isAppPaused: Boolean,
        isReviewingReplay: Boolean,
        systemScale: Float
    ): VoiceMotionMode = when {
        isAppPaused || isReviewingReplay || MotionTokens.isReducedMotion(systemScale) -> VoiceMotionMode.PAUSED
        pipelineStateName == "LISTENING_USER" || pipelineStateName == "PREPARING_MIC" -> VoiceMotionMode.LISTENING_PULSE
        pipelineStateName == "SPEAKING_TTS" -> VoiceMotionMode.SPEAKING_WAVE
        else -> VoiceMotionMode.IDLE
    }
}
