package com.chessvoice.app.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.chessvoice.app.R
import com.chessvoice.app.ui.components.MenuBubbleSoundPolicy
import com.chessvoice.core.voice.VoicePipelineState
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Política pura para el sonido de error / jugada ilegal / tiempo agotado (`AUT-82`).
 * Reutiliza la guarda de `MenuBubbleSoundPolicy`: nunca suena si está silenciado, volumen 0,
 * `boardSoundsEnabled = false`, Vosk está escuchando/preparando mic o Reina está hablando.
 */
object MoveErrorSoundPolicy {

    fun shouldPlay(
        boardSoundsEnabled: Boolean,
        isSystemMutedOrSilent: Boolean,
        voicePipelineState: VoicePipelineState
    ): Boolean = MenuBubbleSoundPolicy.shouldPlay(
        menuSoundsEnabled = boardSoundsEnabled,
        isSystemMutedOrSilent = isSystemMutedOrSilent,
        voicePipelineState = voicePipelineState
    )
}

/**
 * Política pura del destello estilo Puzzle Storm al resolver y avanzar en Dino Tácticas (`AUT-82`).
 * Garantía estricta de A ciegas: jamás dispara destellos si `hidePieces == true`.
 */
object DinoTacticsFlashPolicy {

    fun shouldTriggerSolveFlash(
        prevCompleted: Int,
        newCompleted: Int,
        prevIndex: Int,
        newIndex: Int,
        hidePieces: Boolean = false
    ): Boolean {
        if (hidePieces) return false
        return newCompleted > prevCompleted || newIndex > prevIndex
    }

    fun shouldTriggerErrorFeedback(
        prevLives: Int,
        newLives: Int,
        feedbackText: String,
        hidePieces: Boolean = false
    ): Boolean {
        if (hidePieces) return false
        if (newLives < prevLives) return true
        val norm = feedbackText.lowercase()
        return norm.contains("incorrect") ||
            norm.contains("no es la mejor") ||
            norm.contains("tiempo agotado") ||
            norm.contains("vuelve a intentar")
    }
}

/**
 * Reproductor dedicado (`SoundPool`) para el nuevo sonido de error / ilegal / tiempo agotado
 * (`res/raw/move_error_sfx.wav`, derivado de `wrong.wav`, mono 22.05 kHz 16-bit PCM, `6,278 B`).
 */
class MoveFeedbackSoundPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val loaded = AtomicBoolean(false)
    private val released = AtomicBoolean(false)
    private val soundPool: SoundPool
    private val errorSoundId: Int

    @Volatile var boardSoundsEnabled: Boolean = true
    @Volatile var voicePipelineState: VoicePipelineState = VoicePipelineState.IDLE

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
            if (status == 0 && sampleId == errorSoundId) {
                loaded.set(true)
            }
        }
        errorSoundId = runCatching {
            soundPool.load(appContext, R.raw.move_error_sfx, 1)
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

    fun playError() {
        if (released.get() || !loaded.get() || errorSoundId == 0) return
        val allowed = MoveErrorSoundPolicy.shouldPlay(
            boardSoundsEnabled = boardSoundsEnabled,
            isSystemMutedOrSilent = isSystemSilentOrZeroVolume(),
            voicePipelineState = voicePipelineState
        )
        if (!allowed) return
        runCatching {
            soundPool.play(errorSoundId, 0.85f, 0.85f, 1, 0, 1.0f)
        }
    }

    fun release() {
        if (released.compareAndSet(false, true)) {
            loaded.set(false)
            runCatching { soundPool.release() }
        }
    }
}

@Composable
fun rememberMoveFeedbackSoundPlayer(
    boardSoundsEnabled: Boolean,
    voicePipelineState: VoicePipelineState = VoicePipelineState.IDLE
): MoveFeedbackSoundPlayer {
    val context = LocalContext.current
    val player = remember(context.applicationContext) {
        MoveFeedbackSoundPlayer(context.applicationContext)
    }
    player.boardSoundsEnabled = boardSoundsEnabled
    player.voicePipelineState = voicePipelineState
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    return player
}
