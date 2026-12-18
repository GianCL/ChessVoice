package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.voice.AsrBackendStatus
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.ClockUiState
import com.chessvoice.app.ui.GameUiState
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.components.PromotionPickerDialog
import com.chessvoice.app.ui.components.Voice4StatePillRow
import com.chessvoice.app.ui.components.VoiceVisualState
import com.chessvoice.app.ui.components.resolveVoiceVisualState
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.voice.ChessMoveSpeechFormatter
import com.chessvoice.core.voice.VoiceInputMode
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

@Composable
fun GameScreen(
    gameState: GameUiState,
    clockStateFlow: StateFlow<ClockUiState>,
    voiceState: VoiceBridgeState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onOpenPhysicalMode: () -> Unit,
    onOpenNewSetup: () -> Unit,
    onSquareClick: (Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onResolveAmbiguous: (Move) -> Unit,
    onMicClick: () -> Unit,
    onToggleContinuousVoice: () -> Unit,
    onRepeatLastMove: () -> Unit,
    onUndo: () -> Unit,
    onFlipBoard: () -> Unit,
    onSaveGame: (String) -> Unit,
    onHint: () -> Unit,
    onUpdateVoiceQuickSettings: (Boolean, Float) -> Unit,
    pgnProvider: () -> String
) {
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showVoiceQuickDialog by remember { mutableStateOf(false) }

    val palette = preferences.boardTheme.toBoardPalette()
    val visualVoiceState = resolveVoiceVisualState(voiceState.pipelineState, gameState.engineThinking)
    val isListening = visualVoiceState == VoiceVisualState.LISTENING
    val isContinuous = voiceState.inputMode == VoiceInputMode.AUTO_ON_USER_TURN

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Barra superior compacta: Atrás + Retrato + Rival + Voz rápida + Reloj rival
        Surface(
            color = ChessVoiceColors.Surface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Menú", tint = ChessVoiceColors.TextPrimary)
                }
                OpponentPortrait(
                    profile = gameState.personality,
                    size = 38.dp,
                    circular = true,
                    showOnlineDot = true,
                    highlighted = !gameState.isUserTurn && !gameState.isGameOver
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = gameState.personality.personaName,
                        style = MaterialTheme.typography.titleMedium,
                        color = ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${gameState.personality.displayName} · ~${gameState.personality.targetElo} Elo",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChessVoiceColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onOpenPhysicalMode, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.GraphicEq, contentDescription = "Modo tablero físico", tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { showVoiceQuickDialog = true }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (preferences.ttsEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "Ajuste de voz",
                        tint = ChessVoiceColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (gameState.timeControlEnabled) {
                    IsolatedSingleClockPill(
                        clockStateFlow = clockStateFlow,
                        isWhiteClock = gameState.userColor == ChessColor.BLACK,
                        isActive = !gameState.isGameOver && gameState.board.sideToMove != gameState.userColor,
                        prefix = ""
                    )
                }
            }
        }

        if (gameState.engineThinking) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = ChessVoiceColors.AccentGold,
                trackColor = ChessVoiceColors.SurfaceElevated
            )
        }

        // 2. TABLERO AL MÁXIMO ANCHO DISPONIBLE (Verde y Crema predeterminado + piezas Cburnett/Mérida/Kosal)
        ChessBoardView(
            board = gameState.board,
            palette = palette,
            pieceSet = preferences.pieceSet,
            flipped = gameState.flipped,
            selectedSquare = gameState.selectedSquare,
            legalTargets = gameState.legalTargets,
            lastMove = gameState.lastMove,
            hintFromSquare = gameState.hintFromSquare,
            hintToSquare = gameState.hintToSquare,
            showCoordinates = preferences.showCoordinates,
            showLegalHints = preferences.showLegalMoveHints,
            enabled = gameState.isUserTurn,
            onSquareClick = onSquareClick
        )

        // 3. Tira SAN coherente con la posición + Indicador de turno y reloj del jugador
        Surface(
            color = ChessVoiceColors.Surface,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .clickable { showHistoryDialog = true },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (gameState.moveHistorySan.isEmpty()) {
                        Text(
                            text = "Posición inicial · Sin jugadas",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.TextSecondary
                        )
                    } else {
                        val pairs = gameState.moveHistorySan.chunked(2)
                        pairs.forEachIndexed { idx, pair ->
                            val text = if (pair.size == 2) "${idx + 1}. ${pair[0]} ${pair[1]}" else "${idx + 1}. ${pair[0]}"
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                color = if (idx == pairs.lastIndex) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary
                            )
                        }
                    }
                }
                if (gameState.timeControlEnabled) {
                    IsolatedSingleClockPill(
                        clockStateFlow = clockStateFlow,
                        isWhiteClock = gameState.userColor == ChessColor.WHITE,
                        isActive = gameState.isUserTurn,
                        prefix = if (gameState.isUserTurn) "Tu turno · " else "Tú · "
                    )
                } else {
                    Surface(
                        color = if (gameState.isUserTurn) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.border(
                            1.dp,
                            if (gameState.isUserTurn) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                            RoundedCornerShape(10.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (gameState.isUserTurn) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (gameState.isUserTurn) "Tu turno" else "Pensando",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (gameState.isUserTurn) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Banner de fin de partida si terminó
        if (gameState.isGameOver) {
            val endMsg = when {
                gameState.timeoutWinner != null ->
                    if (gameState.timeoutWinner == gameState.userColor) "¡Victoria por tiempo!" else "Fin por tiempo: gana ${gameState.personality.personaName}."
                gameState.status is GameStatus.Checkmate ->
                    if (gameState.status.winner == gameState.userColor) "¡Jaque mate! Has ganado." else "Jaque mate. Gana ${gameState.personality.personaName}."
                else -> "Partida finalizada en tablas."
            }
            Surface(
                color = ChessVoiceColors.AccentGoldSoft,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.AccentGold, RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(endMsg, style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.AccentGold, modifier = Modifier.weight(1f))
                    Button(
                        onClick = onOpenNewSetup,
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold)
                    ) {
                        Text("Nueva", color = ChessVoiceColors.OnGold, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Chips de aclaración en caso de ambigüedad
        if (gameState.ambiguousCandidates.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (cand in gameState.ambiguousCandidates) {
                    Button(
                        onClick = { onResolveAmbiguous(cand) },
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold)
                    ) {
                        Text(
                            ChessMoveSpeechFormatter.formatDisambiguationChipLabel(gameState.board, cand),
                            color = ChessVoiceColors.OnGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 4. Indicador de los 4 estados de voz + transcripción en vivo
        val liveLine = when {
            voiceState.partialTranscript.isNotBlank() -> "«${voiceState.partialTranscript}»"
            gameState.feedbackBanner.isNotBlank() -> gameState.feedbackBanner
            voiceState.asrStatus == AsrBackendStatus.UNAVAILABLE -> "Voz offline no disponible (usa el tablero táctil)"
            else -> ""
        }
        Voice4StatePillRow(
            activeState = visualVoiceState,
            transcriptText = liveLine,
            compact2x2 = false
        )

        // 5. Dock protagonista de Micrófono + Selector Manual / Continua
        Surface(
            color = ChessVoiceColors.Surface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val micBg = when (visualVoiceState) {
                    VoiceVisualState.LISTENING -> ChessVoiceColors.AccentEmerald
                    VoiceVisualState.SPEAKING -> ChessVoiceColors.AccentCyan
                    VoiceVisualState.THINKING -> ChessVoiceColors.AccentGold
                    VoiceVisualState.DISABLED -> ChessVoiceColors.AccentEmerald
                }
                val micFg = if (visualVoiceState == VoiceVisualState.THINKING) ChessVoiceColors.OnGold else ChessVoiceColors.OnEmerald
                Button(
                    onClick = onMicClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = micBg)
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = "Micrófono",
                        tint = micFg,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (visualVoiceState) {
                            VoiceVisualState.LISTENING -> if (isContinuous) "Escucha activa" else "Escuchando…"
                            VoiceVisualState.SPEAKING -> "Hablando…"
                            VoiceVisualState.THINKING -> "Pensando…"
                            VoiceVisualState.DISABLED -> "Hablar jugada"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = micFg,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Selector compacto pero cómodo Manual / Continua
                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
                        .clickable { onToggleContinuousVoice() }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Manual",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!isContinuous) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary,
                            fontWeight = if (!isContinuous) FontWeight.Bold else FontWeight.Normal
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Continua",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isContinuous) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                            fontWeight = if (isContinuous) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        // 6. Barra inferior cómoda de 6 utilidades
        Surface(
            color = ChessVoiceColors.Surface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                GameUtilityItem(Icons.Default.Replay, "Repetir", false, onRepeatLastMove, Modifier.weight(1f))
                GameUtilityItem(Icons.AutoMirrored.Filled.Undo, "Deshacer", false, onUndo, Modifier.weight(1f))
                GameUtilityItem(Icons.Default.Autorenew, "Girar", false, onFlipBoard, Modifier.weight(1f))
                GameUtilityItem(Icons.Default.BookmarkBorder, "Guardar", false, { showSaveDialog = true }, Modifier.weight(1f))
                GameUtilityItem(Icons.Default.History, "Historial", false, { showHistoryDialog = true }, Modifier.weight(1f))
                GameUtilityItem(Icons.Default.Lightbulb, "Pista", true, onHint, Modifier.weight(1f))
            }
        }
    }

    if (gameState.pendingPromotionMoves.isNotEmpty()) {
        PromotionPickerDialog(
            color = gameState.userColor,
            pieceSet = preferences.pieceSet,
            onSelect = onPromotionSelected,
            onDismiss = onDismissPromotion
        )
    }

    if (showSaveDialog) {
        var titleInput by remember(gameState.title) { mutableStateOf(gameState.title) }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Guardar partida") },
            text = {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Nombre de la partida") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showSaveDialog = false
                    onSaveGame(titleInput)
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showHistoryDialog) {
        val pgn = remember(gameState.moveHistorySan) { pgnProvider() }
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Historial de movimientos (PGN)") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = if (gameState.moveHistorySan.isEmpty()) "Todavía no hay movimientos." else pgn,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (showVoiceQuickDialog) {
        var ttsOn by remember(preferences.ttsEnabled) { mutableStateOf(preferences.ttsEnabled) }
        var rate by remember(preferences.ttsSpeechRate) { mutableStateOf(preferences.ttsSpeechRate) }
        AlertDialog(
            onDismissRequest = { showVoiceQuickDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Tune, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Voz rápida")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Anunciar jugadas en voz alta")
                        Switch(checked = ttsOn, onCheckedChange = { ttsOn = it })
                    }
                    Text("Velocidad de voz: ${String.format(Locale.US, "%.2fx", rate)}")
                    Slider(value = rate, onValueChange = { rate = it }, valueRange = 0.6f..1.6f)
                }
            },
            confirmButton = {
                Button(onClick = {
                    showVoiceQuickDialog = false
                    onUpdateVoiceQuickSettings(ttsOn, rate)
                }) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = { showVoiceQuickDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun IsolatedSingleClockPill(
    clockStateFlow: StateFlow<ClockUiState>,
    isWhiteClock: Boolean,
    isActive: Boolean,
    prefix: String
) {
    val clock by clockStateFlow.collectAsState()
    val timeMs = if (isWhiteClock) clock.whiteRemainingMs else clock.blackRemainingMs
    val totalSec = (timeMs / 1000L).coerceAtLeast(0L)
    val formatted = String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
    val lowTime = timeMs < 30_000L

    Surface(
        color = if (isActive) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.border(
            1.dp,
            when {
                lowTime -> ChessVoiceColors.ErrorCoral
                isActive -> ChessVoiceColors.AccentGold
                else -> ChessVoiceColors.Divider
            },
            RoundedCornerShape(10.dp)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isActive) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary.copy(alpha = 0.5f))
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "$prefix$formatted",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = when {
                    lowTime -> ChessVoiceColors.ErrorCoral
                    isActive -> ChessVoiceColors.AccentGold
                    else -> ChessVoiceColors.TextPrimary
                }
            )
        }
    }
}

@Composable
private fun GameUtilityItem(
    icon: ImageVector,
    label: String,
    highlightGold: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (highlightGold) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            color = if (highlightGold) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
