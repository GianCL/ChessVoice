package com.chessvoice.app.ui.components

import com.chessvoice.core.data.BoardCoordinateStyle
import com.chessvoice.core.data.BoardThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut41BoardThemeHarmonyTest {

    @Test
    fun `all board themes have clean editorial labels without web or license tags`() {
        assertTrue(BoardThemeCatalog.all.isNotEmpty())
        BoardThemeCatalog.all.forEach { theme ->
            assertTrue(
                "Etiqueta no limpia en displayName: ${theme.displayName}",
                isClientSafeThemeLabel(theme.displayName)
            )
            assertTrue(
                "Etiqueta no limpia en sourceTag: ${theme.sourceTag}",
                isClientSafeThemeLabel(theme.sourceTag)
            )
        }
        assertEquals("Azul clásico", BoardThemeCatalog.resolve("web_clasico").displayName)
        assertEquals("Todos los bordes", BoardCoordinateStyle.ALL_SIDES.displayNameEs)
    }

    @Test
    fun `all board themes guarantee WCAG contrast ratio at least 3_0 for coordinates`() {
        BoardThemeCatalog.all.forEach { theme ->
            val lightRatio = BoardThemeCatalog.contrastRatio(theme.lightSquareHex, theme.coordOnLightHex)
            val darkRatio = BoardThemeCatalog.contrastRatio(theme.darkSquareHex, theme.coordOnDarkHex)
            assertTrue(
                "Contraste insuficiente en casilla clara de ${theme.id}: $lightRatio",
                lightRatio >= BoardThemeCatalog.MIN_COORD_CONTRAST_RATIO
            )
            assertTrue(
                "Contraste insuficiente en casilla oscura de ${theme.id}: $darkRatio",
                darkRatio >= BoardThemeCatalog.MIN_COORD_CONTRAST_RATIO
            )
        }
    }
}
