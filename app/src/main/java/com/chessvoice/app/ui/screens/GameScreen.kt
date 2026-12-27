package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.ClockUiState
import com.chessvoice.app.ui.GameUiState
import com.chessvoice.app.ui.components.AnnotationReplayBar
import com.chessvoice.app.ui.components.BoardThemeQuickDialog
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.core.data.GameReplayState
import com.chessvoice.core.data.SanReplayHelper
import com.chessvoice.app.ui.components.KeepScreenOnEffect
import com.chessvoice.app.ui.components.DinosaurAvatar
import com.chessvoice.app.ui.components.NewGameProtectionDialog
import com.chessvoice.app.ui.components.Voice4StatePillRow
import com.chessvoice.app.ui.components.VoiceDisplayPhase
import com.chessvoice.app.ui.components.resolveVoiceDisplayPhase
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.PieceSetId
import com.chessvoice.core.engine.DifficultyLevels30
import com.chessvoice.core.voice.VoiceInputMode
import kotlinx.coroutines.flow.StateFlow

/**
 * Pantalla de partida rediseñada con prioridad absoluta al tablero (estilo Lichess Mobile):
 * - Cinta horizontal compacta de jugadas SAN encima del tablero.
 * - Franjas finas de oponente y jugador con relojes tabulares de alto contraste.
 * - Tablero edge-to-edge con toque + arrastre fluido, animación 165 ms y coronación inline.
 * - Integración discreta y nítida de los controles de voz (4 estados + Manual/Continua).
 */
