package com.chessvoice.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.chessvoice.core.data.AppThemeMode
import com.chessvoice.core.data.BoardThemeId

/**
 * Sistema de diseño Chess Voice v1.1 inspirado en la limpieza, calma visual y densidad
 * profesional de Lichess Mobile:
 * - Tema Oscuro: fondo gris azulado (#2B3640), superficies mate oscuras (#1F2830), barra inferior (#1B232A),
 *   acento azul sereno (#6299D9), verde Lichess (#629924 / #72AC34) para voz activa y acciones positivas,
 *   ámbar discreto (#D59B38) para rachas/Elo/pensamiento.
 * - Tema Claro: fondo piedra cálido (#EDECEA), tarjetas blancas limpias (#FFFFFF), alto contraste diurno.
 */
@Immutable
data class ChessVoiceUiPalette(
    val isDark: Boolean,
    val background: Color,
    val backgroundTopGlow: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighlight: Color,
    val navBarBackground: Color,
    val navIndicator: Color,
    val accentBlue: Color,
    val accentBlueSoft: Color,
    val accentGold: Color,
    val accentGoldSoft: Color,
    val onGold: Color,
    val accentEmerald: Color,
    val accentEmeraldSoft: Color,
    val onEmerald: Color,
    val accentCyan: Color,
    val errorCoral: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color
)

val DarkChessVoicePalette = ChessVoiceUiPalette(
    isDark = true,
    background = Color(0xFF2B3640),        // Gris azulado sereno (referencia Lichess Mobile)
    backgroundTopGlow = Color(0xFF26313B),
    surface = Color(0xFF1F2830),           // Superficie mate agrupada (ListSection)
    surfaceElevated = Color(0xFF28333D),   // Tiles / botones secundarios
    surfaceHighlight = Color(0xFF33414E),  // Estado activo / hover
    navBarBackground = Color(0xFF1A2229),  // Barra de navegación inferior discreta
    navIndicator = Color(0xFF364552),      // Píldora activa de pestaña
    accentBlue = Color(0xFF6EA8E5),        // Azul Lichess legible en fondo oscuro
    accentBlueSoft = Color(0x266EA8E5),
    accentGold = Color(0xFFD59B38),        // Ámbar/dorado Lichess (brag) discreto
    accentGoldSoft = Color(0x24D59B38),
    onGold = Color(0xFF161C22),
    accentEmerald = Color(0xFF72AC34),     // Verde Lichess (#629924 elevado para oscuro)
    accentEmeraldSoft = Color(0x2672AC34),
    onEmerald = Color(0xFFFFFFFF),
    accentCyan = Color(0xFF56B4E9),        // Cian Lichess (hablando / imprecisión)
    errorCoral = Color(0xFFDF5353),        // Rojo Lichess (error / blunder)
    textPrimary = Color(0xFFE6EDF3),       // Blanco suave anti-fatiga
    textSecondary = Color(0xFF94A4B3),     // Gris pizarra claro legible
    divider = Color(0xFF2E3B46)            // Línea divisoria fina
)

val LightChessVoicePalette = ChessVoiceUiPalette(
    isDark = false,
    background = Color(0xFFEDECEA),        // Fondo claro neutro estilo Lichess
    backgroundTopGlow = Color(0xFFE6E5E2),
    surface = Color(0xFFFFFFFF),           // Secciones agrupadas limpias
    surfaceElevated = Color(0xFFF3F4F6),
    surfaceHighlight = Color(0xFFE5EAF0),
    navBarBackground = Color(0xFFFFFFFF),
    navIndicator = Color(0xFFDCE8F6),
    accentBlue = Color(0xFF1B78D0),        // Lichess primary blue
    accentBlueSoft = Color(0x1A1B78D0),
    accentGold = Color(0xFFBF811D),        // Lichess brag gold
    accentGoldSoft = Color(0x1CBF811D),
    onGold = Color(0xFFFFFFFF),
    accentEmerald = Color(0xFF629924),     // Lichess secondary green
    accentEmeraldSoft = Color(0x1C629924),
    onEmerald = Color(0xFFFFFFFF),
    accentCyan = Color(0xFF0072B2),
    errorCoral = Color(0xFFCC3333),
    textPrimary = Color(0xFF1E252B),
    textSecondary = Color(0xFF5A6875),
    divider = Color(0xFFDDE2E7)
)

val LocalChessVoicePalette = staticCompositionLocalOf { DarkChessVoicePalette }

/**
 * Alias reactivo al tema actual (Oscuro o Claro) para mantener los componentes limpios.
 */
object ChessVoiceColors {
    val current: ChessVoiceUiPalette
        @Composable get() = LocalChessVoicePalette.current

    val Background: Color @Composable get() = current.background
    val BackgroundTopGlow: Color @Composable get() = current.backgroundTopGlow
    val Surface: Color @Composable get() = current.surface
    val SurfaceElevated: Color @Composable get() = current.surfaceElevated
    val SurfaceHighlight: Color @Composable get() = current.surfaceHighlight
    val NavBarBackground: Color @Composable get() = current.navBarBackground
    val NavIndicator: Color @Composable get() = current.navIndicator
    val AccentBlue: Color @Composable get() = current.accentBlue
    val AccentBlueSoft: Color @Composable get() = current.accentBlueSoft
    val AccentGold: Color @Composable get() = current.accentGold
    val AccentGoldSoft: Color @Composable get() = current.accentGoldSoft
    val OnGold: Color @Composable get() = current.onGold
    val AccentEmerald: Color @Composable get() = current.accentEmerald
    val AccentEmeraldSoft: Color @Composable get() = current.accentEmeraldSoft
    val OnEmerald: Color @Composable get() = current.onEmerald
    val AccentCyan: Color @Composable get() = current.accentCyan
    val ErrorCoral: Color @Composable get() = current.errorCoral
    val TextPrimary: Color @Composable get() = current.textPrimary
    val TextSecondary: Color @Composable get() = current.textSecondary
    val Divider: Color @Composable get() = current.divider
}

