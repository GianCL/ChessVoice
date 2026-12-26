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
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.TacticsUiState
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.LichessInsetDivider
import com.chessvoice.app.ui.components.LichessListRow
import com.chessvoice.app.ui.components.LichessListSection
import com.chessvoice.app.ui.components.LichessSectionHeader
import com.chessvoice.app.ui.components.LocalBoardBackdropPalette
import com.chessvoice.app.ui.components.PuzzlePacksHubSection
import com.chessvoice.app.ui.components.resolveBoardThemeHarmony
import com.chessvoice.app.ui.components.resolveHarmonizedChromeColors
import com.chessvoice.app.ui.components.resolveOuterCoordTextColor
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BoardBorderStyle
import com.chessvoice.core.data.BuiltInTacticsPack
import com.chessvoice.core.data.TacticsDifficulty
import com.chessvoice.core.data.TacticsPuzzle
import com.chessvoice.core.engine.PuzzlePackManifestEntry
import com.chessvoice.core.engine.PuzzlePackState
import com.chessvoice.core.engine.StormMode
import androidx.compose.ui.unit.sp

/**
 * Pestaña «Ejercicios» inspirada directamente en Lichess Mobile:
 * - ListSection superior con modalidades tácticas operativas.
 * - Tarjetas de vista previa con tableros reales en miniatura (FEN real del motor de reglas).
 */
