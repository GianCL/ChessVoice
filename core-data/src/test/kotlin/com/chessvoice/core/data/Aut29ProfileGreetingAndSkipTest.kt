package com.chessvoice.core.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut29ProfileGreetingAndSkipTest {

    private class FakeTransport(
        var pullResult: CloudPullResult,
        var pushResult: CloudPushResult = CloudPushResult.Updated(1000L, "cloud-p1")
    ) : CloudSyncTransport {
        override suspend fun pull(idToken: String): CloudPullResult = pullResult
        override suspend fun push(idToken: String, snapshot: CloudProgressSnapshot): CloudPushResult = pushResult
    }

    private fun emptyLocal() = LocalProgressBundle(
        profile = PlayerProfileState(playerId = "local-new-1"),
        preferences = AppPreferences(),
        academy = AcademyProgressState(),
        coach = CoachProgressState(),
        dino = DinoTacticsProgressState(playerId = "local-new-1"),
        updatedAtEpochMs = 100L
    )

    @Test
    fun returningGoogleUserWithCloudProfileSkipsFormAndGoesToHome() = runTest {
        val remote = CloudProgressSnapshot(
            playerId = "cloud-existing-77",
            profile = CloudProfileSnapshot(
                playerId = "cloud-existing-77",
                displayName = "Gian F.",
                category = "Libre",
                academy = "Club Reyes",
                countryCode = "PE",
                city = "Lima",
                selectedBoardThemeId = "web_bosque"
            ),
            academy = AcademyProgressState(completedLessonIds = setOf("a_01", "a_02")),
            updatedAtEpochMs = 500L
        )
        val manager = CloudProgressSyncManager(FakeTransport(CloudPullResult.Found(remote)), clockMs = { 900L })

        var mergedBundle: LocalProgressBundle? = null
        val outcome = manager.pullAndDecideOnboarding("valid-id-token", { emptyLocal() }) { mergedBundle = it }

        assertEquals(GoogleSignInSyncOutcome.SKIP_FORM_TO_HOME, outcome)
        val m = mergedBundle!!
        assertTrue(m.profile.onboardingCompleted)
        assertFalse(m.profile.offlineOnly)
        assertEquals("cloud-existing-77", m.profile.playerId)
        assertEquals("Gian F.", m.profile.displayName)
        assertEquals(setOf("a_01", "a_02"), m.academy.completedLessonIds)
        assertEquals("web_bosque", m.preferences.resolvedBoardTheme().id)
    }

    @Test
    fun newGoogleUserWithoutCloudProfileShowsForm() = runTest {
        val emptyManager = CloudProgressSyncManager(FakeTransport(CloudPullResult.Empty), clockMs = { 900L })
        val emptyOutcome = emptyManager.pullAndDecideOnboarding("valid-id-token", { emptyLocal() }) {}
        assertEquals(GoogleSignInSyncOutcome.SHOW_FORM_NEW_USER, emptyOutcome)

        // Perfil incompleto (solo default "Jugador") también debe mostrar formulario
        val incompleteRemote = CloudProgressSnapshot(
            playerId = "cloud-incomplete-1",
            profile = CloudProfileSnapshot(
                playerId = "cloud-incomplete-1",
                displayName = "Jugador",
                category = "Libre",
                countryCode = "PE",
                city = "Lima"
            ),
            updatedAtEpochMs = 200L
        )
        val incManager = CloudProgressSyncManager(FakeTransport(CloudPullResult.Found(incompleteRemote)), clockMs = { 900L })
        val incOutcome = incManager.pullAndDecideOnboarding("valid-id-token", { emptyLocal() }) {}
        assertEquals(GoogleSignInSyncOutcome.SHOW_FORM_NEW_USER, incOutcome)
    }

    @Test
    fun avatarInitialsAreComputedCleanly() {
        assertEquals("GF", PlayerProfileState.initialsForName("Gian F."))
        assertEquals("MG", PlayerProfileState.initialsForName("Mateo García"))
        assertEquals("C", PlayerProfileState.initialsForName("Carlos"))
        assertEquals("J", PlayerProfileState.initialsForName("   "))
    }
}
