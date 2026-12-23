package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class DinoLeaderboardEntry(
    val rank: Int,
    val nickname: String,
    val completedCount: Int,
    val totalCount: Int,
    val livesLeft: Int,
    val elapsedMs: Long,
    val updatedAtEpochMs: Long = 0L
)

/**
 * Estado persistente y retrocompatible de **Dino Tácticas** (`dino_tactics_progress_v1.json`).
 */
@Serializable
data class DinoTacticsProgressState(
    val schemaVersion: Int = 1,
    val nickname: String = "Jugador",
    val bestByTask: Map<String, DinoTaskRecord> = emptyMap(),
    val pendingUploads: List<DinoTaskRecord> = emptyList(),
    val leaderboardCache: Map<String, List<DinoLeaderboardEntry>> = emptyMap()
) {
    fun recordCompetitiveAttempt(attempt: DinoTaskRecord): DinoTacticsProgressState {
        val currentBest = bestByTask[attempt.taskId]
        val improved = DinoRankingComparator.isBetter(attempt, currentBest)
        val nextBest = if (improved) bestByTask + (attempt.taskId to attempt) else bestByTask
        val nextPending = if (improved) {
            (pendingUploads.filterNot { it.taskId == attempt.taskId } + attempt).takeLast(200)
        } else {
            pendingUploads
        }
        return copy(bestByTask = nextBest, pendingUploads = nextPending)
    }

    fun markUploaded(taskId: String, recordedAtEpochMs: Long): DinoTacticsProgressState =
        copy(
            pendingUploads = pendingUploads.filterNot {
                it.taskId == taskId && it.recordedAtEpochMs <= recordedAtEpochMs
            }
        )

    fun updateLeaderboardCache(taskId: String, entries: List<DinoLeaderboardEntry>): DinoTacticsProgressState =
        copy(leaderboardCache = leaderboardCache + (taskId to entries.take(50)))
}

class FileDinoTacticsStore(
    private val file: File
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun load(): DinoTacticsProgressState {
        if (!file.exists() || !file.isFile) return DinoTacticsProgressState()
        return runCatching {
            json.decodeFromString<DinoTacticsProgressState>(file.readText(Charsets.UTF_8))
        }.getOrElse { DinoTacticsProgressState() }
    }

    @Synchronized
    fun save(state: DinoTacticsProgressState) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(state), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
