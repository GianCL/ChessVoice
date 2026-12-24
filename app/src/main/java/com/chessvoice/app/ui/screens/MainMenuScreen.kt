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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.engine.EngineRuntimeDiagnostics
import com.chessvoice.app.core.voice.AsrBackendStatus
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.GameUiState
import com.chessvoice.app.ui.TacticsUiState
import com.chessvoice.app.ui.components.AppThemeQuickDialog
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.ChessVoiceLogoMark
import com.chessvoice.app.ui.components.LichessInsetDivider
import com.chessvoice.app.ui.components.LichessListRow
import com.chessvoice.app.ui.components.LichessListSection
import com.chessvoice.app.ui.components.LichessSectionHeader
import com.chessvoice.app.ui.components.LichessStatTile
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.components.ProfileAvatarImage
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.AppThemeMode
import com.chessvoice.core.data.CloudSyncStatus
import com.chessvoice.core.data.PlayerProfileState
import com.chessvoice.core.data.SavedGameRecord
import com.chessvoice.core.data.UserTrainingStats
import com.chessvoice.core.personalities.BuiltInPersonalities

/**
 * Pantalla «Inicio» rediseñada con la jerarquía, calma visual y compacidad de Lichess Mobile:
 * - Cabecera sobria con emblema Chess Voice, indicadores reales (Stockfish NNUE / Voz ES) y cambio de tema.
 * - Fila horizontal de 5 mosaicos de métricas 100 % reales (sin datos ficticios).
 * - Tarjeta «Continuar partida» cuando existe una partida activa.
 * - Lista agrupada limpia de accesos operativos + botón flotante compacto «Jugar».
 */
