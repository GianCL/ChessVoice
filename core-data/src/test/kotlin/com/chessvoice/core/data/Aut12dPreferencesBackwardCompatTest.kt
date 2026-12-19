package com.chessvoice.core.data

import com.chessvoice.core.voice.VoiceConfirmationMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut12dPreferencesBackwardCompatTest {

    @Test
    fun `legacy json without aut12d fields loads with smart confirm default`() {
        val tempFile = File.createTempFile("prefs_legacy_12c", ".json")
        tempFile.deleteOnExit()
        try {
            tempFile.writeText(
                """{"themeMode":"DARK","ttsEnabled":true,"digitalBoardVoiceAnnouncements":false}""",
                Charsets.UTF_8
            )
            val store = FileAppPreferencesStore(tempFile)
            val loaded = store.load()
            assertEquals(VoiceConfirmationMode.SMART_CONFIRM, loaded.voiceConfirmationMode)
            assertTrue(loaded.boardSoundsEnabled)
            assertEquals(0.85f, loaded.soundEffectsVolume, 0.001f)
            assertTrue(loaded.hapticFeedbackEnabled)

            // Migración única desde AUT-12D (schemaVersion=3 con ALWAYS_CONFIRM) -> SMART_CONFIRM
            tempFile.writeText(
                """{"schemaVersion":3,"voiceConfirmationMode":"ALWAYS_CONFIRM"}""",
                Charsets.UTF_8
            )
            val migrated = store.load()
            assertEquals(4, migrated.schemaVersion)
            assertEquals(VoiceConfirmationMode.SMART_CONFIRM, migrated.voiceConfirmationMode)

            // Si el usuario elige explícitamente ALWAYS_CONFIRM o DIRECT_MODE en v4, se preserva intacto
            val explicitAlways = migrated.copy(voiceConfirmationMode = VoiceConfirmationMode.ALWAYS_CONFIRM)
            store.save(explicitAlways)
            assertEquals(VoiceConfirmationMode.ALWAYS_CONFIRM, store.load().voiceConfirmationMode)

            val explicitDirect = migrated.copy(
                voiceConfirmationMode = VoiceConfirmationMode.DIRECT_MODE,
                boardSoundsEnabled = false,
                soundEffectsVolume = 0.5f,
                hapticFeedbackEnabled = false
            )
            store.save(explicitDirect)
            val reloaded = store.load()
            assertEquals(VoiceConfirmationMode.DIRECT_MODE, reloaded.voiceConfirmationMode)
            assertEquals(false, reloaded.boardSoundsEnabled)
            assertEquals(0.5f, reloaded.soundEffectsVolume, 0.001f)
            assertEquals(false, reloaded.hapticFeedbackEnabled)
        } finally {
            tempFile.delete()
        }
    }
}
