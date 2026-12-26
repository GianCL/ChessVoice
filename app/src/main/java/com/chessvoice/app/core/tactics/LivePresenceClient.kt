package com.chessvoice.app.core.tactics

import android.content.Context
import com.chessvoice.core.data.FilePlayerProfileStore
import com.chessvoice.core.data.LiveActivityType
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.PresenceUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

@Serializable
private data class PresencePingPayload(
    val playerId: String,
    val displayName: String,
    val countryCode: String = "",
    val activityType: String = LiveActivityType.IDLE.name,
    val activityLabel: String = "",
    val activeMatchId: String? = null
)

@Serializable
private data class PresenceListResponseDto(
    val ok: Boolean = false,
    val nowMs: Long = 0L,
    val onlineWindowMs: Long = LivePresencePolicy.ONLINE_WINDOW_MS,
    val users: List<PresenceUser> = emptyList()
)

data class LocalPresenceIdentity(
    val playerId: String,
    val displayName: String,
    val countryCode: String
)

/**
 * Cliente HTTP ligero para presencia en vivo (`AUT-70`):
 * - Envía latidos (`POST /api/presence/ping`) solo para perfiles válidos (nunca invitados).
 * - Consulta `GET /api/presence/list` y degrada limpiamente (`null`) si no hay red o el
 *   Worker aún no expone el endpoint, conservando la lista LAN local intacta.
 */
class LivePresenceClient(
    private val baseUrl: String = DinoLeaderboardClient.LEADERBOARD_BASE_URL
) {
    private val json = Json { ignoreUnknownKeys = true }

    val isConfigured: Boolean
        get() = baseUrl.isNotBlank()

    suspend fun sendPing(
        identity: LocalPresenceIdentity,
        activityType: LiveActivityType = LiveActivityType.IDLE,
        activityLabel: String = "",
        activeMatchId: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext false
        val safeName = LivePresencePolicy.sanitizeDisplayName(identity.displayName)
        if (identity.playerId.isBlank() || !LivePresencePolicy.isValidPresenceName(safeName)) {
            return@withContext false
        }
        runCatching {
            val endpoint = "${baseUrl.trimEnd('/')}/api/presence/ping"
            val payload = json.encodeToString(
                PresencePingPayload(
                    playerId = identity.playerId.trim(),
                    displayName = safeName,
                    countryCode = identity.countryCode.trim().uppercase().take(2),
                    activityType = activityType.name,
                    activityLabel = LivePresencePolicy.sanitizeActivityLabel(activityLabel),
                    activeMatchId = LivePresencePolicy.sanitizeMatchId(activeMatchId)
                )
            )
            val conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 4_000
                readTimeout = 4_000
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

    suspend fun fetchPresenceList(excludePlayerId: String = ""): List<PresenceUser>? = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext null
        runCatching {
            val query = if (excludePlayerId.isNotBlank()) {
                "?excludePlayerId=${URLEncoder.encode(excludePlayerId.trim(), "UTF-8")}"
            } else {
                ""
            }
            val endpoint = "${baseUrl.trimEnd('/')}/api/presence/list$query"
            val conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 4_000
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val parsed = json.decodeFromString<PresenceListResponseDto>(body)
                if (!parsed.ok) return@runCatching null
                val refNow = if (parsed.nowMs > 0L) parsed.nowMs else System.currentTimeMillis()
                LivePresencePolicy.sanitizeAndSortUsers(
                    rawUsers = parsed.users,
                    nowMs = refNow,
                    excludePlayerId = excludePlayerId
                )
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    companion object {
        val shared: LivePresenceClient by lazy { LivePresenceClient() }

        fun loadLocalIdentity(context: Context): LocalPresenceIdentity? = runCatching {
            val store = FilePlayerProfileStore(File(context.filesDir, "player_profile_v1.json"))
            val profile = store.load()
            if (profile.offlineOnly || profile.playerId.isBlank()) return@runCatching null
            val candidateName = profile.displayName
                .ifBlank { profile.fullIdentityDisplayName }
                .ifBlank { profile.rankingDisplayName }
            val safeName = LivePresencePolicy.sanitizeDisplayName(candidateName)
            if (!LivePresencePolicy.isValidPresenceName(safeName)) return@runCatching null
            LocalPresenceIdentity(
                playerId = profile.playerId.trim(),
                displayName = safeName,
                countryCode = profile.countryCode.trim().uppercase().take(2)
            )
        }.getOrNull()
    }
}
