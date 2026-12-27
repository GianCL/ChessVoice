package com.chessvoice.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.ProClockConfig
import com.chessvoice.core.data.TimeControlMode
import com.chessvoice.core.data.TimeControlPreset
import kotlin.math.roundToInt

/**
 * Selector clásico unificado de control de tiempo (`AUT-62-CLASSIC-TIME-CONTROLS`).
 * - Únicamente dos modos: **Tiempo real** e **Ilimitado** (sin Correspondencia).
 * - Cuadrícula exacta 2×5 (`1+0`, `2+1`, `3+0`, `3+2`, `5+0` / `5+3`, `10+0`, `10+5`, `15+10`, `30+0`).
 * - Controles deslizantes para personalizar Minutos (`1..60`) e Incremento (`0..30`).
 */
@Composable
fun ClassicTimeControlPicker(
    selected: TimeControlPreset,
    onSelect: (TimeControlPreset) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    lockedNotice: String? = null,
    accentColor: Color? = null,
    onAccentColor: Color = Color.White,
    proConfig: ProClockConfig? = null,
    onProConfigChange: ((ProClockConfig) -> Unit)? = null,
    allowAdvancedSystems: Boolean = true
) {
    val activeAccent = accentColor ?: ChessVoiceColors.AccentBlue
    val activeSoft = if (accentColor != null) accentColor.copy(alpha = 0.20f) else ChessVoiceColors.AccentBlueSoft
    val sliderColors = SliderDefaults.colors(
        thumbColor = activeAccent,
        activeTrackColor = activeAccent,
        inactiveTrackColor = activeAccent.copy(alpha = 0.26f)
    )
    val cellPadV = if (compact) 7.dp else 9.dp
    val cellFont = if (compact) 11.5.sp else 12.5.sp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.72f),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
    ) {
        // Dos únicos modos: Tiempo real | Ilimitado
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TimeControlMode.entries.forEach { m ->
                val sel = selected.mode == m
                Surface(
                    color = if (sel) activeAccent else ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(
                            1.dp,
                            if (sel) activeAccent else ChessVoiceColors.Divider,
                            RoundedCornerShape(9.dp)
                        )
                        .clickable(enabled = enabled) {
                            if (m == TimeControlMode.UNLIMITED) {
                                onSelect(TimeControlPreset.UNLIMITED)
                            } else if (selected.isUnlimited) {
                                onSelect(TimeControlPreset.DEFAULT)
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = if (compact) 6.dp else 8.dp, horizontal = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (m == TimeControlMode.UNLIMITED) Icons.Default.AllInclusive else Icons.Default.Timer,
                            contentDescription = null,
                            tint = if (sel) onAccentColor else ChessVoiceColors.TextSecondary,
                            modifier = Modifier.size(if (compact) 14.dp else 16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = m.labelEs,
                            fontSize = if (compact) 11.sp else 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) onAccentColor else ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (selected.isUnlimited) {
            Surface(
                color = ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(9.dp))
            ) {
                Text(
                    text = "Ilimitado · Partida libre sin reloj ni bandera.",
                    fontSize = if (compact) 10.5.sp else 11.5.sp,
                    color = ChessVoiceColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = if (compact) 8.dp else 10.dp)
                )
            }
        } else {
            // Cuadrícula clásica exacta 2×5
            listOf(TimeControlPreset.CLASSIC_ROW_1, TimeControlPreset.CLASSIC_ROW_2).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    rowPresets.forEach { preset ->
                        val sel = !selected.isUnlimited &&
                            selected.safeMinutes == preset.safeMinutes &&
                            selected.safeIncrementSeconds == preset.safeIncrementSeconds
                        Surface(
                            color = if (sel) activeSoft else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(
                                    width = if (sel) 1.5.dp else 1.dp,
                                    color = if (sel) activeAccent else ChessVoiceColors.Divider,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable(enabled = enabled) { onSelect(preset) }
                        ) {
                            Text(
                                text = preset.labelEs,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                fontSize = cellFont,
                                color = if (sel) activeAccent else ChessVoiceColors.TextPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.padding(vertical = cellPadV, horizontal = 2.dp)
                            )
                        }
                    }
                }
            }

            // Sliders de personalización: Minutos (1..60) e Incremento (0..30)
            Column(verticalArrangement = Arrangement.spacedBy(0.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Minutos por jugador",
                        fontSize = if (compact) 10.5.sp else 11.5.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                    Text(
                        text = "${selected.safeMinutes} min",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (compact) 11.sp else 12.sp,
                        color = activeAccent
                    )
                }
                Slider(
                    value = selected.safeMinutes.toFloat(),
                    enabled = enabled,
                    onValueChange = { raw ->
                        onSelect(
                            TimeControlPreset(
                                baseMinutes = raw.roundToInt().coerceIn(TimeControlPreset.MIN_MINUTES, TimeControlPreset.MAX_MINUTES),
                                incrementSeconds = selected.safeIncrementSeconds,
                                isUnlimited = false
                            )
                        )
                    },
                    valueRange = TimeControlPreset.MIN_MINUTES.toFloat()..TimeControlPreset.MAX_MINUTES.toFloat(),
                    colors = sliderColors,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Segundos de incremento",
                        fontSize = if (compact) 10.5.sp else 11.5.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                    Text(
                        text = "+${selected.safeIncrementSeconds} s",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (compact) 11.sp else 12.sp,
                        color = activeAccent
                    )
                }
                Slider(
                    value = selected.safeIncrementSeconds.toFloat(),
                    enabled = enabled,
                    onValueChange = { raw ->
                        onSelect(
                            TimeControlPreset(
                                baseMinutes = selected.safeMinutes,
                                incrementSeconds = raw.roundToInt().coerceIn(TimeControlPreset.MIN_INCREMENT, TimeControlPreset.MAX_INCREMENT),
                                isUnlimited = false
                            )
                        )
                    },
                    valueRange = TimeControlPreset.MIN_INCREMENT.toFloat()..TimeControlPreset.MAX_INCREMENT.toFloat(),
                    colors = sliderColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (!selected.isUnlimited && proConfig != null && onProConfigChange != null) {
            ProClockAdvancedConfigSection(
                proConfig = proConfig,
                onProConfigChange = onProConfigChange,
                accentColor = activeAccent,
                onAccentColor = onAccentColor,
                allowAdvancedSystems = allowAdvancedSystems
            )
        } else if (!selected.isUnlimited && !allowAdvancedSystems) {
            Text(
                text = "En línea admite Tiempo real / Fischer e Ilimitado.",
                fontSize = 10.sp,
                color = ChessVoiceColors.TextSecondary,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        if (!enabled && !lockedNotice.isNullOrBlank()) {
            Text(
                text = lockedNotice,
                fontSize = 10.sp,
                color = ChessVoiceColors.AccentGold,
                maxLines = 2
            )
        }
    }
}
