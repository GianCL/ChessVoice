package com.chessvoice.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.chessvoice.app.ui.theme.BoardPalette
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.PieceSetId
import com.chessvoice.core.data.PlayerMistakeTacticsStore
import com.chessvoice.core.data.SupplementaryTacticPuzzle
import com.chessvoice.core.data.TacticsThemeCatalog
import com.chessvoice.core.data.TacticsThemeEntry
import com.chessvoice.core.data.TacticsThemeGroup
import java.io.File

/**
 * Carga perezosa del paquete curado CC0 (`assets/tactics/lichess_themes_cc0_v1.tsv`) y la
 * colección local **«Partidas de jugadores»** (`player_mistakes_tactics_v1.json`).
 */
data class LocalTacticsThemesData(
    val cc0Puzzles: List<SupplementaryTacticPuzzle>,
    val playerMistakePuzzles: List<SupplementaryTacticPuzzle>,
    val countsByThemeId: Map<String, Int>
)

@Composable
fun rememberLocalTacticsThemesData(refreshKey: Int = 0): LocalTacticsThemesData {
    val context = LocalContext.current
    return remember(context, refreshKey) {
        val cc0 = runCatching {
            context.assets.open("tactics/lichess_themes_cc0_v1.tsv")
                .bufferedReader(Charsets.UTF_8)
                .use { TacticsThemeCatalog.parseTsv(it.readText()) }
        }.getOrDefault(emptyList())
        val store = PlayerMistakeTacticsStore(File(context.filesDir, "player_mistakes_tactics_v1.json"))
        val players = store.toSupplementaryPuzzles()
        val counts = TacticsThemeCatalog.countByTheme(cc0, players)
        LocalTacticsThemesData(cc0, players, counts)
    }
}

