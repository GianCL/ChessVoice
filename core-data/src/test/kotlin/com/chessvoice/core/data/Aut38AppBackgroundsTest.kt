package com.chessvoice.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut38AppBackgroundsTest {

    @Test
    fun allNineIllustratedBackgroundsPlusMinimalExistWithUniqueIds() {
        val all = AppBackgroundCatalog.all
        assertEquals(10, all.size)

        assertEquals(10, all.map { it.id }.toSet().size)
        assertEquals(10, all.map { it.displayName }.toSet().size)

        val expectedThemes = listOf(
            "clasico", "bosque", "oceano", "hielo",
            "dorado", "rosa", "volcan", "noche", "claro"
        )
        for (themeId in expectedThemes) {
            val bgId = AppBackgroundCatalog.backgroundIdForTheme(themeId)
            val def = AppBackgroundCatalog.findById(bgId)
            assertNotNull("Falta fondo emparejado para tema '$themeId'", def)
            assertEquals("bg_theme_$themeId", def!!.drawableKey)
            assertTrue(def.displayName.isNotBlank())
        }

        val minimal = AppBackgroundCatalog.findById("minimal_smooth")
        assertNotNull(minimal)
    }

    @Test
    fun switchingThemeAutoPairsBackgroundAndLegacyAliasesResolve() {
        assertEquals("theme_clasico", AppBackgroundCatalog.resolve("chessboard").id)
        assertEquals("theme_noche", AppBackgroundCatalog.resolve("starry_night").id)
        assertEquals("theme_bosque", AppBackgroundCatalog.resolve("jurassic_jungle").id)
        assertEquals("theme_claro", AppBackgroundCatalog.resolve("adventure_sky").id)
        assertEquals("theme_dorado", AppBackgroundCatalog.resolve("royal_kingdom").id)
        assertEquals("theme_clasico", AppBackgroundCatalog.resolve("desconocido").id)

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacy = json.decodeFromString<AppPreferences>("""{"schemaVersion":5,"themeMode":"DARK"}""")
        assertEquals("theme_clasico", AppBackgroundCatalog.resolve(legacy.selectedBackgroundId).id)

        val bosquePrefs = legacy.withSelectedAppTheme("bosque")
        assertEquals("bosque", bosquePrefs.selectedAppThemeId)
        assertEquals("theme_bosque", bosquePrefs.selectedBackgroundId)

        val claroPrefs = bosquePrefs.withSelectedAppTheme("claro")
        assertEquals("claro", claroPrefs.selectedAppThemeId)
        assertEquals("theme_claro", claroPrefs.selectedBackgroundId)
        assertEquals(AppThemeMode.LIGHT, claroPrefs.themeMode)

        // Usuario puede elegir manualmente otro fondo distinto al del tema
        val customBg = claroPrefs.copy(selectedBackgroundId = "minimal_smooth")
        val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(customBg))
        assertEquals("minimal_smooth", decoded.selectedBackgroundId)
        assertEquals(5, decoded.schemaVersion)
    }
}
