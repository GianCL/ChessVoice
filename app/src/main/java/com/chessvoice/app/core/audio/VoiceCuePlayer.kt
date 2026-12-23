package com.chessvoice.app.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import com.chessvoice.app.R
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reproductor dedicado de baja latencia para los earcons de voz (AUT-CHESSVOICE-12N / 12R):
 * - `voice_repeat_cue.wav`: 16 kHz, mono, PCM 16-bit, 180 ms (5,804 B), descendente 380→290 Hz («Repite»).
 * - `voice_listen_ready_cue.wav`: 16 kHz, mono, PCM 16-bit, 120 ms (3,884 B), ascendente 520→680 Hz («Ya puedes hablar»).
 * - `SoundPool` con `USAGE_ASSISTANCE_SONIFICATION` / `CONTENT_TYPE_SONIFICATION`.
 * - Notifica `onCuePlayed(durationMs)` para pausar brevemente Vosk (half-duplex) sin reiniciar el reconocedor.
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
    @Volatile private var listenReadySampleId: Int = 0
    @Volatile private var repeatLoaded: Boolean = false
    @Volatile private var readyLoaded: Boolean = false
    @Volatile private var repeatEnabled: Boolean = true
    @Volatile private var readyEnabled: Boolean = true
    @Volatile private var volume: Float = DEFAULT_VOLUME
    @Volatile private var released: Boolean = false
    @Volatile private var lastRepeatPlayedAtMs: Long = 0L
    @Volatile private var lastReadyPlayedAtMs: Long = 0L
    private val initRequested = AtomicBoolean(false)

    fun configure(
        enabled: Boolean,
        volume: Float = DEFAULT_VOLUME,
        readyEnabled: Boolean = true
    ) {
        this.repeatEnabled = enabled
        this.readyEnabled = readyEnabled
        this.volume = if (volume <= 0.01f) DEFAULT_VOLUME else volume.coerceIn(0f, 1f)
    }

    fun ensurePreloadedAsync() {
        if (released || (!repeatEnabled && !readyEnabled)) return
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
                    if (status == 0) {
                        when (sampleId) {
                            repeatCueSampleId -> repeatLoaded = true
                            listenReadySampleId -> readyLoaded = true
                        }
                    }
                }
                repeatCueSampleId = pool.load(appContext, R.raw.voice_repeat_cue, 1)
                listenReadySampleId = pool.load(appContext, R.raw.voice_listen_ready_cue, 1)
                soundPool = pool
            }
        }
    }

    fun playRepeatCue(): Boolean {
        if (released || !repeatEnabled) return false
        val now = SystemClock.elapsedRealtime()
        if (now - lastRepeatPlayedAtMs < DEDUP_WINDOW_MS) return true
        ensurePreloadedAsync()
        val pool = soundPool ?: return false
        val sampleId = repeatCueSampleId
        if (!repeatLoaded || sampleId == 0) return false

        lastRepeatPlayedAtMs = now
        onCuePlayed(CUE_DURATION_MS)
        val v = volume.coerceIn(0f, 1f)
        return runCatching {
            pool.play(sampleId, v, v, 1, 0, 1.0f) != 0
        }.getOrDefault(false)
    }

    /**
     * Dispara el earcon suave ascendente de «ya puedes hablar» (120 ms, 520→680 Hz).
     */
    fun playListenReadyCue(): Boolean {
        if (released || !readyEnabled) return false
        val now = SystemClock.elapsedRealtime()
        if (now - lastReadyPlayedAtMs < READY_DEDUP_WINDOW_MS) return true
        ensurePreloadedAsync()
        val pool = soundPool ?: return false
        val sampleId = listenReadySampleId
        if (!readyLoaded || sampleId == 0) return false

        lastReadyPlayedAtMs = now
        onCuePlayed(READY_CUE_DURATION_MS)
        val v = (volume * 0.85f).coerceIn(0.15f, 1f)
        return runCatching {
            pool.play(sampleId, v, v, 1, 0, 1.0f) != 0
        }.getOrDefault(false)
    }

    fun release() {
        released = true
        repeatLoaded = false
        readyLoaded = false
        runCatching { soundPool?.release() }
        soundPool = null
        repeatCueSampleId = 0
        listenReadySampleId = 0
        runCatching { loaderExecutor.shutdownNow() }
    }

    companion object {
        const val CUE_DURATION_MS = 180L
        const val READY_CUE_DURATION_MS = 120L
        const val DEFAULT_VOLUME = 0.80f
        private const val DEDUP_WINDOW_MS = 80L
        private const val READY_DEDUP_WINDOW_MS = 250L
    }
}
