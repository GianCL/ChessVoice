package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.DinoTacticsUiState
import com.chessvoice.app.ui.components.AnimatedListCard
import com.chessvoice.app.ui.components.BoardThemeQuickDialog
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.DinoLeaderboardEntry
import com.chessvoice.core.data.DinoLeaderboardGuards
import com.chessvoice.core.data.DinoRankingScope
import com.chessvoice.core.data.DinoTacticsMode
import com.chessvoice.core.data.DinoTacticsProgressState
import com.chessvoice.core.data.DinoTaskIndexEntry
import com.chessvoice.core.data.PieceSetId

@Composable
fun DinoTacticsScreen(
    state: DinoTacticsUiState,
    progress: DinoTacticsProgressState,
    preferences: AppPreferences,
    isGoogleSignedIn: Boolean = true,
    onBack: () -> Unit,
    onSelectMode: (DinoTacticsMode) -> Unit,
    onOpenProfileEditor: () -> Unit,
    onStartTask: (DinoTaskIndexEntry) -> Unit,
    onExitTaskToList: () -> Unit,
    onOpenLeaderboard: (DinoTaskIndexEntry) -> Unit,
    onSelectLeaderboardScope: (DinoRankingScope) -> Unit,
    onRefreshLeaderboard: () -> Unit,
    onCloseLeaderboard: () -> Unit,
    onSquareClick: (Square) -> Unit,
    onMoveDrag: (Square, Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onHintClick: () -> Unit,
    onSpeakClick: () -> Unit,
    onRestartTask: () -> Unit,
    onSelectBoardTheme: (String) -> Unit = {},
    onSelectPieceSet: (PieceSetId) -> Unit = {},
    onTimerPausedChanged: (Boolean) -> Unit = {},
    isSyncAuthExpired: Boolean = false
) {
    val activeTask = state.activeTask
    val leaderboardTask = state.leaderboardTask
    // AUT-72: preservar filtro y scroll al volver de un ejercicio o del ranking (sin recomponer 167 tarjetas)
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    val browserListState = rememberLazyListState()

    when {
        leaderboardTask != null -> DinoLeaderboardView(
            task = leaderboardTask,
            state = state,
            progress = progress,
            isGoogleSignedIn = isGoogleSignedIn,
            onOpenProfileEditor = onOpenProfileEditor,
            onSelectScope = onSelectLeaderboardScope,
            onBack = onCloseLeaderboard,
            onRefresh = onRefreshLeaderboard
        )
        activeTask != null && state.session != null -> DinoActiveTaskView(
            task = activeTask,
            state = state,
            preferences = preferences,
            isGoogleSignedIn = isGoogleSignedIn,
            onBack = onExitTaskToList,
            onSquareClick = onSquareClick,
            onMoveDrag = onMoveDrag,
            onPromotionSelected = onPromotionSelected,
            onDismissPromotion = onDismissPromotion,
            onHintClick = onHintClick,
            onSpeakClick = onSpeakClick,
            onRestartTask = onRestartTask,
            onNextTask = { next -> onStartTask(next) },
            onOpenLeaderboard = { onOpenLeaderboard(activeTask) },
            onSelectBoardTheme = onSelectBoardTheme,
            onSelectPieceSet = onSelectPieceSet,
            onTimerPausedChanged = onTimerPausedChanged
        )
        else -> DinoTaskBrowserView(
            state = state,
            progress = progress,
            isGoogleSignedIn = isGoogleSignedIn,
            selectedCategory = selectedCategory,
            onSelectCategory = { selectedCategory = it },
            listState = browserListState,
            onBack = onBack,
            onSelectMode = onSelectMode,
            onOpenProfileEditor = onOpenProfileEditor,
            onStartTask = onStartTask,
            onOpenLeaderboard = onOpenLeaderboard,
            isSyncAuthExpired = isSyncAuthExpired
        )
    }
}

@Composable
private fun DinoTaskBrowserView(
    state: DinoTacticsUiState,
    progress: DinoTacticsProgressState,
    isGoogleSignedIn: Boolean = true,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    listState: LazyListState,
    onBack: () -> Unit,
    onSelectMode: (DinoTacticsMode) -> Unit,
    onOpenProfileEditor: () -> Unit,
    onStartTask: (DinoTaskIndexEntry) -> Unit,
    onOpenLeaderboard: (DinoTaskIndexEntry) -> Unit,
    isSyncAuthExpired: Boolean = false
) {
    val categoriesWithCounts = remember(state.tasks) {
        state.tasks.groupingBy { it.category }.eachCount().entries
            .sortedBy { it.key }
            .map { it.key to it.value }
    }
    val orderedByCategory = remember(state.tasks) {
        state.tasks.groupBy { it.category }
    }
    val unlockedByTaskId = remember(orderedByCategory, progress.bestByTask) {
        val map = HashMap<String, Boolean>(state.tasks.size)
        for ((_, list) in orderedByCategory) {
            for (t in list) {
                map[t.id] = com.chessvoice.core.data.ProgressionUnlockPolicy.isDinoTaskUnlocked(
                    categoryTasksInOrder = list,
                    taskId = t.id,
                    bestByTask = progress.bestByTask
                )
            }
        }
        map
    }
    val filtered = remember(state.tasks, selectedCategory, progress.taskUsageCounts, progress.taskLastPlayedMs) {
        val base = if (selectedCategory == null) state.tasks else state.tasks.filter { it.category == selectedCategory }
        com.chessvoice.core.data.DinoTaskNavigationPolicy.sortTasksBySmartUsage(base, progress)
    }
    val completedTasks = remember(state.tasks, progress.bestByTask) {
        state.tasks.count { t ->
            resolveDinoTaskVisualStatus(progress.bestByTask[t.id], t.exerciseCount) == DinoTaskVisualStatus.COMPLETED
        }
    }
    val totalStars = remember(state.tasks, progress.bestByTask) {
        computeTotalDinoStars(state.tasks, progress.bestByTask)
    }
    val continueEntry = remember(state.tasks, progress.bestByTask, progress.lastTaskId) {
        resolveContinueDinoTask(state.tasks, progress.bestByTask, progress.lastTaskId)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onBack), modifier = Modifier.size(42.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.AccentBlue)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Dino Tácticas", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = ChessVoiceColors.TextPrimary)
                Text(
                    "${state.tasks.size} misiones · $completedTasks completadas",
                    style = MaterialTheme.typography.labelMedium,
                    color = ChessVoiceColors.AccentBlue
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "hero_banner", contentType = "hero") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isSyncAuthExpired) {
                        com.chessvoice.app.ui.components.AuthExpiredSyncBanner(
                            onRevalidate = onOpenProfileEditor
                        )
                    }
                    DinoHeroMissionBanner(
                    selectedMode = state.selectedMode,
                    progress = progress,
                    continueEntry = continueEntry,
                    completedTasks = completedTasks,
                    totalTasks = state.tasks.size,
                    totalStars = totalStars,
                    isGoogleSignedIn = isGoogleSignedIn,
                    onContinueClick = {
                        val target = continueEntry?.first ?: filtered.firstOrNull() ?: state.tasks.firstOrNull()
                        if (target != null) onStartTask(target)
                    },
                    onOpenProfileEditor = onOpenProfileEditor
                )
                }
            }

            item(key = "mode_bar", contentType = "mode_bar") {
                DinoModeAndRulesBar(
                    selectedMode = state.selectedMode,
                    onSelectMode = onSelectMode
                )
            }

            item(key = "category_strip", contentType = "category_strip") {
                DinoCategoryFilterStrip(
                    categories = categoriesWithCounts,
                    totalTasks = state.tasks.size,
                    selectedCategory = selectedCategory,
                    onSelectCategory = onSelectCategory
                )
            }

            itemsIndexed(
                items = filtered,
                key = { _, task -> task.id },
                contentType = { _, _ -> "dino_task" }
            ) { idx, task ->
                val best = progress.bestByTask[task.id]
                val isTaskLocked = unlockedByTaskId[task.id] == false
                DinoPremiumTaskCard(
                    index = idx,
                    task = task,
                    best = best,
                    formattedBestTime = best?.let { formatDinoTime(it.elapsedMs) }.orEmpty(),
                    onStartTask = { if (!isTaskLocked) onStartTask(task) },
                    onOpenLeaderboard = { onOpenLeaderboard(task) },
                    isHighlighted = !isTaskLocked && continueEntry?.first?.id == task.id,
                    isLocked = isTaskLocked
                )
            }
        }
    }
}

