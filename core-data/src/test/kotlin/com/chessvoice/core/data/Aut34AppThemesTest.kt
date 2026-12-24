package com.chessvoice.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut34AppThemesTest {

    @Test
    fun allEightWebThemesExistWithExactNamesAndUniqueIds() {
        val expectedWeb = mapOf(
            "clasico" to "Clásico",
            "bosque" to "Bosque",
            "oceano" to "Océano",
            "hielo" to "Hielo",
            "dorado" to "Dorado",
            "rosa" to "Rosa",
            "volcan" to "Volcán",
            "noche" to "Noche"
        )

        val ids = AppThemeCatalog.all.map { it.id }
        assertEquals("IDs de tema deben ser únicos", ids.size, ids.toSet().size)
        val names = AppThemeCatalog.all.map { it.displayName }
        assertEquals("Nombres de tema deben ser únicos", names.size, names.toSet().size)

        for ((id, exactName) in expectedWeb) {
            val def = AppThemeCatalog.findById(id)
            assertNotNull("Falta tema web '$id'", def)
            assertEquals(exactName, def!!.displayName)
            assertTrue("Tema web '$id' debe tener icono", def.icon.isNotBlank())
            assertTrue("Tema web '$id' debe ser oscuro", def.isDark)
            assertNotNull("Tema web '$id' debe enlazar su tablero web", def.matchingBoardThemeId)
            assertTrue(BoardThemeCatalog.all.any { it.id == def.matchingBoardThemeId })
        }

        // Respaldo diurno retrocompatible
        val light = AppThemeCatalog.findById("claro")
        assertNotNull(light)
        assertFalse(light!!.isDark)
    }

    @Test
    fun allThemesPassBasicWcagContrastChecks() {
        for (t in AppThemeCatalog.all) {
            val primaryOnBg = AppThemeCatalog.contrastRatioHex(t.textPrimaryHex, t.backgroundHex)
            val primaryOnSurface = AppThemeCatalog.contrastRatioHex(t.textPrimaryHex, t.surfaceHex)
            val primaryOnElevated = AppThemeCatalog.contrastRatioHex(t.textPrimaryHex, t.surfaceElevatedHex)
            val secondaryOnBg = AppThemeCatalog.contrastRatioHex(t.textSecondaryHex, t.backgroundHex)
            val secondaryOnSurface = AppThemeCatalog.contrastRatioHex(t.textSecondaryHex, t.surfaceHex)
            val onAccentContrast = AppThemeCatalog.contrastRatioHex(t.accentTextHex, t.accentHex)

            assertTrue("${t.id}: textPrimary/background contrast=$primaryOnBg", primaryOnBg >= 4.5)
            assertTrue("${t.id}: textPrimary/surface contrast=$primaryOnSurface", primaryOnSurface >= 4.5)
            assertTrue("${t.id}: textPrimary/elevated contrast=$primaryOnElevated", primaryOnElevated >= 4.5)
            assertTrue("${t.id}: textSecondary/background contrast=$secondaryOnBg", secondaryOnBg >= 3.5)
            assertTrue("${t.id}: textSecondary/surface contrast=$secondaryOnSurface", secondaryOnSurface >= 3.5)
            assertTrue("${t.id}: accentText/accent contrast=$onAccentContrast", onAccentContrast >= 4.5)
        }
    }

    @Test
    fun backwardCompatibleJsonResolutionAndRoundTrip() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        // Preferencias antiguas sin selectedAppThemeId
        val oldDarkJson = """{"schemaVersion":5,"themeMode":"DARK"}"""
        val oldDark = json.decodeFromString<AppPreferences>(oldDarkJson)
        assertEquals("clasico", oldDark.resolvedAppTheme().id)

        val oldLightJson = """{"schemaVersion":5,"themeMode":"LIGHT"}"""
        val oldLight = json.decodeFromString<AppPreferences>(oldLightJson)
        assertEquals("claro", oldLight.resolvedAppTheme().id)

        // ID desconocido cae limpiamente según themeMode
        val unknown = AppPreferences(themeMode = AppThemeMode.LIGHT, selectedAppThemeId = "inexistente")
        assertEquals("claro", unknown.resolvedAppTheme().id)

        // Round-trip de todos los temas (manteniendo schemaVersion = 5 y tablero independiente)
        for (def in AppThemeCatalog.all) {
            val base = AppPreferences(selectedBoardThemeId = "tournament_green").withSelectedAppTheme(def.id)
            assertEquals("No debe cambiar el tablero silenciosamente", "tournament_green", base.selectedBoardThemeId)
            val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(base))
            assertEquals(def.id, decoded.resolvedAppTheme().id)
            assertEquals(5, decoded.schemaVersion)
            assertEquals(if (def.isDark) AppThemeMode.DARK else AppThemeMode.LIGHT, decoded.themeMode)
        }
    }
}
