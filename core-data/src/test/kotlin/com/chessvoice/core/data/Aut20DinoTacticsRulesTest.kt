package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut20DinoTacticsRulesTest {

    @Test
    fun competitiveModeRetriesSameExerciseWithoutResettingTimerAndBlocksHints() {
        var state = DinoTacticsSessionState(
            taskId = "task_60",
            mode = DinoTacticsMode.COMPETITIVE,
            totalCount = 60
        )
        assertEquals(3, state.livesLeft)
        assertFalse("Pistas deben estar bloqueadas en competitivo", state.canRequestHint())
        assertFalse(state.hintsAllowed)

        // Avanzar hasta el ejercicio #60 (índice 59) acumulando 08:00 (480,000 ms)
        repeat(59) {
            state = state.addElapsed(8_000L).onExerciseSolved()
        }
        assertEquals(59, state.currentIndex)
        assertEquals(59, state.completedCount)
        assertEquals(472_000L, state.elapsedMs)

        // Fallo en el ejercicio 60: pierde 1 vida, SE MANTIENE en el MISMO ejercicio y NO reinicia cronómetro
        state = state.addElapsed(8_000L).onWrongMove()
        assertEquals(2, state.livesLeft)
        assertEquals("Debe mantenerse en el mismo ejercicio para reintentar", 59, state.currentIndex)
        assertEquals("El cronómetro acumulativo NO debe reiniciarse", 480_000L, state.elapsedMs)
        assertEquals("El mejor progreso alcanzado debe conservarse", 59, state.completedCount)
        assertFalse(state.errorResetTriggered)
        assertFalse(state.finished)

        // Fallar 2 veces más agota vidas, guarda puntaje y finaliza la sesión
        state = state.addElapsed(5_000L).onWrongMove()
        assertEquals(1, state.livesLeft)
        assertEquals(59, state.currentIndex)
        assertEquals(485_000L, state.elapsedMs)
        state = state.addElapsed(5_000L).onWrongMove()
        assertEquals(0, state.livesLeft)
        assertTrue(state.finished)
        assertEquals(59, state.completedCount)
        assertEquals(490_000L, state.elapsedMs)
        val record = state.toTaskRecord(nickname = "Mateo")
        assertEquals(59, record.completedCount)
        assertEquals(0, record.livesLeft)
        assertEquals(490_000L, record.elapsedMs)
    }

    @Test
    fun freeTrainingAllowsHintsAndDoesNotResetToOne() {
        var state = DinoTacticsSessionState(
            taskId = "task_free",
            mode = DinoTacticsMode.FREE_TRAINING,
            totalCount = 10
        )
        assertTrue(state.canRequestHint())
        state = state.onExerciseSolved().onExerciseSolved()
        assertEquals(2, state.currentIndex)
        state = state.onWrongMove()
        assertEquals("Entrenamiento libre no regresa al ejercicio 1", 2, state.currentIndex)
        assertTrue(2 in state.wrongExerciseIndexes)
        assertEquals(3, state.livesLeft)
    }

    @Test
    fun rankingComparatorEnforcesProgressThenLivesThenTime() {
        val r60_3_820 = DinoTaskRecord("t1", "Ana", 60, 60, 3, 500_000L)
        val r60_2_530 = DinoTaskRecord("t1", "Luis", 60, 60, 2, 330_000L)
        val r60_3_700 = DinoTaskRecord("t1", "Eva", 60, 60, 3, 420_000L)
        val r59_3_100 = DinoTaskRecord("t1", "Max", 59, 60, 3, 60_000L)

        val sorted = listOf(r59_3_100, r60_2_530, r60_3_820, r60_3_700).sortedWith(DinoRankingComparator)
        assertEquals(listOf("Eva", "Ana", "Luis", "Max"), sorted.map { it.nickname })
        assertTrue("60/60 3 vidas 08:20 supera a 60/60 2 vidas 05:30", DinoRankingComparator.isBetter(r60_3_820, r60_2_530))

        // Persistencia atómica
        val tmp = File.createTempFile("dino_store_test_", ".json")
        try {
            tmp.delete()
            val store = FileDinoTacticsStore(tmp)
            val s1 = store.load().recordCompetitiveAttempt(r60_2_530)
            val s2 = s1.recordCompetitiveAttempt(r60_3_820)
            store.save(s2)
            val reloaded = store.load()
            assertEquals(3, reloaded.bestByTask["t1"]?.livesLeft)
            assertEquals(1, reloaded.pendingUploads.size)
        } finally {
            tmp.delete()
        }
    }
}
