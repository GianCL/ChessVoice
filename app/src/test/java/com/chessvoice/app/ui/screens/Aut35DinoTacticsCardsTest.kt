package com.chessvoice.app.ui.screens

import com.chessvoice.core.data.DinoTaskIndexEntry
import com.chessvoice.core.data.DinoTaskRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Aut35DinoTacticsCardsTest {

    private fun task(id: String, count: Int = 60) = DinoTaskIndexEntry(
        id = id,
        title = "Tarea $id",
        category = "Estrategia",
        group = "Estrategia",
        assetPath = "tactics/$id.pgn",
        exerciseCount = count
    )

    private fun rec(id: String, done: Int, total: Int = 60, ts: Long = 1000L) = DinoTaskRecord(
        taskId = id,
        nickname = "Jugador",
        completedCount = done,
        totalCount = total,
        livesLeft = 2,
        elapsedMs = 45_000L,
        recordedAtEpochMs = ts
    )

    @Test
    fun `computeDinoTaskPercent clamps safely`() {
        assertEquals(0, computeDinoTaskPercent(0, 60))
        assertEquals(26, computeDinoTaskPercent(16, 60))
        assertEquals(100, computeDinoTaskPercent(60, 60))
        assertEquals(100, computeDinoTaskPercent(75, 60))
        assertEquals(0, computeDinoTaskPercent(-3, 0))
    }

    @Test
    fun `resolveContinueDinoTask prioritizes most recent in-progress over completed`() {
        val tasks = listOf(task("t1"), task("t2"), task("t3"))
        assertNull(resolveContinueDinoTask(tasks, emptyMap()))

        val bests = mapOf(
            "t1" to rec("t1", done = 60, ts = 9_000L), // completed, newer
            "t2" to rec("t2", done = 16, ts = 5_000L), // in-progress, older
            "t3" to rec("t3", done = 8, ts = 7_000L)   // in-progress, newest
        )
        assertEquals("t3", resolveContinueDinoTask(tasks, bests)?.first?.id)
    }

    @Test
    fun `resolveContinueDinoTask falls back to latest completed when none in progress`() {
        val tasks = listOf(task("t1"), task("t2"))
        val bests = mapOf(
            "t1" to rec("t1", done = 60, ts = 2_000L),
            "t2" to rec("t2", done = 60, ts = 8_000L)
        )
        assertEquals("t2", resolveContinueDinoTask(tasks, bests)?.first?.id)
    }
}
