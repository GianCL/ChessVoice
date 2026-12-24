package com.chessvoice.core.data

import com.chessvoice.core.engine.GamePhase
import com.chessvoice.core.engine.MoveClassification
import com.chessvoice.core.engine.MoveReviewEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Memoria persistente y retrocompatible del **Profesor de ajedrez** (AUT-CHESSVOICE-18).
 * Almacena estadísticas reales de precisión por fase, conteo de errores por categoría y motivos
 * detectados en partidas revisadas con `GameReviewAnalyzer`.
 */
@Serializable
data class CoachProgressState(
    val schemaVersion: Int = 1,
    val totalReviewedGames: Int = 0,
    val totalUserMovesReviewed: Int = 0,
    val accuracySum: Double = 0.0,
    val openingAccuracySum: Double = 0.0,
    val openingMovesCount: Int = 0,
    val middlegameAccuracySum: Double = 0.0,
    val middlegameMovesCount: Int = 0,
    val endgameAccuracySum: Double = 0.0,
    val endgameMovesCount: Int = 0,
    val inaccuracyCount: Int = 0,
    val mistakeCount: Int = 0,
    val blunderCount: Int = 0,
    val missCount: Int = 0,
    val brilliantCount: Int = 0,
    val greatCount: Int = 0,
    val bestCount: Int = 0,
    val motifCounts: Map<String, Int> = emptyMap(),
    val reviewedGameIds: List<String> = emptyList(),
    val recentGameAccuracies: List<Double> = emptyList(),
    val lastReviewedAtEpochMs: Long = 0L
) {
    val overallAccuracy: Double?
        get() = if (totalUserMovesReviewed == 0) null else (accuracySum / totalUserMovesReviewed).coerceIn(0.0, 100.0)

    val openingAccuracy: Double?
        get() = if (openingMovesCount == 0) null else (openingAccuracySum / openingMovesCount).coerceIn(0.0, 100.0)

    val middlegameAccuracy: Double?
        get() = if (middlegameMovesCount == 0) null else (middlegameAccuracySum / middlegameMovesCount).coerceIn(0.0, 100.0)

    val endgameAccuracy: Double?
        get() = if (endgameMovesCount == 0) null else (endgameAccuracySum / endgameMovesCount).coerceIn(0.0, 100.0)

    val topWeaknessMotifName: String?
        get() = motifCounts.maxByOrNull { it.value }?.key

    val totalErrorsCount: Int
        get() = inaccuracyCount + mistakeCount + blunderCount + missCount

    val recentTrendDelta: Double?
        get() {
            if (recentGameAccuracies.size < 4) return null
            val half = recentGameAccuracies.size / 2
            val olderAvg = recentGameAccuracies.take(half).average()
            val newerAvg = recentGameAccuracies.drop(recentGameAccuracies.size - half).average()
            return newerAvg - olderAvg
        }

    /**
     * Registra de forma idempotente las jugadas del usuario de una partida revisada.
     * Si `gameId` ya fue contabilizado antes, conserva las métricas sin duplicarlas.
     */
    fun recordReviewedGame(
        gameId: String,
        userEntries: List<MoveReviewEntry>,
        phaseByPly: Map<Int, GamePhase>,
        motifByPly: Map<Int, String>,
        timestampMs: Long = System.currentTimeMillis()
    ): CoachProgressState {
        if (gameId in reviewedGameIds) return this
        val nonBook = userEntries.filter { it.classification != MoveClassification.BOOK }
        if (nonBook.isEmpty()) return this

        var accSum = accuracySum
        var opSum = openingAccuracySum
        var opCnt = openingMovesCount
        var midSum = middlegameAccuracySum
        var midCnt = middlegameMovesCount
        var endSum = endgameAccuracySum
        var endCnt = endgameMovesCount
        var inacc = inaccuracyCount
        var mist = mistakeCount
        var blund = blunderCount
        var miss = missCount
        var brill = brilliantCount
        var great = greatCount
        var best = bestCount
        val motifs = motifCounts.toMutableMap()

        for (entry in nonBook) {
            accSum += entry.accuracyPercent
            when (phaseByPly[entry.ply] ?: GamePhase.MIDDLEGAME) {
                GamePhase.OPENING -> {
                    opSum += entry.accuracyPercent
                    opCnt++
                }
                GamePhase.MIDDLEGAME -> {
                    midSum += entry.accuracyPercent
                    midCnt++
                }
                GamePhase.ENDGAME -> {
                    endSum += entry.accuracyPercent
                    endCnt++
                }
            }
            when (entry.classification) {
                MoveClassification.INACCURACY -> inacc++
                MoveClassification.MISTAKE -> mist++
                MoveClassification.BLUNDER -> blund++
                MoveClassification.MISS -> miss++
                MoveClassification.BRILLIANT -> brill++
                MoveClassification.GREAT -> great++
                MoveClassification.BEST -> best++
                else -> {}
            }
            motifByPly[entry.ply]?.let { motifName ->
                motifs[motifName] = (motifs[motifName] ?: 0) + 1
            }
        }

        val gameAcc = nonBook.map { it.accuracyPercent }.average().coerceIn(0.0, 100.0)
        val updatedIds = (reviewedGameIds + gameId).takeLast(200)
        val updatedRecent = (recentGameAccuracies + gameAcc).takeLast(20)

        return copy(
            totalReviewedGames = totalReviewedGames + 1,
            totalUserMovesReviewed = totalUserMovesReviewed + nonBook.size,
            accuracySum = accSum,
            openingAccuracySum = opSum,
            openingMovesCount = opCnt,
            middlegameAccuracySum = midSum,
            middlegameMovesCount = midCnt,
            endgameAccuracySum = endSum,
            endgameMovesCount = endCnt,
            inaccuracyCount = inacc,
            mistakeCount = mist,
            blunderCount = blund,
            missCount = miss,
            brilliantCount = brill,
            greatCount = great,
            bestCount = best,
            motifCounts = motifs,
            reviewedGameIds = updatedIds,
            recentGameAccuracies = updatedRecent,
            lastReviewedAtEpochMs = timestampMs
        )
    }
}

/**
 * Almacén local en JSON con escritura atómica (`.tmp -> renameTo`) y tolerancia a claves futuras.
 */
class FileCoachProgressStore(
    private val file: File
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun load(): CoachProgressState {
        if (!file.exists() || !file.isFile) return CoachProgressState()
        return runCatching {
            json.decodeFromString<CoachProgressState>(file.readText(Charsets.UTF_8))
        }.getOrElse { CoachProgressState() }
    }

    @Synchronized
    fun save(state: CoachProgressState) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(state), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
