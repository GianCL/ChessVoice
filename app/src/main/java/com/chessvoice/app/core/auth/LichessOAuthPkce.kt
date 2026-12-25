package com.chessvoice.app.core.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Helper puro OAuth 2.0 **PKCE (RFC 7636)** para **Lichess** (`AUT-63-LICHESS-OAUTH-PKCE`).
 * - Sin `client_secret`, sin `WebView`, sin leer cookies de Chrome (cumplimiento Google Play).
 * - Flujo estándar: Chrome Custom Tabs / navegador del sistema -> deep link `com.chessvoice.app://oauth/lichess`.
 */
object LichessOAuthPkce {
    const val AUTHORIZE_URL = "https://lichess.org/oauth"
    const val TOKEN_URL = "https://lichess.org/api/token"
    const val ACCOUNT_URL = "https://lichess.org/api/account"
    const val CLIENT_ID = "com.chessvoice.app"
    const val REDIRECT_URI = "com.chessvoice.app://oauth/lichess"
    const val REDIRECT_SCHEME = "com.chessvoice.app"
    const val REDIRECT_HOST = "oauth"
    const val REDIRECT_PATH = "/lichess"
    const val DEFAULT_SCOPE = ""
    const val CHESS_COM_HELP_URL = "https://www.chess.com/member"

    private val jsonParser = Json { ignoreUnknownKeys = true }

    data class PkceRequest(
        val codeVerifier: String,
        val codeChallenge: String,
        val state: String,
        val authorizeUrl: String
    )

    sealed interface CallbackResult {
        data class Authorized(val code: String, val state: String) : CallbackResult
        data class Denied(val error: String) : CallbackResult
        data object StateMismatch : CallbackResult
        data object Invalid : CallbackResult
    }

    data class TokenResponse(
        val accessToken: String,
        val tokenType: String = "Bearer",
        val expiresInSeconds: Long = 0L
    )

    data class AccountInfo(
        val id: String,
        val username: String
    )

