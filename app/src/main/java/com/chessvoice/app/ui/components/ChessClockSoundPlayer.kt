package com.chessvoice.app.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.chessvoice.app.R
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reproductor de baja latencia (`SoundPool`) para el clic propio del reloj de ajedrez
 * (`res/raw/chess_clock_click.wav`, mono 44.1 kHz, 0.38 s).
 * Se libera limpiamente al salir de la pantalla (`onDispose`).
 */
class ChessClockSoundPlayer(context: Context) {
    private val loaded = AtomicBoolean(false)
    private val released = AtomicBoolean(false)
    private val soundPool: SoundPool
    private val clickSoundId: Int

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(attrs)
            .build()
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0 && sampleId == clickSoundId) {
                loaded.set(true)
            }
        }
        clickSoundId = runCatching {
            soundPool.load(context.applicationContext, R.raw.chess_clock_click, 1)
        }.getOrDefault(0)
    }

    fun playClick(enabled: Boolean, rate: Float = 1.0f, volume: Float = 1.0f) {
        if (!enabled || released.get() || !loaded.get() || clickSoundId == 0) return
        val safeVol = volume.coerceIn(0f, 1f)
        val safeRate = rate.coerceIn(0.5f, 2.0f)
        runCatching {
            soundPool.play(clickSoundId, safeVol, safeVol, 1, 0, safeRate)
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
fun rememberChessClockSoundPlayer(): ChessClockSoundPlayer {
    val context = LocalContext.current
    val player = remember(context.applicationContext) {
        ChessClockSoundPlayer(context.applicationContext)
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    return player
}
