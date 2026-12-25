package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessClockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut32HotfixRegressionTest {

    @Test
    fun emptyAndOutOfRangeReplay_neverThrowsAndKeepsAut32FeaturesIntact() {
        val emptyReplay = GameReplayState().syncToTotal(0)
        assertEquals(0, emptyReplay.currentPly)
        assertEquals(0, emptyReplay.totalPlies)
        assertFalse(emptyReplay.isReviewing)
        assertFalse(emptyReplay.togglePlay().isPlaying)
        assertEquals(0, emptyReplay.jumpTo(99).currentPly)
        assertEquals(0, emptyReplay.jumpTo(-5).currentPly)
        assertEquals(0, emptyReplay.stepBack().currentPly)
        assertEquals(0, emptyReplay.stepForward().currentPly)

        val (emptyBoard, emptyMove) = SanReplayHelper.boardAndLastMoveAt(emptyList(), 5)
        assertEquals(ChessBoard.INITIAL_FEN, emptyBoard.toFen())
        assertNull(emptyMove)

        val state = TwoPlayerMatchState(blindfoldEnabled = true, revealBoardOnGameOver = true)
        assertNull(state.lastMove)
        assertNull(state.lastMoveAtPly(0))
        assertNull(state.lastMoveAtPly(42))

        val afterE4 = (TwoPlayerMatchEngine.applyMoveInput(state, ChessClockState(), "e4", 1_000L) as TwoPlayerApplyOutcome.Applied).state
        assertTrue(TwoPlayerMatchEngine.shouldHideBoardPieces(afterE4, isReviewingHistory = false))
        assertFalse(TwoPlayerMatchEngine.shouldHideBoardPieces(afterE4, isReviewingHistory = true))

        val resigned = TwoPlayerMatchEngine.resign(afterE4, LocalPlayerSide.WHITE)
        assertEquals(TwoPlayerMatchResult.BLACK_WIN, resigned.result)
        assertEquals("e2e4", resigned.lastMove?.toUci())
        assertEquals(1, resigned.moves.size)
        assertFalse(TwoPlayerMatchEngine.shouldHideBoardPieces(resigned, isReviewingHistory = false))
    }
}
