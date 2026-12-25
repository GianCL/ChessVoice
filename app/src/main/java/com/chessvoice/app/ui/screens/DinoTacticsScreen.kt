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
    onTimerPausedChanged: (Boolean) -> Unit = {}
) {
    val activeTask = state.activeTask
    val leaderboardTask = state.leaderboardTask

    when {
        leaderboardTask != null -> DinoLeaderboardView(
            task = leaderboardTask,
            state = state,
            progress = progress,
            onSelectScope = onSelectLeaderboardScope,
            onBack = onCloseLeaderboard,
            onRefresh = onRefreshLeaderboard
        )
        activeTask != null && state.session != null -> DinoActiveTaskView(
            task = activeTask,
            state = state,
            preferences = preferences,
            onBack = onExitTaskToList,
            onSquareClick = onSquareClick,
            onMoveDrag = onMoveDrag,
            onPromotionSelected = onPromotionSelected,
            onDismissPromotion = onDismissPromotion,
            onHintClick = onHintClick,
            onSpeakClick = onSpeakClick,
            onRestartTask = onRestartTask,
            onOpenLeaderboard = { onOpenLeaderboard(activeTask) },
            onSelectBoardTheme = onSelectBoardTheme,
            onSelectPieceSet = onSelectPieceSet,
            onTimerPausedChanged = onTimerPausedChanged
        )
        else -> DinoTaskBrowserView(
            state = state,
            progress = progress,
            isGoogleSignedIn = isGoogleSignedIn,
            onBack = onBack,
            onSelectMode = onSelectMode,
            onOpenProfileEditor = onOpenProfileEditor,
            onStartTask = onStartTask,
            onOpenLeaderboard = onOpenLeaderboard
        )
    }
}