/**
 * Sección compacta de **Temas tácticos (Recomendado + 10 categorías)** optimizada para 720p (`AUT-91`):
 * - Arriba: **Mezcla equilibrada** + los 8 temas más populares + toggle **«Dificultad adaptativa»**.
 * - Debajo: **«Explorar todos los temas ▾»** con buscador y secciones colapsables con conteo real local.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TacticsThemesHubSection(
    modifier: Modifier = Modifier,
    data: LocalTacticsThemesData,
    adaptiveEnabled: Boolean,
    onToggleAdaptive: (Boolean) -> Unit,
    onSelectTheme: (TacticsThemeEntry, List<SupplementaryTacticPuzzle>) -> Unit
) {
    var expandedAll by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var expandedGroup by remember { mutableStateOf<TacticsThemeGroup?>(TacticsThemeGroup.PHASES) }

    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Temas tácticos (CC0 + tus errores)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${data.cc0Puzzles.size} CC0 · ${data.playerMistakePuzzles.size} de tus partidas",
                        fontSize = 10.5.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                }
            }

            // Toggle compacto de dificultad adaptativa
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ChessVoiceColors.SurfaceElevated)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dificultad adaptativa",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary
                    )
                    Text(
                        text = "Ajusta el Elo objetivo según tu racha",
                        fontSize = 10.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                }
                Switch(
                    checked = adaptiveEnabled,
                    onCheckedChange = onToggleAdaptive
                )
            }

            // Mezcla equilibrada destacada
            val mixEntry = TacticsThemeCatalog.recommendedEntry
            val mixCount = data.countsByThemeId[mixEntry.id] ?: 0
            Button(
                onClick = rememberBubbleClick {
                    val pool = TacticsThemeCatalog.filterPuzzlesForTheme(data.cc0Puzzles, data.playerMistakePuzzles, mixEntry)
                    onSelectTheme(mixEntry, pool)
                },
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Mezcla equilibrada ($mixCount)",
                    color = ChessVoiceColors.OnEmerald,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Top 8 temas populares compactos para 720p
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TacticsThemeCatalog.popularTopEight.forEach { entry ->
                    val count = data.countsByThemeId[entry.id] ?: 0
                    Surface(
                        color = ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .clickableWithBubble {
                                val pool = TacticsThemeCatalog.filterPuzzlesForTheme(
                                    data.cc0Puzzles,
                                    data.playerMistakePuzzles,
                                    entry
                                )
                                onSelectTheme(entry, pool)
                            }
                    ) {
                        Text(
                            text = "${entry.labelEs} ($count)",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Botón expandir todos los temas
            OutlinedButton(
                onClick = rememberBubbleClick { expandedAll = !expandedAll },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (expandedAll) "Ocultar todos los temas" else "Explorar todos los temas",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.AccentBlue
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expandedAll) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = ChessVoiceColors.AccentBlue,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (expandedAll) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    placeholder = { Text("Buscar horquilla, Sicilian, mate, jugadores…", fontSize = 11.5.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val q = searchQuery.trim().lowercase()
                val groups = TacticsThemeGroup.entries.filter { it != TacticsThemeGroup.RECOMMENDED }
                groups.forEach { group ->
                    val items = TacticsThemeCatalog.byGroup[group].orEmpty().filter { entry ->
                        q.isEmpty() ||
                            entry.labelEs.lowercase().contains(q) ||
                            entry.lichessTag.lowercase().contains(q) ||
                            group.titleEs.lowercase().contains(q)
                    }
                    if (items.isNotEmpty()) {
                        val isOpen = q.isNotEmpty() || expandedGroup == group
                        Surface(
                            color = ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickableWithBubble {
                                            expandedGroup = if (isOpen) null else group
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${group.titleEs} (${items.size})",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ChessVoiceColors.TextPrimary
                                    )
                                    Icon(
                                        imageVector = if (isOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = ChessVoiceColors.TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (isOpen) {
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        items.forEach { entry ->
                                            val count = data.countsByThemeId[entry.id] ?: 0
                                            val enabled = count > 0
                                            Surface(
                                                color = if (enabled) ChessVoiceColors.Surface else ChessVoiceColors.Surface.copy(alpha = 0.55f),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .border(
                                                        1.dp,
                                                        if (entry.isPlayerGames && enabled) ChessVoiceColors.AccentGold
                                                        else ChessVoiceColors.Divider,
                                                        RoundedCornerShape(8.dp)
                                                    )
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickableWithBubble {
                                                        val pool = TacticsThemeCatalog.filterPuzzlesForTheme(
                                                            data.cc0Puzzles,
                                                            data.playerMistakePuzzles,
                                                            entry
                                                        )
                                                        onSelectTheme(entry, pool)
                                                    }
                                            ) {
                                                Text(
                                                    text = if (count > 0) "${entry.labelEs} · $count" else "${entry.labelEs} · 0",
                                                    fontSize = 10.5.sp,
                                                    fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (enabled) ChessVoiceColors.TextPrimary else ChessVoiceColors.TextSecondary,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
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
        }
    }
}

/**
 * Mini-entrenador interactivo para practicar cualquier tema local (CC0 o **Partidas de jugadores**),
 * reutilizando `ChessBoardView`, sonido de error (`res/Vs.wav`), destello de acierto y dificultad adaptativa.
 */
