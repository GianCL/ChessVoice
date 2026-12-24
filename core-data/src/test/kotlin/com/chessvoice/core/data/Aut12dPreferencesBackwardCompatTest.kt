package com.chessvoice.core.data

import com.chessvoice.core.voice.VoiceConfirmationMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Aut12dPreferencesBackwardCompatTest {

    @Test
    fun `legacy json migrates cleanly to direct mode default while preserving user overrides in v5`() {
        val tempFile = File.createTempFile("prefs_legacy_12f", ".json")
        tempFile.deleteOnExit()
        try {
            // 1) Instalación nueva o JSON heredado sin campos nuevos -> Modo directo predeterminado
            tempFile.writeText(
                """{"themeMode":"DARK","ttsEnabled":true,"digitalBoardVoiceAnnouncements":false}""",
                Charsets.UTF_8
            )
            val store = FileAppPreferencesStore(tempFile)
            val loaded = store.load()
            assertEquals(5, loaded.schemaVersion)
            assertEquals(VoiceConfirmationMode.DIRECT_MODE, loaded.voiceConfirmationMode)
            assertEquals(280L, loaded.echoGuardMs)
            assertFalse(loaded.digitalBoardVoiceAnnouncements)
            assertTrue(loaded.boardSoundsEnabled)
            assertEquals(0.85f, loaded.soundEffectsVolume, 0.001f)
            assertTrue(loaded.hapticFeedbackEnabled)

            // 2) Migración única desde AUT-12D (v3 ALWAYS_CONFIRM) y AUT-12E (v4 SMART_CONFIRM) -> DIRECT_MODE
            tempFile.writeText(
                """{"schemaVersion":4,"voiceConfirmationMode":"SMART_CONFIRM"}""",
                Charsets.UTF_8
            )
            val migrated = store.load()
            assertEquals(5, migrated.schemaVersion)
            assertEquals(VoiceConfirmationMode.DIRECT_MODE, migrated.voiceConfirmationMode)

            // 3) Si el usuario elige explícitamente una opción secundaria en v5, se conserva intacta
            store.save(migrated.copy(voiceConfirmationMode = VoiceConfirmationMode.SMART_CONFIRM))
            assertEquals(VoiceConfirmationMode.SMART_CONFIRM, store.load().voiceConfirmationMode)

            store.save(
                migrated.copy(
                    voiceConfirmationMode = VoiceConfirmationMode.ALWAYS_CONFIRM,
                    boardSoundsEnabled = false,
                    soundEffectsVolume = 0.5f,
                    hapticFeedbackEnabled = false
                )
            )
            val reloaded = store.load()
            assertEquals(VoiceConfirmationMode.ALWAYS_CONFIRM, reloaded.voiceConfirmationMode)
            assertFalse(reloaded.boardSoundsEnabled)
            assertEquals(0.5f, reloaded.soundEffectsVolume, 0.001f)
            assertFalse(reloaded.hapticFeedbackEnabled)
        } finally {
            tempFile.delete()
        }
    }
}
