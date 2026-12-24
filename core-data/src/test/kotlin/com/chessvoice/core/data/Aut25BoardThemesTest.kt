package com.chessvoice.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut25BoardThemesTest {

    @Test
    fun allThemeIdsAreUniqueAndIncludeWebOfficialEight() {
        val ids = BoardThemeCatalog.all.map { it.id }
        assertEquals("IDs duplicados en BoardThemeCatalog", ids.size, ids.toSet().size)
        val expectedWeb = listOf(
            "web_clasico",
            "web_bosque",
            "web_oceano",
            "web_hielo",
            "web_dorado",
            "web_rosa",
            "web_volcan",
            "web_noche"
        )
        expectedWeb.forEach { webId ->
            assertTrue("Falta tema web oficial $webId", ids.contains(webId))
        }
        assertTrue(BoardThemeCatalog.all.size >= 13)
    }

    @Test
    fun allHexColorsAreValidFormat() {
        BoardThemeCatalog.all.forEach { t ->
            val fields = listOf(
                "lightSquare" to t.lightSquareHex,
                "darkSquare" to t.darkSquareHex,
                "lastMoveLight" to t.lastMoveLightHex,
                "lastMoveDark" to t.lastMoveDarkHex,
                "selectedSquare" to t.selectedSquareHex,
                "checkColor" to t.checkColorHex,
                "legalMoveDot" to t.legalMoveDotHex,
                "arrowColor" to t.arrowColorHex,
                "frameBorder" to t.frameBorderHex,
                "coordOnLight" to t.coordOnLightHex,
                "coordOnDark" to t.coordOnDarkHex
            )
            fields.forEach { (label, value) ->
                assertTrue("Color inválido en ${t.id}.$label = $value", BoardThemeCatalog.isValidHexColor(value))
            }
        }
        assertFalse(BoardThemeCatalog.isValidHexColor("not-a-color"))
        assertFalse(BoardThemeCatalog.isValidHexColor("#12345"))
    }

    @Test
    fun unknownThemeIdFallsBackSafelyToLegacyEnum() {
        val fallbackWood = BoardThemeCatalog.resolve("tema_inexistente_xyz", BoardThemeId.CLASSIC_WOOD)
        assertEquals("classic_wood", fallbackWood.id)

        val blankFallback = BoardThemeCatalog.resolve("", BoardThemeId.SLATE_BLUE)
        assertEquals("slate_blue", blankFallback.id)

        val webAlias = BoardThemeCatalog.resolve("bosque")
        assertEquals("web_bosque", webAlias.id)
    }

    @Test
    fun adaptiveCoordinatesMaintainReadableContrastOnAllThemes() {
        BoardThemeCatalog.all.forEach { t ->
            val lightContrast = BoardThemeCatalog.contrastRatio(t.lightSquareHex, t.coordOnLightHex)
            val darkContrast = BoardThemeCatalog.contrastRatio(t.darkSquareHex, t.coordOnDarkHex)
            assertTrue(
                "Contraste insuficiente en casilla clara de ${t.id}: $lightContrast (${t.coordOnLightHex} sobre ${t.lightSquareHex})",
                lightContrast >= BoardThemeCatalog.MIN_COORD_CONTRAST_RATIO
            )
            assertTrue(
                "Contraste insuficiente en casilla oscura de ${t.id}: $darkContrast (${t.coordOnDarkHex} sobre ${t.darkSquareHex})",
                darkContrast >= BoardThemeCatalog.MIN_COORD_CONTRAST_RATIO
            )
        }

        // Si el color preferido tiene contraste pobre (blanco sobre casi-blanco), fuerza texto oscuro.
        val forcedDark = BoardThemeCatalog.adaptiveCoordinateColorHex("#F8FAFC", "#EEF2F7")
        assertEquals("#182026", forcedDark)

        // Si el color preferido es demasiado oscuro sobre fondo negro, fuerza texto claro.
        val forcedLight = BoardThemeCatalog.adaptiveCoordinateColorHex("#0B1120", "#1E293B")
        assertEquals("#F8FAFC", forcedLight)
    }

    @Test
    fun appPreferencesRemainsRetrocompatibleWithoutSelectedBoardThemeId() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"schemaVersion":5,"boardTheme":"DARK_WALNUT","showCoordinates":true}"""
        val decoded = json.decodeFromString<AppPreferences>(legacyJson)
        assertEquals("", decoded.selectedBoardThemeId)
        assertEquals("dark_walnut", decoded.resolvedBoardTheme().id)

        val updated = decoded.withSelectedBoardTheme("web_oceano")
        assertEquals("web_oceano", updated.selectedBoardThemeId)
        val roundTrip = json.decodeFromString<AppPreferences>(json.encodeToString(updated))
        assertEquals("web_oceano", roundTrip.resolvedBoardTheme().id)
        assertEquals("#CCEFF3", roundTrip.resolvedBoardTheme().lightSquareHex)
    }
}
