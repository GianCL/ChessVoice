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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.personalities.OpeningGuideEntry
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.LichessInsetDivider
import com.chessvoice.app.ui.components.LichessListRow
import com.chessvoice.app.ui.components.LichessListSection
import com.chessvoice.app.ui.components.LichessSectionHeader
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.learn.LearningModuleRegistry
import com.chessvoice.app.ui.learn.LearningTrackId
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.AcademyCatalog
import com.chessvoice.core.data.AcademyProgressState
import com.chessvoice.core.data.CoachProgressState
import com.chessvoice.core.engine.CoachRecommendation
import com.chessvoice.core.engine.DifficultyLevels30
import com.chessvoice.core.personalities.BuiltInPersonalities
import com.chessvoice.core.personalities.PersonalityProfile
import java.util.Locale

/**
 * Pestaña «Aprender» inspirada en Lichess Mobile:
 * - Respaldada por `LearningModuleRegistry` (arquitectura lista para futuras lecciones desde cero,
 *   cálculo, aperturas, finales, profesor IA y cámara).
 * - Muestra ÚNICAMENTE funciones 100 % operativas en la aplicación publicada.
 */
@Composable
fun LearnScreen(
    onOpenCoordinates: () -> Unit,
    onOpenPhysicalBoard: () -> Unit,
    onOpenAnalysis: () -> Unit,
    onOpenOpponents: () -> Unit,
    onSelectOpponentForStudy: (PersonalityProfile) -> Unit,
    onNavigateTab: (AppScreen) -> Unit,
    openingGuideEntries: List<OpeningGuideEntry> = emptyList(),
    coachProgress: CoachProgressState = CoachProgressState(),
    coachRecommendation: CoachRecommendation? = null,
    onSelectRecommendedDino: (Int) -> Unit = {},
    onSpeakCoachSummary: () -> Unit = {},
    academyProgress: AcademyProgressState = AcademyProgressState(),
    recommendedAcademyModuleId: String? = null,
    onOpenAcademyModule: (String) -> Unit = {},
    onOpenDinoTactics: () -> Unit = {},
    onOpenBeginnerLearn: () -> Unit = {},
    useOnlineAnalysisAssist: Boolean = false
) {
    val operational = remember { LearningModuleRegistry.operationalModules() }
    val learnContext = androidx.compose.ui.platform.LocalContext.current
    val beginnerProgress = remember(learnContext) {
        com.chessvoice.core.data.BeginnerLearnProgressStore(
            java.io.File(learnContext.filesDir, "beginner_learn_v1.json")
        ).load()
    }
    var mastersResult by remember { mutableStateOf<com.chessvoice.app.core.engine.ExplorerMastersResult?>(null) }
    var mastersLoading by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(useOnlineAnalysisAssist) {
        if (!useOnlineAnalysisAssist) {
            mastersResult = null
            return@LaunchedEffect
        }
        mastersLoading = true
        mastersResult = com.chessvoice.app.core.engine.LichessExplorerClient.fetchMasters(
            fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            enabled = true
        )
        mastersLoading = false
    }
    var showOpeningsBrowser by remember { mutableStateOf(true) }
    var openingQuery by remember { mutableStateOf("") }
    var openingSideFilter by remember { mutableStateOf<String?>(null) }
    val lichessOpenings = com.chessvoice.app.core.personalities.rememberLichessOpenings()
    var ecoQuery by remember { mutableStateOf("") }
    var ecoVolumeFilter by remember { mutableStateOf<String?>(null) }
    val ecoResults = remember(lichessOpenings, ecoQuery, ecoVolumeFilter) {
        lichessOpenings.search(query = ecoQuery, ecoPrefix = ecoVolumeFilter, limit = 40)
    }
    val filteredOpenings = remember(openingGuideEntries, openingQuery, openingSideFilter) {
        val q = openingQuery.trim().lowercase()
        openingGuideEntries.filter { entry ->
            val sideOk = openingSideFilter == null || entry.side == openingSideFilter
            val textOk = q.isEmpty() ||
                entry.nameEs.lowercase().contains(q) ||
                entry.eco.lowercase().contains(q) ||
                entry.summaryEs.lowercase().contains(q) ||
                entry.planEs.lowercase().contains(q)
            sideOk && textOk
        }
    }
    val featuredStyles = remember {
        listOf(
            BuiltInPersonalities.PRINCIPIANTE,
            BuiltInPersonalities.ATACANTE,
            BuiltInPersonalities.DEFENSIVO,
            BuiltInPersonalities.POSICIONAL,
            BuiltInPersonalities.MAESTRO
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
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Aprender",
                style = MaterialTheme.typography.headlineMedium,
                color = ChessVoiceColors.TextPrimary
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Acceso destacado a Academia «Desde Cero» (3 módulos · captura de estrellas, AUT-91)
            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.AccentEmerald.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenBeginnerLearn)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.School, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Desde Cero · Aprende jugando", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextPrimary)
                        Text(
                            "3 módulos · ${beginnerProgress.totalStars()}/${beginnerProgress.maxPossibleStars()} ★ · Piezas, fundamentos y reglas",
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                    OutlinedButton(onClick = onOpenBeginnerLearn, shape = RoundedCornerShape(8.dp)) {
                        Text("Entrar", fontSize = 11.sp)
                    }
                }
            }

            // Panel opcional online Lichess Explorer (Maestros) en Aprender (AUT-91)
            com.chessvoice.app.ui.components.LichessMastersExplorerCard(
                enabled = useOnlineAnalysisAssist,
                result = mastersResult,
                isLoading = mastersLoading
            )

            // Acceso destacado a Dino Tácticas (167 tareas PGN reales · 8,434 ejercicios)
            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenDinoTactics)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Analytics, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dino Tácticas · Competitivo y Ranking", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextPrimary)
                        Text("167 tareas reales (8,434 ejercicios) · 3 vidas · Entrenamiento libre", style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextSecondary)
                    }
                    OutlinedButton(onClick = onOpenDinoTactics, shape = RoundedCornerShape(8.dp)) {
                        Text("Abrir", fontSize = 11.sp)
                    }
                }
            }

            // Tarjeta destacada «Profesor de ajedrez» (100 % offline, AUT-CHESSVOICE-18)
            if (coachRecommendation != null) {
                val recDino = DifficultyLevels30.byLevel(coachRecommendation.recommendedDinoLevel)
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.AccentBlue.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.School, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(20.dp))
                                Column {
                                    Text(
                                        text = "Profesor de ajedrez (offline)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ChessVoiceColors.TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (coachProgress.totalReviewedGames == 0) {
                                            "Sin partidas revisadas aún"
                                        } else {
                                            "${coachProgress.totalReviewedGames} partida${if (coachProgress.totalReviewedGames == 1) "" else "s"} · ${coachProgress.totalUserMovesReviewed} jugadas analizadas"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChessVoiceColors.TextSecondary
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onSpeakCoachSummary,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Escuchar diagnóstico", tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Voz", fontSize = 11.sp)
                            }
                        }

                        // Precisión media y desglose por fase
                        val avgAcc = coachProgress.overallAccuracy
                        if (avgAcc != null) {
                            val accColor = when {
                                avgAcc >= 85.0 -> ChessVoiceColors.AccentEmerald
                                avgAcc >= 65.0 -> ChessVoiceColors.AccentGold
                                else -> ChessVoiceColors.ErrorCoral
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Precisión media acumulada", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
                                Text(String.format(Locale.US, "%.1f%%", avgAcc), fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accColor)
                            }
                            LinearProgressIndicator(
                                progress = { (avgAcc / 100.0).toFloat().coerceIn(0f, 1f) },
                                color = accColor,
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CoachPhaseChip("Apertura", coachProgress.openingAccuracy, Modifier.weight(1f))
                                CoachPhaseChip("Medio juego", coachProgress.middlegameAccuracy, Modifier.weight(1f))
                                CoachPhaseChip("Final", coachProgress.endgameAccuracy, Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "?! ${coachProgress.inaccuracyCount} · ? ${coachProgress.mistakeCount} · ?? ${coachProgress.blunderCount} · × ${coachProgress.missCount}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = ChessVoiceColors.TextSecondary
                                )
                                coachProgress.recentTrendDelta?.let { delta ->
                                    Text(
                                        text = String.format(Locale.US, "Tendencia %+.1f%%", delta),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = if (delta >= 0.0) ChessVoiceColors.AccentEmerald else ChessVoiceColors.ErrorCoral
                                    )
                                }
                            }
                        }

                        Surface(
                            color = ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Fortaleza: ${coachRecommendation.strengthEs}", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.AccentEmerald)
                                Text("Debilidad principal: ${coachRecommendation.weaknessEs}", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.AccentGold)
                                Text(coachRecommendation.focusTipEs, style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextPrimary)
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onSelectRecommendedDino(recDino.level) },
                                modifier = Modifier.weight(1f).height(38.dp),
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                            ) {
                                Text(
                                    "Retar: ${recDino.avatarName} (${recDino.displayElo})",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    showOpeningsBrowser = true
                                    openingQuery = coachRecommendation.recommendedOpeningKeyword
                                },
                                modifier = Modifier.height(38.dp),
                                shape = RoundedCornerShape(9.dp)
                            ) {
                                Text("Repasar", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // === ACADEMIA DE AJEDREZ (7 MÓDULOS · 100 % OFFLINE, AUT-CHESSVOICE-19) ===
            val totalAcademyLessons = AcademyCatalog.allLessons.size
            val doneAcademyLessons = academyProgress.totalCompletedLessons
            LichessSectionHeader(
                title = "Academia de ajedrez (7 módulos)",
                trailingActionLabel = "$doneAcademyLessons/$totalAcademyLessons · ★${academyProgress.unlockedBadges.size}"
            )
            LichessListSection {
                AcademyCatalog.modules.forEachIndexed { idx, mod ->
                    if (idx > 0) LichessInsetDivider()
                    val done = academyProgress.completedCountForModule(mod)
                    val total = mod.lessons.size
                    val prog = academyProgress.moduleProgressFraction(mod)
                    val isRecommended = mod.id == recommendedAcademyModuleId
                    val isPassed = mod.id in academyProgress.passedQuizModuleIds
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenAcademyModule(mod.id) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = mod.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ChessVoiceColors.TextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            if (isRecommended) {
                                Surface(
                                    color = ChessVoiceColors.AccentGoldSoft,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "Recomendado por tu Profesor",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ChessVoiceColors.AccentGold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = if (isPassed) "$done/$total ★" else "$done/$total",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (done >= total) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary
                            )
                        }
                        Text(
                            text = mod.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            progress = { prog },
                            color = if (done >= total) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentBlue,
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                        )
                    }
                }
            }

            // Módulos de entrenamiento activos hoy
            LichessListSection {
                operational.forEachIndexed { idx, mod ->
                    if (idx > 0) LichessInsetDivider()
                    val (icon, tint, action) = when (mod.id) {
                        LearningTrackId.COORDINATES_TRAINER -> Triple(
                            Icons.Default.GridOn,
                            ChessVoiceColors.AccentBlue,
                            onOpenCoordinates
                        )
                        LearningTrackId.PHYSICAL_BOARD_VOICE -> Triple(
                            Icons.Default.GraphicEq,
                            ChessVoiceColors.AccentEmerald,
                            onOpenPhysicalBoard
                        )
                        LearningTrackId.STOCKFISH_ANALYSIS_BOARD -> Triple(
                            Icons.Default.Analytics,
                            ChessVoiceColors.AccentCyan,
                            onOpenAnalysis
                        )
                        LearningTrackId.OPENING_REPERTOIRES -> Triple(
                            Icons.Default.MenuBook,
                            ChessVoiceColors.AccentEmerald,
                            { showOpeningsBrowser = !showOpeningsBrowser }
                        )
                        else -> Triple(
                            Icons.Default.Groups,
                            ChessVoiceColors.AccentGold,
                            onOpenOpponents
                        )
                    }
                    LichessListRow(
                        title = mod.title,
                        subtitle = mod.subtitle,
                        icon = icon,
                        iconTint = tint,
                        showChevron = true,
                        onClick = action
                    )
                }
            }

            // Repertorios y aperturas offline (`repertoires_v1.db` rev 2)
            if (showOpeningsBrowser && openingGuideEntries.isNotEmpty()) {
                LichessSectionHeader(
                    title = "Repertorios y aperturas (offline)",
                    trailingActionLabel = "${filteredOpenings.size} líneas"
                )
                OutlinedTextField(
                    value = openingQuery,
                    onValueChange = { openingQuery = it },
                    placeholder = { Text("Buscar Italiana, Siciliana, ECO…", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = openingSideFilter == null,
                        onClick = { openingSideFilter = null },
                        label = { Text("Todas", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = openingSideFilter == "w",
                        onClick = { openingSideFilter = "w" },
                        label = { Text("Blancas", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = openingSideFilter == "b",
                        onClick = { openingSideFilter = "b" },
                        label = { Text("Negras", fontSize = 11.sp) }
                    )
                }
                LichessListSection {
                    filteredOpenings.forEachIndexed { idx, entry ->
                        if (idx > 0) LichessInsetDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = entry.nameEs,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ChessVoiceColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    color = ChessVoiceColors.AccentBlueSoft,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "${entry.eco} · ${if (entry.side == "w") "Blancas" else "Negras"}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = ChessVoiceColors.AccentBlue,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = entry.movesSan,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = ChessVoiceColors.AccentGold
                            )
                            Text(
                                text = entry.summaryEs,
                                style = MaterialTheme.typography.bodySmall,
                                color = ChessVoiceColors.TextPrimary
                            )
                            Text(
                                text = "Plan: ${entry.planEs}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChessVoiceColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // Explorador completo de aperturas ECO (Lichess chess-openings CC0 1.0, AUT-87)
            if (showOpeningsBrowser && lichessOpenings.size > 0) {
                LichessSectionHeader(
                    title = "Base ECO Lichess (CC0 · offline)",
                    trailingActionLabel = "${lichessOpenings.size} líneas"
                )
                OutlinedTextField(
                    value = ecoQuery,
                    onValueChange = { ecoQuery = it },
                    placeholder = { Text("Buscar B90, C54, Sicilian, 1. e4 c5…", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = ecoVolumeFilter == null,
                        onClick = { ecoVolumeFilter = null },
                        label = { Text("A–E", fontSize = 11.sp) }
                    )
                    listOf("A", "B", "C", "D", "E").forEach { vol ->
                        FilterChip(
                            selected = ecoVolumeFilter == vol,
                            onClick = { ecoVolumeFilter = vol },
                            label = { Text(vol, fontSize = 11.sp) }
                        )
                    }
                }
                LichessListSection {
                    if (ecoResults.isEmpty()) {
                        Text(
                            text = "Sin coincidencias para esa búsqueda ECO.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextSecondary,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else {
                        ecoResults.forEachIndexed { idx, entry ->
                            if (idx > 0) LichessInsetDivider()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ChessVoiceColors.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = ChessVoiceColors.AccentBlueSoft,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = entry.eco,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            color = ChessVoiceColors.AccentBlue,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = entry.pgn,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                    color = ChessVoiceColors.AccentGold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Sección «Practicar contra estilos» (estilo lista «Estudiar» de Lichess Mobile)
            LichessSectionHeader(
                title = "Practicar contra estilos",
                trailingActionLabel = "Ver los 8 ›",
                onTrailingClick = onOpenOpponents
            )

            LichessListSection {
                featuredStyles.forEachIndexed { idx, profile ->
                    if (idx > 0) LichessInsetDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectOpponentForStudy(profile) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OpponentPortrait(profile = profile, size = 38.dp, circular = true)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val oppTier = com.chessvoice.core.engine.DifficultyLevels30.closestForElo(profile.targetElo)
                            Text(
                                text = "${oppTier.avatarName} · ${oppTier.displayLabel}",
                                style = MaterialTheme.typography.titleMedium,
                                color = ChessVoiceColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = oppTier.descriptionEs,
                                style = MaterialTheme.typography.bodySmall,
                                color = ChessVoiceColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${com.chessvoice.core.engine.DifficultyLevels30.closestForElo(profile.targetElo).displayElo}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.AccentGold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        ChessVoiceBottomNavBar(
            currentScreen = AppScreen.LEARN,
            onNavigate = onNavigateTab
        )
    }
}

@Composable
private fun CoachPhaseChip(label: String, accuracy: Double?, modifier: Modifier = Modifier) {
    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 10.sp, color = ChessVoiceColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = accuracy?.let { String.format(Locale.US, "%.0f%%", it) } ?: "—",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.TextPrimary
            )
        }
    }
}
