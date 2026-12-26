package com.chessvoice.app.core.engine

import com.chessvoice.core.chess.ChessBoard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

@Serializable
private data class CloudEvalPvDto(
    val moves: String = "",
    val cp: Int? = null,
    val mate: Int? = null
)

@Serializable
private data class CloudEvalResponseDto(
    val fen: String = "",
    val knodes: Int = 0,
    val depth: Int = 0,
    val pvs: List<CloudEvalPvDto> = emptyList()
)

@Serializable
private data class TablebaseMoveDto(
    val uci: String = "",
    val san: String = ""
)

@Serializable
private data class TablebaseResponseDto(
    val category: String = "",
    val dtz: Int? = null,
    val dtm: Int? = null,
    val moves: List<TablebaseMoveDto> = emptyList()
)

data class CloudEvalResult(
    val fen: String,
    val depth: Int,
    val knodes: Int,
    val cpWhite: Int?,
    val mateWhite: Int?,
    val bestMoveUci: String?
) {
    fun formatCompactLabel(): String {
        val score = when {
            mateWhite != null -> "M$mateWhite"
            cpWhite != null -> String.format(Locale.US, "%+.2f", cpWhite / 100.0)
            else -> "0.00"
        }
        return "Cloud $score · d$depth"
    }
}

data class TablebaseResult(
    val category: String,
    val dtm: Int?,
    val dtz: Int?,
    val bestMoveUci: String?,
    val labelEs: String
)

/**
 * Cliente opcional online para **Lichess Cloud Eval** y **Syzygy Tablebase (`<= 7` piezas)** (`AUT-88`).
 * - Timeout corto (`2_500 ms`), caché en memoria y degradación silenciosa a Stockfish 19 local
 *   ante falta de red, HTTP `404` o HTTP `429`.
 * - Envía únicamente el FEN público; nunca correos, tokens ni datos de cuenta.
 */
object LichessAnalysisAssistClient {
    const val TIMEOUT_MS = 2_500
    const val MAX_TABLEBASE_PIECES = 7
    private const val MAX_CACHE_ENTRIES = 128

    private val json = Json { ignoreUnknownKeys = true }
    private val cloudCache = LinkedHashMap<String, CloudEvalResult>()
    private val tbCache = LinkedHashMap<String, TablebaseResult>()

    fun countPiecesOnBoard(board: ChessBoard): Int =
        board.toFen().substringBefore(' ').count { it.isLetter() }

    fun shouldQueryTablebase(board: ChessBoard): Boolean =
        countPiecesOnBoard(board) in 2..MAX_TABLEBASE_PIECES

    fun parseCloudEvalJson(body: String): CloudEvalResult? = runCatching {
        val dto = json.decodeFromString<CloudEvalResponseDto>(body)
        val firstPv = dto.pvs.firstOrNull() ?: return null
        val bestUci = firstPv.moves.trim().split(Regex("\\s+")).firstOrNull()?.takeIf { it.length in 4..5 }
        CloudEvalResult(
            fen = dto.fen,
            depth = dto.depth.coerceAtLeast(0),
            knodes = dto.knodes.coerceAtLeast(0),
            cpWhite = firstPv.cp,
            mateWhite = firstPv.mate,
            bestMoveUci = bestUci
        )
    }.getOrNull()

    fun parseTablebaseJson(body: String): TablebaseResult? = runCatching {
        val dto = json.decodeFromString<TablebaseResponseDto>(body)
        val cat = dto.category.trim().lowercase()
        if (cat.isEmpty()) return null
        val bestUci = dto.moves.firstOrNull()?.uci?.takeIf { it.length in 4..5 }
        val steps = dto.dtm?.let { abs(it) } ?: dto.dtz?.let { abs(it) }
        val labelEs = when (cat) {
            "win" -> if (steps != null && steps > 0) "Tablebase: Victoria en $steps" else "Tablebase: Victoria teórica"
            "loss" -> if (steps != null && steps > 0) "Tablebase: Derrota en $steps" else "Tablebase: Derrota teórica"
            "draw", "blessed-loss", "cursed-win" -> "Tablebase: Tablas teóricas"
            else -> "Tablebase: $cat"
        }
        TablebaseResult(
            category = cat,
            dtm = dto.dtm,
            dtz = dto.dtz,
            bestMoveUci = bestUci,
            labelEs = labelEs
        )
    }.getOrNull()

    private fun <T> putCache(map: LinkedHashMap<String, T>, key: String, value: T) {
        synchronized(map) {
            if (map.size >= MAX_CACHE_ENTRIES) {
                val eldest = map.keys.firstOrNull()
                if (eldest != null) map.remove(eldest)
            }
            map[key] = value
        }
    }

    suspend fun fetchCloudEval(fen: String): CloudEvalResult? = withContext(Dispatchers.IO) {
        val cleanFen = fen.trim()
        if (cleanFen.isEmpty()) return@withContext null
        synchronized(cloudCache) { cloudCache[cleanFen] }?.let { return@withContext it }
        runCatching {
            val enc = URLEncoder.encode(cleanFen, "UTF-8")
            val endpoint = "https://lichess.org/api/cloud-eval?fen=$enc&multiPv=2"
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
                val parsed = parseCloudEvalJson(body) ?: return@runCatching null
                putCache(cloudCache, cleanFen, parsed)
                parsed
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun fetchTablebase(board: ChessBoard): TablebaseResult? = withContext(Dispatchers.IO) {
        if (!shouldQueryTablebase(board)) return@withContext null
        val cleanFen = board.toFen().trim()
        synchronized(tbCache) { tbCache[cleanFen] }?.let { return@withContext it }
        runCatching {
            val enc = URLEncoder.encode(cleanFen, "UTF-8")
            val endpoint = "https://tablebase.lichess.ovh/standard?fen=$enc"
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
                val parsed = parseTablebaseJson(body) ?: return@runCatching null
                putCache(tbCache, cleanFen, parsed)
                parsed
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
