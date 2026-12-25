package com.chessvoice.app.ui.screens

import com.chessvoice.app.core.auth.FideLookupClient
import com.chessvoice.core.data.CountryCityCatalog
import com.chessvoice.core.data.DinoLeaderboardEntry
import com.chessvoice.core.data.PlayerProfileState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut50ProfileCitiesSurnamesFideTest {

    @Test
    fun `surname validation and ranking display format enforce real surnames with safe fallback`() {
        assertTrue(PlayerProfileState.hasValidBothSurnames("García", "López"))
        assertFalse(PlayerProfileState.hasValidBothSurnames("García", ""))
        assertFalse(PlayerProfileState.hasValidBothSurnames("", "López"))
        assertFalse(PlayerProfileState.hasValidBothSurnames("Jugador", "López"))
        assertFalse(PlayerProfileState.hasValidBothSurnames("García", "Invitado"))

        assertEquals("García López", PlayerProfileState.formatSurnamesDisplay("garcía", "LÓPEZ", "Mateo G."))
        assertEquals("Mateo G.", PlayerProfileState.formatSurnamesDisplay("", "", "Mateo G."))

        val withSurnames = DinoLeaderboardEntry(
            rank = 1,
            nickname = "Mateo G.",
            completedCount = 60,
            totalCount = 60,
            livesLeft = 3,
            elapsedMs = 120_000L,
            paternalSurname = "García",
            maternalSurname = "López"
        )
        assertEquals("García López", withSurnames.rankingLabel)

        val legacy = withSurnames.copy(paternalSurname = "", maternalSurname = "")
        assertEquals("Mateo G.", legacy.rankingLabel)
    }

    @Test
    fun `profile json round-trip is backward compatible with legacy payloads`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacy = json.decodeFromString<PlayerProfileState>(
            """{"schemaVersion":1,"playerId":"p-12345678","fullName":"Ana Sofía López Ruiz","age":14,"countryCode":"PE","city":"Lima"}"""
        )
        assertEquals("", legacy.paternalSurname)
        assertEquals("", legacy.maternalSurname)
        assertEquals("", legacy.fideId)
        assertEquals("Ana L.", legacy.rankingDisplayName)

        val modern = legacy.copy(
            paternalSurname = "López",
            maternalSurname = "Ruiz",
            fideId = "3801234",
            fideTitle = "FM",
            fideRating = 2150
        )
        val decoded = json.decodeFromString<PlayerProfileState>(json.encodeToString(modern))
        assertEquals("López Ruiz", decoded.rankingDisplayName)
        assertEquals("3801234", decoded.fideId)
        assertEquals(2150, decoded.fideRating)
        assertTrue(decoded.hasCompleteSurnames)
    }

    @Test
    fun `country city catalog provides curated cities and always includes Otra`() {
        val pe = CountryCityCatalog.citiesForCountry("PE")
        assertTrue(pe.contains("Lima"))
        assertTrue(pe.contains("Arequipa"))
        assertTrue(pe.contains("Cusco"))
        assertEquals(CountryCityCatalog.OTHER_CITY_OPTION, pe.last())
        assertTrue(CountryCityCatalog.isCuratedCity("pe", "lima"))
        assertFalse(CountryCityCatalog.isCuratedCity("PE", "Ciudad Inventada"))

        val es = CountryCityCatalog.citiesForCountry("ES")
        assertTrue(es.contains("Madrid"))
        assertTrue(es.contains("Barcelona"))
        assertEquals(CountryCityCatalog.OTHER_CITY_OPTION, es.last())

        val unknown = CountryCityCatalog.citiesForCountry("ZZ")
        assertEquals(listOf(CountryCityCatalog.OTHER_CITY_OPTION), unknown)
    }

    @Test
    fun `fide lookup client validates ids and parses structured or comma-separated responses`() {
        assertEquals("3801234", FideLookupClient.parseFideId("FIDE 3801234"))
        assertNull(FideLookupClient.parseFideId("123"))
        assertNull(FideLookupClient.parseFideId("abc"))

        val structured = FideLookupClient.parseFideJsonResponse(
            """{"fideId":"3801234","firstName":"Mateo","paternalSurname":"García","maternalSurname":"López","countryCode":"pe","title":"CM","rating":1980}"""
        )
        assertNotNull(structured)
        assertEquals("Mateo", structured!!.firstName)
        assertEquals("García", structured.paternalSurname)
        assertEquals("López", structured.maternalSurname)
        assertEquals("PE", structured.countryCode)
        assertEquals("CM", structured.title)
        assertEquals(1980, structured.rating)

        val comma = FideLookupClient.parseFideJsonResponse(
            """{"fideId":"1503014","fullName":"Carlsen, Magnus","countryCode":"NO","title":"GM","rating":2830}"""
        )
        assertNotNull(comma)
        assertEquals("Magnus", comma!!.firstName)
        assertEquals("Carlsen", comma.paternalSurname)
        assertEquals("GM", comma.title)
        assertEquals(2830, comma.rating)

        assertNull(FideLookupClient.parseFideJsonResponse("""{"fideId":"bad"}"""))
    }
}
