package com.chessvoice.app.core.auth

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.chess.SanCodec
import com.chessvoice.core.data.ActiveSessionSnapshot
import com.chessvoice.core.data.ExternalAccountSummary
import com.chessvoice.core.data.ExternalChessStatsParser
import com.chessvoice.core.data.ExternalPlatform
import com.chessvoice.core.data.LichessOpeningCatalog
import com.chessvoice.core.data.SavedGameRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

sealed interface ExternalImportResult {
    data class Success(val summary: ExternalAccountSummary) : ExternalImportResult
    data object InvalidUsername : ExternalImportResult
    data object NotFound : ExternalImportResult
    data class Unavailable(val reasonEs: String) : ExternalImportResult
}

/**
 * Cliente público de solo lectura para Lichess y Chess.com (`AUT-52`).
 * - Sin tokens ni escritura remota.
 * - Timeout de 5 s, caché en memoria y fallback limpio offline.
 */
object ExternalChessClient {
    private val cache = LinkedHashMap<String, ExternalAccountSummary>()

    private fun cacheKey(platform: ExternalPlatform, username: String): String =
        "${platform.name}:${username.lowercase()}"

    suspend fun fetchPublicSummary(platform: ExternalPlatform, rawUsername: String): ExternalImportResult {
        val username = ExternalChessStatsParser.sanitizeUsername(rawUsername)
        if (username.length < 2) return ExternalImportResult.InvalidUsername
        val key = cacheKey(platform, username)
        synchronized(cache) {
            cache[key]?.let { return ExternalImportResult.Success(it) }
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val enc = URLEncoder.encode(username, "UTF-8")
                val endpoint = when (platform) {
                    ExternalPlatform.LICHESS -> "https://lichess.org/api/user/$enc"
                    ExternalPlatform.CHESS_COM -> "https://api.chess.com/pub/player/${enc.lowercase()}/stats"
                }
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "ReyesDelAjedrez-Android/1.4")
                }
                try {
                    when (conn.responseCode) {
                        in 200..299 -> {
                            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                            val parsed = when (platform) {
                                ExternalPlatform.LICHESS -> ExternalChessStatsParser.parseLichessUserJson(body)
                                ExternalPlatform.CHESS_COM -> ExternalChessStatsParser.parseChessComStatsJson(username, body)
                            }
                            if (parsed != null) {
                                synchronized(cache) { cache[key] = parsed }
                                ExternalImportResult.Success(parsed)
                            } else {
                                ExternalImportResult.NotFound
                            }
                        }
                        404 -> ExternalImportResult.NotFound
                        else -> ExternalImportResult.Unavailable("No se pudo consultar ${platform.displayName} ahora.")
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrElse {
                ExternalImportResult.Unavailable("Sin conexión para importar desde ${platform.displayName}.")
            }
        }
    }

