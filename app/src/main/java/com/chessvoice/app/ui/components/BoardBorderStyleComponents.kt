package com.chessvoice.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.BoardPalette
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.BoardBorderStyle
import com.chessvoice.core.data.BoardCoordinateStyle
import com.chessvoice.core.data.BoardThemeCatalog

/**
 * Preferencias y acciones globales de borde exterior (`AUT-42-OUTER-COORDINATES-AND-3-BORDER-STYLES`).
 */
data class BoardBorderActions(
    val borderStyle: BoardBorderStyle,
    val onSelectBorderStyle: (BoardBorderStyle) -> Unit
)

val LocalBoardBorderStyle = compositionLocalOf { BoardBorderStyle.SOLID }
val LocalBoardBorderActions = compositionLocalOf<BoardBorderActions?> { null }

private fun Color.toHexRgbString(): String {
    val r = (red * 255f).toInt().coerceIn(0, 255)
    val g = (green * 255f).toInt().coerceIn(0, 255)
    val b = (blue * 255f).toInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(r, g, b)
}

internal fun resolveOuterCoordTextColor(frameBg: Color): Color {
    val hex = BoardThemeCatalog.adaptiveCoordinateColorHex(
        squareHex = frameBg.toHexRgbString(),
        preferredOppositeHex = "#F8FAFC"
    )
    return Color(BoardThemeCatalog.parseHexColorArgb(hex))
}

internal fun shouldDrawOuterCoordinates(
    showCoordinates: Boolean,
    compactPreview: Boolean,
    coordinateStyle: BoardCoordinateStyle
): Boolean = showCoordinates && !compactPreview && coordinateStyle != BoardCoordinateStyle.INSIDE

/**
 * Marco exterior con 3 estilos (`SOLID`, `DOUBLE_BEVEL`, `SOFT_TACTILE`) y coordenadas exteriores
 * que NO invaden ninguna casilla del tablero 8×8. El `pointerInput` del tablero interno conserva
 * precisión exacta al píxel en todos los estilos.
 */
