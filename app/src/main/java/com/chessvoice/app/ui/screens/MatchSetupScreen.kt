package com.chessvoice.app.ui.screens

import com.chessvoice.app.BuildConfig
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.components.ClassicTimeControlPicker
import com.chessvoice.core.data.TimeControlPreset
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.ColorChoice
import com.chessvoice.app.ui.NewGameConfig
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.DinosaurAvatar
import com.chessvoice.app.ui.components.LichessSectionHeader
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.engine.DifficultyLevels30
import com.chessvoice.core.personalities.BuiltInPersonalities
import kotlin.math.roundToInt

/**
 * Pestaña «Jugar» con diseño compacto y sereno inspirado en Lichess Mobile:
 * - Oponente con retrato y acceso rápido al catálogo de 8 personalidades.
 * - Modalidad (Tablero digital vs Tablero físico), color, cuadrícula 3×2 de ritmos de reloj sin cortes,
 *   tiempo de pensamiento y modo de micrófono.
 */
@Composable
fun MatchSetupScreen(
    config: NewGameConfig,
    engineDisplayName: String,
    onChangeOpponent: () -> Unit,
    onUpdateConfig: ((NewGameConfig) -> NewGameConfig) -> Unit,
    onStartMatch: (NewGameConfig) -> Unit,
    onNavigateTab: (AppScreen) -> Unit,
    nnuePackState: com.chessvoice.core.engine.NnuePackState = com.chessvoice.core.engine.NnuePackState.NotDownloaded,
    onDownloadNnue: () -> Unit = {},
    onCancelNnue: () -> Unit = {},
    dinosaurResults: Map<Int, com.chessvoice.core.data.DinosaurMatchOutcome> = emptyMap()
) {
    val profile = BuiltInPersonalities.findById(config.personalityId)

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
                text = "Jugar",
                style = MaterialTheme.typography.headlineMedium,
                color = ChessVoiceColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = engineDisplayName,
                style = MaterialTheme.typography.labelSmall,
                color = ChessVoiceColors.TextSecondary
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val currentTier = config.resolvedTier
            val currentDinoOutcome = dinosaurResults[currentTier.level] ?: com.chessvoice.core.data.DinosaurMatchOutcome.NONE
            val isCurrentDinoLocked = !com.chessvoice.core.data.ProgressionUnlockPolicy
                .isDinosaurLevelUnlocked(currentTier.level, dinosaurResults)
            val prevDinoName = if (currentTier.level > 1) DifficultyLevels30.byLevel(currentTier.level - 1).avatarName else ""
            // Oponente dinosaurio seleccionado (acceso rápido a la lista completa de 30)
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onChangeOpponent)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DinosaurAvatar(tier = currentTier, size = 56.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentTier.avatarName,
                            style = MaterialTheme.typography.titleLarge,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${currentTier.displayLabel} · ${currentTier.tierNameEs}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ChessVoiceColors.AccentGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isCurrentDinoLocked || currentDinoOutcome != com.chessvoice.core.data.DinosaurMatchOutcome.NONE) {
                            Spacer(modifier = Modifier.height(3.dp))
                            com.chessvoice.app.ui.components.DinosaurOutcomeBadge(
                                outcome = currentDinoOutcome,
                                isLocked = isCurrentDinoLocked,
                                requiredPreviousName = prevDinoName
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onChangeOpponent,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Ver 30", fontSize = 12.sp)
                    }
                }
            }

            // Modalidades independientes: Tablero digital, Tablero físico y A ciegas
            LichessSectionHeader(title = "Modalidad de entrenamiento")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SetupTile(
                    title = "Digital",
                    subtitle = "Tablero y voz",
                    icon = Icons.Default.GridOn,
                    selected = !config.physicalBoardMode && !config.blindfoldMode,
                    accent = ChessVoiceColors.AccentBlue,
                    onClick = {
                        onUpdateConfig {
                            it.copy(physicalBoardMode = false, blindfoldMode = false)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                SetupTile(
                    title = "Físico",
                    subtitle = "Manos libres",
                    icon = Icons.Default.GraphicEq,
                    selected = config.physicalBoardMode && !config.blindfoldMode,
                    accent = ChessVoiceColors.AccentEmerald,
                    onClick = {
                        onUpdateConfig {
                            it.copy(
                                physicalBoardMode = true,
                                blindfoldMode = false,
                                continuousVoiceEnabled = true
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                SetupTile(
                    title = "A ciegas",
                    subtitle = "Sin tablero",
                    icon = Icons.Default.VisibilityOff,
                    selected = config.blindfoldMode,
                    accent = ChessVoiceColors.AccentGold,
                    onClick = {
                        onUpdateConfig {
                            it.copy(
                                physicalBoardMode = false,
                                blindfoldMode = true,
                                continuousVoiceEnabled = true
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Dificultad calibrada (30 niveles progresivos: 400 -> 3190 Elo orientativo)
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Nivel de dificultad (1–30)", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                        Text(
                            text = "${currentTier.level}/30",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentGold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DinosaurAvatar(tier = currentTier, size = 56.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = currentTier.displayLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.AccentEmerald
                                )
                                Text(
                                    text = currentTier.tierNameEs,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ChessVoiceColors.AccentGold
                                )
                            }
                            Text(
                                text = currentTier.avatarName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ChessVoiceColors.TextPrimary
                            )
                            Text(
                                text = currentTier.descriptionEs,
                                style = MaterialTheme.typography.labelSmall,
                                color = ChessVoiceColors.TextSecondary
                            )
                        }
                    }
                    Slider(
                        value = currentTier.level.toFloat(),
                        onValueChange = { raw ->
                            val picked = DifficultyLevels30.byLevel(raw.roundToInt())
                            onUpdateConfig {
                                it.copy(
                                    selectedLevel = picked.level,
                                    personalityId = picked.recommendedPersonalityId,
                                    thinkingTimeMs = picked.moveTimeMs
                                )
                            }
                        },
                        valueRange = 1f..30f,
                        steps = 28
                    )
                    if (BuildConfig.DEBUG) {
                        val limitLabel = currentTier.uciLimitStrengthElo?.let { "UCI_Elo=$it" } ?: "Skill=${currentTier.skillLevel}"
                        Text(
                            text = "Ajuste interno: ~${currentTier.approximateElo} Elo · $limitLabel · ${currentTier.moveTimeMs} ms",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                    if (currentTier.level >= 20 && nnuePackState !is com.chessvoice.core.engine.NnuePackState.Ready) {
                        com.chessvoice.app.ui.components.NnueMatchSetupNotice(
                            state = nnuePackState,
                            onDownload = onDownloadNnue,
                            onCancel = onCancelNnue
                        )
                    }
                }
            }

            // Color de piezas
            LichessSectionHeader(title = "Tus piezas")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (choice in ColorChoice.entries) {
                    val sel = config.colorChoice == choice
                    Surface(
                        color = if (sel) ChessVoiceColors.AccentBlueSoft else ChessVoiceColors.Surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(
                                width = if (sel) 1.5.dp else 0.dp,
                                color = if (sel) ChessVoiceColors.AccentBlue else Color.Transparent,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onUpdateConfig { it.copy(colorChoice = choice) } }
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            when (choice) {
                                ColorChoice.WHITE -> Text("♔", fontSize = 20.sp, color = ChessVoiceColors.TextPrimary)
                                ColorChoice.BLACK -> Text("♚", fontSize = 20.sp, color = ChessVoiceColors.TextPrimary)
                                ColorChoice.RANDOM -> Icon(Icons.Default.Shuffle, contentDescription = null, tint = ChessVoiceColors.TextPrimary, modifier = Modifier.size(20.dp))
                            }
                            Text(
                                text = choice.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // Selector clásico unificado de control de tiempo (`AUT-62`: Tiempo real 2×5 + sliders / Ilimitado)
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Timer, contentDescription = null, tint = ChessVoiceColors.AccentBlue, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Control de tiempo", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                        }
                        val activeTc = if (config.timeControlEnabled) {
                            TimeControlPreset(config.initialMinutes, config.incrementSeconds, isUnlimited = false)
                        } else {
                            TimeControlPreset.UNLIMITED
                        }
                        Text(
                            text = activeTc.labelEs,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = ChessVoiceColors.AccentBlue
                        )
                    }
                    var setupProConfig by remember { mutableStateOf(com.chessvoice.core.data.ActiveSessionProClockHolder.pendingSetupProConfig) }
                    ClassicTimeControlPicker(
                        selected = if (config.timeControlEnabled) {
                            TimeControlPreset(config.initialMinutes, config.incrementSeconds, isUnlimited = false)
                        } else {
                            TimeControlPreset.UNLIMITED
                        },
                        proConfig = setupProConfig,
                        onProConfigChange = { nextCfg ->
                            setupProConfig = nextCfg
                            com.chessvoice.core.data.ActiveSessionProClockHolder.pendingSetupProConfig = nextCfg
                            if (nextCfg.system == com.chessvoice.core.data.ClockSystemType.MOVE_TIME || nextCfg.isMultiStage) {
                                onUpdateConfig { it.copy(timeControlEnabled = true) }
                            }
                        },
                        onSelect = { tc ->
                            if (tc.isUnlimited) {
                                onUpdateConfig { it.copy(timeControlEnabled = false) }
                            } else {
                                onUpdateConfig {
                                    it.copy(
                                        timeControlEnabled = true,
                                        initialMinutes = tc.safeMinutes,
                                        incrementSeconds = tc.safeIncrementSeconds
                                    )
                                }
                            }
                        }
                    )
                }
            }

            // Motor y modo de micrófono
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (BuildConfig.DEBUG) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Tiempo de respuesta", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                            Text(
                                text = "${config.thinkingTimeMs} ms",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = ChessVoiceColors.AccentBlue,
                                fontSize = 13.sp
                            )
                        }
                        Slider(
                            value = config.thinkingTimeMs.toFloat(),
                            onValueChange = { v ->
                                val snapped = ((v / 50f).roundToInt() * 50L).coerceIn(200L, 3000L)
                                onUpdateConfig { it.copy(thinkingTimeMs = snapped) }
                            },
                            valueRange = 200f..3000f
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MicChoiceChip(
                            title = "Voz manual",
                            selected = !config.continuousVoiceEnabled,
                            onClick = { onUpdateConfig { it.copy(continuousVoiceEnabled = false) } },
                            modifier = Modifier.weight(1f)
                        )
                        MicChoiceChip(
                            title = "Escucha continua",
                            selected = config.continuousVoiceEnabled,
                            onClick = { onUpdateConfig { it.copy(continuousVoiceEnabled = true) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Botón principal Iniciar partida
            Button(
                onClick = { if (!isCurrentDinoLocked) onStartMatch(config) },
                enabled = !isCurrentDinoLocked,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
            ) {
                Text(
                    text = when {
                        isCurrentDinoLocked -> "🔒 Gana a $prevDinoName"
                        config.blindfoldMode -> "Iniciar partida a ciegas"
                        config.physicalBoardMode -> "Iniciar con tablero físico"
                        else -> "Iniciar partida"
                    },
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        ChessVoiceBottomNavBar(
            currentScreen = AppScreen.MATCH_SETUP,
            onNavigate = onNavigateTab
        )
    }
}

@Composable
private fun SetupTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.16f) else ChessVoiceColors.Surface,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .border(if (selected) 1.5.dp else 0.dp, if (selected) accent else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, tint = if (selected) accent else ChessVoiceColors.TextSecondary, modifier = Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MicChoiceChip(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .border(if (selected) 1.dp else 0.dp, if (selected) ChessVoiceColors.AccentEmerald else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.Mic,
                contentDescription = null,
                tint = if (selected) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextPrimary,
                maxLines = 1
            )
        }
    }
}
