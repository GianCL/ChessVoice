package com.chessvoice.app.ui.screens

import androidx.compose.ui.graphics.Color
import com.chessvoice.app.ui.components.AUTH_EXPIRED_BUTTON_BG
import com.chessvoice.app.ui.components.AUTH_EXPIRED_BUTTON_FG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Pruebas JVM de `AUT-98`:
 * 1. Contraste WCAG 2.1 AA/AAA (`>= 4.5:1`) del botón «Revalidar» en `AuthExpiredSyncBanner`.
 * 2. Escala adaptativa de la cabecera «Reyes del Ajedrez» en `360 dp` (`720p`), `412 dp` y escalas `1.15×–1.3×`.
 */
class Aut98UiAndAssetsAuditTest {

    private fun linearChannel(c: Float): Double =
        if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun relativeLuminance(color: Color): Double =
        0.2126 * linearChannel(color.red) +
            0.7152 * linearChannel(color.green) +
            0.0722 * linearChannel(color.blue)

    private fun wcagContrast(a: Color, b: Color): Double {
        val l1 = relativeLuminance(a)
        val l2 = relativeLuminance(b)
        val light = maxOf(l1, l2)
        val dark = minOf(l1, l2)
        return (light + 0.05) / (dark + 0.05)
    }

    @Test
    fun revalidateButtonMeetsWcagAaAndAaaContrast() {
        val ratio = wcagContrast(AUTH_EXPIRED_BUTTON_FG, AUTH_EXPIRED_BUTTON_BG)
        assertTrue("Expected WCAG contrast >= 7.0 (AAA), got $ratio", ratio >= 7.0)
        assertEquals(Color(0xFFFBBF24), AUTH_EXPIRED_BUTTON_BG)
        assertEquals(Color(0xFF1A1200), AUTH_EXPIRED_BUTTON_FG)
    }

    @Test
    fun mainMenuHeaderTitleFitsCompact720pAndAccessibilityScales() {
        // Ancho útil para el título en 360 dp (720×1600): ~162 dp
        val sp720 = resolveMainMenuHeaderTitleSp(availableWidthDp = 162f, fontScale = 1.0f)
        assertTrue("720p title sp should be <= 17.5f to avoid ellipsis, got $sp720", sp720 in 14.0f..17.5f)

        // Escala de accesibilidad 1.3× reduce sp para mantener el título completo en 1 línea
        val spScaled = resolveMainMenuHeaderTitleSp(availableWidthDp = 162f, fontScale = 1.3f)
        assertTrue("1.3x scaled sp should be smaller than 1.0x ($spScaled vs $sp720)", spScaled < sp720)
        assertTrue("Effective scaled dp size must remain safe", spScaled * 1.3f <= 18.5f)

        // Pantallas amplias (>= 200 dp disponibles) usan tamaño cómodo
        val spWide = resolveMainMenuHeaderTitleSp(availableWidthDp = 220f, fontScale = 1.0f)
        assertTrue("Wide screen title sp should be >= 19.0f, got $spWide", spWide >= 19.0f)
    }
}
