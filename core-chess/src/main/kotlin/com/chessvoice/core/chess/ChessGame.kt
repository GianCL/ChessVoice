package com.chessvoice.core.chess

data class RecordedMove(
    val ply: Int,
    val move: Move,
    val san: String,
    val fenAfter: String
)

data class PgnHeaders(
    val event: String = "Chess Voice Local",
    val site: String = "Chess Voice App",
    val date: String = "2026.12.17",
    val round: String = "1",
    val white: String = "Usuario",
    val black: String = "Chess Voice",
    val result: String = "*",
    val extraTags: Map<String, String> = emptyMap()
)

class ChessGame private constructor(
    val initialFen: String,
    private val board: ChessBoard,
    private val recordedMoves: MutableList<RecordedMove>
) {
    val currentBoard: ChessBoard get() = board
    val history: List<RecordedMove> get() = recordedMoves.toList()
    val sideToMove: Color get() = board.sideToMove

    fun toFen(): String = board.toFen()
    fun status(): GameStatus = board.gameStatus()
    fun legalMoves(): List<Move> = board.legalMoves()
    fun legalMovesFrom(square: Square): List<Move> = board.legalMovesFrom(square)
    fun canUndo(): Boolean = recordedMoves.isNotEmpty()

    fun playMove(move: Move): RecordedMove? {
        val legal = board.legalMoves().firstOrNull { it == move } ?: return null
        val san = SanCodec.toSan(board, legal)
        if (!board.makeMove(legal)) return null
        val rec = RecordedMove(
            ply = recordedMoves.size + 1,
            move = legal,
            san = san,
            fenAfter = board.toFen()
        )
        recordedMoves.add(rec)
        return rec
    }

    fun playUci(uci: String): RecordedMove? {
        val norm = uci.trim().lowercase()
        val match = board.legalMoves().firstOrNull { it.toUci() == norm } ?: return null
        return playMove(match)
    }

    fun playSan(san: String): MoveResolution {
        return when (val res = SanCodec.parseSan(board, san)) {
            is MoveResolution.Resolved -> {
                playMove(res.move)
                res
            }
            is MoveResolution.Ambiguous -> res
            MoveResolution.Invalid -> MoveResolution.Invalid
        }
    }

    fun undo(): RecordedMove? {
        if (recordedMoves.isEmpty()) return null
        board.undoMove() ?: return null
        return recordedMoves.removeAt(recordedMoves.lastIndex)
    }

    fun reset(): Unit {
        val fresh = ChessBoard.fromFen(initialFen).getOrThrow()
        while (recordedMoves.isNotEmpty()) {
            board.undoMove()
            recordedMoves.removeAt(recordedMoves.lastIndex)
        }
        // If board wasn't reset by undo (should match initialFen), verify via FEN
        if (board.toFen() != fresh.toFen()) {
            error("Board undo invariant violated")
        }
    }

    fun pgnResultToken(): String = when (val st = status()) {
        is GameStatus.Checkmate -> if (st.winner == Color.WHITE) "1-0" else "0-1"
        GameStatus.Stalemate,
        GameStatus.DrawFiftyMoveRule,
        GameStatus.DrawThreefoldRepetition,
        GameStatus.DrawInsufficientMaterial -> "1/2-1/2"
        is GameStatus.Ongoing -> "*"
    }

    fun toPgn(headers: PgnHeaders = PgnHeaders(result = pgnResultToken())): String = buildString {
        val effectiveResult = if (headers.result == "*") pgnResultToken() else headers.result
        appendLine("""[Event "${escapeTag(headers.event)}"]""")
        appendLine("""[Site "${escapeTag(headers.site)}"]""")
        appendLine("""[Date "${escapeTag(headers.date)}"]""")
        appendLine("""[Round "${escapeTag(headers.round)}"]""")
        appendLine("""[White "${escapeTag(headers.white)}"]""")
        appendLine("""[Black "${escapeTag(headers.black)}"]""")
        appendLine("""[Result "$effectiveResult"]""")
        if (initialFen != ChessBoard.INITIAL_FEN) {
            appendLine("""[SetUp "1"]""")
            appendLine("""[FEN "${escapeTag(initialFen)}"]""")
        }
        for ((k, v) in headers.extraTags) {
            appendLine("""[$k "${escapeTag(v)}"]""")
        }
        appendLine()

        val startBoard = ChessBoard.fromFen(initialFen).getOrThrow()
        var firstMoveIsBlack = startBoard.sideToMove == Color.BLACK
        var currentFullMove = startBoard.fullMoveNumber

        val moveTokens = ArrayList<String>()
        for (idx in recordedMoves.indices) {
            val rec = recordedMoves[idx]
            val movingWhite = if (idx == 0) !firstMoveIsBlack else ((idx + (if (firstMoveIsBlack) 1 else 0)) % 2 == 0)
            if (movingWhite) {
                moveTokens.add("$currentFullMove.${rec.san}")
            } else {
                if (idx == 0) {
                    moveTokens.add("$currentFullMove...${rec.san}")
                } else {
                    moveTokens.add(rec.san)
                }
                currentFullMove++
            }
        }
        moveTokens.add(effectiveResult)
        append(moveTokens.joinToString(" "))
    }

    companion object {
        fun newGame(initialFen: String = ChessBoard.INITIAL_FEN): Result<ChessGame> =
            ChessBoard.fromFen(initialFen).map { board ->
                ChessGame(initialFen = board.toFen(), board = board, recordedMoves = ArrayList())
            }

        fun restore(initialFen: String, uciMoves: List<String>): Result<ChessGame> = runCatching {
            val game = newGame(initialFen).getOrThrow()
            for (uci in uciMoves) {
                if (uci.isBlank()) continue
                game.playUci(uci) ?: error("Jugada UCI inválida al restaurar partida: $uci")
            }
            game
        }

        private fun escapeTag(value: String): String =
            value.replace("\\", "\\\\").replace("\"", "\\\"")
    }
}

