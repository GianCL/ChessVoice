package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.BlindfoldSessionState
import com.chessvoice.core.data.BlindfoldTapPolicy
import com.chessvoice.core.data.BlindfoldTapResolution
import com.chessvoice.core.data.BlindfoldVisibilityMode
import com.chessvoice.core.data.ChallengeModeProposal
import com.chessvoice.core.data.TwoPlayerInputMode
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchState
import com.chessvoice.core.data.LocalPlayerSide
import com.chessvoice.core.data.TwoPlayerSquareTapOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut67BlindfoldTapTest {

    @Test
    fun blindfoldOnlineTapAdvancesOnLegalMoveAndNeverExposesLegalTargets() {
        val state = TwoPlayerMatchState(
            localSide = LocalPlayerSide.BOTH,
            blindfoldEnabled = true
        )
        val clock = ChessClockState()

        // Primer toque en e2: selecciona e2 pero legalTargets DEBE ser emptySet()
        val sel = TwoPlayerMatchEngine.handleSquareTap(state, clock, null, Square.parse("e2")!!, 1_000L)
        assertTrue(sel is TwoPlayerSquareTapOutcome.Selected)
        assertTrue((sel as TwoPlayerSquareTapOutcome.Selected).legalTargets.isEmpty())

        // Incluso tocar una casilla vacía (a5) en modo a ciegas permite selección sin filtrar piezas
        val emptySel = TwoPlayerMatchEngine.handleSquareTap(state, clock, null, Square.parse("a5")!!, 1_100L)
        assertTrue(emptySel is TwoPlayerSquareTapOutcome.Selected)
        assertTrue((emptySel as TwoPlayerSquareTapOutcome.Selected).legalTargets.isEmpty())

        // Segundo toque legal e2->e4 avanza el tablero y cambia turno
        val mv = TwoPlayerMatchEngine.handleSquareTap(state, clock, Square.parse("e2")!!, Square.parse("e4")!!, 1_200L)
        assertTrue(mv is TwoPlayerSquareTapOutcome.MoveOutcome)
        val applied = (mv as TwoPlayerSquareTapOutcome.MoveOutcome).outcome
        assertTrue(applied is com.chessvoice.core.data.TwoPlayerApplyOutcome.Applied)
        val next = (applied as com.chessvoice.core.data.TwoPlayerApplyOutcome.Applied).state
        assertEquals(listOf("e4"), next.moves.map { it.san })
        assertEquals(Color.BLACK, next.sideToMove)
    }

    @Test
    fun blindfoldDinoTapCountsIllegalAttemptsUpToLimitWithoutChangingTurn() {
        val board = ChessBoard.initial()
        var session = BlindfoldSessionState(
            visibilityMode = BlindfoldVisibilityMode.HIDDEN,
            maxIllegalMoves = 3
        )

        // Tres intentos ilegales (e2->e5) NO alteran el turno y cierran la partida al llegar a 3/3
        repeat(3) { idx ->
            val sel = BlindfoldTapPolicy.handleTap(board, null, Square.parse("e2")!!)
            assertTrue(sel is BlindfoldTapResolution.Selected)
            val err = BlindfoldTapPolicy.handleTap(board, Square.parse("e2")!!, Square.parse("e5")!!)
            assertTrue(err is BlindfoldTapResolution.IllegalAttempt)
            assertEquals(Color.WHITE, board.sideToMove)
            session = session.onIllegalMove((err as BlindfoldTapResolution.IllegalAttempt).reasonEs, plyAtOccurrence = 0)
            assertEquals(idx + 1, session.illegalMovesCount)
        }
        assertTrue(session.finished)
        assertTrue(session.illegalMovesCount >= session.maxIllegalMoves)
        assertEquals(3, session.illegalMoveHistory.size)

        // Jugada legal (e2->e4) sí resuelve
        val ok = BlindfoldTapPolicy.handleTap(board, Square.parse("e2")!!, Square.parse("e4")!!)
        assertTrue(ok is BlindfoldTapResolution.LegalMove)
        assertEquals("e2e4", (ok as BlindfoldTapResolution.LegalMove).move.toUci())
    }

    @Test
    fun challengeModeProposalEncodesAndDecodesBlindfoldStrictBackwardsCompatibly() {
        val strict = ChallengeModeProposal(
            inputMode = TwoPlayerInputMode.SCORE_BOARD,
            blindfoldEnabled = true,
            officialTournament = false,
            epoch = 5L,
            blindfoldStrict = true
        )
        val decoded = ChallengeModeProposal.decode(strict.encode())
        assertTrue(decoded != null)
        assertTrue(decoded!!.blindfoldStrict)
        assertTrue(decoded.blindfoldEnabled)
        assertTrue(decoded.labelEs.contains("A ciegas pactado"))

        // Compatibilidad con payloads antiguos de 4 partes
        val legacy = ChallengeModeProposal.decode("MODE:VOICE|1|0|2")
        assertTrue(legacy != null)
        assertTrue(legacy!!.blindfoldEnabled)
        assertFalse(legacy.blindfoldStrict)
    }

    @Test
    fun revealBoardOnGameOverExposesPiecesOnlyWhenFinished() {
        val active = TwoPlayerMatchState(blindfoldEnabled = true, revealBoardOnGameOver = true)
        assertTrue(TwoPlayerMatchEngine.shouldHideBoardPieces(active, isReviewingHistory = false))
        assertFalse(TwoPlayerMatchEngine.shouldHideBoardPieces(active, isReviewingHistory = true))

        val finished = active.copy(result = com.chessvoice.core.data.TwoPlayerMatchResult.WHITE_WIN)
        assertFalse(TwoPlayerMatchEngine.shouldHideBoardPieces(finished, isReviewingHistory = false))
    }
}
