package com.chessvoice.app.core.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Almacenamiento local cifrado para el `Google idToken` usando **Android Keystore (AES-256-GCM)**
 * sin dependencias externas (AUT-CHESSVOICE-27).
 * - Nunca escribe el token en logs ni en archivos `.txt` de diagnóstico.
 * - Conserva además la fecha de la última sincronización exitosa (`last_sync_epoch_ms`).
 */
class SecureGoogleTokenStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun saveToken(idToken: String) {
        val clean = idToken.trim()
        if (clean.isEmpty()) return
        val encrypted = encrypt(clean)
        if (encrypted != null) {
            prefs.edit()
                .putString(KEY_TOKEN_ENC, encrypted)
                .apply()
        }
    }

    @Synchronized
    fun loadToken(): String? {
        val blob = prefs.getString(KEY_TOKEN_ENC, null) ?: return null
        return decrypt(blob)
    }

    @Synchronized
    fun hasToken(): Boolean = !loadToken().isNullOrBlank()

    @Synchronized
    fun clearToken() {
        prefs.edit().remove(KEY_TOKEN_ENC).apply()
    }

    @Synchronized
    fun saveLastSyncEpochMs(epochMs: Long) {
        if (epochMs > 0L) {
            prefs.edit().putLong(KEY_LAST_SYNC_MS, epochMs).apply()
        }
    }

    @Synchronized
    fun loadLastSyncEpochMs(): Long = prefs.getLong(KEY_LAST_SYNC_MS, 0L)

    @Synchronized
    fun clearLastSyncEpochMs() {
        prefs.edit().remove(KEY_LAST_SYNC_MS).apply()
    }

    /**
     * UUID aleatorio de instalación (sin PII) para detectar si otro dispositivo abrió
     * sesión con la misma cuenta de Google (`AUT-76`).
     */
    @Synchronized
    fun getOrCreateSessionDeviceId(): String {
        val existing = prefs.getString(KEY_SESSION_DEVICE_ID, null)?.trim().orEmpty()
        if (existing.length >= 8) return existing
        val created = java.util.UUID.randomUUID().toString()
        prefs.edit().putString(KEY_SESSION_DEVICE_ID, created).apply()
        return created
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
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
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
        private const val PREFS_NAME = "reyes_secure_auth_v1"
        private const val KEY_TOKEN_ENC = "google_id_token_gcm"
        private const val KEY_LAST_SYNC_MS = "last_cloud_sync_epoch_ms"
        private const val KEY_SESSION_DEVICE_ID = "session_device_uuid_v1"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "reyes_google_id_token_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
