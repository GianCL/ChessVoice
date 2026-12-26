package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.SanCodec
import com.chessvoice.core.chess.Square
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp

/**
 * Clasificación de jugada estilo revisión profesional con símbolos y colores propios (AUT-CHESSVOICE-17).
 */
enum class MoveClassification(
    val symbol: String,
    val labelEs: String,
    val argbHex: Long,
    val pgnSymbol: String = ""
) {
    BRILLIANT("!!", "Brillante", 0xFF1BADA6L, "!!"),
    GREAT("!", "Gran jugada", 0xFF5C8BB0L, "!"),
    BEST("★", "Mejor", 0xFF81B64CL, ""),
    EXCELLENT("✓", "Excelente", 0xFF96BC4BL, ""),
    GOOD("○", "Buena", 0xFF96AF8BL, ""),
    BOOK("📖", "Libro", 0xFFA88865L, ""),
    INACCURACY("?!", "Imprecisión", 0xFFF7C631L, "?!"),
    MISTAKE("?", "Error", 0xFFE58F2AL, "?"),
    BLUNDER("??", "Error grave", 0xFFCA3431L, "??"),
    MISS("×", "Oportunidad perdida", 0xFFDB6F52L, "?")
}

/**
 * Resultado analizado de una semijugada individual (1-indexed `ply`).
 */
data class MoveReviewEntry(
    val ply: Int,
    val moveNumber: Int,
    val isWhite: Boolean,
    val san: String,
    val uci: String,
    val from: Square,
    val to: Square,
    val classification: MoveClassification,
    val evalBeforeCpWhite: Int?,
    val evalAfterCpWhite: Int?,
    val mateBeforeWhite: Int? = null,
    val mateAfterWhite: Int? = null,
    val winProbLoss: Double,
    val accuracyPercent: Double,
    val bestMoveSan: String? = null,
    val bestMoveUci: String? = null
)

/**
 * Momento crítico de la partida (mayores caídas de probabilidad de victoria).
 */
data class CriticalMoment(
    val ply: Int,
    val moveNumber: Int,
    val isWhite: Boolean,
    val san: String,
    val classification: MoveClassification,
    val bestMoveSan: String?,
    val winProbLoss: Double
)

/**
 * Resumen completo de revisión de partida.
 */
data class GameReviewSummary(
    val entries: List<MoveReviewEntry>,
    val whiteAccuracy: Double,
    val blackAccuracy: Double,
    val whiteCounts: Map<MoveClassification, Int>,
    val blackCounts: Map<MoveClassification, Int>,
    val evalPointsWhiteCp: List<Int>,
    val criticalMoments: List<CriticalMoment>,
    val openingEco: String = "",
    val openingName: String = ""
) {
    fun entryForPly(ply: Int): MoveReviewEntry? = entries.firstOrNull { it.ply == ply }
}

/**
 * Motor puro y determinista de revisión post-juego (AUT-CHESSVOICE-17):
 * - Curva de *Expected Points* (Win%) inspirada en Lichess/Chess.com.
 * - Precisión % por jugada y por bando garantizada en `0.0..100.0`.
 * - Detección de las 10 categorías (`!!`, `!`, `★`, `✓`, `○`, `📖`, `?!`, `?`, `??`, `×`).
 * - Exportación de PGN anotado con símbolos y comentarios `{Mejor: ...}`.
 * - Resumen hablado breve en español para **Reina (Supertonic 3 F1)**.
 */
object GameReviewAnalyzer {

    /**
     * Convierte una evaluación desde el punto de vista del jugador que mueve a probabilidad de
     * victoria en porcentaje (`0.0..100.0`).
     */
    fun winProbabilityPercent(cpMover: Int?, mateMover: Int? = null): Double {
        if (mateMover != null) {
            return if (mateMover > 0) 99.8 else 0.2
        }
        val cp = (cpMover ?: 0).coerceIn(-10_000, 10_000)
        // Fórmula pública de Win% de Lichess: 50 + 50 * (2 / (1 + exp(-0.00368208 * cp)) - 1)
        val raw = 50.0 + 50.0 * (2.0 / (1.0 + exp(-0.00368208 * cp)) - 1.0)
        return raw.coerceIn(0.0, 100.0)
    }

