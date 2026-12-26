package com.chessvoice.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut37ClassicalPlaylistTest {

    @Test
    fun playlistHasFiveUniqueCc0ElectronicTracks() {
        val tracks = ClassicalMusicCatalog.all
        assertEquals(5, tracks.size)

        val ids = tracks.map { it.id }.toSet()
        assertEquals(5, ids.size)
        val rawNames = tracks.map { it.rawName }.toSet()
        assertEquals(5, rawNames.size)

        for (t in tracks) {
            val lic = t.licenseTag.lowercase()
            assertTrue("${t.id} debe ser Public domain o CC0: ${t.licenseTag}", lic.contains("public domain") || lic.contains("cc0"))
            assertFalse("${t.id} no puede usar NC", lic.contains("nc"))
            assertFalse("${t.id} no puede usar share-alike", lic.contains("sa"))
        }
    }

    @Test
    fun nextTrackModesAndPreferencesRoundTrip() {
        assertEquals(
            "elec_01_synth_pulse",
            ClassicalMusicCatalog.nextTrack("elec_01_synth_pulse", MusicPlaybackOrder.SINGLE_LOOP).id
        )
        assertEquals(
            "elec_02_neon_pop",
            ClassicalMusicCatalog.nextTrack("elec_01_synth_pulse", MusicPlaybackOrder.PLAYLIST_LOOP).id
        )
        assertEquals(
            "elec_01_synth_pulse",
            ClassicalMusicCatalog.nextTrack("elec_05_focus_beat", MusicPlaybackOrder.PLAYLIST_LOOP).id
        )
        val shuffled = ClassicalMusicCatalog.nextTrack("elec_01_synth_pulse", MusicPlaybackOrder.SHUFFLE) { 0 }
        assertFalse(shuffled.id == "elec_01_synth_pulse")

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val prefs = AppPreferences(
            backgroundMusicEnabled = true,
            backgroundMusicTrackId = "elec_03_arcade_quest",
            backgroundMusicOrder = MusicPlaybackOrder.SHUFFLE.name
        )
        val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(prefs))
        assertTrue(decoded.backgroundMusicEnabled)
        assertEquals("elec_03_arcade_quest", decoded.backgroundMusicTrackId)
        assertEquals(MusicPlaybackOrder.SHUFFLE, MusicPlaybackOrder.fromKey(decoded.backgroundMusicOrder))
    }
}
