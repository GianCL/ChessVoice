package com.chessvoice.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.components.LocalBoardBackdropPalette
import com.chessvoice.app.ui.components.resolveHarmonizedChromeColors
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BuiltInTacticsPack
import com.chessvoice.core.engine.FilePuzzleStormStatsStore
import com.chessvoice.core.engine.PuzzleStormEngine
import com.chessvoice.core.engine.PuzzleStormState
import com.chessvoice.core.engine.StormMoveOutcome
import com.chessvoice.core.engine.StormPhase
import com.chessvoice.core.engine.StormPuzzle
import com.chessvoice.core.engine.StormStats
import kotlinx.coroutines.delay
import java.io.File

private fun buildOfflineStormPool(): List<StormPuzzle> =
    BuiltInTacticsPack.puzzles
        .filter { it.solutionUci.isNotEmpty() }
        .map { p ->
            StormPuzzle(
                id = p.id,
                fen = p.fen,
                movesUci = p.solutionUci,
                rating = p.rating,
                themes = p.theme,
                title = p.title,
                hasOpponentSetupMove = false
            )
        }
        .shuffled()

@Composable
fun PuzzleStormScreen(
    preferences: AppPreferences,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = preferences.toBoardPalette()
    val chrome = resolveHarmonizedChromeColors(
        baseSurface = ChessVoiceColors.Surface,
        baseBorder = ChessVoiceColors.Divider,
        baseNavBg = ChessVoiceColors.NavBarBackground,
        baseNavIndicator = ChessVoiceColors.NavIndicator,
        backdrop = LocalBoardBackdropPalette.current,
        isDark = ChessVoiceColors.current.isDark
    )

    val statsStore = remember(context) {
        FilePuzzleStormStatsStore(File(context.filesDir, "puzzle_storm_stats.json"))
    }
    var savedStats by remember { mutableStateOf(statsStore.load()) }
    var roundId by remember { mutableIntStateOf(1) }
    var persistedRoundId by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf(PuzzleStormEngine.startRound(buildOfflineStormPool())) }
    var selectedSquare by remember { mutableStateOf<Square?>(null) }
    var appPaused by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            appPaused = when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> true
                Lifecycle.Event.ON_RESUME -> false
                else -> appPaused
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.phase, appPaused, roundId) {
        if (state.phase != StormPhase.RUNNING || appPaused) return@LaunchedEffect
        while (state.phase == StormPhase.RUNNING && !appPaused) {
            delay(100L)
            state = PuzzleStormEngine.tick(state, 100L)
        }
    }

    LaunchedEffect(state.phase, roundId) {
        if (state.phase == StormPhase.FINISHED && persistedRoundId != roundId) {
            persistedRoundId = roundId
            val merged = PuzzleStormEngine.mergeStats(savedStats, state)
            savedStats = merged
            statsStore.save(merged)
        }
    }

    val flipped = remember(state.currentPuzzle?.id, roundId) {
        state.currentBoard.sideToMove == ChessColor.BLACK
    }

    val legalTargets = remember(state.currentBoard, selectedSquare) {
        val sq = selectedSquare ?: return@remember emptySet()
        state.currentBoard.legalMoves().filter { it.from == sq }.map { it.to }.toSet()
    }

    fun applyMoveAttempt(move: Move) {
        selectedSquare = null
        when (val outcome = PuzzleStormEngine.submitMove(state, move)) {
            is StormMoveOutcome.StepCorrect -> {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                state = outcome.state
            }
            is StormMoveOutcome.PuzzleSolved -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                state = outcome.state
            }
            is StormMoveOutcome.WrongMove -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                state = outcome.state
            }
            StormMoveOutcome.Ignored -> Unit
        }
    }

    fun restartRound() {
        selectedSquare = null
        roundId += 1
        state = PuzzleStormEngine.startRound(buildOfflineStormPool())
    }

    val timerUrgent = state.remainingMs < 20_000L && state.phase == StormPhase.RUNNING
    val timerColor by animateColorAsState(
        targetValue = if (timerUrgent) ChessVoiceColors.ErrorCoral else ChessVoiceColors.TextPrimary,
        animationSpec = tween(durationMillis = 180),
        label = "stormTimerColor"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Barra superior compacta: volver, título, nivel y cronómetro 03:00
        Surface(
            color = chrome.surface,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, chrome.border.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = ChessVoiceColors.TextPrimary
                        )
                    }
                    Column {
                        Text(
                            text = "Puzzle Storm",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Nivel ${state.currentTier.labelEs}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.AccentGold,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    color = if (timerUrgent) {
                        ChessVoiceColors.ErrorCoral.copy(alpha = 0.16f)
                    } else {
                        ChessVoiceColors.SurfaceElevated
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = null,
                            tint = timerColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = PuzzleStormEngine.formatTimerMs(state.remainingMs),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = timerColor
                        )
                    }
                }
            }
        }

        // Barra de progreso de tiempo
        LinearProgressIndicator(
            progress = { state.progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = if (timerUrgent) ChessVoiceColors.ErrorCoral else ChessVoiceColors.AccentGold,
            trackColor = chrome.surface
        )

        // Tira compacta de métricas: resueltos, racha, fallos y récord
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StormMetricPill(
                icon = Icons.Default.CheckCircle,
                label = "Resueltos",
                value = "${state.solvedCount}",
                tint = ChessVoiceColors.AccentEmerald,
                chromeSurface = chrome.surface,
                chromeBorder = chrome.border,
                modifier = Modifier.weight(1f)
            )
            StormMetricPill(
                icon = Icons.Default.LocalFireDepartment,
                label = "Racha",
                value = "x${state.currentCombo}",
                tint = ChessVoiceColors.AccentGold,
                chromeSurface = chrome.surface,
                chromeBorder = chrome.border,
                modifier = Modifier.weight(1f)
            )
            StormMetricPill(
                icon = Icons.Default.Close,
                label = "Fallos",
                value = "${state.failedCount}",
                tint = ChessVoiceColors.ErrorCoral,
                chromeSurface = chrome.surface,
                chromeBorder = chrome.border,
                modifier = Modifier.weight(1f)
            )
            StormMetricPill(
                icon = Icons.Default.Bolt,
                label = "Récord",
                value = "${maxOf(savedStats.bestScore, state.solvedCount)}",
                tint = ChessVoiceColors.AccentBlue,
                chromeSurface = chrome.surface,
                chromeBorder = chrome.border,
                modifier = Modifier.weight(1f)
            )
        }

        if (state.phase == StormPhase.FINISHED) {
            Spacer(modifier = Modifier.height(6.dp))
            StormSummaryCard(
                state = state,
                savedStats = savedStats,
                chromeSurface = chrome.surface,
                chromeBorder = chrome.border,
                onPlayAgain = { restartRound() },
                onBack = onBack
            )
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val puzzle = state.currentPuzzle
                if (puzzle != null) {
                    Surface(
                        color = chrome.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, chrome.border.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = puzzle.title.ifBlank { "Ejercicio táctico" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOfNotNull(
                                        puzzle.themes.takeIf { it.isNotBlank() },
                                        "~${puzzle.rating} Elo"
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (state.playerSide == ChessColor.WHITE) "Juegan Blancas" else "Juegan Negras",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ChessVoiceColors.AccentGold
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .aspectRatio(1f),
                    contentAlignment = Alignment.Center
                ) {
                    ChessBoardView(
                        board = state.currentBoard,
                        palette = palette,
                        pieceSet = preferences.pieceSet,
                        flipped = flipped,
                        selectedSquare = selectedSquare,
                        legalTargets = legalTargets,
                        lastMove = state.lastMove,
                        showCoordinates = preferences.showCoordinates,
                        showLegalHints = preferences.showLegalMoveHints,
                        enabled = state.phase == StormPhase.RUNNING,
                        onMoveDrag = { from, to ->
                            val match = state.currentBoard.legalMoves()
                                .filter { it.from == from && it.to == to }
                                .let { list -> list.firstOrNull { it.promotion?.name == "QUEEN" } ?: list.firstOrNull() }
                            if (match != null) {
                                applyMoveAttempt(match)
                            }
                        },
                        onSquareClick = { tapped ->
                            val (nextSel, move) = PuzzleStormEngine.resolveOneTap(
                                board = state.currentBoard,
                                selectedSquare = selectedSquare,
                                tappedSquare = tapped
                            )
                            if (move != null) {
                                applyMoveAttempt(move)
                            } else {
                                selectedSquare = nextSel
                            }
                        }
                    )
                }

                // Tira de feedback (+3s/+5s/+7s/+10s o -10s)
                if (state.feedbackText.isNotBlank()) {
                    val fbColor = when {
                        state.feedbackIsError -> ChessVoiceColors.ErrorCoral
                        state.feedbackDeltaSeconds > 0 -> ChessVoiceColors.AccentEmerald
                        else -> ChessVoiceColors.AccentGold
                    }
                    Surface(
                        color = fbColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, fbColor.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = state.feedbackText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = fbColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    Text(
                        text = "Toca una pieza (One-Tap) o arrastra · Error: -10 s",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChessVoiceColors.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun StormMetricPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    tint: Color,
    chromeSurface: Color,
    chromeBorder: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = chromeSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.border(1.dp, chromeBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = value,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = ChessVoiceColors.TextPrimary
                )
            }
            Text(
                text = label,
                fontSize = 10.sp,
                color = ChessVoiceColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StormSummaryCard(
    state: PuzzleStormState,
    savedStats: StormStats,
    chromeSurface: Color,
    chromeBorder: Color,
    onPlayAgain: () -> Unit,
    onBack: () -> Unit
) {
    Surface(
        color = chromeSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, chromeBorder.copy(alpha = 0.8f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.LocalFireDepartment,
                contentDescription = null,
                tint = ChessVoiceColors.AccentGold,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = "¡Tiempo finalizado!",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.TextPrimary
            )
            Text(
                text = "${state.solvedCount} resueltos",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 30.sp,
                color = ChessVoiceColors.AccentEmerald
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                SummaryStatCell("Mejor puntaje", "${savedStats.bestScore}", ChessVoiceColors.AccentGold)
                SummaryStatCell("Mejor racha", "x${savedStats.bestStreak}", ChessVoiceColors.AccentBlue)
                SummaryStatCell("Total resuelto", "${savedStats.totalSolved}", ChessVoiceColors.AccentEmerald)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Volver")
                }
                Button(
                    onClick = onPlayAgain,
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Jugar de nuevo")
                }
            }
        }
    }
}

@Composable
private fun SummaryStatCell(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ChessVoiceColors.TextSecondary
        )
    }
}
