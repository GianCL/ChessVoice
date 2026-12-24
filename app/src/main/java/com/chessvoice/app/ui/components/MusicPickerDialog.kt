package com.chessvoice.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.ClassicalMusicCatalog
import com.chessvoice.core.data.MusicPlaybackOrder

/**
 * Selector rápido de la playlist clásica (5 Mozart + 5 Beethoven, Dominio Público / CC0).
 */
@Composable
fun ClassicalMusicPickerDialog(
    enabled: Boolean,
    selectedTrackId: String,
    playbackOrder: MusicPlaybackOrder,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectTrack: (String) -> Unit,
    onSelectOrder: (MusicPlaybackOrder) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (enabled) Icons.Default.MusicNote else Icons.Default.MusicOff,
                    contentDescription = null,
                    tint = if (enabled) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Música clásica",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChessVoiceColors.TextPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Activar música de fondo", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                        Text("Se pausa con el micrófono y baja al hablar Reina.", style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextSecondary)
                    }
                    Switch(checked = enabled, onCheckedChange = onToggleEnabled)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MusicPlaybackOrder.entries.forEach { mode ->
                        val active = playbackOrder == mode
                        Surface(
                            color = if (active) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectOrder(mode) }
                        ) {
                            Text(
                                text = mode.displayName,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else ChessVoiceColors.TextPrimary,
                                modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }

                listOf("Mozart", "Beethoven").forEach { composer ->
                    Text(
                        text = composer,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.AccentGold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    ClassicalMusicCatalog.all.filter { it.composer == composer }.forEach { track ->
                        val isSel = selectedTrackId == track.id
                        Surface(
                            color = if (isSel) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isSel) 1.25.dp else 0.75.dp,
                                    color = if (isSel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    onSelectTrack(track.id)
                                    if (!enabled) onToggleEnabled(true)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) ChessVoiceColors.AccentEmerald.copy(alpha = 0.2f) else ChessVoiceColors.Surface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isSel) Icons.Default.Check else Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = if (isSel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = ChessVoiceColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${track.subtitle} · ${track.licenseTag}",
                                        fontSize = 10.5.sp,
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Listo", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = ChessVoiceColors.Surface
    )
}
