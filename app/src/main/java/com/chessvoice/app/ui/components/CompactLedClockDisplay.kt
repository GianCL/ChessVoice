package com.chessvoice.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.LocalBoardPalette
import com.chessvoice.core.data.ClockVisualTheme
import com.chessvoice.core.data.ProLedClockState

/**
 * Resuelve la paleta LED sincronizada al tema actual de la app (`MATCH_APP_THEME`, WCAG `>= 4.5:1`).
 */
@Composable
fun rememberAppSyncedLedPalette(): LedClockPalette {
    val appPalette = ChessVoiceColors.current
    val boardPalette = LocalBoardPalette.current
    return remember(appPalette.accentBlue, boardPalette.darkSquare, appPalette.isDark) {
        LedClockPalette.forTheme(
            theme = ClockVisualTheme.MATCH_APP_THEME,
            appAccentColor = appPalette.accentBlue,
            boardDarkColor = boardPalette.darkSquare,
            isDarkAppTheme = appPalette.isDark
        )
    }
}

/**
 * Chip LED 7-segmentos compacto reutilizable (`AUT-103`).
 * Usado en `OtbMiniClockStrip`, `GameScreen`, `PhysicalBoardScreen`, `BlindfoldGameScreen`,
 * `FaceToFacePlayerClockBar` y `OnlineChallengeMatchScreen`.
 */
@Composable
fun CompactLedClockChip(
    remainingMs: Long,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    isUnlimited: Boolean = false,
    prefix: String? = null,
    badgeText: String? = null,
    digitHeight: Dp = 18.dp,
    horizontalPadding: Dp = 8.dp,
    verticalPadding: Dp = 4.dp
) {
    val palette = rememberAppSyncedLedPalette()
    val isLow = !isUnlimited && remainingMs in 1L..ProLedClockState.LOW_TIME_MS
    val isCritical = !isUnlimited && remainingMs in 1L..ProLedClockState.CRITICAL_TIME_MS
    val showTenths = !isUnlimited && remainingMs in 0L until ProLedClockState.LOW_TIME_MS
    val display = remember(remainingMs, showTenths) {
        ProLedClockState.formatClockParts(remainingMs, showTenths = showTenths)
    }

    val colonAlpha = if (isActive && !isUnlimited) {
        val transition = rememberInfiniteTransition(label = "compactLedColon")
        val anim by transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 0.28f,
            animationSpec = infiniteRepeatable(animation = tween(durationMillis = 520), repeatMode = RepeatMode.Reverse),
            label = "compactColonAlpha"
        )
        anim
    } else {
        1f
    }

    val borderColor = when {
        isActive && isCritical -> palette.criticalColor
        isActive && isLow -> palette.lowTimeColor
        isActive -> palette.activeBorder
        else -> palette.inactiveBorder.copy(alpha = 0.85f)
    }
    val digitColor = when {
        isCritical && (isActive || remainingMs == 0L) -> palette.criticalColor
        isLow && isActive -> palette.lowTimeColor
        isActive -> palette.digitActive
        else -> palette.digitInactive
    }
    val displayWidth = when {
        isUnlimited -> 28.dp
        display.showsHours -> digitHeight * 3.85f
        showTenths -> digitHeight * 2.75f
        else -> digitHeight * 2.90f
    }

    Surface(
        color = palette.panelFill,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.border(if (isActive) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(8.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (!prefix.isNullOrBlank()) {
                Text(
                    text = prefix,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isActive) palette.accentText else palette.mutedText
                )
            }
            Box(
                modifier = Modifier
                    .width(displayWidth)
                    .height(digitHeight),
                contentAlignment = Alignment.Center
            ) {
                LedSevenSegmentDisplay(
                    display = display,
                    digitColor = digitColor,
                    ghostColor = palette.ghostSegment,
                    colonAlpha = colonAlpha,
                    slantEnabled = true,
                    showGlow = isActive || isLow,
                    isUnlimited = isUnlimited,
                    modifier = Modifier.matchParentSize()
                )
            }
            if (!badgeText.isNullOrBlank()) {
                val badgeColor = if (badgeText.contains("2/2")) palette.criticalColor else palette.accentText
                Text(
                    text = badgeText,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = badgeColor,
                    modifier = Modifier
                        .background(badgeColor.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}

/**
 * Bloque LED 7-segmentos mediano (~`34.sp` equiv.) para `TwoPlayerOfflineCenteredLayout` (`AUT-103`).
 */
@Composable
fun CompactLedClockBlock(
    remainingMs: Long,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    isUnlimited: Boolean = false
) {
    val palette = rememberAppSyncedLedPalette()
    val isLow = !isUnlimited && remainingMs in 1L..ProLedClockState.LOW_TIME_MS
    val isCritical = !isUnlimited && remainingMs in 1L..ProLedClockState.CRITICAL_TIME_MS
    val showTenths = !isUnlimited && remainingMs in 0L until ProLedClockState.LOW_TIME_MS
    val display = remember(remainingMs, showTenths) {
        ProLedClockState.formatClockParts(remainingMs, showTenths = showTenths)
    }
    val colonAlpha = if (isActive && !isUnlimited) {
        val transition = rememberInfiniteTransition(label = "blockLedColon")
        val anim by transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(animation = tween(durationMillis = 520), repeatMode = RepeatMode.Reverse),
            label = "blockColonAlpha"
        )
        anim
    } else {
        1f
    }
    val digitColor = when {
        isCritical && (isActive || remainingMs == 0L) -> palette.criticalColor
        isLow && isActive -> palette.lowTimeColor
        isActive -> palette.digitActive
        else -> palette.digitInactive
    }
    Box(
        modifier = modifier
            .width(126.dp)
            .height(42.dp)
            .background(palette.panelFill, RoundedCornerShape(9.dp))
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = when {
                    isActive && isCritical -> palette.criticalColor
                    isActive && isLow -> palette.lowTimeColor
                    isActive -> palette.activeBorder
                    else -> Color.Transparent
                },
                shape = RoundedCornerShape(9.dp)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        LedSevenSegmentDisplay(
            display = display,
            digitColor = digitColor,
            ghostColor = palette.ghostSegment,
            colonAlpha = colonAlpha,
            slantEnabled = true,
            showGlow = isActive || isLow,
            isUnlimited = isUnlimited,
            modifier = Modifier.matchParentSize()
        )
    }
}
