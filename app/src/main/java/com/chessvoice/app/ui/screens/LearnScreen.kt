package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.LichessInsetDivider
import com.chessvoice.app.ui.components.LichessListRow
import com.chessvoice.app.ui.components.LichessListSection
import com.chessvoice.app.ui.components.LichessSectionHeader
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.learn.LearningModuleRegistry
import com.chessvoice.app.ui.learn.LearningTrackId
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.personalities.BuiltInPersonalities
import com.chessvoice.core.personalities.PersonalityProfile

/**
 * Pestaña «Aprender» inspirada en Lichess Mobile:
 * - Respaldada por `LearningModuleRegistry` (arquitectura lista para futuras lecciones desde cero,
 *   cálculo, aperturas, finales, profesor IA y cámara).
 * - Muestra ÚNICAMENTE funciones 100 % operativas en la aplicación publicada.
 */
@Composable
fun LearnScreen(
    onOpenCoordinates: () -> Unit,
    onOpenPhysicalBoard: () -> Unit,
    onOpenAnalysis: () -> Unit,
    onOpenOpponents: () -> Unit,
    onSelectOpponentForStudy: (PersonalityProfile) -> Unit,
    onNavigateTab: (AppScreen) -> Unit
) {
    val operational = remember { LearningModuleRegistry.operationalModules() }
    val featuredStyles = remember {
        listOf(
            BuiltInPersonalities.PRINCIPIANTE,
            BuiltInPersonalities.ATACANTE,
            BuiltInPersonalities.DEFENSIVO,
            BuiltInPersonalities.POSICIONAL,
            BuiltInPersonalities.MAESTRO
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Aprender",
                style = MaterialTheme.typography.headlineMedium,
                color = ChessVoiceColors.TextPrimary
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Módulos de entrenamiento activos hoy
            LichessListSection {
                operational.forEachIndexed { idx, mod ->
                    if (idx > 0) LichessInsetDivider()
                    val (icon, tint, action) = when (mod.id) {
                        LearningTrackId.COORDINATES_TRAINER -> Triple(
                            Icons.Default.GridOn,
                            ChessVoiceColors.AccentBlue,
                            onOpenCoordinates
                        )
                        LearningTrackId.PHYSICAL_BOARD_VOICE -> Triple(
                            Icons.Default.GraphicEq,
                            ChessVoiceColors.AccentEmerald,
                            onOpenPhysicalBoard
                        )
                        LearningTrackId.STOCKFISH_ANALYSIS_BOARD -> Triple(
                            Icons.Default.Analytics,
                            ChessVoiceColors.AccentCyan,
                            onOpenAnalysis
                        )
                        else -> Triple(
                            Icons.Default.Groups,
                            ChessVoiceColors.AccentGold,
                            onOpenOpponents
                        )
                    }
                    LichessListRow(
                        title = mod.title,
                        subtitle = mod.subtitle,
                        icon = icon,
                        iconTint = tint,
                        showChevron = true,
                        onClick = action
                    )
                }
            }

            // Sección «Practicar contra estilos» (estilo lista «Estudiar» de Lichess Mobile)
            LichessSectionHeader(
                title = "Practicar contra estilos",
                trailingActionLabel = "Ver los 8 ›",
                onTrailingClick = onOpenOpponents
            )

            LichessListSection {
                featuredStyles.forEachIndexed { idx, profile ->
                    if (idx > 0) LichessInsetDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectOpponentForStudy(profile) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OpponentPortrait(profile = profile, size = 38.dp, circular = true)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${profile.personaName} · ${profile.displayName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = ChessVoiceColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = profile.shortDescription,
                                style = MaterialTheme.typography.bodySmall,
                                color = ChessVoiceColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "~${profile.targetElo}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.AccentGold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        ChessVoiceBottomNavBar(
            currentScreen = AppScreen.LEARN,
            onNavigate = onNavigateTab
        )
    }
}
