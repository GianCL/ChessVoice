package com.chessvoice.app.ui.components

import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.data.BoardThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut45CoordinatesAlignmentTest {

    private fun toHex(c: androidx.compose.ui.graphics.Color): String {
        val r = (c.red * 255f).toInt().coerceIn(0, 255)
        val g = (c.green * 255f).toInt().coerceIn(0, 255)
        val b = (c.blue * 255f).toInt().coerceIn(0, 255)
        return "#%02X%02X%02X".format(r, g, b)
    }

    @Test
    fun `computeOuterCoordinateCellSize divides board evenly into 8 cells`() {
        assertEquals(40f, computeOuterCoordinateCellSize(320f), 0.001f)
        assertEquals(37.5f, computeOuterCoordinateCellSize(300f), 0.001f)
        assertEquals(0f, computeOuterCoordinateCellSize(-16f), 0.001f)
    }

    @Test
    fun `outerCoordinateLabels respect white and black board orientation`() {
        val (wFiles, wRanks) = outerCoordinateLabels(flipped = false)
        assertEquals(listOf('a', 'b', 'c', 'd', 'e', 'f', 'g', 'h'), wFiles)
        assertEquals(listOf('8', '7', '6', '5', '4', '3', '2', '1'), wRanks)

        val (bFiles, bRanks) = outerCoordinateLabels(flipped = true)
        assertEquals(listOf('h', 'g', 'f', 'e', 'd', 'c', 'b', 'a'), bFiles)
        assertEquals(listOf('1', '2', '3', '4', '5', '6', '7', '8'), bRanks)
    }

    @Test
    fun `resolveOuterCoordTextColor achieves AA contrast on all 13 board themes`() {
        BoardThemeCatalog.all.forEach { def ->
            val bp = resolveBoardBackdropPalette(def.toBoardPalette(), isDarkApp = true)
            val fg = resolveOuterCoordTextColor(bp.frameBackground)
            val ratio = BoardThemeCatalog.contrastRatio(toHex(bp.frameBackground), toHex(fg))
            assertTrue(
                "Contraste AA insuficiente en ${def.id}: $ratio",
                ratio >= OUTER_COORD_MIN_CONTRAST
            )
        }
    }
}
