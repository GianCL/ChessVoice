package com.chessvoice.app.ui.screens

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockPreset
import com.chessvoice.core.chess.ClockSide
import kotlinx.coroutines.delay

/**
 * Reloj de ajedrez físico independiente y desacoplado (`AUT-21-SIMPLE-CLOCK-COMPACT`).
 * No depende de `OtbCameraScreen` ni del motor; usa `SystemClock.elapsedRealtime()` y auto-pausa en `ON_PAUSE`.
 */
@Composable
fun SimpleChessClockScreen(
    onBack: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    var clock by remember { mutableStateOf(ChessClockState()) }

    // Actualización monotónica cada ~100 ms solo mientras corre el reloj
    LaunchedEffect(clock.phase) {
        while (clock.phase == ClockPhase.RUNNING) {
            delay(100L)
            clock = clock.tick(SystemClock.elapsedRealtime())
        }
    }

    // Auto-pausa segura al bloquear pantalla o salir a segundo plano
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                clock = clock.pauseOnLifecycle(SystemClock.elapsedRealtime())
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun handleTap(side: ClockSide) {
        val next = clock.tapSide(side, SystemClock.elapsedRealtime())
        if (next != clock) {
            if (!clock.muted) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            clock = next
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Reloj NEGRAS (rotado 180° para dos jugadores frente a frente)
        ClockPad(
            side = ClockSide.BLACK,
            clock = clock,
            rotated = true,
            onTap = { handleTap(ClockSide.BLACK) },
            modifier = Modifier.weight(1f)
        )

        // Barra central compacta: navegación, presets y controles
        Surface(
            color = ChessVoiceColors.Surface.copy(alpha = 0.94f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { clock = clock.togglePause(SystemClock.elapsedRealtime()) },
                            enabled = clock.phase == ClockPhase.RUNNING || clock.phase == ClockPhase.PAUSED,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (clock.phase == ClockPhase.RUNNING) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (clock.phase == ClockPhase.RUNNING) "Pausar" else "Reanudar",
                                tint = if (clock.phase == ClockPhase.RUNNING || clock.phase == ClockPhase.PAUSED) {
                                    ChessVoiceColors.AccentEmerald
                                } else {
                                    ChessVoiceColors.TextSecondary.copy(alpha = 0.45f)
                                }
                            )
                        }
                        IconButton(onClick = { clock = clock.reset() }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reiniciar", tint = ChessVoiceColors.AccentGold)
                        }
                        IconButton(onClick = { clock = clock.toggleMuted() }, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = if (clock.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (clock.muted) "Activar vibración" else "Silenciar",
                                tint = if (clock.muted) ChessVoiceColors.ErrorCoral else ChessVoiceColors.AccentBlue
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClockPreset.ALL.forEach { preset ->
                        val selected = clock.preset.id == preset.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated)
                                .border(
                                    1.dp,
                                    if (selected) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { clock = clock.selectPreset(preset) }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = preset.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else ChessVoiceColors.TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // Reloj BLANCAS
        ClockPad(
            side = ClockSide.WHITE,
            clock = clock,
            rotated = false,
            onTap = { handleTap(ClockSide.WHITE) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ClockPad(
    side: ClockSide,
    clock: ChessClockState,
    rotated: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = clock.phase == ClockPhase.RUNNING && clock.activeSide == side
    val isFlagged = clock.phase == ClockPhase.FLAGGED && clock.flaggedSide == side
    val isLowTime = clock.remainingMs(side) < 10_000L && clock.phase != ClockPhase.READY
    val bgColor = when {
        isFlagged -> ChessVoiceColors.ErrorCoral
        isActive && isLowTime -> ChessVoiceColors.ErrorCoral.copy(alpha = 0.88f)
        isActive -> ChessVoiceColors.AccentEmerald
        else -> ChessVoiceColors.Surface.copy(alpha = 0.90f)
    }
    val fgColor = if (isActive || isFlagged) Color.White else ChessVoiceColors.TextPrimary
    val subColor = if (isActive || isFlagged) Color.White.copy(alpha = 0.88f) else ChessVoiceColors.TextSecondary

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = if (isActive || isFlagged) 2.5.dp else 1.dp,
                color = if (isActive || isFlagged) Color.White.copy(alpha = 0.55f) else ChessVoiceColors.Divider,
                shape = RoundedCornerShape(22.dp)
            )
            .clickable(onClick = onTap)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .rotate(if (rotated) 180f else 0f)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = if (side == ClockSide.WHITE) "BLANCAS" else "NEGRAS",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                color = subColor
            )
            if (isFlagged) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.height(68.dp)
                ) {
                    Icon(Icons.Default.Flag, contentDescription = "Bandera caída", tint = Color.White, modifier = Modifier.size(34.dp))
                    Text("0.0", fontSize = 56.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color.White)
                }
            } else {
                Text(
                    text = ChessClockState.formatRemainingMs(clock.remainingMs(side)),
                    fontSize = 62.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = fgColor
                )
            }
            Text(
                text = "Jugadas: ${clock.movesFor(side)} · ${clock.preset.label}",
                fontSize = 12.5.sp,
                color = subColor
            )
        }
    }
}
