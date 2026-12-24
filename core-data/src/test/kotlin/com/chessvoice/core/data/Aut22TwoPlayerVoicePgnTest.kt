package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.chess.ClockTimeSystem
import com.chessvoice.core.chess.PieceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut22TwoPlayerVoicePgnTest {

    @Test
    fun autoOnVoiceMoveSwitchesClockAndAddsIncrementWhileManualTapDoesNot() {
        val fischer = ClockPreset.ALL.first { it.id == "3+2" }
        val baseClock = ChessClockState(preset = fischer, settings = com.chessvoice.core.chess.ClockSettings(timeSystem = ClockTimeSystem.FISCHER))
            .startIfReady(nowMs = 1_000L)

        // 1. AUTO_ON_VOICE_MOVE: cambia turno del reloj y aplica incremento +2 s
        val autoState = TwoPlayerMatchState(clockSwitchMode = ClockSwitchMode.AUTO_ON_VOICE_MOVE)
        val res1 = TwoPlayerMatchEngine.applyMoveInput(autoState, baseClock, "e4", nowMs = 6_000L)
        assertTrue(res1 is TwoPlayerApplyOutcome.Applied)
        res1 as TwoPlayerApplyOutcome.Applied
        assertTrue(res1.clockSwitched)
        assertEquals(ClockSide.BLACK, res1.clock.activeSide)
        assertEquals(180_000L - 5_000L + 2_000L, res1.clock.whiteRemainingMs)
        assertEquals(1, res1.clock.whiteMoves)
        assertEquals("e4", res1.san)

        // 2. MANUAL_TAP: anota la jugada pero NO toca el reloj
        val manualState = res1.state.copy(clockSwitchMode = ClockSwitchMode.MANUAL_TAP)
        val res2 = TwoPlayerMatchEngine.applyMoveInput(manualState, res1.clock, "caballo efe seis", nowMs = 10_000L)
        assertTrue(res2 is TwoPlayerApplyOutcome.Applied)
        res2 as TwoPlayerApplyOutcome.Applied
        assertFalse(res2.clockSwitched)
        assertEquals(ClockSide.BLACK, res2.clock.activeSide)
        assertEquals(0, res2.clock.blackMoves)
        assertEquals("Nf6", res2.san)
    }

    @Test
    fun illegalMoveAndPendingPromotionNeverAdvanceClock() {
        val clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "5+3" }).startIfReady(nowMs = 1_000L)
        val state = TwoPlayerMatchState(clockSwitchMode = ClockSwitchMode.AUTO_ON_VOICE_MOVE)

        val illegal = TwoPlayerMatchEngine.applyMoveInput(state, clock, "Ke5", nowMs = 5_000L)
        assertTrue(illegal is TwoPlayerApplyOutcome.Illegal)
        assertEquals(ClockPhase.RUNNING, clock.phase)
        assertEquals(ClockSide.WHITE, clock.activeSide)

        // Promoción pendiente: tampoco cambia reloj hasta elegir pieza explícita
        val promoState = TwoPlayerMatchState(
            initialFen = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1",
            clockSwitchMode = ClockSwitchMode.AUTO_ON_VOICE_MOVE
        )
        val promoOut = TwoPlayerMatchEngine.applyMoveInput(promoState, clock, "a7a8", nowMs = 5_000L)
        // Nota: UCI a7a8 sin sufijo es ambiguo por 4 promociones
        assertTrue(promoOut is TwoPlayerApplyOutcome.PromotionRequired)
        promoOut as TwoPlayerApplyOutcome.PromotionRequired
        val chosen = promoOut.candidates.first { it.promotion == PieceType.QUEEN }
        val resolved = TwoPlayerMatchEngine.applyResolvedMove(promoState, clock, promoState.currentBoard, chosen, nowMs = 6_000L)
        assertTrue(resolved is TwoPlayerApplyOutcome.Applied)
        resolved as TwoPlayerApplyOutcome.Applied
        assertEquals("a8=Q+", resolved.san)
        assertTrue(resolved.clockSwitched)
    }

    @Test
    fun undoEditExportPgnAndSavedGameRecordRoundTripWork() {
        var clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "10+0" })
        var state = TwoPlayerMatchState(clockSwitchMode = ClockSwitchMode.AUTO_ON_VOICE_MOVE)
        val r1 = TwoPlayerMatchEngine.applyMoveInput(state, clock, "e4", 1_000L) as TwoPlayerApplyOutcome.Applied
        state = r1.state; clock = r1.clock
        val r2 = TwoPlayerMatchEngine.applyMoveInput(state, clock, "e5", 2_000L) as TwoPlayerApplyOutcome.Applied
        state = r2.state; clock = r2.clock

        // Editar última jugada sin alterar reloj
        val edited = TwoPlayerMatchEngine.replaceLastMove(state, clock, "c5", 3_000L) as TwoPlayerApplyOutcome.Applied
        state = edited.state
        assertEquals("c5", state.moves.last().san)
        assertFalse(edited.clockSwitched)

        // Deshacer
        val undone = TwoPlayerMatchEngine.undoLastMove(state)
        assertEquals(1, undone.moves.size)

        // Cerrar con 1-0 y exportar PGN
        val closed = TwoPlayerMatchEngine.closeWithResult(state, TwoPlayerMatchResult.WHITE_WIN)
        val pgn = TwoPlayerMatchEngine.exportPgn(closed, "10+0", dateStr = "2026.12.24")
        assertTrue(pgn.contains("""[Date "2026.12.24"]"""))
        assertTrue(pgn.contains("""[TimeControl "10+0"]"""))
        assertTrue(pgn.contains("""[ClockMode "AUTO_ON_VOICE_MOVE"]"""))
        assertTrue(pgn.contains("""[Result "1-0"]"""))
        assertTrue(pgn.contains("1. e4 c5 1-0"))

        val record = TwoPlayerMatchEngine.toSavedGameRecord(closed, clock, id = "tp_test", dateStr = "2026.12.24")
        val restored = record.snapshot.restoreGame().getOrThrow()
        assertEquals(2, restored.history.size)
        assertEquals("c5", restored.history.last().san)
    }
}
