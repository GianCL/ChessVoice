package com.chessvoice.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chessvoice.app.ui.components.rememberChessClockSoundPlayer
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.chess.ClockTimeSystem
import kotlinx.coroutines.delay

// Paleta fiel a la captura de referencia (bloques oscuros + glow ámbar + 7 segmentos blanco puro)
private val ClockBackdrop = Color(0xFF282F31)
private val ClockPanelFill = Color(0xFF222729)
private val ClockInactiveBorder = Color(0xFF4C5356)
private val ClockAmber = Color(0xFFF5A623)
private val ClockAmberGlow = Color(0xFFFFB02E)
private val ClockWarningCoral = Color(0xFFE5534B)
private val ClockMutedLabel = Color(0xFFD5DADB)

/**
 * Reloj de torneo desacoplado con paridad visual a la captura de referencia:
 * - Dos paneles grandes oscuros en formato apaisado por defecto (toggle `Vertical display`).
 * - Borde ámbar brillante con glow suave en el turno activo y borde gris fino en el inactivo.
 * - Dígitos estilo 7-segmentos en `Canvas` (sin fuentes externas).
 * - Barra inferior compacta con `-` (o `+inc` Fischer) y `Total moves` en ámbar.
 * - Vibración fuerte (`70 ms`, `VibratorManager` / `VibrationEffect`), sonido opcional y ajustes compactos.
 */
