package com.chessvoice.core.chess

/**
 * Resultado del modo de movimiento **«Toque directo»** (*One-Tap Smart Move*, AUT-CHESSVOICE-21).
 */
sealed interface OneTapMoveResult {
    /** Ninguna pieza legal puede llegar a la casilla tocada. */
    data object None : OneTapMoveResult

    /** Exactamente una pieza y jugada legal llegan a la casilla: se puede ejecutar de inmediato. */
    data class SingleMove(val move: Move) : OneTapMoveResult

    /** Una sola pieza (peón) llega a la casilla con varias opciones de coronación. */
    data class Promotion(val moves: List<Move>) : OneTapMoveResult

    /** Dos o más piezas distintas pueden llegar a la casilla: NO mover automáticamente. */
    data class Ambiguous(val candidateOrigins: Set<Square>) : OneTapMoveResult
}

/**
 * Resolvedor puro y determinista de **«Toque directo»** sobre las reglas legales de `core-chess`.
 *
 * AUT-21-UX-POLISH-EXERCISES: si ya hay una pieza seleccionada (`selectedSquare != null`),
 * jamás mueve automáticamente otra pieza ni reasigna el destino ante toques ambiguos/secundarios.
 */
object OneTapMoveResolver {
    fun resolve(
        board: ChessBoard,
        targetSquare: Square,
        selectedSquare: Square? = null
    ): OneTapMoveResult {
        if (selectedSquare != null) return OneTapMoveResult.None
        val matching = board.legalMoves().filter { it.to == targetSquare }
        if (matching.isEmpty()) return OneTapMoveResult.None
        val origins = matching.map { it.from }.toSet()
        return when {
            origins.size > 1 -> OneTapMoveResult.Ambiguous(origins)
            matching.size == 1 -> OneTapMoveResult.SingleMove(matching.first())
            else -> OneTapMoveResult.Promotion(matching)
        }
    }
}
