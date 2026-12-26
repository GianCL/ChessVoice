package com.chessvoice.app.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.audio.CustomMusicFolderManager
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.ClassicalMusicCatalog
import com.chessvoice.core.data.MusicPlaybackOrder
import com.chessvoice.core.data.MusicSourceMode
import kotlinx.coroutines.launch

/**
 * Control reutilizable de carpeta propia de música vía **SAF (`OpenDocumentTree`)**,
 * sin permisos invasivos `READ_MEDIA_AUDIO` ni `READ_EXTERNAL_STORAGE` (`AUT-74`).
 */
@Composable
fun CustomMusicFolderControls(
    sourceMode: MusicSourceMode,
    folderUri: String?,
    folderLabel: String,
    onFolderSelected: (uriString: String, label: String) -> Unit,
    onClearFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bubble = LocalMenuBubblePlayer.current
    var scannedCount by remember(folderUri) { mutableIntStateOf(-1) }
    var folderAccessible by remember(folderUri) { mutableStateOf(true) }
    var statusNote by remember { mutableStateOf("") }

    LaunchedEffect(folderUri) {
        if (!folderUri.isNullOrBlank()) {
            val scan = CustomMusicFolderManager.scanFolder(context, folderUri)
            scannedCount = scan.tracks.size
            folderAccessible = scan.accessible
            statusNote = if (!scan.accessible) {
                "Carpeta no disponible · usando música de la app."
            } else if (scan.tracks.isEmpty()) {
                "Sin audios .mp3/.ogg/.wav/.m4a · usando música de la app."
            } else {
                "${scan.folderDisplayName} · ${scan.tracks.size} pista${if (scan.tracks.size == 1) "" else "s"}"
            }
        } else {
            scannedCount = -1
            folderAccessible = true
            statusNote = ""
        }
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            CustomMusicFolderManager.persistReadPermission(context, uri)
            val uriStr = uri.toString()
            scope.launch {
                val scan = CustomMusicFolderManager.scanFolder(context, uriStr)
                scannedCount = scan.tracks.size
                folderAccessible = scan.accessible
                onFolderSelected(uriStr, scan.folderDisplayName)
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
            onClick = {
                bubble?.playBubble()
                folderLauncher.launch(null)
            },
            modifier = Modifier.fillMaxWidth().height(38.dp),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Elegir carpeta de música", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
        if (!folderUri.isNullOrBlank()) {
            Surface(
                color = ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val titleText = statusNote.ifBlank {
                        val safe = folderLabel.ifBlank { "Carpeta personal" }
                        if (scannedCount >= 0) "$safe · $scannedCount pistas" else safe
                    }
                    Text(
                        text = "Origen: ${if (sourceMode == MusicSourceMode.CUSTOM_FOLDER && folderAccessible && scannedCount > 0) titleText else "Música de la app ($titleText)"}",
                        fontSize = 10.5.sp,
                        color = if (!folderAccessible || scannedCount == 0) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedButton(
                        onClick = {
                            bubble?.playBubble()
                            CustomMusicFolderManager.revokeReadPermissionSafely(context, folderUri)
                            onClearFolder()
                        },
                        modifier = Modifier.fillMaxWidth().height(34.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ChessVoiceColors.TextPrimary),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Quitar carpeta / Volver a música de la app", fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/**
 * Selector rápido de la playlist moderna y enérgica (10 pistas Nihonichi Free BGM) y carpeta propia (`OpenDocumentTree`).
 */
@Composable
fun ClassicalMusicPickerDialog(
    enabled: Boolean,
    selectedTrackId: String,
    playbackOrder: MusicPlaybackOrder,
    musicSourceMode: MusicSourceMode = MusicSourceMode.APP_CATALOG,
    customMusicFolderUri: String? = null,
    customMusicFolderLabel: String = "",
    onToggleEnabled: (Boolean) -> Unit,
    onSelectTrack: (String) -> Unit,
    onSelectOrder: (MusicPlaybackOrder) -> Unit,
    onSelectCustomFolder: (uriString: String, label: String) -> Unit = { _, _ -> },
    onClearCustomFolder: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val bubble = LocalMenuBubblePlayer.current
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
                    text = "Música de fondo (10 pistas)",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChessVoiceColors.TextPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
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
                    Switch(checked = enabled, onCheckedChange = {
                        bubble?.playBubble()
                        onToggleEnabled(it)
                    })
                }

                CustomMusicFolderControls(
                    sourceMode = musicSourceMode,
                    folderUri = customMusicFolderUri,
                    folderLabel = customMusicFolderLabel,
                    onFolderSelected = { uri, label ->
                        onSelectCustomFolder(uri, label)
                        if (!enabled) onToggleEnabled(true)
                    },
                    onClearFolder = onClearCustomFolder
                )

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
                                .clickable {
                                    bubble?.playBubble()
                                    onSelectOrder(mode)
                                }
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

                ClassicalMusicCatalog.all.map { it.composer }.distinct().forEach { group ->
                    Text(
                        text = group,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.AccentGold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    ClassicalMusicCatalog.all.filter { it.composer == group }.forEach { track ->
                        val isSel = musicSourceMode == MusicSourceMode.APP_CATALOG && selectedTrackId == track.id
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
                                    bubble?.playBubble()
                                    if (musicSourceMode == MusicSourceMode.CUSTOM_FOLDER) onClearCustomFolder()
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
            TextButton(onClick = {
                bubble?.playBubble()
                onDismiss()
            }) {
                Text("Listo", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = ChessVoiceColors.Surface
    )
}
