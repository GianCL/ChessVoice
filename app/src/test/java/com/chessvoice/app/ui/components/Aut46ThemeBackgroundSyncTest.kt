package com.chessvoice.app.ui.components

import com.chessvoice.core.data.AppBackgroundCatalog
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BoardThemeCatalog
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut46ThemeBackgroundSyncTest {

    @Test
    fun `every board theme maps to a valid illustrated background scene`() {
        assertEquals(13, BoardThemeCatalog.all.size)
        for (def in BoardThemeCatalog.all) {
            val bgId = AppBackgroundCatalog.backgroundIdForBoardTheme(def.id)
            val bgDef = AppBackgroundCatalog.findById(bgId)
            assertNotNull("Falta fondo ilustrado para tablero '${def.id}'", bgDef)
            assertNotNull("El fondo de '${def.id}' debe tener drawableKey WebP", bgDef!!.drawableKey)
            assertTrue(
                "drawableKey inesperado para '${def.id}': ${bgDef.drawableKey}",
                bgDef.drawableKey!!.startsWith("bg_theme_")
            )
        }

        // Alias específicos esperados
        assertEquals("theme_clasico", AppBackgroundCatalog.backgroundIdForBoardTheme("web_clasico"))
        assertEquals("theme_bosque", AppBackgroundCatalog.backgroundIdForBoardTheme("web_bosque"))
        assertEquals("theme_bosque", AppBackgroundCatalog.backgroundIdForBoardTheme("tournament_green"))
        assertEquals("theme_bosque", AppBackgroundCatalog.backgroundIdForBoardTheme("soft_olive"))
        assertEquals("theme_oceano", AppBackgroundCatalog.backgroundIdForBoardTheme("web_oceano"))
        assertEquals("theme_oceano", AppBackgroundCatalog.backgroundIdForBoardTheme("slate_blue"))
        assertEquals("theme_dorado", AppBackgroundCatalog.backgroundIdForBoardTheme("classic_wood"))
        assertEquals("theme_dorado", AppBackgroundCatalog.backgroundIdForBoardTheme("dark_walnut"))
        assertEquals("theme_claro", AppBackgroundCatalog.backgroundIdForTheme("claro"))
        assertEquals(
            AppBackgroundCatalog.DEFAULT_BACKGROUND_ID,
            AppBackgroundCatalog.backgroundIdForBoardTheme("desconocido")
        )
    }

    @Test
    fun `syncBackgroundWithBoardTheme persists cleanly with backward-compatible default`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        val legacy = json.decodeFromString<AppPreferences>(
            """{"schemaVersion":5,"themeMode":"DARK","selectedBackgroundId":"theme_noche"}"""
        )
        assertTrue(legacy.syncBackgroundWithBoardTheme)
        // AUT-47: con syncBackgroundWithBoardTheme = true (default), hubs siguen al tema activo (tournament_green -> theme_bosque)
        assertEquals("theme_bosque", legacy.resolvedBackgroundForScreen(isBoardScreen = false))
        assertEquals("theme_noche", legacy.copy(syncBackgroundWithBoardTheme = false).resolvedBackgroundForScreen(isBoardScreen = false))

        val withVolcanBoard = legacy.withSelectedBoardTheme("web_volcan")
        assertEquals("theme_volcan", withVolcanBoard.resolvedBackgroundForScreen(isBoardScreen = true))
        // AUT-47: con syncBackgroundWithBoardTheme = true, también los hubs reflejan la escena activa
        assertEquals("theme_volcan", withVolcanBoard.resolvedBackgroundForScreen(isBoardScreen = false))

        val manualOverride = withVolcanBoard.copy(
            selectedBackgroundId = "theme_hielo",
            syncBackgroundWithBoardTheme = false
        )
        val roundTripped = json.decodeFromString<AppPreferences>(json.encodeToString(manualOverride))
        assertFalse(roundTripped.syncBackgroundWithBoardTheme)
        assertEquals("theme_hielo", roundTripped.resolvedBackgroundForScreen(isBoardScreen = true))
        assertEquals("theme_hielo", roundTripped.resolvedBackgroundForScreen(isBoardScreen = false))
    }
}
