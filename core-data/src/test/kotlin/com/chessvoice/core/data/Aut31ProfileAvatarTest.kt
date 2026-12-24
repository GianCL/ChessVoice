package com.chessvoice.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut31ProfileAvatarTest {

    @Test
    fun fallsBackToInitialsWhenAvatarMissingOrGuest() {
        val noPhoto = PlayerProfileState(
            playerId = "p1",
            offlineOnly = false,
            email = "gian@gmail.com",
            fullName = "Gian Carlos",
            localAvatarPath = ""
        )
        assertFalse(noPhoto.hasReadableAvatar(isGoogleSignedIn = true) { true })
        assertEquals("GC", noPhoto.avatarInitials)

        val missingFile = noPhoto.copy(localAvatarPath = "/tmp/nonexistent_avatar.jpg")
        assertFalse(missingFile.hasReadableAvatar(isGoogleSignedIn = true) { false })

        val existingFile = noPhoto.copy(localAvatarPath = "/data/files/profile_avatar.jpg")
        assertTrue(existingFile.hasReadableAvatar(isGoogleSignedIn = true) { true })
        assertFalse(existingFile.hasReadableAvatar(isGoogleSignedIn = false) { true })
    }

    @Test
    fun signOutClearsLocalAvatarPath() {
        val signedIn = PlayerProfileState(
            playerId = "p2",
            offlineOnly = false,
            email = "ana@gmail.com",
            fullName = "Ana López",
            localAvatarPath = "/data/files/profile_avatar.jpg"
        )
        val guest = signedIn.signOutToGuest(nowMs = 5000L)
        assertEquals("", guest.localAvatarPath)
        assertEquals("", guest.email)
        assertEquals("", guest.fullName)
        assertTrue(guest.offlineOnly)
    }

    @Test
    fun cloudProfileSnapshotNeverIncludesAvatarPhotoOrEmail() {
        val json = Json { encodeDefaults = true }
        val encoded = json.encodeToString(
            CloudProfileSnapshot(
                playerId = "p3",
                displayName = "Gian F.",
                category = "Libre",
                academy = "Club Reyes",
                countryCode = "PE",
                city = "Lima"
            )
        )
        assertFalse(encoded.contains("avatar", ignoreCase = true))
        assertFalse(encoded.contains("photo", ignoreCase = true))
        assertFalse(encoded.contains("email", ignoreCase = true))
    }
}
