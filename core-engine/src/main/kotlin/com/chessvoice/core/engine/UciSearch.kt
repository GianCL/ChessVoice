package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard

const val STOCKFISH_ID = "stockfish-nnue-uci"
const val RODENT_ID = "rodent-iv-0.33-uci"
const val KOTLIN_ENGINE_ID = "kotlin-alphabeta"

/**
 * Valores por defecto verificados en Rodent IV 0.33 (`uci`).
 * Se restauran al cambiar de personalidad para evitar fugas de estado entre rivales.
 */
object RodentUciOptions {
    val DEFAULTS: Map<String, Int> = linkedMapOf(
        "OwnAttack" to 100,
        "OppAttack" to 100,
        "OwnMobility" to 100,
        "OppMobility" to 100,
        "KeepPawn" to 0,
        "KeepKnight" to 0,
        "KeepBishop" to 0,
        "KeepRook" to 0,
        "KeepQueen" to 0,
        "BishopPairMg" to 51,
        "BishopPairEg" to 51,
        "KnightLikesClosed" to 6,
        "KingTropism" to 20,
        "PassedPawns" to 100,
        "PawnStructure" to 100,
        "PawnShield" to 119,
        "PawnStorm" to 99,
        "Outposts" to 100,
        "Lines" to 100,
        "Contempt" to 0,
        "Selectivity" to 175,
        "SearchSkill" to 10,
        "SlowMover" to 100
    )

    val RANGES: Map<String, IntRange> = mapOf(
        "OwnAttack" to 0..500,
        "OppAttack" to 0..500,
        "OwnMobility" to 0..500,
        "OppMobility" to 0..500,
        "KeepPawn" to 0..200,
        "KeepKnight" to 0..200,
        "KeepBishop" to 0..200,
        "KeepRook" to 0..200,
        "KeepQueen" to 0..200,
        "BishopPairMg" to -100..100,
        "BishopPairEg" to -100..100,
        "KnightLikesClosed" to 0..10,
        "KingTropism" to -50..100,
        "PassedPawns" to 0..500,
        "PawnStructure" to 0..500,
        "PawnShield" to 0..500,
        "PawnStorm" to 0..500,
        "Outposts" to 0..500,
        "Lines" to 0..500,
        "Contempt" to -250..250,
        "Selectivity" to 0..200,
        "SearchSkill" to 0..10,
        "SlowMover" to 10..500
    )

    fun sanitize(options: Map<String, String>): Map<String, String> {
        val merged = LinkedHashMap<String, String>()
        for ((key, defaultVal) in DEFAULTS) {
            val raw = options[key]?.toIntOrNull()
            val range = RANGES[key]
            val value = when {
                raw == null -> defaultVal
                range != null -> raw.coerceIn(range.first, range.last)
                else -> raw
            }
            merged[key] = value.toString()
        }
        return merged
    }
}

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
    private val requestedMultiPv: Int = 1,
    private val engineId: String = STOCKFISH_ID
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
        lines[line.pvIndex] = line.copy(engineId = engineId)
    }

    fun finish(bestUci: String): List<EvaluatedLine> {
        val best = requireNotNull(board.legalMoves().find { it.toUci() == bestUci }) {
            "El motor UCI ($engineId) devolvió una jugada ilegal"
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
                principalVariationUci = listOf(bestUci), engineId = engineId))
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
