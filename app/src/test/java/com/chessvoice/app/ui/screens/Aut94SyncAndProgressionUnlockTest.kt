package com.chessvoice.app.ui.screens

import com.chessvoice.core.data.AcademyProgressState
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BeginnerLearnLessons
import com.chessvoice.core.data.BeginnerLearnProgressState
import com.chessvoice.core.data.BeginnerModuleId
import com.chessvoice.core.data.CloudAccountSwitchPolicy
import com.chessvoice.core.data.CloudDinoRecordsSnapshot
import com.chessvoice.core.data.CloudProgressMerger
import com.chessvoice.core.data.CloudProgressSnapshot
import com.chessvoice.core.data.CloudProgressSyncManager
import com.chessvoice.core.data.CloudPullResult
import com.chessvoice.core.data.CloudPushResult
import com.chessvoice.core.data.CloudSyncTransport
import com.chessvoice.core.data.CoachProgressState
import com.chessvoice.core.data.DinoTacticsProgressState
import com.chessvoice.core.data.DinoTaskIndexEntry
import com.chessvoice.core.data.DinoTaskRecord
import com.chessvoice.core.data.DinosaurMatchOutcome
import com.chessvoice.core.data.LocalProgressBundle
import com.chessvoice.core.data.PlayerMistakeRecord
import com.chessvoice.core.data.PlayerProfileState
import com.chessvoice.core.data.ProgressionUnlockPolicy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests JVM de `AUT-94`:
 * 1. Sincronización monótona Xiaomi → BlueStacks (sin pérdida por reloj más nuevo ni campos faltantes).
 * 2. Fusión de `dinosaurResults`, `beginnerStars` y `playerMistakes`.
 * 3. Cambio de cuenta `A → B` sin mezcla + detección `isAuthExpired` ante HTTP 401.
 * 4. Candados secuenciales en 30 Dinosaurios (`WON` obligatorio; tablas no desbloquea; sin estrellas),
 *    Dino Tácticas (`3 ⭐` con `livesLeft == 3`) y Academia «Desde Cero» (`3 ⭐` por módulo).
 */
class Aut94SyncAndProgressionUnlockTest {

    private fun bundle(
        playerId: String = "p-xiaomi",
        email: String = "alumno@ejemplo.com",
        updatedAt: Long = 1000L,
        dinoBest: Map<String, DinoTaskRecord> = emptyMap(),
        taskLastPlayedMs: Map<String, Long> = emptyMap(),
        dinosaurResults: Map<Int, DinosaurMatchOutcome> = emptyMap(),
        beginnerStars: Map<String, Int> = emptyMap(),
        playerMistakes: List<PlayerMistakeRecord> = emptyList(),
        academy: AcademyProgressState = AcademyProgressState()
    ): LocalProgressBundle = LocalProgressBundle(
        profile = PlayerProfileState(
            playerId = playerId,
            onboardingCompleted = true,
            email = email,
            fullName = "Alumno Prueba"
        ),
        preferences = AppPreferences(dinosaurResults = dinosaurResults),
        academy = academy,
        coach = CoachProgressState(),
        dino = DinoTacticsProgressState(
            playerId = playerId,
            bestByTask = dinoBest,
            taskLastPlayedMs = taskLastPlayedMs
        ),
        updatedAtEpochMs = updatedAt,
        beginnerStars = beginnerStars,
        playerMistakes = playerMistakes
    )

    @Test
    fun mergePreservesXiaomiProgressEvenWhenBlueStacksClockIsNewer() {
        val xiaomiRecord = DinoTaskRecord(
            taskId = "mate1_01",
            nickname = "Alumno",
            completedCount = 50,
            totalCount = 50,
            livesLeft = 3,
            elapsedMs = 42_000L,
            recordedAtEpochMs = 1_000L
        )
        val xiaomiRemote = CloudProgressSnapshot(
            playerId = "p-xiaomi",
            academy = AcademyProgressState(completedLessonIds = setOf("les_1", "les_2")),
            dinoRecords = CloudDinoRecordsSnapshot(
                bestByTask = mapOf("mate1_01" to xiaomiRecord),
                taskLastPlayedMs = mapOf("mate1_01" to 2_000L),
                dinosaurResults = mapOf(1 to DinosaurMatchOutcome.WON, 2 to DinosaurMatchOutcome.DRAWN),
                beginnerStars = mapOf("piece_rook" to 3),
                playerMistakes = listOf(
                    PlayerMistakeRecord(
                        id = "m1",
                        fen = "8/8/8/8/8/8/4K3/4k2R w - - 0 1",
                        solutionUci = "h1h8",
                        createdAtMs = 1_500L
                    )
                )
            ),
            updatedAtEpochMs = 2_000L
        )
        // BlueStacks recién instalado con reloj más nuevo pero progreso vacío
        val blueStacksLocal = bundle(updatedAt = 9_999_999L)

        val merged = CloudProgressMerger.mergeAll(blueStacksLocal, xiaomiRemote)

        assertTrue(merged.changedLocally)
        assertEquals(50, merged.bundle.dino.bestByTask["mate1_01"]?.completedCount)
        assertEquals(3, merged.bundle.dino.bestByTask["mate1_01"]?.livesLeft)
        assertEquals(2_000L, merged.bundle.dino.taskLastPlayedMs["mate1_01"])
        assertEquals(setOf("les_1", "les_2"), merged.bundle.academy.completedLessonIds)
        assertEquals(DinosaurMatchOutcome.WON, merged.bundle.preferences.dinosaurResults[1])
        assertEquals(DinosaurMatchOutcome.DRAWN, merged.bundle.preferences.dinosaurResults[2])
        assertEquals(3, merged.bundle.beginnerStars["piece_rook"])
        assertEquals(1, merged.bundle.playerMistakes.size)
    }

