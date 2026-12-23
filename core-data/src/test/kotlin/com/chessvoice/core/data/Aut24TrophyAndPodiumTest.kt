package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class Aut24TrophyAndPodiumTest {

    @Test
    fun computesExactRealTrophiesMedalsAndPerfectRuns() {
        val state = DinoTacticsProgressState(
            playerId = "p-12345678",
            bestByTask = mapOf(
                "t1" to DinoTaskRecord("t1", "Ana L.", 60, 60, 3, 300_000L),
                "t2" to DinoTaskRecord("t2", "Ana L.", 50, 50, 3, 250_000L),
                "t3" to DinoTaskRecord("t3", "Ana L.", 45, 50, 2, 400_000L)
            ),
            lastSubmitResultByTask = mapOf(
                "t1" to DinoScoreSubmitResult(ok = true, updated = true, rankGlobal = 4, rankCountry = 1, rankCity = 1, inAnyTop100 = true),
                "t2" to DinoScoreSubmitResult(ok = true, updated = true, rankGlobal = 10, rankCountry = 2, rankCity = 2, inAnyTop100 = true),
                "t3" to DinoScoreSubmitResult(ok = true, updated = true, rankGlobal = 20, rankCountry = 5, rankCity = 3, inAnyTop100 = true),
                "t4" to DinoScoreSubmitResult(ok = true, updated = true, rankGlobal = 50, rankCountry = 12, rankCity = 8, inAnyTop100 = true)
            )
        )

        val summary = state.computeTrophySummary()
        assertEquals(1, summary.goldTrophies)
        assertEquals(1, summary.silverMedals)
        assertEquals(1, summary.bronzeMedals)
        assertEquals(3, summary.totalPodiums)
        assertEquals(2, summary.perfectRuns)
    }
}
