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
import android.view.WindowManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chessvoice.app.ui.components.LedClockPalette
import com.chessvoice.app.ui.components.LedSevenSegmentDisplay
import com.chessvoice.app.ui.components.rememberChessClockSoundPlayer
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.data.ClockSystemType
import com.chessvoice.core.data.ClockVibrationLevel
import com.chessvoice.core.data.ProLedClockPrefsCodec
import com.chessvoice.core.data.ProLedClockSettings
import com.chessvoice.core.data.ProLedClockState
import kotlinx.coroutines.delay

private const val CLOCK_PREFS_NAME = "pro_led_clock_prefs"
private const val CLOCK_PREFS_KEY_SETTINGS = "settings_json_v1"

internal object ProLedClockPrefsStore {
    fun load(context: Context): ProLedClockSettings {
        val prefs = context.getSharedPreferences(CLOCK_PREFS_NAME, Context.MODE_PRIVATE)
        return ProLedClockPrefsCodec.decode(prefs.getString(CLOCK_PREFS_KEY_SETTINGS, null))
    }

    fun save(context: Context, settings: ProLedClockSettings) {
        val prefs = context.getSharedPreferences(CLOCK_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { putString(CLOCK_PREFS_KEY_SETTINGS, ProLedClockPrefsCodec.encode(settings)) }
    }
}

/**
 * Reloj de ajedrez gigante de torneo en pantalla completa inmersiva (`AUT-100-STANDALONE-PRO-LED-CLOCK`).
 * - Display LED 7-segmentos nítido en `Canvas` con segmentos fantasma, glow y décimas `< 20 s`.
 * - 4 temas LED (*Ámbar Torneo*, *OLED Puro*, *Verde Retro*, *Rojo Nocturno*).
 * - Sistemas `Fischer`, `Delay simple`, `Bronstein`, `Byo-yomi`, `Reloj de arena`, `Ilimitado`,
 *   tiempos asimétricos y ajuste arbitral en pausa (`±1 s`, `±10 s`, `±1 min`).
 * - Respuesta instantánea en `pointer down` multi-touch, `FLAG_KEEP_SCREEN_ON` y barras ocultas.
 * - Retrocompatible al 100 % con `externalClock` / `onExternalClockChange` / `OtbMiniClockStrip`.
 */
@Composable
fun SimpleChessClockScreen(
    externalClock: ChessClockState? = null,
    onExternalClockChange: ((ChessClockState) -> Unit)? = null,
    manageTickLoopInternally: Boolean = externalClock == null,
    standaloneMode: Boolean = externalClock == null,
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

    var visualPrefs by remember { mutableStateOf(ProLedClockPrefsStore.load(context)) }
    var standaloneClock by remember { mutableStateOf(ProLedClockState.fromSettings(visualPrefs)) }

    // En modo OTB/2P sincroniza siempre con `externalClock`; en modo independiente usa estado propio completo.
    val clock: ProLedClockState = if (externalClock != null && !standaloneMode) {
        ProLedClockState.fromChessClockState(externalClock, visualPrefs)
    } else {
        standaloneClock
    }
    val palette = remember(clock.settings.visualTheme) {
        LedClockPalette.forTheme(clock.settings.visualTheme)
    }

    fun applyClock(next: ProLedClockState) {
        if (next.settings != visualPrefs) {
            visualPrefs = next.settings
            ProLedClockPrefsStore.save(context, next.settings)
        }
        if (onExternalClockChange != null && externalClock != null && !standaloneMode) {
            onExternalClockChange(next.toChessClockState(externalClock))
        } else {
            standaloneClock = next
        }
    }

    var showSettings by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    // Orientación apaisada por defecto (vertical opcional) + restauración limpia al salir.
    DisposableEffect(activity, clock.settings.verticalDisplay) {
        val target = if (clock.settings.verticalDisplay) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        activity?.requestedOrientation = target
        onDispose { }
    }

    // Pantalla completa inmersiva (`systemBars` ocultas + `FLAG_KEEP_SCREEN_ON`) restaurada al salir.
    DisposableEffect(activity, view) {
        val window = activity?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                val controller = WindowCompat.getInsetsController(window, view)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                runCatching {
                    WindowCompat.getInsetsController(window, view)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
            runCatching { toneGenerator?.release() }
        }
    }

    // Tick monotónico: 50 ms cuando se muestran décimas `< 20 s`, 100 ms en tiempo normal.
    val latestClock by rememberUpdatedState(clock)
    val shouldRunInternalLoop = manageTickLoopInternally || standaloneMode
    val anyLowTime = clock.activeSide?.let { clock.shouldShowTenths(it) } == true
    LaunchedEffect(clock.phase, shouldRunInternalLoop, anyLowTime) {
        while (shouldRunInternalLoop && latestClock.phase == ClockPhase.RUNNING) {
            delay(if (anyLowTime) 50L else 100L)
            applyClock(latestClock.tick(SystemClock.elapsedRealtime()))
        }
    }

    // Auto-pausa segura al bloquear pantalla o salir a segundo plano
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                applyClock(latestClock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun emitFeedback() {
        triggerClockVibration(
            context = context,
            view = view,
            level = clock.settings.vibrationLevel
        )
        clockSoundPlayer.playClick(enabled = clock.settings.soundsEnabled)
    }

    fun handlePointerDown(side: ClockSide) {
        if (clock.isFlagLocked || clock.arbiterPaused || clock.phase == ClockPhase.PAUSED) return
        val next = clock.tapSide(side, SystemClock.elapsedRealtime())
        if (next != clock) {
            emitFeedback()
            applyClock(next)
        }
    }

    fun handlePrimaryAction() {
        val now = SystemClock.elapsedRealtime()
        applyClock(
            when {
                clock.phase == ClockPhase.READY -> clock.startIfReady(now)
                clock.arbiterPaused -> clock.toggleArbiterPause(now)
                clock.phase == ClockPhase.RUNNING || clock.phase == ClockPhase.PAUSED -> clock.togglePause(now)
                else -> clock
            }
        )
    }

    fun handleResetRequest() {
        if (clock.whiteMoves + clock.blackMoves > 0 && !clock.isFlagLocked) {
            showResetConfirm = true
        } else {
            applyClock(clock.reset())
        }
    }

    // Alerta opcional al entrar en los últimos 10 s (apagada por defecto para torneo silencioso).
    val activeCritical = clock.phase == ClockPhase.RUNNING &&
        clock.activeSide != null &&
        clock.isCriticalTime(clock.activeSide!!)
    LaunchedEffect(activeCritical) {
        if (activeCritical) {
            triggerClockVibration(context, view, clock.settings.vibrationLevel)
            if (clock.settings.final10sBeepEnabled && clock.settings.soundsEnabled) {
                runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 120) }
            }
        }
    }

