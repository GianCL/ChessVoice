package com.chessvoice.app.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.annotation.RawRes
import androidx.core.net.toUri
import com.chessvoice.app.R
import com.chessvoice.core.data.ClassicalMusicCatalog
import com.chessvoice.core.data.MusicPlaybackOrder
import com.chessvoice.core.data.MusicSourceMode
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
 * Reproductor inteligente de música de fondo (`AUT-75`):
 * - 5 pistas electrónicas **CC0** integradas (`APP_CATALOG`) + soporte de carpeta propia vía
 *   **Storage Access Framework (`CUSTOM_FOLDER`, sin permisos invasivos)**.
 * - Volumen suave (`0.22f`), ducking (`0.06f`) cuando habla Reina (Supertonic 3 / TTS).
 * - Pausa automática en segundo plano (`ON_PAUSE`/`ON_STOP`) y mientras escucha Vosk.
 * - Fallback seguro a `APP_CATALOG` si la carpeta propia fue borrada, movida o quedó vacía.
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
            "bg_v82_01_starlight_synth" -> R.raw.bg_v82_01_starlight_synth
            "bg_v82_02_solar_pop" -> R.raw.bg_v82_02_solar_pop
            "bg_v82_03_pixel_knight" -> R.raw.bg_v82_03_pixel_knight
            "bg_v82_04_turbo_bishop" -> R.raw.bg_v82_04_turbo_bishop
            "bg_v82_05_velvet_lofi" -> R.raw.bg_v82_05_velvet_lofi
            "bg_v82_06_modern_piano" -> R.raw.bg_v82_06_modern_piano
            "bg_v82_07_glass_strings" -> R.raw.bg_v82_07_glass_strings
            "bg_v82_08_royal_horizon" -> R.raw.bg_v82_08_royal_horizon
            "bg_v82_09_island_breeze" -> R.raw.bg_v82_09_island_breeze
            "bg_v82_10_digital_groove" -> R.raw.bg_v82_10_digital_groove
            else -> R.raw.bg_v82_01_starlight_synth
        }
    }

    private var player: MediaPlayer? = null
    private var loadedSourceKey: String? = null
    private var enabled: Boolean = false
    private var appInForeground: Boolean = true
    private var voiceState: VoicePipelineState = VoicePipelineState.IDLE
    private var trackId: String = ClassicalMusicCatalog.DEFAULT_TRACK_ID
    private var playbackOrder: MusicPlaybackOrder = MusicPlaybackOrder.PLAYLIST_LOOP
    private var sourceMode: MusicSourceMode = MusicSourceMode.APP_CATALOG
    private var customTracks: List<CustomMusicTrack> = emptyList()
    private var customTrackIndex: Int = 0
    private var lastMode: MusicPlaybackMode = MusicPlaybackMode.STOPPED

    @Synchronized
    fun setCustomFolderTracks(tracks: List<CustomMusicTrack>) {
        customTracks = tracks
        if (customTrackIndex >= tracks.size) customTrackIndex = 0
        if (sourceMode == MusicSourceMode.CUSTOM_FOLDER) {
            releasePlayerLocked()
            val target = resolvePlaybackMode(enabled, appInForeground, voiceState)
            applyMode(target)
            lastMode = target
        }
    }

    @Synchronized
    fun updateState(
        enabled: Boolean = this.enabled,
        appInForeground: Boolean = this.appInForeground,
        voicePipelineState: VoicePipelineState = this.voiceState,
        trackId: String = this.trackId,
        order: MusicPlaybackOrder = this.playbackOrder,
        sourceMode: MusicSourceMode = this.sourceMode
    ) {
        val resolvedTrack = ClassicalMusicCatalog.resolve(trackId)
        val trackChanged = resolvedTrack.id != this.trackId
        val orderChanged = order != this.playbackOrder
        val sourceChanged = sourceMode != this.sourceMode
        this.enabled = enabled
        this.appInForeground = appInForeground
        this.voiceState = voicePipelineState
        this.trackId = resolvedTrack.id
        this.playbackOrder = order
        this.sourceMode = sourceMode

        val target = resolvePlaybackMode(enabled, appInForeground, voicePipelineState)
        if (!trackChanged && !orderChanged && !sourceChanged && target == lastMode &&
            target != MusicPlaybackMode.PLAYING_NORMAL && target != MusicPlaybackMode.PLAYING_DUCKED
        ) {
            return
        }
        if ((trackChanged || sourceChanged) && target != MusicPlaybackMode.STOPPED) {
            releasePlayerLocked()
        }
        applyMode(target)
        lastMode = target
    }

    private fun currentSourceKey(): String {
        val effective = if (sourceMode == MusicSourceMode.CUSTOM_FOLDER && customTracks.isNotEmpty()) {
            MusicSourceMode.CUSTOM_FOLDER
        } else {
            MusicSourceMode.APP_CATALOG
        }
        return if (effective == MusicSourceMode.CUSTOM_FOLDER) {
            "custom:${customTracks.getOrNull(customTrackIndex)?.uriString.orEmpty()}"
        } else {
            "app:$trackId"
        }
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
            val wantKey = currentSourceKey()
            val mp = if (player != null && loadedSourceKey == wantKey) {
                player!!
            } else {
                releasePlayerLocked()
                createPlayerLocked(wantKey) ?: return
            }
            mp.isLooping = (playbackOrder == MusicPlaybackOrder.SINGLE_LOOP)
            mp.setVolume(volume, volume)
            if (!mp.isPlaying) {
                mp.start()
            }
        }
    }

    private fun createPlayerLocked(sourceKey: String): MediaPlayer? {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        if (sourceKey.startsWith("custom:")) {
            val uriStr = sourceKey.removePrefix("custom:")
            val customMp = runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(context.applicationContext, uriStr.toUri())
                    isLooping = (playbackOrder == MusicPlaybackOrder.SINGLE_LOOP)
                    setVolume(NORMAL_VOLUME, NORMAL_VOLUME)
                    setOnCompletionListener { handleTrackCompleted() }
                    prepare()
                }
            }.getOrNull()
            if (customMp != null) {
                player = customMp
                loadedSourceKey = sourceKey
                return customMp
            }
            // Fallback seguro al catálogo de la app si la URI personal dejó de existir
        }

        return runCatching {
            val track = ClassicalMusicCatalog.resolve(trackId)
            val resId = rawResForTrack(track.rawName)
            MediaPlayer.create(context.applicationContext, resId)?.apply {
                setAudioAttributes(attrs)
                isLooping = (playbackOrder == MusicPlaybackOrder.SINGLE_LOOP)
                setVolume(NORMAL_VOLUME, NORMAL_VOLUME)
                setOnCompletionListener { handleTrackCompleted() }
            }?.also {
                player = it
                loadedSourceKey = "app:${track.id}"
            }
        }.getOrNull()
    }

    @Synchronized
    private fun handleTrackCompleted() {
        if (!enabled || !appInForeground || playbackOrder == MusicPlaybackOrder.SINGLE_LOOP) return
        if (sourceMode == MusicSourceMode.CUSTOM_FOLDER && customTracks.isNotEmpty()) {
            customTrackIndex = when (playbackOrder) {
                MusicPlaybackOrder.SHUFFLE -> if (customTracks.size <= 1) 0 else {
                    val cand = Random.nextInt(customTracks.size)
                    if (cand == customTrackIndex) (customTrackIndex + 1) % customTracks.size else cand
                }
                else -> (customTrackIndex + 1) % customTracks.size
            }
            releasePlayerLocked()
            val targetMode = resolvePlaybackMode(enabled, appInForeground, voiceState)
            if (targetMode == MusicPlaybackMode.PLAYING_NORMAL || targetMode == MusicPlaybackMode.PLAYING_DUCKED) {
                startOrResumeLocked(if (targetMode == MusicPlaybackMode.PLAYING_DUCKED) DUCKED_VOLUME else NORMAL_VOLUME)
            }
            return
        }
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
        loadedSourceKey = null
    }
}
