package com.chessvoice.app.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import com.chessvoice.app.R
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reproductor dedicado de baja latencia para el earcon corto de «Repite» (`R.raw.voice_repeat_cue`).
 * (AUT-CHESSVOICE-12N)
 * - 16 kHz, mono, PCM 16-bit, 180 ms (5,804 B).
 * - `SoundPool` con `USAGE_ASSISTANCE_SONIFICATION` / `CONTENT_TYPE_SONIFICATION`.
 * - Precarga única asíncrona fuera del hilo principal, disparo instantáneo y liberación limpia.
 * - Notifica `onCuePlayed(CUE_DURATION_MS)` para pausar brevemente Vosk (half-duplex: 180 ms + 70 ms = 250 ms)
 *   sin reiniciar el reconocedor ni sufrir demoras/eco del TTS.
 */
class VoiceCuePlayer(
    context: Context,
    private val onCuePlayed: (cueDurationMs: Long) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val loaderExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ChessVoice-VoiceCue").apply { isDaemon = true }
    }

    @Volatile private var soundPool: SoundPool? = null
    @Volatile private var repeatCueSampleId: Int = 0
    @Volatile private var loaded: Boolean = false
    @Volatile private var enabled: Boolean = true
    @Volatile private var volume: Float = DEFAULT_VOLUME
    @Volatile private var released: Boolean = false
    @Volatile private var lastPlayedAtMs: Long = 0L
    private val initRequested = AtomicBoolean(false)

    fun configure(enabled: Boolean, volume: Float = DEFAULT_VOLUME) {
        this.enabled = enabled
        this.volume = if (volume <= 0.01f) DEFAULT_VOLUME else volume.coerceIn(0f, 1f)
    }

    fun ensurePreloadedAsync() {
        if (released || !enabled) return
        if (!initRequested.compareAndSet(false, true)) return
        loaderExecutor.execute {
            if (released) return@execute
            runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(1)
                    .setAudioAttributes(attrs)
                    .build()
                pool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0 && sampleId == repeatCueSampleId) {
                        loaded = true
                    }
                }
                repeatCueSampleId = pool.load(appContext, R.raw.voice_repeat_cue, 1)
                soundPool = pool
            }
        }
    }

    /**
     * Dispara el sonido corto de «Repite».
     * @return `true` si se reprodujo vía `SoundPool` (o fue deduplicado en < 80 ms);
     *         `false` si está desactivado, liberado o todavía cargando.
     */
    fun playRepeatCue(): Boolean {
        if (released || !enabled) return false
        val now = SystemClock.elapsedRealtime()
        if (now - lastPlayedAtMs < DEDUP_WINDOW_MS) return true
        ensurePreloadedAsync()
        val pool = soundPool ?: return false
        val sampleId = repeatCueSampleId
        if (!loaded || sampleId == 0) return false

        lastPlayedAtMs = now
        onCuePlayed(CUE_DURATION_MS)
        val v = volume.coerceIn(0f, 1f)
        return runCatching {
            pool.play(sampleId, v, v, 1, 0, 1.0f) != 0
        }.getOrDefault(false)
    }

    fun release() {
        released = true
        loaded = false
        runCatching { soundPool?.release() }
        soundPool = null
        repeatCueSampleId = 0
        runCatching { loaderExecutor.shutdownNow() }
    }

    companion object {
        const val CUE_DURATION_MS = 180L
        const val DEFAULT_VOLUME = 0.80f
        private const val DEDUP_WINDOW_MS = 80L
    }
}
