package com.chessvoice.app.ui.components

import androidx.compose.ui.graphics.Color
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.data.AppBackgroundCatalog
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.AppThemeCatalog
import com.chessvoice.core.data.BoardThemeCatalog
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut47GlobalThemeUnificationTest {

    @Test
    fun `all board themes map cleanly to app themes and editorial app themes map back`() {
        for (boardDef in BoardThemeCatalog.all) {
            val appThemeId = AppBackgroundCatalog.appThemeIdForBoardTheme(boardDef.id)
            assertNotNull(
                "Falta app theme para tablero '${boardDef.id}'",
                AppThemeCatalog.findById(appThemeId)
            )
            val bgId = AppBackgroundCatalog.backgroundIdForBoardTheme(boardDef.id)
            assertNotNull(AppBackgroundCatalog.findById(bgId)?.drawableKey)
        }
        assertEquals("bosque", AppBackgroundCatalog.appThemeIdForBoardTheme("web_bosque"))
        assertEquals("bosque", AppBackgroundCatalog.appThemeIdForBoardTheme("tournament_green"))
        assertEquals("oceano", AppBackgroundCatalog.appThemeIdForBoardTheme("slate_blue"))
        assertEquals("dorado", AppBackgroundCatalog.appThemeIdForBoardTheme("classic_wood"))
        assertEquals("web_bosque", AppBackgroundCatalog.boardThemeIdForAppTheme("bosque"))
        assertEquals("web_volcan", AppBackgroundCatalog.boardThemeIdForAppTheme("volcan"))
        assertNull(AppBackgroundCatalog.boardThemeIdForAppTheme("claro"))
    }

    @Test
    fun `selecting app theme keeps background and board synced across all hubs and restarts`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val start = AppPreferences(
            selectedAppThemeId = "clasico",
            selectedBoardThemeId = "web_clasico",
            selectedBackgroundId = "theme_clasico",
            syncBackgroundWithBoardTheme = true
        )

        val bosque = start.withSelectedAppThemeAndSync("bosque")
        assertEquals("bosque", bosque.selectedAppThemeId)
        assertEquals("web_bosque", bosque.selectedBoardThemeId)
        assertEquals("theme_bosque", bosque.selectedBackgroundId)
        assertEquals("theme_bosque", bosque.resolvedGlobalBackgroundId(isUnifiedScreen = true))

        val persisted = json.decodeFromString<AppPreferences>(json.encodeToString(bosque))
        assertEquals("bosque", persisted.selectedAppThemeId)
        assertEquals("web_bosque", persisted.selectedBoardThemeId)
        assertEquals("theme_bosque", persisted.resolvedGlobalBackgroundId(isUnifiedScreen = true))

        // Tema diurno claro conserva su escena propia
        val claro = persisted.withSelectedAppThemeAndSync("claro")
        assertEquals("theme_claro", claro.resolvedGlobalBackgroundId(isUnifiedScreen = true))
        assertEquals("web_bosque", claro.selectedBoardThemeId)

        // Elección manual de fondo desactiva auto-sincronización y persiste en todos los hubs
        val manual = bosque.copy(selectedBackgroundId = "theme_rosa", syncBackgroundWithBoardTheme = false)
        val manualDecoded = json.decodeFromString<AppPreferences>(json.encodeToString(manual))
        assertFalse(manualDecoded.syncBackgroundWithBoardTheme)
        assertEquals("theme_rosa", manualDecoded.resolvedGlobalBackgroundId(isUnifiedScreen = true))
    }

    @Test
    fun `selecting board theme syncs hub background when enabled and harmonizes chrome colors`() {
        val start = AppPreferences(syncBackgroundWithBoardTheme = true)
        val volcan = start.withSelectedBoardTheme("web_volcan")
        assertEquals("theme_volcan", volcan.selectedBackgroundId)
        assertEquals("theme_volcan", volcan.resolvedGlobalBackgroundId(isUnifiedScreen = true))
        assertEquals("theme_volcan", volcan.resolvedBackgroundForScreen(isBoardScreen = false))

        val baseSurface = Color(0xFF1E293B)
        val baseBorder = Color(0xFF334155)
        val baseNav = Color(0xFF0A2438)
        val baseInd = Color(0xFF164E63)

        val bosqueBackdrop = resolveBoardBackdropPalette(BoardThemeCatalog.resolve("web_bosque").toBoardPalette(), isDarkApp = true)
        val volcanBackdrop = resolveBoardBackdropPalette(BoardThemeCatalog.resolve("web_volcan").toBoardPalette(), isDarkApp = true)
        val clasicoBackdrop = resolveBoardBackdropPalette(BoardThemeCatalog.resolve("web_clasico").toBoardPalette(), isDarkApp = true)

        val bosqueChrome = resolveHarmonizedChromeColors(baseSurface, baseBorder, baseNav, baseInd, bosqueBackdrop, isDark = true)
        val volcanChrome = resolveHarmonizedChromeColors(baseSurface, baseBorder, baseNav, baseInd, volcanBackdrop, isDark = true)
        val clasicoChrome = resolveHarmonizedChromeColors(baseSurface, baseBorder, baseNav, baseInd, clasicoBackdrop, isDark = true)

        assertNotEquals(bosqueChrome.navBarBackground, volcanChrome.navBarBackground)
        assertNotEquals(bosqueChrome.navBarBackground, clasicoChrome.navBarBackground)
        assertNotEquals(bosqueChrome.surface, volcanChrome.surface)
        assertNotEquals(bosqueChrome.border, volcanChrome.border)
        assertTrue(bosqueChrome.surface != baseSurface)
    }
}
