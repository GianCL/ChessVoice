package com.chessvoice.app.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BlindfoldIllegalLossPolicy
import com.chessvoice.core.data.BlindfoldLeaderboard
import com.chessvoice.core.data.BlindfoldOutcome
import com.chessvoice.core.data.BlindfoldSessionState
import com.chessvoice.core.data.BlindfoldTapPolicy
import com.chessvoice.core.data.BlindfoldTapResolution
import com.chessvoice.core.data.BlindfoldVisibilityMode
import com.chessvoice.core.data.FileBlindfoldLeaderboardStore
import com.chessvoice.core.voice.ChessMoveSpeechFormatter
import com.chessvoice.core.voice.VoiceInputMode
import com.chessvoice.core.voice.VoiceRuntimeDiagnostics
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Modalidad independiente de entrenamiento A CIEGAS (AUT-CHESSVOICE-12 Sección 6):
 * - NUNCA muestra el tablero durante el entrenamiento a ciegas.
 * - Prioriza confirmación hablada dual, control total por voz y comandos naturales.
 * - Muestra métricas separadas de errores de ajedrez (jugadas ilegales) vs. errores de reconocimiento.
 */
@Composable
fun BlindfoldGameScreen(
    gameState: GameUiState,
    clockStateFlow: StateFlow<ClockUiState>,
    voiceState: VoiceBridgeState,
    preferences: AppPreferences,
    onBack: () -> Unit,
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
    onConfirmPending: () -> Unit,
    onCancelPending: () -> Unit,
    onResolveAmbiguous: (Move) -> Unit,
    onBlindfoldBoardMove: (Square, Square) -> Unit = { _, _ -> }
) {
    var showNewGameDialog by remember { mutableStateOf(false) }
    var showLeaderboardDialog by remember { mutableStateOf(false) }
    var showFirstIllegalDialog by remember { mutableStateOf(false) }
    var includeAssistedInRanking by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val leaderboardStore = remember(context) {
        FileBlindfoldLeaderboardStore(File(context.filesDir, "blindfold_leaderboard_v1.json"))
    }
    var leaderboard by remember { mutableStateOf(leaderboardStore.load()) }
    var blindSession by remember { mutableStateOf(BlindfoldSessionState()) }
    var blindSelectedSquare by remember { mutableStateOf<Square?>(null) }
    var blindTapError by remember { mutableStateOf("") }
    var lastObservedMoveCount by remember { mutableIntStateOf(gameState.moveHistorySan.size) }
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
    var lastObservedIllegals by remember { mutableIntStateOf(gameState.sessionChessErrors) }

    // Sincroniza jugadas legales (vibración fuerte) e ilegales (alerta doble pulso + límite 3/5)
    LaunchedEffect(gameState.moveHistorySan.size, gameState.sessionChessErrors, gameState.isGameOver) {
        if (gameState.moveHistorySan.size > lastObservedMoveCount) {
            lastObservedMoveCount = gameState.moveHistorySan.size
            triggerBlindfoldHaptic(context, illegal = false)
            blindSession = blindSession.onLegalMoveConfirmed(gameState.moveHistorySan.size)
        }
        if (gameState.sessionChessErrors > lastObservedIllegals) {
            lastObservedIllegals = gameState.sessionChessErrors
            triggerBlindfoldHaptic(context, illegal = true)
            val eval = BlindfoldIllegalLossPolicy.evaluate(blindSession.illegalMovesCount, blindSession.maxIllegalMoves)
            blindTapError = eval.messageEs
            blindSession = blindSession.onIllegalMove(eval.messageEs, plyAtOccurrence = gameState.moveHistorySan.size)
        }
        if (gameState.isGameOver && !blindSession.finished) {
            val st = gameState.status
            val outcome = when {
                gameState.timeoutWinner == gameState.userColor -> BlindfoldOutcome.WIN
                gameState.timeoutWinner != null -> BlindfoldOutcome.LOSS
                st is com.chessvoice.core.chess.GameStatus.Checkmate && st.winner == gameState.userColor -> BlindfoldOutcome.WIN
                st is com.chessvoice.core.chess.GameStatus.Checkmate -> BlindfoldOutcome.LOSS
                st is com.chessvoice.core.chess.GameStatus.Stalemate ||
                    st is com.chessvoice.core.chess.GameStatus.DrawFiftyMoveRule ||
                    st is com.chessvoice.core.chess.GameStatus.DrawThreefoldRepetition ||
                    st is com.chessvoice.core.chess.GameStatus.DrawInsufficientMaterial -> BlindfoldOutcome.DRAW
                gameState.feedbackBanner.contains("abandon", ignoreCase = true) -> BlindfoldOutcome.RESIGNED
                else -> BlindfoldOutcome.LOSS
            }
            blindSession = blindSession.finish(outcome)
        }
        if (blindSession.finished && !blindSession.savedToLeaderboard) {
            val rec = blindSession.toRecord()
            leaderboard = leaderboard.addRecord(rec)
            leaderboardStore.save(leaderboard)
            blindSession = blindSession.markSaved()
        }
    }

    if (showLeaderboardDialog) {
        val entries = leaderboard.topEntries(
            timeControlLabel = blindSession.timeControlLabel,
            includeAssisted = includeAssistedInRanking
        )
        val curStreak = leaderboard.currentCleanStreak(blindSession.timeControlLabel)
        val bestStreak = leaderboard.bestCleanStreak(blindSession.timeControlLabel)
        val badgeLabel = leaderboard.cleanBadgeLabel(blindSession.timeControlLabel)
        AlertDialog(
            onDismissRequest = { showLeaderboardDialog = false },
            containerColor = ChessVoiceColors.Surface,
            title = {
                Text("Mejores a ciegas · ${blindSession.timeControlLabel}", fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = if (curStreak > 0) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${badgeLabel ?: "Sin racha limpia aún"} · Mejor racha: $bestStreak",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (curStreak > 0) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (includeAssistedInRanking) "Incluye asistidas" else "Solo puntuadas (sin vista)",
                            fontSize = 11.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                        TextButton(onClick = { includeAssistedInRanking = !includeAssistedInRanking }) {
                            Text(if (includeAssistedInRanking) "Ocultar asistidas" else "Ver asistidas", fontSize = 11.sp)
                        }
                    }
                    if (entries.isEmpty()) {
                        Text("Aún no hay partidas registradas en este control.", fontSize = 12.sp, color = ChessVoiceColors.TextSecondary)
                    } else {
                        entries.forEachIndexed { idx, r ->
                            Surface(color = ChessVoiceColors.SurfaceElevated, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${idx + 1} ${r.outcome.labelEs} · ${r.movesPlayed} jug · ${r.illegalMovesCount}/${r.maxIllegalMoves} il.",
                                        fontSize = 11.5.sp,
                                        color = ChessVoiceColors.TextPrimary
                                    )
                                    Text(
                                        text = r.displayTagEs,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (r.assistedRun) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLeaderboardDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (showFirstIllegalDialog) {
        val firstErr = blindSession.firstIllegalEvent
        if (firstErr != null) {
            val (replayBoard, replayLastMove) = remember(gameState.moveHistorySan, firstErr.ply) {
                SanReplayHelper.boardAndLastMoveAt(gameState.moveHistorySan, firstErr.ply)
            }
            AlertDialog(
                onDismissRequest = { showFirstIllegalDialog = false },
                containerColor = ChessVoiceColors.Surface,
                title = {
                    Text("1.ª ilegalidad · Jugada ${firstErr.moveNumber}", fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextPrimary)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Motivo: ${firstErr.reasonLabel} (tras ${firstErr.ply} semijugadas)",
                            fontSize = 12.sp,
                            color = ChessVoiceColors.ErrorCoral
                        )
                        ChessBoardView(
                            board = replayBoard,
                            palette = preferences.toBoardPalette(),
                            pieceSet = preferences.pieceSet,
                            flipped = gameState.flipped,
                            selectedSquare = null,
                            legalTargets = emptySet(),
                            lastMove = replayLastMove,
                            showCoordinates = preferences.showCoordinates,
                            showLegalHints = false,
                            enabled = false,
                            edgeToEdge = false,
                            onSquareClick = {}
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showFirstIllegalDialog = false }) { Text("Cerrar") }
                }
            )
        }
    }

    val phase = resolveVoiceDisplayPhase(
        pipelineState = voiceState.pipelineState,
        engineThinking = gameState.engineThinking
    )
    val isContinuous = voiceState.inputMode == VoiceInputMode.AUTO_ON_USER_TURN
    val moveNumber = (gameState.moveHistorySan.size / 2) + 1
    KeepScreenOnEffect()
    val phaseAccent = when {
        gameState.isGamePaused -> ChessVoiceColors.AccentGold
        phase == VoiceDisplayPhase.PREPARING -> ChessVoiceColors.AccentGold
        phase == VoiceDisplayPhase.LISTENING -> ChessVoiceColors.AccentEmerald
        phase == VoiceDisplayPhase.THINKING -> ChessVoiceColors.AccentGold
        phase == VoiceDisplayPhase.SPEAKING -> ChessVoiceColors.AccentCyan
        else -> ChessVoiceColors.AccentBlue
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        // Cabecera limpia sin tablero
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Icon(
                imageVector = Icons.Default.VisibilityOff,
                contentDescription = null,
                tint = ChessVoiceColors.AccentGold,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Partida a ciegas",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChessVoiceColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                val oppTier = gameState.difficultyTier
                Text(
                    text = "Contra ${oppTier.avatarName} · Jugada $moveNumber · Sin tablero",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (gameState.timeControlEnabled) {
                IsolatedBlindfoldClockBadge(
                    clockStateFlow = clockStateFlow,
                    userColor = gameState.userColor
                )
            }
            IconButton(onClick = { showLeaderboardDialog = true }) {
                Icon(Icons.Default.EmojiEvents, contentDescription = "Mejores partidas", tint = ChessVoiceColors.AccentGold)
            }
            IconButton(onClick = { showNewGameDialog = true }) {
                Icon(Icons.Default.Refresh, contentDescription = "Volver a empezar", tint = ChessVoiceColors.AccentEmerald)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Tarjeta de rival y última comunicación hablada (cero tablero visual)
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OpponentPortrait(
                        profile = gameState.personality,
                        size = 64.dp,
                        circular = true,
                        highlighted = true
                    )
                    val oppTier = gameState.difficultyTier
                    Text(
                        text = "${oppTier.avatarName} · ${oppTier.displayLabel}",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChessVoiceColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = gameState.lastMachineMoveAnnouncement.ifBlank {
                            if (gameState.moveHistorySan.isEmpty()) {
                                "Entrenamiento mental sin tablero. Dicta tu primera jugada en voz alta."
                            } else {
                                gameState.lastSpokenAnnouncement
                            }
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = ChessVoiceColors.AccentEmerald,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold
                    )
                    if (gameState.feedbackBanner.isNotBlank()) {
                        Text(
                            text = gameState.feedbackBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (gameState.isFeedbackError) ChessVoiceColors.ErrorCoral else ChessVoiceColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (voiceState.partialTranscript.isNotBlank()) {
                        Text(
                            text = "Escuchando: «${voiceState.partialTranscript}»",
                            style = MaterialTheme.typography.labelMedium,
                            color = ChessVoiceColors.AccentCyan
                        )
                    }
                }
            }

            // Confirmación pendiente (confusión fonética, ambigüedad o abandono)
            if (gameState.pendingConfirmationPrompt != null) {
                Surface(
                    color = ChessVoiceColors.AccentBlueSoft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.AccentBlue, RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = gameState.pendingConfirmationPrompt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ChessVoiceColors.TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                        if (gameState.ambiguousCandidates.size >= 2) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (cand in gameState.ambiguousCandidates.take(2)) {
                                    Button(
                                        onClick = { onResolveAmbiguous(cand) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            ChessMoveSpeechFormatter.formatDisambiguationChipLabel(gameState.board, cand),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onConfirmPending,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Confirmar (Sí)", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onCancelPending,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Corregir (No)", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Botón ergonómico de micrófono central
            Box(
                modifier = Modifier
                    .size(108.dp)
                    .clip(CircleShape)
                    .background(phaseAccent.copy(alpha = 0.16f))
                    .border(2.5.dp, phaseAccent, CircleShape)
                    .clickable(onClick = onMicClick),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (phase == VoiceDisplayPhase.DISABLED || gameState.isGamePaused) {
                            Icons.Default.MicOff
                        } else {
                            Icons.Default.Mic
                        },
                        contentDescription = "Micrófono",
                        tint = phaseAccent,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = when {
                            gameState.isGamePaused -> "En pausa"
                            phase == VoiceDisplayPhase.PREPARING -> "Preparando…"
                            phase == VoiceDisplayPhase.LISTENING -> "Escuchando"
                            phase == VoiceDisplayPhase.THINKING -> "Pensando"
                            phase == VoiceDisplayPhase.SPEAKING -> "Hablando"
                            else -> "Hablar"
                        },
                        color = phaseAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Contadores separados: Ilegales X/max, Errores de voz y Racha limpia / Modo (AUT-23)
            val cleanBadge = leaderboard.cleanBadgeLabel(blindSession.timeControlLabel)
            val curCleanStreak = leaderboard.currentCleanStreak(blindSession.timeControlLabel)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BlindfoldStatPill(
                    label = "Ilegales",
                    value = "${blindSession.illegalMovesCount}/${blindSession.maxIllegalMoves}",
                    accent = if (blindSession.illegalMovesCount >= blindSession.maxIllegalMoves) ChessVoiceColors.ErrorCoral else ChessVoiceColors.AccentGold,
                    modifier = Modifier.weight(1f)
                )
                BlindfoldStatPill(
                    label = "Errores de voz",
                    value = gameState.sessionRecognitionErrors.toString(),
                    accent = ChessVoiceColors.AccentCyan,
                    modifier = Modifier.weight(1f)
                )
                BlindfoldStatPill(
                    label = if (blindSession.assistedRun) "Modo" else (cleanBadge ?: "Racha limpia"),
                    value = if (blindSession.assistedRun) "Asistida" else curCleanStreak.toString(),
                    accent = if (blindSession.assistedRun) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            // Controles compactos: tiempos recomendados (incluye 1+0 y 2+1) y límite de ilegales (2 por defecto / 3 / 5)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BlindfoldSessionState.RECOMMENDED_TIME_CONTROLS.forEach { tc ->
                        val sel = blindSession.timeControlLabel == tc
                        Surface(
                            color = if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { blindSession = blindSession.selectTimeControl(tc) }
                        ) {
                            Text(
                                text = tc,
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) Color.White else ChessVoiceColors.TextSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Límite ilegales",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ChessVoiceColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    listOf(2, 3, 5).forEach { limit ->
                        val sel = blindSession.maxIllegalMoves == limit
                        Surface(
                            color = if (sel) ChessVoiceColors.AccentGold else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { blindSession = blindSession.selectMaxIllegalMoves(limit) }
                        ) {
                            Text(
                                text = "Máx $limit",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Color(0xFF1A1E20) else ChessVoiceColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Selector de visibilidad: HIDDEN / PEEK_LIMITED / EVERY_N_MOVES
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BlindfoldVisibilityMode.entries.forEach { mode ->
                    val sel = blindSession.visibilityMode == mode
                    Surface(
                        color = if (sel) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.Surface,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                            .clickable {
                                blindSession = blindSession.selectVisibilityMode(mode)
                                if (gameState.showPositionOverlay && !blindSession.boardCurrentlyVisible) {
                                    onToggleShowPosition()
                                }
                            }
                    ) {
                        Text(
                            text = mode.labelEs,
                            fontSize = 10.5.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Resumen final si alcanzó maxIllegalMoves o finalizó la partida
            if (blindSession.finished) {
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.ErrorCoral.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Resumen: ${blindSession.outcome.labelEs}",
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Text(
                            text = "Jugadas: ${blindSession.movesPlayed} · Ilegales: ${blindSession.illegalMovesCount}/${blindSession.maxIllegalMoves} · ${if (blindSession.assistedRun) "Asistida (fuera del Top)" else "Puntuada"}",
                            fontSize = 12.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                        if (blindSession.illegalMoveHistory.isNotEmpty()) {
                            Text(
                                text = "Historial ilegales: ${blindSession.illegalMoveHistory.joinToString(" · ")}",
                                fontSize = 11.sp,
                                color = ChessVoiceColors.ErrorCoral
                            )
                        }
                        if (blindSession.isCleanCompletedRun) {
                            Surface(
                                color = ChessVoiceColors.AccentEmeraldSoft,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "🏅 Partida limpia: 0 ilegales y sin ayudas.",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.AccentEmerald,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        blindSession.firstIllegalEvent?.let { firstErr ->
                            OutlinedButton(
                                onClick = { showFirstIllegalDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ir a 1.ª ilegal (Jug. ${firstErr.moveNumber})", fontSize = 11.5.sp, color = ChessVoiceColors.AccentGold)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { showLeaderboardDialog = true }, modifier = Modifier.weight(1f)) {
                                Text("Ranking", fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    blindSession = blindSession.reset()
                                    blindSelectedSquare = null
                                    blindTapError = ""
                                    lastObservedMoveCount = 0
                                    lastObservedIllegals = 0
                                    onRestartSameConfig()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Reintentar", color = ChessVoiceColors.OnEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Consulta controlada «Ver posición» / «Ocultar posición» según visibilidad elegida
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val peekStatusLabel = when (blindSession.visibilityMode) {
                        BlindfoldVisibilityMode.HIDDEN -> "Bloqueado (Puntuada)"
                        BlindfoldVisibilityMode.PEEK_LIMITED -> "Cupo: ${blindSession.peeksRemaining}/${blindSession.maxPeeks}"
                        BlindfoldVisibilityMode.EVERY_N_MOVES -> "Práctica (Asistida)"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = blindSession.boardCurrentlyVisible || blindSession.canPeekNow()) {
                                blindSession = blindSession.requestPeek(isScoredRun = true)
                                if (blindSession.boardCurrentlyVisible != gameState.showPositionOverlay) {
                                    onToggleShowPosition()
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (blindSession.boardCurrentlyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            tint = if (blindSession.canPeekNow() || blindSession.boardCurrentlyVisible) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (blindSession.boardCurrentlyVisible) "Ocultar posición" else "Ver posición",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ChessVoiceColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = peekStatusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                    val revealPiecesNow = blindSession.boardCurrentlyVisible ||
                        gameState.isGameOver ||
                        replayState.isReviewing ||
                        blindSession.finished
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
                        selectedSquare = if (revealPiecesNow || replayState.isReviewing) null else blindSelectedSquare,
                        legalTargets = emptySet(),
                        lastMove = displayLastMove,
                        showCoordinates = preferences.showCoordinates,
                        showLegalHints = false,
                        hidePieces = !revealPiecesNow,
                        enabled = !gameState.isGameOver && !replayState.isReviewing && !blindSession.finished && gameState.isUserTurn,
                        edgeToEdge = false,
                        onSquareClick = { tapped ->
                            if (gameState.isGameOver || replayState.isReviewing || blindSession.finished || !gameState.isUserTurn) return@ChessBoardView
                            when (val res = BlindfoldTapPolicy.handleTap(gameState.board, blindSelectedSquare, tapped, allowOneTapWhenNonStrict = false)) {
                                is BlindfoldTapResolution.Selected -> {
                                    blindSelectedSquare = res.square
                                    blindTapError = ""
                                }
                                BlindfoldTapResolution.Deselected -> {
                                    blindSelectedSquare = null
                                    blindTapError = ""
                                }
                                is BlindfoldTapResolution.LegalMove -> {
                                    blindSelectedSquare = null
                                    blindTapError = ""
                                    onBlindfoldBoardMove(res.move.from, res.move.to)
                                }
                                is BlindfoldTapResolution.PromotionRequired -> {
                                    blindSelectedSquare = null
                                    blindTapError = ""
                                    onBlindfoldBoardMove(res.moves.first().from, res.moves.first().to)
                                }
                                is BlindfoldTapResolution.IllegalAttempt -> {
                                    blindSelectedSquare = null
                                    val eval = BlindfoldIllegalLossPolicy.evaluate(blindSession.illegalMovesCount, blindSession.maxIllegalMoves)
                                    blindTapError = "${res.reasonEs} · ${eval.messageEs}"
                                    triggerBlindfoldHaptic(context, illegal = true)
                                    blindSession = blindSession.onIllegalMove(eval.messageEs, plyAtOccurrence = gameState.moveHistorySan.size)
                                }
                            }
                        },
                        modifier = Modifier.padding(8.dp)
                    )
                    if (blindTapError.isNotBlank() && !blindSession.finished && !gameState.isGameOver) {
                        Text(
                            text = blindTapError,
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.ErrorCoral,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    } else if (!revealPiecesNow && !gameState.isGameOver && !blindSession.finished) {
                        Text(
                            text = "Tablero invisible activo · Toca origen → destino o dicta tu jugada",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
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

            // Acciones rápidas de voz (adaptadas a pantallas pequeñas)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val compactPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                OutlinedButton(
                    onClick = onRepeatLastMove,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Repetir", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onUndo,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Retrocede", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onPauseOrResume,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Icon(
                        if (gameState.isGamePaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(if (gameState.isGamePaused) "Seguir" else "Pausa", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val compactPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                OutlinedButton(
                    onClick = onToggleContinuousVoice,
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Text(if (isContinuous) "Continua: SÍ" else "Modo manual", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onHint,
                    modifier = Modifier.weight(0.8f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Pista", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { showNewGameDialog = true },
                    modifier = Modifier.weight(1.3f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Volver a empezar", fontSize = 10.sp, maxLines = 1, softWrap = false)
                }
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

            Text(
                text = "Comandos: «Retrocede», «Atrás», «Repite la jugada», «Ver posición», «Ocultar posición», «Pausa», «Continúa», «Nueva partida», «Abandonar partida».",
                style = MaterialTheme.typography.labelSmall,
                color = ChessVoiceColors.TextSecondary,
                textAlign = TextAlign.Center
            )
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

private fun triggerBlindfoldHaptic(context: Context, illegal: Boolean) {
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            if (illegal) {
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 60L, 50L, 90L), -1))
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(70L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}

@Composable
private fun BlindfoldStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Text(
                text = label,
                color = ChessVoiceColors.TextSecondary,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun IsolatedBlindfoldClockBadge(
    clockStateFlow: StateFlow<ClockUiState>,
    userColor: com.chessvoice.core.chess.Color
) {
    val clockState by clockStateFlow.collectAsState()
    val myMs = if (userColor == com.chessvoice.core.chess.Color.WHITE) {
        clockState.whiteRemainingMs
    } else {
        clockState.blackRemainingMs
    }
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
        remainingMs = myMs,
        isActive = false,
        digitHeight = 14.dp,
        horizontalPadding = 6.dp,
        verticalPadding = 3.dp,
        modifier = if (hasPace) Modifier.clickable { showPace = true } else Modifier
    )
}
