package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class DinoLeaderboardEntry(
    val rank: Int,
    val nickname: String,
    val completedCount: Int,
    val totalCount: Int,
    val livesLeft: Int,
    val elapsedMs: Long,
    val updatedAtEpochMs: Long = 0L,
    val playerId: String = "",
    val countryCode: String = "",
    val city: String = "",
    val displayName: String = "",
    val category: String = "",
    val academy: String = ""
) {
    val publicLabel: String
        get() = displayName.ifBlank { nickname }
}

@Serializable
data class DinoScoreSubmitResult(
    val ok: Boolean = false,
    val updated: Boolean = false,
    val rankGlobal: Int? = null,
    val rankCountry: Int? = null,
    val rankCity: Int? = null,
    val inAnyTop100: Boolean = false
)

@Serializable
data class DinoTrophySummary(
    val goldTrophies: Int = 0,
    val silverMedals: Int = 0,
    val bronzeMedals: Int = 0,
    val perfectRuns: Int = 0
) {
    val totalPodiums: Int get() = goldTrophies + silverMedals + bronzeMedals
}

/**
 * Estado persistente y retrocompatible de **Dino Tácticas** (`dino_tactics_progress_v1.json`).
 * Identidad 100 % anónima (sin datos personales ni GPS).
 */
@Serializable
data class DinoTacticsProgressState(
    val schemaVersion: Int = 2,
    val playerId: String = "",
    val nickname: String = "Jugador",
    val countryCode: String = "PE",
    val city: String = "Lima",
    val bestByTask: Map<String, DinoTaskRecord> = emptyMap(),
    val pendingUploads: List<DinoTaskRecord> = emptyList(),
    val leaderboardCache: Map<String, List<DinoLeaderboardEntry>> = emptyMap(),
    val lastSubmitResultByTask: Map<String, DinoScoreSubmitResult> = emptyMap(),
    val lastLeaderboardScopeName: String = DinoRankingScope.GLOBAL.name
) {
    fun resolvedLeaderboardScope(): DinoRankingScope =
        DinoRankingScope.entries.firstOrNull { it.name.equals(lastLeaderboardScopeName, ignoreCase = true) }
            ?: DinoRankingScope.GLOBAL

    fun withLeaderboardScope(scope: DinoRankingScope): DinoTacticsProgressState =
        copy(lastLeaderboardScopeName = scope.name)
    fun ensurePlayerId(): DinoTacticsProgressState =
        if (playerId.length >= 8) this else copy(playerId = UUID.randomUUID().toString())

    /**
     * Vitrina real de premios calculada únicamente a partir de resultados verificados (AUT-CHESSVOICE-24).
     * Cuenta el mejor puesto alcanzado en Mundial / País / Ciudad por tarea (`1.º = 🏆`, `2.º = 🥈`, `3.º = 🥉`).
     */
    fun computeTrophySummary(): DinoTrophySummary {
        var gold = 0
        var silver = 0
        var bronze = 0
        for (res in lastSubmitResultByTask.values) {
            val bestRank = listOfNotNull(res.rankGlobal, res.rankCountry, res.rankCity).minOrNull()
            when (bestRank) {
                1 -> gold++
                2 -> silver++
                3 -> bronze++
            }
        }
        val perfect = bestByTask.values.count { it.isPerfectRun }
        return DinoTrophySummary(
            goldTrophies = gold,
            silverMedals = silver,
            bronzeMedals = bronze,
            perfectRuns = perfect
        )
    }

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

    fun markUploaded(
        taskId: String,
        recordedAtEpochMs: Long,
        result: DinoScoreSubmitResult? = null
    ): DinoTacticsProgressState =
        copy(
            pendingUploads = pendingUploads.filterNot {
                it.taskId == taskId && it.recordedAtEpochMs <= recordedAtEpochMs
            },
            lastSubmitResultByTask = if (result != null) {
                lastSubmitResultByTask + (taskId to result)
            } else lastSubmitResultByTask
        )

    fun cacheKey(taskId: String, scope: DinoRankingScope): String = "${taskId}:${scope.apiKey}"

    fun cachedEntriesFor(taskId: String, scope: DinoRankingScope): List<DinoLeaderboardEntry> =
        leaderboardCache[cacheKey(taskId, scope)]
            ?: if (scope == DinoRankingScope.GLOBAL) leaderboardCache[taskId].orEmpty() else emptyList()

    fun updateLeaderboardCache(
        taskId: String,
        scope: DinoRankingScope,
        entries: List<DinoLeaderboardEntry>
    ): DinoTacticsProgressState =
        copy(
            leaderboardCache = leaderboardCache + (cacheKey(taskId, scope) to entries.take(DinoRankingComparator.MAX_TOP_RANK))
        )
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
        if (!file.exists() || !file.isFile) return DinoTacticsProgressState().ensurePlayerId()
        return runCatching {
            json.decodeFromString<DinoTacticsProgressState>(file.readText(Charsets.UTF_8)).ensurePlayerId()
        }.getOrElse { DinoTacticsProgressState().ensurePlayerId() }
    }

    @Synchronized
    fun save(state: DinoTacticsProgressState) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(state.ensurePlayerId()), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