@Composable
fun MainMenuScreen(
    gameState: GameUiState,
    tacticsState: TacticsUiState,
    voiceState: VoiceBridgeState,
    engineDiagnostics: EngineRuntimeDiagnostics,
    stats: UserTrainingStats,
    savedGames: List<SavedGameRecord>,
    themeMode: AppThemeMode,
    selectedAppThemeId: String = "",
    playerProfile: PlayerProfileState = PlayerProfileState(),
    cloudSyncStatus: CloudSyncStatus = CloudSyncStatus(),
    onOpenAccountSettings: () -> Unit = {},
    onOpenGoogleSignIn: () -> Unit = {},
    onSelectAppTheme: (String) -> Unit = {},
    onSyncBoardTheme: (String) -> Unit = {},
    onToggleTheme: () -> Unit,
    onResumeActiveGame: () -> Unit,
    onOpenPlaySetup: () -> Unit,
    onOpenPhysicalBoardSetup: () -> Unit,
    onOpenBlindfoldSetup: () -> Unit,
    onOpenTactics: () -> Unit,
    onOpenCoordinates: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenHistory: () -> Unit,
    onNavigateTab: (AppScreen) -> Unit
) {
    var showAppThemeDialog by remember { mutableStateOf(false) }

    if (showAppThemeDialog) {
        AppThemeQuickDialog(
            selectedThemeId = selectedAppThemeId.ifBlank { if (themeMode == AppThemeMode.LIGHT) "claro" else "clasico" },
            onSelectTheme = { id -> onSelectAppTheme(id) },
            onSyncBoardTheme = { boardId -> onSyncBoardTheme(boardId) },
            onDismiss = { showAppThemeDialog = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Cabecera clara y legible para niños
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChessVoiceLogoMark(size = 38.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reyes del Ajedrez",
                            fontSize = 22.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Entrenamiento profesional de ajedrez · Entrena como un maestro",
                            fontSize = 13.sp,
                            lineHeight = 16.5.sp,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { showAppThemeDialog = true }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = "Cambiar tema de apariencia",
                            tint = ChessVoiceColors.AccentBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // 1b. Saludo y avatar de cuenta Google / Modo invitado (AUT-CHESSVOICE-29 / AUT-35)
                val isGoogleSignedIn = playerProfile.isGoogleSessionActive(cloudSyncStatus.isSignedIn)
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.Divider.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                        .clickable {
                            if (isGoogleSignedIn) onOpenAccountSettings() else onOpenGoogleSignIn()
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileAvatarImage(
                            localAvatarPath = playerProfile.localAvatarPath,
                            initials = playerProfile.avatarInitials,
                            isGoogleSignedIn = isGoogleSignedIn,
                            size = 40.dp
                        )
                        if (isGoogleSignedIn) {
                            val cloudLabel = when {
                                cloudSyncStatus.isSyncing -> "Sincronizando…"
                                cloudSyncStatus.lastSyncSucceeded -> "☁ Sincronizado"
                                else -> "Nube activa"
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Hola, ${playerProfile.displayName}",
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$cloudLabel · ${playerProfile.category}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (cloudSyncStatus.lastSyncSucceeded) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Perfil ›",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ChessVoiceColors.AccentBlue
                            )
                        } else {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Modo invitado",
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary
                                )
                                Text(
                                    text = "Guarda tu progreso y rankings en la nube",
                                    fontSize = 12.5.sp,
                                    color = ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = ChessVoiceColors.AccentBlue,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.clickable(onClick = onOpenGoogleSignIn)
                            ) {
                                Text(
                                    text = "Iniciar sesión",
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // 2. Indicadores discretos reales de motor y voz offline (sin cargar procesos al abrir Inicio)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val engineAvailable = engineDiagnostics.isStockfishActive ||
                        engineDiagnostics.isRodentActive ||
                        engineDiagnostics.binaryFound
                    val engineChipLabel = when {
                        engineDiagnostics.isStockfishActive && engineDiagnostics.isRodentActive -> "Stockfish 19 + Rodent IV"
                        engineDiagnostics.binaryFound && engineDiagnostics.rodentIdName != null -> "Stockfish 19 + Rodent IV"
                        engineDiagnostics.isStockfishActive -> "Stockfish 19 NNUE"
                        else -> engineDiagnostics.engineIdName
                    }
                    CompactStatusChip(
                        label = engineChipLabel,
                        dotColor = if (engineAvailable) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentGold
                    )
                    val asrReady = voiceState.asrStatus == AsrBackendStatus.VOSK_OFFLINE ||
                        voiceState.asrStatus == AsrBackendStatus.STANDBY_OFFLINE
                    val asrLoading = voiceState.asrStatus == AsrBackendStatus.INITIALIZING
                    CompactStatusChip(
                        label = when {
                            voiceState.asrStatus == AsrBackendStatus.VOSK_OFFLINE -> "Chess Voice ES · Activo"
                            voiceState.asrStatus == AsrBackendStatus.STANDBY_OFFLINE -> "Chess Voice ES · Offline"
                            asrLoading -> "Cargando Chess Voice…"
                            else -> "Chess Voice manual"
                        },
                        dotColor = when {
                            asrReady -> ChessVoiceColors.AccentEmerald
                            asrLoading -> ChessVoiceColors.AccentGold
                            else -> ChessVoiceColors.TextSecondary
                        }
                    )
                }

                // 3. Fila de mosaicos de estadísticas 100 % reales (estilo Lichess Mobile)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LichessStatTile(
                        label = "Partidas",
                        value = stats.totalGames.toString(),
                        icon = Icons.Default.SportsEsports,
                        iconTint = ChessVoiceColors.AccentBlue,
                        onClick = onOpenStats,
                        modifier = Modifier.weight(1f)
                    )
                    LichessStatTile(
                        label = "Elo est.",
                        value = stats.currentEstimatedElo?.toString() ?: "—",
                        icon = Icons.Default.EmojiEvents,
                        iconTint = ChessVoiceColors.AccentGold,
                        valueColor = if (stats.currentEstimatedElo != null) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary,
                        onClick = onOpenStats,
                        modifier = Modifier.weight(1f)
                    )
                    LichessStatTile(
                        label = "Tácticas",
                        value = "${tacticsState.progress.tacticalRating}",
                        icon = Icons.Default.Extension,
                        iconTint = ChessVoiceColors.AccentEmerald,
                        onClick = onOpenTactics,
                        modifier = Modifier.weight(1f)
                    )
                    LichessStatTile(
                        label = "Racha",
                        value = "${tacticsState.progress.bestStreak}",
                        icon = Icons.Default.LocalFireDepartment,
                        iconTint = ChessVoiceColors.AccentGold,
                        onClick = onOpenTactics,
                        modifier = Modifier.weight(1f)
                    )
                    LichessStatTile(
                        label = "Voz",
                        value = stats.voiceAccuracyPercent?.let { "$it%" } ?: "—",
                        icon = Icons.Default.Mic,
                        iconTint = ChessVoiceColors.AccentCyan,
                        onClick = onOpenStats,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 4. Tarjeta «Continuar partida» (solo si hay una partida activa real)
                if (gameState.hasActiveGame && !gameState.isGameOver) {
                    LichessSectionHeader(title = "Partida en curso")
                    Surface(
                        color = ChessVoiceColors.Surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onResumeActiveGame)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OpponentPortrait(
                                profile = gameState.personality,
                                size = 44.dp,
                                circular = true,
                                showOnlineDot = true
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val oppTier = gameState.difficultyTier
                                Text(
                                    text = oppTier.avatarName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ChessVoiceColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val turnLabel = if (gameState.isUserTurn) "Tu turno" else "Pensando…"
                                Text(
                                    text = "Jugada ${gameState.moveHistorySan.size / 2 + 1} · $turnLabel · ${oppTier.displayLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onResumeActiveGame,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Reanudar", color = ChessVoiceColors.OnEmerald, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 5. Accesos rápidos agrupados estilo Lichess Mobile
                LichessSectionHeader(title = "Entrenamiento")
                LichessListSection {
                    LichessListRow(
                        title = "Jugar contra la máquina",
                        subtitle = "30 niveles y dinosaurios · Reloj opcional",
                        icon = Icons.Default.SmartToy,
                        iconTint = ChessVoiceColors.AccentBlue,
                        showChevron = true,
                        onClick = onOpenPlaySetup
                    )
                    LichessInsetDivider()
                    LichessListRow(
                        title = "Modo tablero físico",
                        subtitle = "Entrena manos libres con voz y escucha en español",
                        icon = Icons.Default.GraphicEq,
                        iconTint = ChessVoiceColors.AccentEmerald,
                        showChevron = true,
                        onClick = onOpenPhysicalBoardSetup
                    )
                    LichessInsetDivider()
                    LichessListRow(
                        title = "Partida a ciegas",
                        subtitle = "Entrenamiento sin tablero visual, 100 % controlado por voz",
                        icon = Icons.Default.VisibilityOff,
                        iconTint = ChessVoiceColors.AccentGold,
                        showChevron = true,
                        onClick = onOpenBlindfoldSetup
                    )
                    LichessInsetDivider()
                    LichessListRow(
                        title = "Entrenamiento de tácticas",
                        subtitle = "Resueltos ${tacticsState.progress.solvedPuzzleIds.size}/20 · Racha ${tacticsState.progress.currentStreak}",
                        icon = Icons.Default.Extension,
                        iconTint = ChessVoiceColors.AccentGold,
                        showChevron = true,
                        onClick = onOpenTactics
                    )
                    LichessInsetDivider()
                    LichessListRow(
                        title = "Entrenar coordenadas",
                        subtitle = "Domina las casillas por tacto o voz en español",
                        icon = Icons.Default.GridOn,
                        iconTint = ChessVoiceColors.AccentCyan,
                        showChevron = true,
                        onClick = onOpenCoordinates
                    )
                }

                // 6. Historial y análisis real
                LichessSectionHeader(
                    title = "Historial y análisis",
                    trailingActionLabel = if (savedGames.isNotEmpty()) "${savedGames.size} partidas ›" else "Abrir ›",
                    onTrailingClick = onOpenHistory
                )
                LichessListSection {
                    LichessListRow(
                        title = "Revisar partidas con Stockfish",
                        subtitle = if (savedGames.isEmpty()) {
                            "Tus partidas guardadas aparecerán aquí para analizar jugada a jugada"
                        } else {
                            "Última: ${savedGames.first().title} (${savedGames.first().moveCount} jugadas)"
                        },
                        icon = Icons.Default.Analytics,
                        iconTint = ChessVoiceColors.AccentBlue,
                        showChevron = true,
                        onClick = onOpenHistory
                    )
                }

                // Espacio para el botón flotante «Jugar»
                Spacer(modifier = Modifier.height(74.dp))
            }

            // Botón flotante «Jugar» cómodo para niños y pulgar (53 dp, 16 sp Bold, contraste adaptativo)
            Surface(
                color = ChessVoiceColors.AccentBlue,
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 14.dp)
                    .height(53.dp)
                    .clickable(onClick = onOpenPlaySetup)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Jugar",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
        }

        ChessVoiceBottomNavBar(
            currentScreen = AppScreen.MENU,
            onNavigate = onNavigateTab
        )
    }
}

@Composable
private fun CompactStatusChip(label: String, dotColor: Color) {
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ChessVoiceColors.TextPrimary
            )
        }
    }
}