    /**
     * Cortes calibrados de pérdida de Expected Points (`AUT-89`):
     * `0.00` (`BEST`) / `<= 2.0` (`EXCELLENT`) / `<= 5.0` (`GOOD`) / `<= 10.0` (`INACCURACY`)
     * / `<= 20.0` (`MISTAKE`) / `> 20.0` (`BLUNDER`).
     */
    fun classifyByWinProbLoss(lossWp: Double): MoveClassification = when {
        lossWp <= 0.0 -> MoveClassification.BEST
        lossWp <= 2.0 -> MoveClassification.EXCELLENT
        lossWp <= 5.0 -> MoveClassification.GOOD
        lossWp <= 10.0 -> MoveClassification.INACCURACY
        lossWp <= 20.0 -> MoveClassification.MISTAKE
        else -> MoveClassification.BLUNDER
    }

    /**
     * Precisión porcentual para una pérdida de probabilidad de victoria (`lossWp >= 0`).
     */
    fun moveAccuracyPercent(winProbLoss: Double): Double {
        val loss = winProbLoss.coerceAtLeast(0.0)
        val raw = 103.1668 * exp(-0.04354 * loss) - 3.1669
        return raw.coerceIn(0.0, 100.0)
    }

    /**
     * Clasifica una única semijugada comparando la evaluación de Stockfish antes (`bestLineBefore`,
     * opcionalmente `secondLineBefore`) y después (`evalAfterFromMoverPerspective`).
     */
    fun classifyMove(
        boardBefore: ChessBoard,
        playedMove: Move,
        isBookMove: Boolean,
        bestLineBefore: EvaluatedLine?,
        secondLineBefore: EvaluatedLine?,
        evalAfterCpWhite: Int?,
        evalAfterMateWhite: Int?
    ): MoveReviewEntry {
        val moverIsWhite = boardBefore.sideToMove == Color.WHITE
        val sign = if (moverIsWhite) 1 else -1
        val san = SanCodec.toSan(boardBefore, playedMove)

        val beforeCpMover = bestLineBefore?.centipawns
        val beforeMateMover = bestLineBefore?.mateIn
        val afterCpMover = evalAfterCpWhite?.let { it * sign }
        val afterMateMover = evalAfterMateWhite?.let { it * sign }

        val evalBeforeCpWhite = beforeCpMover?.let { it * sign }
        val mateBeforeWhite = beforeMateMover?.let { it * sign }

        if (isBookMove) {
            return MoveReviewEntry(
                ply = 0,
                moveNumber = 1,
                isWhite = moverIsWhite,
                san = san,
                uci = playedMove.toUci(),
                from = playedMove.from,
                to = playedMove.to,
                classification = MoveClassification.BOOK,
                evalBeforeCpWhite = evalBeforeCpWhite,
                evalAfterCpWhite = evalAfterCpWhite,
                mateBeforeWhite = mateBeforeWhite,
                mateAfterWhite = evalAfterMateWhite,
                winProbLoss = 0.0,
                accuracyPercent = 100.0,
                bestMoveSan = bestLineBefore?.move?.let { SanCodec.toSan(boardBefore, it) },
                bestMoveUci = bestLineBefore?.move?.toUci()
            )
        }

        val wpBefore = winProbabilityPercent(beforeCpMover, beforeMateMover)
        val isExactBest = bestLineBefore?.move == playedMove
        val wpAfter = if (isExactBest) wpBefore else winProbabilityPercent(afterCpMover, afterMateMover)
        val lossWp = (wpBefore - wpAfter).coerceAtLeast(0.0)
        val acc = moveAccuracyPercent(lossWp)

        val bestMoveSan = bestLineBefore?.move?.let { SanCodec.toSan(boardBefore, it) }
        val bestMoveUci = bestLineBefore?.move?.toUci()

        // Detección de sacrificio de material (para categoría BRILLIANT)
        val isSacrifice = isMaterialSacrifice(boardBefore, playedMove)
        val secondWpBefore = secondLineBefore?.let { winProbabilityPercent(it.centipawns, it.mateIn) }
        val gapToSecond = if (secondWpBefore != null) (wpBefore - secondWpBefore).coerceAtLeast(0.0) else 0.0

        val missedForcedMate = beforeMateMover != null && beforeMateMover > 0 && (afterMateMover == null || afterMateMover < 0)
        val missedBigWin = wpBefore >= 72.0 && wpAfter in 40.0..66.0 && lossWp >= 14.0 && !isExactBest

        val classification = when {
            isExactBest && isSacrifice && wpAfter >= 55.0 -> MoveClassification.BRILLIANT
            isExactBest && gapToSecond >= 16.0 && wpBefore >= 45.0 -> MoveClassification.GREAT
            isExactBest -> MoveClassification.BEST
            missedForcedMate || missedBigWin -> MoveClassification.MISS
            else -> classifyByWinProbLoss(lossWp)
        }

        return MoveReviewEntry(
            ply = 0,
            moveNumber = 1,
            isWhite = moverIsWhite,
            san = san,
            uci = playedMove.toUci(),
            from = playedMove.from,
            to = playedMove.to,
            classification = classification,
            evalBeforeCpWhite = evalBeforeCpWhite,
            evalAfterCpWhite = evalAfterCpWhite,
            mateBeforeWhite = mateBeforeWhite,
            mateAfterWhite = evalAfterMateWhite,
            winProbLoss = lossWp,
            accuracyPercent = acc,
            bestMoveSan = if (!isExactBest) bestMoveSan else null,
            bestMoveUci = if (!isExactBest) bestMoveUci else null
        )
    }