    // Pulso suave de dos puntos (`:`) cada segundo cuando el reloj está corriendo.
    val infiniteTransition = rememberInfiniteTransition(label = "ledColonPulse")
    val colonPulse by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 0.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520),
            repeatMode = RepeatMode.Reverse
        ),
        label = "colonAlpha"
    )

    if (showSettings) {
        ProLedClockSettingsDialog(
            clock = clock,
            palette = palette,
            standaloneMode = standaloneMode,
            onClockChange = { applyClock(it) },
            onDismiss = { showSettings = false }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = palette.panelFill,
            title = { Text("¿Reiniciar reloj?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Se borrarán ${clock.whiteMoves + clock.blackMoves} jugadas contadas y se restaurará el tiempo inicial.",
                    color = palette.mutedText,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    applyClock(clock.reset())
                }) {
                    Text("Reiniciar", color = palette.criticalColor, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancelar", color = palette.accentText)
                }
            }
        )
    }

    val leftSide = if (clock.settings.sidesSwapped) ClockSide.BLACK else ClockSide.WHITE
    val rightSide = leftSide.other()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backdrop)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        if (clock.settings.verticalDisplay) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProLedClockPanel(
                    side = rightSide,
                    clock = clock,
                    palette = palette,
                    colonAlpha = if (clock.phase == ClockPhase.RUNNING && clock.activeSide == rightSide) colonPulse else 1f,
                    rotated = true,
                    onPointerDown = { handlePointerDown(rightSide) },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                HorizontalCenterControlStrip(
                    clock = clock,
                    palette = palette,
                    onBack = onBack,
                    onPrimaryAction = { handlePrimaryAction() },
                    onReset = { handleResetRequest() },
                    onOpenSettings = { showSettings = true },
                    onToggleSound = { applyClock(clock.updateSettings { it.copy(soundsEnabled = !it.soundsEnabled) }) },
                    onSwapSides = { applyClock(clock.swapSides()) }
                )
                ProLedClockPanel(
                    side = leftSide,
                    clock = clock,
                    palette = palette,
                    colonAlpha = if (clock.phase == ClockPhase.RUNNING && clock.activeSide == leftSide) colonPulse else 1f,
                    rotated = false,
                    onPointerDown = { handlePointerDown(leftSide) },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        } else {
            // Formato apaisado de torneo: 2 paneles LED gigantes + franja vertical delgada central
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProLedClockPanel(
                    side = leftSide,
                    clock = clock,
                    palette = palette,
                    colonAlpha = if (clock.phase == ClockPhase.RUNNING && clock.activeSide == leftSide) colonPulse else 1f,
                    rotated = false,
                    onPointerDown = { handlePointerDown(leftSide) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                VerticalCenterControlStrip(
                    clock = clock,
                    palette = palette,
                    onBack = onBack,
                    onPrimaryAction = { handlePrimaryAction() },
                    onReset = { handleResetRequest() },
                    onOpenSettings = { showSettings = true },
                    onToggleSound = { applyClock(clock.updateSettings { it.copy(soundsEnabled = !it.soundsEnabled) }) },
                    onSwapSides = { applyClock(clock.swapSides()) }
                )
                ProLedClockPanel(
                    side = rightSide,
                    clock = clock,
                    palette = palette,
                    colonAlpha = if (clock.phase == ClockPhase.RUNNING && clock.activeSide == rightSide) colonPulse else 1f,
                    rotated = false,
                    onPointerDown = { handlePointerDown(rightSide) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun VerticalCenterControlStrip(
    clock: ProLedClockState,
    palette: LedClockPalette,
    onBack: () -> Unit,
    onPrimaryAction: () -> Unit,
    onReset: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleSound: () -> Unit,
    onSwapSides: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(50.dp)
            .fillMaxHeight()
            .background(palette.controlSurface, RoundedCornerShape(14.dp))
            .border(1.dp, palette.inactiveBorder, RoundedCornerShape(14.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Salir", tint = palette.mutedText, modifier = Modifier.size(20.dp))
        }
        Surface(
            color = when {
                clock.isFlagLocked -> palette.criticalColor.copy(alpha = 0.25f)
                clock.phase == ClockPhase.RUNNING -> palette.panelFill
                else -> palette.accentText
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .size(38.dp)
                .border(
                    width = 1.dp,
                    color = if (clock.isFlagLocked) palette.criticalColor else palette.accentText,
                    shape = RoundedCornerShape(10.dp)
                )
                .clickable(enabled = !clock.isFlagLocked, onClick = onPrimaryAction)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = when {
                        clock.isFlagLocked -> Icons.Default.Flag
                        clock.phase == ClockPhase.RUNNING -> Icons.Default.Pause
                        else -> Icons.Default.PlayArrow
                    },
                    contentDescription = "Iniciar o pausar",
                    tint = when {
                        clock.isFlagLocked -> palette.criticalColor
                        clock.phase == ClockPhase.RUNNING -> palette.accentText
                        else -> Color(0xFF101314)
                    },
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        IconButton(onClick = onReset, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.Refresh, contentDescription = "Reiniciar", tint = palette.mutedText, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onOpenSettings, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.Settings, contentDescription = "Ajustes", tint = palette.accentText, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onToggleSound, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = if (clock.settings.soundsEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                contentDescription = "Sonido",
                tint = if (clock.settings.soundsEnabled) palette.accentText else palette.mutedText.copy(alpha = 0.55f),
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onSwapSides, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.SwapHoriz, contentDescription = "Intercambiar lados", tint = palette.mutedText, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun HorizontalCenterControlStrip(
    clock: ProLedClockState,
    palette: LedClockPalette,
    onBack: () -> Unit,
    onPrimaryAction: () -> Unit,
    onReset: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleSound: () -> Unit,
    onSwapSides: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(palette.controlSurface, RoundedCornerShape(14.dp))
            .border(1.dp, palette.inactiveBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Salir", tint = palette.mutedText)
        }
        IconButton(onClick = onReset, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.Refresh, contentDescription = "Reiniciar", tint = palette.mutedText)
        }
        Surface(
            color = when {
                clock.isFlagLocked -> palette.criticalColor.copy(alpha = 0.25f)
                clock.phase == ClockPhase.RUNNING -> palette.panelFill
                else -> palette.accentText
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .height(34.dp)
                .border(1.dp, if (clock.isFlagLocked) palette.criticalColor else palette.accentText, RoundedCornerShape(10.dp))
                .clickable(enabled = !clock.isFlagLocked, onClick = onPrimaryAction)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = when {
                        clock.isFlagLocked -> Icons.Default.Flag
                        clock.phase == ClockPhase.RUNNING -> Icons.Default.Pause
                        else -> Icons.Default.PlayArrow
                    },
                    contentDescription = null,
                    tint = when {
                        clock.isFlagLocked -> palette.criticalColor
                        clock.phase == ClockPhase.RUNNING -> palette.accentText
                        else -> Color(0xFF101314)
                    },
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = when {
                        clock.isFlagLocked -> "BANDERA"
                        clock.phase == ClockPhase.RUNNING -> "PAUSA"
                        clock.phase == ClockPhase.PAUSED -> "SEGUIR"
                        else -> "INICIAR"
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = when {
                        clock.isFlagLocked -> palette.criticalColor
                        clock.phase == ClockPhase.RUNNING -> palette.accentText
                        else -> Color(0xFF101314)
                    }
                )
            }
        }
        IconButton(onClick = onToggleSound, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = if (clock.settings.soundsEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                contentDescription = "Sonido",
                tint = if (clock.settings.soundsEnabled) palette.accentText else palette.mutedText.copy(alpha = 0.55f)
            )
        }
        IconButton(onClick = onSwapSides, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.SwapHoriz, contentDescription = "Intercambiar lados", tint = palette.mutedText)
        }
        IconButton(onClick = onOpenSettings, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.Settings, contentDescription = "Ajustes", tint = palette.accentText)
        }
    }
}

@Composable
private fun ProLedClockPanel(
    side: ClockSide,
    clock: ProLedClockState,
    palette: LedClockPalette,
    colonAlpha: Float,
    rotated: Boolean,
    onPointerDown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = clock.phase == ClockPhase.RUNNING && clock.activeSide == side
    val isFlagged = clock.phase == ClockPhase.FLAGGED && clock.flaggedSide == side
    val isLow = clock.isLowTime(side)
    val isCritical = clock.isCriticalTime(side)
    val isUnlimited = clock.settings.system == ClockSystemType.UNLIMITED
    val showTenths = clock.shouldShowTenths(side)
    val delayFraction = clock.delayProgressFraction(side)

    val borderColor = when {
        isFlagged || (isActive && isCritical) -> palette.criticalColor
        isActive && isLow -> palette.lowTimeColor
        clock.arbiterPaused -> Color(0xFF64B5F6)
        isActive -> palette.activeBorder
        else -> palette.inactiveBorder
    }
    val glowColor = when {
        isFlagged || (isActive && isCritical) -> palette.criticalColor
        isActive && isLow -> palette.lowTimeColor
        isActive -> palette.activeGlow
        else -> Color.Transparent
    }
    val digitColor = when {
        isFlagged -> palette.criticalColor
        isActive && isCritical -> palette.criticalColor
        isActive && isLow -> palette.lowTimeColor
        isActive -> palette.digitActive
        else -> palette.digitInactive
    }
    val panelBg = if (isFlagged) Color(0xFF2B0B0B) else palette.panelFill
    val displayParts = ProLedClockState.formatClockParts(clock.remainingMs(side), showTenths)
    val sideName = if (side == ClockSide.WHITE) "Blancas" else "Negras"

    // Respuesta instantánea en `pointer down` multi-touch (no espera al `release`).
    val touchModifier = Modifier.pointerInput(clock.phase, clock.activeSide, clock.settings.allowClicksEverywhere, clock.arbiterPaused, side) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.any { it.pressed && !it.previousPressed }
                if (pressed) {
                    event.changes.forEach { it.consume() }
                    onPointerDown()
                }
            }
        }
    }

    Column(
        modifier = modifier
            .rotate(if (rotated) 180f else 0f)
            .drawBehind {
                val cr = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                if (isActive || isFlagged) {
                    drawRoundRect(
                        color = glowColor.copy(alpha = 0.14f),
                        topLeft = Offset(-4.dp.toPx(), -4.dp.toPx()),
                        size = Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()),
                        cornerRadius = cr,
                        style = Stroke(width = 8.dp.toPx())
                    )
                    drawRoundRect(
                        color = glowColor.copy(alpha = 0.30f),
                        topLeft = Offset(-1.5.dp.toPx(), -1.5.dp.toPx()),
                        size = Size(size.width + 3.dp.toPx(), size.height + 3.dp.toPx()),
                        cornerRadius = cr,
                        style = Stroke(width = 3.dp.toPx())
                    )
                }
                drawRoundRect(color = panelBg, cornerRadius = cr)
                drawRoundRect(
                    color = borderColor,
                    cornerRadius = cr,
                    style = Stroke(width = if (isActive || isFlagged) 2.6.dp.toPx() else 1.2.dp.toPx())
                )
            }
            .then(touchModifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Banda superior minimalista con aviso únicamente en bandera, apuro o Byo-yomi
        Row(
            modifier = Modifier.fillMaxWidth().height(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = sideName.uppercase(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = if (isActive) palette.accentText else palette.mutedText.copy(alpha = 0.72f)
            )
            when {
                isFlagged -> Surface(color = palette.criticalColor, shape = RoundedCornerShape(6.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Default.Flag, contentDescription = "Bandera caída", tint = Color.White, modifier = Modifier.size(12.dp))
                        Text("BANDERA", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
                clock.isInByoYomi(side) -> Surface(
                    color = palette.accentText.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.border(1.dp, palette.accentText, RoundedCornerShape(6.dp))
                ) {
                    Text(
                        text = "BYO ${clock.periodsLeft(side)}×",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.accentText,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
                isActive && isCritical -> Surface(color = palette.criticalColor, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = "APURO",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
                clock.phase == ClockPhase.PAUSED && clock.activeSide == side -> Surface(
                    color = Color(0xFF1E4C7A),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (clock.arbiterPaused) "ÁRBITRO" else "PAUSA",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }

        // Display LED 7-segmentos ocupando casi todo el panel disponible
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val flagIconSize = (maxHeight * 0.36f).coerceIn(38.dp, 78.dp)
            if (isFlagged) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = "Bandera caída",
                        tint = palette.criticalColor,
                        modifier = Modifier.size(flagIconSize)
                    )
                    LedSevenSegmentDisplay(
                        display = ProLedClockState.formatClockParts(0L, showTenths = true),
                        digitColor = digitColor,
                        ghostColor = palette.ghostSegment,
                        colonAlpha = 1f,
                        slantEnabled = clock.settings.italicSlantEnabled,
                        showGlow = true,
                        modifier = Modifier.weight(1f).fillMaxHeight(0.88f)
                    )
                }
            } else {
                LedSevenSegmentDisplay(
                    display = displayParts,
                    digitColor = digitColor,
                    ghostColor = palette.ghostSegment,
                    colonAlpha = colonAlpha,
                    slantEnabled = clock.settings.italicSlantEnabled,
                    showGlow = isActive || isLow,
                    isUnlimited = isUnlimited,
                    modifier = Modifier.fillMaxWidth(0.98f).fillMaxHeight(0.90f)
                )
            }
        }

        // Sub-barra inferior en español: regla activa (+ barra delay) | Jugadas
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.subBarFill, RoundedCornerShape(9.dp))
                .border(1.dp, palette.inactiveBorder.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (delayFraction > 0f && (isActive || clock.phase == ClockPhase.READY)) {
                LinearProgressIndicator(
                    progress = { delayFraction },
                    color = palette.accentText,
                    trackColor = palette.inactiveBorder.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = clock.ruleLabelFor(side),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Jugadas",
                        fontSize = 11.sp,
                        color = palette.mutedText
                    )
                    Text(
                        text = clock.movesFor(side).toString(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.accentText
                    )
                }
            }
        }
    }
}

private fun triggerClockVibration(
    context: Context,
    view: View,
    level: ClockVibrationLevel
) {
    if (level == ClockVibrationLevel.OFF || level.durationMs <= 0L) return
    val vibrated = runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            val amplitude = if (level == ClockVibrationLevel.SOFT) 110 else VibrationEffect.DEFAULT_AMPLITUDE
            vibrator.vibrate(VibrationEffect.createOneShot(level.durationMs, amplitude))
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
    modifier: Modifier = Modifier,
    onSwitchTurn: (() -> Unit)? = null
) {
    val palette = remember { LedClockPalette.forTheme(com.chessvoice.core.data.ClockVisualTheme.AMBER_PRO) }
    val whiteActive = clock.phase == ClockPhase.RUNNING && clock.activeSide == ClockSide.WHITE
    val blackActive = clock.phase == ClockPhase.RUNNING && clock.activeSide == ClockSide.BLACK
    Surface(
        color = palette.panelFill.copy(alpha = 0.94f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, if (clock.phase == ClockPhase.RUNNING) palette.activeBorder.copy(alpha = 0.7f) else palette.inactiveBorder, RoundedCornerShape(10.dp))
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
                    color = if (whiteActive) palette.accentText else Color.White
                )
                Text("·", color = palette.mutedText)
                Text(
                    text = "N ${ChessClockState.formatRemainingMs(clock.blackRemainingMs)}",
                    fontSize = 12.5.sp,
                    fontWeight = if (blackActive) FontWeight.Bold else FontWeight.Medium,
                    color = if (blackActive) palette.accentText else Color.White
                )
                Text(
                    text = "(${clock.preset.label})",
                    fontSize = 10.5.sp,
                    color = palette.mutedText
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onSwitchTurn != null && (clock.phase == ClockPhase.RUNNING || clock.phase == ClockPhase.READY)) {
                    Surface(
                        color = palette.accentText.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .border(1.dp, palette.accentText, RoundedCornerShape(6.dp))
                            .clickable(onClick = onSwitchTurn)
                    ) {
                        Text(
                            text = "Turno",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.accentText,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                if (clock.phase == ClockPhase.RUNNING || clock.phase == ClockPhase.PAUSED) {
                    Icon(
                        imageVector = if (clock.phase == ClockPhase.RUNNING) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (clock.phase == ClockPhase.RUNNING) "Pausar reloj" else "Reanudar reloj",
                        tint = palette.accentText,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(onClick = onTogglePause)
                    )
                }
                Text(
                    text = "Abrir reloj ›",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accentText
                )
            }
        }
    }
}
