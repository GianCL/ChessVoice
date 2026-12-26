package com.chessvoice.app.ui.screens

import com.chessvoice.app.core.auth.FideLookupClient
import com.chessvoice.core.data.PlayerProfileState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Tests de regresión para las correcciones seguras de `AUT-96`.
 */
class Aut96AuditFixesTest {

    @Test
    fun fideLookupDoesNotFabricatePeruWhenCountryCodeIsBlankOrInvalid() {
        val blankCountry = FideLookupClient.parseFideJsonResponse(
            """{"ok":true,"fideId":"1234567","fullName":"Doe, Jane","countryCode":"","title":"","rating":2100}"""
        )
        assertNotNull(blankCountry)
        assertEquals("", blankCountry!!.countryCode)

        val invalidCountry = FideLookupClient.parseFideJsonResponse(
            """{"ok":true,"fideId":"1234567","fullName":"Doe, John","countryCode":"ZZZ","title":"FM","rating":2300}"""
        )
        assertNotNull(invalidCountry)
        assertEquals("", invalidCountry!!.countryCode)
        assertEquals("FM", invalidCountry.title)

        val validCountry = FideLookupClient.parseFideJsonResponse(
            """{"ok":true,"fideId":"1503014","fullName":"Carlsen, Magnus","countryCode":"NO","title":"GM","rating":2804}"""
        )
        assertEquals("NO", validCountry?.countryCode)
        assertEquals("", PlayerProfileState.sanitizeFideTitle("IM", ""))
    }
}
