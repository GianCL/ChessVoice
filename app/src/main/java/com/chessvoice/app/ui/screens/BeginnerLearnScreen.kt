package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.audio.BoardSoundEffect
import com.chessvoice.app.core.audio.BoardSoundManager
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.components.clickableWithBubble
import com.chessvoice.app.ui.components.rememberBubbleClick
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BeginnerLearnLessons
import com.chessvoice.core.data.BeginnerLearnProgressStore
import com.chessvoice.core.data.BeginnerLesson
import com.chessvoice.core.data.BeginnerLessonGoalType
import com.chessvoice.core.data.BeginnerModuleId
import java.io.File

/**
 * Academia interactiva **«Desde Cero»** (`AUT-91`), 100 % original en español:
 * - 3 módulos: **Las piezas**, **Fundamentos** y **Reglas especiales** (15 lecciones).
 * - Progreso persistente atómico de 1 a 3 estrellas (`beginner_learn_v1.json`).
 * - Reutiliza `ChessBoardView`, sonido de error `res/Vs.wav`, destello de éxito y voz opcional de **Reina**.
 * - `modifier: Modifier = Modifier` como primer parámetro opcional (higiene `ModifierParameter`).
 */
@Composable
fun BeginnerLearnScreen(
    modifier: Modifier = Modifier,
    preferences: AppPreferences,
    onSpeakText: (String) -> Unit,
    onBack: () -> Unit,
    onProgressChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember(context) {
        BeginnerLearnProgressStore(File(context.filesDir, "beginner_learn_v1.json"))
    }
    var progress by remember { mutableStateOf(store.load()) }
    var activeLesson by remember { mutableStateOf<BeginnerLesson?>(null) }

    val soundManager = remember(context) { BoardSoundManager(context) }
    DisposableEffect(soundManager) { onDispose { soundManager.release() } }
    LaunchedEffect(preferences.boardSoundsEnabled, preferences.soundEffectsVolume, preferences.hapticFeedbackEnabled) {
        soundManager.configure(
            preferences.boardSoundsEnabled,
            preferences.soundEffectsVolume,
            preferences.hapticFeedbackEnabled
        )
        soundManager.ensurePreloadedAsync()
    }

    val lesson = activeLesson
    if (lesson == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = rememberBubbleClick(onBack)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Desde Cero",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = ChessVoiceColors.TextPrimary
                    )
                    Text(
                        text = "${progress.completedCount()}/${BeginnerLearnLessons.all.size} lecciones · ${progress.totalStars()}/${progress.maxPossibleStars()} ★",
                        fontSize = 11.5.sp,
                        color = ChessVoiceColors.AccentGold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            LinearProgressIndicator(
                progress = {
                    (progress.totalStars().toFloat() / progress.maxPossibleStars().coerceAtLeast(1)).coerceIn(0f, 1f)
                },
                color = ChessVoiceColors.AccentGold,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BeginnerModuleId.entries.forEach { mod ->
                    val modLessons = BeginnerLearnLessons.lessonsForModule(mod)
                    Surface(
                        color = ChessVoiceColors.Surface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(14.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = mod.titleEs,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = ChessVoiceColors.TextPrimary
                            )
                            Text(
                                text = mod.subtitleEs,
                                fontSize = 11.sp,
                                color = ChessVoiceColors.TextSecondary
                            )
                            modLessons.forEach { item ->
                                val stars = progress.starsFor(item.id)
                                val isUnlocked = com.chessvoice.core.data.ProgressionUnlockPolicy
                                    .isBeginnerLessonUnlocked(modLessons, item.id, progress)
                                Surface(
                                    color = when {
                                        !isUnlocked -> ChessVoiceColors.SurfaceElevated.copy(alpha = 0.6f)
                                        stars > 0 -> ChessVoiceColors.AccentEmeraldSoft
                                        else -> ChessVoiceColors.SurfaceElevated
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            1.dp,
                                            if (stars > 0) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickableWithBubble { if (isUnlocked) activeLesson = item }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.titleEs,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isUnlocked) ChessVoiceColors.TextPrimary else ChessVoiceColors.TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isUnlocked) item.objectiveEs else "Consigue 3 ⭐ en la lección anterior",
                                                fontSize = 10.5.sp,
                                                color = ChessVoiceColors.TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        if (!isUnlocked) {
                                            com.chessvoice.app.ui.components.LockedProgressPill(text = "3 ⭐")
                                        } else {
                                            Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                                repeat(3) { idx ->
                                                    Icon(
                                                        imageVector = if (idx < stars) Icons.Default.Star else Icons.Outlined.StarOutline,
                                                        contentDescription = null,
                                                        tint = if (idx < stars) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    } else {
        BeginnerLessonRunnerView(
            modifier = modifier,
            lesson = lesson,
            preferences = preferences,
            soundManager = soundManager,
            onSpeakText = onSpeakText,
            onLessonCompleted = { stars ->
                val updated = store.recordLessonStars(lesson.id, stars)
                if (updated != progress) {
                    progress = updated
                    onProgressChanged()
                }
            },
            onNextLesson = {
                val modLessons = BeginnerLearnLessons.lessonsForModule(lesson.module)
                val nextInMod = modLessons.getOrNull(modLessons.indexOfFirst { it.id == lesson.id } + 1)
                if (nextInMod != null && com.chessvoice.core.data.ProgressionUnlockPolicy.isBeginnerLessonUnlocked(modLessons, nextInMod.id, progress)) {
                    activeLesson = nextInMod
                } else {
                    activeLesson = null
                }
            },
            onBackToList = { activeLesson = null }
        )
    }
}

@Composable
private fun BeginnerLessonRunnerView(
    modifier: Modifier = Modifier,
    lesson: BeginnerLesson,
    preferences: AppPreferences,
    soundManager: BoardSoundManager,
    onSpeakText: (String) -> Unit,
    onLessonCompleted: (Int) -> Unit,
    onNextLesson: () -> Unit,
    onBackToList: () -> Unit
) {
    var board by remember(lesson.id) {
        mutableStateOf(ChessBoard.fromFen(lesson.fen).getOrElse { ChessBoard.initial() })
    }
    var remainingStars by remember(lesson.id) {
        mutableStateOf(lesson.targetStars.mapNotNull { Square.parse(it) })
    }
    var selectedSquare by remember(lesson.id) { mutableStateOf<Square?>(null) }
    var lastMove by remember(lesson.id) { mutableStateOf<Move?>(null) }
    var movesUsed by remember(lesson.id) { mutableIntStateOf(0) }
    var showHint by remember(lesson.id) { mutableStateOf(false) }
    var completedStars by remember(lesson.id) { mutableIntStateOf(0) }
    var feedback by remember(lesson.id) { mutableStateOf(lesson.objectiveEs) }
    var burstKey by remember(lesson.id) { mutableIntStateOf(0) }
    var shakeKey by remember(lesson.id) { mutableIntStateOf(0) }

    val resetLesson: () -> Unit = {
        board = ChessBoard.fromFen(lesson.fen).getOrElse { ChessBoard.initial() }
        remainingStars = lesson.targetStars.mapNotNull { Square.parse(it) }
        selectedSquare = null
        lastMove = null
        movesUsed = 0
        completedStars = 0
        feedback = lesson.objectiveEs
    }

    val activeStarTarget = remainingStars.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = rememberBubbleClick(onBackToList)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = lesson.titleEs,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Jugadas: $movesUsed · Meta: ${lesson.parMoves}",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = ChessVoiceColors.AccentBlue
                )
            }
            IconButton(onClick = rememberBubbleClick { onSpeakText(lesson.objectiveEs) }) {
                Icon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Escuchar lección con Reina",
                    tint = ChessVoiceColors.AccentEmerald
                )
            }
        }

        Surface(
            color = if (completedStars > 0) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.Surface,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (completedStars > 0) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                    RoundedCornerShape(12.dp)
                )
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (completedStars > 0) "¡Completado con $completedStars/3 estrellas!" else feedback,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ChessVoiceColors.TextPrimary
                )
                if (showHint && completedStars == 0) {
                    Text(
                        text = "Pista: ${lesson.hintEs}",
                        fontSize = 11.sp,
                        color = ChessVoiceColors.AccentGold
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            ChessBoardView(
                board = board,
                palette = preferences.toBoardPalette(),
                pieceSet = preferences.pieceSet,
                flipped = false,
                selectedSquare = selectedSquare,
                legalTargets = selectedSquare?.let { sq -> board.legalMovesFrom(sq).map { it.to }.toSet() } ?: emptySet(),
                lastMove = lastMove,
                highlightSquare = activeStarTarget,
                highlightSquareColor = Color(0x88FACC15),
                showCoordinates = true,
                showLegalHints = true,
                enabled = completedStars == 0,
                edgeToEdge = !preferences.showBoardFrame,
                tacticSuccessBurstKey = burstKey,
                tacticErrorShakeKey = shakeKey,
                onSquareClick = { tapped ->
                    if (completedStars > 0) return@ChessBoardView
                    val sel = selectedSquare
                    if (sel == null) {
                        if (board.pieceAt(tapped)?.color == ChessColor.WHITE) {
                            selectedSquare = tapped
                        }
                        return@ChessBoardView
                    }
                    if (tapped == sel) {
                        selectedSquare = null
                        return@ChessBoardView
                    }
                    val matching = board.legalMoves().filter { it.from == sel && it.to == tapped }
                    selectedSquare = null
                    if (matching.isEmpty()) {
                        soundManager.playIllegalMove()
                        shakeKey++
                        return@ChessBoardView
                    }
                    val chosen = matching.firstOrNull { it.promotion?.name == "QUEEN" } ?: matching.first()
                    val before = board.copy()
                    val next = board.copy()
                    next.makeMove(chosen)
                    val nextMoves = movesUsed + 1
                    val uci = chosen.toUci().lowercase()

                    val okLesson = when (lesson.goalType) {
                        BeginnerLessonGoalType.COLLECT_STARS -> true
                        BeginnerLessonGoalType.CAPTURE_TARGET,
                        BeginnerLessonGoalType.EXACT_MOVE ->
                            lesson.expectedMovesUci.isEmpty() || uci in lesson.expectedMovesUci
                        BeginnerLessonGoalType.GIVE_CHECK ->
                            next.inCheck(ChessColor.BLACK)
                        BeginnerLessonGoalType.ESCAPE_CHECK ->
                            !next.inCheck(ChessColor.WHITE)
                        BeginnerLessonGoalType.CHECKMATE ->
                            next.gameStatus() is GameStatus.Checkmate
                        BeginnerLessonGoalType.CASTLING ->
                            chosen.isCastleKingSide || chosen.isCastleQueenSide
                        BeginnerLessonGoalType.EN_PASSANT ->
                            chosen.isEnPassant
                        BeginnerLessonGoalType.PROMOTION ->
                            chosen.promotion != null
                        BeginnerLessonGoalType.STALEMATE ->
                            next.gameStatus() is GameStatus.Stalemate
                    }

                    if (!okLesson) {
                        feedback = "Buen intento, pero no cumple el objetivo. ¡Prueba otra jugada!"
                        soundManager.playIllegalMove()
                        shakeKey++
                        return@ChessBoardView
                    }

                    movesUsed = nextMoves
                    lastMove = chosen
                    soundManager.playForAppliedMove(before, chosen, next.gameStatus())

                    if (lesson.goalType == BeginnerLessonGoalType.COLLECT_STARS) {
                        val updatedStars = remainingStars.filterNot { it == chosen.to }
                        remainingStars = updatedStars
                        // Mantener el turno de Blancas para seguir capturando estrellas en el Módulo 1
                        val fenParts = next.toFen().split(' ').toMutableList()
                        if (fenParts.size >= 2) fenParts[1] = "w"
                        if (fenParts.size >= 4) fenParts[3] = "-"
                        board = ChessBoard.fromFen(fenParts.joinToString(" ")).getOrDefault(next)
                        if (updatedStars.isEmpty()) {
                            val earned = BeginnerLearnLessons.computeStars(nextMoves, lesson.parMoves)
                            completedStars = earned
                            burstKey++
                            soundManager.play(BoardSoundEffect.VICTORY)
                            onLessonCompleted(earned)
                        } else {
                            burstKey++
                            feedback = "¡Estrella recogida! Falta: ${updatedStars.first().algebraic}"
                        }
                    } else {
                        board = next
                        val earned = BeginnerLearnLessons.computeStars(nextMoves, lesson.parMoves)
                        completedStars = earned
                        burstKey++
                        soundManager.play(BoardSoundEffect.VICTORY)
                        onLessonCompleted(earned)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (completedStars > 0) {
                OutlinedButton(
                    onClick = rememberBubbleClick(resetLesson),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Repetir", fontSize = 12.sp)
                }
                Button(
                    onClick = rememberBubbleClick(onNextLesson),
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Siguiente", color = ChessVoiceColors.OnEmerald, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedButton(
                    onClick = rememberBubbleClick { showHint = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pista", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = rememberBubbleClick(resetLesson),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reiniciar", fontSize = 12.sp)
                }
            }
        }
    }
}
