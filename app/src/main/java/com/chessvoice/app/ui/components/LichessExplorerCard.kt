package com.chessvoice.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.engine.ExplorerMastersResult
import com.chessvoice.app.ui.theme.ChessVoiceColors
import java.util.Locale

/**
 * Panel compacto para **Lichess Explorer (Maestros)** (`AUT-91`).
 * Muestra las 3–5 jugadas más frecuentes con barra apilada **Blancas / Tablas / Negras**.
 * `modifier: Modifier = Modifier` colocado como primer parámetro opcional (higiene `ModifierParameter`).
 */
@Composable
fun LichessMastersExplorerCard(
    modifier: Modifier = Modifier,
    enabled: Boolean,
    result: ExplorerMastersResult?,
    isLoading: Boolean = false
) {
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Explorer de Maestros (Lichess)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (enabled && result != null && result.totalGames > 0) {
                    Text(
                        text = String.format(Locale.US, "%d partidas", result.totalGames),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.AccentBlue
                    )
                }
            }

            when {
                !enabled -> {
                    Text(
                        text = "Activa «Asistencia online (Lichess)» en Ajustes para consultar jugadas de Maestros.",
                        fontSize = 10.5.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                }
                isLoading && result == null -> {
                    Text(
                        text = "Consultando base de Maestros…",
                        fontSize = 10.5.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                }
                result == null || result.topMoves.isEmpty() -> {
                    Text(
                        text = "Sin partidas maestras para esta posición o sin conexión.",
                        fontSize = 10.5.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                }
                else -> {
                    result.topMoves.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = row.san,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ChessVoiceColors.TextPrimary,
                                modifier = Modifier.width(46.dp),
                                maxLines = 1
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xFF475569))
                            ) {
                                if (row.whitePct > 0.0) {
                                    Box(
                                        modifier = Modifier
                                            .weight(row.whitePct.toFloat().coerceAtLeast(0.5f))
                                            .fillMaxHeight()
                                            .background(Color(0xFFF1F5F9))
                                    )
                                }
                                if (row.drawPct > 0.0) {
                                    Box(
                                        modifier = Modifier
                                            .weight(row.drawPct.toFloat().coerceAtLeast(0.5f))
                                            .fillMaxHeight()
                                            .background(Color(0xFF94A3B8))
                                    )
                                }
                                if (row.blackPct > 0.0) {
                                    Box(
                                        modifier = Modifier
                                            .weight(row.blackPct.toFloat().coerceAtLeast(0.5f))
                                            .fillMaxHeight()
                                            .background(Color(0xFF1E293B))
                                    )
                                }
                            }
                            Text(
                                text = row.formatPercentTriplet(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp,
                                color = ChessVoiceColors.TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = "Blancas / Tablas / Negras",
                        fontSize = 9.5.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                }
            }
        }
    }
}
