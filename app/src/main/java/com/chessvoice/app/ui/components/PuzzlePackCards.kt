package com.chessvoice.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.engine.PuzzlePackManifestEntry
import com.chessvoice.core.engine.PuzzlePackState
import com.chessvoice.core.engine.StormMode
import java.util.Locale

fun estimatedPackSizeLabel(packId: String, compressedBytes: Long): String {
    if (compressedBytes > 0L) {
        return formatBytesCompact(compressedBytes)
    }
    return when (packId) {
        "storm_basic" -> "~2 MB"
        "mates_patterns" -> "~2.5 MB"
        "tactical_motifs" -> "~3 MB"
        "endgames" -> "~2 MB"
        "openings_tactics" -> "~2 MB"
        "master_pack" -> "~3 MB"
        else -> "~2 MB"
    }
}

fun formatBytesCompact(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return if (safe >= 1024L * 1024L) {
        String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
    } else {
        val kb = (safe / 1024L).coerceAtLeast(1L)
        "$kb KB"
    }
}

/**
 * Sección **A LA VISTA** en la pestaña **Ejercicios** (`TacticsHubScreen`) con carrusel horizontal
 * de paquetes modulares descargables (`Lichess CC0`), sin menús ni subdiálogos escondidos.
 */
@Composable
fun PuzzlePacksHubSection(
    entries: List<PuzzlePackManifestEntry>,
    states: Map<String, PuzzlePackState>,
    chromeSurface: Color,
    chromeBorder: Color,
    onDownload: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
    onPlayPack: (PuzzlePackManifestEntry, StormMode) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Packs descargables (Lichess CC0)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.TextPrimary
            )
            Text(
                text = "${entries.count { states[it.id] is PuzzlePackState.Ready }}/${entries.size} en local",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = ChessVoiceColors.AccentGold
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            entries.forEach { entry ->
                val state = states[entry.id] ?: PuzzlePackState.NotDownloaded
                PuzzlePackCompactCard(
                    entry = entry,
                    state = state,
                    chromeSurface = chromeSurface,
                    chromeBorder = chromeBorder,
                    onDownload = { onDownload(entry.id) },
                    onCancel = { onCancel(entry.id) },
                    onDelete = { onDelete(entry.id) },
                    onPlayThemes = { onPlayPack(entry, StormMode.THEMES) },
                    onPlayAdaptive = { onPlayPack(entry, StormMode.ADAPTIVE_ELO) }
                )
            }
        }
    }
}

@Composable
private fun PuzzlePackCompactCard(
    entry: PuzzlePackManifestEntry,
    state: PuzzlePackState,
    chromeSurface: Color,
    chromeBorder: Color,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onPlayThemes: () -> Unit,
    onPlayAdaptive: () -> Unit
) {
    val borderColor = when (state) {
        is PuzzlePackState.Ready -> ChessVoiceColors.AccentEmerald.copy(alpha = 0.72f)
        is PuzzlePackState.Downloading, PuzzlePackState.Verifying -> ChessVoiceColors.AccentGold.copy(alpha = 0.75f)
        is PuzzlePackState.Error -> ChessVoiceColors.ErrorCoral.copy(alpha = 0.7f)
        PuzzlePackState.NotDownloaded -> chromeBorder.copy(alpha = 0.75f)
    }

    Surface(
        color = chromeSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .width(236.dp)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = entry.titleEs,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (state is PuzzlePackState.Ready) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Listo en local",
                        tint = ChessVoiceColors.AccentEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = entry.descriptionEs,
                style = MaterialTheme.typography.bodySmall,
                color = ChessVoiceColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                minLines = 2
            )

            when (state) {
                PuzzlePackState.NotDownloaded -> {
                    val weightText = estimatedPackSizeLabel(entry.id, entry.compressedBytes)
                    val countText = if (entry.puzzleCount > 0) " · ${entry.puzzleCount} ejerc." else ""
                    Text(
                        text = "No descargado · $weightText$countText",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.TextSecondary,
                        maxLines = 1
                    )
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Descargar", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }

                is PuzzlePackState.Downloading -> {
                    Text(
                        text = "Descargando ${state.progressPercent} %",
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
                        trackColor = ChessVoiceColors.SurfaceElevated
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancelar", fontSize = 12.sp)
                    }
                }

                PuzzlePackState.Verifying -> {
                    Text(
                        text = "Verificando SHA-256…",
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
                        trackColor = ChessVoiceColors.SurfaceElevated
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                    ) {
                        Text("Cancelar", fontSize = 12.sp)
                    }
                }

                is PuzzlePackState.Ready -> {
                    Text(
                        text = "Listo en local · ${formatBytesCompact(state.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.AccentEmerald,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onPlayThemes,
                            colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("Jugar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = onPlayAdaptive,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("Elo+", fontSize = 11.sp, color = ChessVoiceColors.AccentGold, fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Eliminar",
                                tint = ChessVoiceColors.ErrorCoral,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                is PuzzlePackState.Error -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = ChessVoiceColors.ErrorCoral,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.ErrorCoral,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                    ) {
                        Text("Reintentar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Banner compacto visible en **Puzzle Storm** cuando `storm_basic` aún no está instalado localmente.
 */
@Composable
fun StormOfficialPackBanner(
    entry: PuzzlePackManifestEntry,
    state: PuzzlePackState,
    chromeSurface: Color,
    chromeBorder: Color,
    onDownload: () -> Unit,
    onCancel: () -> Unit
) {
    if (state is PuzzlePackState.Ready) return

    Surface(
        color = chromeSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = when (state) {
                    is PuzzlePackState.Error -> ChessVoiceColors.ErrorCoral.copy(alpha = 0.65f)
                    is PuzzlePackState.Downloading, PuzzlePackState.Verifying -> ChessVoiceColors.AccentGold.copy(alpha = 0.7f)
                    else -> chromeBorder.copy(alpha = 0.75f)
                },
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                when (state) {
                    PuzzlePackState.NotDownloaded -> {
                        val sizeText = estimatedPackSizeLabel(entry.id, entry.compressedBytes)
                        Text(
                            text = "Descargar pack oficial Storm · $sizeText",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Usando ejercicios locales de respaldo hasta descargar.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    is PuzzlePackState.Downloading -> {
                        Text(
                            text = "Descargando pack Storm · ${state.progressPercent} %",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentGold
                        )
                        LinearProgressIndicator(
                            progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = ChessVoiceColors.AccentGold,
                            trackColor = ChessVoiceColors.SurfaceElevated
                        )
                    }
                    PuzzlePackState.Verifying -> {
                        Text(
                            text = "Verificando integridad SHA-256…",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentGold
                        )
                    }
                    is PuzzlePackState.Error -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.ErrorCoral,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    is PuzzlePackState.Ready -> Unit
                }
            }

            when (state) {
                PuzzlePackState.NotDownloaded, is PuzzlePackState.Error -> {
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = if (state is PuzzlePackState.Error) "Reintentar" else "Descargar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                is PuzzlePackState.Downloading, PuzzlePackState.Verifying -> {
                    OutlinedButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Cancelar", fontSize = 12.sp)
                    }
                }
                is PuzzlePackState.Ready -> Unit
            }
        }
    }
}
