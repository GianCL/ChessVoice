package com.chessvoice.core.data

import com.chessvoice.core.engine.KOTLIN_ENGINE_ID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.pow
import kotlin.math.roundToInt

@Serializable
enum class MatchOutcome {
    WIN,
    DRAW,
    LOSS
}

@Serializable
data class CompletedMatchRecord(
    val id: String,
    val personalityId: String,
    val personalityName: String,
    val opponentEstimatedElo: Int,
    val outcome: MatchOutcome,
    val movesCount: Int,
    val physicalBoardMode: Boolean,
    val durationMs: Long,
    val estimatedPlayerEloAfter: Int,
    val finishedAtEpochMs: Long,
    val usedFallback: Boolean = false
)

/**
 * Estadísticas 100 % reales calculadas únicamente a partir de partidas y sesiones
 * ejecutadas por el usuario. Empieza vacío (sin datos ficticios).
 */
@Serializable
data class UserTrainingStats(
    val schemaVersion: Int = 1,
    val matches: List<CompletedMatchRecord> = emptyList(),
    val physicalBoardTrainingMs: Long = 0L,
    val blindfoldTrainingMs: Long = 0L,
    val voiceUtterancesTotal: Int = 0,
    val voiceUtterancesRecognized: Int = 0,
    val voiceChessErrors: Int = 0,
    val voiceRecognitionErrors: Int = 0
) {
    val totalGames: Int get() = matches.size
    val wins: Int get() = matches.count { it.outcome == MatchOutcome.WIN }
    val draws: Int get() = matches.count { it.outcome == MatchOutcome.DRAW }
    val losses: Int get() = matches.count { it.outcome == MatchOutcome.LOSS }

    val winRatePercent: Int?
        get() = if (totalGames == 0) null else ((wins * 100.0) / totalGames).roundToInt()

    val voiceAccuracyPercent: Int?
        get() = if (voiceUtterancesTotal == 0) null else ((voiceUtterancesRecognized * 100.0) / voiceUtterancesTotal).roundToInt()

    val currentEstimatedElo: Int?
        get() = matches.lastOrNull { !it.usedFallback }?.estimatedPlayerEloAfter

    val eloHistory: List<Int>
        get() = matches.filterNot { it.usedFallback }.map { it.estimatedPlayerEloAfter }

    val mostFacedPersonalityId: String?
        get() = matches.groupingBy { it.personalityId }.eachCount().maxByOrNull { it.value }?.key

    fun filteredSince(minEpochMs: Long?): UserTrainingStats {
        if (minEpochMs == null) return this
        return copy(matches = matches.filter { it.finishedAtEpochMs >= minEpochMs })
    }

    companion object {
        fun ratingAfterGame(
            currentElo: Int, opponentElo: Int, outcome: MatchOutcome, sources: Collection<String>
        ): Int = if (KOTLIN_ENGINE_ID in sources) currentElo
            else computeNextEstimatedElo(currentElo, opponentElo, outcome)

        fun computeNextEstimatedElo(currentElo: Int, opponentElo: Int, outcome: MatchOutcome): Int {
            val expected = 1.0 / (1.0 + 10.0.pow((opponentElo - currentElo) / 400.0))
            val score = when (outcome) {
                MatchOutcome.WIN -> 1.0
                MatchOutcome.DRAW -> 0.5
                MatchOutcome.LOSS -> 0.0
            }
            val kFactor = 32.0
            return (currentElo + kFactor * (score - expected)).roundToInt().coerceIn(400, 3000)
        }
    }
}

class FileUserTrainingStatsStore(
    private val file: File
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun load(): UserTrainingStats {
        if (!file.exists() || !file.isFile) return UserTrainingStats()
        return runCatching {
            json.decodeFromString<UserTrainingStats>(file.readText(Charsets.UTF_8))
        }.getOrElse { UserTrainingStats() }
    }

    @Synchronized
    fun save(stats: UserTrainingStats) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(stats), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
