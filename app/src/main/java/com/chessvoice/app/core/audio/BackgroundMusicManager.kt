package com.chessvoice.app.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.chessvoice.app.R
import com.chessvoice.core.voice.VoicePipelineState

enum class MusicPlaybackMode {
    STOPPED,
    PLAYING_NORMAL,
    PLAYING_DUCKED,
    PAUSED_FOR_MIC,
    PAUSED_BACKGROUND
}

/**
 * Reproductor inteligente de música clásica opcional (Mozart, Sonata K.545 — Dominio Público).
 *
 * - Volumen suave (`0.22f`) para no fatigar ni tapar efectos de ajedrez.
 * - Ducking (`0.06f`) cuando habla Reina (Supertonic 3 / Android TTS).
 * - Pausa automática en segundo plano (`ON_PAUSE`/`ON_STOP`) y mientras escucha Vosk.
 * - Libera completamente `MediaPlayer` cuando el usuario desactiva la música.
 */
class BackgroundMusicManager(private val context: Context) {

    companion object {
        const val NORMAL_VOLUME = 0.22f
        const val DUCKED_VOLUME = 0.06f

        /** Lógica pura verificable en pruebas unitarias JVM. */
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
    }

    private var player: MediaPlayer? = null
    private var enabled: Boolean = false
    private var appInForeground: Boolean = true
    private var voiceState: VoicePipelineState = VoicePipelineState.IDLE
    private var lastMode: MusicPlaybackMode = MusicPlaybackMode.STOPPED

    @Synchronized
    fun updateState(
        enabled: Boolean = this.enabled,
        appInForeground: Boolean = this.appInForeground,
        voicePipelineState: VoicePipelineState = this.voiceState
    ) {
        this.enabled = enabled
        this.appInForeground = appInForeground
        this.voiceState = voicePipelineState
        val target = resolvePlaybackMode(enabled, appInForeground, voicePipelineState)
        if (target == lastMode && target != MusicPlaybackMode.PLAYING_NORMAL && target != MusicPlaybackMode.PLAYING_DUCKED) {
            return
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
            val mp = player ?: createPlayerLocked() ?: return
            mp.setVolume(volume, volume)
            if (!mp.isPlaying) {
                mp.start()
            }
        }
    }

    private fun createPlayerLocked(): MediaPlayer? = runCatching {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        MediaPlayer.create(context.applicationContext, R.raw.bg_mozart_k545)?.apply {
            setAudioAttributes(attrs)
            isLooping = true
            setVolume(NORMAL_VOLUME, NORMAL_VOLUME)
        }?.also { player = it }
    }.getOrNull()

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
    }
}
