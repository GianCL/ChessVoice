package com.chessvoice.core.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SimpleChessClockStateTest {

    @Test
    fun presetsContainAllSixRequiredTimeControls() {
        assertEquals(
            listOf("3+0", "3+2", "5+0", "5+3", "10+0", "15+10"),
            ClockPreset.ALL.map { it.label }
        )
    }

    @Test
    fun tapSwitchesTurnCountsMovesAndAddsFischerIncrement() {
        val preset = ClockPreset.ALL.first { it.id == "3+2" }
        var clock = ChessClockState(preset = preset)
        assertEquals(ClockPhase.READY, clock.phase)

        // Primer toque (blancas) arranca el reloj de negras
        clock = clock.tapSide(ClockSide.WHITE, nowMs = 1_000L)
        assertEquals(ClockPhase.RUNNING, clock.phase)
        assertEquals(ClockSide.BLACK, clock.activeSide)

        // Negras piensan 5 s y tocan -> pierden 5 s, ganan +2 s incremento, 1 jugada, turno blancas
        clock = clock.tapSide(ClockSide.BLACK, nowMs = 6_000L)
        assertEquals(ClockSide.WHITE, clock.activeSide)
        assertEquals(180_000L - 5_000L + 2_000L, clock.blackRemainingMs)
        assertEquals(1, clock.blackMoves)
        assertEquals(0, clock.whiteMoves)

        // Tocar el lado inactivo no hace nada
        val unchanged = clock.tapSide(ClockSide.BLACK, nowMs = 7_000L)
        assertEquals(clock, unchanged)
    }

    @Test
    fun tickFlagsCleanlyAtZeroAndPauseResumePreservesTime() {
        val preset = ClockPreset.ALL.first { it.id == "3+0" }
        var clock = ChessClockState(preset = preset).tapSide(ClockSide.BLACK, nowMs = 1_000L)
        assertEquals(ClockSide.WHITE, clock.activeSide)

        // Pausa tras 10 s y 5 min en segundo plano -> no descuenta tiempo pausado
        clock = clock.pauseOnLifecycle(nowMs = 11_000L)
        assertEquals(ClockPhase.PAUSED, clock.phase)
        assertEquals(170_000L, clock.whiteRemainingMs)
        clock = clock.tick(nowMs = 311_000L)
        assertEquals(170_000L, clock.whiteRemainingMs)

        // Reanudar y dejar correr hasta agotar los 170 s restantes -> FLAGGED en 0 ms
        clock = clock.togglePause(nowMs = 311_000L)
        assertEquals(ClockPhase.RUNNING, clock.phase)
        clock = clock.tick(nowMs = 490_000L)
        assertEquals(ClockPhase.FLAGGED, clock.phase)
        assertEquals(ClockSide.WHITE, clock.flaggedSide)
        assertEquals(0L, clock.whiteRemainingMs)
        assertEquals("0.0", ChessClockState.formatRemainingMs(0L))

        // Reset y silencio
        val reset = clock.toggleMuted().reset()
        assertEquals(ClockPhase.READY, reset.phase)
        assertNull(reset.flaggedSide)
        assertEquals(180_000L, reset.whiteRemainingMs)
        assertEquals(true, reset.muted)
    }
}
