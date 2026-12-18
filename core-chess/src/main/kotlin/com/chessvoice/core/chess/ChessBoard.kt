package com.chessvoice.core.chess

/**
 * Representación mutable rápida del tablero + generador legal completo y Perft.
 * Diseñado en Kotlin puro sin dependencias externas para validar reglas al 100 %.
 */
class ChessBoard private constructor(
    private val squares: Array<Piece?>,
    var sideToMove: Color,
    var castlingRights: Int,
    var enPassantIndex: Int,
    var halfMoveClock: Int,
    var fullMoveNumber: Int
) {
    data class UndoState(
        val move: Move,
        val movedPiece: Piece,
        val capturedPiece: Piece?,
        val prevCastlingRights: Int,
        val prevEnPassantIndex: Int,
        val prevHalfMoveClock: Int,
        val prevFullMoveNumber: Int,
        val prevPositionKey: String
    )

    private val positionHistoryCounts = LinkedHashMap<String, Int>()
    private val undoStack = ArrayList<UndoState>()

    init {
        recordPositionKey(computeRepetitionKey())
    }

    fun pieceAt(square: Square): Piece? = squares[square.index]

    fun pieceAt(index: Int): Piece? = squares[index]

    fun copy(): ChessBoard {
        val clone = ChessBoard(
            squares = squares.copyOf(),
            sideToMove = sideToMove,
            castlingRights = castlingRights,
            enPassantIndex = enPassantIndex,
            halfMoveClock = halfMoveClock,
            fullMoveNumber = fullMoveNumber
        )
        clone.positionHistoryCounts.clear()
        clone.positionHistoryCounts.putAll(this.positionHistoryCounts)
        clone.undoStack.addAll(this.undoStack)
        return clone
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()

    fun undoHistory(): List<UndoState> = undoStack.toList()

    fun toFen(): String = buildString {
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val piece = squares[(rank shl 3) or file]
                if (piece == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        append(empty)
                        empty = 0
                    }
                    append(piece.fenChar)
                }
            }
            if (empty > 0) append(empty)
            if (rank > 0) append('/')
        }
        append(' ')
        append(sideToMove.fenChar)
        append(' ')
        if (castlingRights == 0) {
            append('-')
        } else {
            if ((castlingRights and CASTLE_WK) != 0) append('K')
            if ((castlingRights and CASTLE_WQ) != 0) append('Q')
            if ((castlingRights and CASTLE_BK) != 0) append('k')
            if ((castlingRights and CASTLE_BQ) != 0) append('q')
        }
        append(' ')
        append(if (enPassantIndex >= 0) Square(enPassantIndex).algebraic else "-")
        append(' ')
        append(halfMoveClock)
        append(' ')
        append(fullMoveNumber)
    }

    fun computeRepetitionKey(): String = buildString {
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val piece = squares[(rank shl 3) or file]
                if (piece == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        append(empty)
                        empty = 0
                    }
                    append(piece.fenChar)
                }
            }
            if (empty > 0) append(empty)
            if (rank > 0) append('/')
        }
        append(' ')
        append(sideToMove.fenChar)
        append(' ')
        append(castlingRights)
        append(' ')
        // FIDE/PGN repetition only differentiates en-passant if an en-passant capture is actually legal
        val legalEp = if (enPassantIndex >= 0 && hasLegalEnPassantCapture()) enPassantIndex else -1
        append(legalEp)
    }

    fun inCheck(color: Color = sideToMove): Boolean {
        val kingSq = findKingIndex(color)
        if (kingSq < 0) return false
        return isSquareAttackedBy(kingSq, color.opposite)
    }

    fun legalMoves(): List<Move> {
        val pseudo = generatePseudoLegalMoves(sideToMove)
        val legal = ArrayList<Move>(pseudo.size)
        for (move in pseudo) {
            if (isPseudoMoveLegal(move)) {
                legal.add(move)
            }
        }
        return legal
    }

    fun legalMovesFrom(from: Square): List<Move> =
        legalMoves().filter { it.from == from }

    fun makeMove(move: Move): Boolean {
        val legal = legalMoves().firstOrNull { it == move } ?: return false
        makeMoveUnchecked(legal)
        return true
    }

    fun makeUciMove(uci: String): Move? {
        val norm = uci.trim().lowercase()
        val match = legalMoves().firstOrNull { it.toUci() == norm } ?: return null
        makeMoveUnchecked(match)
        return match
    }

    fun undoMove(): UndoState? {
        if (undoStack.isEmpty()) return null
        val currentKey = computeRepetitionKey()
        decrementPositionKey(currentKey)

        val state = undoStack.removeAt(undoStack.lastIndex)
        val move = state.move

        if (move.isCastleKingSide) {
            val rank = move.from.rank
            val rookFrom = Square.of(7, rank).index
            val rookTo = Square.of(5, rank).index
            squares[rookFrom] = squares[rookTo]
            squares[rookTo] = null
        } else if (move.isCastleQueenSide) {
            val rank = move.from.rank
            val rookFrom = Square.of(0, rank).index
            val rookTo = Square.of(3, rank).index
            squares[rookFrom] = squares[rookTo]
            squares[rookTo] = null
        }

        squares[move.from.index] = state.movedPiece
        if (move.isEnPassant) {
            squares[move.to.index] = null
            val capSq = Square.of(move.to.file, move.from.rank).index
            squares[capSq] = state.capturedPiece
        } else {
            squares[move.to.index] = state.capturedPiece
        }

        sideToMove = state.movedPiece.color
        castlingRights = state.prevCastlingRights
        enPassantIndex = state.prevEnPassantIndex
        halfMoveClock = state.prevHalfMoveClock
        fullMoveNumber = state.prevFullMoveNumber
        return state
    }

    fun gameStatus(): GameStatus {
        val moves = legalMoves()
        val check = inCheck(sideToMove)
        if (moves.isEmpty()) {
            return if (check) {
                GameStatus.Checkmate(sideToMove.opposite)
            } else {
                GameStatus.Stalemate
            }
        }
        if (halfMoveClock >= 100) {
            return GameStatus.DrawFiftyMoveRule
        }
        val repCount = positionHistoryCounts[computeRepetitionKey()] ?: 0
        if (repCount >= 3) {
            return GameStatus.DrawThreefoldRepetition
        }
        if (isInsufficientMaterial()) {
            return GameStatus.DrawInsufficientMaterial
        }
        return GameStatus.Ongoing(inCheck = check)
    }

    fun perft(depth: Int): Long {
        if (depth == 0) return 1L
        val moves = legalMoves()
        if (depth == 1) return moves.size.toLong()
        var nodes = 0L
        for (move in moves) {
            makeMoveUnchecked(move)
            nodes += perft(depth - 1)
            undoMove()
        }
        return nodes
    }

    private fun makeMoveUnchecked(move: Move) {
        val moving = squares[move.from.index]
            ?: error("Missing moving piece at ${move.from.algebraic}")
        val prevKey = computeRepetitionKey()
        val captured = if (move.isEnPassant) {
            val capIdx = Square.of(move.to.file, move.from.rank).index
            val cap = squares[capIdx]
            squares[capIdx] = null
            cap
        } else {
            squares[move.to.index]
        }

        undoStack.add(
            UndoState(
                move = move,
                movedPiece = moving,
                capturedPiece = captured,
                prevCastlingRights = castlingRights,
                prevEnPassantIndex = enPassantIndex,
                prevHalfMoveClock = halfMoveClock,
                prevFullMoveNumber = fullMoveNumber,
                prevPositionKey = prevKey
            )
        )

        squares[move.from.index] = null
        squares[move.to.index] = if (move.promotion != null) {
            Piece.of(moving.color, move.promotion)
        } else {
            moving
        }

        if (move.isCastleKingSide) {
            val rank = move.from.rank
            val rookFrom = Square.of(7, rank).index
            val rookTo = Square.of(5, rank).index
            squares[rookTo] = squares[rookFrom]
            squares[rookFrom] = null
        } else if (move.isCastleQueenSide) {
            val rank = move.from.rank
            val rookFrom = Square.of(0, rank).index
            val rookTo = Square.of(3, rank).index
            squares[rookTo] = squares[rookFrom]
            squares[rookFrom] = null
        }

        castlingRights = updatedCastlingRights(castlingRights, move.from.index, move.to.index)

        enPassantIndex = if (
            moving.type == PieceType.PAWN &&
            kotlin.math.abs(move.to.rank - move.from.rank) == 2
        ) {
            Square.of(move.from.file, (move.from.rank + move.to.rank) / 2).index
        } else {
            -1
        }

        halfMoveClock = if (moving.type == PieceType.PAWN || captured != null) 0 else halfMoveClock + 1
        if (sideToMove == Color.BLACK) {
            fullMoveNumber++
        }
        sideToMove = sideToMove.opposite
        recordPositionKey(computeRepetitionKey())
    }

    private fun isPseudoMoveLegal(move: Move): Boolean {
        val color = sideToMove
        val moving = squares[move.from.index] ?: return false
        val capturedIdx = if (move.isEnPassant) {
            Square.of(move.to.file, move.from.rank).index
        } else {
            move.to.index
        }
        val capturedPiece = squares[capturedIdx]

        // Apply temporary board mutation without touching clocks/history
        squares[move.from.index] = null
        if (move.isEnPassant) {
            squares[capturedIdx] = null
        }
        squares[move.to.index] = if (move.promotion != null) Piece.of(color, move.promotion) else moving

        val kingSafe = !inCheck(color)

        // Revert temporary mutation
        squares[move.to.index] = if (move.isEnPassant) null else capturedPiece
        if (move.isEnPassant) {
            squares[capturedIdx] = capturedPiece
        }
        squares[move.from.index] = moving
        return kingSafe
    }

    private fun hasLegalEnPassantCapture(): Boolean {
        if (enPassantIndex < 0) return false
        val epSq = Square(enPassantIndex)
        val pawnDir = if (sideToMove == Color.WHITE) 1 else -1
        val fromRank = epSq.rank - pawnDir
        if (fromRank !in 0..7) return false
        val ourPawn = Piece.of(sideToMove, PieceType.PAWN)
        for (df in intArrayOf(-1, 1)) {
            val f = epSq.file + df
            if (f !in 0..7) continue
            val fromSq = Square.of(f, fromRank)
            if (squares[fromSq.index] == ourPawn) {
                val epMove = Move(from = fromSq, to = epSq, isEnPassant = true)
                if (isPseudoMoveLegal(epMove)) return true
            }
        }
        return false
    }

    private fun generatePseudoLegalMoves(color: Color): List<Move> {
        val result = ArrayList<Move>(48)
        for (idx in 0..63) {
            val piece = squares[idx] ?: continue
            if (piece.color != color) continue
            val from = Square(idx)
            when (piece.type) {
                PieceType.PAWN -> addPawnMoves(from, color, result)
                PieceType.KNIGHT -> addJumpMoves(from, color, KNIGHT_DELTAS, result)
                PieceType.BISHOP -> addSliderMoves(from, color, BISHOP_DIRS, result)
                PieceType.ROOK -> addSliderMoves(from, color, ROOK_DIRS, result)
                PieceType.QUEEN -> addSliderMoves(from, color, QUEEN_DIRS, result)
                PieceType.KING -> {
                    addJumpMoves(from, color, KING_DELTAS, result)
                    addCastlingMoves(from, color, result)
                }
            }
        }
        return result
    }

    private fun addPawnMoves(from: Square, color: Color, out: MutableList<Move>) {
        val dir = if (color == Color.WHITE) 1 else -1
        val startRank = if (color == Color.WHITE) 1 else 6
        val promoRank = if (color == Color.WHITE) 7 else 0
        val nextRank = from.rank + dir
        if (nextRank !in 0..7) return

        // Single push
        val oneAhead = Square.of(from.file, nextRank)
        if (squares[oneAhead.index] == null) {
            if (nextRank == promoRank) {
                for (promo in PieceType.PROMOTION_OPTIONS) {
                    out.add(Move(from, oneAhead, promotion = promo))
                }
            } else {
                out.add(Move(from, oneAhead))
                // Double push
                if (from.rank == startRank) {
                    val twoAhead = Square.of(from.file, from.rank + 2 * dir)
                    if (squares[twoAhead.index] == null) {
                        out.add(Move(from, twoAhead))
                    }
                }
            }
        }

        // Captures and en passant
        for (df in intArrayOf(-1, 1)) {
            val nf = from.file + df
            if (nf !in 0..7) continue
            val target = Square.of(nf, nextRank)
            val occupant = squares[target.index]
            if (occupant != null && occupant.color != color) {
                if (nextRank == promoRank) {
                    for (promo in PieceType.PROMOTION_OPTIONS) {
                        out.add(Move(from, target, promotion = promo))
                    }
                } else {
                    out.add(Move(from, target))
                }
            } else if (target.index == enPassantIndex) {
                val capPawnIdx = Square.of(nf, from.rank).index
                val capPawn = squares[capPawnIdx]
                if (capPawn == Piece.of(color.opposite, PieceType.PAWN)) {
                    out.add(Move(from, target, isEnPassant = true))
                }
            }
        }
    }

    private fun addJumpMoves(
        from: Square,
        color: Color,
        deltas: Array<IntArray>,
        out: MutableList<Move>
    ) {
        for (d in deltas) {
            val nf = from.file + d[0]
            val nr = from.rank + d[1]
            if (nf !in 0..7 || nr !in 0..7) continue
            val target = Square.of(nf, nr)
            val occ = squares[target.index]
            if (occ == null || occ.color != color) {
                out.add(Move(from, target))
            }
        }
    }

    private fun addSliderMoves(
        from: Square,
        color: Color,
        dirs: Array<IntArray>,
        out: MutableList<Move>
    ) {
        for (d in dirs) {
            var nf = from.file + d[0]
            var nr = from.rank + d[1]
            while (nf in 0..7 && nr in 0..7) {
                val target = Square.of(nf, nr)
                val occ = squares[target.index]
                if (occ == null) {
                    out.add(Move(from, target))
                } else {
                    if (occ.color != color) {
                        out.add(Move(from, target))
                    }
                    break
                }
                nf += d[0]
                nr += d[1]
            }
        }
    }

    private fun addCastlingMoves(from: Square, color: Color, out: MutableList<Move>) {
        val rank = if (color == Color.WHITE) 0 else 7
        if (from != Square.of(4, rank)) return
        if (isSquareAttackedBy(from.index, color.opposite)) return

        val kRight = if (color == Color.WHITE) CASTLE_WK else CASTLE_BK
        val qRight = if (color == Color.WHITE) CASTLE_WQ else CASTLE_BQ
        val expectedRook = Piece.of(color, PieceType.ROOK)

        if ((castlingRights and kRight) != 0 && squares[Square.of(7, rank).index] == expectedRook) {
            val fSq = Square.of(5, rank)
            val gSq = Square.of(6, rank)
            if (squares[fSq.index] == null &&
                squares[gSq.index] == null &&
                !isSquareAttackedBy(fSq.index, color.opposite) &&
                !isSquareAttackedBy(gSq.index, color.opposite)
            ) {
                out.add(Move(from, gSq, isCastleKingSide = true))
            }
        }

        if ((castlingRights and qRight) != 0 && squares[Square.of(0, rank).index] == expectedRook) {
            val dSq = Square.of(3, rank)
            val cSq = Square.of(2, rank)
            val bSq = Square.of(1, rank)
            if (squares[dSq.index] == null &&
                squares[cSq.index] == null &&
                squares[bSq.index] == null &&
                !isSquareAttackedBy(dSq.index, color.opposite) &&
                !isSquareAttackedBy(cSq.index, color.opposite)
            ) {
                out.add(Move(from, cSq, isCastleQueenSide = true))
            }
        }
    }

    private fun findKingIndex(color: Color): Int {
        val king = Piece.of(color, PieceType.KING)
        for (i in 0..63) {
            if (squares[i] == king) return i
        }
        return -1
    }

    fun isSquareAttackedBy(sqIdx: Int, attacker: Color): Boolean {
        val sq = Square(sqIdx)
        val f = sq.file
        val r = sq.rank

        // Pawns
        val pawnAttackRank = if (attacker == Color.WHITE) r - 1 else r + 1
        if (pawnAttackRank in 0..7) {
            val enemyPawn = Piece.of(attacker, PieceType.PAWN)
            if (f - 1 >= 0 && squares[(pawnAttackRank shl 3) or (f - 1)] == enemyPawn) return true
            if (f + 1 <= 7 && squares[(pawnAttackRank shl 3) or (f + 1)] == enemyPawn) return true
        }

        // Knights
        val enemyKnight = Piece.of(attacker, PieceType.KNIGHT)
        for (d in KNIGHT_DELTAS) {
            val nf = f + d[0]
            val nr = r + d[1]
            if (nf in 0..7 && nr in 0..7 && squares[(nr shl 3) or nf] == enemyKnight) return true
        }

        // King
        val enemyKing = Piece.of(attacker, PieceType.KING)
        for (d in KING_DELTAS) {
            val nf = f + d[0]
            val nr = r + d[1]
            if (nf in 0..7 && nr in 0..7 && squares[(nr shl 3) or nf] == enemyKing) return true
        }

        // Diagonal sliders (Bishop / Queen)
        val enemyBishop = Piece.of(attacker, PieceType.BISHOP)
        val enemyQueen = Piece.of(attacker, PieceType.QUEEN)
        for (d in BISHOP_DIRS) {
            var nf = f + d[0]
            var nr = r + d[1]
            while (nf in 0..7 && nr in 0..7) {
                val occ = squares[(nr shl 3) or nf]
                if (occ != null) {
                    if (occ == enemyBishop || occ == enemyQueen) return true
                    break
                }
                nf += d[0]
                nr += d[1]
            }
        }

        // Orthogonal sliders (Rook / Queen)
        val enemyRook = Piece.of(attacker, PieceType.ROOK)
        for (d in ROOK_DIRS) {
            var nf = f + d[0]
            var nr = r + d[1]
            while (nf in 0..7 && nr in 0..7) {
                val occ = squares[(nr shl 3) or nf]
                if (occ != null) {
                    if (occ == enemyRook || occ == enemyQueen) return true
                    break
                }
                nf += d[0]
                nr += d[1]
            }
        }

        return false
    }

    private fun isInsufficientMaterial(): Boolean {
        val whiteNonKing = ArrayList<Pair<PieceType, Square>>()
        val blackNonKing = ArrayList<Pair<PieceType, Square>>()
        for (i in 0..63) {
            val p = squares[i] ?: continue
            if (p.type == PieceType.KING) continue
            val pair = p.type to Square(i)
            if (p.color == Color.WHITE) whiteNonKing.add(pair) else blackNonKing.add(pair)
        }
        val totalMinorsOrOther = whiteNonKing.size + blackNonKing.size
        if (totalMinorsOrOther == 0) return true // K vs K
        if (totalMinorsOrOther == 1) {
            val only = (whiteNonKing + blackNonKing).first().first
            return only == PieceType.BISHOP || only == PieceType.KNIGHT
        }
        if (whiteNonKing.size == 1 && blackNonKing.size == 1) {
            val w = whiteNonKing[0]
            val b = blackNonKing[0]
            if (w.first == PieceType.BISHOP && b.first == PieceType.BISHOP) {
                return w.second.isLightSquare == b.second.isLightSquare
            }
        }
        return false
    }

    private fun recordPositionKey(key: String) {
        positionHistoryCounts[key] = (positionHistoryCounts[key] ?: 0) + 1
    }

    private fun decrementPositionKey(key: String) {
        val count = positionHistoryCounts[key] ?: return
        if (count <= 1) positionHistoryCounts.remove(key) else positionHistoryCounts[key] = count - 1
    }

    companion object {
        const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        const val CASTLE_WK = 1
        const val CASTLE_WQ = 2
        const val CASTLE_BK = 4
        const val CASTLE_BQ = 8

        private val KNIGHT_DELTAS = arrayOf(
            intArrayOf(-2, -1), intArrayOf(-2, 1), intArrayOf(-1, -2), intArrayOf(-1, 2),
            intArrayOf(1, -2), intArrayOf(1, 2), intArrayOf(2, -1), intArrayOf(2, 1)
        )
        private val KING_DELTAS = arrayOf(
            intArrayOf(-1, -1), intArrayOf(0, -1), intArrayOf(1, -1),
            intArrayOf(-1, 0), intArrayOf(1, 0),
            intArrayOf(-1, 1), intArrayOf(0, 1), intArrayOf(1, 1)
        )
        private val BISHOP_DIRS = arrayOf(
            intArrayOf(-1, -1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(1, 1)
        )
        private val ROOK_DIRS = arrayOf(
            intArrayOf(0, -1), intArrayOf(-1, 0), intArrayOf(1, 0), intArrayOf(0, 1)
        )
        private val QUEEN_DIRS = BISHOP_DIRS + ROOK_DIRS

        private fun updatedCastlingRights(rights: Int, fromIdx: Int, toIdx: Int): Int {
            var next = rights
            if (fromIdx == 4 || toIdx == 4) next = next and (CASTLE_WK or CASTLE_WQ).inv()
            if (fromIdx == 60 || toIdx == 60) next = next and (CASTLE_BK or CASTLE_BQ).inv()
            if (fromIdx == 7 || toIdx == 7) next = next and CASTLE_WK.inv()
            if (fromIdx == 0 || toIdx == 0) next = next and CASTLE_WQ.inv()
            if (fromIdx == 63 || toIdx == 63) next = next and CASTLE_BK.inv()
            if (fromIdx == 56 || toIdx == 56) next = next and CASTLE_BQ.inv()
            return next
        }

        fun initial(): ChessBoard = fromFen(INITIAL_FEN).getOrThrow()

        fun fromFen(fen: String): Result<ChessBoard> = runCatching {
            val parts = fen.trim().split(Regex("\\s+"))
            require(parts.size in 4..6) { "FEN inválido: se esperan 4 a 6 campos." }

            val ranks = parts[0].split('/')
            require(ranks.size == 8) { "FEN inválido: deben existir 8 filas." }

            val squares = arrayOfNulls<Piece>(64)
            var whiteKings = 0
            var blackKings = 0

            for (rIndex in 0..7) {
                val rank = 7 - rIndex
                var file = 0
                for (ch in ranks[rIndex]) {
                    if (ch in '1'..'8') {
                        file += (ch - '0')
                    } else {
                        val piece = Piece.fromFenChar(ch)
                            ?: throw IllegalArgumentException("Pieza FEN desconocida: $ch")
                        require(file in 0..7) { "Fila FEN excede 8 columnas." }
                        squares[(rank shl 3) or file] = piece
                        if (piece == Piece.WHITE_KING) whiteKings++
                        if (piece == Piece.BLACK_KING) blackKings++
                        file++
                    }
                }
                require(file == 8) { "Fila FEN incompleta en rango ${rank + 1}." }
            }
            require(whiteKings == 1 && blackKings == 1) { "FEN inválido: debe haber exactamente 1 rey por bando." }

            val turn = when (parts[1]) {
                "w" -> Color.WHITE
                "b" -> Color.BLACK
                else -> throw IllegalArgumentException("Turno FEN inválido: ${parts[1]}")
            }

            var castling = 0
            if (parts[2] != "-") {
                for (ch in parts[2]) {
                    castling = when (ch) {
                        'K' -> castling or CASTLE_WK
                        'Q' -> castling or CASTLE_WQ
                        'k' -> castling or CASTLE_BK
                        'q' -> castling or CASTLE_BQ
                        else -> throw IllegalArgumentException("Derecho de enroque inválido: $ch")
                    }
                }
            }

            val epIndex = if (parts[3] == "-") {
                -1
            } else {
                val epSq = Square.parse(parts[3])
                    ?: throw IllegalArgumentException("Casilla al paso inválida: ${parts[3]}")
                epSq.index
            }

            val halfMove = if (parts.size >= 5) parts[4].toIntOrNull()?.takeIf { it >= 0 }
                ?: throw IllegalArgumentException("Reloj de 50 jugadas inválido: ${parts[4]}") else 0
            val fullMove = if (parts.size >= 6) parts[5].toIntOrNull()?.takeIf { it >= 1 }
                ?: throw IllegalArgumentException("Número de jugada inválido: ${parts[5]}") else 1

            val board = ChessBoard(
                squares = squares,
                sideToMove = turn,
                castlingRights = castling,
                enPassantIndex = epIndex,
                halfMoveClock = halfMove,
                fullMoveNumber = fullMove
            )
            // Opponent king cannot already be in check when it is sideToMove's turn
            require(!board.inCheck(turn.opposite)) { "FEN inválido: el rey que acaba de mover permanece en jaque." }
            board
        }
    }
}
