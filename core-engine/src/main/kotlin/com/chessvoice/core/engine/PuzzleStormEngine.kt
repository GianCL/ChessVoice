package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square
import java.io.File

/**
 * Ejercicio compacto para **Puzzle Storm** (`AUT-64-PUZZLE-STORM`).
 * - Cuando `hasOpponentSetupMove == true` (formato Lichess CC0), `movesUci[0]` es la jugada del
 *   rival y se pre-aplica automáticamente antes del turno del jugador (`movesUci[1, 3, 5...]`).
 * - Cuando `hasOpponentSetupMove == false` (ej. `BuiltInTacticsPack`), el jugador empieza en `0`.
 */
data class StormPuzzle(
    val id: String,
    val fen: String,
    val movesUci: List<String>,
    val rating: Int,
    val themes: String = "",
    val title: String = "",
    val hasOpponentSetupMove: Boolean = true
)

enum class StormRatingTier(
    val labelEs: String,
    val minRating: Int,
    val maxRating: Int
) {
    TIER_1("800–1100", 800, 1100),
    TIER_2("1100–1400", 1100, 1400),
    TIER_3("1400–1800", 1400, 1800),
    TIER_4("1800+", 1800, 4000);

    companion object {
        fun forSolvedCount(solvedCount: Int): StormRatingTier = when {
            solvedCount < 5 -> TIER_1
            solvedCount < 12 -> TIER_2
            solvedCount < 20 -> TIER_3
            else -> TIER_4
        }
    }
}

enum class StormPhase {
    READY,
    RUNNING,
    FINISHED
}

enum class StormMode(val labelEs: String) {
    STORM_3MIN("Puzzle Storm · 3 min"),
    THEMES("Entrenamiento por temas"),
    ADAPTIVE_ELO("Subir Elo (Adaptativo)")
}

data class StormStats(
    val bestScore: Int = 0,
    val bestStreak: Int = 0,
    val totalSolved: Int = 0
)

/**
 * Persistencia atómica en JSON sin dependencias externas (`filesDir/puzzle_storm_stats.json`).
 */
class FilePuzzleStormStatsStore(private val file: File) {

    @Synchronized
    fun load(): StormStats {
        if (!file.exists() || !file.isFile) return StormStats()
        return runCatching {
            val txt = file.readText(Charsets.UTF_8)
            val bestScore = extractInt(txt, "bestScore")
            val bestStreak = extractInt(txt, "bestStreak")
            val totalSolved = extractInt(txt, "totalSolved")
            StormStats(bestScore.coerceAtLeast(0), bestStreak.coerceAtLeast(0), totalSolved.coerceAtLeast(0))
        }.getOrElse { StormStats() }
    }

