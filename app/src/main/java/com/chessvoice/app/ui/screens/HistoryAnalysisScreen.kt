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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.LastPage
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FirstPage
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.chessvoice.core.data.SavedGameRecord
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
    onSharePgn: (String, String) -> Unit,
    onNavigateTab: (AppScreen) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(if (analysisState.record != null) 1 else 0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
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

                        // Evaluación REAL de Stockfish NNUE (nunca fija ni inventada)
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
                            else -> "Posición finalizada"
                        }
                        val barFraction = when {
                            analysisState.evalMateWhite != null -> if (analysisState.evalMateWhite > 0) 0.96f else 0.04f
                            analysisState.evalCentipawnsWhite != null ->
                                (0.5f + (analysisState.evalCentipawnsWhite / 1000f)).coerceIn(0.05f, 0.95f)
                            else -> 0.5f
                        }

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
                                        .fillMaxWidth(barFraction)
                                        .height(8.dp)
                                        .background(ChessVoiceColors.TextPrimary)
                                )
                            }
                        }
                        analysisState.evalBestMoveSan?.let { best ->
                            Text(
                                text = "Mejor sugerencia en esta posición: $best",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = ChessVoiceColors.AccentEmerald
                            )
                        }

                        // Tablero real de reproducción
                        ChessBoardView(
                            board = analysisState.board,
                            palette = preferences.boardTheme.toBoardPalette(),
                            pieceSet = preferences.pieceSet,
                            flipped = rec.snapshot.boardFlipped,
                            selectedSquare = null,
                            legalTargets = emptySet(),
                            lastMove = analysisState.lastMove,
                            showCoordinates = preferences.showCoordinates,
                            showLegalHints = false,
                            enabled = false,
                            onSquareClick = {}
                        )

                        // Controles de paso a paso
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReplayStepButton(Icons.Default.FirstPage, "Inicio", { onStepAnalysisPly(0) }, Modifier.weight(1f))
                            ReplayStepButton(Icons.Default.ChevronLeft, "Anterior", { onStepAnalysisPly(analysisState.currentPly - 1) }, Modifier.weight(1f))
                            ReplayStepButton(Icons.Default.ChevronRight, "Siguiente", { onStepAnalysisPly(analysisState.currentPly + 1) }, Modifier.weight(1f))
                            ReplayStepButton(Icons.AutoMirrored.Filled.LastPage, "Final", { onStepAnalysisPly(analysisState.sanMoves.size) }, Modifier.weight(1f))
                        }

                        // Visor de jugadas en 2 columnas
                        val pairs = analysisState.sanMoves.chunked(2)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            pairs.chunked(2).forEachIndexed { rowIdx, rowPairs ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowPairs.forEachIndexed { colIdx, pair ->
                                        val moveNum = rowIdx * 2 + colIdx + 1
                                        val targetPly = (moveNum * 2).coerceAtMost(analysisState.sanMoves.size)
                                        val active = analysisState.currentPly in ((moveNum - 1) * 2 + 1)..(moveNum * 2)
                                        val label = if (pair.size == 2) "$moveNum. ${pair[0]} ${pair[1]}" else "$moveNum. ${pair[0]}"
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
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontFamily = FontFamily.Monospace,
                                                color = if (active) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                            )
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
