package com.chessvoice.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.data.BoardThemeCatalog
import com.chessvoice.core.data.BoardThemeDefinition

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
        // Mini-tablero 4×4 real con colores de casilla, última jugada y punto legal
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, pal.frameBorder.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
        ) {
            val sq = size.width / 4f
            for (r in 0..3) {
                for (c in 0..3) {
                    val isLight = (r + c) % 2 == 0
                    val isLastMove = (r == 1 && c == 1) || (r == 2 && c == 2)
                    val color = when {
                        isLastMove -> if (isLight) pal.lastMoveLight else pal.lastMoveDark
                        else -> if (isLight) pal.lightSquare else pal.darkSquare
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
 * Diálogo rápido para cambiar el tema de tablero desde Partida o Dino Tácticas (icono 🎨).
 */
@Composable
fun BoardThemeQuickDialog(
    selectedThemeId: String,
    onSelectTheme: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Tema del tablero",
                style = MaterialTheme.typography.titleLarge,
                color = ChessVoiceColors.TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Se aplica al instante en Partida, Tácticas, A ciegas, Academia y Dino Tácticas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ChessVoiceColors.TextSecondary
                )
                BoardThemePreviewGrid(
                    selectedThemeId = selectedThemeId,
                    onSelectTheme = { id ->
                        onSelectTheme(id)
                    },
                    columns = 3
                )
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
