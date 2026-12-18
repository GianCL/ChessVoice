package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.personalities.BuiltInPersonalities
import com.chessvoice.core.personalities.PersonalityProfile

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
    val tiers = listOf("Todos", "Iniciación", "Club", "Avanzado", "Maestro")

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
            Column(modifier = Modifier.weight(1f)) {
                Text("Oponentes", style = MaterialTheme.typography.headlineSmall, color = ChessVoiceColors.TextPrimary)
                Text(
                    "${allOpponents.size} personalidades · Arquitectura preparada hasta 200",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
        }

        // Búsqueda + filtros de nivel
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Buscar por nombre, estilo o Elo…", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (tier in tiers) {
                FilterChip(
                    selected = selectedTier == tier,
                    onClick = { selectedTier = tier },
                    label = { Text(tier, fontSize = 12.sp) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Lista de oponentes
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(filtered, key = { it.id }) { profile ->
                OpponentProfileCard(
                    profile = profile,
                    selected = profile.id == selectedPersonalityId,
                    onSelect = { onSelectOpponent(profile) }
                )
            }
            if (filtered.isEmpty()) {
                item {
                    Surface(
                        color = ChessVoiceColors.Surface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                    ) {
                        Text(
                            text = "No se encontraron oponentes con ese filtro.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ChessVoiceColors.TextSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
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
private fun OpponentProfileCard(
    profile: PersonalityProfile,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                if (selected) 1.5.dp else 1.dp,
                if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                RoundedCornerShape(18.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OpponentPortrait(
                    profile = profile,
                    size = 60.dp,
                    highlighted = selected
                )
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
                            color = ChessVoiceColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = ChessVoiceColors.AccentGoldSoft,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        ) {
                            Text(
                                text = "~${profile.targetElo} Elo est.",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = ChessVoiceColors.AccentGold,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    val subtitleText = if (profile.styleTag.equals(profile.levelTier, ignoreCase = true)) {
                        "${profile.displayName} · ${profile.levelTier}"
                    } else {
                        "${profile.displayName} · ${profile.styleTag} (${profile.levelTier})"
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = profile.shortDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = ChessVoiceColors.TextSecondary
                    )
                }
            }

            // Barras de atributos reales procedentes de PersonalityProfile
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                TraitMeterRow("Ataque", profile.aggression, if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald)
                TraitMeterRow("Defensa", profile.defense, ChessVoiceColors.AccentEmerald)
                TraitMeterRow("Táctica", profile.tacticalBias, ChessVoiceColors.AccentCyan)
            }

            if (selected) {
                Button(
                    onClick = onSelect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ChessVoiceColors.OnGold, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Elegido · Configurar partida", color = ChessVoiceColors.OnGold, fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedButton(
                    onClick = onSelect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Elegir oponente", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TraitMeterRow(label: String, value: Int, barColor: Color) {
    val fraction = (value / 100f).coerceIn(0.05f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ChessVoiceColors.TextSecondary,
            modifier = Modifier.width(62.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(ChessVoiceColors.SurfaceElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(barColor)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "$value",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = ChessVoiceColors.TextSecondary,
            modifier = Modifier.width(24.dp)
        )
    }
}