data class ParsedPgn(
    val headers: Map<String, String>,
    val game: ChessGame,
    val resultToken: String
)

object PgnCodec {
    private val TAG_REGEX = Regex("""^\s*\[([A-Za-z0-9_]+)\s+"((?:[^"\\]|\\.)*)"\]\s*$""")

    fun parse(rawPgn: String): Result<ParsedPgn> = runCatching {
        val headers = LinkedHashMap<String, String>()
        val bodyLines = ArrayList<String>()
        var inBody = false

        for (line in rawPgn.replace("\r\n", "\n").split('\n')) {
            if (!inBody) {
                val match = TAG_REGEX.matchEntire(line)
                if (match != null) {
                    val key = match.groupValues[1]
                    val value = match.groupValues[2].replace("\\\"", "\"").replace("\\\\", "\\")
                    headers[key] = value
                    continue
                }
                if (line.isBlank() && headers.isNotEmpty()) {
                    inBody = true
                    continue
                }
                if (line.isNotBlank()) {
                    inBody = true
                    bodyLines.add(line)
                }
            } else {
                bodyLines.add(line)
            }
        }

        val startFen = headers["FEN"] ?: ChessBoard.INITIAL_FEN
        val game = ChessGame.newGame(startFen).getOrThrow()
        val body = stripCommentsAndVariations(bodyLines.joinToString("\n"))

        var parsedResult = headers["Result"] ?: "*"
        val tokens = body.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

        for (rawTok in tokens) {
            var tok = rawTok
            // Strip leading move numbers like "1.", "12...", "1.e4", "1...c5"
            val dotIdx = tok.lastIndexOf('.')
            if (dotIdx >= 0) {
                val prefix = tok.substring(0, dotIdx).trimEnd('.')
                if (prefix.isEmpty() || prefix.all { it.isDigit() }) {
                    tok = tok.substring(dotIdx + 1)
                }
            }
            if (tok.isBlank()) continue
            if (tok.startsWith("$")) continue // NAG
            if (tok == "1-0" || tok == "0-1" || tok == "1/2-1/2" || tok == "*") {
                parsedResult = tok
                break
            }
            when (val res = game.playSan(tok)) {
                is MoveResolution.Resolved -> Unit
                is MoveResolution.Ambiguous -> error("Jugada PGN ambigua: $tok")
                MoveResolution.Invalid -> error("Jugada PGN ilegal o inválida: $tok")
            }
        }

        ParsedPgn(headers = headers, game = game, resultToken = parsedResult)
    }

    private fun stripCommentsAndVariations(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        var parenDepth = 0
        var inBrace = false
        var inLineComment = false

        while (i < text.length) {
            val ch = text[i]
            when {
                inLineComment -> {
                    if (ch == '\n') {
                        inLineComment = false
                        sb.append(' ')
                    }
                }
                inBrace -> {
                    if (ch == '}') {
                        inBrace = false
                        sb.append(' ')
                    }
                }
                ch == '{' -> inBrace = true
                ch == ';' && parenDepth == 0 -> inLineComment = true
                ch == '(' -> parenDepth++
                ch == ')' -> if (parenDepth > 0) parenDepth--
                parenDepth == 0 -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }
}