    fun generateCodeVerifier(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(64)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun generateState(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun computeCodeChallengeS256(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(StandardCharsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun buildAuthorizeUrl(
        clientId: String = CLIENT_ID,
        redirectUri: String = REDIRECT_URI,
        codeChallenge: String,
        state: String,
        scope: String = DEFAULT_SCOPE
    ): String {
        val enc = { v: String -> URLEncoder.encode(v, StandardCharsets.UTF_8.name()) }
        val sb = StringBuilder(AUTHORIZE_URL)
            .append("?response_type=code")
            .append("&client_id=").append(enc(clientId))
            .append("&redirect_uri=").append(enc(redirectUri))
            .append("&code_challenge_method=S256")
            .append("&code_challenge=").append(enc(codeChallenge))
            .append("&state=").append(enc(state))
        val cleanScope = scope.trim()
        if (cleanScope.isNotEmpty()) {
            sb.append("&scope=").append(enc(cleanScope))
        }
        return sb.toString()
    }

    fun createAuthorizationRequest(
        clientId: String = CLIENT_ID,
        redirectUri: String = REDIRECT_URI,
        scope: String = DEFAULT_SCOPE,
        random: SecureRandom = SecureRandom()
    ): PkceRequest {
        val verifier = generateCodeVerifier(random)
        val challenge = computeCodeChallengeS256(verifier)
        val state = generateState(random)
        val url = buildAuthorizeUrl(
            clientId = clientId,
            redirectUri = redirectUri,
            codeChallenge = challenge,
            state = state,
            scope = scope
        )
        return PkceRequest(
            codeVerifier = verifier,
            codeChallenge = challenge,
            state = state,
            authorizeUrl = url
        )
    }

    fun isLichessRedirectUri(rawUri: String?): Boolean {
        if (rawUri.isNullOrBlank()) return false
        return runCatching {
            val uri = URI(rawUri.trim())
            uri.scheme.equals(REDIRECT_SCHEME, ignoreCase = true) &&
                uri.host.equals(REDIRECT_HOST, ignoreCase = true) &&
                (uri.path ?: "").startsWith(REDIRECT_PATH)
        }.getOrDefault(false)
    }

    fun parseRedirectCallback(rawUri: String?, expectedState: String): CallbackResult {
        if (rawUri.isNullOrBlank() || !isLichessRedirectUri(rawUri)) return CallbackResult.Invalid
        return runCatching {
            val uri = URI(rawUri.trim())
            val params = (uri.rawQuery ?: "").split("&").mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) null else {
                    val k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
                    val v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                    k to v
                }
            }.toMap()
            val err = params["error"]
            if (!err.isNullOrBlank()) {
                return@runCatching CallbackResult.Denied(err)
            }
            val code = params["code"]?.trim().orEmpty()
            val state = params["state"]?.trim().orEmpty()
            if (code.isEmpty() || state.isEmpty()) return@runCatching CallbackResult.Invalid
            if (!constantTimeEquals(state, expectedState.trim())) {
                return@runCatching CallbackResult.StateMismatch
            }
            CallbackResult.Authorized(code = code, state = state)
        }.getOrDefault(CallbackResult.Invalid)
    }

    fun buildTokenFormBody(
        code: String,
        codeVerifier: String,
        clientId: String = CLIENT_ID,
        redirectUri: String = REDIRECT_URI
    ): String {
        val enc = { v: String -> URLEncoder.encode(v, StandardCharsets.UTF_8.name()) }
        return buildString {
            append("grant_type=authorization_code")
            append("&code=").append(enc(code.trim()))
            append("&code_verifier=").append(enc(codeVerifier.trim()))
            append("&redirect_uri=").append(enc(redirectUri.trim()))
            append("&client_id=").append(enc(clientId.trim()))
        }
    }

    fun parseTokenResponseJson(rawJson: String): TokenResponse? = runCatching {
        val obj = jsonParser.parseToJsonElement(rawJson).jsonObject
        val token = obj["access_token"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (token.isEmpty()) return@runCatching null
        val type = obj["token_type"]?.jsonPrimitive?.content?.trim().orEmpty().ifEmpty { "Bearer" }
        val exp = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 0L
        TokenResponse(accessToken = token, tokenType = type, expiresInSeconds = exp)
    }.getOrNull()

    fun parseAccountJson(rawJson: String): AccountInfo? = runCatching {
        val obj = jsonParser.parseToJsonElement(rawJson).jsonObject
        val username = obj["username"]?.jsonPrimitive?.content?.trim().orEmpty()
        val id = obj["id"]?.jsonPrimitive?.content?.trim().orEmpty().ifEmpty { username.lowercase() }
        if (username.isEmpty()) return@runCatching null
        AccountInfo(id = id, username = username)
    }.getOrNull()

    suspend fun exchangeCodeForToken(
        code: String,
        codeVerifier: String,
        clientId: String = CLIENT_ID,
        redirectUri: String = REDIRECT_URI
    ): TokenResponse? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(TOKEN_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                setRequestProperty("Accept", "application/json")
            }
            val payload = buildTokenFormBody(code, codeVerifier, clientId, redirectUri).toByteArray(StandardCharsets.UTF_8)
            conn.outputStream.use { it.write(payload) }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext null
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { it.readText() }
            conn.disconnect()
            parseTokenResponseJson(body)
        }.getOrNull()
    }

    suspend fun fetchVerifiedAccount(accessToken: String): AccountInfo? = withContext(Dispatchers.IO) {
        if (accessToken.isBlank()) return@withContext null
        runCatching {
            val conn = (URL(ACCOUNT_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Authorization", "Bearer ${accessToken.trim()}")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext null
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { it.readText() }
            conn.disconnect()
            parseAccountJson(body)
        }.getOrNull()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(
            a.toByteArray(StandardCharsets.UTF_8),
            b.toByteArray(StandardCharsets.UTF_8)
        )
}
