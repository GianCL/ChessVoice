package com.chessvoice.app.core.auth

import com.chessvoice.core.data.ExternalAccountSummary
import com.chessvoice.core.data.ExternalChessStatsParser
import com.chessvoice.core.data.ExternalPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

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
}
