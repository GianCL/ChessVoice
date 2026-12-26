package com.chessvoice.app.core.tactics

import com.chessvoice.core.data.LiveChallengePayload
import com.chessvoice.core.data.LiveChallengeStatus
import com.chessvoice.core.data.LiveMatchSnapshot
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.LiveSpectatorPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

@Serializable
private data class LiveStateResponseDto(
    val ok: Boolean = false,
    val match: LiveMatchSnapshot? = null
)

@Serializable
private data class ChallengeInboxResponseDto(
    val ok: Boolean = false,
    val challenges: List<LiveChallengePayload> = emptyList()
)

@Serializable
private data class ChallengeRespondRequestDto(
    val challengeId: String,
    val playerId: String,
    val status: String
)

@Serializable
private data class ChallengeRespondResponseDto(
    val ok: Boolean = false,
    val challenge: LiveChallengePayload? = null
)

/**
 * Cliente HTTP ligero para transmisión en vivo (`Ver en vivo`) y desafíos entre alumnos (`AUT-77`).
 * - Degrada limpiamente offline sin lanzar excepciones ni exponer correos/tokens/sid.
 */
class LiveMatchBroadcastClient(
    private val baseUrl: String = DinoLeaderboardClient.LEADERBOARD_BASE_URL
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val isConfigured: Boolean
        get() = baseUrl.isNotBlank()

    suspend fun updateLiveMatch(snapshot: LiveMatchSnapshot): Boolean = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext false
        val safeMatchId = LivePresencePolicy.sanitizeMatchId(snapshot.matchId) ?: return@withContext false
        val sanitized = snapshot.copy(
            matchId = safeMatchId,
            whiteName = LivePresencePolicy.sanitizeDisplayName(snapshot.whiteName).ifBlank { "Blancas" },
            blackName = LivePresencePolicy.sanitizeDisplayName(snapshot.blackName).ifBlank { "Negras" }
        )
        runCatching {
            val endpoint = "${baseUrl.trimEnd('/')}/api/live/update"
            val payload = json.encodeToString(sanitized)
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

    suspend fun fetchLiveMatchState(matchId: String): LiveMatchSnapshot? = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext null
        val safeId = LivePresencePolicy.sanitizeMatchId(matchId) ?: return@withContext null
        runCatching {
            val endpoint = "${baseUrl.trimEnd('/')}/api/live/state?matchId=${URLEncoder.encode(safeId, "UTF-8")}"
            val conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 4_000
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val dto = json.decodeFromString<LiveStateResponseDto>(body)
                if (!dto.ok) return@runCatching null
                dto.match
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun sendChallenge(challenge: LiveChallengePayload): Boolean = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext false
        if (!LivePresencePolicy.isValidPresenceName(challenge.fromName)) return@withContext false
        runCatching {
            val endpoint = "${baseUrl.trimEnd('/')}/api/challenges/send"
            val payload = json.encodeToString(challenge)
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

    suspend fun fetchChallengeInbox(playerId: String): List<LiveChallengePayload>? = withContext(Dispatchers.IO) {
        if (!isConfigured || playerId.isBlank()) return@withContext null
        runCatching {
            val endpoint = "${baseUrl.trimEnd('/')}/api/challenges/inbox?playerId=${URLEncoder.encode(playerId.trim(), "UTF-8")}"
            val conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 4_000
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val dto = json.decodeFromString<ChallengeInboxResponseDto>(body)
                if (!dto.ok) null else dto.challenges
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun fetchOutgoingChallenges(playerId: String): List<LiveChallengePayload>? = withContext(Dispatchers.IO) {
        if (!isConfigured || playerId.isBlank()) return@withContext null
        runCatching {
            val endpoint = "${baseUrl.trimEnd('/')}/api/challenges/outgoing?playerId=${URLEncoder.encode(playerId.trim(), "UTF-8")}"
            val conn = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 4_000
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val dto = json.decodeFromString<ChallengeInboxResponseDto>(body)
                if (!dto.ok) null else dto.challenges
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun respondToChallenge(
        challengeId: String,
        playerId: String,
        status: LiveChallengeStatus
    ): LiveChallengePayload? = withContext(Dispatchers.IO) {
        if (!isConfigured || challengeId.isBlank() || playerId.isBlank()) return@withContext null
        runCatching {
            val endpoint = "${baseUrl.trimEnd('/')}/api/challenges/respond"
            val payload = json.encodeToString(
                ChallengeRespondRequestDto(
                    challengeId = challengeId.trim(),
                    playerId = playerId.trim(),
                    status = status.wireValue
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
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val dto = json.decodeFromString<ChallengeRespondResponseDto>(body)
                if (!dto.ok) null else dto.challenge
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    companion object {
        val shared: LiveMatchBroadcastClient by lazy { LiveMatchBroadcastClient() }

        /**
         * Garantía central para pruebas y UI: la vista espectador jamás oculta piezas.
         */
        fun resolveSpectatorHidePieces(mode: String): Boolean =
            LiveSpectatorPolicy.resolveHidePiecesForSpectator(mode)
    }
}
