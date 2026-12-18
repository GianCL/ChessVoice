package com.chessvoice.core.personalities

import com.chessvoice.core.chess.Move
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.KOTLIN_ENGINE_ID
import com.chessvoice.core.engine.STOCKFISH_ID
import kotlinx.serialization.Serializable

/**
 * Repertorio de aperturas extensible por clave de historial UCI (p. ej. "" o "e2e4 c7c5").
 * Permite incorporar posteriormente repertorios grandes en JSON o libros Polyglot.
 */
@Serializable
data class OpeningRepertoireBook(
    val id: String,
    val name: String,
    val movesByHistoryKey: Map<String, List<String>>
)

/**
 * Perfil completo y serializable de una personalidad de juego.
 * Arquitectura preparada para escalar a decenas o cientos de personalidades,
 * repertorios de aperturas y estilos de juego humano.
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
    val levelTier: String = "Club"
) {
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
        return EngineSearchConfig(
            depthLimit = searchDepthCap,
            moveTimeMs = budget,
            multiPv = multiPvBreadth.coerceIn(2, 8),
            threads = threads,
            hashMb = hashMb,
            skillLevel = skillLevel.coerceIn(0, 20),
            targetElo = uciEloLimit?.coerceIn(1320, 3190)
        )
    }
}

data class PersonalityDecision(
    val move: Move,
    val fromOpeningBook: Boolean,
    val evaluatedCentipawns: Int?,
    val mateIn: Int?,
    val sourceId: String
)

fun sourceDisplayName(sourceId: String): String = when (sourceId) {
    KOTLIN_ENGINE_ID -> "Motor local Kotlin (respaldo)"
    STOCKFISH_ID -> "Stockfish 16"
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