    /**
     * Descarga el último PGN público (solo lectura, sin contraseñas ni tokens) de **Lichess** o **Chess.com**
     * para analizarlo localmente en Reyes del Ajedrez (`AUT-88`).
     */
    suspend fun fetchRecentGamePgn(
        platform: ExternalPlatform,
        rawUsername: String
    ): Result<SavedGameRecord> = withContext(Dispatchers.IO) {
        val username = ExternalChessStatsParser.sanitizeUsername(rawUsername)
        if (username.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Usuario inválido"))
        }
        runCatching {
            val enc = URLEncoder.encode(username, "UTF-8")
            val rawPgn = when (platform) {
                ExternalPlatform.LICHESS -> {
                    val conn = (URL("https://lichess.org/api/games/user/$enc?max=1&opening=true&pgnInJson=false")
                        .openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 6_000
                        readTimeout = 6_000
                        setRequestProperty("Accept", "application/x-chess-pgn")
                        setRequestProperty("User-Agent", "ReyesDelAjedrez-Android/1.4")
                    }
                    try {
                        if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                        conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    } finally {
                        conn.disconnect()
                    }
                }
                ExternalPlatform.CHESS_COM -> {
                    val json = Json { ignoreUnknownKeys = true }
                    val archConn = (URL("https://api.chess.com/pub/player/${enc.lowercase()}/games/archives")
                        .openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 6_000
                        readTimeout = 6_000
                        setRequestProperty("Accept", "application/json")
                        setRequestProperty("User-Agent", "ReyesDelAjedrez-Android/1.4")
                    }
                    val latestUrl = try {
                        if (archConn.responseCode !in 200..299) error("HTTP ${archConn.responseCode}")
                        val body = archConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        json.decodeFromString<ChessComArchivesDto>(body).archives.lastOrNull()
                            ?: error("Sin archivos públicos")
                    } finally {
                        archConn.disconnect()
                    }
                    val gamesConn = (URL(latestUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 6_000
                        readTimeout = 6_000
                        setRequestProperty("Accept", "application/json")
                        setRequestProperty("User-Agent", "ReyesDelAjedrez-Android/1.4")
                    }
                    try {
                        if (gamesConn.responseCode !in 200..299) error("HTTP ${gamesConn.responseCode}")
                        val body = gamesConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        json.decodeFromString<ChessComMonthlyGamesDto>(body).games.lastOrNull()?.pgn
                            ?: error("Sin partidas públicas")
                    } finally {
                        gamesConn.disconnect()
                    }
                }
            }
            buildSavedRecordFromExternalPgn(platform, username, rawPgn)
                ?: error("No se encontraron jugadas válidas en el PGN")
        }
    }

    fun buildSavedRecordFromExternalPgn(
        platform: ExternalPlatform,
        username: String,
        rawPgn: String
    ): SavedGameRecord? {
        val cleanPgn = rawPgn.trim()
        if (cleanPgn.isEmpty()) return null
        val headerMap = LinkedHashMap<String, String>()
        Regex("""\[([A-Za-z]+)\s+"([^"]*)"\]""").findAll(cleanPgn).forEach { m ->
            headerMap[m.groupValues[1]] = m.groupValues[2]
        }
        val moveText = cleanPgn
            .lineSequence()
            .filterNot { it.trimStart().startsWith("[") }
            .joinToString(" ")
            .replace(Regex("""\{[^}]*\}"""), " ")
            .replace(Regex("""\([^)]*\)"""), " ")
        val board = ChessBoard.initial()
        val uciMoves = ArrayList<String>()
        for (tok in LichessOpeningCatalog.parsePgnMoves(moveText)) {
            val res = runCatching { SanCodec.parseSan(board, tok) }.getOrNull()
            val mv = (res as? MoveResolution.Resolved)?.move ?: break
            if (!board.makeMove(mv)) break
            uciMoves.add(mv.toUci())
        }
        if (uciMoves.isEmpty()) return null
        val white = headerMap["White"].orEmpty().ifBlank { "Blancas" }
        val black = headerMap["Black"].orEmpty().ifBlank { "Negras" }
        val result = headerMap["Result"].orEmpty().ifBlank { "*" }
        val title = "${platform.displayName}: $white vs $black"
        val now = System.currentTimeMillis()
        val id = "ext_${platform.name.lowercase()}_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val snapshot = ActiveSessionSnapshot(
            gameId = id,
            title = title,
            uciMoves = uciMoves
        )
        return SavedGameRecord(
            id = id,
            title = title,
            personalityName = platform.displayName,
            snapshot = snapshot,
            pgn = cleanPgn,
            moveCount = uciMoves.size,
            resultLabel = result,
            updatedAtEpochMs = now
        )
    }
}

@Serializable
private data class ChessComArchivesDto(
    val archives: List<String> = emptyList()
)

@Serializable
private data class ChessComGameEntryDto(
    val pgn: String = ""
)

@Serializable
private data class ChessComMonthlyGamesDto(
    val games: List<ChessComGameEntryDto> = emptyList()
)
