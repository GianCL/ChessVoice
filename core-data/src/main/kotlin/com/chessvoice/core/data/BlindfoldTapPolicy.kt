package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square

sealed interface BlindfoldTapResolution {
    data class Selected(val square: Square) : BlindfoldTapResolution
    data object Deselected : BlindfoldTapResolution
    data class LegalMove(val move: Move) : BlindfoldTapResolution
    data class PromotionRequired(val moves: List<Move>) : BlindfoldTapResolution
    data class IllegalAttempt(val reasonEs: String, val attemptedUci: String) : BlindfoldTapResolution
}

/**
 * Política pura de toque sobre tablero invisible (`AUT-67-BLINDFOLD-TAP-ONLINE-AND-DINOS`):
 * - En modo estricto (`allowOneTapWhenNonStrict == false`), el primer toque selecciona **cualquier**
 *   casilla sin filtrar si hay una pieza propia (para no delatar la posición).
 * - El segundo toque valida si `(origen → destino)` es legal; si no lo es, devuelve
 *   `IllegalAttempt` sin alterar el turno del tablero.
 * - Nunca expone `legalTargets` al modo a ciegas.
 */
object BlindfoldTapPolicy {

    fun handleTap(
        board: ChessBoard,
        selectedSquare: Square?,
        tappedSquare: Square,
        allowOneTapWhenNonStrict: Boolean = false
    ): BlindfoldTapResolution {
        val legal = board.legalMoves()
        if (selectedSquare == null) {
            if (allowOneTapWhenNonStrict) {
                val fromTapped = legal.filter { it.from == tappedSquare }
                val uniqueTargets = fromTapped.map { it.to }.toSet()
                if (uniqueTargets.size == 1) {
                    val chosen = fromTapped.firstOrNull { it.promotion?.name == "QUEEN" } ?: fromTapped.first()
                    return BlindfoldTapResolution.LegalMove(chosen)
                }
            }
            return BlindfoldTapResolution.Selected(tappedSquare)
        }

        if (tappedSquare == selectedSquare) {
            return BlindfoldTapResolution.Deselected
        }

        val matching = legal.filter { it.from == selectedSquare && it.to == tappedSquare }
        return when {
            matching.size == 1 -> BlindfoldTapResolution.LegalMove(matching.first())
            matching.size > 1 -> BlindfoldTapResolution.PromotionRequired(matching)
            else -> BlindfoldTapResolution.IllegalAttempt(
                reasonEs = "Jugada ilegal (${selectedSquare.algebraic}→${tappedSquare.algebraic})",
                attemptedUci = "${selectedSquare.algebraic}${tappedSquare.algebraic}"
            )
        }
    }
}
