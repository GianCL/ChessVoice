package com.chessvoice.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.CombinedPresenceEntry
import com.chessvoice.core.data.DinoLeaderboardGuards
import com.chessvoice.core.data.DiscoveredLanPeer
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.PresenceListFilter
import com.chessvoice.core.data.PresenceSummary
import com.chessvoice.core.data.UserPresenceStatus

/**
 * Tarjeta compacta de presencia en vivo estilo Academia para el Menú Principal (`AUT-73`).
 * Respeta el tema activo y nunca muestra correos, tokens ni invitados.
 */
@Composable
fun AcademyPresenceSummaryCard(
    summary: PresenceSummary?,
    isOffline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasOnline = (summary?.onlineCount ?: 0) > 0
    val dotColor = when {
        hasOnline -> ChessVoiceColors.AccentEmerald
        isOffline || summary == null -> Color(0xFF7B8794)
        else -> ChessVoiceColors.AccentBlue
    }
    val subtitle = when {
        summary == null -> "Toca para ver jugadores"
        summary.onlineCount > 0 || summary.activeTodayCount > 0 ->
            "${summary.onlineCount} en línea · ${summary.activeTodayCount} hoy"
        isOffline -> "Sin conexión · Ver jugadores"
        else -> "0 en línea · Ver jugadores"
    }
    Surface(
        color = ChessVoiceColors.Surface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (hasOnline) ChessVoiceColors.AccentEmerald.copy(alpha = 0.55f) else ChessVoiceColors.Divider,
                shape = RoundedCornerShape(16.dp)
            )
            .clip(RoundedCornerShape(16.dp))
            .clickableWithBubble(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ChessVoiceColors.AccentEmerald.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Groups,
                    contentDescription = "Jugadores en vivo",
                    tint = if (hasOnline) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentBlue,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Jugadores en vivo",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasOnline) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Abrir lista",
                tint = ChessVoiceColors.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Diálogo de presencia en vivo (`AUT-73`) con filtros **Todos / Conectados**, botón **↻ Actualizar**
 * y `LazyColumn` con clave estable `key = { it.id }`.
 */
@Composable
fun AcademyLivePresenceDialog(
    entries: List<CombinedPresenceEntry>,
    nowMs: Long,
    filter: PresenceListFilter,
    isRefreshing: Boolean,
    isOffline: Boolean,
    onSelectFilter: (PresenceListFilter) -> Unit,
    onRefresh: () -> Unit,
    onChallengeLanPeer: (DiscoveredLanPeer) -> Unit,
    onDismiss: () -> Unit,
    onChallengeRemote: (CombinedPresenceEntry) -> Unit = {},
    onWatchLive: (CombinedPresenceEntry) -> Unit = {},
    outgoingChallengeState: com.chessvoice.core.data.OutgoingChallengeUiState = com.chessvoice.core.data.OutgoingChallengeUiState(),
    challengedPlayerIds: Set<String> = emptySet(),
    onCancelOutgoing: () -> Unit = {},
    onDismissOutgoing: () -> Unit = {}
) {
    val bubble = LocalMenuBubblePlayer.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Jugadores",
                    color = ChessVoiceColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        bubble?.playBubble()
                        onRefresh()
                    },
                    enabled = !isRefreshing,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Actualizar",
                        tint = if (isRefreshing) ChessVoiceColors.TextSecondary else ChessVoiceColors.AccentBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutgoingChallengeStatusBanner(
                    state = outgoingChallengeState,
                    onCancel = onCancelOutgoing,
                    onDismiss = onDismissOutgoing
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PresenceListFilter.entries.forEach { f ->
                        val sel = filter == f
                        Surface(
                            color = if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickableWithBubble { onSelectFilter(f) }
                        ) {
                            Text(
                                text = f.labelEs,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                if (entries.isEmpty()) {
                    Surface(
                        color = ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = when {
                                isRefreshing -> "Actualizando jugadores…"
                                isOffline -> "Sin conexión. Intenta más tarde."
                                filter == PresenceListFilter.ONLINE -> "Sin jugadores en línea."
                                else -> "Sin jugadores recientes."
                            },
                            fontSize = 11.5.sp,
                            color = ChessVoiceColors.TextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(items = entries, key = { it.id }) { entry ->
                            val isOnline = entry.status == UserPresenceStatus.ONLINE
                            val lanPeer = entry.lanPeer
                            val dotColor = if (isOnline) ChessVoiceColors.AccentEmerald else Color(0xFF7B8794)
                            val flag = DinoLeaderboardGuards.countryFlagEmoji(entry.countryCode)
                            val statusText = LivePresencePolicy.formatActivitySubtitle(
                                status = entry.status,
                                activityType = entry.activityType,
                                activityLabel = entry.activityLabel,
                                lastSeenMs = entry.lastSeenMs,
                                nowMs = nowMs,
                                isLanLocal = entry.isLanLocal
                            )
                            Surface(
                                color = ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            val shortName = LivePresencePolicy.formatPlayerShortName(entry.displayName)
                                                .ifBlank { entry.displayName }
                                            Text(
                                                text = if (flag.isNotEmpty()) "$flag $shortName" else shortName,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ChessVoiceColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = statusText,
                                                fontSize = 10.sp,
                                                color = if (isOnline) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (entry.activeMatchId != null) {
                                            Button(
                                                onClick = rememberBubbleClick { onWatchLive(entry) },
                                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text(
                                                    text = "Ver en vivo",
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        if (isOnline && lanPeer != null && !entry.busy) {
                                            Button(
                                                onClick = {
                                                    bubble?.playBubble()
                                                    onChallengeLanPeer(lanPeer)
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text(
                                                    text = "Desafiar",
                                                    fontSize = 10.sp,
                                                    color = ChessVoiceColors.OnEmerald,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                            }
                                        } else if (isOnline && lanPeer == null) {
                                            val rawTargetId = entry.id.removePrefix("rem:").removePrefix("lan:")
                                            val alreadyChallenged = rawTargetId in challengedPlayerIds
                                            Button(
                                                onClick = rememberBubbleClick {
                                                    if (!alreadyChallenged) onChallengeRemote(entry)
                                                },
                                                enabled = !alreadyChallenged,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (alreadyChallenged) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.AccentEmerald,
                                                    disabledContainerColor = ChessVoiceColors.AccentGoldSoft,
                                                    disabledContentColor = ChessVoiceColors.AccentGold
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text(
                                                    text = if (alreadyChallenged) "✓ Desafiado" else "Desafiar",
                                                    fontSize = 10.sp,
                                                    color = if (alreadyChallenged) ChessVoiceColors.AccentGold else ChessVoiceColors.OnEmerald,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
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
                Text("Cerrar", color = ChessVoiceColors.AccentBlue, fontWeight = FontWeight.Bold)
            }
        }
    )
}
