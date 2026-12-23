package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Piece
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Entrada individual decodificada desde un libro de aperturas estándar Polyglot `.bin`.
 */
data class PolyglotEntry(
    val key: Long,
    val moveUci: String,
    val weight: Int,
    val learn: Int
)

/**
 * Lector ligero y puro en Kotlin del formato oficial **Polyglot `.bin`** (AUT-CHESSVOICE-16):
 * - Calcula el hash Zobrist estándar de 64 bits usando [PolyglotZobristKeys.RANDOM_64] (781 claves).
 * - Incluye regla oficial de *en passant* Polyglot: solo XOR de columna si existe peón atacante legal adyacente.
 * - Realiza búsqueda binaria O(log n) sobre el buffer en memoria sin asignaciones por entrada.
 * - Convierte automáticamente los enroques codificados al estilo Polyglot (`e1h1`→`e1g1`, `e1a1`→`e1c1`, etc.).
 */
class PolyglotBookReader(
    val bookId: String,
    private val data: ByteArray
) {
    val entryCount: Int = data.size / ENTRY_SIZE

    init {
        require(data.size % ENTRY_SIZE == 0) {
            "Archivo Polyglot inválido ($bookId): tamaño ${data.size} no es múltiplo de $ENTRY_SIZE bytes"
        }
    }

    fun findEntries(board: ChessBoard): List<PolyglotEntry> {
        if (entryCount == 0) return emptyList()
        val key = computePolyglotKey(board)
        val firstIdx = lowerBound(key)
        if (firstIdx < 0 || firstIdx >= entryCount) return emptyList()

        val legalUcis = board.legalMoves().mapTo(HashSet()) { it.toUci() }
        val results = mutableListOf<PolyglotEntry>()
        var idx = firstIdx
        while (idx < entryCount) {
            val offset = idx * ENTRY_SIZE
            val entryKey = readLongBE(offset)
            if (entryKey != key) break
            val rawMove = readUShortBE(offset + 8)
            val weight = readUShortBE(offset + 10)
            val learn = readIntBE(offset + 12)
            val uci = decodePolyglotMove(rawMove, board)
            if (uci != null && weight > 0 && uci in legalUcis) {
                results.add(PolyglotEntry(entryKey, uci, weight, learn))
            }
            idx++
        }
        return results.sortedByDescending { it.weight }
    }

    fun findWeightedMoves(board: ChessBoard, maxCandidates: Int = 8): List<WeightedOpeningMove> =
        findEntries(board)
            .take(maxCandidates)
            .map { WeightedOpeningMove(uci = it.moveUci, weight = it.weight, eco = null, bookId = bookId) }

    private fun lowerBound(targetKey: Long): Int {
        var lo = 0
        var hi = entryCount
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            val midKey = readLongBE(mid * ENTRY_SIZE)
            if (compareUnsigned(midKey, targetKey) < 0) {
                lo = mid + 1
            } else {
                hi = mid
            }
        }
        return if (lo < entryCount && readLongBE(lo * ENTRY_SIZE) == targetKey) lo else -1
    }

    private fun readLongBE(offset: Int): Long =
        ((data[offset].toLong() and 0xFFL) shl 56) or
            ((data[offset + 1].toLong() and 0xFFL) shl 48) or
            ((data[offset + 2].toLong() and 0xFFL) shl 40) or
            ((data[offset + 3].toLong() and 0xFFL) shl 32) or
            ((data[offset + 4].toLong() and 0xFFL) shl 24) or
            ((data[offset + 5].toLong() and 0xFFL) shl 16) or
            ((data[offset + 6].toLong() and 0xFFL) shl 8) or
            (data[offset + 7].toLong() and 0xFFL)

    private fun readUShortBE(offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

    private fun readIntBE(offset: Int): Int =
        ByteBuffer.wrap(data, offset, 4).order(ByteOrder.BIG_ENDIAN).int

    companion object {
        const val ENTRY_SIZE = 16

        private fun compareUnsigned(a: Long, b: Long): Int =
            java.lang.Long.compareUnsigned(a, b)

        /**
         * Calcula el hash Zobrist estándar de Polyglot de 64 bits para cualquier [ChessBoard].
         */
        fun computePolyglotKey(board: ChessBoard): Long {
            val keys = PolyglotZobristKeys.RANDOM_64
            var hash = 0L

            // 1. Piezas (índice Polyglot: BP=0, WP=1, BN=2, WN=3, BB=4, WB=5, BR=6, WR=7, BQ=8, WQ=9, BK=10, WK=11)
            for (sqIdx in 0 until 64) {
                val piece = board.pieceAt(sqIdx) ?: continue
                val polyPiece = polyglotPieceIndex(piece)
                val file = sqIdx and 7
                val rank = sqIdx ushr 3
                hash = hash xor keys[64 * polyPiece + 8 * rank + file]
            }

            // 2. Derechos de enroque (desde el FEN para coherencia exacta)
            val fenParts = board.toFen().split(' ')
            val castling = fenParts.getOrNull(2).orEmpty()
            if ('K' in castling) hash = hash xor keys[768]
            if ('Q' in castling) hash = hash xor keys[769]
            if ('k' in castling) hash = hash xor keys[770]
            if ('q' in castling) hash = hash xor keys[771]

            // 3. Columna al paso (estándar Polyglot: solo si existe peón enemigo adyacente)
            val epToken = fenParts.getOrNull(3).orEmpty()
            if (epToken.length == 2 && epToken[0] in 'a'..'h' && epToken[1] in '1'..'8') {
                val epFile = epToken[0] - 'a'
                val adjRank = if (board.sideToMove == Color.WHITE) 4 else 3
                val attacker = if (board.sideToMove == Color.WHITE) Piece.WHITE_PAWN else Piece.BLACK_PAWN
                val hasAdjacentAttacker =
                    (epFile > 0 && board.pieceAt(Square.of(epFile - 1, adjRank)) == attacker) ||
                        (epFile < 7 && board.pieceAt(Square.of(epFile + 1, adjRank)) == attacker)
                if (hasAdjacentAttacker) {
                    hash = hash xor keys[772 + epFile]
                }
            }

            // 4. Turno (blancas)
            if (board.sideToMove == Color.WHITE) {
                hash = hash xor keys[780]
            }
            return hash
        }

        private fun polyglotPieceIndex(piece: Piece): Int = when (piece) {
            Piece.BLACK_PAWN -> 0
            Piece.WHITE_PAWN -> 1
            Piece.BLACK_KNIGHT -> 2
            Piece.WHITE_KNIGHT -> 3
            Piece.BLACK_BISHOP -> 4
            Piece.WHITE_BISHOP -> 5
            Piece.BLACK_ROOK -> 6
            Piece.WHITE_ROOK -> 7
            Piece.BLACK_QUEEN -> 8
            Piece.WHITE_QUEEN -> 9
            Piece.BLACK_KING -> 10
            Piece.WHITE_KING -> 11
        }

        internal fun decodePolyglotMove(rawMove: Int, board: ChessBoard): String? {
            val toFile = rawMove and 7
            val toRank = (rawMove ushr 3) and 7
            val fromFile = (rawMove ushr 6) and 7
            val fromRank = (rawMove ushr 9) and 7
            val promoCode = (rawMove ushr 12) and 7

            val fromSq = Square.of(fromFile, fromRank)
            val piece = board.pieceAt(fromSq)
            // En Polyglot, los enroques se guardan como movimiento del rey hacia la torre
            val mappedTo = if (piece?.type == PieceType.KING) {
                when (fromSq.algebraic to Square.of(toFile, toRank).algebraic) {
                    "e1" to "h1" -> "g1"
                    "e1" to "a1" -> "c1"
                    "e8" to "h8" -> "g8"
                    "e8" to "a8" -> "c8"
                    else -> Square.of(toFile, toRank).algebraic
                }
            } else {
                Square.of(toFile, toRank).algebraic
            }
            val promoChar = when (promoCode) {
                1 -> "n"
                2 -> "b"
                3 -> "r"
                4 -> "q"
                else -> ""
            }
            return "${fromSq.algebraic}$mappedTo$promoChar"
        }
    }
}
