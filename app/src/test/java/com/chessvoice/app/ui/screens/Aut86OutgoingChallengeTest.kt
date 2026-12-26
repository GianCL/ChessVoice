package com.chessvoice.app.ui.screens

import com.chessvoice.core.data.ChallengeGameMode
import com.chessvoice.core.data.ChallengeSideOption
import com.chessvoice.core.data.LiveChallengePayload
import com.chessvoice.core.data.LiveChallengeStatus
import com.chessvoice.core.data.LiveSpectatorPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Aut86OutgoingChallengeTest {

    @Test
    fun detectsAcceptedOutgoingOnceAndHandlesDeclinedOrBusy() {
        val pending = LiveChallengePayload(
            challengeId = "ch_aut86_01",
            fromPlayerId = "sender_1",
            fromName = "Mateo Gómez Rojas",
            toPlayerId = "recv_2",
            gameMode = ChallengeGameMode.TWO_PLAYER_STANDARD,
            timeControl = "2+1",
            suggestedSide = ChallengeSideOption.WHITE,
            status = LiveChallengeStatus.PENDING,
            activeMatchId = null
        )
        val tracked = setOf("ch_aut86_01")

        // While PENDING, must not auto-launch
        assertNull(LiveSpectatorPolicy.findFirstAcceptedOutgoing(listOf(pending), tracked, emptySet()))
        assertNull(LiveSpectatorPolicy.findRejectedOutgoing(listOf(pending), tracked))

        // ACCEPTED without activeMatchId must wait
        val acceptedNoMatch = pending.copy(status = LiveChallengeStatus.ACCEPTED, activeMatchId = null)
        assertNull(LiveSpectatorPolicy.findFirstAcceptedOutgoing(listOf(acceptedNoMatch), tracked, emptySet()))

        // ACCEPTED with valid activeMatchId auto-launches exactly once
        val acceptedReady = pending.copy(status = LiveChallengeStatus.ACCEPTED, activeMatchId = "live_aut86_abc")
        val launch = LiveSpectatorPolicy.findFirstAcceptedOutgoing(listOf(acceptedReady), tracked, emptySet())
        assertNotNull(launch)
        assertEquals("live_aut86_abc", launch!!.activeMatchId)

        // Already consumed must NOT re-launch
        assertNull(LiveSpectatorPolicy.findFirstAcceptedOutgoing(listOf(acceptedReady), tracked, setOf("ch_aut86_01")))

        // DECLINED and BUSY resolve cleanly as rejected notifications
        val declined = pending.copy(status = LiveChallengeStatus.DECLINED)
        assertEquals(LiveChallengeStatus.DECLINED, LiveSpectatorPolicy.findRejectedOutgoing(listOf(declined), tracked)?.status)

        val busy = pending.copy(status = LiveChallengeStatus.BUSY)
        assertEquals(LiveChallengeStatus.BUSY, LiveSpectatorPolicy.findRejectedOutgoing(listOf(busy), tracked)?.status)

        // Unrelated challenge ID is ignored when tracked is non-empty
        assertNull(LiveSpectatorPolicy.findFirstAcceptedOutgoing(listOf(acceptedReady), setOf("other_id"), emptySet()))
    }
}
