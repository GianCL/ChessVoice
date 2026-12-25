package com.chessvoice.app.ui.components

import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.MotionTokens
import com.chessvoice.core.data.VoiceMotionMode
import com.chessvoice.core.data.VoiceMotionPolicy
import kotlinx.coroutines.delay

/**
 * Lee `Settings.Global.ANIMATOR_DURATION_SCALE` de forma segura (`1.0f` por defecto).
 */
@Composable
fun rememberSystemAnimatorScale(): Float {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            )
        }.getOrDefault(1.0f)
    }
}

@Composable
fun rememberMotionDuration(baseMs: Int = MotionTokens.BASE_MS): Int {
    val scale = rememberSystemAnimatorScale()
    return remember(baseMs, scale) { MotionTokens.scaledDurationMs(baseMs, scale) }
}

/**
 * Contenedor de entrada de pantalla (`180 ms` escalado) que **no mantiene vivas** dos
 * pantallas simultáneamente (evita colisiones de `CameraX` o del puerto LAN `48787`).
 */
@Composable
fun AppScreenEnterContainer(
    screenKey: Any,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val durationMs = rememberMotionDuration(MotionTokens.BASE_MS)
    val progress = remember(screenKey) { Animatable(if (durationMs == 0) 1f else 0f) }

    LaunchedEffect(screenKey, durationMs) {
        if (durationMs == 0) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
        }
    }

    val p = progress.value
    Box(
        modifier = modifier.graphicsLayer {
            alpha = 0.88f + (0.12f * p)
            translationY = (1f - p) * 14f
        }
    ) {
        content()
    }
}

/**
 * Tarjeta animada compacta para listas (ej. Dino Tácticas) con retardo acotado.
 */
@Composable
fun AnimatedListCard(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val scale = rememberSystemAnimatorScale()
    val durationMs = remember(scale) { MotionTokens.scaledDurationMs(MotionTokens.FAST_MS, scale) }
    val delayMs = remember(index, scale) { MotionTokens.staggerDelayMs(index, scale) }
    val progress = remember(index) { Animatable(if (durationMs == 0) 1f else 0f) }

    LaunchedEffect(index, durationMs, delayMs) {
        if (durationMs == 0) {
            progress.snapTo(1f)
        } else {
            if (delayMs > 0) delay(delayMs.toLong())
            progress.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
        }
    }

    val p = progress.value
    Box(
        modifier = modifier.graphicsLayer {
            alpha = 0.85f + (0.15f * p)
            translationY = (1f - p) * 10f
        }
    ) {
        content()
    }
}

/**
 * Helper suave para contenedores de chips (`FlowRow`) y barras compactas.
 */
@Composable
fun Modifier.motionSizeTransition(baseMs: Int = MotionTokens.FAST_MS): Modifier {
    val durationMs = rememberMotionDuration(baseMs)
    return if (durationMs == 0) this else this.animateContentSize(tween(durationMs, easing = FastOutSlowInEasing))
}

/**
 * Indicador animado de estado de micrófono / TTS que se detiene limpiamente en `ON_PAUSE`,
 * durante reproducción PGN y cuando el sistema reduce las animaciones.
 */
@Composable
fun AnimatedVoiceStatusDot(
    pipelineStateName: String,
    isAppPaused: Boolean,
    isReviewingReplay: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp
) {
    val systemScale = rememberSystemAnimatorScale()
    val mode = VoiceMotionPolicy.resolve(
        pipelineStateName = pipelineStateName,
        isAppPaused = isAppPaused,
        isReviewingReplay = isReviewingReplay,
        systemScale = systemScale
    )
    val baseColor: Color = when (mode) {
        VoiceMotionMode.LISTENING_PULSE -> ChessVoiceColors.AccentEmerald
        VoiceMotionMode.SPEAKING_WAVE -> ChessVoiceColors.AccentCyan
        VoiceMotionMode.PAUSED -> ChessVoiceColors.TextSecondary.copy(alpha = 0.55f)
        VoiceMotionMode.IDLE -> ChessVoiceColors.TextSecondary.copy(alpha = 0.7f)
    }

    if (mode == VoiceMotionMode.LISTENING_PULSE || mode == VoiceMotionMode.SPEAKING_WAVE) {
        val pulseMs = MotionTokens.scaledDurationMs(MotionTokens.MIC_PULSE_MS, systemScale).coerceAtLeast(180)
        val transition = rememberInfiniteTransition(label = "voiceDot")
        val pulse by transition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(pulseMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "voiceDotScale"
        )
        Box(
            modifier = modifier
                .size(size)
                .scale(pulse)
                .alpha(if (mode == VoiceMotionMode.SPEAKING_WAVE) 0.92f else 1f)
                .background(baseColor, CircleShape)
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .background(baseColor, CircleShape)
        )
    }
}
