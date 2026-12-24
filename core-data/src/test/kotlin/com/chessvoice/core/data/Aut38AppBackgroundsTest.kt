package com.chessvoice.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut38AppBackgroundsTest {

    @Test
    fun allSixBackgroundsExistWithUniqueIdsAndSpanishNames() {
        val all = AppBackgroundCatalog.all
        assertEquals(6, all.size)

        val ids = all.map { it.id }.toSet()
        assertEquals(6, ids.size)

        val names = all.map { it.displayName }.toSet()
        assertEquals(6, names.size)

        for (expected in listOf(
            "chessboard",
            "starry_night",
            "jurassic_jungle",
            "adventure_sky",
            "royal_kingdom",
            "minimal_smooth"
        )) {
            val found = AppBackgroundCatalog.findById(expected)
            assertNotNull("Falta fondo '$expected'", found)
            assertTrue(found!!.displayName.isNotBlank())
            assertTrue(found.icon.isNotBlank())
            assertTrue(found.subtitle.isNotBlank())
        }
    }

    @Test
    fun resolveFallbackAndJsonBackwardCompat() {
        assertEquals("chessboard", AppBackgroundCatalog.resolve("desconocido").id)
        assertEquals("chessboard", AppBackgroundCatalog.resolve(null).id)

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacy = json.decodeFromString<AppPreferences>("""{"schemaVersion":5,"themeMode":"DARK"}""")
        assertEquals("chessboard", legacy.selectedBackgroundId)

        for (bg in AppBackgroundCatalog.all) {
            val updated = legacy.copy(selectedBackgroundId = bg.id)
            val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(updated))
            assertEquals(bg.id, decoded.selectedBackgroundId)
            assertEquals(5, decoded.schemaVersion)
        }
    }
}
