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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.chessvoice.app.ui.components.ClassicTimeControlPicker
import com.chessvoice.app.ui.components.LedClockPalette
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.data.ClockSideConfig
import com.chessvoice.core.data.ClockSystemType
import com.chessvoice.core.data.ClockVibrationLevel
import com.chessvoice.core.data.ClockVisualTheme
import com.chessvoice.core.data.ProLedClockState

/**
 * Hoja de ajustes y ritmos del Reloj Pro LED (`AUT-100`).
 * Integra `ClassicTimeControlPicker`, los 5 sistemas avanzados + `Ilimitado`,
 * tiempos asimétricos, 4 temas LED y ajuste arbitral rápido en pausa.
 */
@Composable
internal fun ProLedClockSettingsDialog(
    clock: ProLedClockState,
    palette: LedClockPalette,
    standaloneMode: Boolean,
    onClockChange: (ProLedClockState) -> Unit,
    onDismiss: () -> Unit
) {
    val s = clock.settings
    val allowedSystems = if (standaloneMode) {
        ClockSystemType.entries
    } else {
        listOf(ClockSystemType.FISCHER, ClockSystemType.UNLIMITED)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.panelFill,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Ajustes del reloj de torneo",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = palette.mutedText)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Ajuste arbitral rápido (solo en PAUSED o READY)
                if (clock.canAdjustArbitral && s.system != ClockSystemType.UNLIMITED) {
                    SectionTitle("Ajuste arbitral (en pausa / inicio)", palette.accentText)
                    ArbitralAdjustRow(
                        label = "Blancas (${ProLedClockState.formatClockParts(clock.whiteRemainingMs, false).combinedText})",
                        palette = palette,
                        onAdjust = { delta -> onClockChange(clock.adjustTime(ClockSide.WHITE, delta)) }
                    )
                    ArbitralAdjustRow(
                        label = "Negras (${ProLedClockState.formatClockParts(clock.blackRemainingMs, false).combinedText})",
                        palette = palette,
                        onAdjust = { delta -> onClockChange(clock.adjustTime(ClockSide.BLACK, delta)) }
                    )
                    HorizontalDivider(color = palette.inactiveBorder.copy(alpha = 0.6f))
                }

                // 2. Sistema de control de tiempo
                SectionTitle("Sistema de tiempo", palette.accentText)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allowedSystems.forEach { sys ->
                        val selected = s.system == sys
                        ClockChip(
                            label = sys.labelEs,
                            selected = selected,
                            palette = palette,
                            onClick = { onClockChange(clock.selectSystem(sys)) }
                        )
                    }
                }

                // 3. Tiempos asimétricos (solo modo independiente)
                if (standaloneMode && s.system != ClockSystemType.UNLIMITED) {
                    ClockProToggleRow(
                        title = "Tiempos asimétricos (B ≠ N)",
                        checked = s.asymmetric,
                        palette = palette
                    ) { asym ->
                        onClockChange(
                            clock.updateSettings(resetTimes = true) { cur ->
                                cur.copy(
                                    asymmetric = asym,
                                    blackConfig = if (asym) cur.blackConfig else cur.whiteConfig
                                )
                            }
                        )
                    }
                }

                // 4. Ritmo rápido (`ClassicTimeControlPicker` cuando es simétrico Fischer/Ilimitado) o steppers por sistema
                if (!s.asymmetric && (s.system == ClockSystemType.FISCHER || s.system == ClockSystemType.UNLIMITED)) {
                    ClassicTimeControlPicker(
                        selected = clock.currentTimeControlPreset(),
                        onSelect = { preset -> onClockChange(clock.applyTimeControlPreset(preset)) },
                        compact = true
                    )
                } else if (s.system != ClockSystemType.UNLIMITED) {
                    val sides = if (s.asymmetric) listOf(ClockSide.WHITE, ClockSide.BLACK) else listOf(ClockSide.WHITE)
                    sides.forEach { side ->
                        val cfg = s.configFor(side)
                        val prefix = if (s.asymmetric) {
                            if (side == ClockSide.WHITE) "Blancas · " else "Negras · "
                        } else {
                            ""
                        }
                        SideConfigSteppers(
                            prefix = prefix,
                            system = s.system,
                            config = cfg,
                            palette = palette,
                            onUpdate = { transform -> onClockChange(clock.updateSideConfig(side, transform)) }
                        )
                    }
                }

                HorizontalDivider(color = palette.inactiveBorder.copy(alpha = 0.6f))

                // 5. Tema LED (4 temas)
                SectionTitle("Tema LED", palette.accentText)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClockVisualTheme.entries.forEach { theme ->
                        val selected = s.visualTheme == theme
                        ClockChip(
                            label = theme.labelEs,
                            selected = selected,
                            palette = palette,
                            onClick = { onClockChange(clock.updateSettings { it.copy(visualTheme = theme) }) }
                        )
                    }
                }

                // 6. Vibración (Off / Suave / Fuerte)
                SectionTitle("Vibración al pulsar", palette.accentText)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClockVibrationLevel.entries.forEach { lvl ->
                        val selected = s.vibrationLevel == lvl
                        Box(modifier = Modifier.weight(1f)) {
                            ClockChip(
                                label = if (lvl == ClockVibrationLevel.STRONG) "Fuerte (70 ms)" else lvl.labelEs,
                                selected = selected,
                                palette = palette,
                                fillMaxWidth = true,
                                onClick = { onClockChange(clock.updateSettings { it.copy(vibrationLevel = lvl) }) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = palette.inactiveBorder.copy(alpha = 0.6f))

                // 7. Opciones de pantalla y torneo
                ClockProToggleRow("Décimas bajo 20 s", s.showTenthsUnder20s, palette) { on ->
                    onClockChange(clock.updateSettings { it.copy(showTenthsUnder20s = on) })
                }
                ClockProToggleRow("Inclinación óptica LED", s.italicSlantEnabled, palette) { on ->
                    onClockChange(clock.updateSettings { it.copy(italicSlantEnabled = on) })
                }
                ClockProToggleRow("Sonido de clic físico", s.soundsEnabled, palette) { on ->
                    onClockChange(clock.updateSettings { it.copy(soundsEnabled = on) })
                }
                ClockProToggleRow("Aviso sonoro últimos 10 s", s.final10sBeepEnabled, palette) { on ->
                    onClockChange(clock.updateSettings { it.copy(final10sBeepEnabled = on) })
                }
                ClockProToggleRow("Pantalla vertical (frente a frente)", s.verticalDisplay, palette) { on ->
                    onClockChange(clock.updateSettings { it.copy(verticalDisplay = on) })
                }
                ClockProToggleRow("Tocar cualquier lado para cambiar", s.allowClicksEverywhere, palette) { on ->
                    onClockChange(clock.updateSettings { it.copy(allowClicksEverywhere = on) })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Listo", color = palette.accentText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    )
}

@Composable
private fun SectionTitle(text: String, accent: Color) {
    Text(
        text = text,
        color = accent,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun ClockChip(
    label: String,
    selected: Boolean,
    palette: LedClockPalette,
    fillMaxWidth: Boolean = false,
    onClick: () -> Unit
) {
    val mod = (if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
        .background(
            color = if (selected) palette.accentText else palette.backdrop,
            shape = RoundedCornerShape(8.dp)
        )
        .border(
            width = 1.dp,
            color = if (selected) palette.accentText else palette.inactiveBorder,
            shape = RoundedCornerShape(8.dp)
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 9.dp, vertical = 6.dp)
    Box(modifier = mod, contentAlignment = Alignment.Center) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color(0xFF101314) else Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ArbitralAdjustRow(
    label: String,
    palette: LedClockPalette,
    onAdjust: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = palette.mutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                "-10s" to -10_000L,
                "-1s" to -1_000L,
                "+1s" to 1_000L,
                "+10s" to 10_000L,
                "+1m" to 60_000L
            ).forEach { (txt, delta) ->
                Surface(
                    color = palette.controlSurface,
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, palette.inactiveBorder, RoundedCornerShape(7.dp))
                        .clickable { onAdjust(delta) }
                ) {
                    Text(
                        text = txt,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (delta > 0L) palette.accentText else palette.mutedText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SideConfigSteppers(
    prefix: String,
    system: ClockSystemType,
    config: ClockSideConfig,
    palette: LedClockPalette,
    onUpdate: ((ClockSideConfig) -> ClockSideConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ProStepperRow(
            label = "${prefix}Tiempo base",
            valueText = "${config.baseMinutes} min",
            palette = palette,
            onMinus = { onUpdate { it.copy(baseMs = ((it.baseMinutes - 1).coerceAtLeast(if (system == ClockSystemType.BYO_YOMI) 0 else 1)) * 60_000L) } },
            onPlus = { onUpdate { it.copy(baseMs = (it.baseMinutes + 1).coerceAtMost(180) * 60_000L) } }
        )
        when (system) {
            ClockSystemType.FISCHER -> ProStepperRow(
                label = "${prefix}Incremento Fischer",
                valueText = "+${config.incrementOrDelaySeconds} s",
                palette = palette,
                onMinus = { onUpdate { it.copy(incrementOrDelayMs = (it.incrementOrDelaySeconds - 1).coerceAtLeast(0) * 1_000L) } },
                onPlus = { onUpdate { it.copy(incrementOrDelayMs = (it.incrementOrDelaySeconds + 1).coerceAtMost(60) * 1_000L) } }
            )
            ClockSystemType.SIMPLE_DELAY, ClockSystemType.BRONSTEIN -> ProStepperRow(
                label = "${prefix}${if (system == ClockSystemType.SIMPLE_DELAY) "Retardo (Delay)" else "Tope Bronstein"}",
                valueText = "${config.incrementOrDelaySeconds} s",
                palette = palette,
                onMinus = { onUpdate { it.copy(incrementOrDelayMs = (it.incrementOrDelaySeconds - 1).coerceAtLeast(1) * 1_000L) } },
                onPlus = { onUpdate { it.copy(incrementOrDelayMs = (it.incrementOrDelaySeconds + 1).coerceAtMost(60) * 1_000L) } }
            )
            ClockSystemType.BYO_YOMI -> {
                ProStepperRow(
                    label = "${prefix}Segundos / período",
                    valueText = "${config.byoYomiPeriodSeconds} s",
                    palette = palette,
                    onMinus = { onUpdate { it.copy(byoYomiPeriodMs = (it.byoYomiPeriodSeconds - 5).coerceAtLeast(5) * 1_000L) } },
                    onPlus = { onUpdate { it.copy(byoYomiPeriodMs = (it.byoYomiPeriodSeconds + 5).coerceAtMost(300) * 1_000L) } }
                )
                ProStepperRow(
                    label = "${prefix}Períodos Byo-yomi",
                    valueText = "${config.safeByoYomiPeriods}×",
                    palette = palette,
                    onMinus = { onUpdate { it.copy(byoYomiPeriods = (it.safeByoYomiPeriods - 1).coerceAtLeast(1)) } },
                    onPlus = { onUpdate { it.copy(byoYomiPeriods = (it.safeByoYomiPeriods + 1).coerceAtMost(9)) } }
                )
            }
            ClockSystemType.HOURGLASS, ClockSystemType.UNLIMITED -> Unit
        }
    }
}

@Composable
private fun ProStepperRow(
    label: String,
    valueText: String,
    palette: LedClockPalette,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = palette.mutedText, fontSize = 11.5.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(modifier = Modifier.width(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(palette.backdrop, RoundedCornerShape(6.dp))
                    .border(1.dp, palette.inactiveBorder, RoundedCornerShape(6.dp))
                    .clickable(onClick = onMinus),
                contentAlignment = Alignment.Center
            ) { Text("-", color = palette.accentText, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            Text(valueText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(palette.backdrop, RoundedCornerShape(6.dp))
                    .border(1.dp, palette.inactiveBorder, RoundedCornerShape(6.dp))
                    .clickable(onClick = onPlus),
                contentAlignment = Alignment.Center
            ) { Text("+", color = palette.accentText, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        }
    }
}

@Composable
private fun ClockProToggleRow(
    title: String,
    checked: Boolean,
    palette: LedClockPalette,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF101314),
                checkedTrackColor = palette.accentText
            )
        )
    }
}