@Composable
fun TacticsHubScreen(
    tacticsState: TacticsUiState,
    preferences: AppPreferences,
    onOpenDifficulty: (TacticsDifficulty?) -> Unit,
    onOpenPuzzleById: (String) -> Unit,
    onOpenStats: () -> Unit,
    onNavigateTab: (AppScreen) -> Unit,
    onOpenDinoTactics: () -> Unit = {},
    onOpenPuzzleStorm: () -> Unit = {},
    puzzlePackEntries: List<PuzzlePackManifestEntry> = emptyList(),
    puzzlePackStates: Map<String, PuzzlePackState> = emptyMap(),
    onDownloadPuzzlePack: (String) -> Unit = {},
    onCancelPuzzlePack: (String) -> Unit = {},
    onDeletePuzzlePack: (String) -> Unit = {},
    onPlayPuzzlePack: (PuzzlePackManifestEntry, StormMode) -> Unit = { _, _ -> },
    onSpeakText: ((String) -> Unit)? = null
) {
    val palette = preferences.toBoardPalette()
    val themesData = com.chessvoice.app.ui.components.rememberLocalTacticsThemesData()
    var adaptiveThemeDifficulty by remember { mutableStateOf(true) }
    var activeThemePractice by remember {
        mutableStateOf<Pair<com.chessvoice.core.data.TacticsThemeEntry, List<com.chessvoice.core.data.SupplementaryTacticPuzzle>>?>(null)
    }

    activeThemePractice?.let { (themeEntry, pool) ->
        com.chessvoice.app.ui.components.ThemePuzzlePracticeDialog(
            theme = themeEntry,
            pool = pool,
            adaptiveEnabled = adaptiveThemeDifficulty,
            initialRating = tacticsState.progress.tacticalRating,
            boardPalette = palette,
            pieceSet = preferences.pieceSet,
            boardSoundsEnabled = preferences.boardSoundsEnabled,
            soundVolume = preferences.soundEffectsVolume,
            hapticEnabled = preferences.hapticFeedbackEnabled,
            onSpeakText = onSpeakText,
            onDismiss = { activeThemePractice = null }
        )
    }
    val hubChrome = resolveHarmonizedChromeColors(
        baseSurface = ChessVoiceColors.Surface,
        baseBorder = ChessVoiceColors.Divider,
        baseNavBg = ChessVoiceColors.NavBarBackground,
        baseNavIndicator = ChessVoiceColors.NavIndicator,
        backdrop = LocalBoardBackdropPalette.current,
        isDark = ChessVoiceColors.current.isDark
    )
    val progress = tacticsState.progress
    val totalCount = BuiltInTacticsPack.puzzles.size
    val solvedCount = progress.solvedPuzzleIds.size

    val nextUnsolved = remember(progress.solvedPuzzleIds) {
        BuiltInTacticsPack.puzzles.firstOrNull { it.id !in progress.solvedPuzzleIds }
            ?: BuiltInTacticsPack.puzzles.first()
    }
    val secondaryPreview = remember(nextUnsolved.id) {
        BuiltInTacticsPack.puzzles.firstOrNull {
            it.id != nextUnsolved.id && it.difficulty == TacticsDifficulty.INTERMEDIO
        } ?: BuiltInTacticsPack.puzzles.last()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        // Cabecera limpia
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Ejercicios",
                style = MaterialTheme.typography.headlineMedium,
                color = ChessVoiceColors.TextPrimary
            )
            Surface(
                color = hubChrome.surface,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.border(1.dp, hubChrome.border.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${progress.tacticalRating} Elo",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.AccentGold
                    )
                    Text("·", color = ChessVoiceColors.TextSecondary)
                    Text(
                        text = "$solvedCount/$totalCount",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.TextSecondary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Bloque principal de modalidades (100 % operativas)
            LichessListSection {
                LichessListRow(
                    title = "Dino Tácticas · Competitivo y Ranking",
                    subtitle = "167 tareas PGN reales (8,434 ejercicios) · 3 vidas sin pistas",
                    icon = Icons.Default.Extension,
                    iconTint = ChessVoiceColors.AccentGold,
                    trailingText = "Nuevo",
                    onClick = onOpenDinoTactics
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Puzzle Storm · 3 minutos",
                    subtitle = "Contrarreloj con combos (+3/+5/+7/+10 s) y error -10 s",
                    icon = Icons.Default.LocalFireDepartment,
                    iconTint = ChessVoiceColors.ErrorCoral,
                    trailingText = "03:00",
                    onClick = onOpenPuzzleStorm
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Entrenamiento progresivo",
                    subtitle = "Resuelve ejercicios ordenados desde mates básicos hasta combinaciones",
                    icon = Icons.Default.Extension,
                    iconTint = ChessVoiceColors.AccentBlue,
                    trailingText = "$solvedCount/$totalCount",
                    onClick = { onOpenDifficulty(null) }
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Nivel básico e intermedio",
                    subtitle = "Mates del pasillo, horquillas, clavadas y ataques descubiertos",
                    icon = Icons.Default.School,
                    iconTint = ChessVoiceColors.AccentEmerald,
                    onClick = { onOpenDifficulty(TacticsDifficulty.BASICO) }
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Reto avanzado y experto",
                    subtitle = "Desviación, sacrificio de atracción y mates en dos jugadas",
                    icon = Icons.Default.Bolt,
                    iconTint = ChessVoiceColors.AccentGold,
                    onClick = { onOpenDifficulty(TacticsDifficulty.AVANZADO) }
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Tácticas por voz en español",
                    subtitle = "Resuelve dictando la jugada ganadora sin tocar la pantalla",
                    icon = Icons.Default.GraphicEq,
                    iconTint = ChessVoiceColors.AccentCyan,
                    onClick = { onOpenDifficulty(null) }
                )
                LichessInsetDivider()
                LichessListRow(
                    title = "Panel de progreso real",
                    subtitle = "Racha actual: ${progress.currentStreak} · Mejor racha: ${progress.bestStreak}",
                    icon = Icons.Default.BarChart,
                    iconTint = ChessVoiceColors.TextSecondary,
                    onClick = onOpenStats
                )
            }

            // Sección «Temas tácticos (Recomendado + 10 categorías)» (AUT-91)
            com.chessvoice.app.ui.components.TacticsThemesHubSection(
                data = themesData,
                adaptiveEnabled = adaptiveThemeDifficulty,
                onToggleAdaptive = { adaptiveThemeDifficulty = it },
                onSelectTheme = { entry, pool -> activeThemePractice = entry to pool }
            )

            // Sección «Packs descargables (Lichess CC0)» A LA VISTA (cero menús escondidos)
            if (puzzlePackEntries.isNotEmpty()) {
                PuzzlePacksHubSection(
                    entries = puzzlePackEntries,
                    states = puzzlePackStates,
                    chromeSurface = hubChrome.surface,
                    chromeBorder = hubChrome.border,
                    onDownload = onDownloadPuzzlePack,
                    onCancel = onCancelPuzzlePack,
                    onDelete = onDeletePuzzlePack,
                    onPlayPack = onPlayPuzzlePack
                )
            }

            // Sección «Entrenador de táctica» con tableros en miniatura reales (estilo Lichess Mobile)
            LichessSectionHeader(title = "Entrenador de táctica de ajedrez")

            TacticPreviewCard(
                headerTitle = "Siguiente ejercicio · ${nextUnsolved.title}",
                subtitle = "${nextUnsolved.theme} · ${nextUnsolved.difficulty.displayName} (~${nextUnsolved.rating} Elo)",
                puzzle = nextUnsolved,
                palette = palette,
                preferences = preferences,
                badgeIcon = Icons.Default.LocalFireDepartment,
                badgeTint = ChessVoiceColors.AccentGold,
                onClick = { onOpenPuzzleById(nextUnsolved.id) }
            )

            TacticPreviewCard(
                headerTitle = "Práctica táctica · ${secondaryPreview.title}",
                subtitle = "${secondaryPreview.theme} · ${secondaryPreview.difficulty.displayName} (~${secondaryPreview.rating} Elo)",
                puzzle = secondaryPreview,
                palette = palette,
                preferences = preferences,
                badgeIcon = Icons.Default.Extension,
                badgeTint = ChessVoiceColors.AccentBlue,
                onClick = { onOpenPuzzleById(secondaryPreview.id) }
            )

            Spacer(modifier = Modifier.height(8.dp))
        }

        ChessVoiceBottomNavBar(
            currentScreen = AppScreen.TACTICS_HUB,
            onNavigate = onNavigateTab
        )
    }
}

