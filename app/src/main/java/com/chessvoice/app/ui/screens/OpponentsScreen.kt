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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.personalities.BuiltInPersonalities
import com.chessvoice.core.personalities.PersonalityProfile
import com.chessvoice.core.personalities.sourceDisplayName

@Composable
fun OpponentsScreen(
    selectedPersonalityId: String,
    onBack: () -> Unit,
    onSelectOpponent: (PersonalityProfile) -> Unit,
    onNavigateTab: (AppScreen) -> Unit
) {
    val allOpponents = remember { BuiltInPersonalities.allPersonalities() }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTier by remember { mutableStateOf("Todos") }
    val tiers = listOf("Todos", "Infantil", "Iniciación", "Club", "Avanzado", "Maestro")

    val filtered = remember(allOpponents, searchQuery, selectedTier) {
        allOpponents.filter { p ->
            val tierOk = selectedTier == "Todos" || p.levelTier.equals(selectedTier, ignoreCase = true)
            val q = searchQuery.trim()
            val queryOk = q.isEmpty() ||
                p.personaName.contains(q, ignoreCase = true) ||
                p.displayName.contains(q, ignoreCase = true) ||
                p.styleTag.contains(q, ignoreCase = true) ||
                p.targetElo.toString().contains(q)
            tierOk && queryOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Oponentes", style = MaterialTheme.typography.headlineSmall, color = ChessVoiceColors.TextPrimary)
                Text(
                    "${allOpponents.size} personalidades originales · Catálogo escalable hasta 500",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Buscar por nombre, estilo o Elo…", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (tier in tiers) {
                FilterChip(
                    selected = selectedTier == tier,
                    onClick = { selectedTier = tier },
                    label = { Text(tier, fontSize = 12.sp) }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filtered, key = { it.id }) { profile ->
                OpponentRowCard(
                    profile = profile,
                    selected = profile.id == selectedPersonalityId,
                    onSelect = { onSelectOpponent(profile) }
                )
            }
            item { Spacer(modifier = Modifier.height(8.dp)) }
        }

        ChessVoiceBottomNavBar(
            currentScreen = AppScreen.OPPONENTS,
            onNavigate = onNavigateTab
        )
    }
}

@Composable
private fun OpponentRowCard(
    profile: PersonalityProfile,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val engineLabel = sourceDisplayName(profile.engineId)
    val subtitleText = if (profile.styleTag.equals(profile.levelTier, ignoreCase = true)) {
        "${profile.displayName} · ${profile.levelTier} · $engineLabel"
    } else {
        "${profile.displayName} · ${profile.styleTag} (${profile.levelTier}) · $engineLabel"
    }

    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected) 1.5.dp else 0.dp,
                color = if (selected) ChessVoiceColors.AccentBlue else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onSelect)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OpponentPortrait(profile = profile, size = 50.dp, circular = true, highlighted = selected)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = profile.personaName,
                            style = MaterialTheme.typography.titleLarge,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (profile.isEloCalibrated) "${profile.targetElo} Elo" else "~${profile.targetElo} est.",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = ChessVoiceColors.AccentGold
                            )
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = "Elegido", tint = ChessVoiceColors.AccentBlue, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Text(subtitleText, style = MaterialTheme.typography.labelMedium, color = ChessVoiceColors.AccentBlue)
                    Text(profile.shortDescription, style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextSecondary)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CompactTraitBar("Ataque", profile.aggression, ChessVoiceColors.AccentGold, Modifier.weight(1f))
                CompactTraitBar("Defensa", profile.defense, ChessVoiceColors.AccentBlue, Modifier.weight(1f))
                CompactTraitBar("Táctica", profile.tacticalBias, ChessVoiceColors.AccentEmerald, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CompactTraitBar(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
            Text("$value", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = ChessVoiceColors.TextPrimary)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(ChessVoiceColors.SurfaceElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((value.coerceIn(0, 100) / 100f))
                    .height(4.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}
