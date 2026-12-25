package com.chessvoice.app.core.tactics

import com.chessvoice.core.data.DinoLeaderboardEntry
import com.chessvoice.core.data.DinoLeaderboardGuards
import com.chessvoice.core.data.DinoRankingComparator
import com.chessvoice.core.data.DinoRankingScope
import com.chessvoice.core.data.DinoScoreSubmitResult
import com.chessvoice.core.data.DinoTaskRecord
import com.chessvoice.core.data.PlayerProfileState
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
    val scope: String = "global",
    val limit: Int = 100,
    val entries: List<DinoLeaderboardEntry> = emptyList()
)

@Serializable
private data class ScoreUploadDto(
    val taskId: String,
    val playerId: String,
    val nickname: String,
    val displayName: String = "",
    val givenNames: String = "",
    val paternalSurname: String = "",
    val maternalSurname: String = "",
    val fideId: String = "",
    val fideTitle: String = "",
    val email: String = "",
    val fullName: String = "",
    val age: Int = 0,
    val category: String = "Libre",
    val academy: String = PlayerProfileState.DEFAULT_ACADEMY,
    val countryCode: String,
    val city: String,
    val completedCount: Int,
    val totalCount: Int,
    val livesLeft: Int,
    val elapsedMs: Long
)

@Serializable
private data class PlayerProfileUploadDto(
    val playerId: String,
    val email: String,
    val fullName: String,
    val age: Int,
    val academy: String,
    val countryCode: String,
    val city: String
)

/**
 * Cliente HTTP en vivo para el Worker gratuito de Cloudflare + D1 (AUT-CHESSVOICE-22).
 * Soporta 4 ámbitos (Local en dispositivo; Ciudad, País y Mundial con tope Top 100 en vivo).
 * Si [baseUrl] está vacío o no hay red, degrada limpiamente 100 % offline sin errores ni cierres.
 */
class DinoLeaderboardClient(
    private val baseUrl: String = LEADERBOARD_BASE_URL
) {
    private val json = Json { ignoreUnknownKeys = true }

    val isConfigured: Boolean
        get() = baseUrl.isNotBlank()

    suspend fun fetchLeaderboard(
        taskId: String,
        scope: DinoRankingScope,
        countryCode: String,
        city: String,
        limit: Int = DinoRankingComparator.MAX_TOP_RANK
    ): List<DinoLeaderboardEntry>? =
        withContext(Dispatchers.IO) {
            if (!isConfigured || scope == DinoRankingScope.LOCAL) return@withContext null
            runCatching {
                val safeLimit = limit.coerceIn(1, DinoRankingComparator.MAX_TOP_RANK)
                val encTask = URLEncoder.encode(taskId, "UTF-8")
                val encCountry = URLEncoder.encode(DinoRankingComparator.normalizeCountryCode(countryCode), "UTF-8")
                val encCity = URLEncoder.encode(DinoRankingComparator.cleanCityDisplay(city), "UTF-8")
                val endpoint = "${baseUrl.trimEnd('/')}/api/tactics/leaderboard" +
                    "?taskId=$encTask&scope=${scope.apiKey}&country=$encCountry&city=$encCity&limit=$safeLimit"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    json.decodeFromString<LeaderboardResponseDto>(body).entries
                        .let(DinoLeaderboardGuards::filterAndReindexEntries)
                        .take(DinoRankingComparator.MAX_TOP_RANK)
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }

    suspend fun submitScore(record: DinoTaskRecord): DinoScoreSubmitResult? =
        withContext(Dispatchers.IO) {
            if (!isConfigured) return@withContext null
            val effectiveName = record.fullName.ifBlank { record.publicName }
            if (!DinoLeaderboardGuards.isValidRankedName(effectiveName)) return@withContext null
            runCatching {
                val endpoint = "${baseUrl.trimEnd('/')}/api/tactics/score"
                val payload = json.encodeToString(
                    ScoreUploadDto(
                        taskId = record.taskId,
                        playerId = record.playerId,
                        nickname = record.publicName,
                        displayName = record.publicName,
                        givenNames = record.givenNames,
                        paternalSurname = record.paternalSurname,
                        maternalSurname = record.maternalSurname,
                        fideId = record.fideId,
                        fideTitle = record.fideTitle,
                        email = record.email,
                        fullName = record.fullName,
                        age = record.age,
                        category = record.category,
                        academy = record.academy,
                        countryCode = DinoRankingComparator.normalizeCountryCode(record.countryCode),
                        city = DinoRankingComparator.cleanCityDisplay(record.city),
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
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    json.decodeFromString<DinoScoreSubmitResult>(body)
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }

    suspend fun syncProfile(profile: PlayerProfileState): Boolean =
        withContext(Dispatchers.IO) {
            if (!isConfigured || !profile.isReadyForOnlineRanking) return@withContext false
            runCatching {
                val endpoint = "${baseUrl.trimEnd('/')}/api/players/profile"
                val payload = json.encodeToString(
                    PlayerProfileUploadDto(
                        playerId = profile.playerId,
                        email = profile.email,
                        fullName = profile.fullName,
                        age = profile.age,
                        academy = profile.academy,
                        countryCode = DinoRankingComparator.normalizeCountryCode(profile.countryCode),
                        city = DinoRankingComparator.cleanCityDisplay(profile.city)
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
         * Endpoint público en vivo (Cloudflare Workers + D1, coste $0).
         */
        const val LEADERBOARD_BASE_URL: String = "https://dino-tactics-leaderboard.gifer64.workers.dev"

        /** Hook listo para Google Sign-In / Credential Manager (configurar desde Google Cloud Console). */
        const val GOOGLE_WEB_CLIENT_ID: String = ""
    }
}