@Composable
fun GameScreen(
    gameState: GameUiState,
    clockStateFlow: StateFlow<ClockUiState>,
    voiceState: VoiceBridgeState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onOpenPhysicalMode: () -> Unit,
    onRestartSameConfig: () -> Unit,
    onOpenNewSetup: () -> Unit,
    onSquareClick: (Square) -> Unit,
    onMoveDrag: (Square, Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onResolveAmbiguous: (Move) -> Unit,
    onConfirmPending: () -> Unit = {},
    onCancelPending: () -> Unit = {},
    onMicClick: () -> Unit,
    onToggleContinuousVoice: () -> Unit,
    onRepeatLastMove: () -> Unit,
    onUndo: () -> Unit,
    onFlipBoard: () -> Unit,
    onSaveGame: (String?) -> Unit,
    onHint: () -> Unit,
    onAnalyzeGame: () -> Unit = {},
    onUpdateVoiceQuickSettings: (Boolean, Float) -> Unit,
    onSelectBoardTheme: (String) -> Unit = {},
    onSelectPieceSet: (PieceSetId) -> Unit = {},
    pgnProvider: () -> String
) {
    val boardPalette = remember(preferences.selectedBoardThemeId, preferences.boardTheme) { preferences.toBoardPalette() }
    val movePairs = remember(gameState.moveHistorySan) { gameState.moveHistorySan.chunked(2) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showNewGameDialog by remember { mutableStateOf(false) }
    var showBoardThemeDialog by remember { mutableStateOf(false) }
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
    val (displayBoard, displayLastMove) = remember(gameState.moveHistorySan, replayState.currentPly, gameState.board, gameState.lastMove) {
        if (replayState.isReviewing && gameState.moveHistorySan.isNotEmpty()) {
            SanReplayHelper.boardAndLastMoveAt(gameState.moveHistorySan, replayState.currentPly)
        } else {
            gameState.board to gameState.lastMove
        }
    }

    val voicePhase = resolveVoiceDisplayPhase(
        pipelineState = voiceState.pipelineState,
        engineThinking = gameState.engineThinking
    )
    val isContinuous = voiceState.inputMode == VoiceInputMode.AUTO_ON_USER_TURN
    val machineIsWhite = gameState.userColor == ChessColor.BLACK
    val machineTurn = !gameState.isUserTurn && !gameState.isGameOver
    val userTurn = gameState.isUserTurn && !gameState.isGameOver

    val topIsMachine = (!gameState.flipped && gameState.userColor == ChessColor.WHITE) ||
        (gameState.flipped && gameState.userColor == ChessColor.BLACK)

    val moveRibbonScroll = rememberScrollState()
    KeepScreenOnEffect()
    LaunchedEffect(gameState.moveHistorySan.size) {
        moveRibbonScroll.animateScrollTo(moveRibbonScroll.maxValue)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        // 1. Barra superior compacta (44 dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Menú", tint = ChessVoiceColors.TextPrimary, modifier = Modifier.size(20.dp))
            }
            val topTier = gameState.difficultyTier
            Text(
                text = "${topTier.avatarName} · ${topTier.displayLabel}",
                style = MaterialTheme.typography.titleMedium,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { showNewGameDialog = true }, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Volver a empezar", tint = ChessVoiceColors.AccentBlue, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { showBoardThemeDialog = true }, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Default.Palette, contentDescription = "Tema de tablero", tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onOpenPhysicalMode, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Default.GraphicEq, contentDescription = "Modo tablero físico", tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(20.dp))
            }
            IconButton(
                onClick = { onUpdateVoiceQuickSettings(!preferences.ttsEnabled, preferences.ttsSpeechRate) },
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = if (preferences.ttsEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = "Activar o silenciar voz",
                    tint = if (preferences.ttsEnabled) ChessVoiceColors.TextPrimary else ChessVoiceColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // 2. Cinta horizontal compacta de notación SAN (estilo Lichess Mobile)
        Surface(
            color = ChessVoiceColors.Surface,
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clickable { showHistoryDialog = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(moveRibbonScroll)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (gameState.moveHistorySan.isEmpty()) {
                    Text(
                        text = "Posición inicial · Toca, arrastra o dicta tu jugada",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChessVoiceColors.TextSecondary
                    )
                } else {
                    movePairs.forEachIndexed { idx, pair ->
                        val whitePly = idx * 2 + 1
                        val blackPly = idx * 2 + 2
                        Text(
                            text = "${idx + 1}.",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.TextSecondary
                        )
                        pair.forEachIndexed { sideIdx, san ->
                            val ply = if (sideIdx == 0) whitePly else blackPly
                            val isActive = replayState.currentPly == ply
                            Text(
                                text = san,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = if (isActive) ChessVoiceColors.AccentCyan else ChessVoiceColors.TextSecondary,
                                modifier = Modifier.clickable { replayState = replayState.jumpTo(ply) }
                            )
                        }
                    }
                }
            }
        }

        // Contenido principal con scroll de seguridad para celulares muy pequeños
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Spacer(modifier = Modifier.height(2.dp))

            // 3. Franja superior de jugador (reloj aislado para evitar recomposiciones del tablero)
            if (topIsMachine) {
                val oppTier = gameState.difficultyTier
                PlayerStripRow(
                    name = oppTier.avatarName,
                    subtitle = oppTier.displayLabel,
                    profile = gameState.personality,
                    isActiveTurn = machineTurn,
                    statusLabel = if (gameState.engineThinking) "Pensando…" else null,
                    clockStateFlow = if (gameState.timeControlEnabled) clockStateFlow else null,
                    clockIsWhite = machineIsWhite
                )
            } else {
                PlayerStripRow(
                    name = "Tú",
                    subtitle = if (gameState.userColor == ChessColor.WHITE) "Blancas" else "Negras",
                    profile = null,
                    isActiveTurn = userTurn,
                    statusLabel = if (userTurn) "Tu turno" else null,
                    clockStateFlow = if (gameState.timeControlEnabled) clockStateFlow else null,
                    clockIsWhite = !machineIsWhite
                )
            }

            // 4. TABLERO PROFESIONAL EDGE-TO-EDGE (ancho completo de pantalla, conserva última jugada y replay)
            ChessBoardView(
                board = displayBoard,
                palette = boardPalette,
                pieceSet = preferences.pieceSet,
                flipped = gameState.flipped,
                selectedSquare = if (replayState.isReviewing) null else gameState.selectedSquare,
                legalTargets = if (replayState.isReviewing) emptySet() else gameState.legalTargets,
                lastMove = displayLastMove,
                hintFromSquare = if (replayState.isReviewing) null else gameState.hintFromSquare,
                hintToSquare = if (replayState.isReviewing) null else gameState.hintToSquare,
                showCoordinates = preferences.showCoordinates,
                showLegalHints = preferences.showLegalMoveHints && !replayState.isReviewing,
                enabled = gameState.isUserTurn && !gameState.isGameOver && !replayState.isReviewing,
                edgeToEdge = true,
                pendingPromotionMoves = if (replayState.isReviewing) emptyList() else gameState.pendingPromotionMoves,
                onPromotionSelected = onPromotionSelected,
                onDismissPromotion = onDismissPromotion,
                onMoveDrag = onMoveDrag,
                onSquareClick = onSquareClick
            )

            if (gameState.moveHistorySan.isNotEmpty()) {
                val gameOpeningDb = com.chessvoice.app.core.personalities.rememberLichessOpenings()
                val detectedOpening = remember(gameOpeningDb, gameState.moveHistorySan) {
                    gameOpeningDb.detectBySan(gameState.moveHistorySan)
                }
                detectedOpening?.let { op ->
                    com.chessvoice.app.core.personalities.CompactOpeningBadgeChip(
                        match = op,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                }
                AnnotationReplayBar(
                    replayState = replayState,
                    onStart = { replayState = replayState.stepStart() },
                    onBack = { replayState = replayState.stepBack() },
                    onTogglePlay = { replayState = replayState.togglePlay() },
                    onForward = { replayState = replayState.stepForward() },
                    onEnd = { replayState = replayState.stepEnd() },
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }

            // 5. Franja inferior de jugador (reloj aislado para evitar recomposiciones del tablero)
            if (topIsMachine) {
                PlayerStripRow(
                    name = "Tú",
                    subtitle = if (gameState.userColor == ChessColor.WHITE) "Blancas" else "Negras",
                    profile = null,
                    isActiveTurn = userTurn,
                    statusLabel = if (userTurn) "Tu turno" else null,
                    clockStateFlow = if (gameState.timeControlEnabled) clockStateFlow else null,
                    clockIsWhite = !machineIsWhite
                )
            } else {
                val oppTier = gameState.difficultyTier
                PlayerStripRow(
                    name = oppTier.avatarName,
                    subtitle = oppTier.displayLabel,
                    profile = gameState.personality,
                    isActiveTurn = machineTurn,
                    statusLabel = if (gameState.engineThinking) "Pensando…" else null,
                    clockStateFlow = if (gameState.timeControlEnabled) clockStateFlow else null,
                    clockIsWhite = machineIsWhite
                )
            }

            // 6. Confirmación hablada/táctil pendiente o aclaración rápida de jugada ambigua
            gameState.pendingConfirmationPrompt?.let { prompt ->
                Surface(
                    color = ChessVoiceColors.AccentGoldSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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

            if (gameState.ambiguousCandidates.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (cand in gameState.ambiguousCandidates) {
                        OutlinedButton(
                            onClick = { onResolveAmbiguous(cand) },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("${cand.from.algebraic} → ${cand.to.algebraic}", fontSize = 12.sp)
                        }
                    }
                }
            }

            // 6b. Pista progresiva del Profesor (Niveles 1 -> 2 -> 3)
            if (gameState.hintLevel > 0 && gameState.hintMessage.isNotBlank()) {
                Surface(
                    color = ChessVoiceColors.AccentBlueSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lightbulb,
                            contentDescription = null,
                            tint = ChessVoiceColors.AccentGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            val stepTitle = when (gameState.hintLevel) {
                                1 -> "Profesor · Pista 1/3 (Idea)"
                                2 -> "Profesor · Pista 2/3 (Pieza y zona)"
                                else -> "Profesor · Pista 3/3 (Jugada exacta)"
                            }
                            Text(
                                text = stepTitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ChessVoiceColors.AccentGold
                            )
                            Text(
                                text = gameState.hintMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = ChessVoiceColors.TextPrimary
                            )
                        }
                        if (gameState.hintLevel < 3 && gameState.isUserTurn) {
                            OutlinedButton(
                                onClick = onHint,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Más (${gameState.hintLevel + 1}/3)", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // 7. Integración discreta y clara de voz (4 estados + micrófono + Manual/Continua)
            val detailBanner = when {
                voiceState.partialTranscript.isNotBlank() -> "«${voiceState.partialTranscript}»"
                gameState.feedbackBanner.isNotBlank() -> gameState.feedbackBanner
                else -> "Listo para voz o tablero"
            }
            Voice4StatePillRow(
                phase = voicePhase,
                detailText = detailBanner,
                modifier = Modifier.padding(horizontal = 10.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val micBg = when (voicePhase) {
                    VoiceDisplayPhase.PREPARING -> ChessVoiceColors.AccentGold
                    VoiceDisplayPhase.LISTENING -> ChessVoiceColors.AccentEmerald
                    VoiceDisplayPhase.THINKING -> ChessVoiceColors.AccentGold
                    VoiceDisplayPhase.SPEAKING -> ChessVoiceColors.AccentCyan
                    VoiceDisplayPhase.DISABLED -> ChessVoiceColors.AccentBlue
                }
                val micLabel = when (voicePhase) {
                    VoiceDisplayPhase.PREPARING -> "Preparando micrófono…"
                    VoiceDisplayPhase.LISTENING -> "Escuchando · Habla ahora"
                    VoiceDisplayPhase.THINKING -> "Pensando…"
                    VoiceDisplayPhase.SPEAKING -> "Hablando…"
                    VoiceDisplayPhase.DISABLED -> "Hablar jugada"
                }
                Button(
                    onClick = onMicClick,
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = micBg)
                ) {
                    Icon(
                        imageVector = if (voicePhase == VoiceDisplayPhase.LISTENING) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = "Micrófono",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = micLabel,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Selector compacto Manual / Continua
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(44.dp)
                        .clickable(onClick = onToggleContinuousVoice)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = if (isContinuous) "Continua" else "Manual",
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isContinuous) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "Modo voz",
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }

            if (gameState.isGameOver) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onAnalyzeGame,
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
                    ) {
                        Text("Analizar partida", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    Button(
                        onClick = { showNewGameDialog = true },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                    ) {
                        Text("Volver a empezar", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }

        // 8. Barra de herramientas inferior fina estilo Lichess Mobile
        Surface(
            color = ChessVoiceColors.NavBarBackground,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                GameToolbarAction(Icons.Default.Replay, "Repetir", onRepeatLastMove)
                GameToolbarAction(Icons.AutoMirrored.Filled.Undo, "Deshacer", onUndo)
                GameToolbarAction(Icons.Default.FlipCameraAndroid, "Girar", onFlipBoard)
                GameToolbarAction(Icons.Default.BookmarkBorder, "Guardar", onClick = { onSaveGame(null) })
                GameToolbarAction(Icons.Default.History, "PGN", onClick = { showHistoryDialog = true })
                val hintLabel = if (gameState.hintLevel in 1..3) "Pista ${gameState.hintLevel}/3" else "Pista"
                GameToolbarAction(Icons.Default.Lightbulb, hintLabel, onHint, tint = ChessVoiceColors.AccentGold)
            }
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

    if (showBoardThemeDialog) {
        BoardThemeQuickDialog(
            selectedThemeId = preferences.resolvedBoardTheme().id,
            onSelectTheme = onSelectBoardTheme,
            selectedPieceSet = preferences.pieceSet,
            onSelectPieceSet = onSelectPieceSet,
            onDismiss = { showBoardThemeDialog = false }
        )
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Notación PGN") },
            text = {
                Text(
                    text = pgnProvider().ifBlank { "Aún no hay jugadas en esta partida." },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) { Text("Cerrar") }
            }
        )
    }
}

@Composable
private fun PlayerStripRow(
    name: String,
    subtitle: String,
    profile: com.chessvoice.core.personalities.PersonalityProfile?,
    isActiveTurn: Boolean,
    statusLabel: String?,
    clockStateFlow: StateFlow<ClockUiState>?,
    clockIsWhite: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (profile != null) {
            val tier = DifficultyLevels30.closestForElo(profile.targetElo)
            DinosaurAvatar(tier = tier, size = 36.dp)
            Spacer(modifier = Modifier.width(8.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (isActiveTurn) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary.copy(alpha = 0.4f))
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
            if (!statusLabel.isNullOrBlank()) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActiveTurn) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentGold
                )
            }
        }
        if (clockStateFlow != null) {
            IsolatedClockBadge(
                clockStateFlow = clockStateFlow,
                isWhite = clockIsWhite,
                isActiveTurn = isActiveTurn
            )
        }
    }
}

@Composable
private fun IsolatedClockBadge(
    clockStateFlow: StateFlow<ClockUiState>,
    isWhite: Boolean,
    isActiveTurn: Boolean
) {
    val clockState by clockStateFlow.collectAsState()
    val clockMs = if (isWhite) clockState.whiteRemainingMs else clockState.blackRemainingMs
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
    com.chessvoice.app.ui.components.CompactLedClockChip(
        remainingMs = clockMs,
        isActive = isActiveTurn,
        digitHeight = 16.dp,
        horizontalPadding = 7.dp,
        verticalPadding = 3.dp,
        modifier = if (hasPace) Modifier.clickable { showPace = true } else Modifier
    )
}

@Composable
private fun GameToolbarAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = ChessVoiceColors.TextSecondary
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
        Text(label, fontSize = 10.sp, color = ChessVoiceColors.TextSecondary)
    }
}

private fun formatClockCompact(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}
