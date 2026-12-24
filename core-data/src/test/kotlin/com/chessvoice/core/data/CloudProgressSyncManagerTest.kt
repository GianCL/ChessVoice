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
}
