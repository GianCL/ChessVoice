package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.DinoRankingScope
import com.chessvoice.core.data.DinoTacticsMode
import com.chessvoice.core.data.DinoTacticsProgressState
import com.chessvoice.core.data.DinoTaskIndexEntry

@Composable
fun DinoTacticsScreen(
    state: DinoTacticsUiState,
    progress: DinoTacticsProgressState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onSelectMode: (DinoTacticsMode) -> Unit,
    onUpdateProfile: (String, String, String) -> Unit,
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
    onRestartTask: () -> Unit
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
            onOpenLeaderboard = { onOpenLeaderboard(activeTask) }
        )
        else -> DinoTaskBrowserView(
            state = state,
            progress = progress,
            onBack = onBack,
            onSelectMode = onSelectMode,
            onUpdateProfile = onUpdateProfile,
            onStartTask = onStartTask,
            onOpenLeaderboard = onOpenLeaderboard
        )
    }
}

@Composable
private fun DinoTaskBrowserView(
    state: DinoTacticsUiState,
    progress: DinoTacticsProgressState,
    onBack: () -> Unit,
    onSelectMode: (DinoTacticsMode) -> Unit,
    onUpdateProfile: (String, String, String) -> Unit,
    onStartTask: (DinoTaskIndexEntry) -> Unit,
    onOpenLeaderboard: (DinoTaskIndexEntry) -> Unit
) {
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var nicknameDraft by remember(progress.nickname) { mutableStateOf(progress.nickname) }
    var countryDraft by remember(progress.countryCode) { mutableStateOf(progress.countryCode) }
    var cityDraft by remember(progress.city) { mutableStateOf(progress.city) }
    val categories = remember(state.tasks) { state.tasks.map { it.category }.distinct().sorted() }
    val filtered = remember(state.tasks, selectedCategory) {
        if (selectedCategory == null) state.tasks else state.tasks.filter { it.category == selectedCategory }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = nicknameDraft,
                            onValueChange = { nicknameDraft = it.take(20) },
                            label = { Text("Alias", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedTextField(
                            value = countryDraft,
                            onValueChange = { countryDraft = it.uppercase().filter { c -> c in 'A'..'Z' }.take(2) },
                            label = { Text("País", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(0.65f)
                        )
                        OutlinedTextField(
                            value = cityDraft,
                            onValueChange = { cityDraft = it.take(40) },
                            label = { Text("Ciudad", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                    OutlinedButton(
                        onClick = { onUpdateProfile(nicknameDraft, countryDraft, cityDraft) },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Guardar perfil anónimo (sin GPS ni datos personales)", fontSize = 11.sp)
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

            // Lista de tareas PGN
            filtered.forEach { task ->
                val best = progress.bestByTask[task.id]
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
    onOpenLeaderboard: () -> Unit
) {
    val session = state.session ?: return
    val isComp = session.mode == DinoTacticsMode.COMPETITIVE
    val boardPalette = remember(preferences.boardTheme) { preferences.boardTheme.toBoardPalette() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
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

        Spacer(modifier = Modifier.height(6.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val sideText = if (state.board.sideToMove == com.chessvoice.core.chess.Color.WHITE) "Juegan Blancas" else "Juegan Negras"
            Text(
                text = "${state.currentExercise?.title ?: ""} · $sideText",
                style = MaterialTheme.typography.labelMedium,
                color = ChessVoiceColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 2.dp)
            )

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
                        Text("Reintentar", color = Color.White, fontWeight = FontWeight.SemiBold)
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
            .background(ChessVoiceColors.Background)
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
                        1 -> "🥇"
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
                                Text(e.nickname, fontSize = 12.sp, color = ChessVoiceColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (e.city.isNotBlank() || e.countryCode.isNotBlank()) {
                                    Text("${e.city} · ${e.countryCode}", fontSize = 9.sp, color = ChessVoiceColors.TextSecondary, maxLines = 1)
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

private fun formatDinoTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}
