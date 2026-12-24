package com.chessvoice.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut37ClassicalPlaylistTest {

    @Test
    fun playlistHasFiveMozartAndFiveBeethovenPublicDomainTracks() {
        val tracks = ClassicalMusicCatalog.all
        assertEquals(10, tracks.size)
        assertEquals(5, tracks.count { it.composer == "Mozart" })
        assertEquals(5, tracks.count { it.composer == "Beethoven" })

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
            "mozart_k545",
            ClassicalMusicCatalog.nextTrack("mozart_k545", MusicPlaybackOrder.SINGLE_LOOP).id
        )
        assertEquals(
            "mozart_k525",
            ClassicalMusicCatalog.nextTrack("mozart_k545", MusicPlaybackOrder.PLAYLIST_LOOP).id
        )
        assertEquals(
            "mozart_k545",
            ClassicalMusicCatalog.nextTrack("beethoven_ode", MusicPlaybackOrder.PLAYLIST_LOOP).id
        )
        val shuffled = ClassicalMusicCatalog.nextTrack("mozart_k545", MusicPlaybackOrder.SHUFFLE) { 0 }
        assertFalse(shuffled.id == "mozart_k545")

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val prefs = AppPreferences(
            backgroundMusicEnabled = true,
            backgroundMusicTrackId = "beethoven_moonlight",
            backgroundMusicOrder = MusicPlaybackOrder.SHUFFLE.name
        )
        val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(prefs))
        assertTrue(decoded.backgroundMusicEnabled)
        assertEquals("beethoven_moonlight", decoded.backgroundMusicTrackId)
        assertEquals(MusicPlaybackOrder.SHUFFLE, MusicPlaybackOrder.fromKey(decoded.backgroundMusicOrder))
    }
}
