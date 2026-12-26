package com.chessvoice.app.core.tactics

import android.content.Context
import android.util.Log
import com.chessvoice.core.data.FilePlayerProfileStore
import com.chessvoice.core.data.LiveActivityType
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.PlayerProfileState
import com.chessvoice.core.data.PresenceListSnapshot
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
 * Cliente HTTP ligero para presencia en vivo (`AUT-70` / `AUT-97`):
 * - Envía latidos (`POST /api/presence/ping`) solo para perfiles válidos (nunca invitados).
 * - Consulta `GET /api/presence/list` sin caché HTTP devolviendo **`serverNowMs`** para evitar
 *   falsos «Desconectado» por desfase de reloj del dispositivo.
 * - Timeout de red `7 s` y logging sanitizado (solo código HTTP y clase de excepción, cero PII).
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
                useCaches = false
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val ok = code in 200..299
                if (!ok) {
                    safeLogWarn("ping_http_error code=$code")
                }
                ok
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            safeLogWarn("ping_exception type=${err.javaClass.simpleName}")
            false
        }
    }

    suspend fun fetchPresenceSnapshot(excludePlayerId: String = ""): PresenceListSnapshot? =
        withContext(Dispatchers.IO) {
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
                    useCaches = false
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("Pragma", "no-cache")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        safeLogWarn("list_http_error code=$code")
                        return@runCatching null
                    }
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val parsed = json.decodeFromString<PresenceListResponseDto>(body)
                    if (!parsed.ok) return@runCatching null
                    val localNow = System.currentTimeMillis()
                    val serverNow = LivePresencePolicy.resolveServerReferenceNowMs(parsed.nowMs, localNow)
                    // Garantiza ventana mínima alineada con cliente (evita falsos offline con Worker legacy 60s)
                    val effectiveWindow = maxOf(parsed.onlineWindowMs, LivePresencePolicy.ONLINE_WINDOW_MS)
                    val users = LivePresencePolicy.sanitizeAndSortUsers(
                        rawUsers = parsed.users,
                        nowMs = serverNow,
                        excludePlayerId = excludePlayerId,
                        windowMs = effectiveWindow
                    )
                    PresenceListSnapshot(
                        users = users,
                        serverNowMs = serverNow,
                        onlineWindowMs = effectiveWindow
                    )
                } finally {
                    conn.disconnect()
                }
            }.getOrElse { err ->
                safeLogWarn("list_exception type=${err.javaClass.simpleName}")
                null
            }
        }

    suspend fun fetchPresenceList(excludePlayerId: String = ""): List<PresenceUser>? =
        fetchPresenceSnapshot(excludePlayerId)?.users

    companion object {
        private const val TAG = "LivePresence"
        private const val TIMEOUT_MS = 7_000

        val shared: LivePresenceClient by lazy { LivePresenceClient() }

        private fun safeLogWarn(msg: String) {
            runCatching { Log.w(TAG, msg) }
        }

        /**
         * Resuelve identidad vigente directamente desde [PlayerProfileState] en memoria
         * (evita leer un JSON antiguo en disco tras login Google o edición de perfil).
         */
        fun resolveIdentity(profile: PlayerProfileState): LocalPresenceIdentity? {
            if (profile.offlineOnly || profile.playerId.isBlank()) return null
            val candidateName = profile.displayName
                .ifBlank { profile.fullIdentityDisplayName }
                .ifBlank { profile.rankingDisplayName }
            val safeName = LivePresencePolicy.sanitizeDisplayName(candidateName)
            if (!LivePresencePolicy.isValidPresenceName(safeName)) return null
            return LocalPresenceIdentity(
                playerId = profile.playerId.trim(),
                displayName = safeName,
                countryCode = profile.countryCode.trim().uppercase().take(2)
            )
        }

        fun loadLocalIdentity(context: Context): LocalPresenceIdentity? = runCatching {
            val store = FilePlayerProfileStore(File(context.filesDir, "player_profile_v1.json"))
            resolveIdentity(store.load())
        }.getOrNull()
    }
}
