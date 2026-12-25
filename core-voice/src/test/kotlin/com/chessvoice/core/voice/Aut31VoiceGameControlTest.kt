package com.chessvoice.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut31VoiceGameControlTest {

    @Test
    fun parse_recognizesResignAndRematchWithAccentsWithoutFalsePositives() {
        assertEquals(VoiceGameCommand.RESIGN, VoiceGameControlParser.parse("Abandono"))
        assertEquals(VoiceGameCommand.RESIGN, VoiceGameControlParser.parse("me rindo!"))
        assertEquals(VoiceGameCommand.RESIGN, VoiceGameControlParser.parse("abandonar partida"))
        assertEquals(VoiceGameCommand.RESIGN, VoiceGameControlParser.parse("me doy por vencido"))

        assertEquals(VoiceGameCommand.REMATCH, VoiceGameControlParser.parse("revancha"))
        assertEquals(VoiceGameCommand.REMATCH, VoiceGameControlParser.parse("jugar revancha!"))
        assertEquals(VoiceGameCommand.REMATCH, VoiceGameControlParser.parse("otra partida"))
        assertEquals(VoiceGameCommand.REMATCH, VoiceGameControlParser.parse("aceptar revancha"))

        // Cero falsos positivos frente a notación o frases de ajedrez
        listOf("e4", "e5", "caballo f3", "alfil b5", "enroque corto", "dama por d5", "peón a e4", "abandono e4", "revancha d5").forEach {
            assertEquals("No debe confundirse con comando: $it", VoiceGameCommand.NONE, VoiceGameControlParser.parse(it))
        }
    }

    @Test
    fun parse_confirmAndCancelOnlyActiveWhenPendingResignConfirmation() {
        assertEquals(VoiceGameCommand.NONE, VoiceGameControlParser.parse("sí", pendingResignConfirmation = false))
        assertEquals(VoiceGameCommand.NONE, VoiceGameControlParser.parse("no", pendingResignConfirmation = false))
        assertEquals(VoiceGameCommand.CONFIRM_RESIGN, VoiceGameControlParser.parse("sí", pendingResignConfirmation = true))
        assertEquals(VoiceGameCommand.CONFIRM_RESIGN, VoiceGameControlParser.parse("confirmar abandono", pendingResignConfirmation = true))
        assertEquals(VoiceGameCommand.CANCEL_RESIGN, VoiceGameControlParser.parse("no", pendingResignConfirmation = true))
        assertEquals(VoiceGameCommand.CANCEL_RESIGN, VoiceGameControlParser.parse("seguir jugando", pendingResignConfirmation = true))
    }

    @Test
    fun autoTurnMicPolicy_andTurnTrackerEnforceAllGuards() {
        assertTrue(
            AutoTurnMicPolicy.shouldAutoStartListening(
                isVoiceMode = true,
                autoMicOnTurn = true,
                isMyTurn = true,
                isGameActive = true,
                isTtsSpeakingOrEchoBlocked = false,
                isModalOpen = false,
                isAppPaused = false,
                isAlreadyListening = false
            )
        )
        assertFalse(AutoTurnMicPolicy.shouldAutoStartListening(false, true, true, true, false, false, false, false))
        assertFalse(AutoTurnMicPolicy.shouldAutoStartListening(true, false, true, true, false, false, false, false))
        assertFalse(AutoTurnMicPolicy.shouldAutoStartListening(true, true, false, true, false, false, false, false))
        assertFalse(AutoTurnMicPolicy.shouldAutoStartListening(true, true, true, false, false, false, false, false))
        assertFalse(AutoTurnMicPolicy.shouldAutoStartListening(true, true, true, true, true, false, false, false))
        assertFalse(AutoTurnMicPolicy.shouldAutoStartListening(true, true, true, true, false, true, false, false))
        assertFalse(AutoTurnMicPolicy.shouldAutoStartListening(true, true, true, true, false, false, true, false))
        assertFalse(AutoTurnMicPolicy.shouldAutoStartListening(true, true, true, true, false, false, false, true))
        assertFalse(AutoTurnMicPolicy.shouldAutoStartListening(true, true, true, true, false, false, false, false, hasPendingDisambiguationOrPromotion = true))

        val tracker = AutoTurnMicTurnTracker()
        val captured = tracker.currentEpoch
        assertTrue(tracker.isTranscriptFresh(captured))
        tracker.invalidateAndAdvance()
        assertFalse("Transcripción tardía debe descartarse", tracker.isTranscriptFresh(captured))
    }
}
