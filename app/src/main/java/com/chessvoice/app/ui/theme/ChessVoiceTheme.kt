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

@Immutable
data class ChessVoiceUiPalette(
    val isDark: Boolean,
    val background: Color,
    val backgroundTopGlow: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighlight: Color,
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
    background = Color(0xFF08101E),
    backgroundTopGlow = Color(0xFF10203B),
    surface = Color(0xFF0F1A2E),
    surfaceElevated = Color(0xFF16243D),
    surfaceHighlight = Color(0xFF1F3254),
    accentGold = Color(0xFFE6B34B),
    accentGoldSoft = Color(0x2EE6B34B),
    onGold = Color(0xFF171104),
    accentEmerald = Color(0xFF10B981),
    accentEmeraldSoft = Color(0x2810B981),
    onEmerald = Color(0xFF041C13),
    accentCyan = Color(0xFF2DD4BF),
    errorCoral = Color(0xFFF05D5E),
    textPrimary = Color(0xFFF4F7FC),
    textSecondary = Color(0xFF94A6C4),
    divider = Color(0xFF24385A)
)

val LightChessVoicePalette = ChessVoiceUiPalette(
    isDark = false,
    background = Color(0xFFF4F7FC),
    backgroundTopGlow = Color(0xFFE4ECF8),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEBF1F8),
    surfaceHighlight = Color(0xFFDCE6F4),
    accentGold = Color(0xFFC58A1E),
    accentGoldSoft = Color(0x24C58A1E),
    onGold = Color(0xFFFFFFFF),
    accentEmerald = Color(0xFF059669),
    accentEmeraldSoft = Color(0x1F059669),
    onEmerald = Color(0xFFFFFFFF),
    accentCyan = Color(0xFF0D9488),
    errorCoral = Color(0xFFDC2626),
    textPrimary = Color(0xFF0B1526),
    textSecondary = Color(0xFF4A5E7A),
    divider = Color(0xFFD2DEEE)
)

val LocalChessVoicePalette = staticCompositionLocalOf { DarkChessVoicePalette }

/**
 * Alias reactivo al tema actual (Oscuro o Claro) para mantener código limpio y legible.
 */
object ChessVoiceColors {
    val current: ChessVoiceUiPalette
        @Composable get() = LocalChessVoicePalette.current

    val Background: Color @Composable get() = current.background
    val BackgroundTopGlow: Color @Composable get() = current.backgroundTopGlow
    val Surface: Color @Composable get() = current.surface
    val SurfaceElevated: Color @Composable get() = current.surfaceElevated
    val SurfaceHighlight: Color @Composable get() = current.surfaceHighlight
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
    val hintHighlight: Color,
    val checkHighlight: Color,
    val coordOnLight: Color,
    val coordOnDark: Color
)

fun BoardThemeId.toBoardPalette(): BoardPalette = when (this) {
    BoardThemeId.TOURNAMENT_GREEN -> BoardPalette(
        lightSquare = Color(0xFFEEEED2),
        darkSquare = Color(0xFF4E7D5B),
        selectedSquare = Color(0x9910B981),
        lastMoveLight = Color(0xFFF3E29B),
        lastMoveDark = Color(0xFF99A958),
        hintHighlight = Color(0xFFE6B34B),
        checkHighlight = Color(0xCCE53935),
        coordOnLight = Color(0xFF3E6649),
        coordOnDark = Color(0xFFEEEED2)
    )
    BoardThemeId.CLASSIC_WOOD -> BoardPalette(
        lightSquare = Color(0xFFF0D9B5),
        darkSquare = Color(0xFFB58863),
        selectedSquare = Color(0x9910B981),
        lastMoveLight = Color(0xFFF6E786),
        lastMoveDark = Color(0xFFCDD26A),
        hintHighlight = Color(0xFFE6B34B),
        checkHighlight = Color(0xCCE53935),
        coordOnLight = Color(0xFF8C6239),
        coordOnDark = Color(0xFFF0D9B5)
    )
    BoardThemeId.SLATE_BLUE -> BoardPalette(
        lightSquare = Color(0xFFDEE6EE),
        darkSquare = Color(0xFF53728F),
        selectedSquare = Color(0x9910B981),
        lastMoveLight = Color(0xFFC5E1F5),
        lastMoveDark = Color(0xFF7CAFD4),
        hintHighlight = Color(0xFFE6B34B),
        checkHighlight = Color(0xCCE53935),
        coordOnLight = Color(0xFF3F5972),
        coordOnDark = Color(0xFFDEE6EE)
    )
    BoardThemeId.DARK_WALNUT -> BoardPalette(
        lightSquare = Color(0xFFD7C4A8),
        darkSquare = Color(0xFF7B563A),
        selectedSquare = Color(0x9910B981),
        lastMoveLight = Color(0xFFE7D07B),
        lastMoveDark = Color(0xFFA88940),
        hintHighlight = Color(0xFFE6B34B),
        checkHighlight = Color(0xCCE53935),
        coordOnLight = Color(0xFF5C3E28),
        coordOnDark = Color(0xFFD7C4A8)
    )
    BoardThemeId.SOFT_OLIVE -> BoardPalette(
        lightSquare = Color(0xFFE8EBD2),
        darkSquare = Color(0xFF7C8F5B),
        selectedSquare = Color(0x99E6B34B),
        lastMoveLight = Color(0xFFEDF08C),
        lastMoveDark = Color(0xFFB3C24A),
        hintHighlight = Color(0xFFE6B34B),
        checkHighlight = Color(0xCCE53935),
        coordOnLight = Color(0xFF586A3D),
        coordOnDark = Color(0xFFE8EBD2)
    )
}

private val ChessVoiceTypography = Typography(
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun ChessVoiceTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val palette = if (themeMode == AppThemeMode.LIGHT) LightChessVoicePalette else DarkChessVoicePalette
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accentGold,
            onPrimary = palette.onGold,
            primaryContainer = palette.accentGoldSoft,
            onPrimaryContainer = palette.accentGold,
            secondary = palette.accentEmerald,
            onSecondary = palette.onEmerald,
            secondaryContainer = palette.accentGoldSoft,
            onSecondaryContainer = palette.accentGold,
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
            primary = palette.accentGold,
            onPrimary = palette.onGold,
            primaryContainer = palette.accentGoldSoft,
            onPrimaryContainer = palette.accentGold,
            secondary = palette.accentEmerald,
            onSecondary = palette.onEmerald,
            secondaryContainer = palette.accentGoldSoft,
            onSecondaryContainer = palette.accentGold,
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
