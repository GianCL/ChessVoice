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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.BoardPalette
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.BoardBorderStyle
import com.chessvoice.core.data.BoardCoordinateStyle
import com.chessvoice.core.data.BoardThemeCatalog

/**
 * Preferencias y acciones globales de borde exterior (`AUT-42`–`AUT-45`).
 */
data class BoardBorderActions(
    val borderStyle: BoardBorderStyle,
    val onSelectBorderStyle: (BoardBorderStyle) -> Unit
)

val LocalBoardBorderStyle = compositionLocalOf { BoardBorderStyle.SOLID }
val LocalBoardBorderActions = compositionLocalOf<BoardBorderActions?> { null }
val LocalShowBoardFrame = compositionLocalOf { true }

/**
 * Política global de marco exterior del tablero (`AUT-78`):
 * cuando `showBoardFrame == false`, ninguna pantalla dibuja borde/marco ni padding extra.
 */
object BoardFramePolicy {
    fun resolveShouldDrawFrame(showBoardFrame: Boolean, compactPreview: Boolean): Boolean =
        showBoardFrame && !compactPreview

    fun resolveBoardEdgePaddingDp(showBoardFrame: Boolean): Int =
        if (showBoardFrame) 4 else 0

    fun resolveBoardCornerDp(showBoardFrame: Boolean, edgeToEdge: Boolean, compactPreview: Boolean): Int =
        if ((!showBoardFrame && edgeToEdge) || (edgeToEdge && compactPreview)) 0 else 4
}

private const val STRONG_WHITE_HEX = "#FFFFFF"
private const val STRONG_DARK_HEX = "#0B1220"
internal const val OUTER_COORD_MIN_CONTRAST = 4.5

private fun Color.toHexRgbString(): String {
    val r = (red * 255f).toInt().coerceIn(0, 255)
    val g = (green * 255f).toInt().coerceIn(0, 255)
    val b = (blue * 255f).toInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(r, g, b)
}

internal fun resolveOuterCoordTextColor(frameBg: Color): Color {
    val bgHex = frameBg.toHexRgbString()
    val whiteRatio = BoardThemeCatalog.contrastRatio(bgHex, STRONG_WHITE_HEX)
    val darkRatio = BoardThemeCatalog.contrastRatio(bgHex, STRONG_DARK_HEX)
    val chosen = if (whiteRatio >= darkRatio) STRONG_WHITE_HEX else STRONG_DARK_HEX
    return Color(BoardThemeCatalog.parseHexColorArgb(chosen))
}

internal fun computeOuterCoordinateCellSize(boardSizeDp: Float): Float =
    (boardSizeDp / 8f).coerceAtLeast(0f)

internal fun outerCoordinateLabels(flipped: Boolean): Pair<List<Char>, List<Char>> {
    val files = if (flipped) ('h' downTo 'a').toList() else ('a'..'h').toList()
    val ranks = if (flipped) ('1'..'8').toList() else ('8' downTo '1').toList()
    return files to ranks
}

internal fun shouldDrawOuterCoordinates(
    showCoordinates: Boolean,
    compactPreview: Boolean,
    coordinateStyle: BoardCoordinateStyle
): Boolean = showCoordinates && !compactPreview && coordinateStyle != BoardCoordinateStyle.INSIDE

/**
 * Cuando las coordenadas exteriores están activas, se dibujan **siempre en los 4 lados**
 * (`1–8` izquierda/derecha y `a–h` arriba/abajo) centradas con `cellSize = boardSize / 8f`.
 */
internal fun shouldDrawAllFourOuterSides(
    showCoordinates: Boolean,
    compactPreview: Boolean,
    coordinateStyle: BoardCoordinateStyle
): Boolean = shouldDrawOuterCoordinates(showCoordinates, compactPreview, coordinateStyle)

