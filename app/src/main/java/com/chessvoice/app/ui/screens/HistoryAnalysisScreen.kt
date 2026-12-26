package com.chessvoice.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.filled.LastPage
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.AnalysisUiState
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.PgnGameSummary
import com.chessvoice.core.data.PgnGameSummaryBuilder
import com.chessvoice.core.data.SavedGameRecord
import com.chessvoice.core.engine.GameReviewSummary
import com.chessvoice.core.engine.MoveClassification
import com.chessvoice.core.personalities.BuiltInPersonalities
import java.util.Locale

@Composable
fun HistoryAnalysisScreen(
    savedGames: List<SavedGameRecord>,
    analysisState: AnalysisUiState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onOpenStats: () -> Unit,
    onResumeSavedGame: (SavedGameRecord) -> Unit,
    onSelectForAnalysis: (SavedGameRecord) -> Unit,
    onDeleteSavedGame: (String) -> Unit,
    onStepAnalysisPly: (Int) -> Unit,
    onStartGameReview: () -> Unit = {},
    onCancelGameReview: () -> Unit = {},
    onSpeakReviewSummary: () -> Unit = {},
    onExplainWithCoach: () -> Unit = {},
    onSpeakCoachExplanation: () -> Unit = {},
    onShareAnnotatedPgn: () -> Unit = {},
    onSharePgn: (String, String) -> Unit,
    onNavigateTab: (AppScreen) -> Unit,
    linkedLichessUsername: String = "",
    linkedChessComUsername: String = "",
    onImportExternalGame: (SavedGameRecord) -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(if (analysisState.record != null) 1 else 0) }
    var importStatusMsg by remember { mutableStateOf<String?>(null) }
    var isImportingExternal by remember { mutableStateOf(false) }
    val importScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        // Cabecera
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Text(
                "Historial y análisis",
                style = MaterialTheme.typography.headlineSmall,
                color = ChessVoiceColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onOpenStats,
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Estadísticas", fontSize = 11.sp)
            }
        }

        // Selector de pestañas Partidas guardadas / Análisis
        Surface(
            color = ChessVoiceColors.Surface,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
                .padding(4.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                HistoryTabPill("Partidas guardadas (${savedGames.size})", selectedTab == 0, { selectedTab = 0 }, Modifier.weight(1f))
                HistoryTabPill("Análisis real", selectedTab == 1, { selectedTab = 1 }, Modifier.weight(1f))
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectedTab == 0 && (linkedLichessUsername.isNotBlank() || linkedChessComUsername.isNotBlank())) {
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Analizar últimas partidas (solo lectura)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (linkedLichessUsername.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        if (isImportingExternal) return@OutlinedButton
                                        isImportingExternal = true
                                        importStatusMsg = "Importando de Lichess…"
                                        importScope.launch {
                                            val res = com.chessvoice.app.core.auth.ExternalChessClient
                                                .fetchRecentGamePgn(com.chessvoice.core.data.ExternalPlatform.LICHESS, linkedLichessUsername)
                                            isImportingExternal = false
                                            res.onSuccess { rec ->
                                                importStatusMsg = null
                                                onImportExternalGame(rec)
                                                selectedTab = 1
                                            }.onFailure {
                                                importStatusMsg = "No se pudo importar de Lichess."
                                            }
                                        }
                                    },
                                    enabled = !isImportingExternal,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Lichess", fontSize = 11.sp, maxLines = 1)
                                }
                            }
                            if (linkedChessComUsername.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        if (isImportingExternal) return@OutlinedButton
                                        isImportingExternal = true
                                        importStatusMsg = "Importando de Chess.com…"
                                        importScope.launch {
                                            val res = com.chessvoice.app.core.auth.ExternalChessClient
                                                .fetchRecentGamePgn(com.chessvoice.core.data.ExternalPlatform.CHESS_COM, linkedChessComUsername)
                                            isImportingExternal = false
                                            res.onSuccess { rec ->
                                                importStatusMsg = null
                                                onImportExternalGame(rec)
                                                selectedTab = 1
                                            }.onFailure {
                                                importStatusMsg = "No se pudo importar de Chess.com."
                                            }
                                        }
                                    },
                                    enabled = !isImportingExternal,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Chess.com", fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                        importStatusMsg?.let { msg ->
                            Text(msg, fontSize = 10.5.sp, color = ChessVoiceColors.TextSecondary)
                        }
                    }
                }
            }
            if (savedGames.isEmpty()) {
                // Estado vacío honesto (cero datos ficticios)
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Todavía no tienes partidas guardadas", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                        Text(
                            "Al terminar o guardar una partida desde el tablero, aparecerá aquí para reanudarla, exportarla en PGN o analizarla jugada a jugada con Stockfish NNUE.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                }
            } else if (selectedTab == 1) {
                val rec = analysisState.record ?: savedGames.first()
                val profile = BuiltInPersonalities.findById(rec.snapshot.personalityId)

                // Tarjeta de análisis real con tablero real y evaluación real de Stockfish
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OpponentPortrait(profile = profile, size = 44.dp, circular = true)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.title, style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                                Text(
                                    "${com.chessvoice.core.engine.DifficultyLevels30.closestForElo(profile.targetElo).avatarName} · ${rec.resultLabel} · ${rec.moveCount} semijugadas",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ChessVoiceColors.AccentEmerald
                                )
                            }
                            IconButton(onClick = { onSharePgn(rec.pgn, rec.title) }) {
                                Icon(Icons.Default.Share, contentDescription = "Exportar PGN", tint = ChessVoiceColors.AccentGold)
                            }
                        }

                        val autoSummary = remember(rec.id, rec.pgn, rec.snapshot.uciMoves.size) {
                            PgnGameSummaryBuilder.fromSavedRecord(rec)
                        }
                        AutoGameSummaryCard(
                            summary = autoSummary,
                            onShareSummaryAndPgn = {
                                onSharePgn(autoSummary.formatShareText(), rec.title)
                            }
                        )

                        // === REVISIÓN INTELIGENTE ESTILO CHESS.COM (AUT-CHESSVOICE-17) ===
                        val review = analysisState.reviewSummary
                        val currentEntry = review?.entryForPly(analysisState.currentPly)
                        val analysisOpeningDb = com.chessvoice.app.core.personalities.rememberLichessOpenings()
                        val analysisOpening = remember(analysisOpeningDb, analysisState.sanMoves) {
                            analysisOpeningDb.detectBySan(analysisState.sanMoves)
                        }
                        var cloudEvalLabel by remember { mutableStateOf<String?>(null) }
                        var tablebaseLabel by remember { mutableStateOf<String?>(null) }
                        var explorerMasters by remember { mutableStateOf<com.chessvoice.app.core.engine.ExplorerMastersResult?>(null) }
                        var explorerLoading by remember { mutableStateOf(false) }
                        LaunchedEffect(preferences.useOnlineAnalysisAssist, analysisState.board.toFen()) {
                            if (!preferences.useOnlineAnalysisAssist) {
                                cloudEvalLabel = null
                                tablebaseLabel = null
                                explorerMasters = null
                                return@LaunchedEffect
                            }
                            val fen = analysisState.board.toFen()
                            explorerLoading = true
                            cloudEvalLabel = com.chessvoice.app.core.engine.LichessAnalysisAssistClient
                                .fetchCloudEval(fen)
                                ?.formatCompactLabel()
                            tablebaseLabel = com.chessvoice.app.core.engine.LichessAnalysisAssistClient
                                .fetchTablebase(analysisState.board)
                                ?.labelEs
                            explorerMasters = com.chessvoice.app.core.engine.LichessExplorerClient
                                .fetchMasters(fen = fen, enabled = true)
                            explorerLoading = false
                        }
                        if (analysisOpening != null || cloudEvalLabel != null || tablebaseLabel != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                analysisOpening?.let { op ->
                                    com.chessvoice.app.core.personalities.CompactOpeningBadgeChip(match = op)
                                }
                                cloudEvalLabel?.let { lbl ->
                                    Surface(
                                        color = ChessVoiceColors.AccentEmeraldSoft,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "☁ $lbl",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ChessVoiceColors.AccentEmerald,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                tablebaseLabel?.let { lbl ->
                                    Surface(
                                        color = ChessVoiceColors.AccentGoldSoft,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = lbl,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ChessVoiceColors.AccentGold,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (preferences.useOnlineAnalysisAssist) {
                            com.chessvoice.app.ui.components.LichessMastersExplorerCard(
                                enabled = true,
                                result = explorerMasters,
                                isLoading = explorerLoading
                            )
                        }

                        if (analysisState.reviewing) {
                            Surface(
                                color = ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Analizando jugada ${analysisState.reviewProgressCurrent} de ${analysisState.reviewProgressTotal}…",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ChessVoiceColors.AccentGold
                                        )
                                        OutlinedButton(onClick = onCancelGameReview, shape = RoundedCornerShape(8.dp)) {
                                            Text("Cancelar", fontSize = 11.sp)
                                        }
                                    }
                                    val prog = if (analysisState.reviewProgressTotal > 0) {
                                        analysisState.reviewProgressCurrent.toFloat() / analysisState.reviewProgressTotal.toFloat()
                                    } else 0f
                                    LinearProgressIndicator(
                                        progress = { prog.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onStartGameReview,
                                    modifier = Modifier.weight(1f).height(40.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
                                ) {
                                    Icon(Icons.Default.Analytics, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (review != null) "Re-analizar" else "Analizar partida", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                if (review != null) {
                                    OutlinedButton(
                                        onClick = onSpeakReviewSummary,
                                        modifier = Modifier.height(40.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Escuchar resumen", tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reina", fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = onShareAnnotatedPgn,
                                        modifier = Modifier.height(40.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = "PGN anotado", tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }

                        if (review != null) {
                            ReviewSummaryCard(
                                summary = review,
                                currentPly = analysisState.currentPly,
                                onSelectPly = onStepAnalysisPly
                            )
                        }

                        // Evaluación REAL de Stockfish NNUE (nunca fija ni inventada)
                        val entryEvalCp = currentEntry?.evalAfterCpWhite
                        val evalText = when {
                            analysisState.evaluating -> "Calculando evaluación real…"
                            analysisState.evalMateWhite != null -> {
                                val m = analysisState.evalMateWhite
                                if (m > 0) "Mate en $m (Blancas)" else "Mate en ${-m} (Negras)"
                            }
                            analysisState.evalCentipawnsWhite != null -> {
                                val pawns = analysisState.evalCentipawnsWhite / 100.0
                                String.format(Locale.US, "%+.2f (%s)", pawns, if (pawns >= 0) "Blancas" else "Negras")
                            }
                            entryEvalCp != null -> {
                                val pawns = entryEvalCp / 100.0
                                String.format(Locale.US, "%+.2f (%s)", pawns, if (pawns >= 0) "Blancas" else "Negras")
                            }
                            else -> "Posición finalizada"
                        }
                        val barFraction = when {
                            analysisState.evalMateWhite != null -> if (analysisState.evalMateWhite > 0) 0.96f else 0.04f
                            analysisState.evalCentipawnsWhite != null ->
                                (0.5f + (analysisState.evalCentipawnsWhite / 1000f)).coerceIn(0.05f, 0.95f)
                            entryEvalCp != null ->
                                (0.5f + (entryEvalCp / 1000f)).coerceIn(0.05f, 0.95f)
                            else -> 0.5f
                        }
                        val animatedBarFraction by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = barFraction,
                            label = "evalBarFraction"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Evaluación Stockfish", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
                            Text(evalText, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, color = ChessVoiceColors.AccentGold)
                        }
                        if (analysisState.evaluating) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)))
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(ChessVoiceColors.SurfaceHighlight)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedBarFraction)
                                        .height(8.dp)
                                        .background(ChessVoiceColors.TextPrimary)
                                )
                            }
                        }

                        // Etiqueta de clasificación de la jugada actual + mejor alternativa sugerida
                        if (currentEntry != null) {
                            val badgeColor = Color(currentEntry.classification.argbHex)
                            Surface(
                                color = badgeColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, badgeColor.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    com.chessvoice.app.ui.components.MoveReviewBadge(
                                        classification = currentEntry.classification,
                                        size = 28.dp,
                                        animatePop = true
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${currentEntry.moveNumber}${if (currentEntry.isWhite) "." else "…"} ${currentEntry.san} · ${currentEntry.classification.labelEs}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ChessVoiceColors.TextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = com.chessvoice.app.ui.components.MoveReviewCommentFormatter.formatShortCommentEs(currentEntry),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ChessVoiceColors.TextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onSpeakReviewSummary,
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Reina", tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Reina", fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                            }

                            // === PROFESOR DE AJEDREZ (AUT-CHESSVOICE-18) ===
                            val isCoachTarget = currentEntry.classification in setOf(
                                MoveClassification.INACCURACY,
                                MoveClassification.MISTAKE,
                                MoveClassification.BLUNDER,
                                MoveClassification.MISS
                            )
                            val activeExpl = analysisState.coachExplanation?.takeIf {
                                analysisState.coachExplanationPly == currentEntry.ply
                            }
                            if (isCoachTarget) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onExplainWithCoach,
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.School, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            if (activeExpl != null) "Actualizar explicación" else "Explicar con Profesor",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onSpeakCoachExplanation,
                                        modifier = Modifier.height(38.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Escuchar explicación", tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Escuchar", fontSize = 11.sp)
                                    }
                                }
                            }
                            if (activeExpl != null) {
                                Surface(
                                    color = ChessVoiceColors.AccentBlueSoft,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, ChessVoiceColors.AccentBlue.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Default.School, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(16.dp))
                                            Text(
                                                text = "Profesor · ${activeExpl.motif.labelEs} (${activeExpl.phase.labelEs})",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = ChessVoiceColors.TextPrimary
                                            )
                                        }
                                        Text(
                                            text = activeExpl.reasonEs,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ChessVoiceColors.TextPrimary
                                        )
                                        val verifiedBest = activeExpl.bestMoveSan
                                        if (activeExpl.isVerifiedLegalBestMove && !verifiedBest.isNullOrBlank()) {
                                            Text(
                                                text = "Alternativa legal recomendada: $verifiedBest",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = ChessVoiceColors.AccentEmerald
                                            )
                                        }
                                        val q = activeExpl.comprehensionQuestionEs
                                        if (!q.isNullOrBlank()) {
                                            Text(
                                                text = "Pregunta: $q",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ChessVoiceColors.AccentGold
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            analysisState.evalBestMoveSan?.let { best ->
                                Text(
                                    text = "Mejor sugerencia en esta posición: $best",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = ChessVoiceColors.AccentEmerald
                                )
                            }
                        }

                        // Tablero real de reproducción con badge vectorial propio y flecha de mejor jugada (AUT-89)
                        val showBestArrow = currentEntry != null &&
                            currentEntry.classification in com.chessvoice.app.ui.components.MoveReviewCommentFormatter.CRITICAL_CLASSES
                        val bestUci = if (showBestArrow) currentEntry?.bestMoveUci?.trim()?.lowercase().orEmpty() else ""
                        val bestFrom = if (bestUci.length >= 4) com.chessvoice.core.chess.Square.parse(bestUci.substring(0, 2)) else null
                        val bestTo = if (bestUci.length >= 4) com.chessvoice.core.chess.Square.parse(bestUci.substring(2, 4)) else null
                        ChessBoardView(
                            board = analysisState.board,
                            palette = preferences.toBoardPalette(),
                            pieceSet = preferences.pieceSet,
                            flipped = rec.snapshot.boardFlipped,
                            selectedSquare = null,
                            legalTargets = emptySet(),
                            lastMove = analysisState.lastMove,
                            hintFromSquare = bestFrom,
                            hintToSquare = bestTo,
                            classificationBadgeSquare = currentEntry?.to,
                            classificationBadgeSymbol = currentEntry?.classification?.symbol,
                            classificationBadgeColor = currentEntry?.let { Color(it.classification.argbHex) },
                            showCoordinates = preferences.showCoordinates,
                            showLegalHints = false,
                            enabled = false,
                            onSquareClick = {}
                        )

                        // Controles de paso a paso + salto al siguiente error crítico (AUT-89)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReplayStepButton(Icons.Default.FirstPage, "Inicio", { onStepAnalysisPly(0) }, Modifier.weight(1f))
                            ReplayStepButton(Icons.Default.ChevronLeft, "Anterior", { onStepAnalysisPly(analysisState.currentPly - 1) }, Modifier.weight(1f))
                            ReplayStepButton(Icons.Default.ChevronRight, "Siguiente", { onStepAnalysisPly(analysisState.currentPly + 1) }, Modifier.weight(1f))
                            ReplayStepButton(Icons.AutoMirrored.Filled.LastPage, "Final", { onStepAnalysisPly(analysisState.sanMoves.size) }, Modifier.weight(1f))
                        }
                        if (review != null) {
                            val nextCritical = com.chessvoice.app.ui.components.MoveReviewCommentFormatter
                                .findNextCriticalPly(review, analysisState.currentPly)
                            if (nextCritical != null) {
                                OutlinedButton(
                                    onClick = { onStepAnalysisPly(nextCritical) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().height(34.dp)
                                ) {
                                    Text(
                                        text = "Siguiente error / crítico (jug. ${(nextCritical + 1) / 2})",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ChessVoiceColors.AccentGold
                                    )
                                }
                            }
                        }

                        // Visor de jugadas en 2 columnas con badges de color (AUT-CHESSVOICE-17)
                        val pairs = analysisState.sanMoves.chunked(2)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            pairs.chunked(2).forEachIndexed { rowIdx, rowPairs ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowPairs.forEachIndexed { colIdx, pair ->
                                        val moveNum = rowIdx * 2 + colIdx + 1
                                        val wPly = (moveNum - 1) * 2 + 1
                                        val bPly = moveNum * 2
                                        val wEntry = review?.entryForPly(wPly)
                                        val bEntry = review?.entryForPly(bPly)
                                        val targetPly = bPly.coerceAtMost(analysisState.sanMoves.size)
                                        val active = analysisState.currentPly in wPly..bPly
                                        Surface(
                                            color = if (active) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.SurfaceElevated,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .border(
                                                    1.dp,
                                                    if (active) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable { onStepAnalysisPly(targetPly) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "$moveNum.",
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp,
                                                    color = ChessVoiceColors.TextSecondary
                                                )
                                                Text(
                                                    text = pair[0],
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp,
                                                    color = if (analysisState.currentPly == wPly) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
                                                    modifier = Modifier.clickable { onStepAnalysisPly(wPly) }
                                                )
                                                if (wEntry != null) {
                                                    Box(
                                                        modifier = Modifier.size(15.dp).clip(CircleShape).background(Color(wEntry.classification.argbHex)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(wEntry.classification.symbol, color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.ExtraBold)
                                                    }
                                                }
                                                if (pair.size == 2) {
                                                    Text(
                                                        text = pair[1],
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 11.sp,
                                                        color = if (analysisState.currentPly == bPly) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
                                                        modifier = Modifier.clickable { onStepAnalysisPly(bPly) }
                                                    )
                                                    if (bEntry != null) {
                                                        Box(
                                                            modifier = Modifier.size(15.dp).clip(CircleShape).background(Color(bEntry.classification.argbHex)),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(bEntry.classification.symbol, color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.ExtraBold)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (rowPairs.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            } else {
                // Lista de partidas guardadas reales
                for (rec in savedGames) {
                    val profile = BuiltInPersonalities.findById(rec.snapshot.personalityId)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OpponentPortrait(profile = profile, size = 44.dp, circular = true)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        rec.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ChessVoiceColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${rec.moveCount} semijugadas · ${rec.resultLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChessVoiceColors.TextSecondary
                                    )
                                }
                                IconButton(onClick = { onDeleteSavedGame(rec.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = ChessVoiceColors.ErrorCoral)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onResumeSavedGame(rec) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                                ) {
                                    Text("Continuar", color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onSelectForAnalysis(rec)
                                        selectedTab = 1
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Analizar", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { onSharePgn(rec.pgn, rec.title) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "PGN", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        ChessVoiceBottomNavBar(
            currentScreen = AppScreen.HISTORY,
            onNavigate = onNavigateTab
        )
    }
}

@Composable
private fun HistoryTabPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) ChessVoiceColors.SurfaceElevated else Color.Transparent)
            .border(
                if (selected) 1.dp else 0.dp,
                if (selected) ChessVoiceColors.AccentGold else Color.Transparent,
                RoundedCornerShape(9.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun ReplayStepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.padding(vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = label, tint = ChessVoiceColors.TextPrimary, modifier = Modifier.size(18.dp))
            Text(label, fontSize = 10.sp, color = ChessVoiceColors.TextSecondary)
        }
    }
}

@Composable
private fun AutoGameSummaryCard(
    summary: PgnGameSummary,
    onShareSummaryAndPgn: () -> Unit
) {
    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Resumen PGN",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.AccentGold
                )
                Text(
                    text = summary.resultLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.AccentEmerald
                )
            }
            Text(
                text = "Apertura: ${summary.openingDisplay}",
                style = MaterialTheme.typography.bodySmall,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Jugadas: ${summary.fullMoveCount} (${summary.plyCount} semijugadas) · Capturas: ${summary.capturesCount} · Jaques: ${summary.checksCount}",
                style = MaterialTheme.typography.labelSmall,
                color = ChessVoiceColors.TextSecondary
            )
            Text(
                text = "Fase / final: ${summary.phaseOrEndgameLabel}" +
                    if (summary.castlingCount > 0 || summary.promotionsCount > 0) {
                        " · Enroques: ${summary.castlingCount} · Coronaciones: ${summary.promotionsCount}"
                    } else "",
                style = MaterialTheme.typography.labelSmall,
                color = ChessVoiceColors.TextSecondary
            )
            OutlinedButton(
                onClick = onShareSummaryAndPgn,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().height(34.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Compartir resumen + PGN", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ReviewSummaryCard(
    summary: GameReviewSummary,
    currentPly: Int,
    onSelectPly: (Int) -> Unit
) {
    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccuracyBox("Blancas", summary.whiteAccuracy, Modifier.weight(1f))
                AccuracyBox("Negras", summary.blackAccuracy, Modifier.weight(1f))
            }
            val totalAcc = (summary.whiteAccuracy + summary.blackAccuracy).coerceAtLeast(1.0)
            val whiteShare = (summary.whiteAccuracy / totalAcc).toFloat().coerceIn(0.1f, 0.9f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(ChessVoiceColors.SurfaceHighlight)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(whiteShare)
                        .height(6.dp)
                        .background(ChessVoiceColors.AccentEmerald)
                )
            }

            // Contadores compactos por símbolo con badges vectoriales propios (AUT-89)
            val displayCats = listOf(
                MoveClassification.BRILLIANT,
                MoveClassification.GREAT,
                MoveClassification.BEST,
                MoveClassification.EXCELLENT,
                MoveClassification.GOOD,
                MoveClassification.BOOK,
                MoveClassification.INACCURACY,
                MoveClassification.MISTAKE,
                MoveClassification.BLUNDER,
                MoveClassification.MISS
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (cat in displayCats) {
                    val wc = summary.whiteCounts[cat] ?: 0
                    val bc = summary.blackCounts[cat] ?: 0
                    Surface(
                        color = ChessVoiceColors.Surface,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.border(1.dp, Color(cat.argbHex).copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            com.chessvoice.app.ui.components.MoveReviewBadge(
                                classification = cat,
                                size = 18.dp,
                                animatePop = false
                            )
                            Text("$wc/$bc", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = ChessVoiceColors.TextPrimary)
                        }
                    }
                }
            }

            // Gráfica de evaluación interactiva con puntos críticos (tocar salta a la jugada)
            val points = summary.evalPointsWhiteCp
            if (points.size >= 2) {
                val dotMarkers = remember(summary.entries) {
                    val marked = setOf(
                        MoveClassification.BRILLIANT,
                        MoveClassification.GREAT,
                        MoveClassification.MISTAKE,
                        MoveClassification.BLUNDER,
                        MoveClassification.MISS
                    )
                    summary.entries
                        .filter { it.classification in marked }
                        .map { it.ply to Color(it.classification.argbHex) }
                }
                EvalChart(
                    evalPointsCp = points,
                    currentPly = currentPly,
                    dotMarkers = dotMarkers,
                    onSelectPly = onSelectPly
                )
            }
        }
    }
}

@Composable
private fun AccuracyBox(label: String, accuracy: Double, modifier: Modifier = Modifier) {
    val color = when {
        accuracy >= 85.0 -> ChessVoiceColors.AccentEmerald
        accuracy >= 65.0 -> ChessVoiceColors.AccentGold
        else -> ChessVoiceColors.ErrorCoral
    }
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, fontSize = 11.sp, color = ChessVoiceColors.TextSecondary)
                Text(String.format(Locale.US, "%.1f%%", accuracy), fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
            }
            LinearProgressIndicator(
                progress = { (accuracy / 100.0).toFloat().coerceIn(0f, 1f) },
                color = color,
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
            )
        }
    }
}

@Composable
private fun EvalChart(
    evalPointsCp: List<Int>,
    currentPly: Int,
    dotMarkers: List<Pair<Int, Color>> = emptyList(),
    onSelectPly: (Int) -> Unit
) {
    val lineColor = ChessVoiceColors.AccentGold
    val midColor = ChessVoiceColors.Divider
    val cursorColor = ChessVoiceColors.AccentBlue
    val fillAbove = Color(0xFF81B64C).copy(alpha = 0.22f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ChessVoiceColors.Surface)
            .pointerInput(evalPointsCp.size) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val idx = (frac * (evalPointsCp.size - 1)).toInt().coerceIn(0, evalPointsCp.size - 1)
                    onSelectPly(idx)
                }
            }
    ) {
        val midY = size.height / 2f
        val stepX = size.width / (evalPointsCp.size - 1).coerceAtLeast(1)
        val path = Path()
        val areaPath = Path().apply { moveTo(0f, midY) }
        evalPointsCp.forEachIndexed { i, cp ->
            val x = i * stepX
            val norm = (cp.coerceIn(-800, 800) / 800f)
            val y = midY - norm * (size.height * 0.44f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            areaPath.lineTo(x, y)
        }
        areaPath.lineTo(size.width, midY)
        areaPath.close()
        drawPath(areaPath, color = fillAbove)
        drawLine(midColor, Offset(0f, midY), Offset(size.width, midY), strokeWidth = 1.5f)
        drawPath(path, color = lineColor, style = Stroke(width = 3f))
        // Puntos de color en jugadas críticas (!!, !, ?, ??, ×)
        dotMarkers.forEach { (ply, dotColor) ->
            val idx = ply.coerceIn(0, evalPointsCp.size - 1)
            val dx = idx * stepX
            val dy = midY - (evalPointsCp[idx].coerceIn(-800, 800) / 800f) * (size.height * 0.44f)
            drawCircle(Color.White, radius = 5f, center = Offset(dx, dy))
            drawCircle(dotColor, radius = 3.8f, center = Offset(dx, dy))
        }
        val clampedIdx = currentPly.coerceIn(0, evalPointsCp.size - 1)
        val cx = clampedIdx * stepX
        val cy = midY - (evalPointsCp[clampedIdx].coerceIn(-800, 800) / 800f) * (size.height * 0.44f)
        drawLine(cursorColor.copy(alpha = 0.7f), Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 2f)
        drawCircle(cursorColor, radius = 5.5f, center = Offset(cx, cy))
    }
}
