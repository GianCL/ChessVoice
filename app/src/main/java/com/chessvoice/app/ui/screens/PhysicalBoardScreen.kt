package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.ClockUiState
import com.chessvoice.app.ui.GameUiState
import com.chessvoice.app.ui.components.BackgroundContinuityCard
import com.chessvoice.app.ui.components.KeepScreenOnEffect
import com.chessvoice.app.ui.components.AnnotationReplayBar
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.core.data.GameReplayState
import com.chessvoice.core.data.SanReplayHelper
import com.chessvoice.app.ui.components.NewGameProtectionDialog
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.components.VoiceDisplayPhase
import com.chessvoice.app.ui.components.resolveVoiceDisplayPhase
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.voice.VoiceInputMode
import com.chessvoice.core.voice.VoiceRuntimeDiagnostics
import kotlinx.coroutines.flow.StateFlow

/**
 * Modo dedicado para entrenar con tablero físico real manos libres:
 * - Anuncio grande y nítido de la última jugada de la máquina + botón «Repetir en voz alta».
 * - Micrófono central ergonómico con los 4 estados diferenciados (Escuchando / Pensando / Hablando / Desactivado).
 * - Selector directo Manual / Continua + tablero de comprobación plegable con arrastre y toque.
 */
@Composable
fun PhysicalBoardScreen(
    gameState: GameUiState,
    clockStateFlow: StateFlow<ClockUiState>,
    voiceState: VoiceBridgeState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onSwitchToDigitalBoard: () -> Unit,
    onRestartSameConfig: () -> Unit,
    onOpenNewSetup: () -> Unit,
    onToggleShowPosition: () -> Unit,
    onToggleBackgroundContinuity: (Boolean) -> Unit,
    isBatteryUnrestricted: Boolean,
    oemBatteryGuidance: String,
    runtimeDiagnosticsFlow: StateFlow<VoiceRuntimeDiagnostics>? = null,
    onOpenBatterySettings: () -> Unit,
    onMicClick: () -> Unit,
    onToggleContinuousVoice: () -> Unit,
    onRepeatLastMove: () -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onPauseOrResume: () -> Unit,
    onSquareClick: (Square) -> Unit,
    onMoveDrag: (Square, Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onConfirmPending: () -> Unit = {},
    onCancelPending: () -> Unit = {},
    sharedClock: com.chessvoice.core.chess.ChessClockState? = null,
    onOpenFullClock: () -> Unit = {},
    onToggleClockPause: () -> Unit = {}
) {
    val showVerifyBoard = gameState.showPositionOverlay || gameState.isGameOver
    var replayState by remember { mutableStateOf(GameReplayState()) }
    LaunchedEffect(gameState.moveHistorySan.size) {
        replayState = replayState.syncToTotal(gameState.moveHistorySan.size)
    }
    LaunchedEffect(replayState.isPlaying, replayState.currentPly, replayState.totalPlies) {
        if (replayState.isPlaying) {
            kotlinx.coroutines.delay(900L)
            replayState = replayState.tickAdvance()
        }
    }
    var showNewGameDialog by remember { mutableStateOf(false) }
    KeepScreenOnEffect()

    val phase = resolveVoiceDisplayPhase(
        pipelineState = voiceState.pipelineState,
        engineThinking = gameState.engineThinking
    )
    val isContinuous = voiceState.inputMode == VoiceInputMode.AUTO_ON_USER_TURN
    val phaseAccent = when (phase) {
        VoiceDisplayPhase.PREPARING -> ChessVoiceColors.AccentGold
        VoiceDisplayPhase.LISTENING -> ChessVoiceColors.AccentEmerald
        VoiceDisplayPhase.THINKING -> ChessVoiceColors.AccentGold
        VoiceDisplayPhase.SPEAKING -> ChessVoiceColors.AccentCyan
        VoiceDisplayPhase.DISABLED -> ChessVoiceColors.AccentBlue
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        // Cabecera sobria
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Menú", tint = ChessVoiceColors.TextPrimary)
            }
            OpponentPortrait(profile = gameState.personality, size = 30.dp, circular = true)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tablero físico",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChessVoiceColors.TextPrimary
                )
                val oppTier = gameState.difficultyTier
                Text(
                    text = "${oppTier.avatarName} · ${oppTier.displayLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
            IconButton(onClick = { showNewGameDialog = true }) {
                Icon(Icons.Default.Refresh, contentDescription = "Volver a empezar", tint = ChessVoiceColors.AccentEmerald)
            }
            IconButton(onClick = onSwitchToDigitalBoard) {
                Icon(Icons.Default.GridOn, contentDescription = "Ver tablero digital", tint = ChessVoiceColors.AccentBlue)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Reloj 7-segmentos físico desacoplado (acceso directo sin perder turno/incremento)
            if (sharedClock != null) {
                OtbMiniClockStrip(
                    clock = sharedClock,
                    onOpenFullClock = onOpenFullClock,
                    onTogglePause = onToggleClockPause
                )
            }
            // Reloj opcional (aislado para evitar recomposiciones innecesarias en el resto de la pantalla)
            if (gameState.timeControlEnabled) {
                IsolatedPhysicalClockRow(clockStateFlow = clockStateFlow)
            }

            // Tarjeta protagonista: última jugada de la máquina
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Última jugada de la máquina",
                        style = MaterialTheme.typography.labelMedium,
                        color = ChessVoiceColors.TextSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = gameState.lastMachineMoveAnnouncement.ifBlank { "Esperando primera jugada" },
                            style = MaterialTheme.typography.headlineMedium,
                            color = ChessVoiceColors.TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        if (gameState.lastMachineMoveSan.isNotBlank()) {
                            Surface(
                                color = ChessVoiceColors.AccentGoldSoft,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = gameState.lastMachineMoveSan,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.AccentGold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    val moveNum = gameState.moveHistorySan.size / 2 + 1
                    val turnInfo = if (gameState.isUserTurn) "Jugada $moveNum · Tu turno" else "Jugada $moveNum · Turno de la máquina"
                    Text(turnInfo, style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.AccentEmerald)

                    Button(
                        onClick = onRepeatLastMove,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Repetir en voz alta", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Confirmación pendiente (confusión fonética o confirmación de abandono)
            gameState.pendingConfirmationPrompt?.let { prompt ->
                Surface(
                    color = ChessVoiceColors.AccentGoldSoft,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onConfirmPending,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Confirmar (Sí)", color = Color.White, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onCancelPending,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Corregir (No)", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Botón central grande de micrófono
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(phaseAccent.copy(alpha = 0.16f))
                    .border(2.dp, phaseAccent, CircleShape)
                    .clickable(onClick = onMicClick),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .background(phaseAccent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (phase == VoiceDisplayPhase.LISTENING) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = "Micrófono",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = phase.label.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = phaseAccent
                )
                val feedback = when {
                    voiceState.partialTranscript.isNotBlank() -> "«${voiceState.partialTranscript}»"
                    gameState.feedbackBanner.isNotBlank() -> gameState.feedbackBanner
                    else -> "Di tu jugada, «Repite», «Deshacer» o «Corregir»."
                }
                Text(
                    text = feedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = ChessVoiceColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            // Rejilla limpia de los 4 estados de voz
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PhaseChip(VoiceDisplayPhase.LISTENING, phase == VoiceDisplayPhase.LISTENING, ChessVoiceColors.AccentEmerald, Modifier.weight(1f))
                        PhaseChip(VoiceDisplayPhase.THINKING, phase == VoiceDisplayPhase.THINKING, ChessVoiceColors.AccentGold, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PhaseChip(VoiceDisplayPhase.SPEAKING, phase == VoiceDisplayPhase.SPEAKING, ChessVoiceColors.AccentCyan, Modifier.weight(1f))
                        PhaseChip(VoiceDisplayPhase.DISABLED, phase == VoiceDisplayPhase.DISABLED, ChessVoiceColors.TextSecondary, Modifier.weight(1f))
                    }
                }
            }

            // Selector Manual / Continua
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ModeSegment("Manual", !isContinuous, { if (isContinuous) onToggleContinuousVoice() }, Modifier.weight(1f))
                    ModeSegment("Continua", isContinuous, { if (!isContinuous) onToggleContinuousVoice() }, Modifier.weight(1f))
                }
            }

            // Botón y tarjeta desplegable «Ver posición» / «Ocultar posición» (oculta por defecto)
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleShowPosition)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (showVerifyBoard) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            tint = ChessVoiceColors.AccentBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (showVerifyBoard) "Ocultar posición" else "Ver posición",
                                style = MaterialTheme.typography.titleMedium,
                                color = ChessVoiceColors.TextPrimary
                            )
                            Text(
                                text = gameState.moveHistorySan.takeLast(6).joinToString(" ").ifBlank { "Posición inicial · Di «Ver posición»" },
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = ChessVoiceColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = if (showVerifyBoard) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = ChessVoiceColors.TextSecondary
                        )
                    }
                    if (showVerifyBoard || replayState.isReviewing) {
                        val (displayBoard, displayLastMove) = remember(gameState.moveHistorySan, replayState.currentPly, gameState.board, gameState.lastMove) {
                            if (replayState.isReviewing && gameState.moveHistorySan.isNotEmpty()) {
                                SanReplayHelper.boardAndLastMoveAt(gameState.moveHistorySan, replayState.currentPly)
                            } else {
                                gameState.board to gameState.lastMove
                            }
                        }
                        ChessBoardView(
                            board = displayBoard,
                            palette = preferences.toBoardPalette(),
                            pieceSet = preferences.pieceSet,
                            flipped = gameState.flipped,
                            selectedSquare = if (replayState.isReviewing) null else gameState.selectedSquare,
                            legalTargets = if (replayState.isReviewing) emptySet() else gameState.legalTargets,
                            lastMove = displayLastMove,
                            showCoordinates = preferences.showCoordinates,
                            showLegalHints = preferences.showLegalMoveHints && !replayState.isReviewing,
                            enabled = gameState.isUserTurn && !gameState.isGameOver && !replayState.isReviewing,
                            edgeToEdge = false,
                            pendingPromotionMoves = if (replayState.isReviewing) emptyList() else gameState.pendingPromotionMoves,
                            onPromotionSelected = onPromotionSelected,
                            onDismissPromotion = onDismissPromotion,
                            onMoveDrag = onMoveDrag,
                            onSquareClick = onSquareClick,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    if (gameState.moveHistorySan.isNotEmpty()) {
                        AnnotationReplayBar(
                            replayState = replayState,
                            onStart = { replayState = replayState.stepStart() },
                            onBack = { replayState = replayState.stepBack() },
                            onTogglePlay = { replayState = replayState.togglePlay() },
                            onForward = { replayState = replayState.stepForward() },
                            onEnd = { replayState = replayState.stepEnd() },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Acciones rápidas adaptadas a pantallas pequeñas (Retroceder, Pausa/Seguir, Pista, Nueva partida)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PhysicalActionTile(Icons.AutoMirrored.Filled.Undo, "Retrocede", ChessVoiceColors.TextPrimary, onUndo, Modifier.weight(1f))
                PhysicalActionTile(
                    icon = if (gameState.isGamePaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    label = if (gameState.isGamePaused) "Seguir" else "Pausa",
                    tint = if (gameState.isGamePaused) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                    onClick = onPauseOrResume,
                    modifier = Modifier.weight(1f)
                )
                PhysicalActionTile(Icons.Default.Lightbulb, "Pista", ChessVoiceColors.AccentGold, onHint, Modifier.weight(1f))
                PhysicalActionTile(Icons.Default.Refresh, "Volver a empezar", ChessVoiceColors.AccentEmerald, { showNewGameDialog = true }, Modifier.weight(1.25f))
            }

            // Continuidad opcional con pantalla apagada / minimizada
            BackgroundContinuityCard(
                enabled = gameState.backgroundContinuityActive,
                gameOver = gameState.isGameOver,
                isBatteryUnrestricted = isBatteryUnrestricted,
                oemBatteryGuidance = oemBatteryGuidance,
                runtimeDiagnosticsFlow = runtimeDiagnosticsFlow,
                onToggle = onToggleBackgroundContinuity,
                onOpenBatterySettings = onOpenBatterySettings
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showNewGameDialog) {
        NewGameProtectionDialog(
            gameState = gameState,
            onDismiss = { showNewGameDialog = false },
            onRestartSameConfig = onRestartSameConfig,
            onChangeSetup = onOpenNewSetup
        )
    }
}

@Composable
private fun PhaseChip(phase: VoiceDisplayPhase, active: Boolean, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = if (active) color.copy(alpha = 0.18f) else Color.Transparent,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (active) color else color.copy(alpha = 0.35f))
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = phase.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                color = if (active) ChessVoiceColors.TextPrimary else ChessVoiceColors.TextSecondary
            )
        }
    }
}

@Composable
private fun ModeSegment(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = if (selected) ChessVoiceColors.AccentBlue else Color.Transparent,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else ChessVoiceColors.TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 9.dp)
        )
    }
}

