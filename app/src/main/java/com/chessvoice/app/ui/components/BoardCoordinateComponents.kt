package com.chessvoice.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.BoardPalette
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.BoardCoordinateStyle
import kotlin.math.roundToInt

/**
 * Preferencias y acciones globales de coordenadas (`AUT-40-BOARD-COORDINATES-TOGGLE-AND-STYLES`).
 * Propagadas desde `MainActivity.kt` para aplicarse al instante en Partida, Tácticas, A ciegas,
 * Academia y Dino Tácticas sin inflar `TwoPlayerMatchScreen.kt`.
 */
data class BoardCoordinateActions(
    val showCoordinates: Boolean,
    val coordinateStyle: BoardCoordinateStyle,
    val onToggleShow: (Boolean) -> Unit,
    val onSelectStyle: (BoardCoordinateStyle) -> Unit
)

val LocalBoardCoordinateStyle = compositionLocalOf { BoardCoordinateStyle.EDGES }
val LocalBoardCoordinateActions = compositionLocalOf<BoardCoordinateActions?> { null }

/**
 * Capa visual de coordenadas independiente de `hidePieces` (funciona intacta en modo A ciegas,
 * sin afectar resaltado `lastMove` ni barra de replay).
 */
@Composable
fun BoardCoordinateLayer(
    palette: BoardPalette,
    flipped: Boolean,
    squarePx: Float,
    squareSizeDp: Dp,
    style: BoardCoordinateStyle,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        val harmony = resolveBoardThemeHarmony(palette)
        when (style) {
            BoardCoordinateStyle.EDGES -> {
                RenderEdgeRanks(harmony, flipped, squarePx, squareSizeDp, onRightSide = false, kidsBold = false)
                RenderEdgeFiles(harmony, flipped, squarePx, squareSizeDp, onTopSide = false, kidsBold = false)
            }
            BoardCoordinateStyle.ALL_SIDES -> {
                RenderEdgeRanks(harmony, flipped, squarePx, squareSizeDp, onRightSide = false, kidsBold = false)
                RenderEdgeRanks(harmony, flipped, squarePx, squareSizeDp, onRightSide = true, kidsBold = false)
                RenderEdgeFiles(harmony, flipped, squarePx, squareSizeDp, onTopSide = false, kidsBold = false)
                RenderEdgeFiles(harmony, flipped, squarePx, squareSizeDp, onTopSide = true, kidsBold = false)
            }
            BoardCoordinateStyle.KIDS_BOLD -> {
                RenderEdgeRanks(harmony, flipped, squarePx, squareSizeDp, onRightSide = false, kidsBold = true)
                RenderEdgeFiles(harmony, flipped, squarePx, squareSizeDp, onTopSide = false, kidsBold = true)
            }
            BoardCoordinateStyle.INSIDE -> {
                for (row in 0..7) {
                    val rank = if (flipped) row else 7 - row
                    for (col in 0..7) {
                        val file = if (flipped) 7 - col else col
                        val sq = Square.of(file, rank)
                        val coordColor = (if (sq.isLightSquare) harmony.coordOnLight else harmony.coordOnDark)
                            .copy(alpha = 0.68f)
                        Box(
                            modifier = Modifier
                                .offset { IntOffset((col * squarePx).roundToInt(), (row * squarePx).roundToInt()) }
                                .size(squareSizeDp),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Text(
                                text = sq.algebraic,
                                color = coordColor,
                                fontSize = 8.sp,
                                lineHeight = 8.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(start = 2.dp, bottom = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderEdgeRanks(
    harmony: BoardThemeHarmony,
    flipped: Boolean,
    squarePx: Float,
    squareSizeDp: Dp,
    onRightSide: Boolean,
    kidsBold: Boolean
) {
    val file = if (flipped == onRightSide) 0 else 7
    val xPx = if (onRightSide) (7 * squarePx).roundToInt() else 0
    for (row in 0..7) {
        val rank = if (flipped) row else 7 - row
        val sq = Square.of(file, rank)
        val coordColor = if (sq.isLightSquare) harmony.coordOnLight else harmony.coordOnDark
        Box(
            modifier = Modifier
                .offset { IntOffset(xPx, (row * squarePx).roundToInt()) }
                .size(squareSizeDp),
            contentAlignment = if (onRightSide) Alignment.TopEnd else Alignment.TopStart
        ) {
            CoordinateBadgeText(
                text = sq.rankChar.toString(),
                textColor = coordColor,
                scrimColor = if (sq.isLightSquare) harmony.kidsScrimOnLight else harmony.kidsScrimOnDark,
                kidsFgColor = if (sq.isLightSquare) harmony.kidsFgOnLight else harmony.kidsFgOnDark,
                kidsBold = kidsBold,
                modifier = Modifier.padding(
                    start = if (onRightSide) 0.dp else 2.dp,
                    end = if (onRightSide) 2.dp else 0.dp,
                    top = 1.dp
                )
            )
        }
    }
}

@Composable
private fun RenderEdgeFiles(
    harmony: BoardThemeHarmony,
    flipped: Boolean,
    squarePx: Float,
    squareSizeDp: Dp,
    onTopSide: Boolean,
    kidsBold: Boolean
) {
    val rank = if (flipped == onTopSide) 0 else 7
    val yPx = if (onTopSide) 0 else (7 * squarePx).roundToInt()
    for (col in 0..7) {
        val file = if (flipped) 7 - col else col
        val sq = Square.of(file, rank)
        val coordColor = if (sq.isLightSquare) harmony.coordOnLight else harmony.coordOnDark
        Box(
            modifier = Modifier
                .offset { IntOffset((col * squarePx).roundToInt(), yPx) }
                .size(squareSizeDp),
            contentAlignment = if (onTopSide) Alignment.TopEnd else Alignment.BottomEnd
        ) {
            CoordinateBadgeText(
                text = sq.fileChar.toString(),
                textColor = coordColor,
                scrimColor = if (sq.isLightSquare) harmony.kidsScrimOnLight else harmony.kidsScrimOnDark,
                kidsFgColor = if (sq.isLightSquare) harmony.kidsFgOnLight else harmony.kidsFgOnDark,
                kidsBold = kidsBold,
                modifier = Modifier.padding(
                    end = 3.dp,
                    top = if (onTopSide) 1.dp else 0.dp,
                    bottom = if (onTopSide) 0.dp else 1.dp
                )
            )
        }
    }
}

@Composable
private fun CoordinateBadgeText(
    text: String,
    textColor: Color,
    scrimColor: Color,
    kidsFgColor: Color,
    kidsBold: Boolean,
    modifier: Modifier = Modifier
) {
    if (kidsBold) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(4.dp))
                .background(scrimColor)
                .padding(horizontal = 3.dp, vertical = 0.5.dp)
        ) {
            Text(
                text = text,
                color = kidsFgColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 11.sp
            )
        }
    } else {
        Text(
            text = text,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 10.sp,
            modifier = modifier
        )
    }
}

/**
 * Selector compacto de interruptor `Coordenadas` (Sí/No) + 4 tarjetas con vista previa 2×2.
 */
@Composable
fun BoardCoordinatesControlSection(
    showCoordinates: Boolean,
    selectedStyle: BoardCoordinateStyle,
    palette: BoardPalette,
    onToggleShow: (Boolean) -> Unit,
    onSelectStyle: (BoardCoordinateStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            color = ChessVoiceColors.SurfaceElevated,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Coordenadas",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary
                    )
                    Text(
                        text = if (showCoordinates) selectedStyle.displayNameEs else "Ocultas",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (showCoordinates) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary
                    )
                }
                // Control directo: Con coordenadas / Sin coordenadas
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChessVoiceColors.Surface, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = if (showCoordinates) ChessVoiceColors.AccentEmerald else Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onToggleShow(true) }
                    ) {
                        Text(
                            text = "Con coordenadas",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (showCoordinates) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    Surface(
                        color = if (!showCoordinates) ChessVoiceColors.AccentBlue else Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onToggleShow(false) }
                    ) {
                        Text(
                            text = "Sin coordenadas",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!showCoordinates) Color.White else ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        }

        if (showCoordinates) {
            val rows = BoardCoordinateStyle.entries.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        pair.forEach { style ->
                            CoordinateStylePreviewCard(
                                style = style,
                                selected = selectedStyle == style,
                                palette = palette,
                                onClick = { onSelectStyle(style) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoordinateStylePreviewCard(
    style: BoardCoordinateStyle,
    selected: Boolean,
    palette: BoardPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .border(
                width = if (selected) 1.6.dp else 1.dp,
                color = if (selected) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Mini vista previa 2×2 coherente con el tema de tablero elegido
            MiniCoordinatePreviewBox(style = style, palette = palette)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = style.displayNameEs,
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = style.shortHintEs,
                    fontSize = 9.sp,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MiniCoordinatePreviewBox(
    style: BoardCoordinateStyle,
    palette: BoardPalette,
    modifier: Modifier = Modifier
) {
    val sqSize = 18.dp
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .border(0.8.dp, ChessVoiceColors.Divider, RoundedCornerShape(5.dp))
    ) {
        Row {
            MiniPreviewSquare(
                bg = palette.lightSquare,
                fg = palette.coordOnLight,
                topLeftLabel = if (style == BoardCoordinateStyle.EDGES || style == BoardCoordinateStyle.ALL_SIDES || style == BoardCoordinateStyle.KIDS_BOLD) "2" else "",
                topRightLabel = if (style == BoardCoordinateStyle.ALL_SIDES) "a" else "",
                bottomLeftLabel = if (style == BoardCoordinateStyle.INSIDE) "a2" else "",
                kidsBold = style == BoardCoordinateStyle.KIDS_BOLD,
                isLight = true,
                size = sqSize
            )
            MiniPreviewSquare(
                bg = palette.darkSquare,
                fg = palette.coordOnDark,
                topRightLabel = if (style == BoardCoordinateStyle.ALL_SIDES) "2" else "",
                bottomLeftLabel = if (style == BoardCoordinateStyle.INSIDE) "b2" else "",
                kidsBold = style == BoardCoordinateStyle.KIDS_BOLD,
                isLight = false,
                size = sqSize
            )
        }
        Row {
            MiniPreviewSquare(
                bg = palette.darkSquare,
                fg = palette.coordOnDark,
                topLeftLabel = if (style == BoardCoordinateStyle.EDGES || style == BoardCoordinateStyle.ALL_SIDES || style == BoardCoordinateStyle.KIDS_BOLD) "1" else "",
                bottomLeftLabel = if (style == BoardCoordinateStyle.INSIDE) "a1" else "",
                bottomRightLabel = if (style == BoardCoordinateStyle.EDGES || style == BoardCoordinateStyle.ALL_SIDES || style == BoardCoordinateStyle.KIDS_BOLD) "a" else "",
                kidsBold = style == BoardCoordinateStyle.KIDS_BOLD,
                isLight = false,
                size = sqSize
            )
            MiniPreviewSquare(
                bg = palette.lightSquare,
                fg = palette.coordOnLight,
                bottomLeftLabel = if (style == BoardCoordinateStyle.INSIDE) "b1" else "",
                bottomRightLabel = if (style == BoardCoordinateStyle.EDGES || style == BoardCoordinateStyle.ALL_SIDES || style == BoardCoordinateStyle.KIDS_BOLD) "b" else "",
                kidsBold = style == BoardCoordinateStyle.KIDS_BOLD,
                isLight = true,
                size = sqSize
            )
        }
    }
}

@Composable
private fun MiniPreviewSquare(
    bg: Color,
    fg: Color,
    size: Dp,
    isLight: Boolean,
    kidsBold: Boolean,
    topLeftLabel: String = "",
    topRightLabel: String = "",
    bottomLeftLabel: String = "",
    bottomRightLabel: String = ""
) {
    Box(
        modifier = Modifier
            .size(size)
            .background(bg)
    ) {
        if (topLeftLabel.isNotEmpty()) {
            val col = if (kidsBold) (if (isLight) Color(0xFF0F172A) else Color.White) else fg
            Text(
                text = topLeftLabel,
                fontSize = if (kidsBold) 7.5.sp else 6.sp,
                fontWeight = if (kidsBold) FontWeight.ExtraBold else FontWeight.Bold,
                color = col,
                lineHeight = 7.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 1.dp)
            )
        }
        if (topRightLabel.isNotEmpty()) {
            Text(
                text = topRightLabel,
                fontSize = 6.sp,
                fontWeight = FontWeight.Bold,
                color = fg,
                lineHeight = 6.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 1.dp)
            )
        }
        if (bottomLeftLabel.isNotEmpty()) {
            Text(
                text = bottomLeftLabel,
                fontSize = 5.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = fg.copy(alpha = 0.78f),
                lineHeight = 6.sp,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 1.dp)
            )
        }
        if (bottomRightLabel.isNotEmpty()) {
            val col = if (kidsBold) (if (isLight) Color(0xFF0F172A) else Color.White) else fg
            Text(
                text = bottomRightLabel,
                fontSize = if (kidsBold) 7.5.sp else 6.sp,
                fontWeight = if (kidsBold) FontWeight.ExtraBold else FontWeight.Bold,
                color = col,
                lineHeight = 7.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 1.dp)
            )
        }
    }
}
