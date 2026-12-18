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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.ColorChoice
import com.chessvoice.app.ui.NewGameConfig
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.personalities.BuiltInPersonalities
import kotlin.math.roundToInt

@Composable
fun MatchSetupScreen(
    config: NewGameConfig,
    engineDisplayName: String,
    onBack: () -> Unit,
    onChangeOpponent: () -> Unit,
    onUpdateConfig: ((NewGameConfig) -> NewGameConfig) -> Unit,
    onStartMatch: (NewGameConfig) -> Unit
) {
    val profile = BuiltInPersonalities.findById(config.personalityId)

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
            Text("Nueva partida", style = MaterialTheme.typography.headlineSmall, color = ChessVoiceColors.TextPrimary)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Oponente seleccionado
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
                    OpponentPortrait(profile = profile, size = 54.dp, showOnlineDot = true, highlighted = true)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.personaName,
                            style = MaterialTheme.typography.titleLarge,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${profile.displayName} · ~${profile.targetElo} Elo est.",
                            style = MaterialTheme.typography.labelMedium,
                            color = ChessVoiceColors.AccentGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = engineDisplayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onChangeOpponent,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Cambiar", fontSize = 12.sp)
                    }
                }
            }

            // Modalidad: Digital vs Tablero Físico
            Text("Modalidad de juego", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ModalityOptionTile(
                    title = "Tablero digital",
                    subtitle = "Táctil y voz",
                    icon = Icons.Default.GridOn,
                    selected = !config.physicalBoardMode,
                    accent = ChessVoiceColors.AccentGold,
                    onClick = { onUpdateConfig { it.copy(physicalBoardMode = false) } },
                    modifier = Modifier.weight(1f)
                )
                ModalityOptionTile(
                    title = "Tablero físico",
                    subtitle = "Manos libres por voz",
                    icon = Icons.Default.GraphicEq,
                    selected = config.physicalBoardMode,
                    accent = ChessVoiceColors.AccentEmerald,
                    onClick = { onUpdateConfig { it.copy(physicalBoardMode = true, continuousVoiceEnabled = true) } },
                    modifier = Modifier.weight(1f)
                )
            }

            // Color de piezas
            Text("Tus piezas", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (choice in ColorChoice.entries) {
                    val isSel = config.colorChoice == choice
                    Surface(
                        color = if (isSel) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.Surface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(
                                if (isSel) 1.5.dp else 1.dp,
                                if (isSel) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { onUpdateConfig { it.copy(colorChoice = choice) } }
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (choice == ColorChoice.RANDOM) {
                                Icon(
                                    Icons.Default.Shuffle,
                                    contentDescription = null,
                                    tint = if (isSel) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Text(
                                    text = if (choice == ColorChoice.WHITE) "♔" else "♚",
                                    fontSize = 20.sp,
                                    color = if (isSel) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = choice.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSel) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary
                            )
                        }
                    }
                }
            }

            // Reloj de partida
            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Timer, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Reloj de partida", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                        }
                        Switch(
                            checked = config.timeControlEnabled,
                            onCheckedChange = { on -> onUpdateConfig { it.copy(timeControlEnabled = on) } }
                        )
                    }

                    val presets = listOf(3 to 2, 5 to 3, 10 to 5, 15 to 10, 30 to 0)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !config.timeControlEnabled,
                            onClick = { onUpdateConfig { it.copy(timeControlEnabled = false) } },
                            label = { Text("Sin reloj") }
                        )
                        for ((m, inc) in presets) {
                            FilterChip(
                                selected = config.timeControlEnabled && config.initialMinutes == m && config.incrementSeconds == inc,
                                onClick = {
                                    onUpdateConfig {
                                        it.copy(
                                            timeControlEnabled = true,
                                            initialMinutes = m,
                                            incrementSeconds = inc
                                        )
                                    }
                                },
                                label = { Text("$m+$inc", fontFamily = FontFamily.Monospace) }
                            )
                        }
                    }
                }
            }

            // Motor y voz
            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Motor y voz", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tiempo de pensamiento", style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextSecondary)
                        Surface(
                            color = ChessVoiceColors.AccentEmeraldSoft,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${config.thinkingTimeMs} ms",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                color = ChessVoiceColors.AccentEmerald,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Slider(
                        value = config.thinkingTimeMs.toFloat(),
                        onValueChange = { v ->
                            val snapped = ((v / 50f).roundToInt() * 50L).coerceIn(200L, 2500L)
                            onUpdateConfig { it.copy(thinkingTimeMs = snapped) }
                        },
                        valueRange = 200f..2500f
                    )

                    Text("Modo de micrófono", style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceModeButton(
                            title = "Manual",
                            subtitle = "Pulsar para hablar",
                            selected = !config.continuousVoiceEnabled,
                            onClick = { onUpdateConfig { it.copy(continuousVoiceEnabled = false) } },
                            modifier = Modifier.weight(1f)
                        )
                        VoiceModeButton(
                            title = "Escucha continua",
                            subtitle = "Activación voluntaria",
                            selected = config.continuousVoiceEnabled,
                            onClick = { onUpdateConfig { it.copy(continuousVoiceEnabled = true) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }

        // Botón inferior fijo
        Surface(
            color = ChessVoiceColors.Background,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Button(
                onClick = { onStartMatch(config) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold)
            ) {
                Text(
                    text = "Iniciar partida",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChessVoiceColors.OnGold,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ChessVoiceColors.OnGold)
            }
        }
    }
}

@Composable
private fun ModalityOptionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.14f) else ChessVoiceColors.Surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .border(if (selected) 1.5.dp else 1.dp, if (selected) accent else ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = if (selected) accent else ChessVoiceColors.TextSecondary)
        }
    }
}

@Composable
private fun VoiceModeButton(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = ChessVoiceColors.AccentEmerald
    Surface(
        color = if (selected) accent.copy(alpha = 0.16f) else ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .border(if (selected) 1.5.dp else 1.dp, if (selected) accent else ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Mic, contentDescription = null, tint = if (selected) accent else ChessVoiceColors.TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(title, style = MaterialTheme.typography.labelMedium, color = if (selected) accent else ChessVoiceColors.TextPrimary)
            }
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
