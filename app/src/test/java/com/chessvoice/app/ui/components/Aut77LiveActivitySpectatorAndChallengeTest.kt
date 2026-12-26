package com.chessvoice.app.ui.components

import com.chessvoice.app.core.tactics.LiveMatchBroadcastClient
import com.chessvoice.core.data.ChallengeGameMode
import com.chessvoice.core.data.ChallengeSideOption
import com.chessvoice.core.data.LiveActivityType
import com.chessvoice.core.data.LiveChallengePayload
import com.chessvoice.core.data.LiveChallengeStatus
import com.chessvoice.core.data.LiveMatchSnapshot
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.LiveSpectatorPolicy
import com.chessvoice.core.data.PresenceUser
import com.chessvoice.core.data.UserPresenceStatus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut77LiveActivitySpectatorAndChallengeTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun presenceActivityFieldsSerializeAndSanitizeCleanly() {
        val raw = PresenceUser(
            playerId = "p-student-1",
            displayName = "Sofia Lopez",
            countryCode = "pe",
            status = UserPresenceStatus.ONLINE,
            lastSeenMs = 1_000_000L,
            activityType = LiveActivityType.PLAYING_BLINDFOLD,
            activityLabel = "Jugando a ciegas secret@mail.com",
            activeMatchId = "live_abc12345"
        )
        val encoded = json.encodeToString(raw)
        val decoded = json.decodeFromString<PresenceUser>(encoded)
        assertEquals(LiveActivityType.PLAYING_BLINDFOLD, decoded.activityType)
        assertEquals("live_abc12345", decoded.activeMatchId)

        val cleaned = LivePresencePolicy.sanitizeAndSortUsers(
            rawUsers = listOf(raw),
            nowMs = 1_010_000L
        )
        assertEquals(1, cleaned.size)
        assertFalse(cleaned[0].activityLabel.contains("@"))
        assertEquals(
            "En línea · Jugando a ciegas",
            LivePresencePolicy.formatActivitySubtitle(
                status = UserPresenceStatus.ONLINE,
                activityType = LiveActivityType.PLAYING_BLINDFOLD,
                activityLabel = "",
                lastSeenMs = 1_000_000L,
                nowMs = 1_010_000L
            )
        )
        assertNull(LivePresencePolicy.sanitizeMatchId("bad id!!"))
    }

    @Test
    fun challengeFlowSupportsAcceptDeclineAndBusyWithSharedMatchIdOnAcceptOnly() {
        val outgoing = LiveSpectatorPolicy.createOutgoingChallenge(
            fromPlayerId = "p-alice",
            fromName = "Alice M.",
            toPlayerId = "p-bob",
            gameMode = ChallengeGameMode.TWO_PLAYER_BLINDFOLD,
            timeControl = "10+0",
            suggestedSide = ChallengeSideOption.WHITE,
            challengeId = "ch_test_001"
        )
        assertNotNull(outgoing)
        assertEquals(LiveChallengeStatus.PENDING, outgoing!!.status)
        assertNull(outgoing.activeMatchId)

        // Roundtrip JSON
        val rt = json.decodeFromString<LiveChallengePayload>(json.encodeToString(outgoing))
        assertEquals(ChallengeGameMode.TWO_PLAYER_BLINDFOLD, rt.gameMode)
        assertEquals(ChallengeSideOption.WHITE, rt.suggestedSide)

        // Accept assigns shared activeMatchId
        val accepted = LiveSpectatorPolicy.applyChallengeResponse(rt, LiveChallengeStatus.ACCEPTED) {
            "live_shared_99"
        }
        assertEquals(LiveChallengeStatus.ACCEPTED, accepted.status)
        assertEquals("live_shared_99", accepted.activeMatchId)

        // Decline and Busy never assign activeMatchId
        val declined = LiveSpectatorPolicy.applyChallengeResponse(rt, LiveChallengeStatus.DECLINED) {
            "live_should_not_exist"
        }
        assertEquals(LiveChallengeStatus.DECLINED, declined.status)
        assertNull(declined.activeMatchId)

        val busy = LiveSpectatorPolicy.applyChallengeResponse(rt, LiveChallengeStatus.BUSY) {
            "live_should_not_exist"
        }
        assertEquals(LiveChallengeStatus.BUSY, busy.status)
        assertNull(busy.activeMatchId)
    }

    @Test
    fun guestCannotCreateChallenge() {
        assertNull(
            LiveSpectatorPolicy.createOutgoingChallenge(
                fromPlayerId = "p-guest",
                fromName = "Jugador",
                toPlayerId = "p-bob",
                gameMode = ChallengeGameMode.TWO_PLAYER_STANDARD,
                timeControl = "5+0",
                suggestedSide = ChallengeSideOption.RANDOM
            )
        )
    }

    @Test
    fun spectatorAlwaysShowsPiecesEvenForBlindfoldMatch() {
        assertFalse(LiveSpectatorPolicy.resolveHidePiecesForSpectator("BLINDFOLD"))
        assertFalse(LiveSpectatorPolicy.resolveHidePiecesForSpectator("TWO_PLAYER_BLINDFOLD"))
        assertFalse(LiveSpectatorPolicy.resolveHidePiecesForSpectator("A ciegas"))
        assertFalse(LiveSpectatorPolicy.resolveHidePiecesForSpectator("STANDARD"))
        assertFalse(LiveMatchBroadcastClient.resolveSpectatorHidePieces("BLINDFOLD"))

        val badge = LiveSpectatorPolicy.formatSpectatorBadge("BLINDFOLD", "active")
        assertTrue(badge.contains("EN VIVO"))
        assertTrue(badge.contains("A ciegas (vista espectador)"))

        val snap = LiveMatchSnapshot(
            matchId = "live_bf_1",
            whiteName = "Mateo G.",
            blackName = "Sofia L.",
            mode = "BLINDFOLD",
            lastMoveUci = "e2e4",
            status = "active"
        )
        val parsed = LiveSpectatorPolicy.parseUciLastMove(snap.lastMoveUci)
        assertEquals("e2" to "e4", parsed)
    }
}
