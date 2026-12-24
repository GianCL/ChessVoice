package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random

/**
 * Capa 1 (200–650 Elo orientativos): selector humanizado ligero en Kotlin puro.
 *
 * Diseñado específicamente para niños y principiantes reales sin recurrir a movimientos
 * puramente aleatorios ni a repeticiones incoherentes:
 * - Evaluación estática 1-ply sin búsqueda de quietud completa.
 * - Miopía táctica gradual configurable (`CaptureOversightPct`, `RecaptureCheckPct`).
 * - Reconocimiento realista de mates en 1 y desarrollo básico de piezas en apertura.
 * - Penalización explícita contra idas y vueltas repetitivas sin propósito.
 * - Muestreo Softmax acotado sobre las 12 jugadas más plausibles (`TempCp`).
 * - Latencia típica < 3 ms en cualquier teléfono Android 8+ sin cargar motores nativos.
 */
class HumanizedBeginnerEngine(
    private val random: Random = Random.Default
) : ChessEngineGateway {

    override val engineId: String = HUMANIZED_BEGINNER_ID
    override val engineDisplayName: String = "Motor educativo humanizado (Kotlin)"

    override suspend fun evaluatePosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine> {
        val board = ChessBoard.fromFen(fen).getOrThrow()
        val legal = board.legalMoves()
        if (legal.isEmpty()) return emptyList()
        if (legal.size == 1) {
            val only = legal.first()
            return listOf(
                EvaluatedLine(
                    pvIndex = 1,
                    move = only,
                    centipawns = 0,
                    mateIn = null,
                    principalVariationUci = listOf(only.toUci()),
                    engineId = engineId,
                    searchDepth = 1
                )
            )
        }

        val tempCp = (config.uciOptions["TempCp"]?.toDoubleOrNull() ?: 120.0).coerceIn(20.0, 400.0)
        val oversightProb = (config.uciOptions["CaptureOversightPct"]?.toDoubleOrNull() ?: 15.0).coerceIn(0.0, 90.0) / 100.0
        val recaptureProb = (config.uciOptions["RecaptureCheckPct"]?.toDoubleOrNull() ?: 60.0).coerceIn(0.0, 100.0) / 100.0
        val captureBonus = (config.uciOptions["CaptureBiasCp"]?.toDoubleOrNull() ?: 0.0).coerceIn(-60.0, 80.0)
        val styleBias = config.uciOptions["StyleBias"] ?: "balanced"

        val side = board.sideToMove
        val moveCount = config.historyUci.size
        val ownLastMoveUci = if (config.historyUci.size >= 2) config.historyUci[config.historyUci.size - 2] else null
        val enemyKingSq = findKingSquare(board, side.opposite)

        val scored = ArrayList<Pair<Move, Double>>(legal.size)
        for (mv in legal) {
            val victim = board.pieceAt(mv.to)
            val mover = board.pieceAt(mv.from)
            val isCapture = victim != null || mv.isEnPassant
            val next = board.copy()
            next.makeMove(mv)

            val oppLegal = next.legalMoves()
            if (oppLegal.isEmpty()) {
                if (next.inCheck(side.opposite)) {
                    // Mate en 1: detectado con alta probabilidad incluso por principiantes
                    if (random.nextDouble() > oversightProb * 0.45) {
                        return listOf(
                            EvaluatedLine(
                                pvIndex = 1,
                                move = mv,
                                centipawns = null,
                                mateIn = 1,
                                principalVariationUci = listOf(mv.toUci()),
                                engineId = engineId,
                                searchDepth = 1
                            )
                        )
                    }
                    scored.add(mv to 420.0)
                } else {
                    // Evitar ahogar cuando vamos claramente ganando
                    val matDiff = staticMaterialAndCenter(board, side)
                    scored.add(mv to if (matDiff > 200) -350.0 else 0.0)
                }
                continue
            }

            var score = staticMaterialAndCenter(next, side).toDouble()

            // Miopía táctica en capturas (principiantes 300-400 omiten a veces capturas ganadoras)
            if (isCapture) {
                if (random.nextDouble() < oversightProb) {
                    score -= 220.0
                } else {
                    score += captureBonus
                }
            }

            // Revisión probabilística de si la casilla destino queda atacada por el rival
            if (random.nextDouble() < recaptureProb && mover != null) {
                val attackedByEnemy = oppLegal.any { it.to == mv.to }
                if (attackedByEnemy) {
                    // Comprobar si la pieza rival más barata que captura vale menos o si la casilla no está defendida
                    val cheapestAttacker = oppLegal
                        .filter { it.to == mv.to }
                        .minOfOrNull { next.pieceAt(it.from)?.let { p -> pieceVal(p.type) } ?: 900 }
                        ?: 900
                    val movedVal = pieceVal(mover.type)
                    if (cheapestAttacker < movedVal) {
                        score -= (movedVal - cheapestAttacker * 0.25) * 0.80
                    } else {
                        score -= movedVal * 0.68
                    }
                }
            }

            // Desarrollo natural en apertura (caballos, alfiles, enroque)
            if (moveCount <= 14 && mover != null) {
                val homeRank = if (side == Color.WHITE) 0 else 7
                if ((mover.type == PieceType.KNIGHT || mover.type == PieceType.BISHOP) &&
                    mv.from.rank == homeRank && mv.to.rank != homeRank
                ) {
                    score += 22.0
                }
                if (mv.isCastleKingSide || mv.isCastleQueenSide) {
                    score += 38.0
                }
            }

            // Sesgo suave de personalidad infantil/principiante
            when (styleBias) {
                "curious" -> {
                    // Dani Sol (300): disfruta mover peones centrales y piezas menores adelante
                    if (mover?.type == PieceType.PAWN && mv.to.file in 2..5) score += 12.0
                }
                "cheerful" -> {
                    // Mía Luz (400): prefiere alfiles activos y enroque seguro
                    if (mover?.type == PieceType.BISHOP) score += 16.0
                    if (mv.isCastleKingSide || mv.isCastleQueenSide) score += 18.0
                }
                "brave" -> {
                    // Hugo Rey (500): le gustan los saltos de caballo, jaques y acercarse al rey rival
                    if (mover?.type == PieceType.KNIGHT) score += 16.0
                    if (next.inCheck(side.opposite)) score += 24.0
                    if (enemyKingSq != null && chebyshev(mv.to, enemyKingSq) <= 2) score += 15.0
                }
                "materialist" -> {
                    // Nora Alba (650): protege piezas y valora capturas seguras
                    if (isCapture && !oppLegal.any { it.to == mv.to }) score += 32.0
                }
            }

            // Penalización anti-repetición / anti-vaivén incoherente (evita mover la misma pieza ida y vuelta)
            if (ownLastMoveUci != null && ownLastMoveUci.length >= 4) {
                val prevFrom = ownLastMoveUci.substring(0, 2)
                val prevTo = ownLastMoveUci.substring(2, 4)
                val curUci = mv.toUci()
                if (curUci.startsWith(prevTo) && curUci.substring(2, 4) == prevFrom) {
                    score -= 85.0
                }
            }

            scored.add(mv to score)
        }

        scored.sortByDescending { it.second }
        val topK = scored.take(12)
        val maxS = topK.first().second
        val weights = topK.map { (_, s) -> exp(((s - maxS) / tempCp).coerceAtLeast(-12.0)) }
        val total = weights.sum()
        val chosenIdx = if (total <= 0.0 || total.isNaN()) {
            0
        } else {
            var roll = random.nextDouble() * total
            var idx = 0
            for (i in topK.indices) {
                roll -= weights[i]
                if (roll <= 0.0) {
                    idx = i
                    break
                }
            }
            idx
        }

        val ordered = listOf(topK[chosenIdx]) + topK.filterIndexed { i, _ -> i != chosenIdx }
        val requestedPv = config.multiPv.coerceIn(1, ordered.size)
        return ordered.take(requestedPv).mapIndexed { idx, (mv, sc) ->
            EvaluatedLine(
                pvIndex = idx + 1,
                move = mv,
                centipawns = sc.toInt(),
                mateIn = null,
                principalVariationUci = listOf(mv.toUci()),
                engineId = engineId,
                searchDepth = 1
            )
        }
    }

    override fun stopSearch() = Unit
    override fun close() = Unit

    private fun staticMaterialAndCenter(board: ChessBoard, perspective: Color): Int {
        var score = 0
        for (idx in 0 until 64) {
            val p = board.pieceAt(idx) ?: continue
            val v = pieceVal(p.type) + if (p.type != PieceType.KING) CENTER_BONUS[idx] else 0
            if (p.color == perspective) score += v else score -= v
        }
        return score
    }

    private fun pieceVal(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 100
        PieceType.KNIGHT -> 320
        PieceType.BISHOP -> 330
        PieceType.ROOK -> 500
        PieceType.QUEEN -> 900
        PieceType.KING -> 0
    }

    private fun findKingSquare(board: ChessBoard, color: Color): Square? {
        for (idx in 0 until 64) {
            val p = board.pieceAt(idx)
            if (p != null && p.color == color && p.type == PieceType.KING) return Square(idx)
        }
        return null
    }

    private fun chebyshev(a: Square, b: Square): Int = maxOf(abs(a.file - b.file), abs(a.rank - b.rank))

    companion object {
        private val CENTER_BONUS = intArrayOf(
            0,  0,  0,  0,  0,  0,  0,  0,
            5, 10, 10,  5,  5, 10, 10,  5,
            5, 12, 20, 22, 22, 20, 12,  5,
            5, 12, 24, 32, 32, 24, 12,  5,
            5, 12, 24, 32, 32, 24, 12,  5,
            5, 12, 20, 22, 22, 20, 12,  5,
            5, 10, 10,  5,  5, 10, 10,  5,
            0,  0,  0,  0,  0,  0,  0,  0
        )
    }
}
