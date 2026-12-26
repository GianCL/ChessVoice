package com.chessvoice.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut37ClassicalPlaylistTest {

    @Test
    fun playlistHasTenUniqueCommercialSafeModernTracks() {
        val tracks = ClassicalMusicCatalog.all
        assertEquals(10, tracks.size)

        val ids = tracks.map { it.id }.toSet()
        assertEquals(10, ids.size)
        val rawNames = tracks.map { it.rawName }.toSet()
        assertEquals(10, rawNames.size)

        for (t in tracks) {
            val lic = t.licenseTag.lowercase()
            assertTrue(
                "${t.id} debe tener licencia verificada apta para apps comerciales: ${t.licenseTag}",
                lic.contains("public domain") || lic.contains("cc0") || lic.contains("nihonichi free bgm")
            )
            assertFalse("${t.id} no puede usar NC", lic.contains("nc"))
            assertFalse("${t.id} no puede usar share-alike", lic.contains("sa"))
        }
    }

    @Test
    fun nextTrackModesAndPreferencesRoundTrip() {
        assertEquals(
            "v93_01_battle_chess",
            ClassicalMusicCatalog.nextTrack("v93_01_battle_chess", MusicPlaybackOrder.SINGLE_LOOP).id
        )
        assertEquals(
            "v93_02_power_rock",
            ClassicalMusicCatalog.nextTrack("v93_01_battle_chess", MusicPlaybackOrder.PLAYLIST_LOOP).id
        )
        assertEquals(
            "v93_01_battle_chess",
            ClassicalMusicCatalog.nextTrack("v93_10_house_focus", MusicPlaybackOrder.PLAYLIST_LOOP).id
        )
        val shuffled = ClassicalMusicCatalog.nextTrack("v93_01_battle_chess", MusicPlaybackOrder.SHUFFLE) { 0 }
        assertFalse(shuffled.id == "v93_01_battle_chess")

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val prefs = AppPreferences(
            backgroundMusicEnabled = true,
            backgroundMusicTrackId = "v93_06_electro_funk",
            backgroundMusicOrder = MusicPlaybackOrder.SHUFFLE.name
        )
        val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(prefs))
        assertTrue(decoded.backgroundMusicEnabled)
        assertEquals("v93_06_electro_funk", decoded.backgroundMusicTrackId)
        assertEquals(MusicPlaybackOrder.SHUFFLE, MusicPlaybackOrder.fromKey(decoded.backgroundMusicOrder))
    }
}
