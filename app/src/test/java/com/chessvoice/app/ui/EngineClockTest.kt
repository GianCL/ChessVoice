package com.chessvoice.app.ui

import com.chessvoice.core.chess.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class EngineClockTest {
    @Test fun subTickMovesChargeOnlyTheirMoverAndClampAtZero() {
        val start = ClockUiState(1000L, 500L)
        val whiteMoved = start.charge(Color.WHITE, 80L)
        val blackMoved = whiteMoved.charge(Color.BLACK, 100L)
        assertEquals(ClockUiState(920L, 400L), blackMoved)
        assertEquals(blackMoved, blackMoved.charge(Color.WHITE, -100L))
        assertEquals(ClockUiState(920L, 0L), blackMoved.charge(Color.BLACK, 700L))
    }
}