/**
 * Marco exterior premium con 3 acabados (`SOLID`, `DOUBLE_BEVEL`, `SOFT_TACTILE`) y coordenadas
 * en los 4 lados alineadas al centro exacto de cada casilla (`cellSize = innerBoardDp / 8f`).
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
    val coordFg = resolveOuterCoordTextColor(resolvedFrameBg)
    val coordFontSize = if (kidsBold) 13.5.sp else 12.5.sp
    val coordWeight = FontWeight.ExtraBold
    val gutterDp = when {
        !drawOuter -> 0.dp
        kidsBold -> 24.dp
        else -> 22.dp
    }
    val coordTextStyle = TextStyle(
        fontSize = coordFontSize,
        fontWeight = coordWeight,
        lineHeight = coordFontSize,
        textAlign = TextAlign.Center,
        color = coordFg,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )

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
    val innerRimWidth = if (borderStyle == BoardBorderStyle.DOUBLE_BEVEL) 1.5.dp else 0.8.dp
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

    val (fileChars, rankChars) = outerCoordinateLabels(flipped)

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

        BoxWithConstraints(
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
            val sideGutter = if (drawOuter) gutterDp else 0.dp
            // Mide exactamente el tablero interior 8×8 y deriva `cellSize = innerBoardDp / 8f`
            val innerBoardDp = (maxWidth - sideGutter * 2).coerceAtLeast(8.dp)
            val cellSizeDp = computeOuterCoordinateCellSize(innerBoardDp.value).dp

            Column(modifier = Modifier.fillMaxWidth()) {
                // Tira superior: a–h alineadas exactamente al centro de cada columna
                if (drawOuter) {
                    OuterFileRow(
                        fileChars = fileChars,
                        sideGutterDp = sideGutter,
                        gutterHeightDp = gutterDp,
                        cellSizeDp = cellSizeDp,
                        textStyle = coordTextStyle,
                        kidsBold = kidsBold,
                        coordFg = coordFg
                    )
                }

                // Fila central: 1–8 izq | tablero 8×8 exacto | 1–8 der
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (drawOuter) {
                        OuterRankColumn(
                            rankChars = rankChars,
                            gutterWidthDp = gutterDp,
                            cellSizeDp = cellSizeDp,
                            textStyle = coordTextStyle,
                            kidsBold = kidsBold,
                            coordFg = coordFg
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(innerBoardDp)
                            .clip(innerCornerShape)
                            .border(width = innerRimWidth, color = innerRimColor, shape = innerCornerShape)
                    ) {
                        content()
                    }

                    if (drawOuter) {
                        OuterRankColumn(
                            rankChars = rankChars,
                            gutterWidthDp = gutterDp,
                            cellSizeDp = cellSizeDp,
                            textStyle = coordTextStyle,
                            kidsBold = kidsBold,
                            coordFg = coordFg
                        )
                    }
                }

                // Tira inferior: a–h alineadas exactamente al centro de cada columna
                if (drawOuter) {
                    OuterFileRow(
                        fileChars = fileChars,
                        sideGutterDp = sideGutter,
                        gutterHeightDp = gutterDp,
                        cellSizeDp = cellSizeDp,
                        textStyle = coordTextStyle,
                        kidsBold = kidsBold,
                        coordFg = coordFg
                    )
                }
            }
        }
    }
}

@Composable
private fun OuterFileRow(
    fileChars: List<Char>,
    sideGutterDp: Dp,
    gutterHeightDp: Dp,
    cellSizeDp: Dp,
    textStyle: TextStyle,
    kidsBold: Boolean,
    coordFg: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(gutterHeightDp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(modifier = Modifier.width(sideGutterDp))
        fileChars.forEach { ch ->
            Box(
                modifier = Modifier
                    .width(cellSizeDp)
                    .height(gutterHeightDp),
                contentAlignment = Alignment.Center
            ) {
                OuterCoordGlyph(
                    label = ch.toString(),
                    textStyle = textStyle,
                    kidsBold = kidsBold,
                    coordFg = coordFg
                )
            }
        }
        Spacer(modifier = Modifier.width(sideGutterDp))
    }
}

@Composable
private fun OuterRankColumn(
    rankChars: List<Char>,
    gutterWidthDp: Dp,
    cellSizeDp: Dp,
    textStyle: TextStyle,
    kidsBold: Boolean,
    coordFg: Color
) {
    Column(
        modifier = Modifier.width(gutterWidthDp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rankChars.forEach { ch ->
            Box(
                modifier = Modifier
                    .width(gutterWidthDp)
                    .height(cellSizeDp),
                contentAlignment = Alignment.Center
            ) {
                OuterCoordGlyph(
                    label = ch.toString(),
                    textStyle = textStyle,
                    kidsBold = kidsBold,
                    coordFg = coordFg
                )
            }
        }
    }
}

@Composable
private fun OuterCoordGlyph(
    label: String,
    textStyle: TextStyle,
    kidsBold: Boolean,
    coordFg: Color
) {
    if (kidsBold) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(coordFg.copy(alpha = 0.14f))
                .padding(horizontal = 3.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(text = label, style = textStyle, maxLines = 1)
        }
    } else {
        Text(text = label, style = textStyle, maxLines = 1)
    }
}

/**
 * Selector visual de los 3 modelos de borde premium con **vista previa de 4 lados**
 * conectada al tema activo y contraste reforzado de coordenadas.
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
                        Box(modifier = Modifier.size(46.dp)) {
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
                                    .padding(if (showCoordinates) 8.dp else 3.dp)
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
                            if (showCoordinates) {
                                val miniStyle = TextStyle(
                                    fontSize = 6.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    lineHeight = 6.sp,
                                    color = coordFg,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                )
                                Text("a", style = miniStyle, modifier = Modifier.align(Alignment.TopCenter).padding(top = 1.dp))
                                Text("a", style = miniStyle, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (style == BoardBorderStyle.SOFT_TACTILE) 4.dp else 1.dp))
                                Text("1", style = miniStyle, modifier = Modifier.align(Alignment.CenterStart).padding(start = 2.dp))
                                Text("1", style = miniStyle, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp))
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
