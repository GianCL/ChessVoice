package com.chessvoice.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.ClockSystemType
import com.chessvoice.core.data.ProClockConfig

/**
 * Sección colapsable **`Avanzado ▸`** desacoplada de `ClassicTimeControlPicker` (`AUT-103`).
 * Permite elegir sistema avanzado (`Delay`, `Bronstein`, `Byo-yomi`, `Arena`, `Tiempo por jugada`),
 * `Incremento desde jugada X` y etapas multi-etapa FIDE (`1–3`).
 */
@Composable
fun ProClockAdvancedConfigSection(
    proConfig: ProClockConfig,
    onProConfigChange: (ProClockConfig) -> Unit,
    accentColor: Color,
    onAccentColor: Color,
    modifier: Modifier = Modifier,
    allowAdvancedSystems: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!allowAdvancedSystems) {
            Text(
                text = "En línea admite Tiempo real / Fischer e Ilimitado.",
                fontSize = 10.sp,
                color = ChessVoiceColors.TextSecondary,
                modifier = Modifier.padding(top = 2.dp)
            )
            return@Column
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ChessVoiceColors.SurfaceElevated, RoundedCornerShape(8.dp))
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (expanded) "Avanzado ▾" else "Avanzado ▸",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            val summary = when {
                proConfig.isMultiStage -> "FIDE ${proConfig.safeStages.size} etapas"
                proConfig.system == ClockSystemType.MOVE_TIME -> "${proConfig.moveTimeSeconds} s/jug."
                proConfig.safeIncrementFromMove > 1 -> "${proConfig.system.shortTagEs} · j.${proConfig.safeIncrementFromMove}+"
                else -> proConfig.system.shortTagEs
            }
            Text(
                text = summary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = ChessVoiceColors.TextSecondary
            )
        }

        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ChessVoiceColors.SurfaceElevated.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(9.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Sistemas avanzados
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ClockSystemType.entries.filter { it != ClockSystemType.UNLIMITED }.forEach { sys ->
                        val sel = proConfig.system == sys && !proConfig.isMultiStage
                        AdvChip(
                            label = sys.shortTagEs,
                            selected = sel,
                            accent = accentColor,
                            onAccent = onAccentColor
                        ) {
                            onProConfigChange(proConfig.copy(system = sys, stages = emptyList()))
                        }
                    }
                }

                // Incremento desde jugada X (en Fischer) o tiempo por jugada
                if (proConfig.system == ClockSystemType.FISCHER && !proConfig.isMultiStage) {
                    AdvStepperRow(
                        label = "Incremento desde jugada",
                        valueText = "j.${proConfig.safeIncrementFromMove}",
                        accent = accentColor,
                        onMinus = { onProConfigChange(proConfig.copy(incrementFromMove = (proConfig.safeIncrementFromMove - 1).coerceAtLeast(1))) },
                        onPlus = { onProConfigChange(proConfig.copy(incrementFromMove = (proConfig.safeIncrementFromMove + 1).coerceAtMost(100))) }
                    )
                } else if (proConfig.system == ClockSystemType.MOVE_TIME) {
                    AdvStepperRow(
                        label = "Segundos por jugada",
                        valueText = "${proConfig.moveTimeSeconds} s",
                        accent = accentColor,
                        onMinus = { onProConfigChange(proConfig.copy(moveTimeSeconds = (proConfig.moveTimeSeconds - 5).coerceAtLeast(5))) },
                        onPlus = { onProConfigChange(proConfig.copy(moveTimeSeconds = (proConfig.moveTimeSeconds + 5).coerceAtMost(300))) }
                    )
                }

                // Etapas FIDE (1–3)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    AdvChip("1 etapa", !proConfig.isMultiStage, accentColor, onAccentColor) {
                        onProConfigChange(proConfig.copy(stages = emptyList()))
                    }
                    AdvChip("FIDE 2 etapas", proConfig.safeStages.size == 2, accentColor, onAccentColor) {
                        onProConfigChange(proConfig.copy(stages = ProClockConfig.FIDE_CLASSIC_2_STAGE))
                    }
                    AdvChip("FIDE 3 etapas", proConfig.safeStages.size == 3, accentColor, onAccentColor) {
                        onProConfigChange(proConfig.copy(stages = ProClockConfig.FIDE_3_STAGE))
                    }
                }
                if (proConfig.isMultiStage) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        proConfig.safeStages.forEachIndexed { idx, st ->
                            Text(
                                text = "E${idx + 1}: ${st.summaryEs()}",
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                color = ChessVoiceColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdvChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .background(if (selected) accent else ChessVoiceColors.Surface, RoundedCornerShape(7.dp))
            .border(1.dp, if (selected) accent else ChessVoiceColors.Divider, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) onAccent else ChessVoiceColors.TextPrimary
        )
    }
}

@Composable
private fun AdvStepperRow(
    label: String,
    valueText: String,
    accent: Color,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 10.5.sp, color = ChessVoiceColors.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "-",
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier
                    .background(ChessVoiceColors.Surface, RoundedCornerShape(6.dp))
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(6.dp))
                    .clickable(onClick = onMinus)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
            Text(valueText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = ChessVoiceColors.TextPrimary)
            Text(
                "+",
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier
                    .background(ChessVoiceColors.Surface, RoundedCornerShape(6.dp))
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(6.dp))
                    .clickable(onClick = onPlus)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}
