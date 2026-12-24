package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Piece
import com.chessvoice.core.chess.PieceType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.random.Random

/**
 * Motor local puro en Kotlin (Alpha-Beta + ordenamiento MVV-LVA + tablas pieza-casilla).
 * Sirve como respaldo inmediato si un dispositivo no logra cargar JNI o durante pruebas JVM.
 */
class LocalAlphaBetaEngine(
    private val random: Random = Random.Default,
    private val nanoTime: () -> Long = System::nanoTime
) : ChessEngineGateway {

    override val engineId: String = KOTLIN_ENGINE_ID
    override val engineDisplayName: String = "Motor local Kotlin (respaldo)"

    private val stopRequested = AtomicBoolean(false)

    override suspend fun evaluatePosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine> {
        stopRequested.set(false)
        val board = ChessBoard.fromFen(fen).getOrThrow()
        val legal = board.legalMoves()
        if (legal.isEmpty()) return emptyList()

        val depth = (config.depthLimit ?: 3).coerceIn(1, 4)
        val quiesceMaxPly = (config.uciOptions["QuiesceMaxPly"]?.toIntOrNull() ?: 0).coerceIn(0, 2)
        val ownLastMoveUci = if (config.historyUci.size >= 2) config.historyUci[config.historyUci.size - 2] else null
        val deadline = config.moveTimeMs?.let {
            nanoTime() + it.coerceIn(1, Long.MAX_VALUE / 1_000_000L) * 1_000_000L
        }
        var scored = arrayListOf<Pair<Move, Int>>()
        val ordered = orderMoves(board, legal)
        // Compare only scores from a complete iteration. A partial tree is not an exact score.
        for (iteration in 1..depth) {
            val nextScores = ArrayList<Pair<Move, Int>>(legal.size)
            for (move in ordered) {
                currentCoroutineContext().ensureActive()
                if (stopRequested.get()) return emptyList()
                if (expired(deadline)) break
                val next = board.copy()
                next.makeMove(move)
                var score = -(negamax(next, iteration - 1, -INF, INF, 1, deadline, quiesceMaxPly) ?: break)
                // Penalización ligera anti-vaivén si la jugada simplemente deshace nuestro turno anterior
                if (ownLastMoveUci != null && ownLastMoveUci.length >= 4 && score in -400..400) {
                    val u = move.toUci()
                    if (u.startsWith(ownLastMoveUci.substring(2, 4)) &&
                        u.substring(2, 4) == ownLastMoveUci.substring(0, 2)
                    ) {
                        score -= 35
                    }
                }
                nextScores.add(move to score)
            }
            if (nextScores.size != legal.size) break
            scored = nextScores
        }
        if (stopRequested.get()) return emptyList()
        if (scored.isEmpty()) {
            val move = ordered.first()
            return listOf(EvaluatedLine(1, move, null, null,
                principalVariationUci = listOf(move.toUci()), engineId = engineId))
        }

        scored.sortByDescending { it.second }

        val requestedPv = config.multiPv.coerceIn(1, scored.size)
        val lines = scored.take(requestedPv).mapIndexed { idx, (move, cp) ->
            val mateIn = when {
                cp >= MATE_SCORE - 100 -> ((MATE_SCORE - cp + 1) / 2).coerceAtLeast(1)
                cp <= -MATE_SCORE + 100 -> -((MATE_SCORE + cp + 1) / 2).coerceAtLeast(1)
                else -> null
            }
            EvaluatedLine(
                pvIndex = idx + 1,
                move = move,
                centipawns = if (mateIn == null) cp else null,
                mateIn = mateIn,
                principalVariationUci = listOf(move.toUci()),
                engineId = engineId
            )
        }

        // Si el nivel solicita aleatoriedad controlada entre top-N jugadas razonables, reordenar suavemente si no hay mate forzado
        if (config.skillLevel != null && config.skillLevel <= 4 && lines.size > 1 && lines.first().mateIn == null) {
            val bestCp = lines.first().centipawns ?: 0
            val acceptable = lines.filter { (it.centipawns ?: -INF) >= bestCp - 120 }
            if (acceptable.size > 1) {
                val chosen = acceptable[random.nextInt(acceptable.size)]
                val reordered = listOf(chosen.copy(pvIndex = 1)) +
                    lines.filter { it.move != chosen.move }.mapIndexed { i, l -> l.copy(pvIndex = i + 2) }
                return reordered
            }
        }

        return lines
    }

    override fun stopSearch() {
        stopRequested.set(true)
    }

    override fun close() {
        stopRequested.set(true)
    }

    private fun expired(deadline: Long?) = deadline != null && nanoTime() - deadline >= 0L

    private suspend fun negamax(
        board: ChessBoard,
        depth: Int,
        alpha: Int,
        beta: Int,
        ply: Int,
        deadline: Long?,
        quiesceMaxPly: Int
    ): Int? {
        currentCoroutineContext().ensureActive()
        if (stopRequested.get() || expired(deadline)) return null

        val legal = board.legalMoves()
        if (legal.isEmpty()) {
            return if (board.inCheck(board.sideToMove)) -(MATE_SCORE - ply) else 0
        }
        if (depth <= 0) {
            return if (quiesceMaxPly > 0) {
                quiesce(board, alpha, beta, quiesceMaxPly, deadline)
            } else {
                evaluateStatic(board)
            }
        }

        var localAlpha = alpha
        var best = -INF
        for (move in orderMoves(board, legal)) {
            val next = board.copy()
            next.makeMove(move)
            val score = -(negamax(next, depth - 1, -beta, -localAlpha, ply + 1, deadline, quiesceMaxPly) ?: return null)
            if (score > best) best = score
            if (score > localAlpha) localAlpha = score
            if (localAlpha >= beta) break
        }
        return best
    }

    /** Búsqueda selectiva acotada de capturas (máx. 1–2 plies) para el rango 700–1300 Elo. */
    private suspend fun quiesce(
        board: ChessBoard,
        alpha: Int,
        beta: Int,
        remainingPly: Int,
        deadline: Long?
    ): Int? {
        currentCoroutineContext().ensureActive()
        if (stopRequested.get() || expired(deadline)) return null

        val standPat = evaluateStatic(board)
        if (standPat >= beta) return beta
        var localAlpha = max(alpha, standPat)
        if (remainingPly <= 0) return localAlpha

        val captures = board.legalMoves().filter {
            board.pieceAt(it.to) != null || it.isEnPassant || it.promotion != null
        }
        if (captures.isEmpty()) return localAlpha

        for (move in orderMoves(board, captures)) {
            val next = board.copy()
            next.makeMove(move)
            val score = -(quiesce(next, -beta, -localAlpha, remainingPly - 1, deadline) ?: return null)
            if (score >= beta) return beta
            if (score > localAlpha) localAlpha = score
        }
        return localAlpha
    }

    private fun orderMoves(board: ChessBoard, moves: List<Move>): List<Move> {
        return moves.sortedByDescending { move ->
            var score = 0
            val victim = board.pieceAt(move.to)
            val attacker = board.pieceAt(move.from)
            if (victim != null) {
                score += pieceValue(victim.type) * 10 - (attacker?.let { pieceValue(it.type) } ?: 0)
            } else if (move.isEnPassant) {
                score += 900
            }
            if (move.promotion != null) {
                score += pieceValue(move.promotion!!)
            }
            if (move.isCastleKingSide || move.isCastleQueenSide) {
                score += 60
            }
            score
        }
    }

    private fun evaluateStatic(board: ChessBoard): Int {
        var whiteScore = 0
        var blackScore = 0
        for (idx in 0..63) {
            val piece = board.pieceAt(idx) ?: continue
            val value = pieceValue(piece.type) + pstBonus(piece, idx)
            if (piece.color == Color.WHITE) whiteScore += value else blackScore += value
        }
        val perspective = whiteScore - blackScore
        return if (board.sideToMove == Color.WHITE) perspective else -perspective
    }

    private fun pieceValue(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 100
        PieceType.KNIGHT -> 320
        PieceType.BISHOP -> 330
        PieceType.ROOK -> 500
        PieceType.QUEEN -> 900
        PieceType.KING -> 0
    }

    private fun pstBonus(piece: Piece, idx: Int): Int {
        val file = idx and 7
        val rank = idx ushr 3
        val r = if (piece.color == Color.WHITE) rank else 7 - rank
        val centerFile = 3 - kotlin.math.abs(file * 2 - 7) / 2
        val centerRank = 3 - kotlin.math.abs(r * 2 - 7) / 2
        return when (piece.type) {
            PieceType.PAWN -> r * 8 + centerFile * 4
            PieceType.KNIGHT -> (centerFile + centerRank) * 10
            PieceType.BISHOP -> (centerFile + centerRank) * 6
            PieceType.ROOK -> if (r == 6) 20 else 0
            PieceType.QUEEN -> (centerFile + centerRank) * 3
            PieceType.KING -> if (r == 0 && (file <= 2 || file >= 6)) 18 else 0
        }
    }

    private companion object {
        const val INF = 1_000_000
        const val MATE_SCORE = 100_000
    }
}
