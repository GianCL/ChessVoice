package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
enum class ExternalPlatform(val displayName: String) {
    LICHESS("Lichess"),
    CHESS_COM("Chess.com")
}

@Serializable
data class OpeningStat(
    val eco: String,
    val name: String,
    val count: Int
)

/**
 * Resumen público en modo solo lectura de cuentas Lichess / Chess.com (`AUT-52`).
 * No almacena tokens, contraseñas ni datos privados; sirve como base para revisión con motor local.
 */
@Serializable
data class ExternalAccountSummary(
    val platform: ExternalPlatform,
    val username: String,
    val wins: Int = 0,
    val draws: Int = 0,
    val losses: Int = 0,
    val currentWinStreak: Int = 0,
    val bestWinStreak: Int = 0,
    val classicalRating: Int = 0,
    val rapidRating: Int = 0,
    val blitzRating: Int = 0,
    val topOpenings: List<OpeningStat> = emptyList(),
    val recentPgns: List<String> = emptyList(),
    val syncedAtEpochMs: Long = 0L
) {
    val totalGames: Int get() = (wins + draws + losses).coerceAtLeast(0)
    val winRatePercent: Int get() = if (totalGames == 0) 0 else ((wins * 100) / totalGames)
}

object ExternalChessStatsParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun sanitizeUsername(raw: String?): String =
        raw?.trim()
            ?.filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }
            ?.take(32)
            .orEmpty()

    fun parseLichessUserJson(body: String, syncedAtEpochMs: Long = System.currentTimeMillis()): ExternalAccountSummary? =
        runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val username = sanitizeUsername(root["username"]?.jsonPrimitive?.content)
            if (username.length < 2) return null
            val count = root["count"]?.jsonObject
            val wins = count?.get("win")?.jsonPrimitive?.intOrNull ?: 0
            val draws = count?.get("draw")?.jsonPrimitive?.intOrNull ?: 0
            val losses = count?.get("loss")?.jsonPrimitive?.intOrNull ?: 0
            val perfs = root["perfs"]?.jsonObject
            val classical = perfs?.get("classical")?.jsonObject?.get("rating")?.jsonPrimitive?.intOrNull ?: 0
            val rapid = perfs?.get("rapid")?.jsonObject?.get("rating")?.jsonPrimitive?.intOrNull ?: 0
            val blitz = perfs?.get("blitz")?.jsonObject?.get("rating")?.jsonPrimitive?.intOrNull ?: 0
            ExternalAccountSummary(
                platform = ExternalPlatform.LICHESS,
                username = username,
                wins = wins.coerceAtLeast(0),
                draws = draws.coerceAtLeast(0),
                losses = losses.coerceAtLeast(0),
                classicalRating = classical.coerceIn(0, 3500),
                rapidRating = rapid.coerceIn(0, 3500),
                blitzRating = blitz.coerceIn(0, 3500),
                syncedAtEpochMs = syncedAtEpochMs
            )
        }.getOrNull()

    fun parseChessComStatsJson(
        rawUsername: String,
        body: String,
        syncedAtEpochMs: Long = System.currentTimeMillis()
    ): ExternalAccountSummary? = runCatching {
        val username = sanitizeUsername(rawUsername)
        if (username.length < 2) return null
        val root = json.parseToJsonElement(body).jsonObject
        val rapidObj = root["chess_rapid"]?.jsonObject
        val blitzObj = root["chess_blitz"]?.jsonObject
        val dailyObj = root["chess_daily"]?.jsonObject

        var wins = 0
        var draws = 0
        var losses = 0
        for (obj in listOfNotNull(rapidObj, blitzObj, dailyObj)) {
            val rec = obj["record"]?.jsonObject
            wins += rec?.get("win")?.jsonPrimitive?.intOrNull ?: 0
            draws += rec?.get("draw")?.jsonPrimitive?.intOrNull ?: 0
            losses += rec?.get("loss")?.jsonPrimitive?.intOrNull ?: 0
        }
        val classical = dailyObj?.get("last")?.jsonObject?.get("rating")?.jsonPrimitive?.intOrNull ?: 0
        val rapid = rapidObj?.get("last")?.jsonObject?.get("rating")?.jsonPrimitive?.intOrNull ?: 0
        val blitz = blitzObj?.get("last")?.jsonObject?.get("rating")?.jsonPrimitive?.intOrNull ?: 0

        ExternalAccountSummary(
            platform = ExternalPlatform.CHESS_COM,
            username = username,
            wins = wins.coerceAtLeast(0),
            draws = draws.coerceAtLeast(0),
            losses = losses.coerceAtLeast(0),
            classicalRating = classical.coerceIn(0, 3500),
            rapidRating = rapid.coerceIn(0, 3500),
            blitzRating = blitz.coerceIn(0, 3500),
            syncedAtEpochMs = syncedAtEpochMs
        )
    }.getOrNull()

    fun extractOpeningStatsFromPgns(pgns: List<String>, maxItems: Int = 5): List<OpeningStat> {
        val ecoRegex = Regex("""\[ECO\s+"([^"]+)"\]""")
        val openingRegex = Regex("""\[Opening\s+"([^"]+)"\]""")
        val counts = LinkedHashMap<Pair<String, String>, Int>()
        for (pgn in pgns) {
            val eco = ecoRegex.find(pgn)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val name = openingRegex.find(pgn)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (eco.isEmpty() && name.isEmpty()) continue
            val key = eco.ifEmpty { "—" } to name.ifEmpty { eco }
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<Pair<String, String>, Int>> { it.value }.thenBy { it.key.first })
            .take(maxItems.coerceAtLeast(1))
            .map { OpeningStat(eco = it.key.first, name = it.key.second, count = it.value) }
    }

    /**
     * Calcula `(racha actual, mejor racha)` de victorias a partir de resultados cronológicos (`W`/`D`/`L`).
     */
    fun computeWinStreaks(chronologicalResults: List<Char>): Pair<Int, Int> {
        var best = 0
        var run = 0
        for (raw in chronologicalResults) {
            if (raw.uppercaseChar() == 'W') {
                run++
                if (run > best) best = run
            } else {
                run = 0
            }
        }
        return run to best
    }
}
