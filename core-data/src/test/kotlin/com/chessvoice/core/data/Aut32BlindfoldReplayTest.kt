package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessClockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut32BlindfoldReplayTest {

    @Test
    fun blindfold2p_hidesPiecesDuringPlayAndRevealsOnReviewOrGameOver() {
        val base = TwoPlayerMatchState(blindfoldEnabled = true, revealBoardOnGameOver = true)
        assertTrue(TwoPlayerMatchEngine.shouldHideBoardPieces(base, isReviewingHistory = false))
        assertFalse(TwoPlayerMatchEngine.shouldHideBoardPieces(base, isReviewingHistory = true))

        val afterE4 = (TwoPlayerMatchEngine.applyMoveInput(base, ChessClockState(), "e4", 1_000L) as TwoPlayerApplyOutcome.Applied).state
        val afterE5 = (TwoPlayerMatchEngine.applyMoveInput(afterE4, ChessClockState(), "e5", 2_000L) as TwoPlayerApplyOutcome.Applied).state
        assertTrue(TwoPlayerMatchEngine.shouldHideBoardPieces(afterE5, isReviewingHistory = false))

        // Tras abandono (`RESIGN`), conserva planilla y `lastMove` y revela si `revealBoardOnGameOver == true`
        val resignedReveal = TwoPlayerMatchEngine.resign(afterE5, LocalPlayerSide.WHITE)
        assertEquals(TwoPlayerMatchResult.BLACK_WIN, resignedReveal.result)
        assertEquals(2, resignedReveal.moves.size)
        assertEquals("e7e5", resignedReveal.lastMove?.toUci())
        assertEquals("e2e4", resignedReveal.lastMoveAtPly(1)?.toUci())
        assertFalse(TwoPlayerMatchEngine.shouldHideBoardPieces(resignedReveal, isReviewingHistory = false))

        // En modo estricto (`revealBoardOnGameOver == false`), sigue oculto tras terminar salvo al reproducir
        val resignedStrict = resignedReveal.copy(revealBoardOnGameOver = false)
        assertTrue(TwoPlayerMatchEngine.shouldHideBoardPieces(resignedStrict, isReviewingHistory = false))
        assertFalse(TwoPlayerMatchEngine.shouldHideBoardPieces(resignedStrict, isReviewingHistory = true))

        // Con blindfold apagado, nunca oculta
        assertFalse(TwoPlayerMatchEngine.shouldHideBoardPieces(base.copy(blindfoldEnabled = false), isReviewingHistory = false))
    }

    @Test
    fun gameReplayState_navigatesAndSanReplayRestoresBoardAndLastMove() {
        val moves = listOf("e4", "e5", "Nf3", "Nc6", "Bb5")
        var r = GameReplayState().syncToTotal(moves.size)
        assertEquals(5, r.currentPly)
        assertEquals(5, r.totalPlies)
        assertFalse(r.isReviewing)

        r = r.stepStart()
        assertEquals(0, r.currentPly)
        assertTrue(r.isReviewing)
        assertFalse(r.canStepBack)
        assertTrue(r.canStepForward)

        r = r.stepForward()
        assertEquals(1, r.currentPly)
        r = r.jumpTo(3)
        assertEquals(3, r.currentPly)
        r = r.stepBack()
        assertEquals(2, r.currentPly)

        // Si llega una nueva semijugada mientras se revisa, no salta el cursor
        r = r.syncToTotal(6)
        assertEquals(2, r.currentPly)
        assertEquals(6, r.totalPlies)
        assertTrue(r.isReviewing)

        // Play/tick hasta el final y auto-pausa
        r = r.jumpTo(4).togglePlay()
        assertTrue(r.isPlaying && r.isReviewing)
        r = r.tickAdvance()
        assertEquals(5, r.currentPly)
        assertTrue(r.isPlaying)
        r = r.tickAdvance()
        assertEquals(6, r.currentPly)
        assertFalse(r.isPlaying)
        assertFalse(r.isReviewing)

        val (b0, m0) = SanReplayHelper.boardAndLastMoveAt(moves, 0)
        assertEquals(ChessBoard.INITIAL_FEN, b0.toFen())
        assertNull(m0)

        val (_, m1) = SanReplayHelper.boardAndLastMoveAt(moves, 1)
        assertEquals("e2e4", m1?.toUci())
        val (b5, m5) = SanReplayHelper.boardAndLastMoveAt(moves, 5)
        assertNotNull(b5)
        assertEquals("f1b5", m5?.toUci())
    }
}
