package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import kotlin.random.Random

/** Small offline index for the bundled books. Never substitutes a custom book with the same ID. */
internal object OpeningPreferences {
    private data class Plan(val white: Set<String>, val black: Set<String>, val weight: Int)

    private val plans = mapOf(
        "principiante" to Plan(setOf("e2e4", "f1c4"), setOf("e7e5", "d7d5"), 6),
        "atacante" to Plan(setOf("g1f3", "d2d4"), setOf("c7c5", "f7f5"), 4),
        "defensivo" to Plan(setOf("d2d4", "c1f4"), setOf("c7c6", "d7d5"), 5),
        "tactico" to Plan(setOf("d2d4"), setOf("c7c5", "g7g6", "b8c6"), 3),
        "posicional" to Plan(setOf("d2d4", "c2c4", "g2g3"), setOf("e7e6", "g8f6"), 4),
        "equilibrado" to Plan(setOf("e2e4", "f1c4"), setOf("e7e5", "d7d5", "e7e6"), 2),
        "avanzado" to Plan(setOf("e2e4", "f1b5"), setOf("e7e5", "g8f6", "d7d5", "c7c6"), 6),
        "maestro" to Plan(setOf("c2c4"), setOf("c7c5", "g8f6"), 7),
        "lab08_nora" to Plan(setOf("e2e4", "d2d4"), setOf("d7d5", "e7e5"), 5),
        "lab08_tomas" to Plan(setOf("e2e4", "f1c4", "f2f4"), setOf("e7e5", "f7f5"), 5),
        "lab08_elisa" to Plan(setOf("d2d4", "c1f4"), setOf("c7c6", "d7d5"), 6),
        "lab08_leo" to Plan(setOf("d2d4", "c2c4"), setOf("g8f6", "d7d5"), 5),
        "lab08_ines" to Plan(setOf("g1f3", "c2c4"), setOf("c7c5", "g7g6"), 5),
        "lab08_saul" to Plan(setOf("e2e4", "f2f4", "d2d4"), setOf("c7c5", "g8f6"), 6),
        "lab08_ada" to Plan(setOf("d2d4", "g2g3"), setOf("g8f6", "c7c6"), 5),
        "lab08_bruno" to Plan(setOf("c2c4", "d2d4"), setOf("e7e6", "g7g6"), 6)
    )

    // Keep the ply in the key so a repetition cannot restart the book.
    private val indexes = BuiltInPersonalities.allBuiltInBooks().associateWith { book ->
        lazy {
            val index = mutableMapOf<Pair<Int, String>, MutableSet<String>>()
            for ((history, moves) in book.movesByHistoryKey) {
                val board = ChessBoard.initial()
                val path = history.split(' ').filter(String::isNotBlank)
                for (uci in path) checkNotNull(board.makeUciMove(uci))
                index.getOrPut(path.size to board.computeRepetitionKey()) { linkedSetOf() }.addAll(moves)
            }
            index
        }
    }

    fun choices(
        book: OpeningRepertoireBook,
        board: ChessBoard,
        history: List<String>,
        profileId: String
    ): Map<String, Int> {
        val bundled = indexes.entries.firstOrNull { it.key === book }
        val plan = if (bundled != null) plans[profileId] else null
        val moves = if (bundled != null) {
            bundled.value.value[history.size to board.computeRepetitionKey()].orEmpty()
        } else {
            book.movesByHistoryKey[history.joinToString(" ")].orEmpty()
        }
        val preferred = if (board.sideToMove == Color.WHITE) plan?.white else plan?.black
        return moves.associateWith { if (plan != null && preferred?.contains(it) == true) plan.weight else 1 }
    }

    fun choose(weights: Map<String, Int>, random: Random): String? {
        val total = weights.values.sumOf { it.toLong() }
        if (total <= 0) return null
        var roll = random.nextLong(total)
        return weights.keys.first { roll -= weights.getValue(it); roll < 0 }
    }
}
