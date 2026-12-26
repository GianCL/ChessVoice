package com.chessvoice.app.ui.screens

import com.chessvoice.app.core.auth.FideLookupClient
import com.chessvoice.core.data.PlayerProfileState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Aut84FideLookupAuditTest {

    @Test
    fun parsesWorkerFidePayloadForGmUntitledAndAllOfficialTitles() {
        val carlsen = FideLookupClient.parseFideJsonResponse(
            """{"ok":true,"fideId":"1503014","fullName":"Carlsen, Magnus","countryCode":"NO","title":"GM","rating":2804,"rapidRating":2792,"blitzRating":2867,"ratingMonth":"2026-12"}"""
        )
        assertNotNull(carlsen)
        assertEquals("1503014", carlsen!!.fideId)
        assertEquals("Magnus", carlsen.firstName)
        assertEquals("Carlsen", carlsen.paternalSurname)
        assertEquals("NO", carlsen.countryCode)
        assertEquals("GM", carlsen.title)
        assertEquals(2804, carlsen.rating)
        assertEquals(2792, carlsen.rapidRating)
        assertEquals(2867, carlsen.blitzRating)
        assertEquals("2026-12", carlsen.ratingMonth)

        val untitled = FideLookupClient.parseFideJsonResponse(
            """{"ok":true,"fideId":"3802280","fullName":"Herrera, Cheryl","countryCode":"PE","title":"","rating":0,"rapidRating":0,"blitzRating":0,"ratingMonth":"2026-12"}"""
        )
        assertNotNull(untitled)
        assertEquals("", untitled!!.title)
        assertEquals("PE", untitled.countryCode)

        for (official in listOf("GM", "IM", "FM", "CM", "WGM", "WIM", "WFM", "WCM")) {
            val info = FideLookupClient.parseFideJsonResponse(
                """{"ok":true,"fideId":"3802272","fullName":"Cori, Jorge","countryCode":"PE","title":"$official","rating":2577}"""
            )
            assertEquals(official, info?.title)
        }

        assertEquals("", PlayerProfileState.sanitizeFideTitle("GM", ""))
        assertEquals("", PlayerProfileState.sanitizeFideTitle("WGM", "123"))
        assertNull(FideLookupClient.parseFideId("abc"))
        assertNull(FideLookupClient.parseFideId("123"))
    }
}
