package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.SanCodec

/**
 * Resumen automático ligero de una partida a partir de su PGN y lista de jugadas
 * (`AUT-23-MESA-Y-ANALISIS`). 100 % puro en JVM, sin dependencias ni coste de red.
 */
data class PgnGameSummary(
    val title: String,
    val whiteName: String,
    val blackName: String,
    val eventName: String,
    val ecoCode: String?,
    val openingName: String?,
    val plyCount: Int,
    val fullMoveCount: Int,
    val capturesCount: Int,
    val checksCount: Int,
    val castlingCount: Int,
    val promotionsCount: Int,
    val phaseOrEndgameLabel: String,
    val resultLabel: String,
    val pgn: String
) {
    val openingDisplay: String
        get() = when {
            !ecoCode.isNullOrBlank() && !openingName.isNullOrBlank() -> "$ecoCode · $openingName"
            !openingName.isNullOrBlank() -> openingName
            !ecoCode.isNullOrBlank() -> "ECO $ecoCode"
            else -> "Apertura no catalogada"
        }

    fun formatShareText(): String = buildString {
        appendLine("♟ Reyes del Ajedrez — Resumen")
        appendLine("$whiteName vs $blackName ($resultLabel)")
        if (eventName.isNotBlank()) appendLine("Evento: $eventName")
        appendLine("Apertura: $openingDisplay")
        appendLine("Jugadas: $fullMoveCount ($plyCount semijugadas) · Capturas: $capturesCount · Jaques: $checksCount")
        if (castlingCount > 0 || promotionsCount > 0) {
            appendLine("Enroques: $castlingCount · Coronaciones: $promotionsCount")
        }
        appendLine("Fase final: $phaseOrEndgameLabel")
        appendLine()
        append(pgn.trim())
    }
}

object PgnGameSummaryBuilder {

    private data class OpeningPattern(
        val eco: String,
        val name: String,
        val uciPrefix: List<String>
    )

