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
        return EngineSearchConfig(
            depthLimit = searchDepthCap,
            nodesLimit = effectiveNodes,
            moveTimeMs = budget,
            multiPv = multiPvBreadth.coerceIn(1, 8),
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

/**
 * Aplica de forma exacta los parámetros de un nivel (1..30) de [DifficultyLevels30] sobre un
 * [PersonalityProfile] base, evitando que niveles que comparten `recommendedPersonalityId`
 * (especialmente 26..30 con `"maestro"`) colapsen al nivel 26 en la UI o en el motor (AUT-14E).
 */
fun com.chessvoice.core.engine.DifficultyTier30.toPersonalityProfile(
    base: PersonalityProfile
): PersonalityProfile {
    val targetEngineId = if (level >= 26) STOCKFISH_ID else base.engineId
    return base.copy(
        targetElo = approximateElo,
        skillLevel = skillLevel,
        uciEloLimit = uciLimitStrengthElo,
        searchDepthCap = searchDepth,
        multiPvBreadth = multiPv,
        humanNoiseCp = if (level >= 26) 0 else softmaxTemperatureCp.toInt(),
        levelTier = tierNameEs,
        engineId = targetEngineId,
        searchNodesBudget = if (level >= 26) null else base.searchNodesBudget,
        preferredThreads = if (level >= 26) 2 else base.preferredThreads,
        maxOpeningBookPlies = when {
            level >= 26 -> maxOf(base.maxOpeningBookPlies, 20)
            level >= 20 -> maxOf(base.maxOpeningBookPlies, 16)
            else -> base.maxOpeningBookPlies
        }
    )
}

/**
 * Resuelve el escalón exacto `1..30` conservando el `selectedLevel` elegido explícitamente.
 * Solo recurre a [com.chessvoice.core.engine.DifficultyLevels30.closestForElo] si `selectedLevel`
 * es nulo (por ejemplo, partidas guardadas antes de AUT-14E).
 */
fun resolveDifficultyTier(
    selectedLevel: Int?,
    personalityId: String
): com.chessvoice.core.engine.DifficultyTier30 =
    if (selectedLevel != null) {
        com.chessvoice.core.engine.DifficultyLevels30.byLevel(selectedLevel)
    } else {
        com.chessvoice.core.engine.DifficultyLevels30.closestForElo(
            BuiltInPersonalities.findById(personalityId).targetElo
        )
    }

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
