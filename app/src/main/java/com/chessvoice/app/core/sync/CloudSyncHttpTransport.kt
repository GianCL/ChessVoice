package com.chessvoice.app.core.sync

import com.chessvoice.app.core.tactics.DinoLeaderboardClient
import com.chessvoice.core.data.AcademyProgressState
import com.chessvoice.core.data.CloudDinoRecordsSnapshot
import com.chessvoice.core.data.CloudProfileSnapshot
import com.chessvoice.core.data.CloudProgressMerger
import com.chessvoice.core.data.CloudProgressSnapshot
import com.chessvoice.core.data.CloudPullResult
import com.chessvoice.core.data.CloudPushResult
import com.chessvoice.core.data.CloudSyncTransport
import com.chessvoice.core.data.CoachProgressState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable
private data class SyncPullResponseDto(
    val exists: Boolean = false,
    val playerId: String = "",
    val profileJson: String = "{}",
    val academyJson: String = "{}",
    val coachJson: String = "{}",
    val dinoRecordsJson: String = "{}",
    val updatedAt: Long = 0L,
    val sessionDeviceId: String = ""
)

@Serializable
private data class SyncPushRequestDto(
    val playerId: String,
    val profileJson: String,
    val academyJson: String,
    val coachJson: String,
    val dinoRecordsJson: String,
    val updatedAt: Long,
    val sessionDeviceId: String = ""
)

@Serializable
private data class SyncPushResponseDto(
    val ok: Boolean = false,
    val updated: Boolean = false,
    val updatedAt: Long = 0L,
    val playerId: String = ""
)

/**
 * Transporte HTTPS hacia el Worker gratuito de Cloudflare + D1 (AUT-CHESSVOICE-27).
 * Envía `Authorization: Bearer <Google idToken>` únicamente por HTTPS y nunca lo registra en logs.
 */
class CloudSyncHttpTransport(
    private val baseUrl: String = DinoLeaderboardClient.LEADERBOARD_BASE_URL
) : CloudSyncTransport {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override suspend fun pull(idToken: String): CloudPullResult = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) return@withContext CloudPullResult.OfflineOrError("sin_url")
        runCatching {
            val endpoint = "${baseUrl.trimEnd('/')}/api/sync/pull"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("Authorization", "Bearer $idToken")
            }
            try {
                when (conn.responseCode) {
                    401, 403 -> CloudPullResult.Unauthorized
                    in 200..299 -> {
                        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val dto = json.decodeFromString<SyncPullResponseDto>(body)
                        if (!dto.exists) {
                            CloudPullResult.Empty
                        } else {
                            val profile = runCatching {
                                json.decodeFromString<CloudProfileSnapshot>(dto.profileJson)
                            }.getOrDefault(CloudProfileSnapshot(playerId = dto.playerId))
                            val academy = runCatching {
                                json.decodeFromString<AcademyProgressState>(dto.academyJson)
                            }.getOrDefault(AcademyProgressState())
                            val coach = runCatching {
                                json.decodeFromString<CoachProgressState>(dto.coachJson)
                            }.getOrDefault(CoachProgressState())
                            val dino = runCatching {
                                json.decodeFromString<CloudDinoRecordsSnapshot>(dto.dinoRecordsJson)
                            }.getOrDefault(CloudDinoRecordsSnapshot())
                            CloudPullResult.Found(
                                CloudProgressSnapshot(
                                    playerId = dto.playerId,
                                    profile = profile,
                                    academy = academy,
                                    coach = coach,
                                    dinoRecords = dino,
                                    updatedAtEpochMs = dto.updatedAt,
                                    sessionDeviceId = dto.sessionDeviceId.ifBlank { profile.sessionDeviceId }
                                )
                            )
                        }
                    }
                    else -> CloudPullResult.OfflineOrError("http_${conn.responseCode}")
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse { CloudPullResult.OfflineOrError("network") }
    }

    override suspend fun push(idToken: String, snapshot: CloudProgressSnapshot): CloudPushResult =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) return@withContext CloudPushResult.OfflineOrError("sin_url")
            runCatching {
                val endpoint = "${baseUrl.trimEnd('/')}/api/sync/push"
                val payload = json.encodeToString(
                    SyncPushRequestDto(
                        playerId = snapshot.playerId,
                        profileJson = CloudProgressMerger.encodeProfile(snapshot.profile),
                        academyJson = CloudProgressMerger.encodeAcademy(snapshot.academy),
                        coachJson = CloudProgressMerger.encodeCoach(snapshot.coach),
                        dinoRecordsJson = CloudProgressMerger.encodeDinoRecords(snapshot.dinoRecords),
                        updatedAt = snapshot.updatedAtEpochMs,
                        sessionDeviceId = snapshot.sessionDeviceId
                    )
                )
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 6_000
                    readTimeout = 6_000
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Authorization", "Bearer $idToken")
                }
                try {
                    conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    when (conn.responseCode) {
                        401, 403 -> CloudPushResult.Unauthorized
                        in 200..299 -> {
                            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                            val dto = json.decodeFromString<SyncPushResponseDto>(body)
                            if (dto.updated) {
                                CloudPushResult.Updated(
                                    updatedAtEpochMs = dto.updatedAt,
                                    canonicalPlayerId = dto.playerId.ifBlank { snapshot.playerId }
                                )
                            } else {
                                CloudPushResult.CloudNewer(
                                    serverUpdatedAtEpochMs = dto.updatedAt,
                                    canonicalPlayerId = dto.playerId.ifBlank { snapshot.playerId }
                                )
                            }
                        }
                        else -> CloudPushResult.OfflineOrError("http_${conn.responseCode}")
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrElse { CloudPushResult.OfflineOrError("network") }
        }
}