@Composable
fun BoardOuterFrameContainer(
    palette: BoardPalette,
    flipped: Boolean,
    showCoordinates: Boolean,
    coordinateStyle: BoardCoordinateStyle,
    borderStyle: BoardBorderStyle,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val harmony = resolveBoardThemeHarmony(palette)
    val drawOuter = showCoordinates && coordinateStyle != BoardCoordinateStyle.INSIDE
    val allSides = drawOuter && coordinateStyle == BoardCoordinateStyle.ALL_SIDES
    val kidsBold = coordinateStyle == BoardCoordinateStyle.KIDS_BOLD
    val coordFg = resolveOuterCoordTextColor(harmony.frameBackground)
    val coordFontSize = if (kidsBold) 11.sp else 10.sp
    val coordWeight = if (kidsBold) FontWeight.ExtraBold else FontWeight.Bold
    val gutterDp = when {
        !drawOuter -> 0.dp
        kidsBold -> 17.dp
        else -> 15.dp
    }

    val outerShape = when (borderStyle) {
        BoardBorderStyle.SOLID -> RoundedCornerShape(6.dp)
        BoardBorderStyle.DOUBLE_BEVEL -> RoundedCornerShape(8.dp)
        BoardBorderStyle.SOFT_TACTILE -> RoundedCornerShape(18.dp)
    }
    val lipColor = lerp(harmony.frameBackground, Color.Black, 0.45f)
    val outerBorderColor = when (borderStyle) {
        BoardBorderStyle.SOLID -> harmony.frameBorder
        BoardBorderStyle.DOUBLE_BEVEL -> lerp(harmony.frameBorder, Color.White, 0.18f)
        BoardBorderStyle.SOFT_TACTILE -> harmony.frameBorder.copy(alpha = 0.85f)
    }
    val innerBorderPadding = when (borderStyle) {
        BoardBorderStyle.SOLID -> 3.dp
        BoardBorderStyle.DOUBLE_BEVEL -> 4.dp
        BoardBorderStyle.SOFT_TACTILE -> 5.dp
    }

    val rankChars = if (flipped) ('1'..'8').toList() else ('8' downTo '1').toList()
    val fileChars = if (flipped) ('h' downTo 'a').toList() else ('a'..'h').toList()

    Box(modifier = modifier.fillMaxWidth()) {
        // Bisel 3D inferior solo para SOFT_TACTILE
        if (borderStyle == BoardBorderStyle.SOFT_TACTILE) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(top = 4.dp)
                    .background(lipColor, outerShape)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (borderStyle == BoardBorderStyle.SOFT_TACTILE) Modifier.padding(bottom = 4.dp) else Modifier)
                .clip(outerShape)
                .background(harmony.frameBackground)
                .border(
                    width = if (borderStyle == BoardBorderStyle.DOUBLE_BEVEL) 2.dp else 1.5.dp,
                    color = outerBorderColor,
                    shape = outerShape
                )
                .padding(innerBorderPadding)
        ) {
            if (allSides) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(gutterDp)
                        .padding(horizontal = gutterDp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    fileChars.forEach { ch ->
                        Text(
                            text = ch.toString(),
                            fontSize = coordFontSize,
                            fontWeight = coordWeight,
                            color = coordFg,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val leftGutter = if (drawOuter) gutterDp else 0.dp
                val rightGutter = if (allSides) gutterDp else 0.dp
                val innerBoardDp = (maxWidth - leftGutter - rightGutter).coerceAtLeast(1.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (drawOuter) {
                        Column(
                            modifier = Modifier
                                .width(gutterDp)
                                .height(innerBoardDp),
                            verticalArrangement = Arrangement.SpaceEvenly,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            rankChars.forEach { ch ->
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = ch.toString(),
                                        fontSize = coordFontSize,
                                        fontWeight = coordWeight,
                                        color = coordFg,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    // Tablero 8×8 exacto con borde interno en DOUBLE_BEVEL
                    Box(
                        modifier = Modifier
                            .size(innerBoardDp)
                            .clip(
                                if (borderStyle == BoardBorderStyle.SOFT_TACTILE) {
                                    RoundedCornerShape(10.dp)
                                } else {
                                    RoundedCornerShape(2.dp)
                                }
                            )
                            .then(
                                if (borderStyle == BoardBorderStyle.DOUBLE_BEVEL) {
                                    Modifier.border(1.2.dp, harmony.frameBorder.copy(alpha = 0.85f), RoundedCornerShape(2.dp))
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        content()
                    }

                    if (allSides) {
                        Column(
                            modifier = Modifier
                                .width(gutterDp)
                                .height(innerBoardDp),
                            verticalArrangement = Arrangement.SpaceEvenly,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            rankChars.forEach { ch ->
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = ch.toString(),
                                        fontSize = coordFontSize,
                                        fontWeight = coordWeight,
                                        color = coordFg,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (drawOuter) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(gutterDp)
                        .padding(start = gutterDp, end = if (allSides) gutterDp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    fileChars.forEach { ch ->
                        Text(
                            text = ch.toString(),
                            fontSize = coordFontSize,
                            fontWeight = coordWeight,
                            color = coordFg,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Selector visual de los 3 estilos de borde exterior (`SOLID`, `DOUBLE_BEVEL`, `SOFT_TACTILE`)
 * conectado al tema activo y con vista previa de coordenadas exteriores.
 */
@Composable
fun BoardBorderStylePickerSection(
    selectedBorderStyle: BoardBorderStyle,
    palette: BoardPalette,
    showCoordinates: Boolean,
    onSelectBorderStyle: (BoardBorderStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val harmony = resolveBoardThemeHarmony(palette)
    val coordFg = resolveOuterCoordTextColor(harmony.frameBackground)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Borde del tablero",
            style = MaterialTheme.typography.labelMedium,
            color = ChessVoiceColors.TextPrimary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            BoardBorderStyle.entries.forEach { style ->
                val selected = style == selectedBorderStyle
                Surface(
                    color = if (selected) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(
                            width = if (selected) 1.6.dp else 1.dp,
                            color = if (selected) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectBorderStyle(style) }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val previewShape = when (style) {
                            BoardBorderStyle.SOLID -> RoundedCornerShape(4.dp)
                            BoardBorderStyle.DOUBLE_BEVEL -> RoundedCornerShape(5.dp)
                            BoardBorderStyle.SOFT_TACTILE -> RoundedCornerShape(9.dp)
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(previewShape)
                                .background(harmony.frameBackground)
                                .border(
                                    width = if (style == BoardBorderStyle.DOUBLE_BEVEL) 2.dp else 1.2.dp,
                                    color = harmony.frameBorder,
                                    shape = previewShape
                                )
                                .padding(if (showCoordinates) 5.dp else 3.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(if (style == BoardBorderStyle.SOFT_TACTILE) 4.dp else 1.dp))
                                    .then(
                                        if (style == BoardBorderStyle.DOUBLE_BEVEL) {
                                            Modifier.border(1.dp, harmony.frameBorder.copy(alpha = 0.8f), RoundedCornerShape(1.dp))
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                Row(modifier = Modifier.weight(1f)) {
                                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(harmony.lightSquare))
                                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(harmony.darkSquare))
                                }
                                Row(modifier = Modifier.weight(1f)) {
                                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(harmony.darkSquare))
                                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(harmony.lightSquare))
                                }
                            }
                            if (showCoordinates) {
                                Text(
                                    text = "a",
                                    fontSize = 5.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = coordFg,
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }
                        }
                        Text(
                            text = style.displayNameEs,
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = style.shortHintEs,
                            fontSize = 8.sp,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
