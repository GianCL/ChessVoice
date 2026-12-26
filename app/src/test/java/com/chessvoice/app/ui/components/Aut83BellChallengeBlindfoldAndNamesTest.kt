package com.chessvoice.app.ui.components

import com.chessvoice.core.data.BlindfoldIllegalLossPolicy
import com.chessvoice.core.data.BlindfoldOutcome
import com.chessvoice.core.data.BlindfoldSessionState
import com.chessvoice.core.data.ChallengeGameMode
import com.chessvoice.core.data.ChallengeSideOption
import com.chessvoice.core.data.LiveChallengePayload
import com.chessvoice.core.data.LiveChallengeStatus
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.LiveSpectatorPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut83BellChallengeBlindfoldAndNamesTest {

    @Test
    fun formatPlayerShortNameAbbreviatesTwoSurnamesAndStripsEmails() {
        assertEquals("Mateo G. R.", LivePresencePolicy.formatPlayerShortName("Mateo Gómez Rojas"))
        assertEquals("Ana P.", LivePresencePolicy.formatPlayerShortName("Ana Pérez"))
        assertEquals("Diego", LivePresencePolicy.formatPlayerShortName("Diego"))
        assertEquals("Sofía L. M.", LivePresencePolicy.formatPlayerShortName("Sofía López Mendoza sofia@example.com"))
        assertEquals("", LivePresencePolicy.formatPlayerShortName("user@example.com"))
    }

    @Test
    fun blindfoldTwoIllegalLossPolicyWarnsFirstAndDefeatsSecond() {
        assertEquals(2, BlindfoldIllegalLossPolicy.MAX_ILLEGALS)
        assertEquals(2, BlindfoldSessionState.DEFAULT_MAX_ILLEGALS)

        val first = BlindfoldIllegalLossPolicy.evaluate(currentIllegals = 0)
        assertFalse(first.isDefeat)
        assertEquals(1, first.illegalCount)
        assertEquals("Ilegales: 1/2", first.messageEs)

        val second = BlindfoldIllegalLossPolicy.evaluate(currentIllegals = 1)
        assertTrue(second.isDefeat)
        assertEquals(2, second.illegalCount)
        assertEquals("2/2 — Pierdes por 2 jugadas ilegales", second.messageEs)

        var session = BlindfoldSessionState()
        assertEquals(2, session.maxIllegalMoves)
        session = session.onIllegalMove("Cf9")
        assertFalse(session.finished)
        session = session.onIllegalMove("e9")
        assertTrue(session.finished)
        assertEquals(BlindfoldOutcome.MAX_ILLEGALS, session.outcome)
    }

    @Test
    fun timeControlsIncludeOnePlusZeroAndTwoPlusOne() {
        assertTrue(BlindfoldSessionState.RECOMMENDED_TIME_CONTROLS.contains("1+0"))
        assertTrue(BlindfoldSessionState.RECOMMENDED_TIME_CONTROLS.contains("2+1"))
        assertEquals("1+0", BlindfoldSessionState().selectTimeControl("1+0").timeControlLabel)
        assertEquals("2+1", BlindfoldSessionState().selectTimeControl("2+1").timeControlLabel)

        assertTrue(LiveSpectatorPolicy.DEFAULT_TIME_CONTROLS.contains("1+0"))
        assertTrue(LiveSpectatorPolicy.DEFAULT_TIME_CONTROLS.contains("2+1"))
    }

    @Test
    fun acceptedChallengeAutoLaunchesOnceAndBlocksDuplicates() {
        val pending = LiveChallengePayload(
            challengeId = "ch_aut83_01",
            fromPlayerId = "p1",
            fromName = "Mateo Gómez Rojas",
            toPlayerId = "p2",
            gameMode = ChallengeGameMode.TWO_PLAYER_STANDARD,
            timeControl = "2+1",
            suggestedSide = ChallengeSideOption.WHITE,
            status = LiveChallengeStatus.PENDING,
            activeMatchId = null
        )
        assertFalse(LiveSpectatorPolicy.shouldAutoLaunchAccepted(pending, emptySet()))

        val acceptedNoMatch = pending.copy(status = LiveChallengeStatus.ACCEPTED, activeMatchId = null)
        assertFalse(LiveSpectatorPolicy.shouldAutoLaunchAccepted(acceptedNoMatch, emptySet()))

        val acceptedReady = pending.copy(status = LiveChallengeStatus.ACCEPTED, activeMatchId = "live_abc123")
        assertTrue(LiveSpectatorPolicy.shouldAutoLaunchAccepted(acceptedReady, emptySet()))
        assertFalse(LiveSpectatorPolicy.shouldAutoLaunchAccepted(acceptedReady, setOf("ch_aut83_01")))
    }
}