    /**
     * Construye el resumen global (precisión %, contadores por categoría, curva de evaluación y momentos críticos).
     */
    fun summarizeReview(
        rawEntries: List<MoveReviewEntry>,
        openingEco: String = "",
        openingName: String = ""
    ): GameReviewSummary {
        val numbered = rawEntries.mapIndexed { idx, entry ->
            entry.copy(ply = idx + 1, moveNumber = (idx / 2) + 1)
        }
        val whiteEntries = numbered.filter { it.isWhite && it.classification != MoveClassification.BOOK }
        val blackEntries = numbered.filter { !it.isWhite && it.classification != MoveClassification.BOOK }

        val whiteAcc = if (whiteEntries.isEmpty()) 100.0 else whiteEntries.map { it.accuracyPercent }.average().coerceIn(0.0, 100.0)
        val blackAcc = if (blackEntries.isEmpty()) 100.0 else blackEntries.map { it.accuracyPercent }.average().coerceIn(0.0, 100.0)

        val whiteCounts = numbered.filter { it.isWhite }.groupingBy { it.classification }.eachCount()
        val blackCounts = numbered.filter { !it.isWhite }.groupingBy { it.classification }.eachCount()

        val evalPoints = mutableListOf(20) // Posición inicial ~ +0.20
        for (e in numbered) {
            val cp = when {
                e.mateAfterWhite != null -> if (e.mateAfterWhite > 0) 900 else -900
                e.evalAfterCpWhite != null -> e.evalAfterCpWhite.coerceIn(-900, 900)
                e.evalBeforeCpWhite != null -> e.evalBeforeCpWhite.coerceIn(-900, 900)
                else -> evalPoints.last()
            }
            evalPoints.add(cp)
        }

        val critical = numbered
            .filter {
                it.classification in setOf(
                    MoveClassification.BLUNDER,
                    MoveClassification.MISS,
                    MoveClassification.MISTAKE
                )
            }
            .sortedByDescending { it.winProbLoss }
            .take(3)
            .map {
                CriticalMoment(
                    ply = it.ply,
                    moveNumber = it.moveNumber,
                    isWhite = it.isWhite,
                    san = it.san,
                    classification = it.classification,
                    bestMoveSan = it.bestMoveSan,
                    winProbLoss = it.winProbLoss
                )
            }

        return GameReviewSummary(
            entries = numbered,
            whiteAccuracy = whiteAcc,
            blackAccuracy = blackAcc,
            whiteCounts = whiteCounts,
            blackCounts = blackCounts,
            evalPointsWhiteCp = evalPoints,
            criticalMoments = critical,
            openingEco = openingEco.trim().uppercase(),
            openingName = openingName.trim()
        )
    }

