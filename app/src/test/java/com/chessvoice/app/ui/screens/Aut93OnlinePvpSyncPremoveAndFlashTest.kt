package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.BlindfoldTapPolicy
import com.chessvoice.core.data.BlindfoldTapResolution
import com.chessvoice.core.data.LiveSpectatorPolicy
import com.chessvoice.core.data.OnlineChallengePvpPolicy
import com.chessvoice.core.data.OnlineClockSyncState
import com.chessvoice.core.data.OnlinePremove
import com.chessvoice.core.data.PremoveTapOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut93OnlinePvpSyncPremoveAndFlashTest {

    @Test
    fun disablesOneTapMoveInOnlinePvpSoSingleTapOnlySelects() {
        assertFalse(OnlineChallengePvpPolicy.shouldAllowOneTapMove())
        val board = ChessBoard.initial()
        // On h2->h4 / a2->a4 / g1->f3 / or a single-target piece (e.g. a pawn blocked to 1 move),
        // Online PvP must NEVER auto-move on the first tap.
        val singleTargetBoard = ChessBoard.fromFen("4k3/8/8/8/8/p7/P7/4K3 w - - 0 1").getOrThrow()
        val res = BlindfoldTapPolicy.handleTap(
            board = singleTargetBoard,
            selectedSquare = null,
            tappedSquare = Square.parse("e1")!!,
            allowOneTapWhenNonStrict = OnlineChallengePvpPolicy.shouldAllowOneTapMove()
        )
        assertTrue("Expected Selected, got $res", res is BlindfoldTapResolution.Selected)

        val e2 = Square.parse("e2")!!
        val e4 = Square.parse("e4")!!
        val firstTap = BlindfoldTapPolicy.handleTap(
            board = board,
            selectedSquare = null,
            tappedSquare = e2,
            allowOneTapWhenNonStrict = OnlineChallengePvpPolicy.shouldAllowOneTapMove()
        )
        assertTrue(firstTap is BlindfoldTapResolution.Selected)
        val secondTap = BlindfoldTapPolicy.handleTap(
            board = board,
            selectedSquare = e2,
            tappedSquare = e4,
            allowOneTapWhenNonStrict = OnlineChallengePvpPolicy.shouldAllowOneTapMove()
        )
        assertTrue(secondTap is BlindfoldTapResolution.LegalMove)
    }

    @Test
    fun premoveArmsExecutesWhenStillLegalAndCancelsSilentlyIfIllegal() {
        val boardAfterE4 = ChessBoard.initial().apply {
            val e4 = legalMoves().first { it.from.algebraic == "e2" && it.to.algebraic == "e4" }
            assertTrue(makeMove(e4))
        }
        // White wants to premove Nf3 while waiting for Black
        val g1 = Square.parse("g1")!!
        val f3 = Square.parse("f3")!!
        val sel = OnlineChallengePvpPolicy.handlePremoveTap(
            board = boardAfterE4,
            mySide = Color.WHITE,
            currentPremove = null,
            selectedSquare = null,
            tappedSquare = g1,
            isBlindfold = false
        )
        assertTrue(sel is PremoveTapOutcome.Selected)
        val armedRes = OnlineChallengePvpPolicy.handlePremoveTap(
            board = boardAfterE4,
            mySide = Color.WHITE,
            currentPremove = null,
            selectedSquare = g1,
            tappedSquare = f3,
            isBlindfold = false
        )
        assertTrue(armedRes is PremoveTapOutcome.Armed)
        val armed = (armedRes as PremoveTapOutcome.Armed).premove

        // Tapping premove square again clears it
        val cleared = OnlineChallengePvpPolicy.handlePremoveTap(
            board = boardAfterE4,
            mySide = Color.WHITE,
            currentPremove = armed,
            selectedSquare = null,
            tappedSquare = f3,
            isBlindfold = false
        )
        assertTrue(cleared is PremoveTapOutcome.Cleared)

        // When Black plays e5, Nf3 is still legal -> executes automatically
        val afterE5 = boardAfterE4.copy().apply {
            val e5 = legalMoves().first { it.from.algebraic == "e7" && it.to.algebraic == "e5" }
            assertTrue(makeMove(e5))
        }
        val valid = OnlineChallengePvpPolicy.validatePremoveForBoard(afterE5, Color.WHITE, armed)
        assertNotNull(valid)
        assertEquals("g1", valid!!.from.algebraic)
        assertEquals("f3", valid.to.algebraic)

        // If a premove becomes illegal (e.g. trying to move e2->e4 when pawn is blocked or absent), returns null silently
        val blockedBoard = ChessBoard.fromFen("4k3/8/8/8/4r3/8/4P3/4K3 w - - 0 1").getOrThrow()
        val illegalPm = OnlinePremove(from = Square.parse("e2")!!, to = Square.parse("e4")!!)
        assertNull(OnlineChallengePvpPolicy.validatePremoveForBoard(blockedBoard, Color.WHITE, illegalPm))
    }

    @Test
    fun authoritativeClockOffsetAndSmoothDisplayClocksStayConsistent() {
        // Device clock is 5,000 ms behind server clock; RTT is 200 ms (midpoint = 1,100)
        val offset = OnlineChallengePvpPolicy.computeClockOffsetMs(
            serverNowMs = 6_100L,
            reqStartMs = 1_000L,
            reqEndMs = 1_200L
        )
        assertEquals(5_000L, offset)

        val sync = OnlineClockSyncState(
            serverNowMs = 6_100L,
            clockOffsetMs = offset,
            turnStartedAtMs = 6_000L,
            whiteRemainingMsAtSync = 120_000L,
            blackRemainingMsAtSync = 115_000L,
            incrementMs = 2_000L,
            sideToMove = Color.WHITE,
            isRunning = true
        )
        // 1,500 ms later locally (localNow = 2,600 -> estimated serverNow = 7,600 -> elapsed = 1,600)
        val (w, b) = OnlineChallengePvpPolicy.computeDisplayClocks(sync, localNowMs = 2_600L)
        assertEquals(118_400L, w)
        assertEquals(115_000L, b)

        // When paused / not running, clocks freeze at synced values
        val (wf, bf) = OnlineChallengePvpPolicy.computeDisplayClocks(sync.copy(isRunning = false), localNowMs = 99_999L)
        assertEquals(120_000L, wf)
        assertEquals(115_000L, bf)
    }

    @Test
    fun optimisticChallengeButtonMarksImmediatelyAndRollsBackOnError() {
        val initial = emptySet<String>()
        val optimistic = LiveSpectatorPolicy.markPlayerChallengedOptimistic(initial, "player_42")
        assertTrue("player_42" in optimistic)
        val duplicateSafe = LiveSpectatorPolicy.markPlayerChallengedOptimistic(optimistic, "player_42")
        assertEquals(1, duplicateSafe.size)

        val rolledBack = LiveSpectatorPolicy.rollbackPlayerChallenged(optimistic, "player_42")
        assertFalse("player_42" in rolledBack)
        assertTrue(rolledBack.isEmpty())
    }
}
