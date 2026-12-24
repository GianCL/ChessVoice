package com.chessvoice.app.core.audio

import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.voice.VoicePipelineState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut36BackgroundMusicTest {

    @Test
    fun resolvePlaybackModeRespectsDisabledBackgroundMicAndDucking() {
        assertEquals(
            MusicPlaybackMode.STOPPED,
            BackgroundMusicManager.resolvePlaybackMode(false, true, VoicePipelineState.IDLE)
        )
        assertEquals(
            MusicPlaybackMode.PAUSED_BACKGROUND,
            BackgroundMusicManager.resolvePlaybackMode(true, false, VoicePipelineState.IDLE)
        )
        assertEquals(
            MusicPlaybackMode.PAUSED_FOR_MIC,
            BackgroundMusicManager.resolvePlaybackMode(true, true, VoicePipelineState.PREPARING_MIC)
        )
        assertEquals(
            MusicPlaybackMode.PAUSED_FOR_MIC,
            BackgroundMusicManager.resolvePlaybackMode(true, true, VoicePipelineState.LISTENING_USER)
        )
        assertEquals(
            MusicPlaybackMode.PLAYING_DUCKED,
            BackgroundMusicManager.resolvePlaybackMode(true, true, VoicePipelineState.SPEAKING_TTS)
        )
        assertEquals(
            MusicPlaybackMode.PLAYING_DUCKED,
            BackgroundMusicManager.resolvePlaybackMode(true, true, VoicePipelineState.ECHO_GUARD_COOLDOWN)
        )
        assertEquals(
            MusicPlaybackMode.PLAYING_NORMAL,
            BackgroundMusicManager.resolvePlaybackMode(true, true, VoicePipelineState.IDLE)
        )
    }

    @Test
    fun gentleVolumeConstantsAndPreferencesPersistence() {
        assertTrue(BackgroundMusicManager.NORMAL_VOLUME in 0.15f..0.28f)
        assertTrue(BackgroundMusicManager.DUCKED_VOLUME in 0.01f..0.10f)
        assertTrue(BackgroundMusicManager.DUCKED_VOLUME < BackgroundMusicManager.NORMAL_VOLUME)

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacy = json.decodeFromString<AppPreferences>("""{"schemaVersion":5,"themeMode":"DARK"}""")
        assertFalse(legacy.backgroundMusicEnabled)

        val enabled = legacy.copy(backgroundMusicEnabled = true)
        val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(enabled))
        assertTrue(decoded.backgroundMusicEnabled)
        assertEquals(5, decoded.schemaVersion)
    }
}
