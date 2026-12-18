package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.engine.ChessEngineGateway
import com.chessvoice.core.engine.EvaluatedLine
import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random

/**
 * Rasgos ajedrecísticos observables de una jugada sobre la posición real del tablero.
 */
data class MoveStyleFeatures(
    val givesCheck: Boolean,
    val isCapture: Boolean,
    val capturedValueCp: Int,
    val isPromotion: Boolean,
    val isCastling: Boolean,
    val advancesIntoEnemyHalf: Boolean,
    val attacksEnemyKingZone: Boolean,
    val isQueenTrade: Boolean,
    val controlsCenter: Boolean,
    val developsMinorPiece: Boolean,
    val createsDoubledPawn: Boolean,
    val movesRookToSeventhOrCenterFile: Boolean,
    val leavesMovedPieceAttackedByLesserPiece: Boolean
) {
    companion object {
        private val CENTER_SQUARES = setOf(
            Square.of(3, 3), Square.of(4, 3), // d4, e4
            Square.of(3, 4), Square.of(4, 4)  // d5, e5
        )
        private val EXTENDED_CENTER = setOf(
            Square.of(2, 2), Square.of(3, 2), Square.of(4, 2), Square.of(5, 2),
            Square.of(2, 3), Square.of(3, 3), Square.of(4, 3), Square.of(5, 3),
            Square.of(2, 4), Square.of(3, 4), Square.of(4, 4), Square.of(5, 4),
            Square.of(2, 5), Square.of(3, 5), Square.of(4, 5), Square.of(5, 5)
        )

        fun analyze(boardBefore: ChessBoard, move: Move): MoveStyleFeatures {
            val mover = boardBefore.pieceAt(move.from)
            val moverColor = mover?.color ?: boardBefore.sideToMove
            val victim = boardBefore.pieceAt(move.to)
            val isCapture = victim != null || move.isEnPassant
            val capturedValue = when {
                victim != null -> pieceCp(victim.type)
                move.isEnPassant -> 100
                else -> 0
            }

            val after = boardBefore.copy()
            after.makeMove(move)

            val enemyColor = moverColor.opposite
            val givesCheck = after.inCheck(enemyColor)

            val enemyKingSq = findKingSquare(after, enemyColor)
            val attacksEnemyKingZone = enemyKingSq != null &&
                chebyshevDistance(move.to, enemyKingSq) <= 2

            val advancesIntoEnemyHalf = if (moverColor == Color.WHITE) {
                move.to.rank >= 4 && move.to.rank > move.from.rank
            } else {
                move.to.rank <= 3 && move.to.rank < move.from.rank
            }

            val isQueenTrade = mover?.type == PieceType.QUEEN && victim?.type == PieceType.QUEEN

            val controlsCenter = move.to in CENTER_SQUARES ||
                (mover?.type != PieceType.KING && move.to in EXTENDED_CENTER)

            val homeRank = if (moverColor == Color.WHITE) 0 else 7
            val developsMinorPiece = (mover?.type == PieceType.KNIGHT || mover?.type == PieceType.BISHOP) &&
                move.from.rank == homeRank && move.to.rank != homeRank

            val createsDoubledPawn = mover?.type == PieceType.PAWN && isCapture &&
                countPawnsOnFile(after, moverColor, move.to.file) >= 2

            val seventhRank = if (moverColor == Color.WHITE) 6 else 1
            val movesRookToSeventhOrCenterFile = mover?.type == PieceType.ROOK &&
                (move.to.rank == seventhRank || move.to.file in 2..5)

            // Detecta si la jugada entra en una casilla donde puede ser capturada por pieza enemiga de menor valor
            val moverVal = mover?.let { pieceCp(it.type) } ?: 0
            val enemyReplies = after.legalMoves()
            val attackedByLesser = enemyReplies.any { reply ->
                reply.to == move.to &&
                    (after.pieceAt(reply.from)?.let { pieceCp(it.type) } ?: 9999) < moverVal
            }

            return MoveStyleFeatures(
                givesCheck = givesCheck,
                isCapture = isCapture,
                capturedValueCp = capturedValue,
                isPromotion = move.promotion != null,
                isCastling = move.isCastleKingSide || move.isCastleQueenSide,
                advancesIntoEnemyHalf = advancesIntoEnemyHalf,
                attacksEnemyKingZone = attacksEnemyKingZone,
                isQueenTrade = isQueenTrade,
                controlsCenter = controlsCenter,
                developsMinorPiece = developsMinorPiece,
                createsDoubledPawn = createsDoubledPawn,
                movesRookToSeventhOrCenterFile = movesRookToSeventhOrCenterFile,
                leavesMovedPieceAttackedByLesserPiece = attackedByLesser
            )
        }

        private fun findKingSquare(board: ChessBoard, color: Color): Square? {
            for (idx in 0..63) {
                val p = board.pieceAt(idx)
                if (p != null && p.color == color && p.type == PieceType.KING) {
                    return Square(idx)
                }
            }
            return null
        }

        private fun countPawnsOnFile(board: ChessBoard, color: Color, file: Int): Int {
            var count = 0
            for (rank in 0..7) {
                val p = board.pieceAt(Square.of(file, rank))
                if (p != null && p.color == color && p.type == PieceType.PAWN) count++
            }
            return count
        }

        private fun chebyshevDistance(a: Square, b: Square): Int =
            maxOf(abs(a.file - b.file), abs(a.rank - b.rank))

        private fun pieceCp(type: PieceType): Int = when (type) {
            PieceType.PAWN -> 100
            PieceType.KNIGHT -> 320
            PieceType.BISHOP -> 330
            PieceType.ROOK -> 500
            PieceType.QUEEN -> 900
            PieceType.KING -> 10000
        }
    }
}

