package com.chessvoice.core.voice

/**
 * Máquina de estados Half-Duplex para impedir que la app escuche y procese su propia voz TTS.
 */
class HalfDuplexVoiceCoordinator(
    private val echoGuardMs: Long = 350L,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() }
) {
    var inputMode: VoiceInputMode = VoiceInputMode.AUTO_ON_USER_TURN
        private set

    var state: VoicePipelineState = VoicePipelineState.IDLE
        private set

    private var cooldownUntilMs: Long = 0L
    private var isUserTurnActive: Boolean = false

    fun setInputMode(mode: VoiceInputMode) {
        inputMode = mode
        refreshListeningState()
    }

    fun updateTurnState(userTurn: Boolean) {
        isUserTurnActive = userTurn
        refreshListeningState()
    }

    fun onTtsSpeechStarted() {
        cooldownUntilMs = 0L
        state = VoicePipelineState.SPEAKING_TTS
    }

    fun onTtsSpeechFinished() {
        cooldownUntilMs = nowMsProvider() + echoGuardMs
        state = VoicePipelineState.ECHO_GUARD_COOLDOWN
    }

    fun onEchoGuardTimerElapsed(): VoicePipelineState {
        refreshListeningState()
        return state
    }

    fun onManualListenRequested(): Boolean {
        if (state == VoicePipelineState.SPEAKING_TTS) return false
        if (nowMsProvider() < cooldownUntilMs) return false
        state = VoicePipelineState.LISTENING_USER
        return true
    }

    /**
     * Permite al usuario interrumpir explícitamente el TTS pulsando el botón de micrófono,
     * aplicando una breve ventana anti-eco para evitar capturar el último eco del altavoz.
     */
    fun onManualInterruptTts(shortEchoGuardMs: Long = 180L) {
        cooldownUntilMs = nowMsProvider() + shortEchoGuardMs.coerceAtLeast(0L)
        state = VoicePipelineState.ECHO_GUARD_COOLDOWN
    }

    fun onManualListenStopped() {
        if (state == VoicePipelineState.LISTENING_USER && inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK) {
            state = VoicePipelineState.IDLE
        }
    }

    fun shouldAcceptAsrHypothesis(): Boolean {
        val now = nowMsProvider()
        if (state == VoicePipelineState.SPEAKING_TTS) return false
        if (now < cooldownUntilMs) return false
        if (state == VoicePipelineState.ECHO_GUARD_COOLDOWN) {
            refreshListeningState()
        }
        return state == VoicePipelineState.LISTENING_USER
    }

    fun remainingEchoGuardDelayMs(): Long {
        val diff = cooldownUntilMs - nowMsProvider()
        return if (diff > 0L) diff else 0L
    }

    private fun refreshListeningState() {
        if (state == VoicePipelineState.SPEAKING_TTS) return
        val now = nowMsProvider()
        if (now < cooldownUntilMs) {
            state = VoicePipelineState.ECHO_GUARD_COOLDOWN
            return
        }
        state = if (isUserTurnActive && inputMode == VoiceInputMode.AUTO_ON_USER_TURN) {
            VoicePipelineState.LISTENING_USER
        } else {
            VoicePipelineState.IDLE
        }
    }
}
