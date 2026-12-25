package com.chessvoice.app.ui.components

import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.data.BoardThemeCatalog
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut44BoardBackdropPaletteTest {

    private fun toHex(c: androidx.compose.ui.graphics.Color): String {
        val r = (c.red * 255f).toInt().coerceIn(0, 255)
        val g = (c.green * 255f).toInt().coerceIn(0, 255)
        val b = (c.blue * 255f).toInt().coerceIn(0, 255)
        return "#%02X%02X%02X".format(r, g, b)
    }

    @Test
    fun `resolveBoardBackdropPalette varies by theme and preserves coordinate contrast`() {
        val bosque = resolveBoardBackdropPalette(BoardThemeCatalog.resolve("web_bosque").toBoardPalette(), isDarkApp = true)
        val volcan = resolveBoardBackdropPalette(BoardThemeCatalog.resolve("web_volcan").toBoardPalette(), isDarkApp = true)
        val oceanoLight = resolveBoardBackdropPalette(BoardThemeCatalog.resolve("web_oceano").toBoardPalette(), isDarkApp = false)

        assertNotEquals(bosque.topColor, volcan.topColor)
        assertNotEquals(bosque.frameBackground, volcan.frameBackground)
        assertNotEquals(bosque.topColor, oceanoLight.topColor)

        for (isDark in listOf(true, false)) {
            BoardThemeCatalog.all.forEach { def ->
                val bp = resolveBoardBackdropPalette(def.toBoardPalette(), isDarkApp = isDark)
                val ratio = BoardThemeCatalog.contrastRatio(toHex(bp.frameBackground), toHex(bp.coordOnFrame))
                assertTrue(
                    "Contraste insuficiente en marco de ${def.id} (dark=$isDark): $ratio",
                    ratio >= BoardThemeCatalog.MIN_COORD_CONTRAST_RATIO
                )
            }
        }
    }
}
