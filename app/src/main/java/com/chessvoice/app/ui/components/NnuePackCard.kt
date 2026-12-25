package com.chessvoice.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.engine.NnuePackState

/**
 * Tarjeta **Motor avanzado (Stockfish NNUE · ~94 MB)** para `SettingsScreen` (`AUT-66-DOWNLOADABLE-NNUE`).
 */
@Composable
fun NnuePackSettingsCard(
    state: NnuePackState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val borderColor = when (state) {
        is NnuePackState.Ready -> ChessVoiceColors.AccentEmerald.copy(alpha = 0.7f)
        is NnuePackState.Downloading, NnuePackState.Verifying -> ChessVoiceColors.AccentGold.copy(alpha = 0.7f)
        is NnuePackState.Error -> ChessVoiceColors.ErrorCoral.copy(alpha = 0.7f)
        NnuePackState.NotDownloaded -> ChessVoiceColors.Divider.copy(alpha = 0.75f)
    }

    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Motor avanzado (Stockfish NNUE · ~94 MB)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (state is NnuePackState.Ready) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Instalado",
                        tint = ChessVoiceColors.AccentEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            when (state) {
                NnuePackState.NotDownloaded -> {
                    Text(
                        text = "Opcional para fuerza máxima (niveles 20–30 y análisis profundo). Sin ella, la app usa Rodent IV / evaluación clásica.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ChessVoiceColors.TextSecondary
                    )
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.fillMaxWidth().height(38.dp)
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Descargar", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                is NnuePackState.Downloading -> {
                    Text(
                        text = "Descargando ${state.progressPercent} % (${formatBytesCompact(state.downloadedBytes)} / ${formatBytesCompact(state.totalBytes)})",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.AccentGold,
                        fontWeight = FontWeight.Bold
                    )
                    LinearProgressIndicator(
                        progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = ChessVoiceColors.AccentGold,
                        trackColor = ChessVoiceColors.Surface
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth().height(36.dp)
                    ) {
                        Text("Cancelar", fontSize = 12.sp)
                    }
                }
                NnuePackState.Verifying -> {
                    Text(
                        text = "Verificando integridad SHA-256…",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.AccentGold
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = ChessVoiceColors.AccentGold,
                        trackColor = ChessVoiceColors.Surface
                    )
                }
                is NnuePackState.Ready -> {
                    Text(
                        text = "Instalada en local · ${formatBytesCompact(state.sizeBytes)} · SHA-256 verificado",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.AccentEmerald
                    )
                    OutlinedButton(
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth().height(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = ChessVoiceColors.ErrorCoral,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Eliminar", fontSize = 12.sp, color = ChessVoiceColors.ErrorCoral)
                    }
                }
                is NnuePackState.Error -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = ChessVoiceColors.ErrorCoral,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.ErrorCoral
                        )
                    }
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue),
                        modifier = Modifier.fillMaxWidth().height(36.dp)
                    ) {
                        Text("Reintentar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Aviso discreto para niveles >= 20 en `MatchSetupScreen` cuando la red NNUE aún no está descargada.
 */
@Composable
fun NnueMatchSetupNotice(
    state: NnuePackState,
    onDownload: () -> Unit,
    onCancel: () -> Unit
) {
    if (state is NnuePackState.Ready) return

    Surface(
        color = ChessVoiceColors.AccentGoldSoft,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val msg = when (state) {
                    is NnuePackState.Downloading -> "Descargando Stockfish NNUE · ${state.progressPercent} %"
                    NnuePackState.Verifying -> "Verificando Stockfish NNUE…"
                    is NnuePackState.Error -> state.message
                    NnuePackState.NotDownloaded -> "Nivel 20+: descarga NNUE (~94 MB) para máxima fuerza."
                    is NnuePackState.Ready -> ""
                }
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextPrimary,
                    fontWeight = FontWeight.Medium
                )
            }
            when (state) {
                is NnuePackState.Downloading, NnuePackState.Verifying -> {
                    OutlinedButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) { Text("Cancelar", fontSize = 11.sp) }
                }
                else -> {
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) { Text("Descargar", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
