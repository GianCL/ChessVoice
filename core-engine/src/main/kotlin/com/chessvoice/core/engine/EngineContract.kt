package com.chessvoice.core.engine

import com.chessvoice.core.chess.Move

/**
 * Contratos extensibles de motor UCI/local (Stockfish, futuro Rodent IV, Maia u otros).
 */
data class EngineSearchConfig(
    val depthLimit: Int? = null,
    val nodesLimit: Long? = null,
    val moveTimeMs: Long? = null,
    val multiPv: Int = 1,
    val threads: Int = 2,
    val hashMb: Int = 16,
    val skillLevel: Int? = null,
    val targetElo: Int? = null,
    val initialFen: String? = null,
    val historyUci: List<String> = emptyList(),
    val enginePreference: String? = null,
    val uciOptions: Map<String, String> = emptyMap()
)

data class EvaluatedLine(
    val pvIndex: Int,
    val move: Move,
    val centipawns: Int?,
    val mateIn: Int?,
    val winProbability: Float? = null,
    val drawProbability: Float? = null,
    val lossProbability: Float? = null,
    val principalVariationUci: List<String> = emptyList(),
    val engineId: String? = null,
    val searchDepth: Int? = null
)

sealed interface TimeControlConfig {
    data object Unlimited : TimeControlConfig
    data class Clock(
        val initialMinutes: Int,
        val incrementSeconds: Int
    ) : TimeControlConfig
}

interface ChessEngineGateway {
    val engineId: String
    val engineDisplayName: String
    suspend fun evaluatePosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine>
    fun stopSearch()
    fun close()
}