@Composable
private fun PhysicalActionTile(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = ChessVoiceColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun IsolatedPhysicalClockRow(clockStateFlow: StateFlow<ClockUiState>) {
    val clockState by clockStateFlow.collectAsState()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PhysicalClockCard("Blancas", clockState.whiteRemainingMs, Modifier.weight(1f))
        PhysicalClockCard("Negras", clockState.blackRemainingMs, Modifier.weight(1f))
    }
}

@Composable
private fun PhysicalClockCard(label: String, ms: Long, modifier: Modifier = Modifier) {
    var showPace by remember { mutableStateOf(false) }
    val holder = com.chessvoice.core.data.ActiveSessionProClockHolder
    val hasPace = holder.activeGameWhiteDurationsMs.isNotEmpty() || holder.activeGameBlackDurationsMs.isNotEmpty()
    if (showPace) {
        com.chessvoice.app.ui.components.ClockPaceChartDialog(
            whiteDurationsMs = holder.activeGameWhiteDurationsMs,
            blackDurationsMs = holder.activeGameBlackDurationsMs,
            onDismiss = { showPace = false }
        )
    }
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(10.dp),
        modifier = if (hasPace) modifier.clickable { showPace = true } else modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
            com.chessvoice.app.ui.components.CompactLedClockChip(
                remainingMs = ms,
                isActive = false,
                digitHeight = 15.dp,
                horizontalPadding = 6.dp,
                verticalPadding = 3.dp
            )
        }
    }
}
