package com.chessvoice.app.core.tactics

import com.chessvoice.core.data.DinoLeaderboardEntry
import com.chessvoice.core.data.DinoTaskRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Serializable
private data class LeaderboardResponseDto(
    val taskId: String = "",
    val entries: List<DinoLeaderboardEntry> = emptyList()
)

@Serializable
private data class ScoreUploadDto(
    val taskId: String,
    val nickname: String,
    val completedCount: Int,
    val totalCount: Int,
    val livesLeft: Int,
    val elapsedMs: Long
)

@Serializable
private data class ScoreUploadResponseDto(
    val updated: Boolean = false,
    val reason: String? = null
)

/**
 * Cliente HTTP ligero para el Worker gratuito de Cloudflare + D1 (AUT-CHESSVOICE-20).
 * Si [baseUrl] está vacío o no hay red, falla silenciosamente devolviendo `null` / `false`
 * para mantener funcionamiento 100 % offline sin errores ni cierres.
 */
class DinoLeaderboardClient(
    private val baseUrl: String = LEADERBOARD_BASE_URL
) {
    private val json = Json { ignoreUnknownKeys = true }

    val isConfigured: Boolean
        get() = baseUrl.isNotBlank()

    suspend fun fetchLeaderboard(taskId: String, limit: Int = 50): List<DinoLeaderboardEntry>? =
        withContext(Dispatchers.IO) {
            if (!isConfigured) return@withContext null
            runCatching {
                val encId = URLEncoder.encode(taskId, "UTF-8")
                val endpoint = "${baseUrl.trimEnd('/')}/api/tactics/leaderboard?taskId=$encId&limit=$limit"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    json.decodeFromString<LeaderboardResponseDto>(body).entries
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }

    suspend fun uploadScore(record: DinoTaskRecord): Boolean =
        withContext(Dispatchers.IO) {
            if (!isConfigured) return@withContext false
            runCatching {
                val endpoint = "${baseUrl.trimEnd('/')}/api/tactics/score"
                val payload = json.encodeToString(
                    ScoreUploadDto(
                        taskId = record.taskId,
                        nickname = record.nickname,
                        completedCount = record.completedCount,
                        totalCount = record.totalCount,
                        livesLeft = record.livesLeft,
                        elapsedMs = record.elapsedMs
                    )
                )
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                try {
                    conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    conn.responseCode in 200..299
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(false)
        }

    companion object {
        /**
         * Dejar vacío hasta desplegar `cloudflare/dino-tactics-worker`.
         * Ejemplo tras desplegar: `https://dino-tactics-leaderboard.<subdominio>.workers.dev`
         */
        const val LEADERBOARD_BASE_URL: String = ""
    }
}
