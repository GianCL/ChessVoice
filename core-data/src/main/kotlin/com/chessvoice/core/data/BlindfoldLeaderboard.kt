package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Políticas de visibilidad de tablero en modo A ciegas (`AUT-21-BLINDFOLD-MODE`).
 */
enum class BlindfoldVisibilityMode(val labelEs: String) {
    HIDDEN("Oculto"),
    PEEK_LIMITED("Cupo breve"),
    EVERY_N_MOVES("Cada N (práctica)")
}

enum class BlindfoldOutcome(val labelEs: String, val rankPriority: Int) {
    WIN("Victoria", 4),
    DRAW("Tablas", 3),
    LOSS("Derrota", 2),
    RESIGNED("Abandono", 1),
    MAX_ILLEGALS("Límite ilegales", 0),
    ONGOING("En curso", -1)
}

@Serializable
data class BlindfoldIllegalEvent(
    val ply: Int,
    val moveNumber: Int,
    val reasonLabel: String
)

/**
 * Registro persistido en el ranking local separado de partidas A ciegas.
 */
@Serializable
data class BlindfoldRecord(
    val timeControlLabel: String,
    val outcomeName: String,
    val movesPlayed: Int,
    val illegalMovesCount: Int,
    val maxIllegalMoves: Int,
    val assistedRun: Boolean,
    val visibilityModeName: String,
    val peeksUsed: Int = 0,
    val recordedAtEpochMs: Long = System.currentTimeMillis(),
    val firstIllegalPly: Int? = null
) {
    val outcome: BlindfoldOutcome
        get() = BlindfoldOutcome.entries.firstOrNull { it.name == outcomeName } ?: BlindfoldOutcome.ONGOING

    val displayTagEs: String
        get() = if (assistedRun) "Asistida" else "Puntuada"

    val isCleanRun: Boolean
        get() = !assistedRun &&
            illegalMovesCount == 0 &&
            outcome != BlindfoldOutcome.MAX_ILLEGALS &&
            outcome != BlindfoldOutcome.ONGOING
}

/**
 * Estado puro e inmutable de una partida A ciegas con control de ilegales y vistas.
 */
