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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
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
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.ChessVoiceLogoMark
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.AppThemeMode
import com.chessvoice.core.data.BuiltInTacticsPack
import com.chessvoice.core.data.SavedGameRecord
import com.chessvoice.core.data.UserTrainingStats

@Composable
fun MainMenuScreen(
    gameState: GameUiState,
    tacticsState: TacticsUiState,
    voiceState: VoiceBridgeState,
    engineDiagnostics: EngineRuntimeDiagnostics,
    stats: UserTrainingStats,
    savedGames: List<SavedGameRecord>,
    themeMode: AppThemeMode,
    onToggleTheme: () -> Unit,
    onResumeActiveGame: () -> Unit,
    onOpenPlaySetup: () -> Unit,
    onOpenPhysicalBoardSetup: () -> Unit,
    onOpenTactics: () -> Unit,
    onOpenStats: () -> Unit,
    onNavigateTab: (AppScreen) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(ChessVoiceColors.BackgroundTopGlow, ChessVoiceColors.Background)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Cabecera con logotipo geométrico + botón rápido Tema Claro/Oscuro
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChessVoiceLogoMark(size = 48.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chess Voice",
                        style = MaterialTheme.typography.headlineSmall,
                        color = ChessVoiceColors.TextPrimary
                    )
                    Text(
                        text = "Ajedrez por voz · 100 % sin conexión",
                        style = MaterialTheme.typography.bodySmall,
                        color = ChessVoiceColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(ChessVoiceColors.Surface)
                        .border(1.dp, ChessVoiceColors.Divider, CircleShape)
                ) {
                    Icon(
                        imageVector = if (themeMode == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "Cambiar tema",
                        tint = ChessVoiceColors.AccentGold,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // 2. Insignias reales de estado offline
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OfflineStatusPill(
                    label = if (engineDiagnostics.isStockfishActive) "Stockfish NNUE" else engineDiagnostics.engineIdName,
                    active = engineDiagnostics.isStockfishActive
                )
                OfflineStatusPill(
                    label = when (voiceState.asrStatus) {
                        AsrBackendStatus.VOSK_OFFLINE -> "Voz Offline ES"
                        AsrBackendStatus.ANDROID_FALLBACK -> "Voz Sistema ES"
                        AsrBackendStatus.INITIALIZING -> "Cargando voz…"
                        AsrBackendStatus.UNAVAILABLE -> "Modo táctil"
                    },
                    active = voiceState.asrStatus == AsrBackendStatus.VOSK_OFFLINE
                )
            }

            // 3. Tarjeta "Continuar partida" (solo si existe una partida real en curso)
            if (gameState.hasActiveGame) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.2.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                        .clickable { onResumeActiveGame() }
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CONTINUAR PARTIDA",
                                style = MaterialTheme.typography.labelMedium,
                                color = ChessVoiceColors.AccentGold,
                                letterSpacing = 0.6.sp
                            )
                            val fullMove = (gameState.moveHistorySan.size / 2) + 1
                            Text(
                                text = "Jugada $fullMove · ${if (gameState.isUserTurn) "Tu turno" else "Turno rival"}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = ChessVoiceColors.TextSecondary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OpponentPortrait(
                                profile = gameState.personality,
                                size = 50.dp,
                                highlighted = true
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = gameState.personality.personaName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ChessVoiceColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Surface(
                                    color = ChessVoiceColors.AccentGoldSoft,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "${gameState.personality.displayName} · ~${gameState.personality.targetElo} Elo est.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChessVoiceColors.AccentGold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Button(
                                onClick = onResumeActiveGame,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold)
                            ) {
                                Text("Jugar", color = ChessVoiceColors.OnGold, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(2.dp))
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = ChessVoiceColors.OnGold, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // 4. Tarjetas principales de juego y entrenamiento
            SportyMenuCard(
                title = "Jugar contra la máquina",
                subtitle = "8 personalidades originales · Reloj opcional",
                icon = Icons.Default.Psychology,
                accent = ChessVoiceColors.AccentGold,
                onClick = onOpenPlaySetup
            )

            SportyMenuCard(
                title = "Modo tablero físico",
                subtitle = "Entrena manos libres con voz en español",
                icon = Icons.Default.GraphicEq,
                accent = ChessVoiceColors.AccentEmerald,
                onClick = onOpenPhysicalBoardSetup
            )

            val solvedCount = tacticsState.progress.solvedPuzzleIds.size
            val totalPuzzles = BuiltInTacticsPack.puzzles.size
            SportyMenuCard(
                title = "Entrenamiento de tácticas",
                subtitle = "Resueltos $solvedCount/$totalPuzzles · Racha ${tacticsState.progress.currentStreak} · ${tacticsState.progress.tacticalRating} Elo",
                icon = Icons.Default.Extension,
                accent = ChessVoiceColors.AccentGold,
                onClick = onOpenTactics
            )

            // 5. Tarjeta "Tu entrenamiento" con DATOS 100 % REALES (sin cifras ficticias)
            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(18.dp))
                    .clickable { onOpenStats() }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tu entrenamiento",
                            style = MaterialTheme.typography.titleMedium,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = "Estadísticas",
                            tint = ChessVoiceColors.AccentEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniKpiBox(
                            value = stats.totalGames.toString(),
                            label = "Partidas",
                            valueColor = ChessVoiceColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        MiniKpiBox(
                            value = tacticsState.progress.bestStreak.toString(),
                            label = "Mejor racha",
                            valueColor = ChessVoiceColors.AccentGold,
                            modifier = Modifier.weight(1f)
                        )
                        MiniKpiBox(
                            value = stats.currentEstimatedElo?.toString() ?: "—",
                            label = "Elo est.",
                            valueColor = ChessVoiceColors.AccentEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedButton(
                        onClick = { onNavigateTab(AppScreen.HISTORY) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = ChessVoiceColors.AccentGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (savedGames.isEmpty()) "Historial y análisis" else "Partidas guardadas (${savedGames.size})",
                            color = ChessVoiceColors.TextPrimary
                        )
                    }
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
private fun OfflineStatusPill(label: String, active: Boolean) {
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(20.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (active) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentGold)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = ChessVoiceColors.TextPrimary
            )
        }
    }
}

@Composable
private fun SportyMenuCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = ChessVoiceColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = ChessVoiceColors.TextSecondary
            )
        }
    }
}

@Composable
private fun MiniKpiBox(
    value: String,
    label: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace,
                color = valueColor,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ChessVoiceColors.TextSecondary,
                maxLines = 1
            )
        }
    }
}
