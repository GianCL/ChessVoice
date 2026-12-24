package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Piece
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square

const val STOCKFISH_ID = "stockfish-nnue-uci"
const val RODENT_ID = "rodent-iv-0.33-uci"
const val KOTLIN_ENGINE_ID = "kotlin-alphabeta"
const val HUMANIZED_BEGINNER_ID = "kotlin-humanized-beginner"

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

/**
 * Valida y normaliza una posición FEN conforme a las reglas estrictas de Stockfish 19 (`Position::set`):
 * - Exactamente 1 rey por bando y rey rival no capturable (garantizado por `ChessBoard.fromFen`).
 * - Sin peones en filas 1 u 8, máximo 8 peones por bando y promociones posibles (`adicionales <= 8 - peones`).
 * - Derechos de enroque coherentes con rey/torre en casillas iniciales (X-FEN estándar).
 * - Casilla al paso válida únicamente en fila 6 (blancas) o fila 3 (negras) con peón enemigo adyacente;
 *   en caso contrario se normaliza a `-` para evitar terminación crítica en Stockfish 19.
 * - Contadores `rule50` (`0..32767`) y `fullMove` (`1..50000`) en rango seguro.
 */
fun sanitizeStrictFenForUci(fen: String): String {
    val board = ChessBoard.fromFen(fen).getOrThrow()
    val counts = IntArray(12)
    var wPawns = 0
    var bPawns = 0
    var wKnights = 0
    var wBishops = 0
    var wRooks = 0
    var wQueens = 0
    var bKnights = 0
    var bBishops = 0
    var bRooks = 0
    var bQueens = 0

    for (idx in 0 until 64) {
        val piece = board.pieceAt(idx) ?: continue
        val rank = idx ushr 3
        if (piece.type == PieceType.PAWN) {
            require(rank in 1..6) {
                "FEN inválido para UCI estricto: peón en fila ${rank + 1}."
            }
            if (piece.color == Color.WHITE) wPawns++ else bPawns++
        } else {
            when (piece) {
                Piece.WHITE_KNIGHT -> wKnights++
                Piece.WHITE_BISHOP -> wBishops++
                Piece.WHITE_ROOK -> wRooks++
                Piece.WHITE_QUEEN -> wQueens++
                Piece.BLACK_KNIGHT -> bKnights++
                Piece.BLACK_BISHOP -> bBishops++
                Piece.BLACK_ROOK -> bRooks++
                Piece.BLACK_QUEEN -> bQueens++
                else -> Unit
            }
        }
        counts[piece.ordinal]++
    }

    require(wPawns <= 8 && bPawns <= 8) {
        "FEN inválido para UCI estricto: más de 8 peones por bando ($wPawns/$bPawns)."
    }
    val wExtra = maxOf(0, wQueens - 1) + maxOf(0, wRooks - 2) + maxOf(0, wBishops - 2) + maxOf(0, wKnights - 2)
    val bExtra = maxOf(0, bQueens - 1) + maxOf(0, bRooks - 2) + maxOf(0, bBishops - 2) + maxOf(0, bKnights - 2)
    require(wExtra <= 8 - wPawns && bExtra <= 8 - bPawns) {
        "FEN inválido para UCI estricto: demasiadas piezas promovidas respecto a peones disponibles."
    }

    val parts = board.toFen().split(' ')
    val placement = parts[0]
    val side = parts[1]

    val rawCastling = parts[2]
    val cleanCastling = buildString {
        if ('K' in rawCastling && board.pieceAt(Square.parse("e1")!!) == Piece.WHITE_KING &&
            board.pieceAt(Square.parse("h1")!!) == Piece.WHITE_ROOK
        ) append('K')
        if ('Q' in rawCastling && board.pieceAt(Square.parse("e1")!!) == Piece.WHITE_KING &&
            board.pieceAt(Square.parse("a1")!!) == Piece.WHITE_ROOK
        ) append('Q')
        if ('k' in rawCastling && board.pieceAt(Square.parse("e8")!!) == Piece.BLACK_KING &&
            board.pieceAt(Square.parse("h8")!!) == Piece.BLACK_ROOK
        ) append('k')
        if ('q' in rawCastling && board.pieceAt(Square.parse("e8")!!) == Piece.BLACK_KING &&
            board.pieceAt(Square.parse("a8")!!) == Piece.BLACK_ROOK
        ) append('q')
    }.ifEmpty { "-" }

    val epToken = parts[3]
    val cleanEp = if (epToken == "-") {
        "-"
    } else {
        val epSq = Square.parse(epToken)
        val expectedRank = if (board.sideToMove == Color.WHITE) 5 else 2
        if (epSq != null && epSq.rank == expectedRank) {
            epToken
        } else {
            "-"
        }
    }

    val rule50 = (parts.getOrNull(4)?.toIntOrNull() ?: 0).coerceIn(0, 32_767)
    val fullMove = (parts.getOrNull(5)?.toIntOrNull() ?: 1).coerceIn(1, 50_000)
    return "$placement $side $cleanCastling $cleanEp $rule50 $fullMove"
}

/** Only send a history that actually reconstructs this position. */
fun EngineSearchConfig.positionCommand(fen: String): String {
    val current = sanitizeStrictFenForUci(fen)
    val start = initialFen ?: ChessBoard.INITIAL_FEN
    if (historyUci.isEmpty() || historyUci.any { it.any(Char::isWhitespace) }) return "position fen $current"
    val sanitizedStart = runCatching { sanitizeStrictFenForUci(start) }.getOrNull() ?: return "position fen $current"
    val replay = ChessBoard.fromFen(sanitizedStart).getOrNull() ?: return "position fen $current"
    val root = if (sanitizedStart == ChessBoard.INITIAL_FEN) "startpos" else "fen $sanitizedStart"
    val moves = historyUci.map { replay.makeUciMove(it)?.toUci() ?: return "position fen $current" }
    if (sanitizeStrictFenForUci(replay.toFen()) != current) return "position fen $current"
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
        if (info.startsWith("info string NNUE evaluation using ")) {
            val payload = info.substringAfter("info string NNUE evaluation using ").trim()
            val rawTarget = when {
                payload.endsWith(" enabled") -> payload.removeSuffix(" enabled").trim()
                payload.contains(" (") -> payload.substringBefore(" (").trim()
                else -> null
            }
            if (!rawTarget.isNullOrBlank()) {
                nnueNetwork = rawTarget.substringAfterLast('/').substringAfterLast('\\')
            }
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