@Composable
private fun TacticPreviewCard(
    headerTitle: String,
    subtitle: String,
    puzzle: TacticsPuzzle,
    palette: com.chessvoice.app.ui.theme.BoardPalette,
    preferences: AppPreferences,
    badgeIcon: androidx.compose.ui.graphics.vector.ImageVector,
    badgeTint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    val previewBoard = remember(puzzle.fen) {
        ChessBoard.fromFen(puzzle.fen).getOrElse { ChessBoard.initial() }
    }
    val flipped = previewBoard.sideToMove == ChessColor.BLACK
    val sideLabel = if (previewBoard.sideToMove == ChessColor.WHITE) "Juegan las blancas" else "Juegan las negras"
    val harmony = remember(palette) { resolveBoardThemeHarmony(palette) }
    val borderStyle = preferences.resolvedBorderStyle()
    val cardChrome = resolveHarmonizedChromeColors(
        baseSurface = ChessVoiceColors.Surface,
        baseBorder = ChessVoiceColors.Divider,
        baseNavBg = ChessVoiceColors.NavBarBackground,
        baseNavIndicator = ChessVoiceColors.NavIndicator,
        backdrop = LocalBoardBackdropPalette.current,
        isDark = ChessVoiceColors.current.isDark
    )
    val frameOuterRadius = when (borderStyle) {
        BoardBorderStyle.SOLID -> 8.dp
        BoardBorderStyle.DOUBLE_BEVEL -> 10.dp
        BoardBorderStyle.SOFT_TACTILE -> 14.dp
    }
    val frameBorderWidth = when (borderStyle) {
        BoardBorderStyle.SOLID -> 1.5.dp
        BoardBorderStyle.DOUBLE_BEVEL -> 2.dp
        BoardBorderStyle.SOFT_TACTILE -> 2.5.dp
    }
    val miniCoordColor = remember(harmony.frameBackground) { resolveOuterCoordTextColor(harmony.frameBackground) }

    Surface(
        color = cardChrome.surface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, cardChrome.border.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .clip(RoundedCornerShape(frameOuterRadius))
                    .background(harmony.frameBackground)
                    .border(frameBorderWidth, harmony.frameBorder, RoundedCornerShape(frameOuterRadius))
                    .padding(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = if (preferences.showCoordinates) 9.dp else 0.dp,
                            bottom = if (preferences.showCoordinates) 9.dp else 0.dp
                        )
                        .clip(RoundedCornerShape(4.dp))
                ) {
                    ChessBoardView(
                        board = previewBoard,
                        palette = palette,
                        pieceSet = preferences.pieceSet,
                        flipped = flipped,
                        selectedSquare = null,
                        legalTargets = emptySet(),
                        lastMove = null,
                        showCoordinates = false,
                        showLegalHints = false,
                        enabled = false,
                        edgeToEdge = false,
                        compactPreview = true,
                        onSquareClick = {}
                    )
                }
                if (preferences.showCoordinates) {
                    Text(
                        text = if (flipped) "1" else "8",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = miniCoordColor,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 1.dp, top = 2.dp)
                    )
                    Text(
                        text = if (flipped) "8" else "1",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = miniCoordColor,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 1.dp, bottom = 10.dp)
                    )
                    Text(
                        text = if (flipped) "h" else "a",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = miniCoordColor,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 11.dp, bottom = 0.dp)
                    )
                    Text(
                        text = if (flipped) "a" else "h",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = miniCoordColor,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 2.dp, bottom = 0.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(badgeIcon, contentDescription = null, tint = badgeTint, modifier = Modifier.size(15.dp))
                    Text(
                        text = sideLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = ChessVoiceColors.TextPrimary
                    )
                }
            }
        }
    }
}
