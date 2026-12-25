package com.chessvoice.app.ui.screens

import com.chessvoice.core.data.DinoTacticsMode
import com.chessvoice.core.data.DinoTacticsSessionState
import org.junit.Assert.assertEquals
import org.junit.Test

class Aut38DinoSolverUiTest {

    @Test
    fun `extractShortPuzzleGoal highlights mate or shortens cleanly`() {
        assertEquals("Mate en 1", extractShortPuzzleGoal("01. Mate en 1 con dama", "Mates"))
        assertEquals("Mate en 2", extractShortPuzzleGoal("#12 - Encuentra mate en 2", "Mates"))
        assertEquals("Ataque doble", extractShortPuzzleGoal("3. Ataque doble", "Estrategia"))
        assertEquals("Estrategia", extractShortPuzzleGoal("   ", "Estrategia"))
        val longTitle = extractShortPuzzleGoal("05. Combinación muy larga de desviación y clavada", "Táctica")
        assertEquals(true, longTitle.length <= 24)
    }

    @Test
    fun `resolveSolverTimerUrgency maps green amber coral bands`() {
        assertEquals(DinoTimerUrgency.CALM, resolveSolverTimerUrgency(60))
        assertEquals(DinoTimerUrgency.CALM, resolveSolverTimerUrgency(21))
        assertEquals(DinoTimerUrgency.WARN, resolveSolverTimerUrgency(20))
        assertEquals(DinoTimerUrgency.WARN, resolveSolverTimerUrgency(11))
        assertEquals(DinoTimerUrgency.URGENT, resolveSolverTimerUrgency(10))
        assertEquals(DinoTimerUrgency.URGENT, resolveSolverTimerUrgency(0))
    }

    @Test
    fun `resolveSolverFeedbackKind separates error success and info`() {
        val base = DinoTacticsSessionState(taskId = "t1", mode = DinoTacticsMode.COMPETITIVE, totalCount = 10)
        assertEquals(DinoSolverFeedbackKind.INFO, resolveSolverFeedbackKind(base))
        assertEquals(DinoSolverFeedbackKind.ERROR, resolveSolverFeedbackKind(base.copy(errorResetTriggered = true)))
        assertEquals(DinoSolverFeedbackKind.ERROR, resolveSolverFeedbackKind(base.copy(finished = true, livesLeft = 0)))
        assertEquals(DinoSolverFeedbackKind.ERROR, resolveSolverFeedbackKind(base.copy(lastFeedbackEs = "Fallaste. Vuelves al #1.")))
        assertEquals(DinoSolverFeedbackKind.SUCCESS, resolveSolverFeedbackKind(base.copy(finished = true, livesLeft = 2)))
        assertEquals(DinoSolverFeedbackKind.SUCCESS, resolveSolverFeedbackKind(base.copy(lastFeedbackEs = "¡Excelente jugada!")))
    }
}
