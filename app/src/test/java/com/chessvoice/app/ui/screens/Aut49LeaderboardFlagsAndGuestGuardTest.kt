package com.chessvoice.app.ui.screens

import com.chessvoice.core.data.DinoLeaderboardEntry
import com.chessvoice.core.data.DinoLeaderboardGuards
import com.chessvoice.core.data.DinoRankingScope
import com.chessvoice.core.data.DinoTacticsProgressState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut49LeaderboardFlagsAndGuestGuardTest {

    @Test
    fun `isValidRankedName excludes empty and generic names and accepts real names`() {
        val rejected = listOf(null, "", "   ", "J", "Jugador", "jugador", "Invitado", "GUEST", "Anónimo", "anonimo", "Anonymous", "Player", "Usuario", "sin nombre", "—")
        for (bad in rejected) {
            assertFalse("Debió rechazarse '$bad'", DinoLeaderboardGuards.isValidRankedName(bad))
        }

        val accepted = listOf("Gian F.", "Mateo G.", "Ana", "Sofía L.", "Diego P.")
        for (good in accepted) {
            assertTrue("Debió aceptarse '$good'", DinoLeaderboardGuards.isValidRankedName(good))
        }
    }

    @Test
    fun `guest guard blocks ranking and persistence when offline or without account name`() {
        assertFalse(DinoLeaderboardGuards.canPersistAndRank(fullName = "", offlineOnly = false))
        assertFalse(DinoLeaderboardGuards.canPersistAndRank(fullName = "Jugador", offlineOnly = false))
        assertFalse(DinoLeaderboardGuards.canPersistAndRank(fullName = "Invitado", offlineOnly = false))
        assertFalse(DinoLeaderboardGuards.canPersistAndRank(fullName = "Mateo García", offlineOnly = true))
        assertTrue(DinoLeaderboardGuards.canPersistAndRank(fullName = "Mateo García", offlineOnly = false))
    }

    @Test
    fun `filterAndReindexEntries drops generic rows from podium and cache`() {
        val raw = listOf(
            DinoLeaderboardEntry(1, "Jugador", 60, 60, 3, 120_000L, countryCode = "PE"),
            DinoLeaderboardEntry(2, "Gian F.", 59, 60, 3, 130_000L, countryCode = "PE"),
            DinoLeaderboardEntry(3, "Anónimo", 58, 60, 2, 140_000L, countryCode = "AR"),
            DinoLeaderboardEntry(4, "Guest", 57, 60, 2, 150_000L, countryCode = "US"),
            DinoLeaderboardEntry(5, "", 56, 60, 2, 160_000L, countryCode = "ES"),
            DinoLeaderboardEntry(6, "Sofía L.", 55, 60, 3, 170_000L, countryCode = "CL")
        )
        val filtered = DinoLeaderboardGuards.filterAndReindexEntries(raw)
        assertEquals(listOf("Gian F.", "Sofía L."), filtered.map { it.publicLabel })
        assertEquals(listOf(1, 2), filtered.map { it.rank })

        val prog = DinoTacticsProgressState(playerId = "p-12345678")
            .updateLeaderboardCache("task-1", DinoRankingScope.GLOBAL, raw)
        val cached = prog.cachedEntriesFor("task-1", DinoRankingScope.GLOBAL)
        assertEquals(listOf("Gian F.", "Sofía L."), cached.map { it.publicLabel })
        assertEquals(listOf(1, 2), cached.map { it.rank })
    }

    @Test
    fun `countryFlagEmoji maps valid ISO-2 codes and rejects invalid inputs`() {
        assertEquals("🇵🇪", DinoLeaderboardGuards.countryFlagEmoji("PE"))
        assertEquals("🇵🇪", DinoLeaderboardGuards.countryFlagEmoji("pe"))
        assertEquals("🇪🇸", DinoLeaderboardGuards.countryFlagEmoji("es"))
        assertEquals("🇦🇷", DinoLeaderboardGuards.countryFlagEmoji("AR"))
        assertEquals("🇲🇽", DinoLeaderboardGuards.countryFlagEmoji("MX"))
        assertEquals("🇺🇸", DinoLeaderboardGuards.countryFlagEmoji("US"))
        assertEquals("🇵🇪 PE", DinoLeaderboardGuards.formatCountryBadge("pe"))
        assertEquals("", DinoLeaderboardGuards.countryFlagEmoji(""))
        assertEquals("", DinoLeaderboardGuards.countryFlagEmoji("PER"))
        assertEquals("", DinoLeaderboardGuards.countryFlagEmoji("12"))
    }
}