    @Test
    fun mergeMonotonicDinosaurResultsBeginnerStarsAndPlayerMistakes() {
        val localMistake = PlayerMistakeRecord(
            id = "loc-1",
            fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1",
            solutionUci = "e7e5",
            createdAtMs = 100L
        )
        val dupRemoteMistake = localMistake.copy(id = "rem-dup", createdAtMs = 200L)
        val newRemoteMistake = PlayerMistakeRecord(
            id = "rem-2",
            fen = "8/8/8/8/8/5K2/6Q1/7k w - - 0 1",
            solutionUci = "g2g1",
            createdAtMs = 300L
        )

        val mergedDinos = ProgressionUnlockPolicy.mergeDinosaurResults(
            local = mapOf(1 to DinosaurMatchOutcome.WON, 2 to DinosaurMatchOutcome.DRAWN),
            remote = mapOf(1 to DinosaurMatchOutcome.DRAWN, 2 to DinosaurMatchOutcome.WON, 3 to DinosaurMatchOutcome.DRAWN)
        )
        assertEquals(DinosaurMatchOutcome.WON, mergedDinos[1]) // WON nunca degrada a DRAWN
        assertEquals(DinosaurMatchOutcome.WON, mergedDinos[2]) // DRAWN sube a WON
        assertEquals(DinosaurMatchOutcome.DRAWN, mergedDinos[3])

        val mergedStars = ProgressionUnlockPolicy.mergeBeginnerStars(
            local = mapOf("piece_rook" to 2, "piece_bishop" to 3),
            remote = mapOf("piece_rook" to 3, "piece_bishop" to 1, "piece_queen" to 2)
        )
        assertEquals(mapOf("piece_rook" to 3, "piece_bishop" to 3, "piece_queen" to 2), mergedStars)

        val mergedMistakes = ProgressionUnlockPolicy.mergePlayerMistakes(
            local = listOf(localMistake),
            remote = listOf(dupRemoteMistake, newRemoteMistake)
        )
        assertEquals(2, mergedMistakes.size)
        assertEquals("rem-2", mergedMistakes.first().id)

        // Verifica que needsPushBack detecte taskLastPlayedMs, dinosaurResults y beginnerStars
        val localExtra = bundle(
            updatedAt = 1_000L,
            taskLastPlayedMs = mapOf("t1" to 5_000L),
            dinosaurResults = mapOf(1 to DinosaurMatchOutcome.WON),
            beginnerStars = mapOf("piece_rook" to 3)
        )
        val remoteEmpty = CloudProgressSnapshot(playerId = "p-xiaomi", updatedAtEpochMs = 2_000L)
        assertTrue(CloudProgressMerger.mergeAll(localExtra, remoteEmpty).needsPushBack)
    }

    @Test
    fun accountSwitchAndAuthExpiredFlagWorkProperly() = runBlocking {
        assertTrue(CloudAccountSwitchPolicy.isDifferentAccount("uno@gmail.com", "DOS@gmail.com"))
        val freshB = CloudAccountSwitchPolicy.createFreshAccountLocalBundle(
            newEmail = "dos@gmail.com",
            newFullName = "Usuario B",
            devicePreferences = AppPreferences(),
            nowMs = 500L,
            freshPlayerId = "p-b"
        )
        assertTrue(freshB.dino.bestByTask.isEmpty())
        assertTrue(freshB.academy.completedLessonIds.isEmpty())
        assertEquals("dos@gmail.com", freshB.profile.email)

        val unauthorizedTransport = object : CloudSyncTransport {
            override suspend fun pull(idToken: String): CloudPullResult = CloudPullResult.Unauthorized
            override suspend fun push(idToken: String, snapshot: CloudProgressSnapshot): CloudPushResult =
                CloudPushResult.Unauthorized
        }
        val manager = CloudProgressSyncManager(unauthorizedTransport)

        assertFalse(manager.syncNow("expired-token", { bundle() }, {}))
        assertTrue(manager.status.value.isAuthExpired)

        val managerPush = CloudProgressSyncManager(unauthorizedTransport)
        assertFalse(managerPush.pushBestEffort("expired-token", bundle()))
        assertTrue(managerPush.status.value.isAuthExpired)
    }

