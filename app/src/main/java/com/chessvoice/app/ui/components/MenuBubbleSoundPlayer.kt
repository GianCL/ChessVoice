package com.chessvoice.app.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import com.chessvoice.app.R
import com.chessvoice.core.voice.VoicePipelineState
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Política pura de reproducción del sonido de burbuja en botones del menú (`AUT-71B`).
 * Bloquea cualquier sonido cuando:
 * - el usuario desactivó `menuSoundsEnabled`,
 * - el sistema está en silencio/vibración (`ringerMode != RINGER_MODE_NORMAL`) o volumen 0,
 * - **Vosk** está escuchando o preparando el micrófono, o
 * - **Reina** está hablando (`SPEAKING_TTS`).
 */
object MenuBubbleSoundPolicy {

    fun shouldPlay(
        menuSoundsEnabled: Boolean,
        isSystemMutedOrSilent: Boolean,
        voicePipelineState: VoicePipelineState
    ): Boolean {
        if (!menuSoundsEnabled || isSystemMutedOrSilent) return false
        return when (voicePipelineState) {
            VoicePipelineState.LISTENING_USER,
            VoicePipelineState.PREPARING_MIC,
            VoicePipelineState.SPEAKING_TTS -> false
            else -> true
        }
    }
}

/**
 * Reproductor ligero (`SoundPool`) para el toque suave tipo burbuja (`res/raw/menu_bubble_tap.wav`,
 * mono 22.05 kHz 16-bit PCM, `3,200 B`, `71.6 ms`, sin clipping, derivado de `hover.mp3`).
 * Libera recursos en `onDispose`.
 */
class MenuBubbleSoundPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val loaded = AtomicBoolean(false)
    private val released = AtomicBoolean(false)
    private val soundPool: SoundPool
    private val bubbleSoundId: Int

    @Volatile
    var menuSoundsEnabled: Boolean = true

    @Volatile
    var voicePipelineState: VoicePipelineState = VoicePipelineState.IDLE

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(attrs)
            .build()
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0 && sampleId == bubbleSoundId) {
                loaded.set(true)
            }
        }
        bubbleSoundId = runCatching {
            soundPool.load(appContext, R.raw.menu_bubble_tap, 1)
        }.getOrDefault(0)
    }

    private fun isSystemSilentOrZeroVolume(): Boolean {
        val am = audioManager ?: return false
        return runCatching {
            val ringerMuted = am.ringerMode != AudioManager.RINGER_MODE_NORMAL
            val streamVolZero = am.getStreamVolume(AudioManager.STREAM_MUSIC) <= 0
            ringerMuted || streamVolZero
        }.getOrDefault(false)
    }

    fun playBubble(enabledOverride: Boolean = menuSoundsEnabled) {
        if (released.get() || !loaded.get() || bubbleSoundId == 0) return
        val allowed = MenuBubbleSoundPolicy.shouldPlay(
            menuSoundsEnabled = enabledOverride,
            isSystemMutedOrSilent = isSystemSilentOrZeroVolume(),
            voicePipelineState = voicePipelineState
        )
        if (!allowed) return
        runCatching {
            soundPool.play(bubbleSoundId, 0.72f, 0.72f, 1, 0, 1.0f)
        }
    }

    fun release() {
        if (released.compareAndSet(false, true)) {
            loaded.set(false)
            runCatching { soundPool.release() }
        }
    }
}

val LocalMenuBubblePlayer = staticCompositionLocalOf<MenuBubbleSoundPlayer?> { null }

/**
 * Envuelve un clic cualquiera con el sonido de burbuja respetando `MenuBubbleSoundPolicy` (`AUT-75`).
 */
fun Modifier.clickableWithBubble(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onClick: () -> Unit
): Modifier = composed {
    val bubble = LocalMenuBubblePlayer.current
    val currentOnClick by rememberUpdatedState(onClick)
    this.clickable(enabled = enabled, onClickLabel = onClickLabel, role = role) {
        bubble?.playBubble()
        currentOnClick()
    }
}

@Composable
fun rememberBubbleClick(onClick: () -> Unit): () -> Unit {
    val bubble = LocalMenuBubblePlayer.current
    val currentOnClick by rememberUpdatedState(onClick)
    return remember(bubble) {
        {
            bubble?.playBubble()
            currentOnClick()
        }
    }
}

@Composable
fun <T> rememberBubbleAction(onAction: (T) -> Unit): (T) -> Unit {
    val bubble = LocalMenuBubblePlayer.current
    val currentOnAction by rememberUpdatedState(onAction)
    return remember(bubble) {
        { value ->
            bubble?.playBubble()
            currentOnAction(value)
        }
    }
}

@Composable
fun rememberMenuBubbleSoundPlayer(
    menuSoundsEnabled: Boolean,
    voicePipelineState: VoicePipelineState
): MenuBubbleSoundPlayer {
    val context = LocalContext.current
    val player = remember(context.applicationContext) {
        MenuBubbleSoundPlayer(context.applicationContext)
    }
    player.menuSoundsEnabled = menuSoundsEnabled
    player.voicePipelineState = voicePipelineState
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    return player
}