@Composable
fun SimpleChessClockScreen(
    externalClock: ChessClockState? = null,
    onExternalClockChange: ((ChessClockState) -> Unit)? = null,
    manageTickLoopInternally: Boolean = externalClock == null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 65) }.getOrNull()
    }
    val clockSoundPlayer = rememberChessClockSoundPlayer()

    var localClock by remember { mutableStateOf(ChessClockState()) }
    val clock = externalClock ?: localClock
    fun updateClock(next: ChessClockState) {
        if (onExternalClockChange != null) {
            onExternalClockChange(next)
        } else {
            localClock = next
        }
    }
    var showSettings by remember { mutableStateOf(false) }

    // Apaisado por defecto, con opción de pantalla vertical; restaura `portrait` al salir.
    DisposableEffect(activity, clock.settings.verticalDisplay) {
        val target = if (clock.settings.verticalDisplay) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        activity?.requestedOrientation = target
        onDispose { }
    }
    DisposableEffect(activity) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            runCatching { toneGenerator?.release() }
        }
    }

    // Tick monotónico cada 100 ms solo cuando este composable gestiona el estado local
    LaunchedEffect(clock.phase, manageTickLoopInternally) {
        while (manageTickLoopInternally && clock.phase == ClockPhase.RUNNING) {
            delay(100L)
            updateClock(clock.tick(SystemClock.elapsedRealtime()))
        }
    }

    // Auto-pausa segura al bloquear pantalla o salir a segundo plano
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                updateClock(clock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun emitFeedback() {
        triggerStrongClockVibration(
            context = context,
            view = view,
            enabled = clock.settings.vibratorEnabled
        )
        clockSoundPlayer.playClick(enabled = clock.settings.soundsEnabled && !clock.muted)
    }

    fun handleTap(side: ClockSide) {
        val next = clock.tapSide(side, SystemClock.elapsedRealtime())
        if (next != clock) {
            emitFeedback()
            updateClock(next)
        }
    }

    if (showSettings) {
        ClockSettingsDialog(
            clock = clock,
            onClockChange = { updateClock(it) },
            onDismiss = { showSettings = false }
        )
    }

    val primaryActionLabel = when {
        clock.phase == ClockPhase.READY -> "START"
        clock.arbiterPaused -> "ARBITRO"
        clock.phase == ClockPhase.RUNNING -> "PAUSE"
        clock.phase == ClockPhase.PAUSED -> "RESUME"
        else -> "FLAGGED"
    }

    // Alerta breve al entrar en los últimos 10 segundos del turno activo.
    val activeInFinal10 = clock.phase == ClockPhase.RUNNING &&
        clock.activeSide != null &&
        clock.isInFinalCountdown(clock.activeSide!!)
    LaunchedEffect(activeInFinal10) {
        if (activeInFinal10) {
            triggerStrongClockVibration(context, view, enabled = clock.settings.vibratorEnabled)
            if (clock.settings.soundsEnabled) {
                runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 120) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ClockBackdrop)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (clock.settings.verticalDisplay) {
            // Modo vertical opcional (dos jugadores frente a frente)
            ClockPanelWithBar(
                side = ClockSide.BLACK,
                clock = clock,
                rotated = true,
                onTap = { handleTap(ClockSide.BLACK) },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            CompactClockControlBar(
                primaryLabel = primaryActionLabel,
                phase = clock.phase,
                arbiterPaused = clock.arbiterPaused,
                flaggedSide = clock.flaggedSide,
                onBack = onBack,
                onPrimaryAction = {
                    val now = SystemClock.elapsedRealtime()
                    updateClock(
                        when {
                            clock.phase == ClockPhase.READY -> clock.startIfReady(now)
                            clock.arbiterPaused -> clock
                            clock.phase == ClockPhase.RUNNING || clock.phase == ClockPhase.PAUSED -> clock.togglePause(now)
                            else -> clock
                        }
                    )
                },
                onArbiterPause = { updateClock(clock.toggleArbiterPause(SystemClock.elapsedRealtime())) },
                onReset = { updateClock(clock.reset()) },
                onOpenSettings = { showSettings = true }
            )
            ClockPanelWithBar(
                side = ClockSide.WHITE,
                clock = clock,
                rotated = false,
                onTap = { handleTap(ClockSide.WHITE) },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else {
            // Layout apaisado fiel a la captura de referencia
            CompactClockControlBar(
                primaryLabel = primaryActionLabel,
                phase = clock.phase,
                arbiterPaused = clock.arbiterPaused,
                flaggedSide = clock.flaggedSide,
                onBack = onBack,
                onPrimaryAction = {
                    val now = SystemClock.elapsedRealtime()
                    updateClock(
                        when {
                            clock.phase == ClockPhase.READY -> clock.startIfReady(now)
                            clock.arbiterPaused -> clock
                            clock.phase == ClockPhase.RUNNING || clock.phase == ClockPhase.PAUSED -> clock.togglePause(now)
                            else -> clock
                        }
                    )
                },
                onArbiterPause = { updateClock(clock.toggleArbiterPause(SystemClock.elapsedRealtime())) },
                onReset = { updateClock(clock.reset()) },
                onOpenSettings = { showSettings = true }
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ClockPanelWithBar(
                    side = ClockSide.WHITE,
                    clock = clock,
                    rotated = false,
                    onTap = { handleTap(ClockSide.WHITE) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                ClockPanelWithBar(
                    side = ClockSide.BLACK,
                    clock = clock,
                    rotated = false,
                    onTap = { handleTap(ClockSide.BLACK) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun CompactClockControlBar(
    primaryLabel: String,
    phase: ClockPhase,
    arbiterPaused: Boolean,
    flaggedSide: ClockSide?,
    onBack: () -> Unit,
    onPrimaryAction: () -> Unit,
    onArbiterPause: () -> Unit,
    onReset: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isFlagLocked = phase == ClockPhase.FLAGGED
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Volver",
                tint = ClockMutedLabel,
                modifier = Modifier.size(20.dp)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isFlagLocked) {
                Surface(
                    color = ClockWarningCoral.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.border(1.dp, ClockWarningCoral, RoundedCornerShape(8.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Flag, contentDescription = null, tint = ClockWarningCoral, modifier = Modifier.size(14.dp))
                        val sideName = if (flaggedSide == ClockSide.WHITE) "BLANCAS" else "NEGRAS"
                        Text("BANDERA $sideName · BLOQUEADO", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD8D6))
                    }
                }
            } else {
                Surface(
                    color = when {
                        arbiterPaused -> Color(0xFF2B3539)
                        phase == ClockPhase.RUNNING -> Color(0xFF3A4245)
                        else -> ClockAmber
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable(enabled = !arbiterPaused, onClick = onPrimaryAction)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (phase == ClockPhase.RUNNING) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = primaryLabel,
                            tint = if (phase == ClockPhase.RUNNING || arbiterPaused) ClockAmber else Color(0xFF1A1E20),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = primaryLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            color = if (phase == ClockPhase.RUNNING || arbiterPaused) ClockAmber else Color(0xFF1A1E20)
                        )
                    }
                }
                Surface(
                    color = if (arbiterPaused) Color(0xFF1E4C7A) else ClockPanelFill,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .border(1.dp, if (arbiterPaused) Color(0xFF64B5F6) else ClockAmber.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .clickable(enabled = phase == ClockPhase.RUNNING || phase == ClockPhase.PAUSED, onClick = onArbiterPause)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (arbiterPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = "Pausa arbitral",
                            tint = if (arbiterPaused) Color.White else ClockAmber,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (arbiterPaused) "Reanudar árbitro" else "Pausa arbitral",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (arbiterPaused) Color.White else ClockAmber
                        )
                    }
                }
            }
            Surface(
                color = ClockPanelFill,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .border(1.dp, ClockInactiveBorder, RoundedCornerShape(8.dp))
                    .clickable(onClick = onReset)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "RESET", tint = ClockMutedLabel, modifier = Modifier.size(14.dp))
                    Text("RESET", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = ClockMutedLabel)
                }
            }
        }
        IconButton(onClick = onOpenSettings, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "Ajustes de reloj",
                tint = ClockAmber,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ClockPanelWithBar(
    side: ClockSide,
    clock: ChessClockState,
    rotated: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = clock.phase == ClockPhase.RUNNING && clock.activeSide == side
    val isFlagged = clock.phase == ClockPhase.FLAGGED && clock.flaggedSide == side
    val isWarning = clock.isInMainTimeWarning(side)
    val isFinal10 = clock.isInFinalCountdown(side)
    val accentColor = when {
        isFlagged || (isActive && (isFinal10 || isWarning)) -> ClockWarningCoral
        clock.arbiterPaused -> Color(0xFF64B5F6)
        isActive -> ClockAmber
        else -> ClockInactiveBorder
    }
    val glowColor = when {
        isFlagged || (isActive && (isFinal10 || isWarning)) -> ClockWarningCoral
        clock.arbiterPaused -> Color(0xFF64B5F6)
        isActive -> ClockAmberGlow
        else -> Color.Transparent
    }
    val leftTagValue = if (clock.effectiveIncrementMs > 0L) {
        "+${clock.effectiveIncrementMs / 1_000L}s"
    } else {
        "-"
    }
    val leftTagHeader = if (clock.effectiveIncrementMs > 0L) "Fischer" else "-"

    Column(
        modifier = modifier
            .rotate(if (rotated) 180f else 0f)
            .clickable(enabled = !clock.isFlagLocked && !clock.arbiterPaused, onClick = onTap),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Bloque principal oscuro con borde ámbar + halo glow cuando está activo
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .drawBehind {
                    val cr = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    if (isActive || isFlagged) {
                        // Capas suaves de glow ámbar alrededor del borde activo
                        drawRoundRect(
                            color = glowColor.copy(alpha = 0.14f),
                            topLeft = Offset(-7.dp.toPx(), -7.dp.toPx()),
                            size = Size(size.width + 14.dp.toPx(), size.height + 14.dp.toPx()),
                            cornerRadius = cr,
                            style = Stroke(width = 10.dp.toPx())
                        )
                        drawRoundRect(
                            color = glowColor.copy(alpha = 0.30f),
                            topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                            size = Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()),
                            cornerRadius = cr,
                            style = Stroke(width = 4.dp.toPx())
                        )
                    }
                    drawRoundRect(
                        color = ClockPanelFill,
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        color = accentColor,
                        cornerRadius = cr,
                        style = Stroke(width = if (isActive || isFlagged) 2.2.dp.toPx() else 1.2.dp.toPx())
                    )
                }
                .padding(horizontal = 22.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isFlagged) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = "Bandera caída",
                        tint = ClockWarningCoral,
                        modifier = Modifier.size(42.dp)
                    )
                    SevenSegmentClockText(
                        text = "0:00",
                        color = Color.White,
                        modifier = Modifier.weight(1f, fill = false).height(88.dp)
                    )
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val displayText = ChessClockState.formatRemainingMs(clock.remainingMs(side))
                    val targetH = (maxHeight * 0.50f).coerceIn(48.dp, 124.dp)
                    SevenSegmentClockText(
                        text = displayText,
                        color = when {
                            isFinal10 && isActive -> Color(0xFFFF6B63)
                            isWarning && isActive -> Color(0xFFFFD8D6)
                            else -> Color.White
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.90f)
                            .height(targetH)
                    )
                    if (isFinal10 && isActive) {
                        Surface(
                            color = ClockWarningCoral,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Text(
                                text = "¡ÚLTIMOS 10 s!",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else if (clock.arbiterPaused && clock.activeSide == side) {
                        Surface(
                            color = Color(0xFF1E4C7A),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Text(
                                text = "PAUSA ARBITRAL",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // Barra inferior compacta bajo cada bloque (`-` / `+inc` y `Total moves` en ámbar)
        Box(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .height(48.dp)
                .background(ClockPanelFill)
                .border(1.dp, ClockInactiveBorder.copy(alpha = 0.75f))
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Text(
                        text = leftTagHeader,
                        fontSize = 12.sp,
                        color = ClockMutedLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = leftTagValue,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ClockAmber
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Total moves",
                        fontSize = 12.sp,
                        color = ClockMutedLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = clock.movesFor(side).toString(),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ClockAmber
                    )
                }
            }
        }
    }
}

/**
 * Renderizador ligero de 7 segmentos en `Canvas` para dígitos `0-9` y `:` (sin fuentes externas).
 */
@Composable
private fun SevenSegmentClockText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (text.isEmpty()) return@Canvas
        // Ancho relativo por carácter: dígitos = 1.0, ':' = 0.42, espacio = 0.24
        val gapRatio = 0.24f
        val units = text.sumOf { (if (it == ':') 0.42f else 1.0f).toDouble() }.toFloat() +
            gapRatio * (text.length - 1).coerceAtLeast(0)
        val digitAspect = 0.56f
        val maxHByWidth = size.width / (units * digitAspect)
        val digitH = minOf(size.height, maxHByWidth)
        val digitW = digitH * digitAspect
        val colonW = digitW * 0.42f
        val gap = digitW * gapRatio
        val totalW = text.sumOf { (if (it == ':') colonW else digitW).toDouble() }.toFloat() +
            gap * (text.length - 1).coerceAtLeast(0)
        var x = (size.width - totalW) * 0.5f
        val y = (size.height - digitH) * 0.5f
        val segT = (digitW * 0.17f).coerceAtLeast(2f)

        text.forEach { ch ->
            if (ch == ':') {
                val dot = segT * 1.05f
                val cx = x + (colonW - dot) * 0.5f
                drawRect(color = color, topLeft = Offset(cx, y + digitH * 0.27f - dot * 0.5f), size = Size(dot, dot))
                drawRect(color = color, topLeft = Offset(cx, y + digitH * 0.73f - dot * 0.5f), size = Size(dot, dot))
                x += colonW + gap
            } else {
                drawSevenSegDigit(ch, x, y, digitW, digitH, segT, color)
                x += digitW + gap
            }
        }
    }
}

private fun DrawScope.drawSevenSegDigit(
    ch: Char,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    t: Float,
    color: Color
) {
    // Máscara de segmentos: a(top), b(tr), c(br), d(bot), e(bl), f(tl), g(mid)
    val mask = when (ch) {
        '0' -> 0b1111110
        '1' -> 0b0110000
        '2' -> 0b1101101
        '3' -> 0b1111001
        '4' -> 0b0110011
        '5' -> 0b1011011
        '6' -> 0b1011111
        '7' -> 0b1110000
        '8' -> 0b1111111
        '9' -> 0b1111011
        else -> 0
    }
    val g = t * 0.16f // pequeña separación limpia entre segmentos
    val midY = y + h * 0.5f
    val ht = t * 0.5f

    fun hSeg(sx: Float, sy: Float, len: Float) {
        if (len <= t) return
        val p = Path().apply {
            moveTo(sx, sy)
            lineTo(sx + ht, sy - ht)
            lineTo(sx + len - ht, sy - ht)
            lineTo(sx + len, sy)
            lineTo(sx + len - ht, sy + ht)
            lineTo(sx + ht, sy + ht)
            close()
        }
        drawPath(p, color)
    }

    fun vSeg(sx: Float, sy: Float, len: Float) {
        if (len <= t) return
        val p = Path().apply {
            moveTo(sx, sy)
            lineTo(sx + ht, sy + ht)
            lineTo(sx + ht, sy + len - ht)
            lineTo(sx, sy + len)
            lineTo(sx - ht, sy + len - ht)
            lineTo(sx - ht, sy + ht)
            close()
        }
        drawPath(p, color)
    }

    val hLen = w - t - g * 2f
    val vLen = h * 0.5f - t * 0.5f - g * 2f
    if ((mask and 0b1000000) != 0) hSeg(x + ht + g, y + ht, hLen)          // a
    if ((mask and 0b0100000) != 0) vSeg(x + w - ht, y + ht + g, vLen)      // b
    if ((mask and 0b0010000) != 0) vSeg(x + w - ht, midY + g, vLen)        // c
    if ((mask and 0b0001000) != 0) hSeg(x + ht + g, y + h - ht, hLen)      // d
    if ((mask and 0b0000100) != 0) vSeg(x + ht, midY + g, vLen)            // e
    if ((mask and 0b0000010) != 0) vSeg(x + ht, y + ht + g, vLen)          // f
    if ((mask and 0b0000001) != 0) hSeg(x + ht + g, midY, hLen)            // g
}

@Composable
private fun ClockSettingsDialog(
    clock: ChessClockState,
    onClockChange: (ChessClockState) -> Unit,
    onDismiss: () -> Unit
) {
    val s = clock.settings
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ClockPanelFill,
        title = {
            Text("Ajustes del reloj", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Sistema de tiempo", color = ClockAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClockTimeSystem.entries.forEach { sys ->
                        val selected = s.timeSystem == sys
                        Box(
                            modifier = Modifier
                                .background(
                                    color = if (selected) ClockAmber else ClockBackdrop,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .border(
                                    1.dp,
                                    if (selected) ClockAmber else ClockInactiveBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable(enabled = sys.implemented) {
                                    onClockChange(clock.selectTimeSystem(sys))
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (sys.implemented) sys.displayName else "${sys.displayName} (Pronto)",
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    selected -> Color(0xFF1A1E20)
                                    sys.implemented -> Color.White
                                    else -> ClockMutedLabel.copy(alpha = 0.45f)
                                }
                            )
                        }
                    }
                }

                // Presets rápidos
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClockPreset.ALL.forEach { preset ->
                        val selected = clock.preset.id == preset.id
                        Box(
                            modifier = Modifier
                                .background(if (selected) ClockAmber.copy(alpha = 0.25f) else ClockBackdrop, RoundedCornerShape(8.dp))
                                .border(1.dp, if (selected) ClockAmber else ClockInactiveBorder, RoundedCornerShape(8.dp))
                                .clickable { onClockChange(clock.selectPreset(preset)) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(preset.label, fontSize = 11.5.sp, color = if (selected) ClockAmber else Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Steppers - / + de tiempo principal e incremento
                StepperRow(
                    label = "Tiempo principal",
                    valueText = "${clock.preset.baseMs / 60_000L} min",
                    onMinus = { onClockChange(clock.adjustMainMinutes(-1)) },
                    onPlus = { onClockChange(clock.adjustMainMinutes(1)) }
                )
                StepperRow(
                    label = "Incremento (Fischer)",
                    valueText = "${clock.preset.incrementMs / 1_000L} s",
                    onMinus = { onClockChange(clock.adjustIncrementSeconds(-1)) },
                    onPlus = { onClockChange(clock.adjustIncrementSeconds(1)) }
                )

                ClockToggleRow("Sounds", s.soundsEnabled) { on ->
                    onClockChange(clock.updateSettings { it.copy(soundsEnabled = on) })
                }
                ClockToggleRow("Vibrator", s.vibratorEnabled) { on ->
                    onClockChange(clock.updateSettings { it.copy(vibratorEnabled = on) })
                }
                ClockToggleRow("Vertical display", s.verticalDisplay) { on ->
                    onClockChange(clock.updateSettings { it.copy(verticalDisplay = on) })
                }
                ClockToggleRow("Main time warning (30 s)", s.mainTimeWarningEnabled) { on ->
                    onClockChange(clock.updateSettings { it.copy(mainTimeWarningEnabled = on) })
                }
                ClockToggleRow("Allow clicks everywhere", s.allowClicksEverywhere) { on ->
                    onClockChange(clock.updateSettings { it.copy(allowClicksEverywhere = on) })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Listo", color = ClockAmber, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = ClockMutedLabel, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(ClockBackdrop, RoundedCornerShape(6.dp))
                    .border(1.dp, ClockInactiveBorder, RoundedCornerShape(6.dp))
                    .clickable(onClick = onMinus),
                contentAlignment = Alignment.Center
            ) { Text("-", color = ClockAmber, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            Text(valueText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(ClockBackdrop, RoundedCornerShape(6.dp))
                    .border(1.dp, ClockInactiveBorder, RoundedCornerShape(6.dp))
                    .clickable(onClick = onPlus),
                contentAlignment = Alignment.Center
            ) { Text("+", color = ClockAmber, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        }
    }
}

@Composable
private fun ClockToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = Color.White, fontSize = 12.5.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF1A1E20),
                checkedTrackColor = ClockAmber
            )
        )
    }
}

/**
 * Vibración fuerte (`70 ms`, `DEFAULT_AMPLITUDE`) al pulsar el reloj con `VibratorManager`
 * (API 31+), `Vibrator` (API 26–30) y respaldo háptico seguro.
 */
private fun triggerStrongClockVibration(
    context: Context,
    view: View,
    enabled: Boolean
) {
    if (!enabled) return
    val vibrated = runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(70L, VibrationEffect.DEFAULT_AMPLITUDE))
            true
        } else {
            false
        }
    }.getOrDefault(false)
    if (!vibrated) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Mini-barra compacta del reloj 7-segmentos para mostrar dentro de `OtbCameraScreen` o
 * `PhysicalBoardScreen` sin interferir con `PAUSED_IDLE`, cámara ni inferencia.
 */
@Composable
fun OtbMiniClockStrip(
    clock: ChessClockState,
    onOpenFullClock: () -> Unit,
    onTogglePause: () -> Unit,
    onSwitchTurn: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val whiteActive = clock.phase == ClockPhase.RUNNING && clock.activeSide == ClockSide.WHITE
    val blackActive = clock.phase == ClockPhase.RUNNING && clock.activeSide == ClockSide.BLACK
    Surface(
        color = ClockPanelFill.copy(alpha = 0.94f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, if (clock.phase == ClockPhase.RUNNING) ClockAmber.copy(alpha = 0.7f) else ClockInactiveBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenFullClock)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "B ${ChessClockState.formatRemainingMs(clock.whiteRemainingMs)}",
                    fontSize = 12.5.sp,
                    fontWeight = if (whiteActive) FontWeight.Bold else FontWeight.Medium,
                    color = if (whiteActive) ClockAmber else Color.White
                )
                Text("·", color = ClockMutedLabel)
                Text(
                    text = "N ${ChessClockState.formatRemainingMs(clock.blackRemainingMs)}",
                    fontSize = 12.5.sp,
                    fontWeight = if (blackActive) FontWeight.Bold else FontWeight.Medium,
                    color = if (blackActive) ClockAmber else Color.White
                )
                Text(
                    text = "(${clock.preset.label})",
                    fontSize = 10.5.sp,
                    color = ClockMutedLabel
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onSwitchTurn != null && (clock.phase == ClockPhase.RUNNING || clock.phase == ClockPhase.READY)) {
                    Surface(
                        color = ClockAmber.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .border(1.dp, ClockAmber, RoundedCornerShape(6.dp))
                            .clickable(onClick = onSwitchTurn)
                    ) {
                        Text(
                            text = "Turno",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ClockAmber,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                if (clock.phase == ClockPhase.RUNNING || clock.phase == ClockPhase.PAUSED) {
                    Icon(
                        imageVector = if (clock.phase == ClockPhase.RUNNING) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (clock.phase == ClockPhase.RUNNING) "Pausar reloj" else "Reanudar reloj",
                        tint = ClockAmber,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(onClick = onTogglePause)
                    )
                }
                Text(
                    text = "Abrir reloj ›",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = ClockAmber
                )
            }
        }
    }
}
