package com.chessvoice.app.core.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut33GoogleSignInHelperTest {

    @Test
    fun detectsEmulatorFingerprintsIncludingBlueStacks() {
        assertTrue(
            GoogleSignInHelper.isLikelyEmulator(
                fingerprint = "generic/vbox86p/vbox86p:11",
                model = "SM-S908E",
                hardware = "vbox86",
                manufacturer = "samsung"
            )
        )
        assertTrue(
            GoogleSignInHelper.isLikelyEmulator(
                fingerprint = "google/sdk_gphone64_x86_64/emu64xa:14",
                model = "sdk_gphone64_x86_64",
                hardware = "ranchu",
                manufacturer = "Google"
            )
        )
        assertTrue(
            GoogleSignInHelper.isLikelyEmulator(
                fingerprint = "samsung/p3sxxx/p3s:13",
                model = "BlueStacks",
                hardware = "qcom",
                manufacturer = "BlueStacks"
            )
        )
        assertFalse(
            GoogleSignInHelper.isLikelyEmulator(
                fingerprint = "Redmi/sweet_global/sweet:13/TKQ1.221013.002/V14.0.8.0:user/release-keys",
                model = "M2101K6G",
                hardware = "qcom",
                manufacturer = "Xiaomi"
            )
        )
    }

    @Test
    fun sanitizeErrorMessageRedactsTokensEmailsAndTruncates() {
        assertNull(GoogleSignInHelper.sanitizeErrorMessage("   "))
        val withSecrets = "Fallo para user@gmail.com token eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjMifQ.abc123 Bearer secreto123"
        val sanitized = GoogleSignInHelper.sanitizeErrorMessage(withSecrets)!!
        assertFalse(sanitized.contains("user@gmail.com"))
        assertFalse(sanitized.contains("eyJhbGci"))
        assertFalse(sanitized.contains("secreto123"))
        assertTrue(sanitized.contains("[correo]"))
        assertTrue(sanitized.contains("[oculto]"))

        val longMsg = "Error " + "x".repeat(200)
        val truncated = GoogleSignInHelper.sanitizeErrorMessage(longMsg)!!
        assertTrue(truncated.length <= 96)
        assertTrue(truncated.endsWith("…"))
    }

    @Test
    fun mapCredentialExceptionsProduceClearSpanishMessages() {
        val noCredEmu = GoogleSignInHelper.mapGetCredentialException(
            type = "NoCredentialException",
            rawMessage = "No credentials available",
            isEmulator = true,
            isNoCredential = true
        ) as GoogleSignInResult.Unavailable
        assertTrue(noCredEmu.isEmulator)
        assertTrue(noCredEmu.message.contains("emulador", ignoreCase = true))
        assertTrue(noCredEmu.message.contains("Play Store", ignoreCase = true))

        val unsupported = GoogleSignInHelper.mapGetCredentialException(
            type = "GetCredentialUnsupportedException",
            rawMessage = "Credential Manager unsupported",
            isEmulator = true,
            isUnsupported = true
        ) as GoogleSignInResult.Unavailable
        assertTrue(unsupported.message.contains("Credential Manager", ignoreCase = true))

        val providerCfg = GoogleSignInHelper.mapGetCredentialException(
            type = "GetCredentialProviderConfigurationException",
            rawMessage = "No provider found",
            isEmulator = false,
            isProviderConfig = true
        ) as GoogleSignInResult.Unavailable
        assertTrue(providerCfg.message.contains("Servicios de Google Play", ignoreCase = true))

        val generic = GoogleSignInHelper.mapGetCredentialException(
            type = "androidx.credentials.TYPE_CUSTOM_ERROR",
            rawMessage = "DEVELOPER_ERROR for test@example.com",
            isEmulator = false
        ) as GoogleSignInResult.Error
        assertTrue(generic.message.contains("[TYPE_CUSTOM_ERROR]"))
        assertFalse(generic.message.contains("test@example.com"))
        assertEquals(false, generic.isEmulator)
    }
}