    // Tabla compacta y exacta ordenada de más específica (más larga) a más general.
    private val KNOWN_OPENINGS: List<OpeningPattern> = listOf(
        OpeningPattern("C60", "Apertura Española (Ruy López)", listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5")),
        OpeningPattern("C53", "Apertura Italiana (Giuoco Piano)", listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5")),
        OpeningPattern("C55", "Defensa de los Dos Caballos", listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6")),
        OpeningPattern("C50", "Apertura Italiana", listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4")),
        OpeningPattern("C45", "Apertura Escocesa", listOf("e2e4", "e7e5", "g1f3", "b8c6", "d2d4")),
        OpeningPattern("C42", "Defensa Petroff", listOf("e2e4", "e7e5", "g1f3", "g8f6")),
        OpeningPattern("C41", "Defensa Philidor", listOf("e2e4", "e7e5", "g1f3", "d7d6")),
        OpeningPattern("C30", "Gambito de Rey", listOf("e2e4", "e7e5", "f2f4")),
        OpeningPattern("C20", "Apertura del Peón de Rey", listOf("e2e4", "e7e5")),
        OpeningPattern("B50", "Defensa Siciliana Abierta", listOf("e2e4", "c7c5", "g1f3", "d7d6")),
        OpeningPattern("B30", "Defensa Siciliana Rossolimo/2...Cc6", listOf("e2e4", "c7c5", "g1f3", "b8c6")),
        OpeningPattern("B20", "Defensa Siciliana", listOf("e2e4", "c7c5")),
        OpeningPattern("C00", "Defensa Francesa", listOf("e2e4", "e7e6")),
        OpeningPattern("B10", "Defensa Caro-Kann", listOf("e2e4", "c7c6")),
        OpeningPattern("B01", "Defensa Escandinava", listOf("e2e4", "d7d5")),
        OpeningPattern("B06", "Defensa Moderna / Pirc", listOf("e2e4", "g7g6")),
        OpeningPattern("B07", "Defensa Pirc", listOf("e2e4", "d7d6")),
        OpeningPattern("D30", "Gambito de Dama Declinado", listOf("d2d4", "d7d5", "c2c4", "e7e6")),
        OpeningPattern("D20", "Gambito de Dama Aceptado", listOf("d2d4", "d7d5", "c2c4", "d5c4")),
        OpeningPattern("D10", "Defensa Eslava", listOf("d2d4", "d7d5", "c2c4", "c7c6")),
        OpeningPattern("D06", "Gambito de Dama", listOf("d2d4", "d7d5", "c2c4")),
        OpeningPattern("D02", "Sistema Londres", listOf("d2d4", "d7d5", "g1f3", "g8f6", "c1f4")),
        OpeningPattern("D02", "Sistema Londres", listOf("d2d4", "d7d5", "c1f4")),
        OpeningPattern("E60", "Defensa India de Rey", listOf("d2d4", "g8f6", "c2c4", "g7g6")),
        OpeningPattern("A45", "Apertura de Peón de Dama", listOf("d2d4", "g8f6")),
        OpeningPattern("A40", "Apertura de Peón de Dama", listOf("d2d4", "d7d5")),
        OpeningPattern("A10", "Apertura Inglesa", listOf("c2c4")),
        OpeningPattern("A04", "Apertura Réti", listOf("g1f3"))
    ).sortedByDescending { it.uciPrefix.size }

    fun fromSavedRecord(record: SavedGameRecord): PgnGameSummary =
        fromPgnAndMoves(
            title = record.title,
            pgn = record.pgn,
            initialFen = record.snapshot.initialFen,
            uciMoves = record.snapshot.uciMoves,
            fallbackResult = record.resultLabel
        )

    fun fromPgnAndMoves(
        title: String,
        pgn: String,
        initialFen: String = ChessBoard.INITIAL_FEN,
        uciMoves: List<String> = emptyList(),
        fallbackResult: String = "*"
    ): PgnGameSummary {
        val headers = parseHeaders(pgn)
        val board = ChessBoard.fromFen(initialFen).getOrElse { ChessBoard.initial() }
        val sanMoves = mutableListOf<String>()
        val executedUcis = mutableListOf<String>()

        for (uci in uciMoves) {
            val mv = board.legalMoves().firstOrNull { it.toUci().equals(uci, ignoreCase = true) } ?: break
            sanMoves.add(SanCodec.toSan(board, mv))
            executedUcis.add(mv.toUci())
            board.makeMove(mv)
        }

        val captures = sanMoves.count { 'x' in it }
        val checks = sanMoves.count { '+' in it || '#' in it }
        val castlings = sanMoves.count { it.startsWith("O-O") }
        val promotions = sanMoves.count { '=' in it }

        val detected = if (initialFen == ChessBoard.INITIAL_FEN) detectOpening(executedUcis) else null
        val eco = headers["ECO"]?.takeIf { it.isNotBlank() && it != "?" } ?: detected?.first
        val opening = headers["Opening"]?.takeIf { it.isNotBlank() && it != "?" } ?: detected?.second

        val white = headers["White"]?.takeIf { it.isNotBlank() } ?: "Blancas"
        val black = headers["Black"]?.takeIf { it.isNotBlank() } ?: "Negras"
        val event = headers["Event"]?.takeIf { it.isNotBlank() && it != "?" } ?: ""
        val result = headers["Result"]?.takeIf { it.isNotBlank() && it != "*" } ?: fallbackResult

        return PgnGameSummary(
            title = title,
            whiteName = white,
            blackName = black,
            eventName = event,
            ecoCode = eco,
            openingName = opening,
            plyCount = sanMoves.size,
            fullMoveCount = (sanMoves.size + 1) / 2,
            capturesCount = captures,
            checksCount = checks,
            castlingCount = castlings,
            promotionsCount = promotions,
            phaseOrEndgameLabel = classifyPhaseOrEndgame(board, sanMoves.size),
            resultLabel = result,
            pgn = pgn
        )
    }

    fun detectOpening(uciMoves: List<String>): Pair<String, String>? {
        val norm = uciMoves.map { it.lowercase() }
        for (p in KNOWN_OPENINGS) {
            if (norm.size >= p.uciPrefix.size && norm.subList(0, p.uciPrefix.size) == p.uciPrefix) {
                return p.eco to p.name
            }
        }
        return null
    }

    fun classifyPhaseOrEndgame(board: ChessBoard, plyCount: Int): String {
        var queens = 0
        var rooks = 0
        var minors = 0
        var pawns = 0
        for (i in 0..63) {
            val piece = board.pieceAt(i) ?: continue
            when (piece.type) {
                PieceType.QUEEN -> queens++
                PieceType.ROOK -> rooks++
                PieceType.BISHOP, PieceType.KNIGHT -> minors++
                PieceType.PAWN -> pawns++
                PieceType.KING -> Unit
            }
        }
        val nonKingPieces = queens + rooks + minors
        return when {
            nonKingPieces == 0 && pawns > 0 -> "Final de peones"
            nonKingPieces == 0 -> "Solo reyes (tablas)"
            queens == 0 && rooks > 0 && minors == 0 -> "Final de torres"
            queens == 0 && rooks == 0 && minors > 0 -> "Final de piezas menores"
            queens > 0 && rooks == 0 && minors == 0 -> "Final de damas"
            queens == 0 && rooks > 0 && minors > 0 -> "Final de torre y piezas menores"
            plyCount <= 12 -> "Apertura"
            nonKingPieces <= 6 -> "Final mixto"
            else -> "Medio juego"
        }
    }

    private fun parseHeaders(pgn: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        val regex = Regex("""^\[([A-Za-z0-9_]+)\s+"([^"]*)"\]$""")
        for (line in pgn.lineSequence()) {
            val m = regex.matchEntire(line.trim()) ?: continue
            map[m.groupValues[1]] = m.groupValues[2]
        }
        return map
    }
}
