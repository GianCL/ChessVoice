package com.chessvoice.core.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudProgressSyncManagerTest {

    private class FakeTransport(
        var pullResult: CloudPullResult = CloudPullResult.Empty,
        var pushResult: CloudPushResult = CloudPushResult.Updated(1000L, "player-cloud-1")
    ) : CloudSyncTransport {
        var pullCalls = 0
        var pushCalls = 0
        var lastPushed: CloudProgressSnapshot? = null

        override suspend fun pull(idToken: String): CloudPullResult {
            pullCalls++
            return pullResult
        }

        override suspend fun push(idToken: String, snapshot: CloudProgressSnapshot): CloudPushResult {
            pushCalls++
            lastPushed = snapshot
            return pushResult
        }
    }

    private fun sampleBundle(
        playerId: String = "player-local-1",
        lessons: Set<String> = emptySet(),
        bestByTask: Map<String, DinoTaskRecord> = emptyMap(),
        reviewedGames: Int = 0,
        updatedAt: Long = 100L
    ) = LocalProgressBundle(
        profile = PlayerProfileState(
            playerId = playerId,
            fullName = "Mateo García",
            age = 12,
            city = "Lima",
            countryCode = "PE",
            updatedAtEpochMs = updatedAt
        ),
        preferences = AppPreferences().withSelectedBoardTheme("tournament_green"),
        academy = AcademyProgressState(completedLessonIds = lessons, streakDays = if (lessons.isEmpty()) 0 else 2, lastLessonEpochDay = 10L),
        coach = CoachProgressState(totalReviewedGames = reviewedGames, reviewedGameIds = if (reviewedGames > 0) listOf("g1") else emptyList(), lastReviewedAtEpochMs = updatedAt),
        dino = DinoTacticsProgressState(playerId = playerId, bestByTask = bestByTask),
        updatedAtEpochMs = updatedAt
    )

    private fun record(taskId: String, completed: Int, lives: Int, elapsedMs: Long) = DinoTaskRecord(
        taskId = taskId,
        playerId = "p1",
        nickname = "Mateo G.",
        completedCount = completed,
        totalCount = 50,
        livesLeft = lives,
        elapsedMs = elapsedMs,
        recordedAtEpochMs = 500L
    )

    @Test
    fun pullAndMergeUnionsAcademyPicksBestDinoAndUnifiesPlayerId() = runTest {
        val localRecSlow = record("t1", completed = 50, lives = 3, elapsedMs = 120_000L)
        val cloudRecFast = record("t1", completed = 50, lives = 3, elapsedMs = 80_000L)
        val localOnlyRec = record("t2", completed = 40, lives = 2, elapsedMs = 95_000L)

        val local = sampleBundle(
            playerId = "player-local-aaa",
            lessons = setOf("a_01", "a_02"),
            bestByTask = mapOf("t1" to localRecSlow, "t2" to localOnlyRec),
            reviewedGames = 1,
            updatedAt = 200L
        )
        val remote = CloudProgressSnapshot(
            playerId = "player-cloud-zzz",
            profile = CloudProfileSnapshot(playerId = "player-cloud-zzz", selectedBoardThemeId = "web_bosque"),
            academy = AcademyProgressState(completedLessonIds = setOf("a_02", "a_03"), passedQuizModuleIds = setOf("mod_a"), streakDays = 4, lastLessonEpochDay = 12L),
            coach = CoachProgressState(totalReviewedGames = 3, reviewedGameIds = listOf("g1", "g2", "g3"), lastReviewedAtEpochMs = 300L),
            dinoRecords = CloudDinoRecordsSnapshot(
                bestByTask = mapOf("t1" to cloudRecFast),
                lastSubmitResultByTask = mapOf("t1" to DinoScoreSubmitResult(ok = true, rankGlobal = 2, inAnyTop100 = true))
            ),
            updatedAtEpochMs = 500L
        )

        val transport = FakeTransport(pullResult = CloudPullResult.Found(remote))
        val manager = CloudProgressSyncManager(transport, clockMs = { 999L })

        var mergedOut: LocalProgressBundle? = null
        val ok = manager.syncNow("valid-token", { local }) { mergedOut = it }

        assertTrue(ok)
        assertEquals(1, transport.pullCalls)
        assertEquals(1, transport.pushCalls) // pushed back because local had a_01 + t2
        val m = mergedOut!!
        assertEquals("player-cloud-zzz", m.profile.playerId)
        assertEquals("player-cloud-zzz", m.dino.playerId)
        assertEquals(setOf("a_01", "a_02", "a_03"), m.academy.completedLessonIds)
        assertEquals(setOf("mod_a"), m.academy.passedQuizModuleIds)
        assertEquals(4, m.academy.streakDays)
        assertEquals(3, m.coach.totalReviewedGames)
        assertEquals(80_000L, m.dino.bestByTask["t1"]!!.elapsedMs) // faster cloud win
        assertEquals(40, m.dino.bestByTask["t2"]!!.completedCount) // preserved local-only record
        assertEquals(2, m.dino.lastSubmitResultByTask["t1"]!!.rankGlobal)
        assertEquals("web_bosque", m.preferences.resolvedBoardTheme().id)
        assertEquals(999L, manager.status.value.lastSyncEpochMs)
    }

    @Test
    fun offlineOrExpiredTokenFailsGracefullyWithoutThrowing() = runTest {
        val local = sampleBundle(lessons = setOf("a_01"))

        val offlineTransport = FakeTransport(pullResult = CloudPullResult.OfflineOrError("network"))
        val offlineManager = CloudProgressSyncManager(offlineTransport, clockMs = { 1000L })
        var mergedCalled = false
        val offOk = offlineManager.syncNow("tok", { local }) { mergedCalled = true }
        assertFalse(offOk)
        assertFalse(mergedCalled)
        assertTrue(offlineManager.status.value.lastSyncMessage.contains("offline", ignoreCase = true))

        val expiredTransport = FakeTransport(pullResult = CloudPullResult.Unauthorized)
        val expiredManager = CloudProgressSyncManager(expiredTransport, clockMs = { 1000L })
        val expOk = expiredManager.syncNow("expired", { local }) { mergedCalled = true }
        assertFalse(expOk)
        assertFalse(mergedCalled)
        assertTrue(expiredManager.status.value.lastSyncMessage.contains("expirada", ignoreCase = true))
    }

    @Test
    fun emptyCloudPushesLocalSnapshotImmediately() = runTest {
        val local = sampleBundle(lessons = setOf("a_01", "a_02"))
        val transport = FakeTransport(pullResult = CloudPullResult.Empty)
        val manager = CloudProgressSyncManager(transport, clockMs = { 2000L })
        val ok = manager.syncNow("tok", { local }) {}
        assertTrue(ok)
        assertEquals(1, transport.pushCalls)
        assertEquals(setOf("a_01", "a_02"), transport.lastPushed!!.academy.completedLessonIds)
        assertEquals(2000L, manager.status.value.lastSyncEpochMs)
    }

    @Test
    fun blankTokenReturnsOfflinePromptWithoutCallingTransport() = runTest {
        val transport = FakeTransport()
        val manager = CloudProgressSyncManager(transport)
        val ok = manager.syncNow("", { sampleBundle() }) {}
        assertFalse(ok)
        assertEquals(0, transport.pullCalls)
        assertEquals(0, transport.pushCalls)
        assertFalse(manager.status.value.isSignedIn)
    }

    @Test
    fun mergeSubmitResultsKeepsBestPodiumRank() {
        val merged = CloudProgressMerger.mergeDinoSubmitResults(
            local = mapOf("t1" to DinoScoreSubmitResult(ok = true, rankGlobal = 5, rankCountry = 1, inAnyTop100 = true)),
            remote = mapOf("t1" to DinoScoreSubmitResult(ok = true, rankGlobal = 2, rankCity = 1, inAnyTop100 = true))
        )
        assertEquals(2, merged["t1"]!!.rankGlobal)
        assertEquals(1, merged["t1"]!!.rankCountry)
        assertEquals(1, merged["t1"]!!.rankCity)
    }

    @Test
    fun cleanReinstallRestoresFullProgressAndRecentFields() = runTest {
        val emptyLocal = LocalProgressBundle(
            profile = PlayerProfileState(playerId = "fresh-install-uuid"),
            preferences = AppPreferences(
                menuSoundsEnabled = true,
                customMusicFolderUri = "content://local-device/music",
                customMusicFolderLabel = "Mi carpeta"
            ),
            academy = AcademyProgressState(),
            coach = CoachProgressState(),
            dino = DinoTacticsProgressState(playerId = "fresh-install-uuid"),
            updatedAtEpochMs = 0L
        )
        val cloudFull = CloudProgressSnapshot(
            playerId = "account-canonical-123",
            profile = CloudProfileSnapshot(
                playerId = "account-canonical-123",
                displayName = "Mateo G.",
                category = "Sub-12",
                countryCode = "PE",
                city = "Lima",
                menuSoundsEnabled = false,
                usageCounts = mapOf("DINO_TACTICS" to 12, "MATCH_SETUP" to 5),
                usageLastSeenMs = mapOf("DINO_TACTICS" to 900L),
                sessionDeviceId = "device-old-uuid"
            ),
            academy = AcademyProgressState(
                completedLessonIds = setOf("l1", "l2", "l3"),
                passedQuizModuleIds = setOf("q1"),
                unlockedBadges = setOf("first_win"),
                streakDays = 7,
                lastLessonEpochDay = 25L
            ),
            coach = CoachProgressState(
                totalReviewedGames = 4,
                reviewedGameIds = listOf("g1", "g2", "g3", "g4"),
                lastReviewedAtEpochMs = 800L
            ),
            dinoRecords = CloudDinoRecordsSnapshot(
                bestByTask = mapOf("t_mate1" to record("t_mate1", completed = 50, lives = 3, elapsedMs = 45_000L)),
                lastTaskId = "t_mate1",
                lastTaskTimestampMs = 950L,
                taskUsageCounts = mapOf("t_mate1" to 9),
                taskLastPlayedMs = mapOf("t_mate1" to 950L)
            ),
            updatedAtEpochMs = 1_000L,
            sessionDeviceId = "device-old-uuid"
        )

        val transport = FakeTransport(pullResult = CloudPullResult.Found(cloudFull))
        val manager = CloudProgressSyncManager(transport, clockMs = { 1_100L }, sessionDeviceId = "device-new-uuid")
        var mergedOut: LocalProgressBundle? = null
        val outcome = manager.pullAndDecideOnboarding("valid-tok", { emptyLocal }) { mergedOut = it }

        assertEquals(GoogleSignInSyncOutcome.SKIP_FORM_TO_HOME, outcome)
        val m = mergedOut!!
        assertEquals("account-canonical-123", m.profile.playerId)
        assertEquals(setOf("l1", "l2", "l3"), m.academy.completedLessonIds)
        assertEquals(setOf("q1"), m.academy.passedQuizModuleIds)
        assertEquals(setOf("first_win"), m.academy.unlockedBadges)
        assertEquals(4, m.coach.totalReviewedGames)
        assertEquals("t_mate1", m.dino.lastTaskId)
        assertEquals(9, m.dino.taskUsageCounts["t_mate1"])
        assertEquals(12, m.preferences.usageCounts["DINO_TACTICS"])
        assertFalse(m.preferences.menuSoundsEnabled)
        // Conserva URI local SAF propia del dispositivo
        assertEquals("content://local-device/music", m.preferences.customMusicFolderUri)
        assertTrue(manager.status.value.sessionConflictDetected)
        assertFalse(manager.status.value.isAuthExpired)
    }

    @Test
    fun twoDevicesSameEmailKeepMaxOfBothAndExcludeLocalSafUriFromCloudSnapshot() = runTest {
        val safUri = "content://com.android.externalstorage.documents/tree/primary%3AMusic"
        val local = sampleBundle(
            playerId = "acct-shared-id",
            lessons = setOf("a_01", "a_02", "a_03", "a_04"),
            bestByTask = mapOf("t1" to record("t1", completed = 30, lives = 1, elapsedMs = 90_000L)),
            updatedAt = 200L
        ).let {
            it.copy(
                preferences = it.preferences.copy(
                    customMusicFolderUri = safUri,
                    customMusicFolderLabel = "Favoritas",
                    usageCounts = mapOf("DINO_TACTICS" to 10, "BLINDFOLD" to 3)
                ),
                dino = it.dino.copy(
                    lastTaskId = "t1",
                    lastTaskTimestampMs = 400L,
                    taskUsageCounts = mapOf("t1" to 4)
                )
            )
        }
        val remote = CloudProgressSnapshot(
            playerId = "acct-shared-id",
            profile = CloudProfileSnapshot(
                playerId = "acct-shared-id",
                usageCounts = mapOf("DINO_TACTICS" to 6, "TWO_PLAYER_MATCH" to 8)
            ),
            academy = AcademyProgressState(completedLessonIds = setOf("a_01")),
            dinoRecords = CloudDinoRecordsSnapshot(
                bestByTask = mapOf("t1" to record("t1", completed = 50, lives = 3, elapsedMs = 60_000L)),
                lastTaskId = "t2",
                lastTaskTimestampMs = 900L,
                taskUsageCounts = mapOf("t1" to 2, "t2" to 7)
            ),
            updatedAtEpochMs = 300L
        )

        val snapshot = CloudProgressMerger.buildSnapshot(local, sessionDeviceId = "dev-uuid-1")
        val encodedProfile = CloudProgressMerger.encodeProfile(snapshot.profile)
        assertFalse("SAF URI must never leak into cloud snapshot", encodedProfile.contains(safUri))
        assertFalse("SAF label must never leak into cloud snapshot", encodedProfile.contains("Favoritas"))

        val merged = CloudProgressMerger.mergeAll(local, remote, localSessionDeviceId = "dev-uuid-1")
        assertEquals(setOf("a_01", "a_02", "a_03", "a_04"), merged.bundle.academy.completedLessonIds)
        assertEquals(50, merged.bundle.dino.bestByTask["t1"]!!.completedCount)
        assertEquals(10, merged.bundle.preferences.usageCounts["DINO_TACTICS"])
        assertEquals(8, merged.bundle.preferences.usageCounts["TWO_PLAYER_MATCH"])
        assertEquals(3, merged.bundle.preferences.usageCounts["BLINDFOLD"])
        assertEquals(4, merged.bundle.dino.taskUsageCounts["t1"])
        assertEquals(7, merged.bundle.dino.taskUsageCounts["t2"])
        assertEquals("t2", merged.bundle.dino.lastTaskId)
        assertEquals(safUri, merged.bundle.preferences.customMusicFolderUri)
        assertTrue(merged.needsPushBack)
    }

    @Test
    fun accountSwitchAtoBPushesAFinalClearsTokenAndNeverMixesStateIntoB() = runTest {
        assertTrue(CloudAccountSwitchPolicy.isDifferentAccount("Alice@Mail.com", "bob@mail.com"))
        assertFalse(CloudAccountSwitchPolicy.isDifferentAccount("Alice@Mail.com", "alice@mail.com"))
        assertFalse(CloudAccountSwitchPolicy.isDifferentAccount("", "bob@mail.com"))

        val localA = sampleBundle(
            playerId = "player-A-11111",
            lessons = setOf("alice_l1", "alice_l2"),
            bestByTask = mapOf("t1" to record("t1", completed = 50, lives = 3, elapsedMs = 55_000L)),
            reviewedGames = 5,
            updatedAt = 500L
        ).let { it.copy(profile = it.profile.copy(email = "alice@mail.com", fullName = "Alice Pérez")) }

        val cloudB = CloudProgressSnapshot(
            playerId = "player-B-22222",
            profile = CloudProfileSnapshot(
                playerId = "player-B-22222",
                displayName = "Bob S.",
                category = "Open",
                countryCode = "MX",
                city = "CDMX"
            ),
            academy = AcademyProgressState(completedLessonIds = setOf("bob_l1")),
            dinoRecords = CloudDinoRecordsSnapshot(
                bestByTask = mapOf("t9" to record("t9", completed = 10, lives = 2, elapsedMs = 88_000L))
            ),
            updatedAtEpochMs = 600L
        )

        val transport = FakeTransport(pullResult = CloudPullResult.Found(cloudB))
        val manager = CloudProgressSyncManager(transport, clockMs = { 1_000L }, sessionDeviceId = "dev-switch-1")
        var clearedA = false
        var mergedB: LocalProgressBundle? = null
        var freshBLoc: LocalProgressBundle? = null

        val outcome = manager.switchAccountCleanly(
            previousIdToken = "token-A",
            newIdToken = "token-B",
            readPreviousLocal = { localA },
            onClearPreviousSession = { clearedA = true },
            resetToNewAccountLocal = {
                CloudAccountSwitchPolicy.createFreshAccountLocalBundle(
                    newEmail = "bob@mail.com",
                    newFullName = "Bob Silva",
                    devicePreferences = localA.preferences,
                    freshPlayerId = "fresh-tmp-B"
                ).also { freshBLoc = it }
            },
            onMerged = { mergedB = it }
        )

        assertTrue("Token/state A must be cleared before pulling B", clearedA)
        assertEquals(GoogleSignInSyncOutcome.SKIP_FORM_TO_HOME, outcome)
        assertEquals("Final push for A must happen before clearing", "player-A-11111", transport.lastPushed!!.playerId)
        assertEquals(1, transport.pushCalls)
        assertEquals(1, transport.pullCalls)

        val b = mergedB!!
        assertEquals("player-B-22222", b.profile.playerId)
        assertEquals("player-B-22222", b.dino.playerId)
        assertEquals("bob@mail.com", b.profile.email)
        assertEquals("Bob Silva", b.profile.fullName)
        assertFalse("Alice lessons must NOT leak into Bob", b.academy.completedLessonIds.contains("alice_l1"))
        assertEquals(setOf("bob_l1"), b.academy.completedLessonIds)
        assertFalse("Alice Dino records must NOT leak into Bob", b.dino.bestByTask.containsKey("t1"))
        assertTrue(b.dino.bestByTask.containsKey("t9"))
        assertEquals(0, b.coach.totalReviewedGames)
        assertEquals("fresh-tmp-B", freshBLoc!!.profile.playerId)
    }

    @Test
    fun unauthorizedOnPullOrPushPreservesLocalDataAndFlagsAuthExpired() = runTest {
        val local = sampleBundle(lessons = setOf("keep_me_1", "keep_me_2"))

        val pull401Transport = FakeTransport(pullResult = CloudPullResult.Unauthorized)
        val pullManager = CloudProgressSyncManager(pull401Transport, clockMs = { 2_000L })
        var modified = false
        val pullOk = pullManager.syncNow("expired-tok", { local }) { modified = true }
        assertFalse(pullOk)
        assertFalse(modified)
        assertTrue(pullManager.status.value.isAuthExpired)
        assertTrue(pullManager.status.value.lastSyncMessage.contains("expirada", ignoreCase = true))

        val push401Transport = FakeTransport(pushResult = CloudPushResult.Unauthorized)
        val pushManager = CloudProgressSyncManager(push401Transport, clockMs = { 2_000L })
        val pushOk = pushManager.pushBestEffort("expired-tok", local) { modified = true }
        assertFalse(pushOk)
        assertFalse(modified)
        assertTrue(pushManager.status.value.isAuthExpired)
        assertTrue(pushManager.status.value.lastSyncMessage.contains("expirada", ignoreCase = true))
    }

    @Test
    fun legacyCloudJsonWithoutAut76FieldsDecodesRetrocompatibly() {
        val legacyProfile = CloudProgressMerger.json.decodeFromString<CloudProfileSnapshot>(
            """{"playerId":"p12345678","displayName":"Ana P.","unknownFutureField":"ignored"}"""
        )
        assertEquals("", legacyProfile.sessionDeviceId)
        assertEquals(null, legacyProfile.menuSoundsEnabled)
        assertTrue(legacyProfile.usageCounts.isEmpty())

        val legacyDino = CloudProgressMerger.json.decodeFromString<CloudDinoRecordsSnapshot>(
            """{"bestByTask":{},"extraField":42}"""
        )
        assertEquals("", legacyDino.lastTaskId)
        assertTrue(legacyDino.taskUsageCounts.isEmpty())
    }
}