    /**
     * Exporta la partida en PGN anotado con símbolos (`!!`, `!`, `?!`, `?`, `??`) y sugerencia `{Mejor: ...}`.
     */
    fun exportAnnotatedPgn(
        title: String,
        whiteName: String,
        blackName: String,
        resultTag: String,
        summary: GameReviewSummary
    ): String {
        val sb = StringBuilder()
        sb.appendLine("[Event \"$title\"]")
        sb.appendLine("[White \"$whiteName\"]")
        sb.appendLine("[Black \"$blackName\"]")
        sb.appendLine("[Result \"$resultTag\"]")
        if (summary.openingEco.isNotBlank()) sb.appendLine("[ECO \"${summary.openingEco}\"]")
        if (summary.openingName.isNotBlank()) sb.appendLine("[Opening \"${summary.openingName}\"]")
        sb.appendLine(String.format(Locale.US, "[WhiteAccuracy \"%.1f%%\"]", summary.whiteAccuracy))
        sb.appendLine(String.format(Locale.US, "[BlackAccuracy \"%.1f%%\"]", summary.blackAccuracy))
        sb.appendLine()

        val tokens = mutableListOf<String>()
        for (entry in summary.entries) {
            if (entry.isWhite) tokens.add("${entry.moveNumber}.")
            val sym = entry.classification.pgnSymbol
            tokens.add("${entry.san}$sym")
            val shouldExplainBest = entry.classification in setOf(
                MoveClassification.INACCURACY,
                MoveClassification.MISTAKE,
                MoveClassification.BLUNDER,
                MoveClassification.MISS
            ) && !entry.bestMoveSan.isNullOrBlank()
            if (shouldExplainBest) {
                tokens.add("{${entry.classification.labelEs}. Mejor: ${entry.bestMoveSan}}")
            } else if (entry.classification == MoveClassification.BRILLIANT) {
                tokens.add("{Jugada brillante}")
            }
        }
        tokens.add(resultTag)
        sb.appendLine(tokens.joinToString(" "))
        return sb.toString().trim()
    }

    /**
     * Genera un resumen hablable breve y natural en español para lectura con **Supertonic 3 F1**.
     */
    fun buildVoiceSummaryEs(summary: GameReviewSummary): String {
        val wAcc = String.format(Locale.US, "%.0f", summary.whiteAccuracy)
        val bAcc = String.format(Locale.US, "%.0f", summary.blackAccuracy)
        val wBlunders = (summary.whiteCounts[MoveClassification.BLUNDER] ?: 0) + (summary.whiteCounts[MoveClassification.MISS] ?: 0)
        val bBlunders = (summary.blackCounts[MoveClassification.BLUNDER] ?: 0) + (summary.blackCounts[MoveClassification.MISS] ?: 0)
        val crit = summary.criticalMoments.firstOrNull()
        val critText = if (crit != null) {
            val side = if (crit.isWhite) "blancas" else "negras"
            val best = crit.bestMoveSan?.let { " La mejor era $it." } ?: ""
            " Momento crítico en la jugada ${crit.moveNumber} de $side con ${crit.san}.$best"
        } else {
            " No hubo errores graves en la partida."
        }
        val openingIntro = when {
            summary.openingName.isNotBlank() && summary.openingEco.isNotBlank() ->
                "Apertura: ${summary.openingName} (${summary.openingEco}). "
            summary.openingName.isNotBlank() ->
                "Apertura: ${summary.openingName}. "
            else -> ""
        }
        return "${openingIntro}Resumen de la partida. Precisión de blancas: $wAcc por ciento, con $wBlunders errores graves. " +
            "Negras: $bAcc por ciento, con $bBlunders errores graves.$critText"
    }

    private fun isMaterialSacrifice(boardBefore: ChessBoard, move: Move): Boolean {
        val mover = boardBefore.pieceAt(move.from) ?: return false
        if (mover.type == PieceType.PAWN || mover.type == PieceType.KING) return false
        val moverVal = pieceValueCp(mover.type)
        val victimVal = boardBefore.pieceAt(move.to)?.let { pieceValueCp(it.type) } ?: 0
        if (victimVal >= moverVal) return false
        val after = boardBefore.copy()
        if (!after.makeMove(move)) return false
        val attackers = after.legalMoves().filter { it.to == move.to }
        if (attackers.isEmpty()) return false
        val cheapestAttackerVal = attackers.minOf { atk ->
            after.pieceAt(atk.from)?.let { pieceValueCp(it.type) } ?: 9999
        }
        return cheapestAttackerVal < moverVal || victimVal == 0
    }

    private fun pieceValueCp(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 100
        PieceType.KNIGHT -> 320
        PieceType.BISHOP -> 330
        PieceType.ROOK -> 500
        PieceType.QUEEN -> 900
        PieceType.KING -> 10_000
    }
}
