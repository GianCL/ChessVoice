package com.chessvoice.app.ui.components

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.data.BlindfoldLastMovePolicy
import com.chessvoice.core.data.BoardAnimationStyle
import com.chessvoice.core.data.DiscoveredLanPeer
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.PresenceListFilter
import com.chessvoice.core.data.PresenceUser
import com.chessvoice.core.data.UserPresenceStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut70BlindfoldLastMoveAndPresenceTest {

    @Test
    fun blindfoldMaskAllowsOnlyLastMoveAndHidesEverythingElse() {
        val hiddenWithMove = BlindfoldLastMovePolicy.resolveMask(hidePieces = true, hasLastMove = true)
        assertFalse(hiddenWithMove.showPieces)
        assertTrue(hiddenWithMove.showLastMove)
        assertFalse(hiddenWithMove.showLegalMoves)
        assertFalse(hiddenWithMove.showCheckGlow)
        assertFalse(hiddenWithMove.allowDrag)
        assertFalse(hiddenWithMove.allowAnimations)

        val hiddenNoMove = BlindfoldLastMovePolicy.resolveMask(hidePieces = true, hasLastMove = false)
        assertFalse(hiddenNoMove.showLastMove)
        assertFalse(hiddenNoMove.showPieces)

        BoardAnimationStyle.entries.forEach { style ->
            val anim = BoardAnimationPolicy.resolveFlags(style, hidePieces = true)
            assertFalse(anim.enableSlide)
            assertFalse(anim.enableBouncySpring)
            assertFalse(anim.enableKnightHop)
            assertFalse(anim.enableCaptureParticles)
            assertFalse(anim.enableCastlingPair)
            assertFalse(anim.enablePromotionFlash)
            assertFalse(anim.enableCheckShake)
            assertFalse(anim.enableMateConfetti)
            assertFalse(anim.enableTacticFeedback)
        }
    }

    @Test
    fun blindfoldLastMoveBridgeValidatesAgainstActualBoardPosition() {
        val initial = ChessBoard.initial()
        val nf3 = initial.legalMoves().first { it.toUci() == "g1f3" }
        val afterNf3 = initial.copy().also { assertTrue(it.makeMove(nf3)) }

        assertTrue(BlindfoldLastMovePolicy.matchesBoardPosition(afterNf3, nf3))
        assertFalse(BlindfoldLastMovePolicy.matchesBoardPosition(initial, nf3))

        BlindfoldTwoPlayerLastMoveBridge.current = nf3
        assertEquals(nf3, BlindfoldTwoPlayerLastMoveBridge.resolveFor(afterNf3))
        assertNull(BlindfoldTwoPlayerLastMoveBridge.resolveFor(initial))
        BlindfoldTwoPlayerLastMoveBridge.clear()
        assertNull(BlindfoldTwoPlayerLastMoveBridge.resolveFor(afterNf3))
    }

    @Test
    fun presenceTransitionsOnlineAndOfflineAt60SecondThreshold() {
        val now = 10_000_000L
        assertEquals(UserPresenceStatus.ONLINE, LivePresencePolicy.resolveStatus(now, now))
        assertEquals(UserPresenceStatus.ONLINE, LivePresencePolicy.resolveStatus(now - 60_000L, now))
        assertEquals(UserPresenceStatus.OFFLINE, LivePresencePolicy.resolveStatus(now - 60_001L, now))
        assertEquals(UserPresenceStatus.OFFLINE, LivePresencePolicy.resolveStatus(0L, now))
        assertEquals(UserPresenceStatus.OFFLINE, LivePresencePolicy.resolveStatus(now + 10_000L, now))
    }

    @Test
    fun formatRelativeLastSeenCoversAllRequiredBuckets() {
        val now = 1_000_000_000_000L
        assertEquals("En línea", LivePresencePolicy.formatRelativeLastSeen(now - 10_000L, now))
        assertEquals("En línea", LivePresencePolicy.formatRelativeLastSeen(now - 60_000L, now))
        assertEquals("Visto hace 1 min", LivePresencePolicy.formatRelativeLastSeen(now - 61_000L, now))
        assertEquals("Visto hace 12 min", LivePresencePolicy.formatRelativeLastSeen(now - 12 * 60_000L, now))
        assertEquals("Visto hace 3 h", LivePresencePolicy.formatRelativeLastSeen(now - 3 * 3_600_000L, now))
        assertEquals("Visto ayer", LivePresencePolicy.formatRelativeLastSeen(now - 26 * 3_600_000L, now))
        assertEquals("Visto hace 4 d", LivePresencePolicy.formatRelativeLastSeen(now - 4 * 86_400_000L, now))
        assertEquals("Desconectado", LivePresencePolicy.formatRelativeLastSeen(0L, now))
    }

    @Test
    fun presenceFiltersGuestsStripsPiiAndSortsOnlineAlphaThenOfflineRecent() {
        val now = 50_000_000L
        val raw = listOf(
            PresenceUser("p1", "Jugador", "PE", UserPresenceStatus.ONLINE, now),
            PresenceUser("p2", "Invitado", "PE", UserPresenceStatus.ONLINE, now),
            PresenceUser("p3", "Guest", "US", UserPresenceStatus.ONLINE, now),
            PresenceUser("p4", "", "PE", UserPresenceStatus.ONLINE, now),
            PresenceUser("p5", "Mateo G. mateo@gmail.com", "PE", UserPresenceStatus.ONLINE, now - 10_000L),
            PresenceUser("p6", "Ana R.", "AR", UserPresenceStatus.ONLINE, now - 20_000L),
            PresenceUser("p7", "Luis M.", "PE", UserPresenceStatus.OFFLINE, now - 5 * 60_000L),
            PresenceUser("p8", "Sofia L.", "MX", UserPresenceStatus.OFFLINE, now - 2 * 60_000L),
            PresenceUser("self", "Gian C.", "PE", UserPresenceStatus.ONLINE, now)
        )
        val sorted = LivePresencePolicy.sanitizeAndSortUsers(raw, nowMs = now, excludePlayerId = "self")
        assertEquals(listOf("Ana R.", "Mateo G.", "Sofia L.", "Luis M."), sorted.map { it.displayName })
        assertEquals(
            listOf(
                UserPresenceStatus.ONLINE,
                UserPresenceStatus.ONLINE,
                UserPresenceStatus.OFFLINE,
                UserPresenceStatus.OFFLINE
            ),
            sorted.map { it.status }
        )
        assertTrue(sorted.none { it.displayName.contains("@") })
        assertTrue(sorted.none { it.playerId == "self" })
    }

    @Test
    fun mergeLanAndRemotePrefersLanDeduplicatesAndRespectsFilter() {
        val now = 50_000_000L
        val lan = listOf(
            DiscoveredLanPeer("lan-1", "Mateo G.", "192.168.1.10:48787", lastSeenMs = now - 5_000L)
        )
        val remote = listOf(
            PresenceUser("rem-dup", "Mateo G.", "PE", UserPresenceStatus.ONLINE, now - 1_000L),
            PresenceUser("rem-off", "Carlos P.", "CO", UserPresenceStatus.OFFLINE, now - 30 * 60_000L),
            PresenceUser("rem-on", "Beatriz S.", "CL", UserPresenceStatus.ONLINE, now - 15_000L)
        )
        val all = LivePresencePolicy.mergeLanAndRemote(lan, remote, now, filter = PresenceListFilter.ALL)
        assertEquals(listOf("Beatriz S.", "Mateo G.", "Carlos P."), all.map { it.displayName })
        assertTrue(all.first { it.displayName == "Mateo G." }.isLanLocal)

        val onlineOnly = LivePresencePolicy.mergeLanAndRemote(lan, remote, now, filter = PresenceListFilter.ONLINE)
        assertEquals(listOf("Beatriz S.", "Mateo G."), onlineOnly.map { it.displayName })

        val lanFallback = LivePresencePolicy.mergeLanAndRemote(lan, emptyList(), now, filter = PresenceListFilter.ALL)
        assertEquals(listOf("Mateo G."), lanFallback.map { it.displayName })
        assertTrue(lanFallback.single().isLanLocal)
    }

    @Test
    fun presenceListHonorsLimitOf50() {
        val now = 50_000_000L
        val many = (1..75).map { idx ->
            PresenceUser("player_$idx", "Jugador $idx Test", "PE", lastSeenMs = now - idx * 5_000L)
        }
        val result = LivePresencePolicy.sanitizeAndSortUsers(many, nowMs = now)
        assertEquals(50, result.size)
    }
}
