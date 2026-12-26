package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.Normalizer
import java.util.UUID

/**
 * Validaciones de ranking, exclusión de nombres genéricos/invitados y banderas ISO-2 (`AUT-49`).
 */
object DinoLeaderboardGuards {
    private val genericNames: Set<String> = setOf(
        "jugador",
        "invitado",
        "guest",
        "anonimo",
        "anonymous",
        "player",
        "usuario",
        "user",
        "sin nombre",
        "n/a",
        "-",
        "—"
    )

    private fun normalizeForCheck(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun isValidRankedName(raw: String?): Boolean {
        if (raw == null) return false
        val normalized = normalizeForCheck(raw)
        if (normalized.length < 2) return false
        return normalized !in genericNames
    }

    fun canPersistAndRank(fullName: String?, offlineOnly: Boolean): Boolean =
        !offlineOnly && isValidRankedName(fullName)

    fun isRankedEntryVisible(entry: DinoLeaderboardEntry): Boolean =
        isValidRankedName(entry.publicLabel)

    fun filterAndReindexEntries(entries: List<DinoLeaderboardEntry>): List<DinoLeaderboardEntry> =
        entries
            .filter(::isRankedEntryVisible)
            .mapIndexed { idx, entry -> entry.copy(rank = idx + 1) }

    fun countryFlagEmoji(countryCode: String?): String {
        val cc = countryCode?.trim()?.uppercase().orEmpty()
        if (cc.length != 2 || cc.any { it !in 'A'..'Z' }) return ""
        val first = Character.toChars(0x1F1E6 + (cc[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (cc[1] - 'A'))
        return String(first) + String(second)
    }

    fun formatCountryBadge(countryCode: String?): String {
        val cc = countryCode?.trim()?.uppercase().orEmpty()
        if (cc.length != 2 || cc.any { it !in 'A'..'Z' }) return ""
        val flag = countryFlagEmoji(cc)
        return if (flag.isNotEmpty()) "$flag $cc" else cc
    }
}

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
    val givenNames: String = "",
    val paternalSurname: String = "",
    val maternalSurname: String = "",
    val fideId: String = "",
    val fideTitle: String = "",
    val category: String = "",
    val academy: String = ""
) {
    val publicLabel: String
        get() = displayName.ifBlank { nickname }

    val validFideTitle: String
        get() = PlayerProfileState.sanitizeFideTitle(fideTitle, fideId.ifBlank { "12345" })

    /**
     * AUT-50-FULL-IDENTITY: identidad completa en ranking (nombres + paterno + materno),
     * con fallback seguro a `displayName` / `nickname` para registros heredados.
     */
    val rankingLabel: String
        get() = PlayerProfileState.formatFullIdentityDisplay(
            givenNames = givenNames,
            paternalSurname = paternalSurname,
            maternalSurname = maternalSurname,
            fallbackDisplayName = publicLabel
        )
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
    val lastLeaderboardScopeName: String = DinoRankingScope.GLOBAL.name,
    val lastTaskId: String = "",
    val lastTaskTimestampMs: Long = 0L,
    val taskUsageCounts: Map<String, Int> = emptyMap(),
    val taskLastPlayedMs: Map<String, Long> = emptyMap()
) {
    fun recordTaskOpened(taskId: String, nowMs: Long = System.currentTimeMillis()): DinoTacticsProgressState {
        if (taskId.isBlank()) return this
        val prevCount = (taskUsageCounts[taskId] ?: 0).coerceAtLeast(0)
        return copy(
            lastTaskId = taskId,
            lastTaskTimestampMs = nowMs,
            taskUsageCounts = taskUsageCounts + (taskId to (prevCount + 1)),
            taskLastPlayedMs = taskLastPlayedMs + (taskId to nowMs)
        )
    }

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

    fun cachedEntriesFor(taskId: String, scope: DinoRankingScope): List<DinoLeaderboardEntry> {
        val raw = leaderboardCache[cacheKey(taskId, scope)]
            ?: if (scope == DinoRankingScope.GLOBAL) leaderboardCache[taskId].orEmpty() else emptyList()
        return DinoLeaderboardGuards.filterAndReindexEntries(raw)
    }

    fun updateLeaderboardCache(
        taskId: String,
        scope: DinoRankingScope,
        entries: List<DinoLeaderboardEntry>
    ): DinoTacticsProgressState =
        copy(
            leaderboardCache = leaderboardCache + (
                cacheKey(taskId, scope) to DinoLeaderboardGuards
                    .filterAndReindexEntries(entries)
                    .take(DinoRankingComparator.MAX_TOP_RANK)
                )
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

/**
 * Helpers puros de continuidad y ordenamiento inteligente en Dino Tácticas (`AUT-71`).
 */
object DinoTaskNavigationPolicy {

    /** Devuelve el siguiente tema disponible en la secuencia (envuelve al primero si es el último). */
    fun resolveNextTask(
        tasks: List<DinoTaskIndexEntry>,
        currentTaskId: String
    ): DinoTaskIndexEntry? {
        if (tasks.size <= 1) return null
        val idx = tasks.indexOfFirst { it.id == currentTaskId }
        if (idx < 0) return tasks.firstOrNull()
        return if (idx + 1 < tasks.size) tasks[idx + 1] else tasks.first()
    }

    /** Ordena temas de lo más jugado a lo menos jugado (desempate por recencia y orden original). */
    fun sortTasksBySmartUsage(
        tasks: List<DinoTaskIndexEntry>,
        progress: DinoTacticsProgressState
    ): List<DinoTaskIndexEntry> = SmartUsageOrder.sortByUsage(
        items = tasks,
        keySelector = { it.id },
        usageCounts = progress.taskUsageCounts,
        lastUsedMs = progress.taskLastPlayedMs
    )
}
