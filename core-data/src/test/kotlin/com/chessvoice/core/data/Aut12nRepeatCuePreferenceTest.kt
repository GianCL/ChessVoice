package com.chessvoice.core.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class Aut12nRepeatCuePreferenceTest {

    @Test
    fun `useSoundCueForRepeat defaults to true and persists false round-trip`() {
        val dir = createTempDirectory("aut12n_prefs").toFile()
        try {
            val file = File(dir, "prefs.json")
            val store = FileAppPreferencesStore(file)

            val initial = store.load()
            assertTrue("Sonido corto debe ser predeterminado", initial.useSoundCueForRepeat)

            store.save(initial.copy(useSoundCueForRepeat = false))
            val reloaded = store.load()
            assertFalse("Debe persistir Voz «Repite» (false)", reloaded.useSoundCueForRepeat)

            store.save(reloaded.copy(useSoundCueForRepeat = true))
            assertTrue("Debe persistir Sonido corto (true)", store.load().useSoundCueForRepeat)
        } finally {
            dir.deleteRecursively()
        }
    }
}
