package com.chessvoice.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.R
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.personalities.PersonalityProfile
import com.chessvoice.core.voice.VoicePipelineState

fun portraitResForPersonality(personalityId: String): Int? = when (personalityId) {
    "principiante" -> R.drawable.portrait_principiante
    "equilibrado" -> R.drawable.portrait_equilibrado
    "atacante" -> R.drawable.portrait_atacante
    "defensivo" -> R.drawable.portrait_defensivo
    "tactico" -> R.drawable.portrait_tactico
    "posicional" -> R.drawable.portrait_posicional
    "avanzado" -> R.drawable.portrait_avanzado
    "maestro" -> R.drawable.portrait_maestro
    else -> null
}

@Composable
fun OpponentPortrait(
    profile: PersonalityProfile,
    size: Dp = 48.dp,
    circular: Boolean = false,
    showOnlineDot: Boolean = false,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val shape = if (circular) CircleShape else RoundedCornerShape(14.dp)
    val borderColor = if (highlighted) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider
    val resId = portraitResForPersonality(profile.id)

    Box(modifier = modifier.size(size)) {
        if (resId != null) {
            Image(
                painter = painterResource(id = resId),
                contentDescription = profile.personaName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .border(if (highlighted) 2.dp else 1.dp, borderColor, shape)
            )
        } else {
            // Respaldo limpio por iniciales para futuras personalidades (hasta 200)
            val initials = profile.personaName
                .split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercase() }
                .ifBlank { profile.displayName.take(2).uppercase() }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(ChessVoiceColors.SurfaceHighlight)
                    .border(if (highlighted) 2.dp else 1.dp, borderColor, shape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    color = ChessVoiceColors.AccentGold,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(ChessVoiceColors.AccentEmerald)
                    .border(1.5.dp, ChessVoiceColors.Background, CircleShape)
            )
        }
    }
}

@Composable
fun ChessVoiceLogoMark(
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(ChessVoiceColors.SurfaceElevated)
            .border(1.2.dp, ChessVoiceColors.AccentGold, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.piece_wn),
                contentDescription = "Chess Voice",
                modifier = Modifier.size(size * 0.56f)
            )
            Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = null,
                tint = ChessVoiceColors.AccentEmerald,
                modifier = Modifier.size(size * 0.34f)
            )
        }
    }
}

enum class VoiceVisualState(val label: String) {
    LISTENING("Escuchando"),
    THINKING("Pensando"),
    SPEAKING("Hablando"),
    DISABLED("Desactivado")
}

fun resolveVoiceVisualState(
    pipelineState: VoicePipelineState,
    engineThinking: Boolean
): VoiceVisualState = when {
    pipelineState == VoicePipelineState.LISTENING_USER -> VoiceVisualState.LISTENING
    pipelineState == VoicePipelineState.SPEAKING_TTS -> VoiceVisualState.SPEAKING
    engineThinking -> VoiceVisualState.THINKING
    else -> VoiceVisualState.DISABLED
}

@Composable
fun Voice4StatePillRow(
    activeState: VoiceVisualState,
    transcriptText: String,
    compact2x2: Boolean = false,
    modifier: Modifier = Modifier
) {
    val activeColor = when (activeState) {
        VoiceVisualState.LISTENING -> ChessVoiceColors.AccentEmerald
        VoiceVisualState.THINKING -> ChessVoiceColors.AccentGold
        VoiceVisualState.SPEAKING -> ChessVoiceColors.AccentCyan
        VoiceVisualState.DISABLED -> ChessVoiceColors.TextSecondary
    }

    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, activeColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
    ) {
        if (compact2x2) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StateChipCell(VoiceVisualState.LISTENING, activeState == VoiceVisualState.LISTENING, ChessVoiceColors.AccentEmerald, Modifier.weight(1f))
                    StateChipCell(VoiceVisualState.THINKING, activeState == VoiceVisualState.THINKING, ChessVoiceColors.AccentGold, Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StateChipCell(VoiceVisualState.SPEAKING, activeState == VoiceVisualState.SPEAKING, ChessVoiceColors.AccentCyan, Modifier.weight(1f))
                    StateChipCell(VoiceVisualState.DISABLED, activeState == VoiceVisualState.DISABLED, ChessVoiceColors.TextSecondary, Modifier.weight(1f))
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 4 indicadores de estado diferenciados por color
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    StateDot(ChessVoiceColors.AccentEmerald, activeState == VoiceVisualState.LISTENING)
                    StateDot(ChessVoiceColors.AccentGold, activeState == VoiceVisualState.THINKING)
                    StateDot(ChessVoiceColors.AccentCyan, activeState == VoiceVisualState.SPEAKING)
                    StateDot(ChessVoiceColors.TextSecondary, activeState == VoiceVisualState.DISABLED)
                }
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = activeColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = activeState.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = activeColor,
                    fontWeight = FontWeight.Bold
                )
                if (transcriptText.isNotBlank()) {
                    Text(
                        text = "· $transcriptText",
                        style = MaterialTheme.typography.bodySmall,
                        color = ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StateDot(color: Color, active: Boolean) {
    Box(
        modifier = Modifier
            .size(if (active) 8.dp else 6.dp)
            .clip(CircleShape)
            .background(if (active) color else color.copy(alpha = 0.30f))
    )
}

@Composable
private fun StateChipCell(
    state: VoiceVisualState,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (active) accent.copy(alpha = 0.18f) else Color.Transparent,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.then(
            if (active) Modifier.border(1.dp, accent, RoundedCornerShape(10.dp)) else Modifier
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (active) accent else accent.copy(alpha = 0.45f))
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = state.label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) accent else ChessVoiceColors.TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ChessVoiceBottomNavBar(
    currentScreen: AppScreen,
    onNavigate: (AppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.Surface,
        modifier = modifier
            .fillMaxWidth()
            .border(width = 1.dp, color = ChessVoiceColors.Divider)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavTab(
                label = "Inicio",
                icon = Icons.Default.Home,
                selected = currentScreen == AppScreen.MENU,
                onClick = { onNavigate(AppScreen.MENU) },
                modifier = Modifier.weight(1f)
            )
            BottomNavTab(
                label = "Oponentes",
                icon = Icons.Default.Group,
                selected = currentScreen == AppScreen.OPPONENTS,
                onClick = { onNavigate(AppScreen.OPPONENTS) },
                modifier = Modifier.weight(1f)
            )
            BottomNavTab(
                label = "Historial",
                icon = Icons.Default.History,
                selected = currentScreen == AppScreen.HISTORY || currentScreen == AppScreen.STATS,
                onClick = { onNavigate(AppScreen.HISTORY) },
                modifier = Modifier.weight(1f)
            )
            BottomNavTab(
                label = "Ajustes",
                icon = Icons.Default.Settings,
                selected = currentScreen == AppScreen.SETTINGS,
                onClick = { onNavigate(AppScreen.SETTINGS) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BottomNavTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) ChessVoiceColors.AccentGoldSoft else Color.Transparent
    val fg = if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(21.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}
