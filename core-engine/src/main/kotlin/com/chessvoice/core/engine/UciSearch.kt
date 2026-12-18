package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard

const val STOCKFISH_ID = "stockfish-nnue-uci"
const val KOTLIN_ENGINE_ID = "kotlin-alphabeta"

/** Only send a history that actually reconstructs this position. */
fun EngineSearchConfig.positionCommand(fen: String): String {
    val current = ChessBoard.fromFen(fen).getOrThrow().toFen()
    val start = initialFen ?: ChessBoard.INITIAL_FEN
    if (historyUci.isEmpty() || historyUci.any { it.any(Char::isWhitespace) }) return "position fen $current"
    val replay = ChessBoard.fromFen(start).getOrNull() ?: return "position fen $current"
    val root = if (start == ChessBoard.INITIAL_FEN) "startpos" else "fen ${replay.toFen()}"
    val moves = historyUci.map { replay.makeUciMove(it)?.toUci() ?: return "position fen $current" }
    if (replay.toFen() != current) return "position fen $current"
    return "position $root moves ${moves.joinToString(" ")}"
}

/** One search only. A new iteration can reuse an index for a different move. */
class UciSearch(
    private val board: ChessBoard,
    private val requestedMultiPv: Int = 1
) {
    private val lines = mutableMapOf<Int, EvaluatedLine>()
    private var previousLines: Map<Int, EvaluatedLine> = emptyMap()
    private var depth = -1
    var nnueNetwork: String? = null
        private set

    fun accept(info: String) {
        if (info.startsWith("info string NNUE evaluation using ") && info.endsWith(" enabled")) {
            nnueNetwork = info.substringAfter("using ").removeSuffix(" enabled")
            return
        }
        val line = UciProtocolCodec.parseInfoLine(board, info) ?: return
        val nextDepth = line.searchDepth ?: 0
        if (nextDepth < depth) return
        if (nextDepth > depth) {
            if (lines.isNotEmpty()) {
                previousLines = lines.toMap()
            }
            lines.clear()
            depth = nextDepth
        }
        lines[line.pvIndex] = line.copy(engineId = STOCKFISH_ID)
    }

    fun finish(bestUci: String): List<EvaluatedLine> {
        val best = requireNotNull(board.legalMoves().find { it.toUci() == bestUci }) {
            "Stockfish devolvió una jugada ilegal"
        }
        val currentSorted = lines.values.sortedBy { it.pvIndex }.distinctBy { it.move }
        val prevSorted = previousLines.values.sortedBy { it.pvIndex }.distinctBy { it.move }
        val currentBest = currentSorted.find { it.move == best }
        val prevBest = prevSorted.find { it.move == best }

        // Keep strictly same-depth lines: if movetime cut off the new iteration before emitting
        // bestmove or completing MultiPV, fall back cleanly to the last complete iteration only
        // when it agrees with the newer depth on bestmove (never mixing two depths).
        val sorted = when {
            currentBest == null && prevBest != null -> prevSorted
            currentBest != null && prevBest != null &&
                requestedMultiPv > 1 &&
                currentSorted.size < requestedMultiPv &&
                prevSorted.size > currentSorted.size &&
                scoresAgreeClosely(currentBest, prevBest) -> prevSorted
            else -> currentSorted
        }
        // No score, WDL or mate can be inferred from an unrelated variation.
        val chosen = sorted.find { it.move == best }
            ?: return listOf(EvaluatedLine(1, best, null, null,
                principalVariationUci = listOf(bestUci), engineId = STOCKFISH_ID))
        return (listOf(chosen) + sorted.filter { it.move != best })
            .mapIndexed { index, line -> line.copy(pvIndex = index + 1) }
    }

    private fun scoresAgreeClosely(newer: EvaluatedLine, older: EvaluatedLine): Boolean {
        if (newer.mateIn != older.mateIn) return false
        val newCp = newer.centipawns
        val oldCp = older.centipawns
        if (newCp == null || oldCp == null) return newCp == oldCp
        return kotlin.math.abs(newCp - oldCp) <= 40
    }
}
