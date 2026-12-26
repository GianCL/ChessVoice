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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.DinosaurAvatar
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.engine.DifficultyLevels30
import com.chessvoice.core.engine.DifficultyTier30
import com.chessvoice.core.personalities.BuiltInPersonalities
import com.chessvoice.core.personalities.PersonalityProfile

/**
 * Pantalla de selección exclusiva de los **30 oponentes dinosaurio** (AUT-CHESSVOICE-14D / 14E).
 * Todos los avatares humanos han sido retirados de la interfaz; cada dinosaurio corresponde
 * exactamente a un nivel (`Nivel 1 · 100 — Dino Bebé` hasta `Nivel 30 · 3000 — Indominus Rex`).
 */
@Composable
fun OpponentsScreen(
    selectedLevel: Int,
    onBack: () -> Unit,
    onSelectOpponentTier: (DifficultyTier30) -> Unit,
    onNavigateTab: (AppScreen) -> Unit,
    dinosaurResults: Map<Int, com.chessvoice.core.data.DinosaurMatchOutcome> = emptyMap()
) {
    val allDinos = remember { DifficultyLevels30.all }
    var searchQuery by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf("Todos") }
    val groups = listOf("Todos", "Iniciación", "Aficionado", "Club", "Avanzado", "Maestro")

    val filtered = remember(allDinos, searchQuery, selectedGroup) {
        allDinos.filter { tier ->
            val groupOk = when (selectedGroup) {
                "Todos" -> true
                "Iniciación" -> tier.level in 1..6
                "Aficionado" -> tier.level in 7..10
                "Club" -> tier.level in 11..16
                "Avanzado" -> tier.level in 17..23
                "Maestro" -> tier.level in 24..30
                else -> true
            }
            val q = searchQuery.trim()
            val queryOk = q.isEmpty() ||
                tier.avatarName.contains(q, ignoreCase = true) ||
                tier.tierNameEs.contains(q, ignoreCase = true) ||
                tier.displayLabel.contains(q, ignoreCase = true) ||
                tier.displayElo.toString().contains(q)
            groupOk && queryOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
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
                Text("Oponentes dinosaurio", style = MaterialTheme.typography.headlineSmall, color = ChessVoiceColors.TextPrimary)
                Text(
                    "30 niveles · Nivel 1 · 100 hasta Nivel 30 · 3000",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Buscar dinosaurio, nivel o categoría…", fontSize = 13.sp) },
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
            for (group in groups) {
                FilterChip(
                    selected = selectedGroup == group,
                    onClick = { selectedGroup = group },
                    label = { Text(group, fontSize = 12.sp) }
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
            items(filtered, key = { it.id }) { tier ->
                val isUnlocked = com.chessvoice.core.data.ProgressionUnlockPolicy
                    .isDinosaurLevelUnlocked(tier.level, dinosaurResults)
                val outcome = dinosaurResults[tier.level] ?: com.chessvoice.core.data.DinosaurMatchOutcome.NONE
                val prevName = if (tier.level > 1) DifficultyLevels30.byLevel(tier.level - 1).avatarName else ""
                DinosaurOpponentRowCard(
                    tier = tier,
                    selected = tier.level == selectedLevel,
                    outcome = outcome,
                    isLocked = !isUnlocked,
                    requiredPreviousName = prevName,
                    onSelect = {
                        if (isUnlocked) onSelectOpponentTier(tier)
                    }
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
private fun DinosaurOpponentRowCard(
    tier: DifficultyTier30,
    selected: Boolean,
    outcome: com.chessvoice.core.data.DinosaurMatchOutcome = com.chessvoice.core.data.DinosaurMatchOutcome.NONE,
    isLocked: Boolean = false,
    requiredPreviousName: String = "",
    onSelect: () -> Unit
) {
    Surface(
        color = if (isLocked) ChessVoiceColors.Surface.copy(alpha = 0.65f) else ChessVoiceColors.Surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected && !isLocked) 1.5.dp else 0.dp,
                color = if (selected && !isLocked) ChessVoiceColors.AccentBlue else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(enabled = !isLocked, onClick = onSelect)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DinosaurAvatar(tier = tier, size = 56.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tier.avatarName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tier.displayLabel,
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
                Text(
                    text = "${tier.tierNameEs} · ${tier.moveTimeMs} ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.AccentEmerald
                )
                Text(
                    text = tier.descriptionEs,
                    style = MaterialTheme.typography.bodySmall,
                    color = ChessVoiceColors.TextSecondary
                )
                if (isLocked || outcome != com.chessvoice.core.data.DinosaurMatchOutcome.NONE) {
                    Spacer(modifier = Modifier.height(2.dp))
                    com.chessvoice.app.ui.components.DinosaurOutcomeBadge(
                        outcome = outcome,
                        isLocked = isLocked,
                        requiredPreviousName = requiredPreviousName
                    )
                }
            }
        }
    }
}
