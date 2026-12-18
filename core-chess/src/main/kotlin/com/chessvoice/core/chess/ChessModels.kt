package com.chessvoice.core.chess

enum class Color {
    WHITE,
    BLACK;

    val opposite: Color
        get() = if (this == WHITE) BLACK else WHITE

    val fenChar: Char
        get() = if (this == WHITE) 'w' else 'b'
}

enum class PieceType(
    val sanLetter: Char?,
    val uciPromotionChar: Char?
) {
    PAWN(null, null),
    KNIGHT('N', 'n'),
    BISHOP('B', 'b'),
    ROOK('R', 'r'),
    QUEEN('Q', 'q'),
    KING('K', null);

    companion object {
        val PROMOTION_OPTIONS = listOf(QUEEN, ROOK, BISHOP, KNIGHT)
    }
}

enum class Piece(
    val color: Color,
    val type: PieceType,
    val fenChar: Char
) {
    WHITE_PAWN(Color.WHITE, PieceType.PAWN, 'P'),
    WHITE_KNIGHT(Color.WHITE, PieceType.KNIGHT, 'N'),
    WHITE_BISHOP(Color.WHITE, PieceType.BISHOP, 'B'),
    WHITE_ROOK(Color.WHITE, PieceType.ROOK, 'R'),
    WHITE_QUEEN(Color.WHITE, PieceType.QUEEN, 'Q'),
    WHITE_KING(Color.WHITE, PieceType.KING, 'K'),
    BLACK_PAWN(Color.BLACK, PieceType.PAWN, 'p'),
    BLACK_KNIGHT(Color.BLACK, PieceType.KNIGHT, 'n'),
    BLACK_BISHOP(Color.BLACK, PieceType.BISHOP, 'b'),
    BLACK_ROOK(Color.BLACK, PieceType.ROOK, 'r'),
    BLACK_QUEEN(Color.BLACK, PieceType.QUEEN, 'q'),
    BLACK_KING(Color.BLACK, PieceType.KING, 'k');

    companion object {
        fun of(color: Color, type: PieceType): Piece = when (color) {
            Color.WHITE -> when (type) {
                PieceType.PAWN -> WHITE_PAWN
                PieceType.KNIGHT -> WHITE_KNIGHT
                PieceType.BISHOP -> WHITE_BISHOP
                PieceType.ROOK -> WHITE_ROOK
                PieceType.QUEEN -> WHITE_QUEEN
                PieceType.KING -> WHITE_KING
            }
            Color.BLACK -> when (type) {
                PieceType.PAWN -> BLACK_PAWN
                PieceType.KNIGHT -> BLACK_KNIGHT
                PieceType.BISHOP -> BLACK_BISHOP
                PieceType.ROOK -> BLACK_ROOK
                PieceType.QUEEN -> BLACK_QUEEN
                PieceType.KING -> BLACK_KING
            }
        }

        fun fromFenChar(ch: Char): Piece? = entries.firstOrNull { it.fenChar == ch }
    }
}

@JvmInline
value class Square(val index: Int) {
    init {
        require(index in 0..63) { "Invalid square index: $index" }
    }

    val file: Int get() = index and 7
    val rank: Int get() = index ushr 3
    val fileChar: Char get() = ('a' + file)
    val rankChar: Char get() = ('1' + rank)
    val algebraic: String get() = "$fileChar$rankChar"
    val isLightSquare: Boolean get() = ((file + rank) and 1) != 0

    companion object {
        fun of(file: Int, rank: Int): Square {
            require(file in 0..7 && rank in 0..7) { "Invalid coords: $file,$rank" }
            return Square((rank shl 3) or file)
        }

        fun parse(text: String): Square? {
            val s = text.trim()
            if (s.length != 2) return null
            val f = s[0].lowercaseChar() - 'a'
            val r = s[1] - '1'
            if (f !in 0..7 || r !in 0..7) return null
            return of(f, r)
        }
    }
}

data class Move(
    val from: Square,
    val to: Square,
    val promotion: PieceType? = null,
    val isEnPassant: Boolean = false,
    val isCastleKingSide: Boolean = false,
    val isCastleQueenSide: Boolean = false
) {
    fun toUci(): String = buildString {
        append(from.algebraic)
        append(to.algebraic)
        promotion?.uciPromotionChar?.let { append(it) }
    }
}

sealed interface GameStatus {
    data class Ongoing(val inCheck: Boolean) : GameStatus
    data class Checkmate(val winner: Color) : GameStatus
    data object Stalemate : GameStatus
    data object DrawFiftyMoveRule : GameStatus
    data object DrawThreefoldRepetition : GameStatus
    data object DrawInsufficientMaterial : GameStatus

    val isGameOver: Boolean
        get() = this !is Ongoing
}

sealed interface MoveResolution {
    data class Resolved(val move: Move) : MoveResolution
    data class Ambiguous(val candidates: List<Move>) : MoveResolution
    data object Invalid : MoveResolution
}
