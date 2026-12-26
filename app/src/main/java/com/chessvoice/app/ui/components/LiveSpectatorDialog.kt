package com.chessvoice.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.chessvoice.app.core.tactics.LiveMatchBroadcastClient
import com.chessvoice.app.ui.theme.BoardPalette
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.ChallengeGameMode
import com.chessvoice.core.data.ChallengeSideOption
import com.chessvoice.core.data.LiveChallengePayload
import com.chessvoice.core.data.LiveChallengeStatus
import com.chessvoice.core.data.LiveMatchSnapshot
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.LiveSpectatorPolicy
import com.chessvoice.core.data.OutgoingChallengeUiPhase
import com.chessvoice.core.data.OutgoingChallengeUiState
import com.chessvoice.core.data.PieceSetId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Selector compacto para desafiar a otro alumno a cualquier modo de juego (`AUT-77`):
 * 2 jugadores, A ciegas o Duelo Dino Tácticas (con control de tiempo, bando sugerido y `taskId`).
 */
@Composable
fun ChallengeGamePickerDialog(
    targetPlayerName: String,
    onSendChallenge: (
        mode: ChallengeGameMode,
        timeControl: String,
        suggestedSide: ChallengeSideOption,
        taskId: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMode by remember { mutableStateOf(ChallengeGameMode.TWO_PLAYER_STANDARD) }
    var selectedTime by remember { mutableStateOf("5+0") }
    var selectedSide by remember { mutableStateOf(ChallengeSideOption.RANDOM) }
    var taskIdInput by remember { mutableStateOf("") }

    val shortTargetName = remember(targetPlayerName) {
        LivePresencePolicy.formatPlayerShortName(targetPlayerName).ifBlank { targetPlayerName }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = {
            Text(
                text = "Desafiar a $shortTargetName",
                color = ChessVoiceColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Modo de juego", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ChessVoiceColors.TextSecondary)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChallengeGameMode.entries.forEach { mode ->
                        val active = selectedMode == mode
                        Surface(
                            color = if (active) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (active) 1.4.dp else 1.dp,
                                    color = if (active) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickableWithBubble { selectedMode = mode }
                        ) {
                            Text(
                                text = mode.labelEs,
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                Text("Control de tiempo", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ChessVoiceColors.TextSecondary)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LiveSpectatorPolicy.DEFAULT_TIME_CONTROLS.chunked(3).forEach { rowItems ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowItems.forEach { tc ->
                                val active = selectedTime == tc
                                Surface(
                                    color = if (active) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickableWithBubble { selectedTime = tc }
                                ) {
                                    Text(
                                        text = tc,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else ChessVoiceColors.TextPrimary,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedMode != ChallengeGameMode.DINO_TACTICS_DUEL) {
                    Text("Bando sugerido", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ChessVoiceColors.TextSecondary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChallengeSideOption.entries.forEach { side ->
                            val active = selectedSide == side
                            Surface(
                                color = if (active) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(
                                        1.dp,
                                        if (active) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickableWithBubble { selectedSide = side }
                            ) {
                                Text(
                                    text = side.labelEs,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 7.dp)
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = taskIdInput,
                        onValueChange = { taskIdInput = it.take(36) },
                        label = { Text("Tema / ID de tarea (opcional)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = rememberBubbleClick {
                    onSendChallenge(
                        selectedMode,
                        selectedTime,
                        selectedSide,
                        taskIdInput.trim().takeIf { it.isNotEmpty() }
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Enviar desafío", color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = rememberBubbleClick(onDismiss)) {
                Text("Cancelar", color = ChessVoiceColors.TextSecondary)
            }
        }
    )
}

/**
 * Aviso para el receptor con acciones **Aceptar / Rechazar / Ocupado** (`AUT-77`).
 */
@Composable
fun IncomingChallengeBannerDialog(
    challenge: LiveChallengePayload,
    onRespond: (LiveChallengeStatus) -> Unit,
    onDismiss: () -> Unit
) {
    val shortFrom = remember(challenge.fromName) {
        LivePresencePolicy.formatPlayerShortName(challenge.fromName).ifBlank { challenge.fromName }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = {
            Text(
                text = "Desafío de $shortFrom",
                color = ChessVoiceColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Text(
                text = "Modo: ${challenge.gameMode.labelEs} · Tiempo: ${challenge.timeControl} · Bando sugerido: ${challenge.suggestedSide.labelEs}",
                fontSize = 12.5.sp,
                color = ChessVoiceColors.TextSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = rememberBubbleClick { onRespond(LiveChallengeStatus.ACCEPTED) },
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Aceptar", color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = rememberBubbleClick { onRespond(LiveChallengeStatus.BUSY) }) {
                    Text("Ocupado", color = ChessVoiceColors.AccentGold, fontSize = 11.5.sp)
                }
                TextButton(onClick = rememberBubbleClick { onRespond(LiveChallengeStatus.DECLINED) }) {
                    Text("Rechazar", color = ChessVoiceColors.ErrorCoral, fontSize = 11.5.sp)
                }
            }
        }
    )
}

/**
 * Modal de **Espectador («Ver en vivo»)** en solo lectura (`AUT-77`):
 * - Sondea `GET /api/live/state?matchId=...` cada `3_000 ms` solo en `Lifecycle.State.RESUMED`.
 * - **Regla clave:** renderiza siempre `ChessBoardView` con **`hidePieces = false`** (todas las
 *   piezas visibles para el espectador/profesor) y `lastMove` resaltado, incluso si la partida
 *   es **a ciegas (`BLINDFOLD`)**.
 */
@Composable
fun LiveSpectatorDialog(
    matchId: String,
    fallbackTitle: String,
    boardPalette: BoardPalette,
    pieceSet: PieceSetId,
    onDismiss: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var snapshot by remember(matchId) { mutableStateOf<LiveMatchSnapshot?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var offlineError by remember { mutableStateOf(false) }

    val refreshOnce: suspend () -> Unit = {
        isRefreshing = true
        val fetched = LiveMatchBroadcastClient.shared.fetchLiveMatchState(matchId)
        if (fetched != null) {
            snapshot = fetched
            offlineError = false
        } else {
            offlineError = true
        }
        isRefreshing = false
    }

    LaunchedEffect(lifecycleOwner, matchId) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                refreshOnce()
                delay(LiveSpectatorPolicy.POLL_INTERVAL_MS)
            }
        }
    }

    val current = snapshot
    val board = remember(current?.fen) {
        val fen = current?.fen?.ifBlank { LiveSpectatorPolicy.DEFAULT_STARTING_FEN }
            ?: LiveSpectatorPolicy.DEFAULT_STARTING_FEN
        ChessBoard.fromFen(fen).getOrDefault(ChessBoard.initial())
    }
    val lastMove = remember(current?.lastMoveUci) {
        val pair = LiveSpectatorPolicy.parseUciLastMove(current?.lastMoveUci) ?: return@remember null
        val from = Square.parse(pair.first) ?: return@remember null
        val to = Square.parse(pair.second) ?: return@remember null
        Move(from = from, to = to)
    }
    val badgeText = LiveSpectatorPolicy.formatSpectatorBadge(current?.mode, current?.status)
    val isBlindfold = LiveSpectatorPolicy.isBlindfoldMode(current?.mode)
    val spectatorHidePieces = LiveSpectatorPolicy.resolveHidePiecesForSpectator(current?.mode.orEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (offlineError) Color(0xFF7B8794) else ChessVoiceColors.ErrorCoral)
                    )
                    val shortTitle = remember(fallbackTitle) {
                        LivePresencePolicy.formatPlayerShortName(fallbackTitle).ifBlank { "Ver en vivo" }
                    }
                    Text(
                        text = shortTitle,
                        color = ChessVoiceColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = rememberBubbleClick { scope.launch { refreshOnce() } },
                    enabled = !isRefreshing,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Actualizar",
                        tint = if (isRefreshing) ChessVoiceColors.TextSecondary else ChessVoiceColors.AccentBlue,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = if (isBlindfold) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.AccentEmeraldSoft,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.border(
                        1.dp,
                        if (isBlindfold) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald,
                        RoundedCornerShape(999.dp)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = null,
                            tint = if (isBlindfold) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = badgeText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isBlindfold) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = if (current != null) {
                        val w = LivePresencePolicy.formatPlayerShortName(current.whiteName).ifBlank { current.whiteName }
                        val b = LivePresencePolicy.formatPlayerShortName(current.blackName).ifBlank { current.blackName }
                        "♔ $w  vs  ♚ $b"
                    } else if (offlineError) {
                        "Transmisión no disponible en este momento."
                    } else {
                        "Conectando a la partida…"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                ChessBoardView(
                    board = board,
                    palette = boardPalette,
                    pieceSet = pieceSet,
                    flipped = false,
                    selectedSquare = null,
                    legalTargets = emptySet(),
                    lastMove = lastMove,
                    showCoordinates = true,
                    showLegalHints = false,
                    hidePieces = spectatorHidePieces,
                    enabled = false,
                    edgeToEdge = true,
                    onSquareClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = rememberBubbleClick(onDismiss),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Spacer(modifier = Modifier.width(2.dp))
                Text("Cerrar", color = ChessVoiceColors.AccentBlue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    )
}

/**
 * Panel estilo Lichess abierto desde la campanita del encabezado (`AUT-83`):
 * muestra desafíos entrantes (**Aceptar / Rechazar / Ocupado**), aviso de actualización
 * lista (si existe) y acceso rápido a **Jugadores en vivo**.
 */
@Composable
fun NotificationsBellSheet(
    incomingChallenges: List<LiveChallengePayload>,
    readyUpdateVersionName: String?,
    onRespondChallenge: (LiveChallengePayload, LiveChallengeStatus) -> Unit,
    onInstallReadyUpdate: () -> Unit,
    onOpenPlayersList: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = {
            Text(
                text = "Notificaciones",
                color = ChessVoiceColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (readyUpdateVersionName != null) {
                    Surface(
                        color = ChessVoiceColors.AccentEmeraldSoft,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ChessVoiceColors.AccentEmerald, RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Versión $readyUpdateVersionName lista",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ChessVoiceColors.AccentEmerald,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = rememberBubbleClick(onInstallReadyUpdate),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("Instalar", fontSize = 11.sp, color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (incomingChallenges.isEmpty() && readyUpdateVersionName == null) {
                    Surface(
                        color = ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Sin desafíos pendientes por ahora.",
                            fontSize = 12.sp,
                            color = ChessVoiceColors.TextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    incomingChallenges.forEach { ch ->
                        val shortFrom = LivePresencePolicy.formatPlayerShortName(ch.fromName).ifBlank { ch.fromName }
                        Surface(
                            color = ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "$shortFrom te desafía",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${ch.gameMode.labelEs} · ${ch.timeControl} · ${ch.suggestedSide.labelEs}",
                                    fontSize = 11.sp,
                                    color = ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = rememberBubbleClick { onRespondChallenge(ch, LiveChallengeStatus.ACCEPTED) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text("Aceptar", fontSize = 10.5.sp, color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(
                                        onClick = rememberBubbleClick { onRespondChallenge(ch, LiveChallengeStatus.BUSY) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text("Ocupado", fontSize = 10.5.sp, color = ChessVoiceColors.AccentGold)
                                    }
                                    TextButton(
                                        onClick = rememberBubbleClick { onRespondChallenge(ch, LiveChallengeStatus.DECLINED) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text("Rechazar", fontSize = 10.5.sp, color = ChessVoiceColors.ErrorCoral)
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = rememberBubbleClick(onOpenPlayersList),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ver jugadores en vivo",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.AccentBlue
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = rememberBubbleClick(onDismiss)) {
                Text("Cerrar", color = ChessVoiceColors.AccentBlue, fontWeight = FontWeight.Bold)
            }
        }
    )
}

/**
 * Banner visible con spinner animado para desafíos salientes (`AUT-92`):
 * - `WAITING`: `"Desafío enviado a <Rival> · Esperando que acepte…"` + botón **Cancelar**.
 * - `DECLINED` / `ERROR`: aviso en rojo (`ErrorCoral`).
 * - `BUSY`: aviso en ámbar (`AccentGold`).
 */
@Composable
fun OutgoingChallengeStatusBanner(
    state: OutgoingChallengeUiState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!state.isVisible) return
    val isWaiting = state.phase == OutgoingChallengeUiPhase.WAITING
    val isErrorOrDeclined = state.phase == OutgoingChallengeUiPhase.DECLINED ||
        state.phase == OutgoingChallengeUiPhase.ERROR
    val isBusy = state.phase == OutgoingChallengeUiPhase.BUSY
    val bgColor = when {
        isErrorOrDeclined -> ChessVoiceColors.ErrorCoral.copy(alpha = 0.14f)
        isBusy || isWaiting -> ChessVoiceColors.AccentGoldSoft
        else -> ChessVoiceColors.AccentEmeraldSoft
    }
    val borderColor = when {
        isErrorOrDeclined -> ChessVoiceColors.ErrorCoral
        isBusy || isWaiting -> ChessVoiceColors.AccentGold
        else -> ChessVoiceColors.AccentEmerald
    }
    val textColor = when {
        isErrorOrDeclined -> ChessVoiceColors.ErrorCoral
        isBusy || isWaiting -> ChessVoiceColors.TextPrimary
        else -> ChessVoiceColors.AccentEmerald
    }
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.2.dp, borderColor, RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isWaiting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = ChessVoiceColors.AccentGold
                )
            }
            Text(
                text = state.messageEs,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isWaiting) {
                TextButton(
                    onClick = rememberBubbleClick(onCancel),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "Cancelar",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.ErrorCoral
                    )
                }
            } else {
                IconButton(
                    onClick = rememberBubbleClick(onDismiss),
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cerrar aviso",
                        tint = textColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Estado liviano fuera de `TwoPlayerMatchDialogs` / `TwoPlayerMatchScreen` para pasar
 * el desafío aceptado (`activeMatchId`, tiempo, bando y nombre real del rival) sin elevar
 * registros Dalvik (`AUT-83`, `AUT-92`).
 */
object AcceptedChallengeLaunchState {
    var activeChallenge by mutableStateOf<LiveChallengePayload?>(null)
        private set
    var opponentDisplayNameHint by mutableStateOf("")
        private set

    fun setAccepted(challenge: LiveChallengePayload, opponentNameHint: String = "") {
        activeChallenge = challenge
        opponentDisplayNameHint = opponentNameHint.trim()
    }

    fun clear() {
        activeChallenge = null
        opponentDisplayNameHint = ""
    }

    fun parseTimeControlPreset(raw: String): com.chessvoice.core.data.TimeControlPreset? {
        val parts = raw.trim().split('+')
        val mins = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val inc = parts.getOrNull(1)?.toIntOrNull() ?: 0
        if (mins <= 0) return null
        return com.chessvoice.core.data.TimeControlPreset(
            baseMinutes = mins,
            incrementSeconds = inc,
            isUnlimited = false
        )
    }
}
