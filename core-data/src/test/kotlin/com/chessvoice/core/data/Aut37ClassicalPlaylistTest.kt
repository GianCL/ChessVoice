package com.chessvoice.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut37ClassicalPlaylistTest {

    @Test
    fun playlistHasTenUniqueCc0MotivatingTracks() {
        val tracks = ClassicalMusicCatalog.all
        assertEquals(10, tracks.size)

        val ids = tracks.map { it.id }.toSet()
        assertEquals(10, ids.size)
        val rawNames = tracks.map { it.rawName }.toSet()
        assertEquals(10, rawNames.size)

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
            "mot_01_amanecer",
            ClassicalMusicCatalog.nextTrack("mot_01_amanecer", MusicPlaybackOrder.SINGLE_LOOP).id
        )
        assertEquals(
            "mot_02_valle_verde",
            ClassicalMusicCatalog.nextTrack("mot_01_amanecer", MusicPlaybackOrder.PLAYLIST_LOOP).id
        )
        assertEquals(
            "mot_01_amanecer",
            ClassicalMusicCatalog.nextTrack("mot_10_marcha_final", MusicPlaybackOrder.PLAYLIST_LOOP).id
        )
        val shuffled = ClassicalMusicCatalog.nextTrack("mot_01_amanecer", MusicPlaybackOrder.SHUFFLE) { 0 }
        assertFalse(shuffled.id == "mot_01_amanecer")

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val prefs = AppPreferences(
            backgroundMusicEnabled = true,
            backgroundMusicTrackId = "mot_06_camino_maestro",
            backgroundMusicOrder = MusicPlaybackOrder.SHUFFLE.name
        )
        val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(prefs))
        assertTrue(decoded.backgroundMusicEnabled)
        assertEquals("mot_06_camino_maestro", decoded.backgroundMusicTrackId)
        assertEquals(MusicPlaybackOrder.SHUFFLE, MusicPlaybackOrder.fromKey(decoded.backgroundMusicOrder))
    }
}
