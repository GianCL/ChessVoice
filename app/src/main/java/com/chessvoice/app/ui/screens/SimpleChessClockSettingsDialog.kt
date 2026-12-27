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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chessvoice.app.ui.components.ClassicTimeControlPicker
import com.chessvoice.app.ui.components.LedClockPalette
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.data.ClockClickToneProfile
import com.chessvoice.core.data.ClockLabelMode
import com.chessvoice.core.data.ClockSideConfig
import com.chessvoice.core.data.ClockSystemType
import com.chessvoice.core.data.ClockVibrationLevel
import com.chessvoice.core.data.ClockVisualTheme
import com.chessvoice.core.data.ProClockConfig
import com.chessvoice.core.data.ProLedClockSettings
import com.chessvoice.core.data.ProLedClockState

internal enum class ClockDialogTab(val labelEs: String) {
    ARBITER("Árbitro"),
    RHYTHM("Ritmo"),
    STYLE("Estilo")
}

/**
 * Diálogo compacto de 3 pestañas (`Árbitro` · `Ritmo` · `Estilo`) optimizado para landscape
 * `1600×720` y `2400×1080` (`AUT-101`): cabecera fija, pestañas fijas y botón `Listo` siempre visible.
 */
@Composable
internal fun ProLedClockSettingsDialog(
    clock: ProLedClockState,
    palette: LedClockPalette,
    standaloneMode: Boolean,
    initialTab: ClockDialogTab = ClockDialogTab.ARBITER,
    onClockChange: (ProLedClockState) -> Unit,
    onOpenPaceChart: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var selectedSide by remember { mutableStateOf(clock.activeSide ?: ClockSide.WHITE) }
    var illegalBonusMs by remember { mutableLongStateOf(ProLedClockState.ILLEGAL_STANDARD_BONUS_MS) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = palette.panelFill,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 336.dp)
                .border(1.5.dp, palette.activeBorder.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                // Cabecera fija + barra de 3 pestañas
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Reloj de torneo",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        ClockDialogTab.entries.forEach { tab ->
                            val sel = activeTab == tab
                            Surface(
                                color = if (sel) palette.accentText else palette.controlSurface,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp)
                                    .border(
                                        1.dp,
                                        if (sel) palette.accentText else palette.inactiveBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { activeTab = tab }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = tab.labelEs,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (sel) palette.onAccent else palette.mutedText,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = palette.mutedText, modifier = Modifier.size(18.dp))
                    }
                }

                HorizontalDivider(
                    color = palette.inactiveBorder.copy(alpha = 0.55f),
                    modifier = Modifier.padding(vertical = 6.dp)
                )

                // Contenido desplazable acotado para no perder nunca `Listo`
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (activeTab) {
                            ClockDialogTab.ARBITER -> ArbiterTabContent(
                                clock = clock,
                                palette = palette,
                                selectedSide = selectedSide,
                                illegalBonusMs = illegalBonusMs,
                                onSelectSide = { selectedSide = it },
                                onSelectIllegalBonus = { illegalBonusMs = it },
                                onClockChange = onClockChange
                            )
                            ClockDialogTab.RHYTHM -> RhythmTabContent(
                                clock = clock,
                                palette = palette,
                                standaloneMode = standaloneMode,
                                onClockChange = onClockChange
                            )
                            ClockDialogTab.STYLE -> StyleTabContent(
                                clock = clock,
                                palette = palette,
                                onClockChange = onClockChange
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = palette.inactiveBorder.copy(alpha = 0.55f),
                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                )

                // Footer fijo con estado/deshacer/ritmo + botón Listo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (clock.hasUndoSnapshot) {
                            TextButton(
                                onClick = { onClockChange(clock.undoLastArbiterEdit()) },
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = "Deshacer",
                                    tint = palette.accentText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Deshacer", color = palette.accentText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (onOpenPaceChart != null && clock.totalRecordedMoves > 0) {
                            TextButton(
                                onClick = onOpenPaceChart,
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("Ver ritmo", color = palette.accentText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (!clock.hasUndoSnapshot && (onOpenPaceChart == null || clock.totalRecordedMoves == 0)) {
                            Text(
                                text = if (clock.canAdjustArbitral) "Reloj en pausa · listo para editar" else "Bandera bloqueada · reinicia",
                                color = palette.mutedText.copy(alpha = 0.8f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentText,
                            contentColor = palette.onAccent
                        ),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Listo", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ArbiterTabContent(
    clock: ProLedClockState,
    palette: LedClockPalette,
    selectedSide: ClockSide,
    illegalBonusMs: Long,
    onSelectSide: (ClockSide) -> Unit,
    onSelectIllegalBonus: (Long) -> Unit,
    onClockChange: (ProLedClockState) -> Unit
) {
    val editable = clock.canAdjustArbitral
    val sideMs = clock.remainingMs(selectedSide)
    val canEditTime = editable && clock.settings.system != ClockSystemType.UNLIMITED

    // Fila superior: selección de bando + tiempo actual + ilegales
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(ClockSide.WHITE, ClockSide.BLACK).forEach { side ->
            val sel = selectedSide == side
            val name = if (side == ClockSide.WHITE) "Blancas" else "Negras"
            val t = ProLedClockState.formatClockParts(clock.remainingMs(side), false).combinedText
            val illegals = clock.illegalMovesFor(side)
            Surface(
                color = if (sel) palette.accentText.copy(alpha = 0.22f) else palette.controlSurface,
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier
                    .weight(1f)
                    .border(
                        width = if (sel) 1.5.dp else 1.dp,
                        color = if (sel) palette.accentText else palette.inactiveBorder,
                        shape = RoundedCornerShape(9.dp)
                    )
                    .clickable { onSelectSide(side) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$name · $t",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (sel) Color.White else palette.mutedText
                    )
                    if (illegals > 0) {
                        Text(
                            text = "Ilegal $illegals/2",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (illegals >= 2) palette.criticalColor else palette.lowTimeColor
                        )
                    }
                }
            }
        }
    }

    // Penalizaciones rápidas de jugada ilegal (+2m estándar / +1m blitz al rival)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val bonusMin = (illegalBonusMs / 60_000L).toInt()
        ClockChip(
            label = "+2m std",
            selected = illegalBonusMs == ProLedClockState.ILLEGAL_STANDARD_BONUS_MS,
            palette = palette,
            onClick = { onSelectIllegalBonus(ProLedClockState.ILLEGAL_STANDARD_BONUS_MS) }
        )
        ClockChip(
            label = "+1m blitz",
            selected = illegalBonusMs == ProLedClockState.ILLEGAL_BLITZ_BONUS_MS,
            palette = palette,
            onClick = { onSelectIllegalBonus(ProLedClockState.ILLEGAL_BLITZ_BONUS_MS) }
        )
        Surface(
            color = palette.lowTimeColor.copy(alpha = 0.22f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .weight(1f)
                .border(1.dp, palette.lowTimeColor, RoundedCornerShape(8.dp))
                .clickable(enabled = editable) {
                    onClockChange(clock.applyIllegalMovePenalty(ClockSide.WHITE, illegalBonusMs))
                }
                .padding(vertical = 6.dp, horizontal = 6.dp)
        ) {
            Text(
                text = "Ilegal B → +${bonusMin}m N",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = palette.lowTimeColor,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
        Surface(
            color = palette.lowTimeColor.copy(alpha = 0.22f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .weight(1f)
                .border(1.dp, palette.lowTimeColor, RoundedCornerShape(8.dp))
                .clickable(enabled = editable) {
                    onClockChange(clock.applyIllegalMovePenalty(ClockSide.BLACK, illegalBonusMs))
                }
                .padding(vertical = 6.dp, horizontal = 6.dp)
        ) {
            Text(
                text = "Ilegal N → +${bonusMin}m B",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = palette.lowTimeColor,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }

    if (clock.hasReachedIllegalLimit(ClockSide.WHITE) || clock.hasReachedIllegalLimit(ClockSide.BLACK)) {
        val offenderLabel = when {
            clock.hasReachedIllegalLimit(ClockSide.WHITE) && clock.hasReachedIllegalLimit(ClockSide.BLACK) -> "Ambos bandos"
            clock.hasReachedIllegalLimit(ClockSide.WHITE) -> "Blancas"
            else -> "Negras"
        }
        Surface(
            color = palette.criticalColor.copy(alpha = 0.18f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.criticalColor, RoundedCornerShape(8.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = palette.criticalColor, modifier = Modifier.size(14.dp))
                Text(
                    text = "$offenderLabel alcanzó 2/2 jugadas ilegales. El árbitro decide el resultado.",
                    fontSize = 10.5.sp,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    // 9 botones rápidos de ajuste de tiempo (`-2m`..`+2m`) para el bando seleccionado
    if (canEditTime) {
        val quickDeltas = listOf(
            "-2m" to -120_000L,
            "-1m" to -60_000L,
            "-10s" to -10_000L,
            "-1s" to -1_000L,
            "+1s" to 1_000L,
            "+10s" to 10_000L,
            "+30s" to 30_000L,
            "+1m" to 60_000L,
            "+2m" to 120_000L
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            quickDeltas.forEach { (txt, delta) ->
                Surface(
                    color = palette.controlSurface,
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, palette.inactiveBorder, RoundedCornerShape(7.dp))
                        .clickable { onClockChange(clock.adjustTime(selectedSide, delta)) }
                ) {
                    Text(
                        text = txt,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (delta > 0L) palette.accentText else palette.mutedText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
        }

        // Editor exacto H:MM:SS + ajuste de Jugadas / Byo-yomi en la misma fila
        val totalSecs = (sideMs / 1_000L).toInt()
        var editH by remember(selectedSide, sideMs) { mutableIntStateOf(totalSecs / 3600) }
        var editM by remember(selectedSide, sideMs) { mutableIntStateOf((totalSecs % 3600) / 60) }
        var editS by remember(selectedSide, sideMs) { mutableIntStateOf(totalSecs % 60) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Exacto:", color = palette.mutedText, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
            MiniNumberStepper("h", editH, palette, { editH = (editH - 1).coerceAtLeast(0) }, { editH = (editH + 1).coerceAtMost(2) })
            MiniNumberStepper("m", editM, palette, { editM = (editM - 1).coerceAtLeast(0) }, { editM = (editM + 1).coerceAtMost(59) })
            MiniNumberStepper("s", editS, palette, { editS = (editS - 1).coerceAtLeast(0) }, { editS = (editS + 1).coerceAtMost(59) })
            Surface(
                color = palette.accentText,
                shape = RoundedCornerShape(7.dp),
                modifier = Modifier.clickable {
                    val targetMs = ((editH * 3600L) + (editM * 60L) + editS) * 1_000L
                    onClockChange(clock.setExactTime(selectedSide, targetMs))
                }
            ) {
                Text(
                    "Aplicar",
                    color = palette.onAccent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            MiniNumberStepper(
                unit = "jug",
                value = clock.movesFor(selectedSide),
                palette = palette,
                onMinus = { onClockChange(clock.adjustMoves(selectedSide, -1)) },
                onPlus = { onClockChange(clock.adjustMoves(selectedSide, 1)) }
            )
            if (clock.settings.system == ClockSystemType.BYO_YOMI) {
                MiniNumberStepper(
                    unit = "byo",
                    value = clock.periodsLeft(selectedSide),
                    palette = palette,
                    onMinus = { onClockChange(clock.adjustByoYomiPeriods(selectedSide, -1)) },
                    onPlus = { onClockChange(clock.adjustByoYomiPeriods(selectedSide, 1)) }
                )
            }
        }
    }
}

@Composable
private fun RhythmTabContent(
    clock: ProLedClockState,
    palette: LedClockPalette,
    standaloneMode: Boolean,
    onClockChange: (ProLedClockState) -> Unit
) {
    val s = clock.settings
    val allowedSystems = if (standaloneMode) {
        ClockSystemType.entries
    } else {
        listOf(ClockSystemType.FISCHER, ClockSystemType.UNLIMITED)
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        allowedSystems.forEach { sys ->
            ClockChip(
                label = sys.labelEs,
                selected = s.system == sys,
                palette = palette,
                onClick = { onClockChange(clock.selectSystem(sys)) }
            )
        }
    }
    if (standaloneMode && s.system != ClockSystemType.UNLIMITED) {
        ClockProToggleRow("Tiempos asimétricos (B ≠ N)", s.asymmetric, palette) { asym ->
            onClockChange(
                clock.updateSettings(resetTimes = true) { cur ->
                    cur.copy(asymmetric = asym, blackConfig = if (asym) cur.blackConfig else cur.whiteConfig)
                }
            )
        }
    }
    if (!s.asymmetric && (s.system == ClockSystemType.FISCHER || s.system == ClockSystemType.UNLIMITED)) {
        ClassicTimeControlPicker(
            selected = clock.currentTimeControlPreset(),
            onSelect = { preset -> onClockChange(clock.applyTimeControlPreset(preset)) },
            compact = true,
            accentColor = palette.accentText,
            onAccentColor = palette.onAccent,
            proConfig = if (standaloneMode) s.toProClockConfig() else null,
            onProConfigChange = if (standaloneMode) { cfg ->
                onClockChange(
                    clock.updateSettings(resetTimes = true) { cur ->
                        cur.copy(
                            system = cfg.system,
                            stages = cfg.safeStages,
                            whiteConfig = cur.whiteConfig.copy(
                                incrementFromMove = cfg.safeIncrementFromMove,
                                moveTimeMs = cfg.safeMoveTimeMs
                            ),
                            blackConfig = cur.blackConfig.copy(
                                incrementFromMove = cfg.safeIncrementFromMove,
                                moveTimeMs = cfg.safeMoveTimeMs
                            )
                        )
                    }
                )
            } else null,
            allowAdvancedSystems = standaloneMode
        )
    } else if (s.system != ClockSystemType.UNLIMITED) {
        val sides = if (s.asymmetric) listOf(ClockSide.WHITE, ClockSide.BLACK) else listOf(ClockSide.WHITE)
        sides.forEach { side ->
            val cfg = s.configFor(side)
            val prefix = if (s.asymmetric) (if (side == ClockSide.WHITE) "Blancas · " else "Negras · ") else ""
            SideConfigSteppers(prefix, s.system, cfg, palette) { transform ->
                onClockChange(clock.updateSideConfig(side, transform))
            }
        }
    }
}

@Composable
private fun StyleTabContent(
    clock: ProLedClockState,
    palette: LedClockPalette,
    onClockChange: (ProLedClockState) -> Unit
) {
    val s = clock.settings
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        ClockVisualTheme.entries.forEach { theme ->
            ClockChip(
                label = theme.labelEs,
                selected = s.visualTheme == theme,
                palette = palette,
                onClick = { onClockChange(clock.updateSettings { it.copy(visualTheme = theme) }) }
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Vibración:", color = palette.mutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        ClockVibrationLevel.entries.forEach { lvl ->
            Box(modifier = Modifier.weight(1f)) {
                ClockChip(
                    label = if (lvl == ClockVibrationLevel.STRONG) "Fuerte 70 ms" else lvl.labelEs,
                    selected = s.vibrationLevel == lvl,
                    palette = palette,
                    fillMaxWidth = true,
                    onClick = { onClockChange(clock.updateSettings { it.copy(vibrationLevel = lvl) }) }
                )
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Tono clic:", color = palette.mutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        ClockClickToneProfile.entries.forEach { tone ->
            Box(modifier = Modifier.weight(1f)) {
                ClockChip(
                    label = tone.labelEs,
                    selected = s.clickToneProfile == tone,
                    palette = palette,
                    fillMaxWidth = true,
                    onClick = { onClockChange(clock.updateSettings { it.copy(clickToneProfile = tone) }) }
                )
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Etiquetas:", color = palette.mutedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        ClockLabelMode.entries.forEach { mode ->
            Box(modifier = Modifier.weight(1f)) {
                ClockChip(
                    label = when (mode) {
                        ClockLabelMode.WHITE_BLACK -> "B / N"
                        ClockLabelMode.NEUTRAL -> "Jug. 1 / 2"
                        ClockLabelMode.CUSTOM -> "Nombres"
                    },
                    selected = s.labelMode == mode,
                    palette = palette,
                    fillMaxWidth = true,
                    onClick = { onClockChange(clock.updateSettings { it.copy(labelMode = mode) }) }
                )
            }
        }
    }
    if (s.labelMode == ClockLabelMode.CUSTOM) {
        val tfColors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = palette.accentText,
            unfocusedBorderColor = palette.inactiveBorder,
            focusedLabelColor = palette.accentText,
            unfocusedLabelColor = palette.mutedText
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = s.customWhiteLabel,
                onValueChange = { raw ->
                    onClockChange(clock.updateSettings { it.copy(customWhiteLabel = raw.take(ProLedClockSettings.MAX_CUSTOM_LABEL_LEN)) })
                },
                label = { Text("Bando 1", fontSize = 10.sp) },
                singleLine = true,
                colors = tfColors,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = s.customBlackLabel,
                onValueChange = { raw ->
                    onClockChange(clock.updateSettings { it.copy(customBlackLabel = raw.take(ProLedClockSettings.MAX_CUSTOM_LABEL_LEN)) })
                },
                label = { Text("Bando 2", fontSize = 10.sp) },
                singleLine = true,
                colors = tfColors,
                modifier = Modifier.weight(1f)
            )
        }
    }
    // Toggles en 2 columnas compactas para landscape sin scroll largo
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ClockProToggleRow("Décimas < 20 s", s.showTenthsUnder20s, palette) { on ->
                onClockChange(clock.updateSettings { it.copy(showTenthsUnder20s = on) })
            }
            ClockProToggleRow("Inclinación LED", s.italicSlantEnabled, palette) { on ->
                onClockChange(clock.updateSettings { it.copy(italicSlantEnabled = on) })
            }
            ClockProToggleRow("Sonido de clic", s.soundsEnabled, palette) { on ->
                onClockChange(clock.updateSettings { it.copy(soundsEnabled = on) })
            }
            ClockProToggleRow("Candado arbitral", s.arbiterLockEnabled, palette) { on ->
                onClockChange(clock.updateSettings { it.copy(arbiterLockEnabled = on) })
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ClockProToggleRow("Aviso últimos 10 s", s.final10sBeepEnabled, palette) { on ->
                onClockChange(clock.updateSettings { it.copy(final10sBeepEnabled = on) })
            }
            ClockProToggleRow("Vertical (frente a frente)", s.verticalDisplay, palette) { on ->
                onClockChange(clock.updateSettings { it.copy(verticalDisplay = on) })
            }
            ClockProToggleRow("Tocar cualquier lado", s.allowClicksEverywhere, palette) { on ->
                onClockChange(clock.updateSettings { it.copy(allowClicksEverywhere = on) })
            }
        }
    }
}

@Composable
private fun MiniNumberStepper(
    unit: String,
    value: Int,
    palette: LedClockPalette,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .background(palette.controlSurface, RoundedCornerShape(7.dp))
            .border(1.dp, palette.inactiveBorder, RoundedCornerShape(7.dp))
            .padding(horizontal = 3.dp, vertical = 2.dp)
    ) {
        Text(
            "-",
            color = palette.accentText,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier.clickable(onClick = onMinus).padding(horizontal = 4.dp, vertical = 2.dp)
        )
        Text(
            text = "$value$unit",
            fontFamily = FontFamily.Monospace,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            "+",
            color = palette.accentText,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier.clickable(onClick = onPlus).padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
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
        .padding(horizontal = 9.dp, vertical = 5.dp)
    Box(modifier = mod, contentAlignment = Alignment.Center) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (selected) palette.onAccent else Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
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
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
            ClockSystemType.MOVE_TIME -> ProStepperRow(
                label = "${prefix}Segundos por jugada",
                valueText = "${config.moveTimeSeconds} s",
                palette = palette,
                onMinus = { onUpdate { it.copy(moveTimeMs = (it.moveTimeSeconds - 5).coerceAtLeast(5) * 1_000L) } },
                onPlus = { onUpdate { it.copy(moveTimeMs = (it.moveTimeSeconds + 5).coerceAtMost(300) * 1_000L) } }
            )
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
        Text(label, color = palette.mutedText, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(modifier = Modifier.width(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .background(palette.backdrop, RoundedCornerShape(6.dp))
                    .border(1.dp, palette.inactiveBorder, RoundedCornerShape(6.dp))
                    .clickable(onClick = onMinus),
                contentAlignment = Alignment.Center
            ) { Text("-", color = palette.accentText, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
            Text(valueText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .background(palette.backdrop, RoundedCornerShape(6.dp))
                    .border(1.dp, palette.inactiveBorder, RoundedCornerShape(6.dp))
                    .clickable(onClick = onPlus),
                contentAlignment = Alignment.Center
            ) { Text("+", color = palette.accentText, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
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
            .height(31.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accentText
            )
        )
    }
}
