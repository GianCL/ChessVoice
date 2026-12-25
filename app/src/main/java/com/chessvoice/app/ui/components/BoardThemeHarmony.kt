package com.chessvoice.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.chessvoice.app.ui.theme.BoardPalette
import com.chessvoice.core.data.BoardThemeCatalog
import com.chessvoice.core.data.BoardThemeDefinition
import com.chessvoice.core.data.MotionTokens

/**
 * Paleta conectada por tema de tablero (`AUT-41`):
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

/**
 * Fondo ambiental reactivo derivado del tema de tablero activo (`AUT-44-BOARD-THEME-BACKDROP-SYNC`).
 */
data class BoardBackdropPalette(
    val topColor: Color,
    val middleColor: Color,
    val bottomColor: Color,
    val ambientGlow: Color,
    val frameBackground: Color,
    val frameBorder: Color,
    val accent: Color,
    val coordOnFrame: Color
)

val LocalBoardBackdropPalette = compositionLocalOf<BoardBackdropPalette?> { null }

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

fun resolveBoardBackdropPalette(
    palette: BoardPalette,
    isDarkApp: Boolean = true
): BoardBackdropPalette {
    val harmony = resolveBoardThemeHarmony(palette)
    val coordOnFrameHex = BoardThemeCatalog.adaptiveCoordinateColorHex(
        squareHex = harmony.frameBackground.toHexRgb(),
        preferredOppositeHex = "#F8FAFC"
    )
    return if (isDarkApp) {
        BoardBackdropPalette(
            topColor = lerp(Color(0xFF0E1520), palette.darkSquare, 0.40f),
            middleColor = lerp(Color(0xFF0B111A), palette.darkSquare, 0.22f),
            bottomColor = lerp(Color(0xFF090E16), palette.darkSquare, 0.34f),
            ambientGlow = palette.hintHighlight.copy(alpha = 0.24f),
            frameBackground = harmony.frameBackground,
            frameBorder = harmony.frameBorder,
            accent = palette.hintHighlight,
            coordOnFrame = Color(BoardThemeCatalog.parseHexColorArgb(coordOnFrameHex))
        )
    } else {
        BoardBackdropPalette(
            topColor = lerp(Color(0xFFF6F8FA), palette.lightSquare, 0.42f),
            middleColor = lerp(Color(0xFFF3F6F9), palette.lightSquare, 0.24f),
            bottomColor = lerp(Color(0xFFEEF2F6), palette.darkSquare, 0.20f),
            ambientGlow = palette.hintHighlight.copy(alpha = 0.20f),
            frameBackground = harmony.frameBackground,
            frameBorder = harmony.frameBorder,
            accent = palette.hintHighlight,
            coordOnFrame = Color(BoardThemeCatalog.parseHexColorArgb(coordOnFrameHex))
        )
    }
}

/**
 * Capa ambiental animada que acompaña al tema de tablero activo en pantallas con tablero.
 * Respeta `isReducedMotion` vía `rememberMotionDuration`.
 */
@Composable
fun BoardThemeBackdropLayer(
    backdrop: BoardBackdropPalette,
    modifier: Modifier = Modifier
) {
    val animDur = rememberMotionDuration(MotionTokens.SLOW_MS)
    val top by animateColorAsState(backdrop.topColor, tween(animDur), label = "boardBackdropTop")
    val mid by animateColorAsState(backdrop.middleColor, tween(animDur), label = "boardBackdropMid")
    val bot by animateColorAsState(backdrop.bottomColor, tween(animDur), label = "boardBackdropBot")
    val glow by animateColorAsState(backdrop.ambientGlow, tween(animDur), label = "boardBackdropGlow")

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(top.copy(alpha = 0.38f), mid.copy(alpha = 0.24f), bot.copy(alpha = 0.40f))
                )
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(glow, Color.Transparent)
                    )
                )
        )
    }
}

/**
 * Colores armonizados para barras de navegación y contenedores agrupados (`AUT-47`).
 */
data class HarmonizedChromeColors(
    val surface: Color,
    val border: Color,
    val navBarBackground: Color,
    val navIndicator: Color
)

fun resolveHarmonizedChromeColors(
    baseSurface: Color,
    baseBorder: Color,
    baseNavBg: Color,
    baseNavIndicator: Color,
    backdrop: BoardBackdropPalette?,
    isDark: Boolean
): HarmonizedChromeColors {
    if (backdrop == null) {
        return HarmonizedChromeColors(
            surface = baseSurface,
            border = baseBorder,
            navBarBackground = baseNavBg,
            navIndicator = baseNavIndicator
        )
    }
    return HarmonizedChromeColors(
        surface = lerp(baseSurface, backdrop.frameBackground, if (isDark) 0.28f else 0.05f),
        border = lerp(baseBorder, backdrop.frameBorder, if (isDark) 0.42f else 0.28f),
        navBarBackground = lerp(
            baseNavBg,
            lerp(backdrop.frameBackground, if (isDark) Color.Black else Color.White, if (isDark) 0.35f else 0.78f),
            if (isDark) 0.62f else 0.25f
        ),
        navIndicator = lerp(baseNavIndicator, backdrop.accent, if (isDark) 0.26f else 0.16f)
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
