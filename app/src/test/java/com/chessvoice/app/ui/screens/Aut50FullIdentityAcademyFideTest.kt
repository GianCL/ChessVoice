package com.chessvoice.app.ui.screens

import com.chessvoice.app.core.auth.FideLookupClient
import com.chessvoice.core.data.CountryCityCatalog
import com.chessvoice.core.data.DinoLeaderboardEntry
import com.chessvoice.core.data.DinoTaskRecord
import com.chessvoice.core.data.PlayerProfileState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut50FullIdentityAcademyFideTest {

    @Test
    fun `full identity requires given names and both real surnames`() {
        assertTrue(PlayerProfileState.hasValidFullIdentity("Mateo", "García", "López"))
        assertFalse(PlayerProfileState.hasValidFullIdentity("", "García", "López"))
        assertFalse(PlayerProfileState.hasValidFullIdentity("Mateo", "", "López"))
        assertFalse(PlayerProfileState.hasValidFullIdentity("Mateo", "García", ""))
        assertFalse(PlayerProfileState.hasValidFullIdentity("Jugador", "García", "López"))
        assertFalse(PlayerProfileState.hasValidFullIdentity("Mateo", "Invitado", "López"))

        assertEquals(
            "Mateo García López",
            PlayerProfileState.formatFullIdentityDisplay("mateo", "GARCÍA", "lópez", "Fallback")
        )
        assertEquals(
            "Fallback",
            PlayerProfileState.formatFullIdentityDisplay("", "", "", "Fallback")
        )
    }

    @Test
    fun `fide title validates official list and clears automatically when fideId is blank`() {
        for (t in listOf("GM", "IM", "FM", "CM", "WGM", "WIM", "WFM", "WCM")) {
            assertEquals(t, PlayerProfileState.sanitizeFideTitle(t.lowercase(), "3801234"))
            assertEquals("", PlayerProfileState.sanitizeFideTitle(t, ""))
        }
        assertEquals("", PlayerProfileState.sanitizeFideTitle("PRO", "3801234"))
        assertEquals("", PlayerProfileState.sanitizeFideTitle("NONE", "3801234"))

        val parsedInvalid = FideLookupClient.parseFideJsonResponse(
            """{"fideId":"3801234","firstName":"Ana","paternalSurname":"Ruiz","maternalSurname":"Díaz","countryCode":"PE","title":"FAKE","rating":1900}"""
        )
        assertNotNull(parsedInvalid)
        assertEquals("", parsedInvalid!!.title)
    }

    @Test
    fun `leaderboard entry renders full identity academy and fide badge with legacy fallback`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val full = DinoLeaderboardEntry(
            rank = 1,
            nickname = "Mateo G.",
            completedCount = 60,
            totalCount = 60,
            livesLeft = 3,
            elapsedMs = 110_000L,
            givenNames = "Mateo",
            paternalSurname = "García",
            maternalSurname = "López",
            fideId = "3801234",
            fideTitle = "fm",
            countryCode = "PE",
            city = "Lima",
            academy = "Club Reyes"
        )
        assertEquals("Mateo García López", full.rankingLabel)
        assertEquals("FM", full.validFideTitle)
        assertEquals("Club Reyes", full.academy)

        val legacy = full.copy(givenNames = "", paternalSurname = "", maternalSurname = "", fideId = "", fideTitle = "")
        assertEquals("Mateo G.", legacy.rankingLabel)
        assertEquals("", legacy.validFideTitle)

        val rec = DinoTaskRecord(
            taskId = "t1",
            nickname = "Mateo G.",
            completedCount = 60,
            totalCount = 60,
            livesLeft = 3,
            elapsedMs = 110_000L,
            givenNames = "Mateo",
            paternalSurname = "García",
            maternalSurname = "López",
            fideId = "3801234",
            fideTitle = "IM",
            academy = "Club Reyes"
        )
        val roundTripped = json.decodeFromString<DinoTaskRecord>(json.encodeToString(rec))
        assertEquals("Mateo", roundTripped.givenNames)
        assertEquals("IM", roundTripped.fideTitle)
        assertTrue(CountryCityCatalog.citiesForCountry("PE").contains("Lima"))
    }
}
