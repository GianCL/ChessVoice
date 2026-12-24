package com.chessvoice.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.CloudSyncStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Indicador discreto de sincronización en la nube + botón manual **«Sincronizar ahora»** (AUT-CHESSVOICE-27).
 */
@Composable
fun CloudSyncStatusRow(
    status: CloudSyncStatus,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formattedLastSync = remember(status.lastSyncEpochMs) {
        if (status.lastSyncEpochMs <= 0L) {
            null
        } else {
            val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
            fmt.format(Date(status.lastSyncEpochMs))
        }
    }

    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (status.isSyncing) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = ChessVoiceColors.AccentEmerald,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Icon(
                    imageVector = if (status.lastSyncSucceeded) Icons.Default.CloudDone else Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = if (status.lastSyncSucceeded) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = status.lastSyncMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (formattedLastSync != null) {
                    Text(
                        text = "Última sincronización: $formattedLastSync",
                        fontSize = 10.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                }
            }
            OutlinedButton(
                onClick = onSyncNow,
                enabled = !status.isSyncing && status.isSignedIn,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Sincronizar ahora", fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}