data class BoardPalette(
    val lightSquare: Color,
    val darkSquare: Color,
    val selectedSquare: Color,
    val lastMoveLight: Color,
    val lastMoveDark: Color,
    val validMoveDot: Color,
    val hintHighlight: Color,
    val checkCenter: Color,
    val checkEdge: Color,
    val coordOnLight: Color,
    val coordOnDark: Color
)

fun BoardThemeId.toBoardPalette(): BoardPalette = when (this) {
    BoardThemeId.TOURNAMENT_GREEN -> BoardPalette(
        lightSquare = Color(0xFFEEEED2),
        darkSquare = Color(0xFF4E7D5B),
        selectedSquare = Color(0x8014551E),
        lastMoveLight = Color(0xFFF5F682),
        lastMoveDark = Color(0xFF9BC052),
        validMoveDot = Color(0x4014551E),
        hintHighlight = Color(0xFFD59B38),
        checkCenter = Color(0xFFFF0000),
        checkEdge = Color(0x00A90000),
        coordOnLight = Color(0xFF3E6649),
        coordOnDark = Color(0xFFEEEED2)
    )
    BoardThemeId.CLASSIC_WOOD -> BoardPalette(
        lightSquare = Color(0xFFF0D9B5),
        darkSquare = Color(0xFFB58863),
        selectedSquare = Color(0x8014551E),
        lastMoveLight = Color(0xFFCDD16A),
        lastMoveDark = Color(0xFFAAA23B),
        validMoveDot = Color(0x4014551E),
        hintHighlight = Color(0xFFD59B38),
        checkCenter = Color(0xFFFF0000),
        checkEdge = Color(0x00A90000),
        coordOnLight = Color(0xFF8C6239),
        coordOnDark = Color(0xFFF0D9B5)
    )
    BoardThemeId.SLATE_BLUE -> BoardPalette(
        lightSquare = Color(0xFFDEE3E6),
        darkSquare = Color(0xFF8CA2AD),
        selectedSquare = Color(0x8014551E),
        lastMoveLight = Color(0xFFC3D887),
        lastMoveDark = Color(0xFF9BB462),
        validMoveDot = Color(0x4014551E),
        hintHighlight = Color(0xFFD59B38),
        checkCenter = Color(0xFFFF0000),
        checkEdge = Color(0x00A90000),
        coordOnLight = Color(0xFF5A707C),
        coordOnDark = Color(0xFFDEE3E6)
    )
    BoardThemeId.DARK_WALNUT -> BoardPalette(
        lightSquare = Color(0xFFD7C4A8),
        darkSquare = Color(0xFF7B563A),
        selectedSquare = Color(0x8014551E),
        lastMoveLight = Color(0xFFE7D07B),
        lastMoveDark = Color(0xFFA88940),
        validMoveDot = Color(0x4514551E),
        hintHighlight = Color(0xFFD59B38),
        checkCenter = Color(0xFFFF0000),
        checkEdge = Color(0x00A90000),
        coordOnLight = Color(0xFF5C3E28),
        coordOnDark = Color(0xFFD7C4A8)
    )
    BoardThemeId.SOFT_OLIVE -> BoardPalette(
        lightSquare = Color(0xFFE8EBD2),
        darkSquare = Color(0xFF7C8F5B),
        selectedSquare = Color(0x8014551E),
        lastMoveLight = Color(0xFFEDF08C),
        lastMoveDark = Color(0xFFB3C24A),
        validMoveDot = Color(0x4014551E),
        hintHighlight = Color(0xFFD59B38),
        checkCenter = Color(0xFFFF0000),
        checkEdge = Color(0x00A90000),
        coordOnLight = Color(0xFF586A3D),
        coordOnDark = Color(0xFFE8EBD2)
    )
}

private val ChessVoiceTypography = Typography(
    headlineMedium = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    headlineSmall = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun ChessVoiceTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val palette = if (themeMode == AppThemeMode.LIGHT) LightChessVoicePalette else DarkChessVoicePalette
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accentBlue,
            onPrimary = Color(0xFF101820),
            primaryContainer = palette.accentBlueSoft,
            onPrimaryContainer = palette.accentBlue,
            secondary = palette.accentEmerald,
            onSecondary = palette.onEmerald,
            secondaryContainer = palette.accentBlueSoft,
            onSecondaryContainer = palette.accentBlue,
            tertiary = palette.accentGold,
            onTertiary = palette.onGold,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            error = palette.errorCoral,
            onError = Color.White,
            outline = palette.divider
        )
    } else {
        lightColorScheme(
            primary = palette.accentBlue,
            onPrimary = Color.White,
            primaryContainer = palette.accentBlueSoft,
            onPrimaryContainer = palette.accentBlue,
            secondary = palette.accentEmerald,
            onSecondary = palette.onEmerald,
            secondaryContainer = palette.accentBlueSoft,
            onSecondaryContainer = palette.accentBlue,
            tertiary = palette.accentGold,
            onTertiary = palette.onGold,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            error = palette.errorCoral,
            onError = Color.White,
            outline = palette.divider
        )
    }

    CompositionLocalProvider(LocalChessVoicePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ChessVoiceTypography,
            content = content
        )
    }
}
