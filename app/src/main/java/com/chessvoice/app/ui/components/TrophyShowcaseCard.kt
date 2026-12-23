package com.chessvoice.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.DinoTrophySummary

/**
 * Vitrina real de premios de Dino Tácticas (AUT-CHESSVOICE-24).
 * Muestra exclusivamente datos reales calculados desde `DinoTacticsProgressState.computeTrophySummary()`.
 */
@Composable
fun TrophyShowcaseCard(
    summary: DinoTrophySummary,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Vitrina de premios · Dino Tácticas",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.AccentGold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TrophyStatCell(
                    emoji = "🏆",
                    count = summary.goldTrophies,
                    label = "1.º",
                    accent = ChessVoiceColors.AccentGold,
                    modifier = Modifier.weight(1f)
                )
                TrophyStatCell(
                    emoji = "🥈",
                    count = summary.silverMedals,
                    label = "2.º",
                    accent = Color(0xFFB0BEC5),
                    modifier = Modifier.weight(1f)
                )
                TrophyStatCell(
                    emoji = "🥉",
                    count = summary.bronzeMedals,
                    label = "3.º",
                    accent = Color(0xFFCD7F32),
                    modifier = Modifier.weight(1f)
                )
                TrophyStatCell(
                    emoji = "⭐",
                    count = summary.perfectRuns,
                    label = "3 vidas",
                    accent = ChessVoiceColors.AccentEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
            if (summary.totalPodiums == 0 && summary.perfectRuns == 0) {
                Text(
                    text = "Aún sin premios. Completa tareas en modo Competitivo para ganar trofeos y medallas reales.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun TrophyStatCell(
    emoji: String,
    count: Int,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(ChessVoiceColors.Surface, RoundedCornerShape(8.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = emoji, fontSize = 18.sp)
        Text(
            text = count.toString(),
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = if (count > 0) accent else ChessVoiceColors.TextSecondary
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = ChessVoiceColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
