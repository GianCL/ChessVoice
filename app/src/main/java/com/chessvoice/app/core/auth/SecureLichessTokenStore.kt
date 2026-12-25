package com.chessvoice.app.core.auth

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.content.edit
import androidx.core.net.toUri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Almacenamiento local cifrado con **Android Keystore (AES-256-GCM)** para Lichess OAuth 2.0 PKCE
 * (`AUT-63-LICHESS-OAUTH-PKCE`), siguiendo la misma estrategia de `SecureGoogleTokenStore`.
 * - Nunca escribe tokens ni `code_verifier` en logs ni en texto plano.
 */
class SecureLichessTokenStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun saveAccessToken(token: String, verifiedUsername: String) {
        val cleanToken = token.trim()
        val cleanUser = verifiedUsername.trim()
        if (cleanToken.isEmpty() || cleanUser.isEmpty()) return
        val enc = encrypt(cleanToken) ?: return
        prefs.edit {
            putString(KEY_TOKEN_ENC, enc)
            putString(KEY_VERIFIED_USERNAME, cleanUser)
            remove(KEY_PENDING_VERIFIER_ENC)
            remove(KEY_PENDING_STATE_ENC)
        }
    }

    @Synchronized
    fun loadAccessToken(): String? = prefs.getString(KEY_TOKEN_ENC, null)?.let { decrypt(it) }

    @Synchronized
    fun loadVerifiedUsername(): String = prefs.getString(KEY_VERIFIED_USERNAME, null)?.trim().orEmpty()

    @Synchronized
    fun isConnected(): Boolean = !loadAccessToken().isNullOrBlank() && loadVerifiedUsername().isNotBlank()

    @Synchronized
    fun savePendingPkce(codeVerifier: String, state: String) {
        val encV = encrypt(codeVerifier) ?: return
        val encS = encrypt(state) ?: return
        prefs.edit {
            putString(KEY_PENDING_VERIFIER_ENC, encV)
            putString(KEY_PENDING_STATE_ENC, encS)
        }
    }

    @Synchronized
    fun loadPendingPkce(): Pair<String, String>? {
        val v = prefs.getString(KEY_PENDING_VERIFIER_ENC, null)?.let { decrypt(it) } ?: return null
        val s = prefs.getString(KEY_PENDING_STATE_ENC, null)?.let { decrypt(it) } ?: return null
        return if (v.isNotBlank() && s.isNotBlank()) v to s else null
    }

    @Synchronized
    fun clearPendingPkce() {
        prefs.edit {
            remove(KEY_PENDING_VERIFIER_ENC)
            remove(KEY_PENDING_STATE_ENC)
        }
    }

    @Synchronized
    fun clearAll() {
        prefs.edit { clear() }
    }

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            gen.init(spec)
            gen.generateKey()
        }
    }.getOrNull()

    private fun encrypt(plainText: String): String? = runCatching {
        val key = getOrCreateKey() ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(cipher.doFinal(plainText.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        "$ivB64:$dataB64"
    }.getOrNull()

    private fun decrypt(blob: String): String? = runCatching {
        val parts = blob.split(":")
        if (parts.size != 2) return null
        val key = getOrCreateKey() ?: return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val PREFS_NAME = "reyes_secure_lichess_v1"
        private const val KEY_TOKEN_ENC = "lichess_access_token_gcm"
        private const val KEY_VERIFIED_USERNAME = "lichess_verified_username"
        private const val KEY_PENDING_VERIFIER_ENC = "lichess_pkce_verifier_gcm"
        private const val KEY_PENDING_STATE_ENC = "lichess_pkce_state_gcm"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "reyes_lichess_oauth_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/**
 * Estado observable ligero y coordinador de Chrome Custom Tabs + callback deep link para Lichess.
 */
object LichessOAuthUiState {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var verifiedUsername by mutableStateOf("")
        private set
    var isConnecting by mutableStateOf(false)
        private set
    var statusMessage by mutableStateOf<String?>(null)
        private set

    fun hydrate(context: Context) {
        val store = SecureLichessTokenStore(context.applicationContext)
        verifiedUsername = if (store.isConnected()) store.loadVerifiedUsername() else ""
    }

    fun startOAuthFlow(context: Context) {
        val appCtx = context.applicationContext
        val req = LichessOAuthPkce.createAuthorizationRequest()
        SecureLichessTokenStore(appCtx).savePendingPkce(req.codeVerifier, req.state)
        isConnecting = true
        statusMessage = "Abriendo Lichess en Chrome…"
        val launched = launchCustomTabOrBrowser(context, req.authorizeUrl)
        if (!launched) {
            isConnecting = false
            statusMessage = "No se encontró un navegador disponible para conectar con Lichess."
        }
    }

    fun handleRedirectUri(context: Context, rawUri: String?, onVerified: (String) -> Unit = {}) {
        if (!LichessOAuthPkce.isLichessRedirectUri(rawUri)) return
        val appCtx = context.applicationContext
        val store = SecureLichessTokenStore(appCtx)
        val pending = store.loadPendingPkce()
        if (pending == null) {
            isConnecting = false
            statusMessage = "Sesión de autorización expirada. Intenta conectar de nuevo."
            return
        }
        val (verifier, expectedState) = pending
        when (val result = LichessOAuthPkce.parseRedirectCallback(rawUri, expectedState)) {
            is LichessOAuthPkce.CallbackResult.Authorized -> {
                isConnecting = true
                statusMessage = "Verificando cuenta en Lichess…"
                ioScope.launch {
                    val tokenResp = LichessOAuthPkce.exchangeCodeForToken(result.code, verifier)
                    if (tokenResp == null) {
                        store.clearPendingPkce()
                        isConnecting = false
                        statusMessage = "No se pudo completar la autorización con Lichess."
                        return@launch
                    }
                    val account = LichessOAuthPkce.fetchVerifiedAccount(tokenResp.accessToken)
                    if (account == null) {
                        store.clearPendingPkce()
                        isConnecting = false
                        statusMessage = "Token recibido, pero no se pudo leer el perfil de Lichess."
                        return@launch
                    }
                    store.saveAccessToken(tokenResp.accessToken, account.username)
                    verifiedUsername = account.username
                    isConnecting = false
                    statusMessage = "Cuenta Lichess verificada: ${account.username}"
                    onVerified(account.username)
                }
            }
            is LichessOAuthPkce.CallbackResult.Denied -> {
                store.clearPendingPkce()
                isConnecting = false
                statusMessage = "Conexión con Lichess cancelada."
            }
            LichessOAuthPkce.CallbackResult.StateMismatch -> {
                store.clearPendingPkce()
                isConnecting = false
                statusMessage = "Verificación de seguridad inválida (state). Reintenta conectar."
            }
            LichessOAuthPkce.CallbackResult.Invalid -> {
                store.clearPendingPkce()
                isConnecting = false
                statusMessage = "Respuesta OAuth de Lichess incompleta."
            }
        }
    }

    fun disconnect(context: Context) {
        SecureLichessTokenStore(context.applicationContext).clearAll()
        verifiedUsername = ""
        isConnecting = false
        statusMessage = "Cuenta Lichess desconectada."
    }

    fun launchCustomTabOrBrowser(context: Context, url: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
            putExtras(
                Bundle().apply {
                    putBinder("android.support.customtabs.extra.SESSION", null)
                    putInt("android.support.customtabs.extra.TITLE_VISIBILITY", 1)
                }
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
