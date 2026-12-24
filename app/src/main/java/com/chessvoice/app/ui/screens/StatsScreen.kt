package com.chessvoice.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.TacticsProgress
import com.chessvoice.core.data.UserTrainingStats
import com.chessvoice.core.personalities.BuiltInPersonalities

@Composable
fun StatsScreen(
    stats: UserTrainingStats,
    tacticsProgress: TacticsProgress,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onNavigateTab: (AppScreen) -> Unit
) {
    // Periodo: 0 = 7 días, 1 = 30 días, 2 = Todo
    var periodIdx by remember { mutableIntStateOf(2) }
    val filtered = remember(stats, periodIdx) {
        val now = System.currentTimeMillis()
        when (periodIdx) {
            0 -> stats.filteredSince(now - 7L * 24L * 3600L * 1000L)
            1 -> stats.filteredSince(now - 30L * 24L * 3600L * 1000L)
            else -> stats
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Text("Estadísticas", style = MaterialTheme.typography.headlineSmall, color = ChessVoiceColors.TextPrimary, modifier = Modifier.weight(1f))
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            ) {
                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(ChessVoiceColors.AccentEmerald))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Datos reales", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Filtro de periodo
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("7 días", "30 días", "Todo").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = periodIdx == idx,
                        onClick = { periodIdx = idx },
                        label = { Text(label, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3 KPIs reales
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatKpiCard(
                    value = filtered.currentEstimatedElo?.toString() ?: "—",
                    subtitle = "Elo estimado",
                    accent = ChessVoiceColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    value = filtered.winRatePercent?.let { "$it %" } ?: "—",
                    subtitle = "Victorias",
                    accent = ChessVoiceColors.AccentEmerald,
                    modifier = Modifier.weight(1f)
                )
                StatKpiCard(
                    value = "${tacticsProgress.bestStreak}",
                    subtitle = "Mejor racha",
                    accent = ChessVoiceColors.AccentGold,
                    modifier = Modifier.weight(1f)
                )
            }

            // Evolución de nivel real
            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Evolución de Elo estimado", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                    val series = filtered.eloHistory
                    if (series.size < 2) {
                        Text(
                            text = "Sin suficientes partidas finalizadas en este periodo para trazar la curva (se requieren al menos 2 partidas completas).",
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    } else {
                        val lineEmerald = ChessVoiceColors.AccentEmerald
                        val lineGold = ChessVoiceColors.AccentGold
                        val gridColor = ChessVoiceColors.Divider
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                        ) {
                            val minVal = (series.minOrNull() ?: 800) - 40
                            val maxVal = (series.maxOrNull() ?: 1200) + 40
                            val span = (maxVal - minVal).coerceAtLeast(100).toFloat()
                            for (i in 0..3) {
                                val y = size.height * i / 3f
                                drawLine(gridColor.copy(alpha = 0.4f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                            }
                            val path = Path()
                            series.forEachIndexed { idx, elo ->
                                val x = size.width * idx / (series.lastIndex.coerceAtLeast(1))
                                val y = size.height - ((elo - minVal) / span) * size.height
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                brush = Brush.horizontalGradient(listOf(lineEmerald, lineGold)),
                                style = Stroke(width = 5f, cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            }

            // Balance de resultados real
            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Balance de resultados", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                        Text("${filtered.totalGames} partidas", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, color = ChessVoiceColors.TextSecondary)
                    }
                    if (filtered.totalGames == 0) {
                        Text(
                            "Aún no hay partidas finalizadas en este periodo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    } else {
                        val total = filtered.totalGames.toFloat()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (filtered.wins > 0) Box(Modifier.weight(filtered.wins / total).height(10.dp).background(ChessVoiceColors.AccentEmerald))
                            if (filtered.draws > 0) Box(Modifier.weight(filtered.draws / total).height(10.dp).background(ChessVoiceColors.TextSecondary))
                            if (filtered.losses > 0) Box(Modifier.weight(filtered.losses / total).height(10.dp).background(ChessVoiceColors.ErrorCoral))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${filtered.wins} Victorias", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.AccentEmerald)
                            Text("${filtered.draws} Tablas", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
                            Text("${filtered.losses} Derrotas", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.ErrorCoral)
                        }
                    }
                }
            }

            // Entrenamiento por voz y tablero físico (datos reales acumulados)
            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Entrenamiento por voz y tablero físico", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val voiceAccText = stats.voiceAccuracyPercent?.let { "$it %" } ?: "Sin datos"
                        Surface(
                            color = ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Mic, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(voiceAccText, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace, color = ChessVoiceColors.TextPrimary)
                                    Text("Precisión de voz", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
                                }
                            }
                        }

                        val mins = (stats.physicalBoardTrainingMs / 60_000L).toInt()
                        val timeText = when {
                            mins <= 0 -> "0 min"
                            mins < 60 -> "$mins min"
                            else -> "${mins / 60} h ${mins % 60} min"
                        }
                        Surface(
                            color = ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.GridOn, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(timeText, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace, color = ChessVoiceColors.TextPrimary)
                                    Text("Tablero físico", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
                                }
                            }
                        }
                    }

                    // Desglose separado de errores de ajedrez vs reconocimiento de voz y tiempo a ciegas
                    val blindfoldMins = (stats.blindfoldTrainingMs / 60_000L).toInt()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            color = ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("${stats.voiceChessErrors}", style = MaterialTheme.typography.titleSmall, fontFamily = FontFamily.Monospace, color = ChessVoiceColors.AccentGold)
                                Text("Errores ajedrez", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
                            }
                        }
                        Surface(
                            color = ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("${stats.voiceRecognitionErrors}", style = MaterialTheme.typography.titleSmall, fontFamily = FontFamily.Monospace, color = ChessVoiceColors.AccentCyan)
                                Text("Errores voz", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
                            }
                        }
                        Surface(
                            color = ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("$blindfoldMins min", style = MaterialTheme.typography.titleSmall, fontFamily = FontFamily.Monospace, color = ChessVoiceColors.AccentEmerald)
                                Text("A ciegas", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
                            }
                        }
                    }
                }
            }

            // Rival más enfrentado (solo si existen partidas reales)
            val topOppId = filtered.mostFacedPersonalityId
            if (topOppId != null) {
                val opp = BuiltInPersonalities.findById(topOppId)
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OpponentPortrait(profile = opp, size = 46.dp, circular = true, highlighted = true)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val oppTier = com.chessvoice.core.engine.DifficultyLevels30.closestForElo(opp.targetElo)
                            Text("Rival más enfrentado", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
                            Text(oppTier.avatarName, style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                            Text("${oppTier.displayLabel} · ${oppTier.tierNameEs}", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.AccentGold)
                        }
                        OutlinedButton(onClick = onOpenHistory, shape = RoundedCornerShape(10.dp)) {
                            Text("Historial", fontSize = 12.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        ChessVoiceBottomNavBar(
            currentScreen = AppScreen.STATS,
            onNavigate = onNavigateTab
        )
    }
}

@Composable
private fun StatKpiCard(
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace, color = accent, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
        }
    }
}
