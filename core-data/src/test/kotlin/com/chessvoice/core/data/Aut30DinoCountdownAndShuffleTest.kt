package com.chessvoice.core.data

import com.chessvoice.core.chess.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class Aut30DinoCountdownAndShuffleTest {

    private fun sampleDeck(count: Int = 5): List<DinoExercise> =
        (1..count).map { idx ->
            DinoExercise(
                index = idx,
                title = "Ej $idx",
                fen = "8/8/8/8/8/8/4K3/4k3 w - - 0 1",
                sideToMove = Color.WHITE,
                solutionUci = listOf("e2e3"),
                solutionSan = listOf("Ke3"),
                commentEs = ""
            )
        }

    @Test
    fun timeoutWithThreeLivesDropsToTwoAndRetriesSameExercise() {
        val deck = sampleDeck(5)
        val prevFirstId = deck.first().index
        var session = DinoTacticsSessionState(
            taskId = "task_demo",
            mode = DinoTacticsMode.COMPETITIVE,
            totalCount = deck.size,
            currentIndex = 2,
            maxCompletedCount = 2,
            livesLeft = 3
        )

        // Avanzar 60 s exactos
        session = session.addElapsed(60_000L)
        assertEquals(60_000L, session.elapsedMs)
        assertEquals(0L, session.exerciseRemainingMs)

        val afterTimeout = session.onExerciseTimeout()
        assertEquals(2, afterTimeout.livesLeft)
        assertEquals("Debe mantenerse en el mismo ejercicio 2 para reintentar", 2, afterTimeout.currentIndex)
        assertEquals(60_000L, afterTimeout.elapsedMs) // el tiempo total NO se reinicia
        assertEquals(DinoTacticsSessionState.COMPETITIVE_EXERCISE_TIME_LIMIT_MS, afterTimeout.exerciseRemainingMs)
        assertFalse(afterTimeout.errorResetTriggered)
        assertFalse(afterTimeout.finished)
        assertTrue(afterTimeout.lastFeedbackEs.contains("Tiempo agotado", ignoreCase = true))

        val reshuffled = DinoTacticsSessionState.shuffleAvoidingSameFirst(
            exercises = deck,
            previousFirstIndex = prevFirstId,
            random = Random(42)
        )
        assertEquals(deck.size, reshuffled.size)
        assertNotEquals(prevFirstId, reshuffled.first().index)
    }

    @Test
    fun timeoutWithOneLifeEndsRunAtZeroLives() {
        val session = DinoTacticsSessionState(
            taskId = "task_demo",
            mode = DinoTacticsMode.COMPETITIVE,
            totalCount = 5,
            currentIndex = 3,
            maxCompletedCount = 3,
            livesLeft = 1,
            elapsedMs = 95_000L,
            exerciseRemainingMs = 0L
        )

        val afterTimeout = session.onExerciseTimeout()
        assertEquals(0, afterTimeout.livesLeft)
        assertEquals(0L, afterTimeout.exerciseRemainingMs)
        assertTrue(afterTimeout.finished)
        assertEquals(3, afterTimeout.completedCount)
        assertEquals(95_000L, afterTimeout.elapsedMs)
    }

    @Test
    fun solvingExerciseResetsCountdownBackTo60Seconds() {
        val session = DinoTacticsSessionState(
            taskId = "task_demo",
            mode = DinoTacticsMode.COMPETITIVE,
            totalCount = 5,
            currentIndex = 0,
            maxCompletedCount = 0,
            livesLeft = 3,
            elapsedMs = 42_000L,
            exerciseRemainingMs = 18_000L
        )

        val solved = session.onExerciseSolved()
        assertEquals(1, solved.currentIndex)
        assertEquals(1, solved.completedCount)
        assertEquals(60_000L, solved.exerciseRemainingMs)
        assertEquals(42_000L, solved.elapsedMs)
    }

    @Test
    fun freeTrainingModeDoesNotCountDownExerciseTimer() {
        val session = DinoTacticsSessionState(
            taskId = "task_demo",
            mode = DinoTacticsMode.FREE_TRAINING,
            totalCount = 5
        )
        val after = session.addElapsed(75_000L)
        assertEquals(75_000L, after.elapsedMs)
        assertEquals(60_000L, after.exerciseRemainingMs)
        assertEquals(3, after.onExerciseTimeout().livesLeft)
    }
}
