package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import kotlinx.serialization.Serializable

/**
 * Jugada ponderada de repertorio con código ECO opcional y trazabilidad del libro origen.
 */
data class WeightedOpeningMove(
    val uci: String,
    val weight: Int,
    val eco: String? = null,
    val bookId: String
)

/**
 * Línea importable desde recursos propios o paquetes de licencia abierta (JSON / SQLite / PGN curado).
 */
@Serializable
data class OpeningPackLine(
    val bookId: String,
    val side: String, // "w" o "b"
    val positionKey: String, // cv-repetition-v1 (computeRepetitionKey)
    val moveUci: String,
    val weight: Int = 10,
    val eco: String? = null,
    val profileId: String? = null
)

@Serializable
data class OpeningPackPayload(
    val packId: String,
    val revision: Int = 1,
    val license: String,
    val sourceUrl: String = "",
    val lines: List<OpeningPackLine> = emptyList()
)

/**
 * Repositorio extensible de repertorios de aperturas (implementado en Android sobre SQLite
 * con clave de transposición `cv-repetition-v1`, repertorios separados por color,
 * pesos individuales, códigos ECO y profundidad máxima por personalidad).
 */
interface OpeningRepertoireRepository {
    fun findCandidates(
        profile: PersonalityProfile,
        board: ChessBoard,
        uciHistory: List<String>
    ): List<WeightedOpeningMove>

    fun importPack(payload: OpeningPackPayload): Int = 0
}

/**
 * Implementación en memoria / JVM compatible con el mismo modelo de SQLite (repertorios por color,
 * transposiciones, preferencias por personalidad, códigos ECO e importación de paquetes abiertos).
 */
class InMemoryOpeningRepertoireRepository : OpeningRepertoireRepository {
    private data class Key(val bookId: String, val side: Color, val posKey: String)
    private data class PrefKey(val profileId: String, val side: Color, val posKey: String, val uci: String)

    private val baseLines = LinkedHashMap<Key, MutableList<WeightedOpeningMove>>()
    private val profileOverrides = LinkedHashMap<PrefKey, Int>()

    override fun findCandidates(
        profile: PersonalityProfile,
        board: ChessBoard,
        uciHistory: List<String>
    ): List<WeightedOpeningMove> {
        if (uciHistory.size >= profile.maxOpeningBookPlies) return emptyList()
        val side = board.sideToMove
        val bookId = profile.openingBookIdFor(side) ?: return emptyList()
        val posKey = board.computeRepetitionKey()
        val raw = baseLines[Key(bookId, side, posKey)].orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.mapNotNull { entry ->
            val effectiveWeight = profileOverrides[PrefKey(profile.id, side, posKey, entry.uci)] ?: entry.weight
            if (effectiveWeight > 0) entry.copy(weight = effectiveWeight) else null
        }
    }

    override fun importPack(payload: OpeningPackPayload): Int {
        var imported = 0
        for (line in payload.lines) {
            val side = when (line.side.lowercase()) {
                "w", "white" -> Color.WHITE
                "b", "black" -> Color.BLACK
                else -> continue
            }
            val uci = line.moveUci.trim().lowercase()
            if (uci.length !in 4..5 || line.weight !in 0..1_000_000) continue
            if (line.profileId != null) {
                profileOverrides[PrefKey(line.profileId, side, line.positionKey, uci)] = line.weight
                imported++
            } else {
                val list = baseLines.getOrPut(Key(line.bookId, side, line.positionKey)) { mutableListOf() }
                list.removeAll { it.uci == uci }
                if (line.weight > 0) {
                    list.add(WeightedOpeningMove(uci, line.weight, line.eco, line.bookId))
                }
                imported++
            }
        }
        return imported
    }
}