/**
 * Selector de jugadas por personalidad apoyado en MultiPV del motor (Stockfish o respaldo).
 * Diferencia realmente estilos (ataque, defensa, táctica, posicional, etc.) sobre rasgos reales
 * del tablero manteniendo límites estrictos de calidad según el ELO objetivo.
 */
class EngineBackedPersonalitySelector(
    private val engineGateway: ChessEngineGateway,
    private val catalog: PersonalityCatalog = BuiltInPersonalities,
    private val random: Random = Random.Default
) : PersonalityMoveSelector {

    override suspend fun chooseMove(
        fen: String,
        legalMoves: List<Move>,
        profile: PersonalityProfile,
        remainingTimeMs: Long?
    ): Move {
        return chooseMoveWithDetails(
            fen = fen,
            uciHistory = emptyList(),
            profile = profile,
            baseMoveTimeMs = computeTimeBudget(remainingTimeMs, 550L),
            threads = 2,
            hashMb = 32
        ).move
    }

    suspend fun chooseMoveWithDetails(
        fen: String,
        uciHistory: List<String>,
        profile: PersonalityProfile,
        baseMoveTimeMs: Long = 550L,
        threads: Int = 2,
        hashMb: Int = 32
    ): PersonalityDecision {
        val board = ChessBoard.fromFen(fen).getOrThrow()
        val legal = board.legalMoves()
        require(legal.isNotEmpty()) { "No hay jugadas legales en la posición actual" }

        // 1. Consulta opcional al repertorio de aperturas de la personalidad
        val bookMove = trySelectOpeningBookMove(board, uciHistory, profile)
        if (bookMove != null) {
            return PersonalityDecision(
                move = bookMove,
                fromOpeningBook = true,
                evaluatedCentipawns = null,
                mateIn = null
            )
        }

        // 2. Evaluación MultiPV con el motor configurado para la personalidad
        val searchConfig = profile.toEngineSearchConfig(
            baseMoveTimeMs = baseMoveTimeMs,
            threads = threads,
            hashMb = hashMb
        )
        val lines = engineGateway.evaluatePosition(fen, searchConfig)
        if (lines.isEmpty()) {
            return PersonalityDecision(legal.first(), false, null, null)
        }

        val chosenLine = selectStyledLine(board, lines, profile, random)
        return PersonalityDecision(
            move = chosenLine.move,
            fromOpeningBook = false,
            evaluatedCentipawns = chosenLine.centipawns,
            mateIn = chosenLine.mateIn
        )
    }

    fun selectStyledLine(
        board: ChessBoard,
        lines: List<EvaluatedLine>,
        profile: PersonalityProfile,
        rng: Random = random
    ): EvaluatedLine {
        val distinct = lines.distinctBy { it.move }.sortedBy { it.pvIndex }
        if (distinct.size == 1) return distinct.first()

        // Si existe un mate forzado a favor y la personalidad no es Principiante, jugarlo directamente
        val bestMateForUs = distinct.firstOrNull { (it.mateIn ?: 0) > 0 }
        if (bestMateForUs != null && profile.targetElo >= 1100) {
            return bestMateForUs
        }

        val rawScores = distinct.map { effectiveCp(it) }
        val topEngineCp = rawScores.max()

        // Aplicar sesgo estilístico real acotado por maxStyleEvalDropCp
        val styledCandidates = distinct.mapIndexed { idx, line ->
            val engineCp = rawScores[idx]
            val styleDelta = computeStyleAdjustmentCp(board, line, profile)
            val boundedStyle = styleDelta.coerceIn(
                -profile.maxStyleEvalDropCp.toDouble(),
                profile.maxStyleEvalDropCp.toDouble()
            )
            // No permitir que el estilo convierta una jugada perdedora grave en candidata para perfiles >= 1400
            val evalDrop = topEngineCp - engineCp
            val allowedByStrength = profile.targetElo < 1100 || evalDrop <= (profile.maxStyleEvalDropCp * 1.4)
            val composite = if (allowedByStrength) {
                engineCp + boundedStyle
            } else {
                engineCp - 500.0
            }
            line to composite
        }.sortedByDescending { it.second }

        if (profile.humanNoiseCp <= 0) {
            return styledCandidates.first().first
        }

        // Muestreo Softmax controlado con ruido humano realista
        val bestComposite = styledCandidates.first().second
        val temp = profile.humanNoiseCp.toDouble().coerceAtLeast(1.0)
        val weights = styledCandidates.map { (_, score) ->
            val delta = (score - bestComposite).coerceAtMost(0.0)
            exp(delta / temp)
        }
        val total = weights.sum()
        if (total <= 0.0 || total.isNaN()) return styledCandidates.first().first

        var roll = rng.nextDouble() * total
        for (i in styledCandidates.indices) {
            roll -= weights[i]
            if (roll <= 0.0) return styledCandidates[i].first
        }
        return styledCandidates.first().first
    }

    internal fun computeStyleAdjustmentCp(
        board: ChessBoard,
        line: EvaluatedLine,
        profile: PersonalityProfile
    ): Double {
        val f = MoveStyleFeatures.analyze(board, line.move)
        val aggr = (profile.aggression - 50) / 50.0          // -1.0 .. +1.0
        val def = (profile.defense - 50) / 50.0              // -1.0 .. +1.0
        val sac = (profile.sacrificeWillingness - 50) / 50.0 // -1.0 .. +1.0
        val pos = (profile.positionalBias - 50) / 50.0       // -1.0 .. +1.0
        val tac = (profile.tacticalBias - 50) / 50.0         // -1.0 .. +1.0

        var bonus = 0.0

        // Ataque / iniciativa
        if (f.givesCheck) {
            bonus += 32.0 * aggr + 24.0 * tac - 10.0 * def
        }
        if (f.attacksEnemyKingZone) {
            bonus += 35.0 * aggr + 15.0 * tac
        }
        if (f.advancesIntoEnemyHalf) {
            bonus += 18.0 * aggr - 8.0 * def
        }

        // Sacrificio / táctica aguda
        if (f.leavesMovedPieceAttackedByLesserPiece) {
            bonus += 26.0 * sac + 16.0 * tac - 30.0 * def
        }
        if (f.isCapture) {
            bonus += 14.0 * tac + 8.0 * aggr
        }
        if (f.isPromotion) {
            bonus += 20.0 * tac + 15.0 * aggr
        }

        // Defensa / seguridad / simplificación
        if (f.isCastling) {
            bonus += 42.0 * def + 18.0 * pos - 6.0 * aggr
        }
        if (f.isQueenTrade) {
            bonus += 34.0 * def + 12.0 * pos - 28.0 * aggr
        }

        // Posicional / estrategia
        if (f.controlsCenter) {
            bonus += 26.0 * pos + 8.0 * def
        }
        if (f.developsMinorPiece) {
            bonus += 24.0 * pos + 14.0 * def
        }
        if (f.movesRookToSeventhOrCenterFile) {
            bonus += 22.0 * pos + 10.0 * tac
        }
        if (f.createsDoubledPawn) {
            bonus -= 22.0 * pos + 14.0 * def
        }

        // Desprecio de tablas (drawContempt): si evaluación ~ 0.00 y hay alto contempt, preferir jugadas más agudas
        val cp = line.centipawns
        if (cp != null && abs(cp) <= 25 && profile.drawContempt != 0) {
            val sharpMove = f.givesCheck || f.isCapture || f.attacksEnemyKingZone
            bonus += if (sharpMove) profile.drawContempt * 0.45 else -profile.drawContempt * 0.25
        }

        return bonus
    }

    private fun trySelectOpeningBookMove(
        board: ChessBoard,
        uciHistory: List<String>,
        profile: PersonalityProfile
    ): Move? {
        if (uciHistory.size > 10) return null
        val book = catalog.findOpeningBook(profile.openingBookId) ?: return null
        val key = uciHistory.joinToString(" ").trim()
        val preferredUcis = book.movesByHistoryKey[key] ?: return null
        val legalByUci = board.legalMoves().associateBy { it.toUci() }
        val legalBookMoves = preferredUcis.mapNotNull { legalByUci[it.lowercase()] }
        if (legalBookMoves.isEmpty()) return null
        return legalBookMoves[random.nextInt(legalBookMoves.size)]
    }

    private fun effectiveCp(line: EvaluatedLine): Double = when {
        line.mateIn != null -> if (line.mateIn!! > 0) 25_000.0 - line.mateIn!! * 50.0 else -25_000.0 - line.mateIn!! * 50.0
        line.centipawns != null -> line.centipawns!!.toDouble()
        else -> 0.0
    }

    private fun computeTimeBudget(remainingTimeMs: Long?, defaultMs: Long): Long {
        if (remainingTimeMs == null) return defaultMs
        return (remainingTimeMs / 25L).coerceIn(150L, defaultMs.coerceAtLeast(900L))
    }
}
