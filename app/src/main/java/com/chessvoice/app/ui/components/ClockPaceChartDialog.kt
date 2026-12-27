package com.chessvoice.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chessvoice.core.data.ClockPaceAnalyzer
import java.util.Locale

/**
 * Gráfica post-partida «Ver ritmo» (`AUT-103`) en Compose `Canvas` (sin librerías externas).
 * Compara tiempo pensado por jugada (Blancas vs Negras), promedio, jugada más larga y filtro `>= 20 s`.
 */
@Composable
fun ClockPaceChartDialog(
    whiteDurationsMs: List<Long>,
    blackDurationsMs: List<Long>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    whiteLabel: String = "Blancas",
    blackLabel: String = "Negras",
    palette: LedClockPalette = rememberAppSyncedLedPalette()
) {
    var filterLongOnly by remember { mutableStateOf(false) }
    val wStats = remember(whiteDurationsMs) { ClockPaceAnalyzer.analyze(whiteDurationsMs) }
    val bStats = remember(blackDurationsMs) { ClockPaceAnalyzer.analyze(blackDurationsMs) }
    val maxMoves = maxOf(whiteDurationsMs.size, blackDurationsMs.size)
    val maxMs = remember(whiteDurationsMs, blackDurationsMs) {
        maxOf(
            whiteDurationsMs.maxOrNull() ?: 0L,
            blackDurationsMs.maxOrNull() ?: 0L,
            1_000L
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = palette.panelFill,
            shape = RoundedCornerShape(16.dp),
            modifier = modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 390.dp)
                .border(1.5.dp, palette.activeBorder.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Ritmo por jugada",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(
                                    if (filterLongOnly) palette.lowTimeColor else palette.controlSurface,
                                    RoundedCornerShape(8.dp)
                                )
                                .border(
                                    1.dp,
                                    if (filterLongOnly) palette.lowTimeColor else palette.inactiveBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { filterLongOnly = !filterLongOnly }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Largas ≥20s",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (filterLongOnly) Color(0xFF101314) else palette.mutedText
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = palette.mutedText, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Resumen comparativo
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaceSummaryCard(
                        title = whiteLabel,
                        stats = wStats,
                        accent = Color(0xFFF1F5F9),
                        palette = palette,
                        modifier = Modifier.weight(1f)
                    )
                    PaceSummaryCard(
                        title = blackLabel,
                        stats = bStats,
                        accent = palette.accentText,
                        palette = palette,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Barras comparativas en Canvas (sin librerías externas)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .background(palette.backdrop, RoundedCornerShape(10.dp))
                        .border(1.dp, palette.inactiveBorder.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (maxMoves == 0) {
                        Text(
                            text = "Aún no hay jugadas registradas.",
                            color = palette.mutedText,
                            fontSize = 12.sp
                        )
                    } else {
                        Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
                            val centerY = size.height * 0.5f
                            val halfH = centerY - 6f
                            drawLine(
                                color = palette.inactiveBorder.copy(alpha = 0.7f),
                                start = Offset(0f, centerY),
                                end = Offset(size.width, centerY),
                                strokeWidth = 1.5f
                            )
                            val slotW = (size.width / maxMoves.coerceAtLeast(1)).coerceAtMost(24f)
                            val barW = (slotW * 0.68f).coerceAtLeast(3f)
                            for (i in 0 until maxMoves) {
                                val wMs = whiteDurationsMs.getOrNull(i) ?: 0L
                                val bMs = blackDurationsMs.getOrNull(i) ?: 0L
                                val showW = !filterLongOnly || wMs >= ClockPaceAnalyzer.LOW_TIME_PACE_THRESHOLD_MS
                                val showB = !filterLongOnly || bMs >= ClockPaceAnalyzer.LOW_TIME_PACE_THRESHOLD_MS
                                val x = i * slotW + (slotW - barW) * 0.5f
                                if (showW && wMs > 0L) {
                                    val bh = ((wMs.toFloat() / maxMs.toFloat()) * halfH).coerceAtLeast(3f)
                                    val isLongestW = i + 1 == wStats.longestMoveNumber && wMs == wStats.longestMoveMs
                                    drawRoundRect(
                                        color = if (isLongestW) palette.lowTimeColor else Color(0xFFE2E8F0),
                                        topLeft = Offset(x, centerY - bh),
                                        size = Size(barW, bh),
                                        cornerRadius = CornerRadius(2f, 2f)
                                    )
                                }
                                if (showB && bMs > 0L) {
                                    val bh = ((bMs.toFloat() / maxMs.toFloat()) * halfH).coerceAtLeast(3f)
                                    val isLongestB = i + 1 == bStats.longestMoveNumber && bMs == bStats.longestMoveMs
                                    drawRoundRect(
                                        color = if (isLongestB) palette.criticalColor else palette.accentText,
                                        topLeft = Offset(x, centerY + 1f),
                                        size = Size(barW, bh),
                                        cornerRadius = CornerRadius(2f, 2f)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Arriba: $whiteLabel · Abajo: $blackLabel · Resaltada: más larga",
                        fontSize = 9.5.sp,
                        color = palette.mutedText
                    )
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentText, contentColor = palette.onAccent),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Cerrar", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PaceSummaryCard(
    title: String,
    stats: com.chessvoice.core.data.ClockPaceStats,
    accent: Color,
    palette: LedClockPalette,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(palette.controlSurface, RoundedCornerShape(9.dp))
            .border(1.dp, palette.inactiveBorder.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(title, color = accent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        Text(
            text = "Prom: ${formatPaceSec(stats.averageMs)} · Larga: ${formatPaceSec(stats.longestMoveMs)}${if (stats.longestMoveNumber > 0) " (j.${stats.longestMoveNumber})" else ""}",
            fontFamily = FontFamily.Monospace,
            color = Color.White,
            fontSize = 9.8.sp
        )
        Spacer(modifier = Modifier.height(0.dp))
        Text(
            text = "${stats.count} jug. · ${stats.lowTimeMovesCount} largas (≥20s)",
            color = palette.mutedText,
            fontSize = 9.3.sp
        )
    }
}

private fun formatPaceSec(ms: Long): String {
    val sec = ms.coerceAtLeast(0L) / 1000.0
    return if (sec >= 60.0) {
        val m = (sec / 60.0).toInt()
        val s = (sec % 60.0).toInt()
        String.format(Locale.US, "%dm%02ds", m, s)
    } else {
        String.format(Locale.US, "%.1fs", sec)
    }
}
