package com.chessvoice.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.Piece
import com.chessvoice.core.data.BoardThemeCatalog
import com.chessvoice.core.data.BoardThemeDefinition
import com.chessvoice.core.data.PieceSetId

/**
 * Selector visual de temas de tablero con **vista previa en miniatura 4×4** (AUT-CHESSVOICE-25).
 * Incluye los 8 temas oficiales de *Reyes del Ajedrez Web* + los 5 presets clásicos de Android.
 */
@Composable
fun BoardThemePreviewGrid(
    selectedThemeId: String,
    onSelectTheme: (String) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 3
) {
    val themes = BoardThemeCatalog.all
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        themes.chunked(columns).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { def ->
                    BoardThemeMiniCard(
                        theme = def,
                        selected = def.id == selectedThemeId,
                        onClick = { onSelectTheme(def.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun BoardThemeMiniCard(
    theme: BoardThemeDefinition,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pal = theme.toBoardPalette()
    val harmony = resolveBoardThemeHarmony(pal)
    val coordActions = LocalBoardCoordinateActions.current
    val previewShowCoords = coordActions?.showCoordinates ?: true
    val previewStyle = coordActions?.coordinateStyle ?: LocalBoardCoordinateStyle.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.SurfaceElevated)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        // Mini-tablero 4×4 conectado a marco, última jugada, alerta y coordenadas adaptativas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(7.dp))
                .background(harmony.frameBackground)
                .border(1.2.dp, harmony.frameBorder, RoundedCornerShape(7.dp))
                .padding(2.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(5.dp))
            ) {
                val sq = size.width / 4f
                for (r in 0..3) {
                    for (c in 0..3) {
                        val isLight = (r + c) % 2 == 0
                        val isLastMove = (r == 1 && c == 1) || (r == 2 && c == 2)
                        val color = when {
                            isLastMove -> if (isLight) pal.lastMoveLight else harmony.lastMoveAccent
                            else -> if (isLight) harmony.lightSquare else harmony.darkSquare
                        }
                        val tl = Offset(c * sq, r * sq)
                        drawRect(color = color, topLeft = tl, size = Size(sq, sq))
                        if (pal.woodGrain) {
                            val grain = if (isLight) Color(0x146E4726) else Color(0x1AFFFFFF)
                            drawLine(grain, Offset(tl.x, tl.y + sq * 0.35f), Offset(tl.x + sq, tl.y + sq * 0.3f), strokeWidth = 1f)
                            drawLine(grain, Offset(tl.x, tl.y + sq * 0.7f), Offset(tl.x + sq, tl.y + sq * 0.66f), strokeWidth = 1f)
                        }
                    }
                }
                // Punto de jugada legal en (0, 2)
                drawCircle(
                    color = pal.validMoveDot,
                    radius = sq * 0.18f,
                    center = Offset(2.5f * sq, 0.5f * sq)
                )
                // Pequeña insignia de jaque en (3, 0) para previsualizar el color de alerta
                drawRect(
                    color = pal.checkCenter.copy(alpha = 0.55f),
                    topLeft = Offset(0f, 3 * sq),
                    size = Size(sq, sq)
                )
            }
            if (previewShowCoords) {
                val isBold = previewStyle == com.chessvoice.core.data.BoardCoordinateStyle.KIDS_BOLD
                val fgRank = if (isBold) harmony.kidsFgOnLight else harmony.coordOnLight
                val fgFile = if (isBold) harmony.kidsFgOnDark else harmony.coordOnDark
                Text(
                    text = if (previewStyle == com.chessvoice.core.data.BoardCoordinateStyle.INSIDE) "a4" else "4",
                    fontSize = if (isBold) 8.sp else 6.5.sp,
                    fontWeight = if (isBold) FontWeight.ExtraBold else FontWeight.Bold,
                    color = fgRank,
                    lineHeight = 8.sp,
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 1.dp)
                )
                Text(
                    text = "a",
                    fontSize = if (isBold) 8.sp else 6.5.sp,
                    fontWeight = if (isBold) FontWeight.ExtraBold else FontWeight.Bold,
                    color = fgFile,
                    lineHeight = 8.sp,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 2.dp, bottom = 0.5.dp)
                )
                if (previewStyle == com.chessvoice.core.data.BoardCoordinateStyle.ALL_SIDES) {
                    Text(
                        text = "d",
                        fontSize = 6.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = harmony.coordOnDark,
                        lineHeight = 7.sp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(end = 2.dp, top = 1.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = theme.displayName,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = theme.sourceTag,
            fontSize = 8.sp,
            color = ChessVoiceColors.TextSecondary,
            maxLines = 1
        )
    }
}

/**
 * Selector visual de conjuntos de piezas de licencia libre (aptas para Google Play).
 * Muestra vista previa de Rey, Dama y Caballo para cada estilo.
 */
@Composable
fun PieceSetPreviewGrid(
    selectedPieceSet: PieceSetId,
    onSelectPieceSet: (PieceSetId) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 3
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PieceSetId.entries.chunked(columns).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { setId ->
                    val isSel = selectedPieceSet == setId
                    Surface(
                        color = if (isSel) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(
                                width = if (isSel) 1.5.dp else 1.dp,
                                color = if (isSel) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectPieceSet(setId) }
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(
                                    Piece.WHITE_KING,
                                    Piece.WHITE_QUEEN,
                                    Piece.WHITE_KNIGHT
                                ).forEach { piece ->
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0xFF779556).copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(id = piece.toDrawableRes(setId)),
                                            contentDescription = "${setId.displayName} ${piece.name}",
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = setId.displayName,
                                fontSize = 11.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSel) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Diálogo rápido para cambiar el tema de tablero y el conjunto de piezas desde Partida o Dino Tácticas (icono 🎨).
 */
@Composable
fun BoardThemeQuickDialog(
    selectedThemeId: String,
    onSelectTheme: (String) -> Unit,
    onDismiss: () -> Unit,
    selectedPieceSet: PieceSetId? = null,
    onSelectPieceSet: ((PieceSetId) -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Tablero y piezas",
                style = MaterialTheme.typography.titleLarge,
                color = ChessVoiceColors.TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Se aplica al instante en Partida, Tácticas, A ciegas, Academia y Dino Tácticas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ChessVoiceColors.TextSecondary
                )
                if (selectedPieceSet != null && onSelectPieceSet != null) {
                    Text(
                        text = "Estilo de piezas",
                        style = MaterialTheme.typography.labelMedium,
                        color = ChessVoiceColors.TextPrimary
                    )
                    PieceSetPreviewGrid(
                        selectedPieceSet = selectedPieceSet,
                        onSelectPieceSet = onSelectPieceSet,
                        columns = 3
                    )
                }
                Text(
                    text = "Tema del tablero",
                    style = MaterialTheme.typography.labelMedium,
                    color = ChessVoiceColors.TextPrimary
                )
                BoardThemePreviewGrid(
                    selectedThemeId = selectedThemeId,
                    onSelectTheme = { id ->
                        onSelectTheme(id)
                    },
                    columns = 3
                )
                val coordActions = LocalBoardCoordinateActions.current
                val borderActions = LocalBoardBorderActions.current
                val activePalette = BoardThemeCatalog.resolve(selectedThemeId).toBoardPalette()
                if (borderActions != null) {
                    BoardBorderStylePickerSection(
                        selectedBorderStyle = borderActions.borderStyle,
                        palette = activePalette,
                        showCoordinates = coordActions?.showCoordinates ?: true,
                        onSelectBorderStyle = borderActions.onSelectBorderStyle
                    )
                }
                if (coordActions != null) {
                    BoardCoordinatesControlSection(
                        showCoordinates = coordActions.showCoordinates,
                        selectedStyle = coordActions.coordinateStyle,
                        palette = activePalette,
                        onToggleShow = coordActions.onToggleShow,
                        onSelectStyle = coordActions.onSelectStyle
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Listo", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = ChessVoiceColors.Surface
    )
}
