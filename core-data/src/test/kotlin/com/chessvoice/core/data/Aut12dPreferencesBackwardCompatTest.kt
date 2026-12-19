package com.chessvoice.core.data

import com.chessvoice.core.voice.VoiceConfirmationMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut12dPreferencesBackwardCompatTest {

    @Test
    fun `legacy json without aut12d fields loads with safe defaults`() {
        val tempFile = File.createTempFile("prefs_legacy_12c", ".json")
        tempFile.deleteOnExit()
        try {
            tempFile.writeText(
                """{"themeMode":"DARK","ttsEnabled":true,"digitalBoardVoiceAnnouncements":false}""",
                Charsets.UTF_8
            )
            val store = FileAppPreferencesStore(tempFile)
            val loaded = store.load()
            assertEquals(VoiceConfirmationMode.ALWAYS_CONFIRM, loaded.voiceConfirmationMode)
            assertTrue(loaded.boardSoundsEnabled)
            assertEquals(0.85f, loaded.soundEffectsVolume, 0.001f)
            assertTrue(loaded.hapticFeedbackEnabled)

            val updated = loaded.copy(
                voiceConfirmationMode = VoiceConfirmationMode.SMART_CONFIRM,
                boardSoundsEnabled = false,
                soundEffectsVolume = 0.5f,
                hapticFeedbackEnabled = false
            )
            store.save(updated)
            val reloaded = store.load()
            assertEquals(VoiceConfirmationMode.SMART_CONFIRM, reloaded.voiceConfirmationMode)
            assertEquals(false, reloaded.boardSoundsEnabled)
            assertEquals(0.5f, reloaded.soundEffectsVolume, 0.001f)
            assertEquals(false, reloaded.hapticFeedbackEnabled)
        } finally {
            tempFile.delete()
        }
    }
}