data class BlindfoldSessionState(
    val timeControlLabel: String = DEFAULT_TIME_CONTROL,
    val maxIllegalMoves: Int = DEFAULT_MAX_ILLEGALS,
    val illegalMovesCount: Int = 0,
    val illegalMoveHistory: List<String> = emptyList(),
    val illegalMoveEvents: List<BlindfoldIllegalEvent> = emptyList(),
    val visibilityMode: BlindfoldVisibilityMode = BlindfoldVisibilityMode.HIDDEN,
    val maxPeeks: Int = DEFAULT_MAX_PEEKS,
    val peeksUsed: Int = 0,
    val everyNMovesInterval: Int = DEFAULT_EVERY_N_MOVES,
    val assistedRun: Boolean = false,
    val movesPlayed: Int = 0,
    val outcome: BlindfoldOutcome = BlindfoldOutcome.ONGOING,
    val boardCurrentlyVisible: Boolean = false,
    val savedToLeaderboard: Boolean = false
) {
    val finished: Boolean get() = outcome != BlindfoldOutcome.ONGOING
    val peeksRemaining: Int get() = (maxPeeks - peeksUsed).coerceAtLeast(0)
    val firstIllegalEvent: BlindfoldIllegalEvent? get() = illegalMoveEvents.firstOrNull()
    val isCleanCompletedRun: Boolean
        get() = finished &&
            !assistedRun &&
            illegalMovesCount == 0 &&
            outcome != BlindfoldOutcome.MAX_ILLEGALS

    fun canPeekNow(): Boolean = when (visibilityMode) {
        BlindfoldVisibilityMode.HIDDEN -> false
        BlindfoldVisibilityMode.PEEK_LIMITED -> peeksUsed < maxPeeks
        BlindfoldVisibilityMode.EVERY_N_MOVES -> true
    }

    fun selectTimeControl(label: String): BlindfoldSessionState =
        copy(timeControlLabel = if (label in RECOMMENDED_TIME_CONTROLS) label else DEFAULT_TIME_CONTROL)

    fun selectMaxIllegalMoves(max: Int): BlindfoldSessionState =
        copy(maxIllegalMoves = if (max == 3 || max == 5) max else DEFAULT_MAX_ILLEGALS)

    fun selectVisibilityMode(mode: BlindfoldVisibilityMode): BlindfoldSessionState =
        copy(
            visibilityMode = mode,
            boardCurrentlyVisible = false,
            assistedRun = assistedRun || mode == BlindfoldVisibilityMode.EVERY_N_MOVES
        )

    fun onLegalMoveConfirmed(totalMoves: Int = movesPlayed + 1): BlindfoldSessionState {
        if (finished) return this
        val nextMoves = totalMoves.coerceAtLeast(movesPlayed)
        val hideAgain = visibilityMode != BlindfoldVisibilityMode.EVERY_N_MOVES ||
            (everyNMovesInterval > 0 && nextMoves % everyNMovesInterval != 0)
        return copy(
            movesPlayed = nextMoves,
            boardCurrentlyVisible = if (hideAgain) false else boardCurrentlyVisible
        )
    }

    fun onIllegalMove(reasonLabel: String, plyAtOccurrence: Int = movesPlayed): BlindfoldSessionState {
        if (finished) return this
        val nextCount = illegalMovesCount + 1
        val label = reasonLabel.ifBlank { "Ilegal #$nextCount" }
        val safePly = plyAtOccurrence.coerceAtLeast(0)
        val moveNum = (safePly / 2) + 1
        val nextHistory = illegalMoveHistory + label
        val nextEvents = illegalMoveEvents + BlindfoldIllegalEvent(
            ply = safePly,
            moveNumber = moveNum,
            reasonLabel = label
        )
        val hitLimit = nextCount >= maxIllegalMoves
        return copy(
            illegalMovesCount = nextCount,
            illegalMoveHistory = nextHistory,
            illegalMoveEvents = nextEvents,
            outcome = if (hitLimit) BlindfoldOutcome.MAX_ILLEGALS else outcome
        )
    }

    fun requestPeek(isScoredRun: Boolean = true): BlindfoldSessionState {
        if (boardCurrentlyVisible) {
            return copy(boardCurrentlyVisible = false)
        }
        if (!canPeekNow()) return this
        return when (visibilityMode) {
            BlindfoldVisibilityMode.HIDDEN -> this
            BlindfoldVisibilityMode.PEEK_LIMITED -> copy(
                peeksUsed = peeksUsed + 1,
                boardCurrentlyVisible = true,
                assistedRun = assistedRun || isScoredRun
            )
            BlindfoldVisibilityMode.EVERY_N_MOVES -> copy(
                boardCurrentlyVisible = true,
                assistedRun = assistedRun || isScoredRun
            )
        }
    }

    fun hideBoard(): BlindfoldSessionState = copy(boardCurrentlyVisible = false)

    fun finish(finalOutcome: BlindfoldOutcome): BlindfoldSessionState =
        if (finished) this else copy(outcome = finalOutcome, boardCurrentlyVisible = false)

    fun markSaved(): BlindfoldSessionState = copy(savedToLeaderboard = true)

    fun toRecord(timestampMs: Long = System.currentTimeMillis()): BlindfoldRecord =
        BlindfoldRecord(
            timeControlLabel = timeControlLabel,
            outcomeName = outcome.name,
            movesPlayed = movesPlayed,
            illegalMovesCount = illegalMovesCount,
            maxIllegalMoves = maxIllegalMoves,
            assistedRun = assistedRun || visibilityMode == BlindfoldVisibilityMode.EVERY_N_MOVES,
            visibilityModeName = visibilityMode.name,
            peeksUsed = peeksUsed,
            recordedAtEpochMs = timestampMs,
            firstIllegalPly = illegalMoveEvents.firstOrNull()?.ply
        )

    fun reset(): BlindfoldSessionState = BlindfoldSessionState(
        timeControlLabel = timeControlLabel,
        maxIllegalMoves = maxIllegalMoves,
        visibilityMode = visibilityMode,
        maxPeeks = maxPeeks,
        everyNMovesInterval = everyNMovesInterval,
        assistedRun = visibilityMode == BlindfoldVisibilityMode.EVERY_N_MOVES
    )

    companion object {
        const val DEFAULT_TIME_CONTROL = "10+0"
        const val DEFAULT_MAX_ILLEGALS = 2
        const val DEFAULT_MAX_PEEKS = 2
        const val DEFAULT_EVERY_N_MOVES = 5
        val RECOMMENDED_TIME_CONTROLS: List<String> = listOf("1+0", "2+1", "5+3", "10+0", "15+10")
    }
}

/**
 * Política explícita de derrota por jugadas ilegales en modo *A ciegas* (`AUT-83`):
 * - 1.ª ilegal: aviso (`Ilegales: 1/2`).
 * - 2.ª ilegal: derrota (`2/2 — Pierdes por 2 jugadas ilegales`).
 */
