package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut26TwoPlayerTouchBoardTest {

    @Test
    fun touchMoveOriginDestinationAndLastMoveHighlightWorkAndAdvanceClock() {
        val fischer = ClockPreset.ALL.first { it.id == "3+2" }
        val clock = ChessClockState(
            preset = fischer,
            settings = com.chessvoice.core.chess.ClockSettings(timeSystem = com.chessvoice.core.chess.ClockTimeSystem.FISCHER)
        ).startIfReady(nowMs = 1_000L)
        var state = TwoPlayerMatchState(clockSwitchMode = ClockSwitchMode.AUTO_ON_VOICE_MOVE)
        assertNull(state.lastMove)

        // Tocar casilla vacía o pieza rival no selecciona
        assertTrue(TwoPlayerMatchEngine.handleSquareTap(state, clock, null, Square.parse("e4")!!, 1_500L) is TwoPlayerSquareTapOutcome.Deselected)
        assertTrue(TwoPlayerMatchEngine.handleSquareTap(state, clock, null, Square.parse("e7")!!, 1_500L) is TwoPlayerSquareTapOutcome.Deselected)

        // Seleccionar peón blanco e2 -> ofrece e3 y e4
        val sel = TwoPlayerMatchEngine.handleSquareTap(state, clock, null, Square.parse("e2")!!, 2_000L)
        assertTrue(sel is TwoPlayerSquareTapOutcome.Selected)
        sel as TwoPlayerSquareTapOutcome.Selected
        assertEquals(setOf(Square.parse("e3")!!, Square.parse("e4")!!), sel.legalTargets)

        // Tocar destino legal e4 -> aplica jugada, actualiza lastMove y cambia reloj (+2s)
        val moved = TwoPlayerMatchEngine.handleSquareTap(state, clock, sel.square, Square.parse("e4")!!, 5_000L)
        assertTrue(moved is TwoPlayerSquareTapOutcome.MoveOutcome)
        val applied = (moved as TwoPlayerSquareTapOutcome.MoveOutcome).outcome as TwoPlayerApplyOutcome.Applied
        state = applied.state
        assertEquals("e4", applied.san)
        assertTrue(applied.clockSwitched)
        assertEquals(ClockSide.BLACK, applied.clock.activeSide)
        assertNotNull(state.lastMove)
        assertEquals("e2e4", state.lastMove!!.toUci())

        // Tocar otra pieza propia con una seleccionada cambia la selección limpiamente
        val reSel = TwoPlayerMatchEngine.handleSquareTap(state, applied.clock, Square.parse("e7")!!, Square.parse("g8")!!, 6_000L)
        assertTrue(reSel is TwoPlayerSquareTapOutcome.Selected)
        assertEquals(Square.parse("g8")!!, (reSel as TwoPlayerSquareTapOutcome.Selected).square)

        // Tocar misma casilla deselecciona
        assertTrue(
            TwoPlayerMatchEngine.handleSquareTap(state, applied.clock, Square.parse("g8")!!, Square.parse("g8")!!, 6_500L)
                is TwoPlayerSquareTapOutcome.Deselected
        )
    }

    @Test
    fun touchPromotionReturnsPromotionRequiredWithoutAdvancingClock() {
        val clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "5+3" }).startIfReady(nowMs = 1_000L)
        val state = TwoPlayerMatchState(
            initialFen = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1",
            clockSwitchMode = ClockSwitchMode.AUTO_ON_VOICE_MOVE
        )
        val tap = TwoPlayerMatchEngine.handleSquareTap(
            state = state,
            clock = clock,
            selectedSquare = Square.parse("a7")!!,
            tappedSquare = Square.parse("a8")!!,
            nowMs = 3_000L
        )
        assertTrue(tap is TwoPlayerSquareTapOutcome.MoveOutcome)
        val out = (tap as TwoPlayerSquareTapOutcome.MoveOutcome).outcome
        assertTrue(out is TwoPlayerApplyOutcome.PromotionRequired)
        out as TwoPlayerApplyOutcome.PromotionRequired
        assertEquals(4, out.candidates.size)

        val queen = out.candidates.first { it.promotion == PieceType.QUEEN }
        val resolved = TwoPlayerMatchEngine.applyResolvedMove(state, clock, state.currentBoard, queen, 4_000L) as TwoPlayerApplyOutcome.Applied
        assertEquals("a8=Q+", resolved.san)
        assertTrue(resolved.clockSwitched)
        assertFalse(resolved.state.moves.isEmpty())
    }
}
