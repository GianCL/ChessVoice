package com.chessvoice.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.chessvoice.app.core.updater.SmartUpdatePhase
import com.chessvoice.app.core.updater.SmartUpdatePolicy
import com.chessvoice.app.core.updater.SmartUpdateState
import com.chessvoice.app.ui.theme.ChessVoiceColors

/**
 * Aviso discreto en `MainMenuScreen` cuando el APK ya fue descargado y verificado (`AUT-79`).
 */
@Composable
fun SmartUpdateReadyBanner(
    versionName: String,
    onInstallClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.AccentEmeraldSoft,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.2.dp, ChessVoiceColors.AccentEmerald.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
            .clickableWithBubble(onClick = onInstallClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = "Actualización lista",
                tint = ChessVoiceColors.AccentEmerald,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = SmartUpdatePolicy.formatReadyBannerText(versionName),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Diálogo no cancelable cuando el Worker reporta `forceUpdate == true` y la app instalada
 * está por debajo de `minSupportedVersionCode` (`AUT-79`).
 */
@Composable
fun ForceUpdateRequiredDialog(
    state: SmartUpdateState,
    onUpdateNow: () -> Unit
) {
    val msg = state.policy?.message?.takeIf { it.isNotBlank() }
        ?: "Hay una actualización importante disponible para seguir jugando de forma segura y sincronizada."
    val verLabel = state.releaseInfo?.versionName
        ?: state.policy?.latestVersionName?.takeIf { it.isNotBlank() }
        ?: "nueva"

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        containerColor = ChessVoiceColors.Surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = ChessVoiceColors.AccentGold,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Actualización obligatoria",
                    color = ChessVoiceColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = msg,
                    fontSize = 12.5.sp,
                    color = ChessVoiceColors.TextSecondary
                )
                Text(
                    text = "Versión disponible: v$verLabel",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ChessVoiceColors.AccentEmerald
                )
                if (state.phase == SmartUpdatePhase.DOWNLOADING) {
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = ChessVoiceColors.AccentEmerald
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = rememberBubbleClick(onUpdateNow),
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "Actualizar ahora",
                    color = ChessVoiceColors.OnEmerald,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp
                )
            }
        }
    )
}