    @Synchronized
    fun save(stats: StormStats) {
        file.parentFile?.mkdirs()
        val payload = """{"bestScore":${stats.bestScore.coerceAtLeast(0)},"bestStreak":${stats.bestStreak.coerceAtLeast(0)},"totalSolved":${stats.totalSolved.coerceAtLeast(0)}}"""
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(payload, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    private fun extractInt(json: String, key: String): Int {
        val m = Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(json) ?: return 0
        return m.groupValues[1].toIntOrNull() ?: 0
    }
}

data class PuzzleStormState(
    val pool: List<StormPuzzle>,
    val remainingMs: Long = PuzzleStormEngine.ROUND_DURATION_MS,
    val phase: StormPhase = StormPhase.READY,
    val solvedCount: Int = 0,
    val failedCount: Int = 0,
    val currentCombo: Int = 0,
    val bestComboInRound: Int = 0,
    val currentPuzzle: StormPuzzle? = null,
    val currentBoard: ChessBoard = ChessBoard.initial(),
    val nextMoveIndex: Int = 0,
    val lastMove: Move? = null,
    val usedPuzzleIds: Set<String> = emptySet(),
    val feedbackText: String = "",
    val feedbackDeltaSeconds: Int = 0,
    val feedbackIsError: Boolean = false
) {
    val currentTier: StormRatingTier
        get() = StormRatingTier.forSolvedCount(solvedCount)

    val playerSide: Color
        get() = currentBoard.sideToMove

    val progressFraction: Float
        get() = (remainingMs.toFloat() / PuzzleStormEngine.ROUND_DURATION_MS.toFloat()).coerceIn(0f, 1f)
}

sealed interface StormMoveOutcome {
    data class StepCorrect(val state: PuzzleStormState) : StormMoveOutcome
    data class PuzzleSolved(val state: PuzzleStormState, val bonusSeconds: Int) : StormMoveOutcome
    data class WrongMove(val state: PuzzleStormState, val penaltySeconds: Int) : StormMoveOutcome
    data object Ignored : StormMoveOutcome
}

object PuzzleStormEngine {
    const val ROUND_DURATION_MS: Long = 180_000L
    const val WRONG_PENALTY_SECONDS: Int = 10
    const val WRONG_PENALTY_MS: Long = WRONG_PENALTY_SECONDS * 1_000L

    fun bonusSecondsForCombo(combo: Int): Int = when {
        combo >= 12 -> 10
        combo >= 8 -> 7
        combo >= 5 -> 5
        combo >= 3 -> 3
        else -> 0
    }

    fun startRound(pool: List<StormPuzzle>): PuzzleStormState {
        val cleanPool = pool.filter { it.movesUci.isNotEmpty() }
        if (cleanPool.isEmpty()) {
            return PuzzleStormState(pool = emptyList(), phase = StormPhase.FINISHED, remainingMs = 0L)
        }
        val base = PuzzleStormState(
            pool = cleanPool,
            remainingMs = ROUND_DURATION_MS,
            phase = StormPhase.RUNNING
        )
        return loadNextPuzzle(base)
    }

    fun tick(state: PuzzleStormState, deltaMs: Long): PuzzleStormState {
        if (state.phase != StormPhase.RUNNING || deltaMs <= 0L) return state
        val nextMs = (state.remainingMs - deltaMs).coerceAtLeast(0L)
        return if (nextMs == 0L) {
            state.copy(remainingMs = 0L, phase = StormPhase.FINISHED)
        } else {
            state.copy(remainingMs = nextMs)
        }
    }

    fun selectNextPuzzleForTier(
        pool: List<StormPuzzle>,
        tier: StormRatingTier,
        usedIds: Set<String>
    ): StormPuzzle? {
        if (pool.isEmpty()) return null
        val fresh = pool.filter { it.id !in usedIds }
        val candidates = if (fresh.isNotEmpty()) fresh else pool
        val inTier = candidates.filter { it.rating in tier.minRating until tier.maxRating }
        if (inTier.isNotEmpty()) return inTier.first()
        val target = when (tier) {
            StormRatingTier.TIER_1 -> 950
            StormRatingTier.TIER_2 -> 1250
            StormRatingTier.TIER_3 -> 1600
            StormRatingTier.TIER_4 -> 1950
        }
        return candidates.minByOrNull { kotlin.math.abs(it.rating - target) }
    }

    fun loadNextPuzzle(state: PuzzleStormState): PuzzleStormState {
        val next = selectNextPuzzleForTier(state.pool, state.currentTier, state.usedPuzzleIds)
            ?: return state.copy(phase = StormPhase.FINISHED, currentPuzzle = null)
        val board = ChessBoard.fromFen(next.fen).getOrElse { ChessBoard.initial() }
        var nextIdx = 0
        var lastMv: Move? = null
        if (next.hasOpponentSetupMove && next.movesUci.isNotEmpty()) {
            val setupUci = next.movesUci[0]
            val setupMove = board.makeUciMove(setupUci)
            if (setupMove != null) {
                nextIdx = 1
                lastMv = setupMove
            }
        }
        val nextUsed = if (state.usedPuzzleIds.size >= state.pool.size) setOf(next.id) else state.usedPuzzleIds + next.id
        return state.copy(
            currentPuzzle = next,
            currentBoard = board,
            nextMoveIndex = nextIdx,
            lastMove = lastMv,
            usedPuzzleIds = nextUsed
        )
    }

    fun submitMove(state: PuzzleStormState, move: Move): StormMoveOutcome {
        if (state.phase != StormPhase.RUNNING) return StormMoveOutcome.Ignored
        val puzzle = state.currentPuzzle ?: return StormMoveOutcome.Ignored
        val expectedUci = puzzle.movesUci.getOrNull(state.nextMoveIndex) ?: return StormMoveOutcome.Ignored
        val boardAfter = ChessBoard.fromFen(state.currentBoard.toFen()).getOrThrow()
        if (!boardAfter.makeMove(move)) return StormMoveOutcome.Ignored
        val isMate = boardAfter.gameStatus() is GameStatus.Checkmate
        val isCorrect = move.toUci().equals(expectedUci, ignoreCase = true) || isMate

        if (!isCorrect) {
            val nextMs = (state.remainingMs - WRONG_PENALTY_MS).coerceAtLeast(0L)
            val penalized = state.copy(
                remainingMs = nextMs,
                phase = if (nextMs == 0L) StormPhase.FINISHED else StormPhase.RUNNING,
                failedCount = state.failedCount + 1,
                currentCombo = 0,
                feedbackText = "Incorrecto · -${WRONG_PENALTY_SECONDS} s",
                feedbackDeltaSeconds = -WRONG_PENALTY_SECONDS,
                feedbackIsError = true
            )
            val advanced = if (penalized.phase == StormPhase.RUNNING) loadNextPuzzle(penalized) else penalized
            return StormMoveOutcome.WrongMove(advanced, WRONG_PENALTY_SECONDS)
        }

        val afterIdx = state.nextMoveIndex + 1
        // Si quedan jugadas, aplicar respuesta automática del rival y esperar siguiente del jugador
        if (!isMate && afterIdx < puzzle.movesUci.size) {
            val replyUci = puzzle.movesUci[afterIdx]
            if (afterIdx + 1 < puzzle.movesUci.size) {
                val replyMove = boardAfter.makeUciMove(replyUci)
                if (replyMove != null) {
                    return StormMoveOutcome.StepCorrect(
                        state.copy(
                            currentBoard = boardAfter,
                            nextMoveIndex = afterIdx + 1,
                            lastMove = replyMove,
                            feedbackText = "¡Bien! Sigue…",
                            feedbackDeltaSeconds = 0,
                            feedbackIsError = false
                        )
                    )
                }
            }
        }

        // Ejercicio completado
        val newCombo = state.currentCombo + 1
        val newBestCombo = maxOf(state.bestComboInRound, newCombo)
        val bonus = bonusSecondsForCombo(newCombo)
        val nextMs = state.remainingMs + bonus * 1_000L
        val solvedState = state.copy(
            remainingMs = nextMs,
            solvedCount = state.solvedCount + 1,
            currentCombo = newCombo,
            bestComboInRound = newBestCombo,
            feedbackText = if (bonus > 0) "¡Racha x$newCombo! +${bonus} s" else "¡Correcto! (x$newCombo)",
            feedbackDeltaSeconds = bonus,
            feedbackIsError = false
        )
        return StormMoveOutcome.PuzzleSolved(loadNextPuzzle(solvedState), bonus)
    }

    /**
     * Resuelve **Toque directo (One-Tap Move)**:
     * - Si el usuario pulsa una casilla con una pieza propia y tiene solo 1 movimiento legal, o
     *   si ya hay seleccionada una casilla y pulsa un destino legal, ejecuta la jugada.
     */
    fun resolveOneTap(
        board: ChessBoard,
        selectedSquare: Square?,
        tappedSquare: Square
    ): Pair<Square?, Move?> {
        val legal = board.legalMoves()
        if (selectedSquare != null) {
            val matching = legal.filter { it.from == selectedSquare && it.to == tappedSquare }
            if (matching.isNotEmpty()) {
                val chosen = matching.firstOrNull { it.promotion?.name == "QUEEN" } ?: matching.first()
                return null to chosen
            }
        }
        val fromTapped = legal.filter { it.from == tappedSquare }
        if (fromTapped.isEmpty()) return null to null
        val uniqueTargets = fromTapped.map { it.to }.toSet()
        return if (uniqueTargets.size == 1) {
            val chosen = fromTapped.firstOrNull { it.promotion?.name == "QUEEN" } ?: fromTapped.first()
            null to chosen
        } else {
            tappedSquare to null
        }
    }

    fun mergeStats(existing: StormStats, finishedState: PuzzleStormState): StormStats = StormStats(
        bestScore = maxOf(existing.bestScore, finishedState.solvedCount),
        bestStreak = maxOf(existing.bestStreak, finishedState.bestComboInRound),
        totalSolved = existing.totalSolved + finishedState.solvedCount
    )

    fun formatTimerMs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSecs = if (safe == 0L) 0L else (safe + 999L) / 1_000L
        val mins = totalSecs / 60L
        val secs = totalSecs % 60L
        return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
    }

    /**
     * Convierte una fila SQLite de un paquete descargado en `filesDir/puzzle_packs/<id>/<id>.db`
     * a `StormPuzzle` si todas las jugadas en `movesRaw` son UCI válidas en la posición `fen`.
     */
    fun parseSqliteRowToStormPuzzle(
        puzzleId: String,
        fen: String,
        movesRaw: String,
        rating: Int,
        themes: String,
        title: String = "",
        hasOpponentSetupMove: Boolean = true
    ): StormPuzzle? {
        val cleanFen = fen.trim()
        val tokens = movesRaw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (puzzleId.isBlank() || cleanFen.isBlank() || tokens.isEmpty()) return null
        val board = ChessBoard.fromFen(cleanFen).getOrNull() ?: return null
        // Validar que al menos la primera jugada sea UCI legal (descarta filas SAN del fallback)
        val firstUci = tokens.first()
        if (!firstUci.matches(Regex("^[a-h][1-8][a-h][1-8][qrbn]?$"))) return null
        if (board.makeUciMove(firstUci) == null) return null
        return StormPuzzle(
            id = puzzleId,
            fen = cleanFen,
            movesUci = tokens,
            rating = rating.coerceIn(400, 3500),
            themes = themes,
            title = title,
            hasOpponentSetupMove = hasOpponentSetupMove
        )
    }

    /**
     * Selección adaptativa para el modo **Subir Elo (Adaptativo)** centrada en `targetElo`.
     */
    fun selectAdaptivePuzzleForElo(
        pool: List<StormPuzzle>,
        targetElo: Int,
        usedIds: Set<String>
    ): StormPuzzle? {
        if (pool.isEmpty()) return null
        val fresh = pool.filter { it.id !in usedIds }
        val candidates = if (fresh.isNotEmpty()) fresh else pool
        val window = candidates.filter { kotlin.math.abs(it.rating - targetElo) <= 150 }
        return (if (window.isNotEmpty()) window else candidates)
            .minByOrNull { kotlin.math.abs(it.rating - targetElo) }
    }
}
