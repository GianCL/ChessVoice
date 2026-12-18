package com.chessvoice.core.chess

/**
 * Formateo y parseo de notación algebraica estándar (SAN) y detección de jugadas ambiguas.
 */
object SanCodec {

    fun toSan(board: ChessBoard, move: Move): String {
        if (move.isCastleKingSide || move.isCastleQueenSide) {
            val base = if (move.isCastleKingSide) "O-O" else "O-O-O"
            return base + checkOrMateSuffix(board, move)
        }

        val piece = board.pieceAt(move.from)
            ?: error("No piece on ${move.from.algebraic}")
        val captured = board.pieceAt(move.to) != null || move.isEnPassant

        val sb = StringBuilder()
        if (piece.type == PieceType.PAWN) {
            if (captured) {
                sb.append(move.from.fileChar)
                sb.append('x')
            }
            sb.append(move.to.algebraic)
            if (move.promotion != null) {
                sb.append('=')
                sb.append(pieceLetter(move.promotion))
            }
        } else {
            sb.append(pieceLetter(piece.type))
            val sameTypePeers = board.legalMoves().filter { candidate ->
                candidate.from != move.from &&
                    candidate.to == move.to &&
                    board.pieceAt(candidate.from)?.type == piece.type
            }
            if (sameTypePeers.isNotEmpty()) {
                val fileConflict = sameTypePeers.any { it.from.file == move.from.file }
                val rankConflict = sameTypePeers.any { it.from.rank == move.from.rank }
                when {
                    !fileConflict -> sb.append(move.from.fileChar)
                    !rankConflict -> sb.append(move.from.rankChar)
                    else -> sb.append(move.from.algebraic)
                }
            }
            if (captured) sb.append('x')
            sb.append(move.to.algebraic)
        }

        sb.append(checkOrMateSuffix(board, move))
        return sb.toString()
    }

    fun parseSan(board: ChessBoard, rawSan: String): MoveResolution {
        val cleaned = rawSan.trim()
            .replace("0-0-0", "O-O-O")
            .replace("0-0", "O-O")
            .replace("o-o-o", "O-O-O")
            .replace("o-o", "O-O")
            .trimEnd('+', '#', '!', '?')
        if (cleaned.isEmpty()) return MoveResolution.Invalid

        val legal = board.legalMoves()
        if (cleaned == "O-O") {
            return legal.firstOrNull { it.isCastleKingSide }
                ?.let { MoveResolution.Resolved(it) } ?: MoveResolution.Invalid
        }
        if (cleaned == "O-O-O") {
            return legal.firstOrNull { it.isCastleQueenSide }
                ?.let { MoveResolution.Resolved(it) } ?: MoveResolution.Invalid
        }

        // Exact SAN string match shortcut (after stripping +/#)
        val exactBySan = legal.filter {
            toSan(board, it).trimEnd('+', '#') == cleaned
        }
        if (exactBySan.size == 1) return MoveResolution.Resolved(exactBySan.first())

        // Parse components manually (supports omitted disambiguation to detect ambiguity)
        var s = cleaned
        var promotion: PieceType? = null
        val eqIdx = s.indexOf('=')
        if (eqIdx >= 0) {
            val promoPart = s.substring(eqIdx + 1)
            if (promoPart.length != 1) return MoveResolution.Invalid
            promotion = parsePromotionLetter(promoPart[0]) ?: return MoveResolution.Invalid
            s = s.substring(0, eqIdx)
        } else if (s.length >= 3 && s.last() in charArrayOf('Q', 'R', 'B', 'N', 'q', 'r', 'b', 'n') &&
            s[s.length - 2] in '1'..'8' && s[s.length - 3] in 'a'..'h'
        ) {
            promotion = parsePromotionLetter(s.last())
            s = s.dropLast(1)
        }

        s = s.replace("x", "").replace(":", "")
        if (s.length < 2) return MoveResolution.Invalid

        val targetSq = Square.parse(s.takeLast(2)) ?: return MoveResolution.Invalid
        val prefix = s.dropLast(2)

        val pieceType: PieceType
        val hints: String
        if (prefix.isNotEmpty() && prefix[0] in charArrayOf('K', 'Q', 'R', 'B', 'N')) {
            pieceType = when (prefix[0]) {
                'K' -> PieceType.KING
                'Q' -> PieceType.QUEEN
                'R' -> PieceType.ROOK
                'B' -> PieceType.BISHOP
                'N' -> PieceType.KNIGHT
                else -> return MoveResolution.Invalid
            }
            hints = prefix.substring(1)
        } else {
            pieceType = PieceType.PAWN
            hints = prefix
        }

        var fromFileHint: Int? = null
        var fromRankHint: Int? = null
        for (ch in hints) {
            when (ch) {
                in 'a'..'h' -> {
                    if (fromFileHint != null) return MoveResolution.Invalid
                    fromFileHint = ch - 'a'
                }
                in '1'..'8' -> {
                    if (fromRankHint != null) return MoveResolution.Invalid
                    fromRankHint = ch - '1'
                }
                else -> return MoveResolution.Invalid
            }
        }

        return resolveMoveQuery(
            board = board,
            pieceType = pieceType,
            targetSquare = targetSq,
            fromFileHint = fromFileHint,
            fromRankHint = fromRankHint,
            promotion = promotion
        )
    }

    /**
     * Resuelve una jugada a partir de criterios parciales (ideal para SAN o entrada por voz),
     * reportando explícitamente si la jugada resulta ambigua entre varias piezas legales.
     */
    fun resolveMoveQuery(
        board: ChessBoard,
        pieceType: PieceType?,
        targetSquare: Square,
        fromFileHint: Int? = null,
        fromRankHint: Int? = null,
        promotion: PieceType? = null
    ): MoveResolution {
        val candidates = board.legalMoves().filter { move ->
            val piece = board.pieceAt(move.from) ?: return@filter false
            (pieceType == null || piece.type == pieceType) &&
                move.to == targetSquare &&
                (fromFileHint == null || move.from.file == fromFileHint) &&
                (fromRankHint == null || move.from.rank == fromRankHint) &&
                (promotion == null || move.promotion == promotion)
        }
        return when (candidates.size) {
            0 -> MoveResolution.Invalid
            1 -> MoveResolution.Resolved(candidates.first())
            else -> MoveResolution.Ambiguous(candidates)
        }
    }

    private fun checkOrMateSuffix(board: ChessBoard, move: Move): String {
        val next = board.copy()
        if (!next.makeMove(move)) return ""
        val inCheck = next.inCheck(next.sideToMove)
        if (!inCheck) return ""
        return if (next.legalMoves().isEmpty()) "#" else "+"
    }

    private fun pieceLetter(type: PieceType): Char = when (type) {
        PieceType.KNIGHT -> 'N'
        PieceType.BISHOP -> 'B'
        PieceType.ROOK -> 'R'
        PieceType.QUEEN -> 'Q'
        PieceType.KING -> 'K'
        PieceType.PAWN -> error("Pawns have no SAN piece letter")
    }

    private fun parsePromotionLetter(ch: Char): PieceType? = when (ch.uppercaseChar()) {
        'Q' -> PieceType.QUEEN
        'R' -> PieceType.ROOK
        'B' -> PieceType.BISHOP
        'N' -> PieceType.KNIGHT
        else -> null
    }
}
