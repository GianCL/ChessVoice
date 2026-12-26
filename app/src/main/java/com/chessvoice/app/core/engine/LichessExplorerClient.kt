package com.chessvoice.app.core.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

@Serializable
private data class ExplorerMoveDto(
    val uci: String = "",
    val san: String = "",
    val white: Int = 0,
    val draws: Int = 0,
    val black: Int = 0
)

@Serializable
private data class ExplorerResponseDto(
    val white: Int = 0,
    val draws: Int = 0,
    val black: Int = 0,
    val moves: List<ExplorerMoveDto> = emptyList()
)

data class ExplorerMoveRow(
    val uci: String,
    val san: String,
    val white: Int,
    val draws: Int,
    val black: Int
) {
    val total: Int get() = (white + draws + black).coerceAtLeast(0)
    val whitePct: Double get() = if (total == 0) 0.0 else (white * 100.0) / total
    val drawPct: Double get() = if (total == 0) 0.0 else (draws * 100.0) / total
    val blackPct: Double get() = if (total == 0) 0.0 else (black * 100.0) / total

    fun formatPercentTriplet(): String = String.format(
        Locale.US,
        "%.0f%% / %.0f%% / %.0f%%",
        whitePct,
        drawPct,
        blackPct
    )
}

data class ExplorerMastersResult(
    val fen: String,
    val white: Int,
    val draws: Int,
    val black: Int,
    val topMoves: List<ExplorerMoveRow>
) {
    val totalGames: Int get() = (white + draws + black).coerceAtLeast(0)
}

/**
 * Cliente opcional online para **Lichess Explorer (Maestros)** (`AUT-91`):
 * - Consulta `https://explorer.lichess.ovh/masters?fen=<FEN>` **únicamente** cuando
 *   `enabled == true` (`preferences.useOnlineAnalysisAssist == true`).
 * - Timeout `2_500 ms`, caché LRU en memoria (`128`), `Locale.US` y degradación silenciosa
 *   offline / HTTP `404` / HTTP `429`.
 */
object LichessExplorerClient {
    const val TIMEOUT_MS = 2_500
    private const val MAX_CACHE_ENTRIES = 128

    private val json = Json { ignoreUnknownKeys = true }
    private val cache = LinkedHashMap<String, ExplorerMastersResult>()

    fun parseMastersJson(
        fen: String,
        body: String,
        maxMoves: Int = 5
    ): ExplorerMastersResult? = runCatching {
        val dto = json.decodeFromString<ExplorerResponseDto>(body)
        val rows = dto.moves
            .filter { it.san.isNotBlank() && (it.white + it.draws + it.black) > 0 }
            .sortedByDescending { it.white + it.draws + it.black }
            .take(maxMoves.coerceIn(1, 5))
            .map {
                ExplorerMoveRow(
                    uci = it.uci,
                    san = it.san,
                    white = it.white.coerceAtLeast(0),
                    draws = it.draws.coerceAtLeast(0),
                    black = it.black.coerceAtLeast(0)
                )
            }
        ExplorerMastersResult(
            fen = fen.trim(),
            white = dto.white.coerceAtLeast(0),
            draws = dto.draws.coerceAtLeast(0),
            black = dto.black.coerceAtLeast(0),
            topMoves = rows
        )
    }.getOrNull()

    fun shouldQuery(enabled: Boolean, fen: String): Boolean =
        enabled && fen.trim().isNotEmpty()

    private fun putCache(key: String, value: ExplorerMastersResult) {
        synchronized(cache) {
            if (cache.size >= MAX_CACHE_ENTRIES) {
                val eldest = cache.keys.firstOrNull()
                if (eldest != null) cache.remove(eldest)
            }
            cache[key] = value
        }
    }

    suspend fun fetchMasters(
        fen: String,
        enabled: Boolean,
        maxMoves: Int = 5
    ): ExplorerMastersResult? = withContext(Dispatchers.IO) {
        if (!shouldQuery(enabled, fen)) return@withContext null
        val cleanFen = fen.trim()
        synchronized(cache) { cache[cleanFen] }?.let { return@withContext it }
        runCatching {
            val enc = URLEncoder.encode(cleanFen, "UTF-8")
            val endpoint = "https://explorer.lichess.ovh/masters?fen=$enc"
            val conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "ReyesDelAjedrez/1.4 (com.chessvoice.app)")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val parsed = parseMastersJson(cleanFen, body, maxMoves) ?: return@runCatching null
                putCache(cleanFen, parsed)
                parsed
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