    @Test
    fun dinosaurUnlockRequiresWinNotDrawAndKeepsBackwardCompat() {
        val empty = emptyMap<Int, DinosaurMatchOutcome>()
        assertTrue(ProgressionUnlockPolicy.isDinosaurLevelUnlocked(1, empty))
        assertFalse(ProgressionUnlockPolicy.isDinosaurLevelUnlocked(2, empty))

        // Tablas en L1 NO desbloquea L2
        val onlyDraw = mapOf(1 to DinosaurMatchOutcome.DRAWN)
        assertFalse(ProgressionUnlockPolicy.isDinosaurLevelUnlocked(2, onlyDraw))

        // Victoria en L1 SÍ desbloquea L2, pero no L3
        val won1 = mapOf(1 to DinosaurMatchOutcome.WON)
        assertTrue(ProgressionUnlockPolicy.isDinosaurLevelUnlocked(2, won1))
        assertFalse(ProgressionUnlockPolicy.isDinosaurLevelUnlocked(3, won1))

        // Guarda retrocompatible: si en un save antiguo ya jugó L5, L1..L5 siguen abiertos
        val legacySave = mapOf(5 to DinosaurMatchOutcome.DRAWN)
        assertTrue(ProgressionUnlockPolicy.isDinosaurLevelUnlocked(5, legacySave))
        assertTrue(ProgressionUnlockPolicy.isDinosaurLevelUnlocked(4, legacySave))
        assertFalse(ProgressionUnlockPolicy.isDinosaurLevelUnlocked(6, legacySave))
    }

    @Test
    fun dinoTacticsUnlockRequiresThreeStarsWithThreeLives() {
        val tasks = listOf(
            DinoTaskIndexEntry("t1", "Tarea 1", "Mates", "Mates", "tactics/t1.pgn", 50),
            DinoTaskIndexEntry("t2", "Tarea 2", "Mates", "Mates", "tactics/t2.pgn", 50),
            DinoTaskIndexEntry("t3", "Tarea 3", "Mates", "Mates", "tactics/t3.pgn", 50)
        )

        // 100 % pero con 2 vidas = 2 ⭐ -> NO desbloquea t2
        val twoLives = mapOf(
            "t1" to DinoTaskRecord("t1", "A", completedCount = 50, totalCount = 50, livesLeft = 2, elapsedMs = 10_000L)
        )
        assertEquals(2, ProgressionUnlockPolicy.computeDinoTaskStarsStrict(twoLives["t1"], 50))
        assertTrue(ProgressionUnlockPolicy.isDinoTaskUnlocked(tasks, "t1", twoLives))
        assertFalse(ProgressionUnlockPolicy.isDinoTaskUnlocked(tasks, "t2", twoLives))

        // 100 % con 3 vidas = 3 ⭐ -> SÍ desbloquea t2 (t3 sigue bloqueada)
        val threeLives = mapOf(
            "t1" to DinoTaskRecord("t1", "A", completedCount = 50, totalCount = 50, livesLeft = 3, elapsedMs = 10_000L)
        )
        assertEquals(3, ProgressionUnlockPolicy.computeDinoTaskStarsStrict(threeLives["t1"], 50))
        assertTrue(ProgressionUnlockPolicy.isDinoTaskUnlocked(tasks, "t2", threeLives))
        assertFalse(ProgressionUnlockPolicy.isDinoTaskUnlocked(tasks, "t3", threeLives))

        // Guarda retrocompatible: si t3 ya tenía progreso previo, permanece abierta
        val legacy = mapOf(
            "t3" to DinoTaskRecord("t3", "A", completedCount = 1, totalCount = 50, livesLeft = 1, elapsedMs = 5_000L)
        )
        assertTrue(ProgressionUnlockPolicy.isDinoTaskUnlocked(tasks, "t3", legacy))
    }

    @Test
    fun beginnerLearnUnlockRequiresThreeStarsInPreviousLessonOfSameModule() {
        val mod1 = BeginnerLearnLessons.all.filter { it.module == BeginnerModuleId.PIECES }
        val mod2 = BeginnerLearnLessons.all.filter { it.module == BeginnerModuleId.FUNDAMENTALS }
        val first = mod1[0]
        val second = mod1[1]

        val pEmpty = BeginnerLearnProgressState()
        assertTrue(ProgressionUnlockPolicy.isBeginnerLessonUnlocked(mod1, first.id, pEmpty))
        assertFalse(ProgressionUnlockPolicy.isBeginnerLessonUnlocked(mod1, second.id, pEmpty))
        // Primera lección de cada módulo siempre abierta
        assertTrue(ProgressionUnlockPolicy.isBeginnerLessonUnlocked(mod2, mod2.first().id, pEmpty))

        val pTwoStars = BeginnerLearnProgressState(starsByLessonId = mapOf(first.id to 2))
        assertFalse(ProgressionUnlockPolicy.isBeginnerLessonUnlocked(mod1, second.id, pTwoStars))

        val pThreeStars = BeginnerLearnProgressState(starsByLessonId = mapOf(first.id to 3))
        assertTrue(ProgressionUnlockPolicy.isBeginnerLessonUnlocked(mod1, second.id, pThreeStars))
    }
}