@Composable
private fun DinoTaskBrowserView(
    state: DinoTacticsUiState,
    progress: DinoTacticsProgressState,
    isGoogleSignedIn: Boolean = true,
    onBack: () -> Unit,
    onSelectMode: (DinoTacticsMode) -> Unit,
    onOpenProfileEditor: () -> Unit,
    onStartTask: (DinoTaskIndexEntry) -> Unit,
    onOpenLeaderboard: (DinoTaskIndexEntry) -> Unit
) {
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    val categories = remember(state.tasks) { state.tasks.map { it.category }.distinct().sorted() }
    val filtered = remember(state.tasks, selectedCategory) {
        if (selectedCategory == null) state.tasks else state.tasks.filter { it.category == selectedCategory }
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
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Dino Tácticas", style = MaterialTheme.typography.headlineSmall, color = ChessVoiceColors.TextPrimary)
                Text(
                    "${state.tasks.size} tareas · ${state.totalExercises} ejercicios reales",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.AccentGold
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Selector de modo + alias para ranking
            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.selectedMode == DinoTacticsMode.COMPETITIVE,
                            onClick = { onSelectMode(DinoTacticsMode.COMPETITIVE) },
                            label = { Text("Competitivo (3 vidas)", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = state.selectedMode == DinoTacticsMode.FREE_TRAINING,
                            onClick = { onSelectMode(DinoTacticsMode.FREE_TRAINING) },
                            label = { Text("Entrenamiento libre", fontSize = 11.sp) }
                        )
                    }
                    Text(
                        text = if (state.selectedMode == DinoTacticsMode.COMPETITIVE) {
                            "3 vidas · Si fallas vuelves al ejercicio 1 y el cronómetro NO se reinicia · Sin pistas · Ranking mundial."
                        } else {
                            "Sin presión de ranking · No regresa al ejercicio 1 · Pistas y lectura con Reina habilitadas."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ChessVoiceColors.TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Jugador: ${progress.nickname}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ChessVoiceColors.TextPrimary
                            )
                            Text(
                                text = "${progress.city}, ${progress.countryCode} · Perfil público abreviado",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChessVoiceColors.TextSecondary
                            )
                        }
                        OutlinedButton(onClick = onOpenProfileEditor, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = if (isGoogleSignedIn) "Editar perfil" else "Continuar con Google",
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Filtro por carpeta / categoría
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("Todas (${state.tasks.size})", fontSize = 11.sp) }
                )
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat, fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }

            // Lista de tareas PGN con transición suave (`AUT-33`)
            filtered.forEachIndexed { idx, task ->
                val best = progress.bestByTask[task.id]
                AnimatedListCard(index = idx) {
                    Surface(
                        color = ChessVoiceColors.Surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
                            .clickable { onStartTask(task) }
                    ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ChessVoiceColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${task.category} · ${task.exerciseCount} ejercicios",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChessVoiceColors.TextSecondary
                            )
                            if (best != null) {
                                Text(
                                    text = "Mejor: ${best.completedCount}/${best.totalCount} · ${best.livesLeft} vidas · ${formatDinoTime(best.elapsedMs)}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = ChessVoiceColors.AccentEmerald
                                )
                            }
                        }
                        IconButton(onClick = { onOpenLeaderboard(task) }) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = "Ranking", tint = ChessVoiceColors.AccentGold)
                        }
                    }
                }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun DinoActiveTaskView(
    task: DinoTaskIndexEntry,
    state: DinoTacticsUiState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onSquareClick: (Square) -> Unit,
    onMoveDrag: (Square, Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onHintClick: () -> Unit,
    onSpeakClick: () -> Unit,
    onRestartTask: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onSelectBoardTheme: (String) -> Unit = {},
    onSelectPieceSet: (PieceSetId) -> Unit = {},
    onTimerPausedChanged: (Boolean) -> Unit = {}
) {
    val session = state.session ?: return
    val isComp = session.mode == DinoTacticsMode.COMPETITIVE
    val boardPalette = remember(preferences.selectedBoardThemeId, preferences.boardTheme) { preferences.toBoardPalette() }
    var showRestartDialog by remember { mutableStateOf(false) }
    var showBoardThemeDialog by remember { mutableStateOf(false) }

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
                    onClick = {
                        showRestartDialog = false
                        onRestartTask()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                ) {
                    Text("Volver a empezar", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestartDialog = false }) {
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(task.title, style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = if (isComp) "Competitivo · Aleatorio · Sin pistas" else "Entrenamiento libre · Aleatorio",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isComp) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald
                )
            }
            IconButton(
                onClick = { showBoardThemeDialog = true },
                modifier = Modifier.size(38.dp)
            ) {
                Icon(Icons.Default.Palette, contentDescription = "Tema de tablero", tint = ChessVoiceColors.AccentGold)
            }
            IconButton(
                onClick = { if (session.finished) onRestartTask() else showRestartDialog = true },
                modifier = Modifier.size(38.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Volver a empezar", tint = ChessVoiceColors.AccentEmerald)
            }
            IconButton(onClick = onOpenLeaderboard, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Default.EmojiEvents, contentDescription = "Ranking", tint = ChessVoiceColors.AccentGold)
            }
        }

        // HUD Competitivo / Progreso
        Surface(
            color = ChessVoiceColors.Surface,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (isComp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (i in 1..3) {
                            Icon(
                                imageVector = if (i <= session.livesLeft) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Vida",
                                tint = if (i <= session.livesLeft) ChessVoiceColors.ErrorCoral else ChessVoiceColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Text("Libre", fontSize = 11.sp, color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Ejercicio ${session.currentIndex + 1}/${session.totalCount} (Máx ${session.completedCount})",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.TextPrimary
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(14.dp))
                    Text(
                        text = formatDinoTime(session.elapsedMs),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.AccentGold
                    )
                }
            }
        }

        // Barra regresiva sutil de 60 s por ejercicio (solo en Competitivo — AUT-CHESSVOICE-30)
        if (isComp) {
            val secLeft = session.exerciseRemainingSeconds
            val timerColor = when {
                secLeft > 20 -> ChessVoiceColors.AccentEmerald
                secLeft > 10 -> ChessVoiceColors.AccentGold
                else -> ChessVoiceColors.ErrorCoral
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tiempo del ejercicio",
                        fontSize = 10.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                    Text(
                        text = formatDinoTime(session.exerciseRemainingMs),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = timerColor
                    )
                }
                LinearProgressIndicator(
                    progress = { session.exerciseTimeFraction },
                    color = timerColor,
                    trackColor = ChessVoiceColors.SurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val isWhiteTurn = state.board.sideToMove == com.chessvoice.core.chess.Color.WHITE
            val sideText = if (isWhiteTurn) "Juegan Blancas" else "Juegan Negras"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (isWhiteTurn) Color.White else Color(0xFF111827))
                        .border(
                            width = 1.5.dp,
                            color = if (isWhiteTurn) Color(0xFF334155) else Color(0xFFE2E8F0),
                            shape = CircleShape
                        )
                )
                Text(
                    text = "${state.currentExercise?.title ?: ""} · $sideText",
                    style = MaterialTheme.typography.labelMedium,
                    color = ChessVoiceColors.TextSecondary
                )
            }

            ChessBoardView(
                board = state.board,
                palette = boardPalette,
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
                onSquareClick = onSquareClick
            )

            if (session.lastFeedbackEs.isNotBlank()) {
                val bg = when {
                    session.errorResetTriggered || (session.finished && session.livesLeft == 0) -> ChessVoiceColors.ErrorCoral.copy(alpha = 0.18f)
                    session.finished -> ChessVoiceColors.AccentEmerald.copy(alpha = 0.18f)
                    else -> ChessVoiceColors.SurfaceElevated
                }
                Surface(color = bg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = session.lastFeedbackEs,
                        style = MaterialTheme.typography.bodySmall,
                        color = ChessVoiceColors.TextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // En Competitivo NO hay pistas ni lectura
            if (session.hintsAllowed) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onHintClick, modifier = Modifier.weight(1f).height(40.dp), shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Default.Lightbulb, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pista", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = onSpeakClick, modifier = Modifier.weight(1f).height(40.dp), shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Escuchar con Reina", fontSize = 11.sp, maxLines = 1)
                    }
                }
            }

            if (session.finished) {
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (session.livesLeft == 0) ChessVoiceColors.ErrorCoral.copy(alpha = 0.55f) else ChessVoiceColors.AccentEmerald.copy(alpha = 0.55f),
                            RoundedCornerShape(14.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (session.livesLeft == 0) "Partida finalizada · Sin vidas" else "¡Mazo completado!",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Text(
                            text = "Puntaje: ${session.completedCount}/${session.totalCount} · Vidas: ${session.livesLeft}/${com.chessvoice.core.data.DinoTacticsSessionState.MAX_LIVES} · Tiempo: ${formatDinoTime(session.elapsedMs)}",
                            fontSize = 12.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                        if (isComp) {
                            Text(
                                text = "Puntaje guardado en tu ranking local y listo para sincronizar.",
                                fontSize = 11.5.sp,
                                color = ChessVoiceColors.AccentEmerald,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenLeaderboard,
                                modifier = Modifier.weight(1f).height(42.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
                            ) {
                                Text("Ver Ranking", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = onRestartTask,
                                modifier = Modifier.weight(1f).height(42.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                            ) {
                                Text("Volver a jugar", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DinoLeaderboardView(
    task: DinoTaskIndexEntry,
    state: DinoTacticsUiState,
    progress: DinoTacticsProgressState,
    onSelectScope: (DinoRankingScope) -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val scope = state.leaderboardScope
    val localBest = progress.bestByTask[task.id]
    val lastSubmit = progress.lastSubmitResultByTask[task.id]
    val entries = if (scope == DinoRankingScope.LOCAL) {
        if (localBest != null) {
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
                    city = localBest.city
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
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                val scopeLabel = if (scope == DinoRankingScope.LOCAL) "Ranking Local" else "Ranking ${scope.labelEs} · Top 100"
                Text(scopeLabel, style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold)
                Text(task.title, style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.AccentGold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = "Actualizar", tint = ChessVoiceColors.AccentEmerald)
            }
        }

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 4 ámbitos oficiales: Local · Ciudad · País · Mundial
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DinoRankingScope.entries.forEach { s ->
                    FilterChip(
                        selected = scope == s,
                        onClick = { onSelectScope(s) },
                        label = {
                            Text(
                                text = when (s) {
                                    DinoRankingScope.LOCAL -> "Local"
                                    DinoRankingScope.CITY -> "Ciudad (${progress.city})"
                                    DinoRankingScope.COUNTRY -> "País (${progress.countryCode})"
                                    DinoRankingScope.GLOBAL -> "Mundial"
                                },
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            if (localBest != null) {
                Surface(
                    color = ChessVoiceColors.AccentBlueSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Tu mejor marca: ${localBest.nickname} (${localBest.city}, ${localBest.countryCode}) · ${localBest.completedCount}/${localBest.totalCount} · ${localBest.livesLeft} vidas · ${formatDinoTime(localBest.elapsedMs)}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = ChessVoiceColors.TextPrimary
                        )
                        if (lastSubmit != null && !lastSubmit.inAnyTop100) {
                            Text(
                                text = "Fuera del Top 100 online — tu marca sigue guardada en Local.",
                                fontSize = 10.sp,
                                color = ChessVoiceColors.AccentGold
                            )
                        }
                    }
                }
            }

            if (entries.isEmpty()) {
                Surface(color = ChessVoiceColors.Surface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (scope == DinoRankingScope.LOCAL) {
                            "Aún no tienes una marca competitiva local en esta tarea. ¡Juega un intento en modo Competitivo!"
                        } else {
                            state.leaderboardStatusText.ifBlank {
                                "Top 100 online (${scope.labelEs}): el Worker de Cloudflare aún no está configurado en esta compilación. Tus marcas se conservan en Local y se sincronizarán al desplegarlo."
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ChessVoiceColors.TextSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                // Mini-podio visual: 2.º 🥈 | 1.º 🏆 (elevado) | 3.º 🥉
                DinoPodiumCard(topEntries = entries.take(3))

                // Cabecera oficial: Pos. | Jugador | Progreso | Vidas | Tiempo
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    Text("Pos.", fontSize = 10.sp, color = ChessVoiceColors.TextSecondary, modifier = Modifier.width(36.dp))
                    Text("Jugador", fontSize = 10.sp, color = ChessVoiceColors.TextSecondary, modifier = Modifier.weight(1f))
                    Text("Progreso", fontSize = 10.sp, color = ChessVoiceColors.TextSecondary, modifier = Modifier.width(56.dp))
                    Text("Vidas", fontSize = 10.sp, color = ChessVoiceColors.TextSecondary, modifier = Modifier.width(40.dp))
                    Text("Tiempo", fontSize = 10.sp, color = ChessVoiceColors.TextSecondary, modifier = Modifier.width(52.dp))
                }
                entries.forEach { e ->
                    val medal = when (e.rank) {
                        1 -> "🏆"
                        2 -> "🥈"
                        3 -> "🥉"
                        else -> "#${e.rank}"
                    }
                    val isMe = (e.playerId.isNotBlank() && e.playerId == progress.playerId) ||
                        (e.playerId.isBlank() && e.nickname.equals(progress.nickname, ignoreCase = true))
                    Surface(
                        color = if (isMe) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.Surface,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(medal, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextPrimary, modifier = Modifier.width(36.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val titleText = if (e.category.isNotBlank()) "${e.publicLabel} · ${e.category}" else e.publicLabel
                                Text(titleText, fontSize = 12.sp, color = ChessVoiceColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val subParts = buildList {
                                    if (e.academy.isNotBlank() && !e.academy.equals("Independiente", ignoreCase = true)) {
                                        add(e.academy)
                                    }
                                    if (e.city.isNotBlank() || e.countryCode.isNotBlank()) {
                                        add("${e.city} · ${e.countryCode}")
                                    }
                                }
                                if (subParts.isNotEmpty()) {
                                    Text(subParts.joinToString(" · "), fontSize = 9.sp, color = ChessVoiceColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Text("${e.completedCount}/${e.totalCount}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = ChessVoiceColors.AccentEmerald, modifier = Modifier.width(56.dp))
                            Text("${e.livesLeft}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = ChessVoiceColors.ErrorCoral, modifier = Modifier.width(40.dp))
                            Text(formatDinoTime(e.elapsedMs), fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = ChessVoiceColors.AccentGold, modifier = Modifier.width(52.dp))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun DinoPodiumCard(topEntries: List<DinoLeaderboardEntry>) {
    val first = topEntries.firstOrNull { it.rank == 1 } ?: topEntries.getOrNull(0) ?: return
    val second = topEntries.firstOrNull { it.rank == 2 } ?: topEntries.getOrNull(1)
    val third = topEntries.firstOrNull { it.rank == 3 } ?: topEntries.getOrNull(2)

    Card(
        colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Podio",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.AccentGold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                DinoPodiumStep(
                    entry = second,
                    badge = "🥈",
                    placeLabel = "2.º",
                    accent = Color(0xFFB0BEC5),
                    stepHeight = 76.dp,
                    modifier = Modifier.weight(1f)
                )
                DinoPodiumStep(
                    entry = first,
                    badge = "🏆",
                    placeLabel = "1.º",
                    accent = ChessVoiceColors.AccentGold,
                    stepHeight = 96.dp,
                    modifier = Modifier.weight(1.1f)
                )
                DinoPodiumStep(
                    entry = third,
                    badge = "🥉",
                    placeLabel = "3.º",
                    accent = Color(0xFFCD7F32),
                    stepHeight = 68.dp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DinoPodiumStep(
    entry: DinoLeaderboardEntry?,
    badge: String,
    placeLabel: String,
    accent: Color,
    stepHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(stepHeight)
            .background(
                color = if (entry != null) accent.copy(alpha = 0.14f) else ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(10.dp)
            )
            .border(
                width = 1.dp,
                color = if (entry != null) accent.copy(alpha = 0.55f) else ChessVoiceColors.Divider,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = badge, fontSize = if (placeLabel == "1.º") 20.sp else 16.sp)
        Text(
            text = entry?.publicLabel ?: "—",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (entry != null) ChessVoiceColors.TextPrimary else ChessVoiceColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (entry != null) {
            Text(
                text = "${entry.completedCount}/${entry.totalCount} · ${entry.livesLeft}❤",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                color = ChessVoiceColors.AccentEmerald,
                maxLines = 1
            )
            Text(
                text = formatDinoTime(entry.elapsedMs),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                color = accent,
                maxLines = 1
            )
        } else {
            Text(text = placeLabel, fontSize = 9.sp, color = ChessVoiceColors.TextSecondary)
        }
    }
}

private fun formatDinoTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}
