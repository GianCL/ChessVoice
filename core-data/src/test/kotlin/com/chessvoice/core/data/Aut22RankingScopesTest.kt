package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut22RankingScopesTest {

    @Test
    fun storeLoadsLegacyJsonRetrocompatiblyWithPlayerIdCountryAndCity() {
        val tmp = File.createTempFile("dino_legacy_v1_", ".json")
        try {
            // Formato AUT-20/21 antiguo sin playerId, countryCode ni city
            tmp.writeText(
                """
                {
                  "schemaVersion": 1,
                  "nickname": "MaestroLocal",
                  "bestByTask": {
                    "t_1": {
                      "taskId": "t_1",
                      "nickname": "MaestroLocal",
                      "completedCount": 50,
                      "totalCount": 50,
                      "livesLeft": 3,
                      "elapsedMs": 120000,
                      "recordedAtEpochMs": 1000
                    }
                  }
                }
                """.trimIndent(),
                Charsets.UTF_8
            )
            val store = FileDinoTacticsStore(tmp)
            val loaded = store.load()
            assertEquals("MaestroLocal", loaded.nickname)
            assertTrue("Debe autogenerar UUID anónimo playerId", loaded.playerId.length >= 8)
            assertEquals("PE", loaded.countryCode)
            assertEquals("Lima", loaded.city)
            assertEquals(50, loaded.bestByTask["t_1"]?.completedCount)
            store.save(loaded)
            val reloaded = store.load()
            assertEquals("playerId debe mantenerse estable", loaded.playerId, reloaded.playerId)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun normalizesCityAndEnforcesFourStepStableTieBreak() {
        assertEquals("san sebastian", DinoRankingComparator.normalizeCity("  San   Sebastián "))
        assertEquals("PE", DinoRankingComparator.normalizeCountryCode("pe"))
        assertEquals("PE", DinoRankingComparator.normalizeCountryCode("1"))

        val earlier = DinoTaskRecord("t1", "Ana", 60, 60, 3, 400_000L, recordedAtEpochMs = 1_000L, playerId = "p1")
        val later = DinoTaskRecord("t1", "Luis", 60, 60, 3, 400_000L, recordedAtEpochMs = 2_000L, playerId = "p2")
        val sorted = listOf(later, earlier).sortedWith(DinoRankingComparator)
        assertEquals("Empate exacto lo gana quien lo logró primero", listOf("p1", "p2"), sorted.map { it.playerId })
    }

    @Test
    fun automaticTop100PruningDropsRank101GlobalWhileKeepingCityLeader() {
        val records = ArrayList<DinoTaskRecord>()
        // 105 jugadores en Mundial (Lima, PE)
        for (i in 1..105) {
            records.add(
                DinoTaskRecord(
                    taskId = "task_x",
                    nickname = "User$i",
                    completedCount = 60,
                    totalCount = 60,
                    livesLeft = 3,
                    elapsedMs = 300_000L + (i * 1_000L),
                    recordedAtEpochMs = i.toLong(),
                    playerId = "global_$i",
                    countryCode = "PE",
                    city = "Lima"
                )
            )
        }
        // Jugador #106 en Mundial pero #1 en su ciudad (Cusco, PE)
        records.add(
            DinoTaskRecord(
                taskId = "task_x",
                nickname = "CuscoTop",
                completedCount = 50,
                totalCount = 60,
                livesLeft = 2,
                elapsedMs = 600_000L,
                recordedAtEpochMs = 999L,
                playerId = "cusco_1",
                countryCode = "PE",
                city = "Cusco"
            )
        )

        val pruned = DinoRankingComparator.pruneOutsideAllTop100(records)
        val ids = pruned.map { it.playerId }.toSet()

        assertTrue("El Top 1 global debe permanecer", "global_1" in ids)
        assertTrue("El #100 global debe permanecer", "global_100" in ids)
        assertFalse("El #101 de Lima (fuera de Top 100 global/país/ciudad) debe eliminarse", "global_101" in ids)
        assertFalse("El #105 de Lima debe eliminarse", "global_105" in ids)
        assertTrue("Jugador #106 mundial pero #1 en Cusco debe conservarse", "cusco_1" in ids)
        assertEquals(101, pruned.size)
    }
}