data class BlindfoldIllegalResolution(
    val illegalCount: Int,
    val maxIllegals: Int,
    val isDefeat: Boolean,
    val messageEs: String
)

object BlindfoldIllegalLossPolicy {
    const val MAX_ILLEGALS: Int = 2

    fun evaluate(currentIllegals: Int, maxIllegals: Int = MAX_ILLEGALS): BlindfoldIllegalResolution {
        val safeMax = maxIllegals.coerceAtLeast(1)
        val next = (currentIllegals + 1).coerceAtLeast(1)
        val defeat = next >= safeMax
        val msg = if (defeat) {
            "$next/$safeMax — Pierdes por $safeMax jugadas ilegales"
        } else {
            "Ilegales: $next/$safeMax"
        }
        return BlindfoldIllegalResolution(
            illegalCount = next,
            maxIllegals = safeMax,
            isDefeat = defeat,
            messageEs = msg
        )
    }
}

/**
 * Comparador y ranking local separado para partidas A ciegas.
 */
@Serializable
data class BlindfoldLeaderboard(
    val entries: List<BlindfoldRecord> = emptyList()
) {
    fun addRecord(record: BlindfoldRecord, maxStored: Int = 100): BlindfoldLeaderboard {
        val next = (entries + record)
            .sortedWith(COMPARATOR)
            .take(maxStored.coerceAtLeast(1))
        return BlindfoldLeaderboard(next)
    }

    /**
     * Lista de los mejores por control de tiempo.
     * Por defecto **excluye `assistedRun == true`** del Top principal.
     */
    fun topEntries(
        timeControlLabel: String? = null,
        includeAssisted: Boolean = false,
        limit: Int = 10
    ): List<BlindfoldRecord> = entries
        .asSequence()
        .filter { timeControlLabel == null || it.timeControlLabel == timeControlLabel }
        .filter { includeAssisted || !it.assistedRun }
        .sortedWith(COMPARATOR)
        .take(limit.coerceAtLeast(1))
        .toList()

    /**
     * Racha actual de partidas limpias consecutivas (`0` ilegales, `assistedRun = false`)
     * ordenadas por fecha más reciente.
     */
    fun currentCleanStreak(timeControlLabel: String? = null): Int {
        val chronological = entries
            .asSequence()
            .filter { timeControlLabel == null || it.timeControlLabel == timeControlLabel }
            .filter { !it.assistedRun && it.outcome != BlindfoldOutcome.ONGOING }
            .sortedByDescending { it.recordedAtEpochMs }
            .toList()
        var streak = 0
        for (r in chronological) {
            if (r.isCleanRun) streak++ else break
        }
        return streak
    }

    fun bestCleanStreak(timeControlLabel: String? = null): Int {
        val chronological = entries
            .asSequence()
            .filter { timeControlLabel == null || it.timeControlLabel == timeControlLabel }
            .filter { !it.assistedRun && it.outcome != BlindfoldOutcome.ONGOING }
            .sortedBy { it.recordedAtEpochMs }
            .toList()
        var cur = 0
        var best = 0
        for (r in chronological) {
            if (r.isCleanRun) {
                cur++
                if (cur > best) best = cur
            } else {
                cur = 0
            }
        }
        return best
    }

    fun cleanBadgeLabel(timeControlLabel: String? = null): String? {
        val streak = currentCleanStreak(timeControlLabel)
        return when {
            streak >= 5 -> "Maestro limpio ($streak)"
            streak >= 3 -> "Mente limpia ($streak)"
            streak >= 1 -> "Racha limpia ($streak)"
            else -> null
        }
    }

    companion object {
        val COMPARATOR: Comparator<BlindfoldRecord> = Comparator { a, b ->
            val byOutcome = b.outcome.rankPriority.compareTo(a.outcome.rankPriority)
            if (byOutcome != 0) return@Comparator byOutcome
            val byIllegals = a.illegalMovesCount.compareTo(b.illegalMovesCount)
            if (byIllegals != 0) return@Comparator byIllegals
            val byMoves = b.movesPlayed.compareTo(a.movesPlayed)
            if (byMoves != 0) return@Comparator byMoves
            a.recordedAtEpochMs.compareTo(b.recordedAtEpochMs)
        }
    }
}

class FileBlindfoldLeaderboardStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): BlindfoldLeaderboard = runCatching {
        if (!file.exists() || !file.isFile) return BlindfoldLeaderboard()
        json.decodeFromString<BlindfoldLeaderboard>(file.readText(Charsets.UTF_8))
    }.getOrDefault(BlindfoldLeaderboard())

    fun save(board: BlindfoldLeaderboard) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(board), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(json.encodeToString(board), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
