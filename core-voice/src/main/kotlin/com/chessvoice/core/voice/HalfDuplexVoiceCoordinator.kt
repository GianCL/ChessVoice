package com.chessvoice.core.voice

import java.text.Normalizer
import java.util.Locale

/**
 * Máquina de estados Half-Duplex + filtro anti-autoeco acústico para impedir que la app
 * escuche y procese su propia voz TTS (incluso en anuncios duales encadenados con QUEUE_ADD).
 */
class HalfDuplexVoiceCoordinator(
    private val echoGuardMs: Long = 450L,
    private val selfEchoTextWindowMs: Long = 2200L,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() }
) {
    var inputMode: VoiceInputMode = VoiceInputMode.AUTO_ON_USER_TURN
        private set

    var state: VoicePipelineState = VoicePipelineState.IDLE
        private set

    var selfEchoBlockedCount: Int = 0
        private set

    private var cooldownUntilMs: Long = 0L
    private var soundEffectMuteUntilMs: Long = 0L
    private var isUserTurnActive: Boolean = false
    private var activeTtsUtterances: Int = 0
    private var lastSpokenNormalizedTokens: Set<String> = emptySet()
    private var lastTtsFinishedMs: Long = 0L

    fun setInputMode(mode: VoiceInputMode) {
        inputMode = mode
        refreshListeningState()
    }

    fun updateTurnState(userTurn: Boolean) {
        isUserTurnActive = userTurn
        refreshListeningState()
    }

    fun onTtsSpeechStarted(spokenText: String = "", queuedAdditional: Boolean = false) {
        cooldownUntilMs = 0L
        activeTtsUtterances = if (queuedAdditional) (activeTtsUtterances + 1).coerceAtLeast(1) else 1
        if (spokenText.isNotBlank()) {
            val newTokens = tokenizeForEcho(spokenText)
            lastSpokenNormalizedTokens = if (queuedAdditional) {
                lastSpokenNormalizedTokens + newTokens
            } else {
                newTokens
            }
        }
        state = VoicePipelineState.SPEAKING_TTS
    }

    fun onTtsSpeechFinished() {
        if (activeTtsUtterances > 1) {
            activeTtsUtterances--
            state = VoicePipelineState.SPEAKING_TTS
            return
        }
        activeTtsUtterances = 0
        val now = nowMsProvider()
        lastTtsFinishedMs = now
        cooldownUntilMs = now + echoGuardMs
        state = VoicePipelineState.ECHO_GUARD_COOLDOWN
    }

    fun onEchoGuardTimerElapsed(): VoicePipelineState {
        refreshListeningState()
        return state
    }

    /**
     * Recuperación de seguridad cuando un motor TTS OEM no emite `onDone`/`onError`
     * (p. ej. con pantalla apagada o `QUEUE_FLUSH` descartando callbacks previos).
     */
    fun forceClearStuckTts(shortEchoGuardMs: Long = 220L): VoicePipelineState {
        activeTtsUtterances = 0
        val now = nowMsProvider()
        lastTtsFinishedMs = now
        cooldownUntilMs = if (shortEchoGuardMs > 0L) now + shortEchoGuardMs else 0L
        state = if (cooldownUntilMs > now) VoicePipelineState.ECHO_GUARD_COOLDOWN else VoicePipelineState.IDLE
        refreshListeningState()
        return state
    }

    /**
     * Limpia enfriamientos vencidos y fuerza el estado de escucha si corresponde al turno humano
     * en modo continuo (p. ej. tras recuperación del servicio con pantalla apagada).
     */
    fun ensureListeningIfContinuousUserTurn(): VoicePipelineState {
        if (activeTtsUtterances > 0 || state == VoicePipelineState.SPEAKING_TTS) return state
        refreshListeningState()
        return state
    }

    val isSpeakingTts: Boolean
        get() = state == VoicePipelineState.SPEAKING_TTS || activeTtsUtterances > 0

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
    fun onManualInterruptTts(shortEchoGuardMs: Long = 200L) {
        activeTtsUtterances = 0
        val now = nowMsProvider()
        lastTtsFinishedMs = now
        cooldownUntilMs = now + shortEchoGuardMs.coerceAtLeast(0L)
        state = VoicePipelineState.ECHO_GUARD_COOLDOWN
    }

    fun onManualListenStopped() {
        if (state == VoicePipelineState.LISTENING_USER && inputMode == VoiceInputMode.MANUAL_PUSH_TO_TALK) {
            state = VoicePipelineState.IDLE
        }
    }

    /**
     * Ventana breve y adaptativa de silencio sobre el micrófono al reproducir un efecto de sonido
     * del tablero (SoundPool), sin reiniciar Vosk ni provocar pausas largas (AUT-12D Sección 12).
     */
    fun onSoundEffectPlayed(effectDurationMs: Long = 140L) {
        val guardMs = (effectDurationMs + 70L).coerceIn(120L, 280L)
        val until = nowMsProvider() + guardMs
        if (until > soundEffectMuteUntilMs) {
            soundEffectMuteUntilMs = until
        }
    }

    fun isSoundEffectGuardActive(): Boolean = nowMsProvider() < soundEffectMuteUntilMs

    fun shouldAcceptAsrHypothesis(): Boolean {
        val now = nowMsProvider()
        if (state == VoicePipelineState.SPEAKING_TTS || activeTtsUtterances > 0) return false
        if (now < cooldownUntilMs) return false
        if (now < soundEffectMuteUntilMs) return false
        if (state == VoicePipelineState.ECHO_GUARD_COOLDOWN) {
            refreshListeningState()
        }
        return state == VoicePipelineState.LISTENING_USER
    }

    /**
     * Segunda barrera anti-autoeco: si justo después de finalizar una locución TTS (< 2.2 s)
     * el micrófono devuelve un fragmento que coincide con la propia frase pronunciada por la app
     * (p. ej. "mi respuesta es caballo a ce seis" o "caballo ce seis"), se descarta con seguridad.
     */
    fun isAcousticSelfEcho(heardText: String): Boolean {
        if (lastSpokenNormalizedTokens.isEmpty()) return false
        val elapsed = nowMsProvider() - lastTtsFinishedMs
        if (elapsed < 0L || elapsed > selfEchoTextWindowMs) return false
        val heardTokens = tokenizeForEcho(heardText)
        if (heardTokens.isEmpty()) return false
        val overlap = heardTokens.count { it in lastSpokenNormalizedTokens }
        val ratio = overlap.toDouble() / heardTokens.size.toDouble()
        val isEcho = (heardTokens.size >= 2 && ratio >= 0.70) ||
            (heardTokens.size == 1 && heardTokens.first().length >= 5 && overlap == 1 && elapsed < 1000L)
        if (isEcho) {
            selfEchoBlockedCount++
        }
        return isEcho
    }

    fun remainingEchoGuardDelayMs(): Long {
        val diff = cooldownUntilMs - nowMsProvider()
        return if (diff > 0L) diff else 0L
    }

    private fun refreshListeningState() {
        if (state == VoicePipelineState.SPEAKING_TTS || activeTtsUtterances > 0) return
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

    private fun tokenizeForEcho(raw: String): Set<String> {
        val norm = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .trim()
        if (norm.isBlank()) return emptySet()
        return norm.split(Regex("\\s+")).filter { it.isNotBlank() && it !in ECHO_STOP_WORDS }.toSet()
    }

    companion object {
        private val ECHO_STOP_WORDS = setOf("a", "al", "la", "el", "en", "de", "es", "mi", "tu", "has")
    }
}
