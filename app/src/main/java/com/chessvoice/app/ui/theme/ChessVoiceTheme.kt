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
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.AppThemeCatalog
import com.chessvoice.core.data.AppThemeDefinition
import com.chessvoice.core.data.AppThemeMode
import com.chessvoice.core.data.BoardThemeCatalog
import com.chessvoice.core.data.BoardThemeDefinition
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
    val coordOnDark: Color,
    val woodGrain: Boolean = false,
    val frameBorder: Color = Color.Transparent
)

val LocalBoardPalette = staticCompositionLocalOf<BoardPalette> {
    BoardThemeCatalog.resolve(BoardThemeCatalog.DEFAULT_THEME_ID).toBoardPalette()
}

private fun String.toComposeColor(): Color = Color(BoardThemeCatalog.parseHexColorArgb(this))

fun BoardThemeDefinition.toBoardPalette(): BoardPalette = BoardPalette(
    lightSquare = lightSquareHex.toComposeColor(),
    darkSquare = darkSquareHex.toComposeColor(),
    selectedSquare = selectedSquareHex.toComposeColor(),
    lastMoveLight = lastMoveLightHex.toComposeColor(),
    lastMoveDark = lastMoveDarkHex.toComposeColor(),
    validMoveDot = legalMoveDotHex.toComposeColor(),
    hintHighlight = arrowColorHex.toComposeColor(),
    checkCenter = checkColorHex.toComposeColor(),
    checkEdge = checkColorHex.toComposeColor().copy(alpha = 0f),
    coordOnLight = coordOnLightHex.toComposeColor(),
    coordOnDark = coordOnDarkHex.toComposeColor(),
    woodGrain = woodGrain,
    frameBorder = frameBorderHex.toComposeColor()
)

fun AppPreferences.toBoardPalette(): BoardPalette = resolvedBoardTheme().toBoardPalette()

fun BoardThemeId.toBoardPalette(): BoardPalette =
    BoardThemeCatalog.resolve(BoardThemeCatalog.idForLegacy(this), this).toBoardPalette()

private val ChessVoiceTypography = Typography(
    headlineMedium = TextStyle(fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    bodyMedium = TextStyle(fontSize = 14.5.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
)

fun AppThemeDefinition.toUiPalette(): ChessVoiceUiPalette {
    val accentColor = accentHex.toComposeColor()
    val goldColor = goldHex.toComposeColor()
    val emeraldColor = emeraldHex.toComposeColor()
    val softAlpha = if (isDark) 0.22f else 0.14f
    return ChessVoiceUiPalette(
        isDark = isDark,
        background = backgroundHex.toComposeColor(),
        backgroundTopGlow = backgroundTopGlowHex.toComposeColor(),
        surface = surfaceHex.toComposeColor(),
        surfaceElevated = surfaceElevatedHex.toComposeColor(),
        surfaceHighlight = surfaceHighlightHex.toComposeColor(),
        navBarBackground = navBarBackgroundHex.toComposeColor(),
        navIndicator = navIndicatorHex.toComposeColor(),
        accentBlue = accentColor,
        accentBlueSoft = accentColor.copy(alpha = softAlpha),
        accentGold = goldColor,
        accentGoldSoft = goldColor.copy(alpha = softAlpha),
        onGold = onGoldHex.toComposeColor(),
        accentEmerald = emeraldColor,
        accentEmeraldSoft = emeraldColor.copy(alpha = softAlpha),
        onEmerald = onEmeraldHex.toComposeColor(),
        accentCyan = cyanHex.toComposeColor(),
        errorCoral = errorHex.toComposeColor(),
        textPrimary = textPrimaryHex.toComposeColor(),
        textSecondary = textSecondaryHex.toComposeColor(),
        divider = dividerHex.toComposeColor()
    )
}

@Composable
fun ChessVoiceTheme(
    appTheme: AppThemeDefinition = AppThemeCatalog.resolve(AppThemeCatalog.DEFAULT_DARK_THEME_ID),
    boardPalette: BoardPalette = LocalBoardPalette.current,
    content: @Composable () -> Unit
) {
    val palette = appTheme.toUiPalette()
    val onAccent = appTheme.accentTextHex.toComposeColor()
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accentBlue,
            onPrimary = onAccent,
            primaryContainer = palette.accentBlueSoft,
            onPrimaryContainer = palette.accentBlue,
            secondary = palette.accentEmerald,
            onSecondary = palette.onEmerald,
            secondaryContainer = palette.surfaceElevated,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.accentGold,
            onTertiary = palette.onGold,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            error = palette.errorCoral,
            onError = Color(0xFF1F0A0A),
            outline = palette.divider
        )
    } else {
        lightColorScheme(
            primary = palette.accentBlue,
            onPrimary = onAccent,
            primaryContainer = palette.accentBlueSoft,
            onPrimaryContainer = palette.accentBlue,
            secondary = palette.accentEmerald,
            onSecondary = palette.onEmerald,
            secondaryContainer = palette.surfaceElevated,
            onSecondaryContainer = palette.textPrimary,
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

    CompositionLocalProvider(
        LocalChessVoicePalette provides palette,
        LocalBoardPalette provides boardPalette
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ChessVoiceTypography,
            content = content
        )
    }
}

@Composable
fun ChessVoiceTheme(
    themeMode: AppThemeMode,
    boardPalette: BoardPalette = LocalBoardPalette.current,
    content: @Composable () -> Unit
) {
    ChessVoiceTheme(
        appTheme = AppThemeCatalog.resolve(null, themeMode),
        boardPalette = boardPalette,
        content = content
    )
}
