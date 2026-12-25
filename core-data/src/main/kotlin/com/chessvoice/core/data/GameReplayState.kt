package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.chess.SanCodec

/**
 * Estado puro JVM para reproducir una partida desde su anotación/PGN (`AUT-32`).
 * Mientras `isReviewing == true`, los modos con micrófono/red pausan `autoMicOnTurn`
 * y bloquean jugadas en vivo para evitar envíos accidentales.
 */
data class GameReplayState(
    val currentPly: Int = 0,
    val totalPlies: Int = 0,
    val isPlaying: Boolean = false
) {
    val isReviewing: Boolean
        get() = totalPlies > 0 && (isPlaying || currentPly < totalPlies)

    val canStepBack: Boolean
        get() = currentPly > 0

    val canStepForward: Boolean
        get() = currentPly < totalPlies

    fun syncToTotal(newTotal: Int): GameReplayState {
        val safeTotal = newTotal.coerceAtLeast(0)
        return when {
            safeTotal == 0 -> GameReplayState(0, 0, false)
            !isPlaying && currentPly == totalPlies -> copy(currentPly = safeTotal, totalPlies = safeTotal)
            else -> copy(
                currentPly = currentPly.coerceIn(0, safeTotal),
                totalPlies = safeTotal,
                isPlaying = if (currentPly >= safeTotal) false else isPlaying
            )
        }
    }

    fun stepStart(): GameReplayState = copy(currentPly = 0, isPlaying = false)

    fun stepBack(): GameReplayState = copy(currentPly = (currentPly - 1).coerceAtLeast(0), isPlaying = false)

    fun stepForward(): GameReplayState = copy(currentPly = (currentPly + 1).coerceAtMost(totalPlies), isPlaying = false)

    fun stepEnd(): GameReplayState = copy(currentPly = totalPlies, isPlaying = false)

    fun jumpTo(ply: Int): GameReplayState = copy(currentPly = ply.coerceIn(0, totalPlies), isPlaying = false)

    fun togglePlay(): GameReplayState = when {
        totalPlies == 0 -> copy(isPlaying = false)
        isPlaying -> copy(isPlaying = false)
        currentPly >= totalPlies -> copy(currentPly = 0, isPlaying = true)
        else -> copy(isPlaying = true)
    }

    fun pause(): GameReplayState = if (isPlaying) copy(isPlaying = false) else this

    fun tickAdvance(): GameReplayState = when {
        !isPlaying -> this
        currentPly + 1 >= totalPlies -> copy(currentPly = totalPlies, isPlaying = false)
        else -> copy(currentPly = currentPly + 1)
    }
}

/**
 * Reconstruye posición y última jugada (`lastMove`) en cualquier semijugada SAN.
 */
object SanReplayHelper {
    fun boardAndLastMoveAt(
        movesSan: List<String>,
        targetPly: Int,
        initialFen: String = ChessBoard.INITIAL_FEN
    ): Pair<ChessBoard, Move?> {
        val board = ChessBoard.fromFen(initialFen).getOrElse { ChessBoard.initial() }
        val limit = targetPly.coerceIn(0, movesSan.size)
        var lastMove: Move? = null
        for (i in 0 until limit) {
            val res = SanCodec.parseSan(board, movesSan[i])
            if (res is MoveResolution.Resolved) {
                board.makeMove(res.move)
                lastMove = res.move
            } else {
                break
            }
        }
        return board to lastMove
    }
}