@Composable
fun ThemePuzzlePracticeDialog(
    modifier: Modifier = Modifier,
    theme: TacticsThemeEntry,
    pool: List<SupplementaryTacticPuzzle>,
    adaptiveEnabled: Boolean,
    initialRating: Int,
    boardPalette: BoardPalette,
    pieceSet: PieceSetId,
    boardSoundsEnabled: Boolean,
    soundVolume: Float,
    hapticEnabled: Boolean,
    onSpeakText: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val soundManager = remember(context) { BoardSoundManager(context) }
    DisposableEffect(soundManager) { onDispose { soundManager.release() } }
    LaunchedEffect(boardSoundsEnabled, soundVolume, hapticEnabled) {
        soundManager.configure(boardSoundsEnabled, soundVolume, hapticEnabled)
        soundManager.ensurePreloadedAsync()
    }

    var targetRating by remember { mutableIntStateOf(initialRating.coerceIn(600, 2600)) }
    var streak by remember { mutableIntStateOf(0) }
    var solvedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var currentPuzzle by remember(theme.id, pool) {
        mutableStateOf(
            if (adaptiveEnabled) TacticsThemeCatalog.selectNextAdaptive(pool, targetRating)
            else pool.firstOrNull()
        )
    }
    var board by remember(currentPuzzle?.id) {
        mutableStateOf(
            currentPuzzle?.let { p ->
                val b = ChessBoard.fromFen(p.fen).getOrElse { ChessBoard.initial() }
                // En lichess_db_puzzle, la primera jugada UCI es el error del rival si hay >= 2 jugadas
                val ucis = p.movesUci.trim().split(' ').filter { it.isNotBlank() }
                if (p.sourceLabel != "Partidas de jugadores" && ucis.size >= 2) {
                    val opp = b.legalMoves().firstOrNull { it.toUci().equals(ucis.first(), ignoreCase = true) }
                    if (opp != null) b.makeMove(opp)
                }
                b
            } ?: ChessBoard.initial()
        )
    }
    var expectedMoves by remember(currentPuzzle?.id) {
        mutableStateOf(
            currentPuzzle?.let { p ->
                val ucis = p.movesUci.trim().split(' ').filter { it.isNotBlank() }
                if (p.sourceLabel != "Partidas de jugadores" && ucis.size >= 2) ucis.drop(1) else ucis
            } ?: emptyList()
        )
    }
    var stepIndex by remember(currentPuzzle?.id) { mutableIntStateOf(0) }
    var selectedSquare by remember(currentPuzzle?.id) { mutableStateOf<Square?>(null) }
    var lastMove by remember(currentPuzzle?.id) { mutableStateOf<Move?>(null) }
    var feedback by remember(currentPuzzle?.id) { mutableStateOf("") }
    var solved by remember(currentPuzzle?.id) { mutableStateOf(false) }
    var burstKey by remember { mutableIntStateOf(0) }
    var shakeKey by remember { mutableIntStateOf(0) }

    val loadNext: () -> Unit = {
        val next = if (adaptiveEnabled) {
            TacticsThemeCatalog.selectNextAdaptive(pool, targetRating, solvedIds)
        } else {
            val idx = pool.indexOfFirst { it.id == currentPuzzle?.id }
            pool.getOrNull((idx + 1) % pool.size.coerceAtLeast(1))
        }
        currentPuzzle = next
    }

    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = theme.labelEs,
                        color = ChessVoiceColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    currentPuzzle?.let { p ->
                        Text(
                            text = "${p.sourceLabel} · Elo ${p.rating}" + if (adaptiveEnabled) " · Obj $targetRating" else "",
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.AccentBlue
                        )
                    }
                }
                if (onSpeakText != null && currentPuzzle != null) {
                    IconButton(
                        onClick = rememberBubbleClick {
                            val sideText = if (board.sideToMove == ChessColor.WHITE) "blancas" else "negras"
                            onSpeakText("Tema ${theme.labelEs}. Juegan $sideText.")
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Escuchar consigna",
                            tint = ChessVoiceColors.AccentEmerald,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        },
        text = {
            if (currentPuzzle == null || pool.isEmpty()) {
                Text(
                    text = if (theme.isPlayerGames) {
                        "Aún no hay errores guardados. Analiza una partida en Historial para generar ejercicios locales."
                    } else {
                        "0 ejercicios locales en este tema todavía. Descarga un pack modular CC0 o elige otro tema."
                    },
                    fontSize = 12.sp,
                    color = ChessVoiceColors.TextSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val sidePrompt = if (board.sideToMove == ChessColor.WHITE) "Juegan blancas" else "Juegan negras"
                    Text(
                        text = feedback.ifBlank { sidePrompt },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            solved -> ChessVoiceColors.AccentEmerald
                            feedback.startsWith("No es") -> ChessVoiceColors.ErrorCoral
                            else -> ChessVoiceColors.TextPrimary
                        }
                    )
                    ChessBoardView(
                        board = board,
                        palette = boardPalette,
                        pieceSet = pieceSet,
                        flipped = board.sideToMove == ChessColor.BLACK,
                        selectedSquare = selectedSquare,
                        legalTargets = selectedSquare?.let { sq -> board.legalMovesFrom(sq).map { it.to }.toSet() } ?: emptySet(),
                        lastMove = lastMove,
                        showCoordinates = true,
                        showLegalHints = true,
                        enabled = !solved,
                        edgeToEdge = true,
                        tacticSuccessBurstKey = burstKey,
                        tacticErrorShakeKey = shakeKey,
                        onSquareClick = { tapped ->
                            if (solved) return@ChessBoardView
                            val sel = selectedSquare
                            if (sel == null) {
                                if (board.pieceAt(tapped)?.color == board.sideToMove) {
                                    selectedSquare = tapped
                                }
                                return@ChessBoardView
                            }
                            if (tapped == sel) {
                                selectedSquare = null
                                return@ChessBoardView
                            }
                            val move = board.legalMoves().firstOrNull { it.from == sel && it.to == tapped }
                            selectedSquare = null
                            if (move == null) {
                                soundManager.playIllegalMove()
                                shakeKey++
                                return@ChessBoardView
                            }
                            val wantUci = expectedMoves.getOrNull(stepIndex)?.lowercase().orEmpty()
                            if (wantUci.isNotEmpty() && !move.toUci().equals(wantUci, ignoreCase = true)) {
                                streak = 0
                                if (adaptiveEnabled) {
                                    targetRating = TacticsThemeCatalog.computeAdaptiveTargetRating(targetRating, streak, false)
                                }
                                feedback = "No es la mejor jugada. ¡Intenta otra!"
                                soundManager.playIllegalMove()
                                shakeKey++
                                return@ChessBoardView
                            }
                            val before = board.copy()
                            val next = board.copy()
                            next.makeMove(move)
                            soundManager.playForAppliedMove(before, move, next.gameStatus())
                            lastMove = move
                            var nextStep = stepIndex + 1
                            // Respuesta automática del rival si quedan pasos
                            if (nextStep < expectedMoves.size) {
                                val replyUci = expectedMoves[nextStep]
                                val replyMove = next.legalMoves().firstOrNull { it.toUci().equals(replyUci, ignoreCase = true) }
                                if (replyMove != null) {
                                    next.makeMove(replyMove)
                                    lastMove = replyMove
                                    nextStep++
                                }
                            }
                            board = next
                            stepIndex = nextStep
                            if (nextStep >= expectedMoves.size) {
                                solved = true
                                streak++
                                solvedIds = solvedIds + (currentPuzzle?.id.orEmpty())
                                if (adaptiveEnabled) {
                                    targetRating = TacticsThemeCatalog.computeAdaptiveTargetRating(targetRating, streak, true)
                                }
                                feedback = "¡Resuelto! Racha $streak"
                                burstKey++
                                soundManager.play(BoardSoundEffect.VICTORY)
                            } else {
                                feedback = "¡Bien! Sigue la secuencia…"
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    )
                    if (pool.size > 1) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            OutlinedButton(
                                onClick = rememberBubbleClick(loadNext),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(if (solved) "Siguiente ejercicio" else "Saltar", fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = rememberBubbleClick(onDismiss)) {
                Text("Cerrar", color = ChessVoiceColors.AccentBlue, fontWeight = FontWeight.Bold)
            }
        }
    )
}
