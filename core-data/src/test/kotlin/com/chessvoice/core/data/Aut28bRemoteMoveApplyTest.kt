package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut28bRemoteMoveApplyTest {

    @Test
    fun remoteMoveAppliesToBoardScoresheetAndClockAndResetClearsSession() {
        val baseClock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "10+0" })
        val initState = TwoPlayerMatchState(clockSwitchMode = ClockSwitchMode.AUTO_ON_VOICE_MOVE)

        // 1. Jugada local e2->e4
        val localOut = TwoPlayerMatchEngine.applyMoveInput(initState, baseClock, "e4", nowMs = 1_000L) as TwoPlayerApplyOutcome.Applied
        assertEquals(1, localOut.state.moves.size)
        assertEquals(ClockSide.BLACK, localOut.clock.activeSide)

        // 2. Jugada remota e5 recibida por LAN -> actualiza tablero, planilla y reloj sin bucle
        val remoteOut = TwoPlayerMatchEngine.applyRemoteMoveEvent(
            state = localOut.state,
            clock = localOut.clock,
            moveUci = "e7e5",
            moveSan = "e5",
            remoteWhiteClockMs = 600_000L,
            remoteBlackClockMs = 594_000L,
            nowMs = 7_000L
        )
        assertTrue(remoteOut is TwoPlayerApplyOutcome.Applied)
        remoteOut as TwoPlayerApplyOutcome.Applied
        assertEquals(2, remoteOut.state.moves.size)
        assertEquals(listOf("e4", "e5"), remoteOut.state.moves.map { it.san })
        assertNotNull(remoteOut.state.lastMove)
        assertEquals("e7e5", remoteOut.state.lastMove!!.toUci())
        assertEquals(ClockSide.WHITE, remoteOut.clock.activeSide)
        assertEquals(ClockPhase.RUNNING, remoteOut.clock.phase)
        assertEquals(600_000L, remoteOut.clock.whiteRemainingMs)
        assertEquals(594_000L, remoteOut.clock.blackRemainingMs)
        assertEquals(1, remoteOut.clock.blackMoves)

        // 3. Jugada remota ilegal no corrompe el estado ni el reloj
        val illegal = TwoPlayerMatchEngine.applyRemoteMoveEvent(
            state = remoteOut.state,
            clock = remoteOut.clock,
            moveUci = "e1e8",
            moveSan = "Ke8",
            remoteWhiteClockMs = 1L,
            remoteBlackClockMs = 1L,
            nowMs = 8_000L
        )
        assertTrue(illegal is TwoPlayerApplyOutcome.Illegal)
        assertEquals(2, remoteOut.state.moves.size)

        // 4. RESET limpia planilla, lastMove y reloj conservando el bando asignado
        val withSide = remoteOut.state.copy(localSide = LocalPlayerSide.BLACK)
        val resetState = TwoPlayerMatchEngine.resetMatch(withSide)
        val resetClock = remoteOut.clock.reset()
        assertTrue(resetState.moves.isEmpty())
        assertNull(resetState.lastMove)
        assertEquals(LocalPlayerSide.BLACK, resetState.localSide)
        assertEquals(ClockPhase.READY, resetClock.phase)
        assertEquals(600_000L, resetClock.whiteRemainingMs)
        assertEquals(600_000L, resetClock.blackRemainingMs)
    }

    @Test
    fun sideAssignmentSwapsColorsAndBlocksOutOfTurnTapsInLinkedMatch() {
        val clock = ChessClockState(preset = ClockPreset.ALL.first { it.id == "10+0" })
        val blackState = TwoPlayerMatchState(localSide = LocalPlayerSide.BLACK)
        assertEquals(LocalPlayerSide.WHITE, LocalPlayerSide.BLACK.opposite())
        assertEquals(LocalPlayerSide.BLACK, LocalPlayerSide.WHITE.opposite())
        assertFalse(blackState.localSide.canMoveNow(com.chessvoice.core.chess.Color.WHITE))

        // Si soy Negras y toca Blancas -> bloqueo claro fuera de turno
        val outOfTurn = TwoPlayerMatchEngine.handleSquareTap(blackState, clock, null, Square.parse("e2")!!, 1_000L)
        assertTrue(outOfTurn is TwoPlayerSquareTapOutcome.MoveOutcome)
        val err = (outOfTurn as TwoPlayerSquareTapOutcome.MoveOutcome).outcome
        assertTrue(err is TwoPlayerApplyOutcome.Illegal)
        assertTrue((err as TwoPlayerApplyOutcome.Illegal).reason.contains("Turno del par"))

        // Cambiar colores -> ahora soy Blancas y sí puedo seleccionar e2
        val swapped = TwoPlayerMatchEngine.swapLocalSide(blackState)
        assertEquals(LocalPlayerSide.WHITE, swapped.localSide)
        val allowed = TwoPlayerMatchEngine.handleSquareTap(swapped, clock, null, Square.parse("e2")!!, 2_000L)
        assertTrue(allowed is TwoPlayerSquareTapOutcome.Selected)
    }
}
