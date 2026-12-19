package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Move
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.HUMANIZED_BEGINNER_ID
import com.chessvoice.core.engine.KOTLIN_ENGINE_ID
import com.chessvoice.core.engine.RODENT_ID
import com.chessvoice.core.engine.STOCKFISH_ID
import kotlinx.serialization.Serializable

/**
 * Repertorio de aperturas extensible por clave de historial UCI (p. ej. "" o "e2e4 c7c5").
 * Permite incorporar posteriormente repertorios grandes en SQLite, JSON o libros abiertos.
 */
@Serializable
data class OpeningRepertoireBook(
    val id: String,
    val name: String,
    val movesByHistoryKey: Map<String, List<String>>
)

/**
 * Perfil completo y serializable de una personalidad de juego.
 * Arquitectura preparada para escalar a 16, 50, 200 y hasta 500 personalidades originales,
 * repertorios de aperturas por color y parámetros nativos de motor (Rodent IV / Stockfish).
 */
@Serializable
data class PersonalityProfile(
    val id: String,
    val displayName: String,
    val targetElo: Int,
    val aggression: Int,
    val defense: Int,
    val sacrificeWillingness: Int,
    val positionalBias: Int,
    val drawContempt: Int,
    val endgamePrecision: Int,
    val timePressureSensitivity: Int,
    val shortDescription: String = "",
    val styleTag: String = "Equilibrado",
    val tacticalBias: Int = 50,
    val humanNoiseCp: Int = 0,
    val maxStyleEvalDropCp: Int = 60,
    val multiPvBreadth: Int = 4,
    val searchDepthCap: Int? = null,
    val skillLevel: Int = 20,
    val uciEloLimit: Int? = null,
    val openingBookId: String? = null,
    val thinkingTimeMultiplier: Float = 1.0f,
    val personaName: String = displayName,
    val levelTier: String = "Club",
    val engineId: String = RODENT_ID,
    val engineOptions: Map<String, String> = emptyMap(),
    val whiteOpeningBookId: String? = null,
    val blackOpeningBookId: String? = null,
    val maxOpeningBookPlies: Int = 10,
    val isEloCalibrated: Boolean = false,
    val searchNodesBudget: Long? = null,
    val preferredThreads: Int? = null
) {
    fun openingBookIdFor(side: Color): String? =
        if (side == Color.WHITE) (whiteOpeningBookId ?: openingBookId)
        else (blackOpeningBookId ?: openingBookId)

    fun toEngineSearchConfig(
        baseMoveTimeMs: Long = 500L,
        threads: Int = 2,
        hashMb: Int = 32,
        remainingTimeMs: Long? = null
    ): EngineSearchConfig {
        val scaledTime = (baseMoveTimeMs * thinkingTimeMultiplier).toLong().coerceIn(120L, 5000L)
        // Keep a reserve even if the configured thinking time is longer than the clock.
        val budget = remainingTimeMs?.let { left ->
            require(left > 0) { "Tiempo agotado" }
            val divisor = 12 + timePressureSensitivity.coerceIn(0, 100) / 5
            (left / divisor).coerceIn(1L, scaledTime)
        } ?: scaledTime
        val clampedElo = when (engineId) {
            RODENT_ID -> uciEloLimit?.coerceIn(800, 2800)
            STOCKFISH_ID -> uciEloLimit?.coerceIn(1320, 3190)
            else -> null
        }
        val effectiveNodes = if (remainingTimeMs != null && budget < 150L) null else searchNodesBudget
        val minMultiPv = if (engineId == HUMANIZED_BEGINNER_ID) 1 else 2
        return EngineSearchConfig(
            depthLimit = searchDepthCap,
            nodesLimit = effectiveNodes,
            moveTimeMs = budget,
            multiPv = multiPvBreadth.coerceIn(minMultiPv, 8),
            threads = preferredThreads ?: threads,
            hashMb = hashMb,
            skillLevel = skillLevel.coerceIn(0, 20),
            targetElo = clampedElo,
            enginePreference = engineId,
            uciOptions = engineOptions
        )
    }
}

data class PersonalityDecision(
    val move: Move,
    val fromOpeningBook: Boolean,
    val evaluatedCentipawns: Int?,
    val mateIn: Int?,
    val sourceId: String,
    val openingEco: String? = null
)

fun sourceDisplayName(sourceId: String): String = when (sourceId) {
    HUMANIZED_BEGINNER_ID -> "Motor educativo Kotlin"
    KOTLIN_ENGINE_ID -> "Motor selectivo Kotlin"
    STOCKFISH_ID -> "Stockfish 19 NNUE"
    RODENT_ID -> "Rodent IV 0.33"
    else -> if (sourceId.startsWith("book:")) "Libro de aperturas" else sourceId
}

interface PersonalityCatalog {
    fun allPersonalities(): List<PersonalityProfile>
    fun findById(id: String?): PersonalityProfile
    fun findOpeningBook(bookId: String?): OpeningRepertoireBook?
    fun registerCustomPersonality(profile: PersonalityProfile)
    fun registerOpeningBook(book: OpeningRepertoireBook)
}

interface PersonalityMoveSelector {
    suspend fun chooseMove(
        fen: String,
        legalMoves: List<Move>,
        profile: PersonalityProfile,
        remainingTimeMs: Long?
    ): Move
}
