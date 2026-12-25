package com.chessvoice.app.ui.components

import com.chessvoice.core.data.AppBackgroundCatalog
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.AppThemeCatalog
import com.chessvoice.core.data.AppThemeMode
import com.chessvoice.core.data.BoardThemeCatalog
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut48SingleUnifiedThemeTest {

    @Test
    fun `withUnifiedThemeFromBoard switches board app theme and background together for all 13 themes`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val start = AppPreferences(
            selectedAppThemeId = "bosque",
            selectedBoardThemeId = "web_bosque",
            selectedBackgroundId = "theme_bosque",
            syncBackgroundWithBoardTheme = false
        )

        for (boardDef in BoardThemeCatalog.all) {
            val unified = start.withUnifiedThemeFromBoard(boardDef.id)
            assertEquals(boardDef.id, unified.selectedBoardThemeId)
            val expectedAppId = AppBackgroundCatalog.appThemeIdForBoardTheme(boardDef.id)
            val expectedBgId = AppBackgroundCatalog.backgroundIdForBoardTheme(boardDef.id)
            assertEquals("App theme desincronizado para ${boardDef.id}", expectedAppId, unified.selectedAppThemeId)
            assertEquals("Fondo desincronizado para ${boardDef.id}", expectedBgId, unified.selectedBackgroundId)
            assertTrue(unified.syncBackgroundWithBoardTheme)
            assertNotNull(AppThemeCatalog.findById(unified.selectedAppThemeId))
            assertEquals(expectedBgId, unified.resolvedGlobalBackgroundId(isUnifiedScreen = true))

            val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(unified))
            assertEquals(expectedAppId, decoded.selectedAppThemeId)
            assertEquals(boardDef.id, decoded.selectedBoardThemeId)
            assertEquals(expectedBgId, decoded.selectedBackgroundId)
        }
    }

    @Test
    fun `rosa and bosque switch completely with zero split and claro stays light`() {
        val start = AppPreferences().withSelectedAppThemeAndSync("bosque")
        assertEquals("bosque", start.selectedAppThemeId)
        assertEquals("web_bosque", start.selectedBoardThemeId)
        assertEquals("theme_bosque", start.selectedBackgroundId)

        // Cambiar desde BoardThemePicker a Rosa actualiza también cabecera, badges y fondo
        val rosa = start.withUnifiedThemeFromBoard("web_rosa")
        assertEquals("rosa", rosa.selectedAppThemeId)
        assertEquals("web_rosa", rosa.selectedBoardThemeId)
        assertEquals("theme_rosa", rosa.selectedBackgroundId)
        assertEquals(AppThemeMode.DARK, rosa.themeMode)

        // Cambiar desde AppThemePicker a Claro conserva el modo diurno
        val claro = rosa.withSelectedAppThemeAndSync("claro")
        assertEquals("claro", claro.selectedAppThemeId)
        assertEquals("theme_claro", claro.selectedBackgroundId)
        assertEquals(AppThemeMode.LIGHT, claro.themeMode)
        assertTrue(claro.syncBackgroundWithBoardTheme)
    }
}
