package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.engine.ChessEngineGateway
import com.chessvoice.core.engine.EvaluatedLine
import com.chessvoice.core.engine.HUMANIZED_BEGINNER_ID
import com.chessvoice.core.engine.RODENT_ID
import com.chessvoice.core.engine.STOCKFISH_ID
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

        internal fun pieceCp(type: PieceType): Int = when (type) {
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
    private val random: Random = Random.Default,
    private val openingRepository: OpeningRepertoireRepository? = null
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
            remainingTimeMs = remainingTimeMs,
            initialFen = fen,
            baseMoveTimeMs = 550L,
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
        hashMb: Int = 32,
        initialFen: String = ChessBoard.INITIAL_FEN,
        remainingTimeMs: Long? = null
    ): PersonalityDecision {
        val board = ChessBoard.fromFen(fen).getOrThrow()
        val legal = board.legalMoves()
        require(legal.isNotEmpty()) { "No hay jugadas legales en la posición actual" }

        // 1. Consulta opcional al repertorio de aperturas de la personalidad (SQLite o libro integrado)
        val bookPick = if (initialFen == ChessBoard.INITIAL_FEN &&
            (uciHistory.isNotEmpty() || fen == initialFen)
        ) trySelectOpeningBookMove(board, uciHistory, profile, legal) else null
        if (bookPick != null) {
            return PersonalityDecision(
                move = bookPick.move,
                fromOpeningBook = true,
                evaluatedCentipawns = null,
                mateIn = null,
                sourceId = "book:${bookPick.bookId}",
                openingEco = bookPick.eco
            )
        }

        // 2. Evaluación MultiPV con el motor configurado para la personalidad
        val searchConfig = profile.toEngineSearchConfig(
            baseMoveTimeMs = baseMoveTimeMs,
            threads = threads,
            hashMb = hashMb,
            remainingTimeMs = remainingTimeMs
        ).copy(initialFen = initialFen, historyUci = uciHistory.toList())
        val lines = engineGateway.evaluatePosition(fen, searchConfig).filter { it.move in legal }
        check(lines.isNotEmpty()) { "El motor no proporcionó candidatas legales" }

        val chosenLine = selectStyledLine(board, lines, profile, random)
        return PersonalityDecision(
            move = chosenLine.move,
            fromOpeningBook = false,
            evaluatedCentipawns = chosenLine.centipawns,
            mateIn = chosenLine.mateIn,
            sourceId = chosenLine.engineId ?: engineGateway.engineId
        )
    }

    fun selectStyledLine(
        board: ChessBoard,
        lines: List<EvaluatedLine>,
        profile: PersonalityProfile,
        rng: Random = random
    ): EvaluatedLine {
        val distinct = lines.sortedBy { it.pvIndex }.distinctBy { it.move }
        val anchor = distinct.first()
        if (anchor.engineId == HUMANIZED_BEGINNER_ID) return anchor
        if (distinct.size == 1 || (anchor.centipawns == null && anchor.mateIn == null)) return anchor
        val scored = distinct.filter { it.centipawns != null || it.mateIn != null }
        val safe = scored.filter { (it.mateIn ?: 0) >= 0 }.ifEmpty { scored }
        val reference = if (anchor in safe) anchor else safe.maxBy { effectiveCp(it) }
        if (reference.mateIn != null) return reference

        // Native UCI engine already chose a handicap move (Stockfish UCI_Elo/Skill or Rodent UCI_Elo >= 800).
        // Only consider stylistic substitutes of similar value without sampling a second independent handicap.
        // For sub-800 beginners (Rodent floor is 800), keep controlled Softmax noise active.
        val limited = when (reference.engineId) {
            STOCKFISH_ID -> profile.uciEloLimit != null || profile.skillLevel < 20
            RODENT_ID -> profile.targetElo >= 800 && profile.uciEloLimit != null
            else -> false
        }
        if (!limited && profile.targetElo >= 1100) {
            safe.filter { (it.mateIn ?: 0) > 0 }.minByOrNull { it.mateIn!! }?.let { return it }
        }
        val margin = profile.maxStyleEvalDropCp.coerceAtLeast(0).toDouble()
        val best = safe.maxOf { effectiveCp(it) }
        val styledCandidates = safe.filter { line ->
            if (limited) abs(effectiveCp(reference) - effectiveCp(line)) <= minOf(30.0, margin)
            else best - effectiveCp(line) <= margin
        }.map { line ->
            val bonus = computeStyleAdjustmentCp(board, line, profile).coerceIn(-margin, margin)
            val quality = if (limited) -abs(effectiveCp(reference) - effectiveCp(line)) else effectiveCp(line)
            line to quality + bonus
        }.sortedByDescending { it.second }

        if (limited || profile.humanNoiseCp <= 0) {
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

        // A lower-value attacker alone does not establish a sacrifice.
        val exchange = exchangeEvidence(board, line)
        if (exchange == ExchangeEvidence.MATERIAL_INVESTMENT) {
            bonus += 26.0 * sac + 16.0 * tac - 30.0 * def
        } else if (exchange == ExchangeEvidence.EVEN_TRADE) {
            bonus += 14.0 * def + 10.0 * pos - 14.0 * aggr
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
        if (f.isQueenTrade && exchange == ExchangeEvidence.EVEN_TRADE) {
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

    private data class BookPick(val move: Move, val bookId: String, val eco: String?)

    private fun trySelectOpeningBookMove(
        board: ChessBoard,
        uciHistory: List<String>,
        profile: PersonalityProfile,
        legal: List<Move>
    ): BookPick? {
        if (uciHistory.size >= profile.maxOpeningBookPlies) return null
        val legalByUci = legal.associateBy { it.toUci() }

        // 1) Repositorio SQLite / abierto (pesos por color, transposiciones, ECO y profundidad)
        val repoCandidates = openingRepository
            ?.findCandidates(profile, board, uciHistory)
            .orEmpty()
            .filter { it.uci.lowercase() in legalByUci && it.weight > 0 }
        if (repoCandidates.isNotEmpty()) {
            val weights = repoCandidates.associate { it.uci.lowercase() to it.weight }
            val chosenUci = OpeningPreferences.choose(weights, random) ?: return null
            val chosenEntry = repoCandidates.first { it.uci.equals(chosenUci, ignoreCase = true) }
            val move = legalByUci[chosenUci] ?: return null
            return BookPick(move = move, bookId = chosenEntry.bookId, eco = chosenEntry.eco)
        }

        // 2) Respaldo en catálogo integrado o libros personalizados
        val bookId = profile.openingBookIdFor(board.sideToMove) ?: return null
        val book = catalog.findOpeningBook(bookId) ?: return null
        val weights = OpeningPreferences.choices(book, board, uciHistory, profile.id)
            .filterKeys { it.lowercase() in legalByUci }
        val move = OpeningPreferences.choose(weights, random)?.let { legalByUci[it.lowercase()] } ?: return null
        return BookPick(move = move, bookId = book.id, eco = null)
    }

    private fun effectiveCp(line: EvaluatedLine): Double = when {
        line.mateIn != null -> if (line.mateIn!! > 0) 25_000.0 - line.mateIn!! * 50.0 else -25_000.0 - line.mateIn!! * 50.0
        line.centipawns != null -> line.centipawns!!.toDouble()
        else -> 0.0
    }

    internal enum class ExchangeEvidence { NONE, EVEN_TRADE, MATERIAL_INVESTMENT }

    /** Short, legal PV on the contested square. A material investment is only
     * eligible for a bonus after the independent score filter above. */
    internal fun exchangeEvidence(board: ChessBoard, line: EvaluatedLine): ExchangeEvidence {
        val pv = line.principalVariationUci
        if (pv.size < 2 || pv.first() != line.move.toUci()) return ExchangeEvidence.NONE
        val copy = board.copy()
        var balance = 0
        for ((i, uci) in pv.take(4).withIndex()) {
            val move = copy.legalMoves().firstOrNull { it.toUci() == uci } ?: return ExchangeEvidence.NONE
            val captured = copy.pieceAt(move.to)
            if (i > 0 && (move.to != line.move.to || captured == null)) {
                if (i == 1) return ExchangeEvidence.NONE
                break
            }
            if (move.promotion != null) return ExchangeEvidence.NONE
            val gain = if (move.isEnPassant) 100 else captured?.let { MoveStyleFeatures.pieceCp(it.type) } ?: 0
            balance += if (i % 2 == 0) gain else -gain
            copy.makeMove(move)
        }
        return when {
            balance <= -100 -> ExchangeEvidence.MATERIAL_INVESTMENT
            abs(balance) <= 40 -> ExchangeEvidence.EVEN_TRADE
            else -> ExchangeEvidence.NONE
        }
    }
}
