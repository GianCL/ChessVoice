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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.chessvoice.core.data.LiveSpectatorPolicy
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

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = {
            Text(
                text = "Desafiar a $targetPlayerName",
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LiveSpectatorPolicy.DEFAULT_TIME_CONTROLS.forEach { tc ->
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = {
            Text(
                text = "Desafío de ${challenge.fromName}",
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
                    Text(
                        text = fallbackTitle.ifBlank { "Ver en vivo" },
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
                        "♔ ${current.whiteName}  vs  ♚ ${current.blackName}"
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
