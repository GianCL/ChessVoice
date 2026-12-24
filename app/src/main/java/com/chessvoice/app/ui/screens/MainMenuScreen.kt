package com.chessvoice.app.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.engine.EngineRuntimeDiagnostics
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.GameUiState
import com.chessvoice.app.ui.TacticsUiState
import com.chessvoice.app.ui.components.AppThemeQuickDialog
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.ChessVoiceLogoMark
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.components.ProfileAvatarImage
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.AppThemeMode
import com.chessvoice.core.data.CloudSyncStatus
import com.chessvoice.core.data.PlayerProfileState
import com.chessvoice.core.data.SavedGameRecord
import com.chessvoice.core.data.UserTrainingStats

/**
 * Pantalla de Inicio rediseñada (AUT-CHESSVOICE-36):
 * - Fondo con sutil tablero de ajedrez translúcido adaptado a los 8 temas web + Claro.
 * - Cabecera limpia con logo Reyes del Ajedrez + botones rápidos de Música (Mozart K.545) y Tema (🎨).
 * - Saludo compacto con avatar real de Google y estado de sincronización.
 * - Cuadrícula 2×2 de botones grandes y claros para niños:
 *   1. Jugar vs Dinos (30 niveles)
 *   2. Dino Tácticas (Reloj 60 s)
 *   3. Modo Voz (Tablero físico)
 *   4. Partida a ciegas (Sin tablero)
 * - Tarjeta ancha inferior: Academia de Ajedrez (con progreso real).
 * - Fila compacta: Historial y Ajustes.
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
    backgroundMusicEnabled: Boolean = false,
    academyCompletedLessons: Int = 0,
    academyTotalLessons: Int = 21,
    playerProfile: PlayerProfileState = PlayerProfileState(),
    cloudSyncStatus: CloudSyncStatus = CloudSyncStatus(),
    onOpenAccountSettings: () -> Unit = {},
    onOpenGoogleSignIn: () -> Unit = {},
    onSelectAppTheme: (String) -> Unit = {},
    onSyncBoardTheme: (String) -> Unit = {},
    onToggleMusic: () -> Unit = {},
    onToggleTheme: () -> Unit,
    onResumeActiveGame: () -> Unit,
    onOpenPlaySetup: () -> Unit,
    onOpenDinoTactics: () -> Unit = {},
    onOpenAcademy: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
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
            onSelectTheme = onSelectAppTheme,
            onSyncBoardTheme = onSyncBoardTheme,
            onDismiss = { showAppThemeDialog = false }
        )
    }

    val isDark = ChessVoiceColors.current.isDark
    val checkerColor = if (isDark) {
        ChessVoiceColors.TextPrimary.copy(alpha = 0.04f)
    } else {
        ChessVoiceColors.TextPrimary.copy(alpha = 0.045f)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            // Fondo sutil de tablero translúcido adaptado al tema activo (sin afectar contraste WCAG AA)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cols = 6
                val sq = size.width / cols
                val rows = (size.height / sq).toInt() + 1
                for (r in 0..rows) {
                    for (c in 0 until cols) {
                        if ((r + c) % 2 == 0) {
                            drawRect(
                                color = checkerColor,
                                topLeft = Offset(c * sq, r * sq),
                                size = Size(sq, sq)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Cabecera limpia con botones rápidos en esquina: Música (🎵) y Tema (🎨)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = if (backgroundMusicEnabled) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.Surface.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .size(40.dp)
                                .border(
                                    width = 1.dp,
                                    color = if (backgroundMusicEnabled) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable(onClick = onToggleMusic)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (backgroundMusicEnabled) Icons.Default.MusicNote else Icons.Default.MusicOff,
                                    contentDescription = if (backgroundMusicEnabled) "Silenciar música de Mozart" else "Activar música de Mozart",
                                    tint = if (backgroundMusicEnabled) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Surface(
                            color = ChessVoiceColors.Surface.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .size(40.dp)
                                .border(1.dp, ChessVoiceColors.Divider.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                                .clickable { showAppThemeDialog = true }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Palette,
                                    contentDescription = "Cambiar tema de apariencia",
                                    tint = ChessVoiceColors.AccentBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(end = 94.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChessVoiceLogoMark(size = 42.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Reyes del Ajedrez",
                                fontSize = 21.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ChessVoiceColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (backgroundMusicEnabled) "♪ Mozart · K.545" else "Entrena como un maestro",
                                fontSize = 12.5.sp,
                                color = if (backgroundMusicEnabled) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 2. Saludo compacto con foto Google / Modo invitado
                val isGoogleSignedIn = playerProfile.isGoogleSessionActive(cloudSyncStatus.isSignedIn)
                Surface(
                    color = ChessVoiceColors.Surface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.Divider.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                        .clickable {
                            if (isGoogleSignedIn) onOpenAccountSettings() else onOpenGoogleSignIn()
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfileAvatarImage(
                            localAvatarPath = playerProfile.localAvatarPath,
                            initials = playerProfile.avatarInitials,
                            isGoogleSignedIn = isGoogleSignedIn,
                            size = 38.dp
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
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$cloudLabel · ${playerProfile.category}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (cloudSyncStatus.lastSyncSucceeded) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Perfil ›",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ChessVoiceColors.AccentBlue
                            )
                        } else {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Modo invitado",
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary
                                )
                                Text(
                                    text = "Conecta Google para guardar progreso",
                                    fontSize = 12.sp,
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
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // 3. Tarjeta «Partida en curso» (solo si existe una partida activa real)
                if (gameState.hasActiveGame && !gameState.isGameOver) {
                    Surface(
                        color = ChessVoiceColors.Surface.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ChessVoiceColors.AccentEmerald.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                            .clickable(onClick = onResumeActiveGame)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OpponentPortrait(
                                profile = gameState.personality,
                                size = 42.dp,
                                circular = true,
                                showOnlineDot = true
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val oppTier = gameState.difficultyTier
                                Text(
                                    text = "Continuar vs ${oppTier.avatarName}",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val turnLabel = if (gameState.isUserTurn) "Tu turno" else "Pensando…"
                                Text(
                                    text = "Jugada ${gameState.moveHistorySan.size / 2 + 1} · $turnLabel · ${oppTier.displayLabel}",
                                    fontSize = 12.sp,
                                    color = ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onResumeActiveGame,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = ChessVoiceColors.OnEmerald, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("Seguir", color = ChessVoiceColors.OnEmerald, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 4. Cuadrícula 2×2 de modos principales (grande, táctil y clara para niños)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeBigTile(
                        title = "Jugar vs Dinos",
                        subtitle = "30 niveles",
                        icon = Icons.Default.SmartToy,
                        accentColor = ChessVoiceColors.AccentBlue,
                        onClick = onOpenPlaySetup,
                        modifier = Modifier.weight(1f)
                    )
                    HomeBigTile(
                        title = "Dino Tácticas",
                        subtitle = "Reloj 60 s",
                        icon = Icons.Default.Bolt,
                        accentColor = ChessVoiceColors.AccentGold,
                        onClick = onOpenDinoTactics,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeBigTile(
                        title = "Modo Voz",
                        subtitle = "Tablero físico",
                        icon = Icons.Default.GraphicEq,
                        accentColor = ChessVoiceColors.AccentEmerald,
                        onClick = onOpenPhysicalBoardSetup,
                        modifier = Modifier.weight(1f)
                    )
                    HomeBigTile(
                        title = "Partida a ciegas",
                        subtitle = "Sin tablero",
                        icon = Icons.Default.VisibilityOff,
                        accentColor = ChessVoiceColors.AccentCyan,
                        onClick = onOpenBlindfoldSetup,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 5. Tarjeta ancha inferior: Academia de Ajedrez (con progreso real)
                val safeTotal = academyTotalLessons.coerceAtLeast(1)
                val safeDone = academyCompletedLessons.coerceIn(0, safeTotal)
                val progressFraction = safeDone.toFloat() / safeTotal.toFloat()
                Surface(
                    color = ChessVoiceColors.Surface.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.Divider.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                        .clickable(onClick = onOpenAcademy)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ChessVoiceColors.AccentEmerald.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.School,
                                contentDescription = null,
                                tint = ChessVoiceColors.AccentEmerald,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Academia de Ajedrez",
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary
                                )
                                Text(
                                    text = "$safeDone/$safeTotal",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.AccentEmerald
                                )
                            }
                            Text(
                                text = "$safeDone de $safeTotal lecciones completadas",
                                fontSize = 12.sp,
                                color = ChessVoiceColors.TextSecondary
                            )
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = ChessVoiceColors.AccentEmerald,
                                trackColor = ChessVoiceColors.SurfaceElevated,
                                strokeCap = StrokeCap.Round
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = ChessVoiceColors.TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // 6. Fila de 2 botones compactos: Historial y Ajustes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeCompactButton(
                        title = "Historial",
                        subtitle = if (savedGames.isEmpty()) "Análisis" else "${savedGames.size} partidas",
                        icon = Icons.Default.History,
                        accentColor = ChessVoiceColors.AccentBlue,
                        onClick = onOpenHistory,
                        modifier = Modifier.weight(1f)
                    )
                    HomeCompactButton(
                        title = "Ajustes",
                        subtitle = "Voz y temas",
                        icon = Icons.Default.Settings,
                        accentColor = ChessVoiceColors.AccentGold,
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Pequeño pie informativo con estadísticas clave sin saturar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Text(
                        text = "Partidas: ${stats.totalGames}",
                        fontSize = 11.5.sp,
                        color = ChessVoiceColors.TextSecondary,
                        modifier = Modifier.clickable(onClick = onOpenStats)
                    )
                    Text("·", fontSize = 11.5.sp, color = ChessVoiceColors.TextSecondary)
                    Text(
                        text = "Tácticas: ${tacticsState.progress.tacticalRating}",
                        fontSize = 11.5.sp,
                        color = ChessVoiceColors.TextSecondary,
                        modifier = Modifier.clickable(onClick = onOpenTactics)
                    )
                    Text("·", fontSize = 11.5.sp, color = ChessVoiceColors.TextSecondary)
                    Text(
                        text = "Racha: ${tacticsState.progress.bestStreak}",
                        fontSize = 11.5.sp,
                        color = ChessVoiceColors.TextSecondary,
                        modifier = Modifier.clickable(onClick = onOpenTactics)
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
private fun HomeBigTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.Surface.copy(alpha = 0.95f),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .height(134.dp)
            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun HomeCompactButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.Surface.copy(alpha = 0.95f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .border(1.dp, ChessVoiceColors.Divider.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}
