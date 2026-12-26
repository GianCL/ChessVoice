package com.chessvoice.app.ui.screens

import com.chessvoice.core.data.DinoTaskIndexEntry
import com.chessvoice.core.data.DinoTaskRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class Aut36DinoKidsUiTest {

    private fun task(id: String, count: Int = 60) = DinoTaskIndexEntry(
        id = id,
        title = "Misión $id",
        category = "Estrategia",
        group = "Estrategia",
        assetPath = "tactics/$id.pgn",
        exerciseCount = count
    )

    private fun rec(id: String, done: Int, lives: Int = 3, total: Int = 60) = DinoTaskRecord(
        taskId = id,
        nickname = "Campeón",
        completedCount = done,
        totalCount = total,
        livesLeft = lives,
        elapsedMs = 42_000L
    )

    @Test
    fun `computeDinoTaskStars awards 0 to 3 stars accurately`() {
        assertEquals(0, computeDinoTaskStars(null, 60))
        assertEquals(0, computeDinoTaskStars(rec("t1", done = 0), 60))
        assertEquals(1, computeDinoTaskStars(rec("t1", done = 12), 60))   // 20%
        assertEquals(2, computeDinoTaskStars(rec("t1", done = 30), 60))   // 50%
        assertEquals(2, computeDinoTaskStars(rec("t1", done = 60, lives = 1), 60)) // 100% con 1 vida
        assertEquals(2, computeDinoTaskStars(rec("t1", done = 60, lives = 2), 60)) // 100% con 2 vidas (AUT-94)
        assertEquals(3, computeDinoTaskStars(rec("t1", done = 60, lives = 3), 60)) // 100% con 3 vidas intactas (AUT-94)
    }

    @Test
    fun `computeTotalDinoStars sums earned stars across tasks`() {
        val tasks = listOf(task("t1"), task("t2"), task("t3"))
        val bests = mapOf(
            "t1" to rec("t1", done = 60, lives = 3), // 3
            "t2" to rec("t2", done = 32, lives = 2), // 2
            "t3" to rec("t3", done = 10, lives = 1)  // 1
        )
        assertEquals(6, computeTotalDinoStars(tasks, bests))
    }

    @Test
    fun `resolveDinoMascotKey evolves with stars and completed tasks`() {
        assertEquals("dino_bebe", resolveDinoMascotKey(totalStars = 0, completedTasks = 0))
        assertEquals("dino_triceratops", resolveDinoMascotKey(totalStars = 2, completedTasks = 0))
        assertEquals("dino_velociraptor", resolveDinoMascotKey(totalStars = 6, completedTasks = 2))
        assertEquals("dino_stegosaurus", resolveDinoMascotKey(totalStars = 18, completedTasks = 4))
        assertEquals("dino_tyrannosaurus_rex", resolveDinoMascotKey(totalStars = 40, completedTasks = 10))
    }
}
