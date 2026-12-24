package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut28GuestLoginAndSignOutTest {

    @Test
    fun signedInUserSkipsWelcomePromptAndSeesSignOutButton() {
        val signedInByEmail = PlayerProfileState(
            playerId = "player-1234",
            onboardingCompleted = true,
            offlineOnly = false,
            email = "mateo@gmail.com",
            fullName = "Mateo García"
        )
        assertTrue(signedInByEmail.isGoogleSessionActive(hasStoredToken = false))
        assertFalse(signedInByEmail.shouldShowWelcomePromptOnLaunch(hasStoredToken = false))
        assertTrue(signedInByEmail.shouldShowSignOutButton(hasStoredToken = false))

        val signedInByToken = PlayerProfileState(
            playerId = "player-1234",
            onboardingCompleted = true,
            offlineOnly = false,
            email = ""
        )
        assertTrue(signedInByToken.isGoogleSessionActive(hasStoredToken = true))
        assertFalse(signedInByToken.shouldShowWelcomePromptOnLaunch(hasStoredToken = true))
        assertTrue(signedInByToken.shouldShowSignOutButton(hasStoredToken = true))
    }

    @Test
    fun guestUserSeesWelcomePromptOnColdStartAndHidesSignOutButton() {
        val guestOffline = PlayerProfileState(
            playerId = "player-guest-1",
            onboardingCompleted = true,
            offlineOnly = true,
            email = "",
            fullName = ""
        )
        assertFalse(guestOffline.isGoogleSessionActive(hasStoredToken = false))
        assertTrue(guestOffline.shouldShowWelcomePromptOnLaunch(hasStoredToken = false))
        assertFalse(guestOffline.shouldShowSignOutButton(hasStoredToken = false))

        // Incluso si hubiera un token residual, modo invitado explícito oculta Cerrar sesión
        assertFalse(guestOffline.isGoogleSessionActive(hasStoredToken = true))
        assertTrue(guestOffline.shouldShowWelcomePromptOnLaunch(hasStoredToken = true))
        assertFalse(guestOffline.shouldShowSignOutButton(hasStoredToken = true))
    }

    @Test
    fun signOutClearsActiveGoogleSessionAndReturnsToGuestWithoutLosingPlayerId() {
        val signedIn = PlayerProfileState(
            playerId = "player-keep-99",
            onboardingCompleted = true,
            offlineOnly = false,
            email = "ana@gmail.com",
            fullName = "Ana López",
            age = 14,
            academy = "Club Reyes",
            countryCode = "PE",
            city = "Cusco"
        )

        val afterSignOut = signedIn.signOutToGuest(nowMs = 12345L)
        assertTrue(afterSignOut.offlineOnly)
        assertTrue(afterSignOut.onboardingCompleted)
        assertEquals("", afterSignOut.email)
        assertEquals("", afterSignOut.fullName)
        assertEquals("player-keep-99", afterSignOut.playerId)
        assertEquals("Club Reyes", afterSignOut.academy)
        assertEquals("Cusco", afterSignOut.city)
        assertFalse(afterSignOut.isGoogleSessionActive(hasStoredToken = false))
        assertFalse(afterSignOut.shouldShowSignOutButton(hasStoredToken = false))
        assertTrue(afterSignOut.shouldShowWelcomePromptOnLaunch(hasStoredToken = false))
    }
}
