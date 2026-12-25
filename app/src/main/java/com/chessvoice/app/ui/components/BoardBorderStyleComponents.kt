package com.chessvoice.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Brush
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
 * Preferencias y acciones globales de borde exterior (`AUT-42` / `AUT-43`).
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
 * AUT-43: cuando las coordenadas exteriores están activas, se dibujan **siempre en los 4 lados**
 * (`1–8` izquierda/derecha y `a–h` arriba/abajo) centradas con cada casilla.
 */
internal fun shouldDrawAllFourOuterSides(
    showCoordinates: Boolean,
    compactPreview: Boolean,
    coordinateStyle: BoardCoordinateStyle
): Boolean = shouldDrawOuterCoordinates(showCoordinates, compactPreview, coordinateStyle)

/**
 * Marco exterior premium con 3 acabados (`SOLID`, `DOUBLE_BEVEL`, `SOFT_TACTILE`) y coordenadas
 * en los 4 lados (cuando `showCoordinates = true` y `coordinateStyle != INSIDE`), sin invadir
 * casillas y conservando exactitud al píxel en los hitboxes de toque/arrastre.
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
    val backdrop = LocalBoardBackdropPalette.current
    val resolvedFrameBg = backdrop?.frameBackground ?: harmony.frameBackground
    val resolvedFrameBorder = backdrop?.frameBorder ?: harmony.frameBorder
    val drawOuter = shouldDrawOuterCoordinates(showCoordinates, compactPreview = false, coordinateStyle = coordinateStyle)
    val kidsBold = coordinateStyle == BoardCoordinateStyle.KIDS_BOLD
    val coordFg = backdrop?.coordOnFrame ?: resolveOuterCoordTextColor(resolvedFrameBg)
    val coordFontSize = if (kidsBold) 11.sp else 9.5.sp
    val coordWeight = if (kidsBold) FontWeight.ExtraBold else FontWeight.Bold
    val gutterDp = when {
        !drawOuter -> 0.dp
        kidsBold -> 17.dp
        else -> 15.dp
    }

    val outerShape = when (borderStyle) {
        BoardBorderStyle.SOLID -> RoundedCornerShape(8.dp)
        BoardBorderStyle.DOUBLE_BEVEL -> RoundedCornerShape(10.dp)
        BoardBorderStyle.SOFT_TACTILE -> RoundedCornerShape(20.dp)
    }
    val innerCornerShape = when (borderStyle) {
        BoardBorderStyle.SOLID -> RoundedCornerShape(2.dp)
        BoardBorderStyle.DOUBLE_BEVEL -> RoundedCornerShape(3.dp)
        BoardBorderStyle.SOFT_TACTILE -> RoundedCornerShape(12.dp)
    }
    val lipColor = lerp(resolvedFrameBg, Color.Black, 0.48f)
    val frameBrush = when (borderStyle) {
        BoardBorderStyle.SOLID -> Brush.verticalGradient(
            listOf(resolvedFrameBg, lerp(resolvedFrameBg, Color.Black, 0.08f))
        )
        BoardBorderStyle.DOUBLE_BEVEL -> Brush.verticalGradient(
            listOf(
                lerp(resolvedFrameBg, Color.White, 0.14f),
                resolvedFrameBg,
                lerp(resolvedFrameBg, Color.Black, 0.18f)
            )
        )
        BoardBorderStyle.SOFT_TACTILE -> Brush.verticalGradient(
            listOf(
                lerp(resolvedFrameBg, Color.White, 0.10f),
                lerp(resolvedFrameBg, Color.Black, 0.12f)
            )
        )
    }
    val outerBorderColor = when (borderStyle) {
        BoardBorderStyle.SOLID -> resolvedFrameBorder.copy(alpha = 0.85f)
        BoardBorderStyle.DOUBLE_BEVEL -> lerp(resolvedFrameBorder, Color.White, 0.25f)
        BoardBorderStyle.SOFT_TACTILE -> resolvedFrameBorder.copy(alpha = 0.92f)
    }
    val innerRimColor = when (borderStyle) {
        BoardBorderStyle.SOLID -> resolvedFrameBorder.copy(alpha = 0.45f)
        BoardBorderStyle.DOUBLE_BEVEL -> lerp(resolvedFrameBorder, Color.White, 0.18f).copy(alpha = 0.92f)
        BoardBorderStyle.SOFT_TACTILE -> resolvedFrameBorder.copy(alpha = 0.65f)
    }
    val innerBorderPadding = when (borderStyle) {
        BoardBorderStyle.SOLID -> 3.dp
        BoardBorderStyle.DOUBLE_BEVEL -> 4.dp
        BoardBorderStyle.SOFT_TACTILE -> 5.dp
    }

    val rankChars = if (flipped) ('1'..'8').toList() else ('8' downTo '1').toList()
    val fileChars = if (flipped) ('h' downTo 'a').toList() else ('a'..'h').toList()

    Box(modifier = modifier.fillMaxWidth()) {
        // Bisel 3D inferior profundo para SOFT_TACTILE
        if (borderStyle == BoardBorderStyle.SOFT_TACTILE) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(top = 5.dp)
                    .background(lipColor, outerShape)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (borderStyle == BoardBorderStyle.SOFT_TACTILE) Modifier.padding(bottom = 5.dp) else Modifier)
                .clip(outerShape)
                .background(frameBrush)
                .border(
                    width = when (borderStyle) {
                        BoardBorderStyle.SOLID -> 1.8.dp
                        BoardBorderStyle.DOUBLE_BEVEL -> 2.dp
                        BoardBorderStyle.SOFT_TACTILE -> 1.8.dp
                    },
                    color = outerBorderColor,
                    shape = outerShape
                )
                .padding(innerBorderPadding)
        ) {
            // Tira superior: a–h
            if (drawOuter) {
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

            // Fila central: 1–8 izq | tablero 8×8 exacto | 1–8 der
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val sideGutter = if (drawOuter) gutterDp else 0.dp
                val innerBoardDp = (maxWidth - sideGutter * 2).coerceAtLeast(1.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (drawOuter) {
                        OuterRankColumn(
                            rankChars = rankChars,
                            gutterDp = gutterDp,
                            boardHeightDp = innerBoardDp,
                            fontSize = coordFontSize,
                            fontWeight = coordWeight,
                            color = coordFg
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(innerBoardDp)
                            .clip(innerCornerShape)
                            .border(
                                width = if (borderStyle == BoardBorderStyle.DOUBLE_BEVEL) 1.5.dp else 0.8.dp,
                                color = innerRimColor,
                                shape = innerCornerShape
                            )
                    ) {
                        content()
                    }

                    if (drawOuter) {
                        OuterRankColumn(
                            rankChars = rankChars,
                            gutterDp = gutterDp,
                            boardHeightDp = innerBoardDp,
                            fontSize = coordFontSize,
                            fontWeight = coordWeight,
                            color = coordFg
                        )
                    }
                }
            }

            // Tira inferior: a–h
            if (drawOuter) {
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
        }
    }
}

@Composable
private fun OuterRankColumn(
    rankChars: List<Char>,
    gutterDp: androidx.compose.ui.unit.Dp,
    boardHeightDp: androidx.compose.ui.unit.Dp,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    color: Color
) {
    Column(
        modifier = Modifier
            .width(gutterDp)
            .height(boardHeightDp),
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
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    color = color,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Selector visual de los 3 modelos de borde premium con **vista previa de 4 lados**
 * conectada al tema activo y contraste adaptativo de coordenadas.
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
    val lipColor = lerp(harmony.frameBackground, Color.Black, 0.48f)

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
                            BoardBorderStyle.SOLID -> RoundedCornerShape(5.dp)
                            BoardBorderStyle.DOUBLE_BEVEL -> RoundedCornerShape(6.dp)
                            BoardBorderStyle.SOFT_TACTILE -> RoundedCornerShape(10.dp)
                        }
                        val previewBrush = when (style) {
                            BoardBorderStyle.SOLID -> Brush.verticalGradient(
                                listOf(harmony.frameBackground, harmony.frameBackground)
                            )
                            BoardBorderStyle.DOUBLE_BEVEL -> Brush.verticalGradient(
                                listOf(
                                    lerp(harmony.frameBackground, Color.White, 0.16f),
                                    lerp(harmony.frameBackground, Color.Black, 0.18f)
                                )
                            )
                            BoardBorderStyle.SOFT_TACTILE -> Brush.verticalGradient(
                                listOf(
                                    lerp(harmony.frameBackground, Color.White, 0.10f),
                                    lerp(harmony.frameBackground, Color.Black, 0.14f)
                                )
                            )
                        }
                        Box(modifier = Modifier.size(44.dp)) {
                            if (style == BoardBorderStyle.SOFT_TACTILE) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .padding(top = 3.dp)
                                        .background(lipColor, previewShape)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .then(if (style == BoardBorderStyle.SOFT_TACTILE) Modifier.padding(bottom = 3.dp) else Modifier)
                                    .clip(previewShape)
                                    .background(previewBrush)
                                    .border(
                                        width = if (style == BoardBorderStyle.DOUBLE_BEVEL) 2.dp else 1.2.dp,
                                        color = harmony.frameBorder,
                                        shape = previewShape
                                    )
                                    .padding(if (showCoordinates) 7.dp else 3.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(if (style == BoardBorderStyle.SOFT_TACTILE) 4.dp else 1.dp))
                                        .border(
                                            width = if (style == BoardBorderStyle.DOUBLE_BEVEL) 1.dp else 0.6.dp,
                                            color = harmony.frameBorder.copy(alpha = 0.8f),
                                            shape = RoundedCornerShape(if (style == BoardBorderStyle.SOFT_TACTILE) 4.dp else 1.dp)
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
                            }
                            // Vista previa de coordenadas en los 4 lados
                            if (showCoordinates) {
                                Text("a", fontSize = 5.sp, fontWeight = FontWeight.ExtraBold, color = coordFg, modifier = Modifier.align(Alignment.TopCenter).padding(top = 0.5.dp))
                                Text("a", fontSize = 5.sp, fontWeight = FontWeight.ExtraBold, color = coordFg, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (style == BoardBorderStyle.SOFT_TACTILE) 3.dp else 0.5.dp))
                                Text("1", fontSize = 5.sp, fontWeight = FontWeight.ExtraBold, color = coordFg, modifier = Modifier.align(Alignment.CenterStart).padding(start = 2.dp))
                                Text("1", fontSize = 5.sp, fontWeight = FontWeight.ExtraBold, color = coordFg, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp))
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
