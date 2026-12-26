package com.chessvoice.app.core.audio

import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.ClassicalMusicCatalog
import com.chessvoice.core.data.MusicSourceMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut74MusicCatalogAndFolderTest {

    @Test
    fun topTenCatalogHasTenUniqueTracksFromNihonichiFreeBgm() {
        val tracks = ClassicalMusicCatalog.all
        assertEquals(10, tracks.size)
        assertEquals(10, tracks.map { it.id }.toSet().size)
        assertEquals(10, tracks.map { it.title }.toSet().size)
        assertEquals(10, tracks.map { it.rawName }.toSet().size)
        assertTrue(tracks.all { it.rawName.startsWith("bg_v93_") })
        assertTrue(tracks.all { it.licenseTag == "Nihonichi Free BGM" })
        assertEquals("v93_01_battle_chess", ClassicalMusicCatalog.DEFAULT_TRACK_ID)
    }

    @Test
    fun musicSourceModePersistsAndFallsBackSafelyWhenEmptyOrInvalid() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacy = json.decodeFromString<AppPreferences>("""{"schemaVersion":5}""")
        assertEquals(MusicSourceMode.APP_CATALOG.name, legacy.musicSourceMode)
        assertNull(legacy.customMusicFolderUri)

        val custom = legacy.copy(
            musicSourceMode = MusicSourceMode.CUSTOM_FOLDER.name,
            customMusicFolderUri = "content://com.android.externalstorage.documents/tree/primary%3AMusic",
            customMusicFolderLabel = "Music"
        )
        val decoded = json.decodeFromString<AppPreferences>(json.encodeToString(custom))
        assertEquals(MusicSourceMode.CUSTOM_FOLDER, MusicSourceMode.fromKey(decoded.musicSourceMode))
        assertEquals("Music", decoded.customMusicFolderLabel)

        assertEquals(
            MusicSourceMode.CUSTOM_FOLDER,
            MusicSourceMode.resolveEffective(MusicSourceMode.CUSTOM_FOLDER, decoded.customMusicFolderUri, 5)
        )
        assertEquals(
            MusicSourceMode.APP_CATALOG,
            MusicSourceMode.resolveEffective(MusicSourceMode.CUSTOM_FOLDER, decoded.customMusicFolderUri, 0)
        )
        assertEquals(
            MusicSourceMode.APP_CATALOG,
            MusicSourceMode.resolveEffective(MusicSourceMode.CUSTOM_FOLDER, null, 10)
        )
    }

    @Test
    fun customFolderPolicyFiltersSupportedAudioExtensionsAndHiddenFolders() {
        val filtered = CustomMusicFolderPolicy.filterTrackNames(
            listOf(
                "track1.mp3",
                "calm.ogg",
                "bell.wav",
                "piano.m4a",
                "cover.jpg",
                "notes.txt",
                ".hidden.mp3",
                "video.mp4"
            )
        )
        assertEquals(listOf("track1.mp3", "calm.ogg", "bell.wav", "piano.m4a"), filtered)
        assertTrue(CustomMusicFolderPolicy.isIgnoredSubfolder(".thumbnails"))
        assertTrue(CustomMusicFolderPolicy.isIgnoredSubfolder("Android"))
        assertFalse(CustomMusicFolderPolicy.isIgnoredSubfolder("Favoritas"))
    }
}
