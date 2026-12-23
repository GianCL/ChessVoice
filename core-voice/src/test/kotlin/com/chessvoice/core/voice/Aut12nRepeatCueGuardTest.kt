package com.chessvoice.core.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut12nRepeatCueGuardTest {

    @Test
    fun `repeat cue sound guard suppresses ASR echo for 250ms and resumes automatically`() {
        var nowMs = 1_000L
        val coord = HalfDuplexVoiceCoordinator(echoGuardMs = 280L, nowMsProvider = { nowMs })
        coord.setInputMode(VoiceInputMode.AUTO_ON_USER_TURN)
        coord.updateTurnState(userTurn = true)
        assertTrue(coord.shouldAcceptAsrHypothesis())

        // Earcon de 180 ms -> guardia adaptativa de 180 + 70 = 250 ms sin reiniciar Vosk
        coord.onSoundEffectPlayed(180L)
        assertTrue(coord.isSoundEffectGuardActive())
        assertFalse("Durante el earcon de 180 ms no debe aceptar hipótesis", coord.shouldAcceptAsrHypothesis())

        nowMs += 240L
        assertTrue("A los 240 ms sigue cubierto el margen anti-eco", coord.isSoundEffectGuardActive())
        assertFalse(coord.shouldAcceptAsrHypothesis())

        nowMs += 10L
        assertFalse("Al cumplir 250 ms se desactiva la guardia sin esperar TTS", coord.isSoundEffectGuardActive())
        assertTrue("Vuelve a escuchar inmediatamente tras el earcon", coord.shouldAcceptAsrHypothesis())
    }
}