@Composable
private fun DinoActiveTaskView(
    task: DinoTaskIndexEntry,
    state: DinoTacticsUiState,
    preferences: AppPreferences,
    isGoogleSignedIn: Boolean = true,
    onBack: () -> Unit,
    onSquareClick: (Square) -> Unit,
    onMoveDrag: (Square, Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onHintClick: () -> Unit,
    onSpeakClick: () -> Unit,
    onRestartTask: () -> Unit,
    onNextTask: (DinoTaskIndexEntry) -> Unit = {},
    onOpenLeaderboard: () -> Unit,
    onSelectBoardTheme: (String) -> Unit = {},
    onSelectPieceSet: (PieceSetId) -> Unit = {},
    onTimerPausedChanged: (Boolean) -> Unit = {},
    isSyncAuthExpired: Boolean = false
) {
    val session = state.session ?: return
    val isComp = session.mode == DinoTacticsMode.COMPETITIVE
    val boardPalette = remember(preferences.selectedBoardThemeId, preferences.boardTheme) { preferences.toBoardPalette() }
    var showRestartDialog by remember { mutableStateOf(false) }
    var showBoardThemeDialog by remember { mutableStateOf(false) }
    var prevCompletedCount by remember(task.id) { mutableIntStateOf(session.completedCount) }
    var prevExerciseIndex by remember(task.id) { mutableIntStateOf(session.currentIndex) }
    var prevLivesLeft by remember(task.id) { mutableIntStateOf(session.livesLeft) }
    var prevFeedback by remember(task.id) { mutableStateOf(session.lastFeedbackEs) }
    var solvedFlashKey by remember(task.id) { mutableIntStateOf(0) }
    var errorShakeKey by remember(task.id) { mutableIntStateOf(0) }

    LaunchedEffect(session.completedCount, session.currentIndex, session.livesLeft, session.lastFeedbackEs) {
        if (com.chessvoice.app.core.audio.DinoTacticsFlashPolicy.shouldTriggerSolveFlash(
                prevCompleted = prevCompletedCount,
                newCompleted = session.completedCount,
                prevIndex = prevExerciseIndex,
                newIndex = session.currentIndex,
                hidePieces = false
            )
        ) {
            solvedFlashKey += 1
        }
        val feedbackChanged = session.lastFeedbackEs != prevFeedback
        if (com.chessvoice.app.core.audio.DinoTacticsFlashPolicy.shouldTriggerErrorFeedback(
                prevLives = prevLivesLeft,
                newLives = session.livesLeft,
                feedbackText = if (feedbackChanged) session.lastFeedbackEs else "",
                hidePieces = false
            )
        ) {
            errorShakeKey += 1
        }
        prevCompletedCount = session.completedCount
        prevExerciseIndex = session.currentIndex
        prevLivesLeft = session.livesLeft
        prevFeedback = session.lastFeedbackEs
    }

    LaunchedEffect(showBoardThemeDialog, showRestartDialog) {
        onTimerPausedChanged(showBoardThemeDialog || showRestartDialog)
    }
    DisposableEffect(Unit) {
        onDispose { onTimerPausedChanged(false) }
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

    if (showRestartDialog) {
        AlertDialog(
            onDismissRequest = { showRestartDialog = false },
            title = { Text("¿Volver a empezar?", color = ChessVoiceColors.TextPrimary) },
            text = {
                Text(
                    text = if (isComp) {
                        "Se reiniciará este intento competitivo desde el ejercicio 1 con 3 vidas nuevas y un nuevo orden aleatorio."
                    } else {
                        "Se reiniciará esta tarea desde el ejercicio 1 con un nuevo orden aleatorio."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ChessVoiceColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = com.chessvoice.app.ui.components.rememberBubbleClick {
                        showRestartDialog = false
                        onRestartTask()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
                ) {
                    Text("Volver a empezar", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = com.chessvoice.app.ui.components.rememberBubbleClick { showRestartDialog = false }) {
                    Text("Cancelar", color = ChessVoiceColors.TextSecondary)
                }
            },
            containerColor = ChessVoiceColors.Surface
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        DinoSolverHeaderCard(
            taskTitle = task.title,
            session = session,
            formattedElapsed = formatDinoTime(session.elapsedMs),
            formattedRemaining = formatDinoTime(session.exerciseRemainingMs),
            onBack = onBack,
            onOpenPalette = { showBoardThemeDialog = true },
            onRestartClick = { if (session.finished) onRestartTask() else showRestartDialog = true },
            onOpenLeaderboard = onOpenLeaderboard
        )

        val boardSidePad = com.chessvoice.app.ui.components.BoardFramePolicy.resolveBoardEdgePaddingDp(preferences.showBoardFrame).dp
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = boardSidePad, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isWhiteTurn = state.board.sideToMove == com.chessvoice.core.chess.Color.WHITE
            val shortGoal = remember(state.currentExercise?.title, task.category) {
                extractShortPuzzleGoal(state.currentExercise?.title.orEmpty(), task.category)
            }
            val nextTask = remember(state.tasks, task.id) {
                com.chessvoice.core.data.DinoTaskNavigationPolicy.resolveNextTask(state.tasks, task.id)
            }
            DinoSolverTurnBanner(
                isWhiteTurn = isWhiteTurn,
                shortGoal = shortGoal
            )

            DinoIsolatedBoardSlot(
                isWhiteTurn = isWhiteTurn,
                board = state.board,
                boardPalette = boardPalette,
                pieceSet = preferences.pieceSet,
                flipped = state.flipped,
                selectedSquare = state.selectedSquare,
                legalTargets = state.legalTargets,
                lastMove = state.lastMove,
                hintFromSquare = if (session.hintsAllowed) state.hintFromSquare else null,
                hintToSquare = if (session.hintsAllowed) state.hintToSquare else null,
                showCoordinates = preferences.showCoordinates,
                showLegalHints = preferences.showLegalMoveHints,
                enabled = !session.finished,
                pendingPromotionMoves = state.pendingPromotionMoves,
                onPromotionSelected = onPromotionSelected,
                onDismissPromotion = onDismissPromotion,
                onMoveDrag = onMoveDrag,
                onSquareClick = onSquareClick,
                tacticSuccessBurstKey = solvedFlashKey,
                tacticErrorShakeKey = errorShakeKey
            )

            if (session.finished) {
                DinoSolverFinishedCard(
                    session = session,
                    formattedElapsed = formatDinoTime(session.elapsedMs),
                    onOpenLeaderboard = onOpenLeaderboard,
                    onRestartTask = onRestartTask,
                    isGuestMode = !isGoogleSignedIn,
                    onNextTask = nextTask?.let { nt -> { onNextTask(nt) } },
                    nextTaskTitle = nextTask?.title.orEmpty()
                )
            } else {
                DinoSolverStatusCard(
                    session = session,
                    onHintClick = onHintClick,
                    onSpeakClick = onSpeakClick
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DinoLeaderboardView(
    task: DinoTaskIndexEntry,
    state: DinoTacticsUiState,
    progress: DinoTacticsProgressState,
    isGoogleSignedIn: Boolean = true,
    onOpenProfileEditor: () -> Unit = {},
    onSelectScope: (DinoRankingScope) -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val scope = state.leaderboardScope
    val canRank = DinoLeaderboardGuards.canPersistAndRank(progress.nickname, !isGoogleSignedIn)
    val rawLocalBest = progress.bestByTask[task.id]
    val localBest = rawLocalBest?.takeIf {
        canRank && DinoLeaderboardGuards.isValidRankedName(it.fullName.ifBlank { it.nickname })
    }
    val lastSubmit = progress.lastSubmitResultByTask[task.id]
    val entries = if (scope == DinoRankingScope.LOCAL) {
        if (localBest != null) {
            DinoLeaderboardGuards.filterAndReindexEntries(
                listOf(
                    com.chessvoice.core.data.DinoLeaderboardEntry(
                        rank = 1,
                        nickname = localBest.nickname,
                        completedCount = localBest.completedCount,
                        totalCount = localBest.totalCount,
                        livesLeft = localBest.livesLeft,
                        elapsedMs = localBest.elapsedMs,
                        updatedAtEpochMs = localBest.recordedAtEpochMs,
                        playerId = localBest.playerId,
                        countryCode = localBest.countryCode,
                        city = localBest.city,
                        givenNames = localBest.givenNames,
                        paternalSurname = localBest.paternalSurname,
                        maternalSurname = localBest.maternalSurname,
                        fideId = localBest.fideId,
                        fideTitle = localBest.fideTitle,
                        academy = localBest.academy
                    )
                )
            )
        } else emptyList()
    } else {
        progress.cachedEntriesFor(task.id, scope)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onBack), modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                val scopeLabel = if (scope == DinoRankingScope.LOCAL) "Ranking Local" else "Ranking ${scope.labelEs} · Top 100"
                Text(scopeLabel, style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold)
                Text(task.title, style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.AccentGold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onRefresh)) {
                Icon(Icons.Default.Refresh, contentDescription = "Actualizar", tint = ChessVoiceColors.AccentBlue)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "scope_tabs", contentType = "tabs") {
                DinoLeaderboardScopeTabs(
                    selectedScope = scope,
                    cityLabel = progress.city,
                    countryCode = progress.countryCode,
                    onSelectScope = onSelectScope
                )
            }

            if (!canRank) {
                item(key = "guest_notice", contentType = "notice") {
                    DinoGuestAccountNoticeCard(onOpenProfileEditor = onOpenProfileEditor)
                }
            }

            if (localBest != null) {
                item(key = "best_mark", contentType = "best_mark") {
                    DinoBestMarkCard(
                        localBest = localBest,
                        formattedTime = formatDinoTime(localBest.elapsedMs),
                        lastSubmit = lastSubmit
                    )
                }
            }

            if (entries.isEmpty()) {
                item(key = "empty_lb", contentType = "empty") {
                    DinoLeaderboardEmptyCard(
                        message = if (scope == DinoRankingScope.LOCAL) {
                            "Aún no tienes una marca competitiva local en esta tarea. ¡Juega un intento en modo Competitivo!"
                        } else {
                            state.leaderboardStatusText.ifBlank {
                                "Ranking en línea (${scope.labelEs}) no disponible por el momento. Tus marcas se guardan en este dispositivo."
                            }
                        }
                    )
                }
            } else {
                item(key = "podium", contentType = "podium") {
                    DinoPremiumPodiumCard(
                        topEntries = entries.take(3),
                        formattedTime = { formatDinoTime(it) }
                    )
                }

                item(key = "cols_header", contentType = "header") {
                    DinoLeaderboardColumnsHeader()
                }

                itemsIndexed(
                    items = entries,
                    key = { _, e -> "${e.rank}_${e.playerId}_${e.nickname}" },
                    contentType = { _, _ -> "lb_row" }
                ) { idx, e ->
                    DinoLeaderboardRowCard(
                        index = idx,
                        entry = e,
                        isCurrentPlayer = isCurrentLeaderboardPlayer(e, progress),
                        formattedTime = formatDinoTime(e.elapsedMs)
                    )
                }
            }
        }
    }
}

/**
 * Ranura aislada del tablero (`AUT-72`): no recibe `DinoTacticsSessionState` para que los ticks
 * del cronómetro (`1 s`) jamás recompongan `ChessBoardView` ni sus 64 casillas.
 */
@Composable
private fun DinoIsolatedBoardSlot(
    isWhiteTurn: Boolean,
    board: com.chessvoice.core.chess.ChessBoard,
    boardPalette: com.chessvoice.app.ui.theme.BoardPalette,
    pieceSet: PieceSetId,
    flipped: Boolean,
    selectedSquare: Square?,
    legalTargets: Set<Square>,
    lastMove: com.chessvoice.core.chess.Move?,
    hintFromSquare: Square?,
    hintToSquare: Square?,
    showCoordinates: Boolean,
    showLegalHints: Boolean,
    enabled: Boolean,
    pendingPromotionMoves: List<com.chessvoice.core.chess.Move>,
    onPromotionSelected: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onMoveDrag: (Square, Square) -> Unit,
    onSquareClick: (Square) -> Unit,
    tacticSuccessBurstKey: Int = 0,
    tacticErrorShakeKey: Int = 0
) {
    DinoSolverBoardFrame(isWhiteTurn = isWhiteTurn, boardPalette = boardPalette) {
        ChessBoardView(
            board = board,
            palette = boardPalette,
            pieceSet = pieceSet,
            flipped = flipped,
            selectedSquare = selectedSquare,
            legalTargets = legalTargets,
            lastMove = lastMove,
            hintFromSquare = hintFromSquare,
            hintToSquare = hintToSquare,
            showCoordinates = showCoordinates,
            showLegalHints = showLegalHints,
            enabled = enabled,
            edgeToEdge = true,
            pendingPromotionMoves = pendingPromotionMoves,
            onPromotionSelected = onPromotionSelected,
            onDismissPromotion = onDismissPromotion,
            onMoveDrag = onMoveDrag,
            onSquareClick = onSquareClick,
            tacticSuccessBurstKey = tacticSuccessBurstKey,
            tacticErrorShakeKey = tacticErrorShakeKey
        )
    }
}

private fun formatDinoTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}
