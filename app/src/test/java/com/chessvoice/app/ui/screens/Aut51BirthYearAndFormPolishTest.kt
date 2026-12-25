package com.chessvoice.app.ui.screens

import com.chessvoice.core.data.CountryCityCatalog
import com.chessvoice.core.data.PlayerProfileState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut51BirthYearAndFormPolishTest {

    @Test
    fun `birthYear validation migration and effectiveAge work deterministically`() {
        val refYear = 2026
        assertTrue(PlayerProfileState.isValidBirthYear(2014, refYear))
        assertTrue(PlayerProfileState.isValidBirthYear(2022, refYear))
        assertTrue(PlayerProfileState.isValidBirthYear(1927, refYear))
        assertFalse(PlayerProfileState.isValidBirthYear(2025, refYear))
        assertFalse(PlayerProfileState.isValidBirthYear(1900, refYear))

        val legacy = PlayerProfileState(age = 12, birthYear = 0)
        assertEquals(12, legacy.effectiveAge(refYear))
        val migrated = legacy.migrateLegacyAgeToBirthYear(refYear)
        assertEquals(2014, migrated.birthYear)
        assertEquals(12, migrated.effectiveAge(refYear))

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val roundTripped = json.decodeFromString<PlayerProfileState>(json.encodeToString(migrated))
        assertEquals(2014, roundTripped.birthYear)
    }

    @Test
    fun `city catalog clears stale city from another country while keeping custom city`() {
        assertTrue(CountryCityCatalog.isCityOwnedByAnotherCountry("PE", "Ciudad de Panamá"))
        assertFalse(CountryCityCatalog.isCityOwnedByAnotherCountry("PE", "Lima"))
        assertFalse(CountryCityCatalog.isCityOwnedByAnotherCountry("PE", "Oxapampa"))

        assertEquals("Lima", CountryCityCatalog.resolveCityForCountry("PE", "Ciudad de Panamá"))
        assertEquals("Oxapampa", CountryCityCatalog.resolveCityForCountry("PE", "Oxapampa"))
        assertEquals("Ciudad de Panamá", CountryCityCatalog.resolveCityForCountry("PA", "Ciudad de Panamá"))
    }

    @Test
    fun `academy input starts blank for default and preview never shows Jugador`() {
        assertEquals("", PlayerProfileState.formatAcademyInputInitial("Independiente"))
        assertEquals("", PlayerProfileState.formatAcademyInputInitial("  "))
        assertEquals("Club Reyes", PlayerProfileState.formatAcademyInputInitial("Club Reyes"))

        val emptyPreview = buildRankingPreviewLine("", "", "", "PE", "Lima", "", "Libre")
        assertFalse(emptyPreview.contains("Jugador", ignoreCase = true))
        assertEquals("Completa nombres y apellidos", emptyPreview)

        val fullPreview = buildRankingPreviewLine("Mateo", "García", "López", "PE", "Lima", "Club Reyes", "Sub-12")
        assertTrue(fullPreview.contains("Mateo García López"))
        assertTrue(fullPreview.contains("Sub-12"))
        assertTrue(fullPreview.contains("🇵🇪 PE Lima"))
        assertTrue(fullPreview.contains("Club Reyes"))
    }
}
