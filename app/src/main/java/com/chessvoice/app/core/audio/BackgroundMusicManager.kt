package com.chessvoice.app.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.annotation.RawRes
import com.chessvoice.app.R
import com.chessvoice.core.data.ClassicalMusicCatalog
import com.chessvoice.core.data.MusicPlaybackOrder
import com.chessvoice.core.voice.VoicePipelineState
import kotlin.random.Random

enum class MusicPlaybackMode {
    STOPPED,
    PLAYING_NORMAL,
    PLAYING_DUCKED,
    PAUSED_FOR_MIC,
    PAUSED_BACKGROUND
}

/**
 * Reproductor inteligente de la playlist clásica (5 Mozart + 5 Beethoven, Dominio Público / CC0).
 *
 * - Volumen suave (`0.22f`), ducking (`0.06f`) cuando habla Reina (Supertonic 3 / TTS).
 * - Pausa automática en segundo plano (`ON_PAUSE`/`ON_STOP`) y mientras escucha Vosk.
 * - Soporta selección de pista, modo `En orden`, `Aleatorio` y `Bucle pista`.
 */
class BackgroundMusicManager(
    private val context: Context,
    private val onTrackAutoAdvanced: (String) -> Unit = {}
) {

    companion object {
        const val NORMAL_VOLUME = 0.22f
        const val DUCKED_VOLUME = 0.06f

        fun resolvePlaybackMode(
            enabled: Boolean,
            appInForeground: Boolean,
            voicePipelineState: VoicePipelineState
        ): MusicPlaybackMode = when {
            !enabled -> MusicPlaybackMode.STOPPED
            !appInForeground -> MusicPlaybackMode.PAUSED_BACKGROUND
            voicePipelineState == VoicePipelineState.PREPARING_MIC ||
                voicePipelineState == VoicePipelineState.LISTENING_USER -> MusicPlaybackMode.PAUSED_FOR_MIC
            voicePipelineState == VoicePipelineState.SPEAKING_TTS ||
                voicePipelineState == VoicePipelineState.ECHO_GUARD_COOLDOWN -> MusicPlaybackMode.PLAYING_DUCKED
            else -> MusicPlaybackMode.PLAYING_NORMAL
        }

        @RawRes
        fun rawResForTrack(rawName: String): Int = when (rawName) {
            "bg_mozart_k545" -> R.raw.bg_mozart_k545
            "bg_mozart_k525" -> R.raw.bg_mozart_k525
            "bg_mozart_k545_andante" -> R.raw.bg_mozart_k545_andante
            "bg_mozart_k331" -> R.raw.bg_mozart_k331
            "bg_mozart_k511" -> R.raw.bg_mozart_k511
            "bg_beethoven_fur_elise" -> R.raw.bg_beethoven_fur_elise
            "bg_beethoven_moonlight" -> R.raw.bg_beethoven_moonlight
            "bg_beethoven_pathetique" -> R.raw.bg_beethoven_pathetique
            "bg_beethoven_minuet" -> R.raw.bg_beethoven_minuet
            "bg_beethoven_ode" -> R.raw.bg_beethoven_ode
            else -> R.raw.bg_mozart_k545
        }
    }

    private var player: MediaPlayer? = null
    private var loadedTrackId: String? = null
    private var enabled: Boolean = false
    private var appInForeground: Boolean = true
    private var voiceState: VoicePipelineState = VoicePipelineState.IDLE
    private var trackId: String = ClassicalMusicCatalog.DEFAULT_TRACK_ID
    private var playbackOrder: MusicPlaybackOrder = MusicPlaybackOrder.PLAYLIST_LOOP
    private var lastMode: MusicPlaybackMode = MusicPlaybackMode.STOPPED

    @Synchronized
    fun updateState(
        enabled: Boolean = this.enabled,
        appInForeground: Boolean = this.appInForeground,
        voicePipelineState: VoicePipelineState = this.voiceState,
        trackId: String = this.trackId,
        order: MusicPlaybackOrder = this.playbackOrder
    ) {
        val resolvedTrack = ClassicalMusicCatalog.resolve(trackId)
        val trackChanged = resolvedTrack.id != this.trackId
        val orderChanged = order != this.playbackOrder
        this.enabled = enabled
        this.appInForeground = appInForeground
        this.voiceState = voicePipelineState
        this.trackId = resolvedTrack.id
        this.playbackOrder = order

        val target = resolvePlaybackMode(enabled, appInForeground, voicePipelineState)
        if (!trackChanged && !orderChanged && target == lastMode &&
            target != MusicPlaybackMode.PLAYING_NORMAL && target != MusicPlaybackMode.PLAYING_DUCKED
        ) {
            return
        }
        if (trackChanged && target != MusicPlaybackMode.STOPPED) {
            releasePlayerLocked()
        }
        applyMode(target)
        lastMode = target
    }

    private fun applyMode(mode: MusicPlaybackMode) {
        when (mode) {
            MusicPlaybackMode.STOPPED -> releasePlayerLocked()
            MusicPlaybackMode.PAUSED_BACKGROUND,
            MusicPlaybackMode.PAUSED_FOR_MIC -> {
                runCatching {
                    if (player?.isPlaying == true) {
                        player?.pause()
                    }
                }
            }
            MusicPlaybackMode.PLAYING_NORMAL -> startOrResumeLocked(NORMAL_VOLUME)
            MusicPlaybackMode.PLAYING_DUCKED -> startOrResumeLocked(DUCKED_VOLUME)
        }
    }

    private fun startOrResumeLocked(volume: Float) {
        runCatching {
            val mp = if (player != null && loadedTrackId == trackId) {
                player!!
            } else {
                releasePlayerLocked()
                createPlayerLocked(trackId) ?: return
            }
            mp.isLooping = (playbackOrder == MusicPlaybackOrder.SINGLE_LOOP)
            mp.setVolume(volume, volume)
            if (!mp.isPlaying) {
                mp.start()
            }
        }
    }

    private fun createPlayerLocked(targetTrackId: String): MediaPlayer? = runCatching {
        val track = ClassicalMusicCatalog.resolve(targetTrackId)
        val resId = rawResForTrack(track.rawName)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        MediaPlayer.create(context.applicationContext, resId)?.apply {
            setAudioAttributes(attrs)
            isLooping = (playbackOrder == MusicPlaybackOrder.SINGLE_LOOP)
            setVolume(NORMAL_VOLUME, NORMAL_VOLUME)
            setOnCompletionListener {
                handleTrackCompleted()
            }
        }?.also {
            player = it
            loadedTrackId = track.id
        }
    }.getOrNull()

    @Synchronized
    private fun handleTrackCompleted() {
        if (!enabled || !appInForeground || playbackOrder == MusicPlaybackOrder.SINGLE_LOOP) return
        val next = ClassicalMusicCatalog.nextTrack(
            currentId = trackId,
            order = playbackOrder,
            randomSelector = { size -> Random.nextInt(size) }
        )
        trackId = next.id
        releasePlayerLocked()
        val targetMode = resolvePlaybackMode(enabled, appInForeground, voiceState)
        if (targetMode == MusicPlaybackMode.PLAYING_NORMAL || targetMode == MusicPlaybackMode.PLAYING_DUCKED) {
            startOrResumeLocked(if (targetMode == MusicPlaybackMode.PLAYING_DUCKED) DUCKED_VOLUME else NORMAL_VOLUME)
        }
        onTrackAutoAdvanced(next.id)
    }

    @Synchronized
    fun release() {
        releasePlayerLocked()
        lastMode = MusicPlaybackMode.STOPPED
    }

    private fun releasePlayerLocked() {
        runCatching {
            player?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        player = null
        loadedTrackId = null
    }
}
