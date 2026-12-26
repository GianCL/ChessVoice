package com.chessvoice.app.core.tactics

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.data.PlayerMistakeRecord
import com.chessvoice.core.data.PlayerMistakeTacticsStore
import com.chessvoice.core.engine.MoveClassification
import com.chessvoice.core.engine.MoveReviewEntry
import java.security.MessageDigest

/**
 * Convierte errores reales (`??`, `?`, `×`) detectados por `GameReviewAnalyzer` en ejercicios
 * tácticos locales para la categoría **«Partidas de jugadores»** (`AUT-91`).
 */
object PlayerMistakeExtractor {

    private val MISTAKE_CLASSES: Set<MoveClassification> = setOf(
        MoveClassification.BLUNDER,
        MoveClassification.MISTAKE,
        MoveClassification.MISS
    )

    fun extractFromReview(
        startingFen: String,
        movesUci: List<String>,
        entries: List<MoveReviewEntry>,
        gameTitle: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<PlayerMistakeRecord> {
        val board = ChessBoard.fromFen(startingFen).getOrElse { ChessBoard.initial() }
        val byPly = entries.associateBy { it.ply }
        val out = mutableListOf<PlayerMistakeRecord>()

        for (i in movesUci.indices) {
            val ply = i + 1
            val fenBefore = board.toFen()
            val reviewEntry = byPly[ply]
            val rawBest = reviewEntry?.bestMoveUci?.trim().orEmpty()
            if (reviewEntry != null &&
                reviewEntry.classification in MISTAKE_CLASSES &&
                rawBest.length >= 4
            ) {
                val bestUci = rawBest.lowercase()
                val isLegalBest = board.legalMoves().any { it.toUci().equals(bestUci, ignoreCase = true) }
                if (isLegalBest) {
                    val digest = shortHash(PlayerMistakeTacticsStore.dedupKey(fenBefore, bestUci))
                    val rating = when (reviewEntry.classification) {
                        MoveClassification.BLUNDER -> 1050
                        MoveClassification.MISS -> 1300
                        else -> 1200
                    }
                    out += PlayerMistakeRecord(
                        id = "pm_$digest",
                        fen = fenBefore,
                        solutionUci = bestUci,
                        rating = rating,
                        gameTitle = gameTitle.take(40),
                        classificationSymbol = reviewEntry.classification.symbol,
                        createdAtMs = nowMs
                    )
                }
            }
            val uci = movesUci[i].trim().lowercase()
            val move = board.legalMoves().firstOrNull { it.toUci().equals(uci, ignoreCase = true) } ?: break
            board.makeMove(move)
        }
        return out
    }

    private fun shortHash(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input.toByteArray(Charsets.UTF_8))
            .take(6)
            .joinToString("") { "%02x".format(it) }
    }
}
