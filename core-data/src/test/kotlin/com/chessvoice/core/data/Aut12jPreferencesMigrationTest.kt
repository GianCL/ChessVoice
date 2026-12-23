package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class Aut12jPreferencesMigrationTest {

    @Test
    fun `legacy moonshine selectedAsrEngineKey migrates cleanly to vosk_small_es preserving other fields`() {
        val f = File.createTempFile("aut12j_prefs_", ".json")
        f.deleteOnExit()
        try {
            val store = FileAppPreferencesStore(f)
            store.save(
                AppPreferences(
                    themeMode = AppThemeMode.LIGHT,
                    selectedAsrEngineKey = "moonshine_tiny_streaming_es"
                )
            )
            val loaded = store.load()
            assertEquals("vosk_small_es", loaded.selectedAsrEngineKey)
            assertEquals(AppThemeMode.LIGHT, loaded.themeMode)
        } finally {
            f.delete()
        }
    }
}
