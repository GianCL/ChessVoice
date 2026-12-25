package com.chessvoice.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.chessvoice.app.ui.theme.BoardPalette
import com.chessvoice.core.data.BoardThemeCatalog
import com.chessvoice.core.data.BoardThemeDefinition

/**
 * Paleta conectada por tema de tablero (`AUT-41-BOARD-THEMES-COORDINATES-HARMONY`):
 * unifica casillas, fondo/borde del marco, acento de última jugada y colores adaptativos
 * de coordenadas verificados por luminancia WCAG ≥ 3.0.
 */
data class BoardThemeHarmony(
    val lightSquare: Color,
    val darkSquare: Color,
    val frameBackground: Color,
    val frameBorder: Color,
    val lastMoveAccent: Color,
    val coordOnLight: Color,
    val coordOnDark: Color,
    val kidsScrimOnLight: Color,
    val kidsScrimOnDark: Color,
    val kidsFgOnLight: Color,
    val kidsFgOnDark: Color
)

private fun Color.toHexRgb(): String {
    val r = (red * 255f).toInt().coerceIn(0, 255)
    val g = (green * 255f).toInt().coerceIn(0, 255)
    val b = (blue * 255f).toInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(r, g, b)
}

fun resolveBoardThemeHarmony(palette: BoardPalette): BoardThemeHarmony {
    val lightHex = palette.lightSquare.toHexRgb()
    val darkHex = palette.darkSquare.toHexRgb()
    val coordLightHex = BoardThemeCatalog.adaptiveCoordinateColorHex(
        squareHex = lightHex,
        preferredOppositeHex = palette.coordOnLight.toHexRgb()
    )
    val coordDarkHex = BoardThemeCatalog.adaptiveCoordinateColorHex(
        squareHex = darkHex,
        preferredOppositeHex = palette.coordOnDark.toHexRgb()
    )
    val frameBg = lerp(palette.darkSquare, Color(0xFF0F172A), 0.52f)
    val frameBd = lerp(palette.frameBorder, palette.hintHighlight, 0.25f)
    val lightIsBright = BoardThemeCatalog.relativeLuminance(lightHex) >= 0.45
    val darkIsBright = BoardThemeCatalog.relativeLuminance(darkHex) >= 0.45

    return BoardThemeHarmony(
        lightSquare = palette.lightSquare,
        darkSquare = palette.darkSquare,
        frameBackground = frameBg,
        frameBorder = frameBd.copy(alpha = 0.72f),
        lastMoveAccent = palette.lastMoveDark,
        coordOnLight = Color(BoardThemeCatalog.parseHexColorArgb(coordLightHex)),
        coordOnDark = Color(BoardThemeCatalog.parseHexColorArgb(coordDarkHex)),
        kidsScrimOnLight = if (lightIsBright) Color(0xD6FFFFFF) else Color(0xD60F172A),
        kidsScrimOnDark = if (darkIsBright) Color(0xD6FFFFFF) else Color(0xD60F172A),
        kidsFgOnLight = if (lightIsBright) Color(0xFF0F172A) else Color.White,
        kidsFgOnDark = if (darkIsBright) Color(0xFF0F172A) else Color.White
    )
}

fun isClientSafeThemeLabel(text: String): Boolean {
    val lower = text.lowercase()
    return !lower.contains("web") &&
        !lower.contains("gpl") &&
        !lower.contains("cc by") &&
        !lower.contains("apache") &&
        !Regex("\\bmit\\b").containsMatchIn(lower)
}

fun sanitizeThemeDisplay(def: BoardThemeDefinition): Pair<String, String> =
    def.displayName to def.sourceTag
