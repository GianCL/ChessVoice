package com.chessvoice.app.core.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

sealed interface GoogleSignInResult {
    data class Success(
        val email: String,
        val fullName: String,
        val idToken: String = "",
        val photoUrl: String = ""
    ) : GoogleSignInResult

    data object Cancelled : GoogleSignInResult
    data class Unavailable(val message: String, val isEmulator: Boolean = false) : GoogleSignInResult
    data class Error(val message: String, val isEmulator: Boolean = false) : GoogleSignInResult
}

/**
 * Helper nativo de Google Sign-In mediante **AndroidX Credential Manager** (AUT-25B / AUT-33).
 *
 * Estrategia en 2 pasos recomendada por Google:
 * 1. Intenta `GetGoogleIdOption` (One Tap / selector unificado).
 * 2. Ante `NoCredentialException`, `GetCredentialUnsupportedException` o
 *    `GetCredentialProviderConfigurationException`, ejecuta fallback automático a
 *    `GetSignInWithGoogleOption` (selector explícito para botón).
 *
 * Privacidad y seguridad:
 * - Nunca imprime ni registra `idToken`, correo electrónico ni `webClientId` en `logcat`.
 * - Sanitiza y trunca `errorMessage` antes de mostrarlo al usuario.
 */
object GoogleSignInHelper {

    private const val TAG = "GoogleSignIn"
    private const val MAX_ERROR_DETAIL_LEN = 96

    suspend fun signIn(context: Context, webClientId: String): GoogleSignInResult {
        val cleanClientId = webClientId.trim()
        val isEmu = isLikelyEmulator()
        if (cleanClientId.isEmpty()) {
            return GoogleSignInResult.Unavailable(
                message = "OAuth de Google no está configurado en esta compilación. Confirma tu correo abajo o continúa como invitado.",
                isEmulator = isEmu
            )
        }

        val activity = context.findActivity()
            ?: return GoogleSignInResult.Error(
                message = "No se pudo obtener la ventana activa para abrir Google. Puedes ingresar tu correo manualmente.",
                isEmulator = isEmu
            )

        val credentialManager = CredentialManager.create(activity)

        // Paso 1: GetGoogleIdOption
        val firstAttempt = try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(cleanClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val response = credentialManager.getCredential(request = request, context = activity)
            return parseCredentialResponse(response, isEmu)
        } catch (_: GetCredentialCancellationException) {
            safeLogWarn(stage = "one_tap", type = "USER_CANCELLED", isEmu = isEmu)
            return GoogleSignInResult.Cancelled
        } catch (e: NoCredentialException) {
            safeLogWarn(stage = "one_tap", type = e.type, isEmu = isEmu)
            e
        } catch (e: GetCredentialUnsupportedException) {
            safeLogWarn(stage = "one_tap", type = e.type, isEmu = isEmu)
            e
        } catch (e: GetCredentialProviderConfigurationException) {
            safeLogWarn(stage = "one_tap", type = e.type, isEmu = isEmu)
            e
        } catch (e: GoogleIdTokenParsingException) {
            safeLogWarn(stage = "one_tap_parse", type = e.javaClass.simpleName, isEmu = isEmu)
            return GoogleSignInResult.Error(
                message = "No se pudo leer la cuenta de Google (${sanitizeErrorMessage(e.message) ?: "token inválido"}). Ingresa tu correo manualmente.",
                isEmulator = isEmu
            )
        } catch (e: GetCredentialException) {
            safeLogWarn(stage = "one_tap", type = e.type, isEmu = isEmu)
            return mapGetCredentialException(
                type = e.type,
                rawMessage = e.errorMessage?.toString(),
                isEmulator = isEmu
            )
        } catch (e: Exception) {
            safeLogWarn(stage = "one_tap_unexpected", type = e.javaClass.simpleName, isEmu = isEmu)
            return GoogleSignInResult.Error(
                message = "Error inesperado al iniciar con Google (${e.javaClass.simpleName}). Puedes continuar de forma manual.",
                isEmulator = isEmu
            )
        }

        // Paso 2 (fallback automático): GetSignInWithGoogleOption (selector explícito para botón)
        return try {
            val explicitOption = GetSignInWithGoogleOption.Builder(cleanClientId).build()
            val explicitRequest = GetCredentialRequest.Builder()
                .addCredentialOption(explicitOption)
                .build()
            val response = credentialManager.getCredential(request = explicitRequest, context = activity)
            parseCredentialResponse(response, isEmu)
        } catch (_: GetCredentialCancellationException) {
            safeLogWarn(stage = "explicit_button", type = "USER_CANCELLED", isEmu = isEmu)
            GoogleSignInResult.Cancelled
        } catch (e: NoCredentialException) {
            safeLogWarn(stage = "explicit_button", type = e.type, isEmu = isEmu)
            mapGetCredentialException(
                type = e.type,
                rawMessage = e.errorMessage?.toString(),
                isEmulator = isEmu,
                isNoCredential = true
            )
        } catch (e: GetCredentialUnsupportedException) {
            safeLogWarn(stage = "explicit_button", type = e.type, isEmu = isEmu)
            mapGetCredentialException(
                type = e.type,
                rawMessage = e.errorMessage?.toString(),
                isEmulator = isEmu,
                isUnsupported = true
            )
        } catch (e: GetCredentialProviderConfigurationException) {
            safeLogWarn(stage = "explicit_button", type = e.type, isEmu = isEmu)
            mapGetCredentialException(
                type = e.type,
                rawMessage = e.errorMessage?.toString(),
                isEmulator = isEmu,
                isProviderConfig = true
            )
        } catch (e: GoogleIdTokenParsingException) {
            safeLogWarn(stage = "explicit_parse", type = e.javaClass.simpleName, isEmu = isEmu)
            GoogleSignInResult.Error(
                message = "No se pudo leer la cuenta de Google (${sanitizeErrorMessage(e.message) ?: "token inválido"}). Ingresa tu correo manualmente.",
                isEmulator = isEmu
            )
        } catch (e: GetCredentialException) {
            safeLogWarn(stage = "explicit_button", type = e.type, isEmu = isEmu)
            mapGetCredentialException(
                type = e.type,
                rawMessage = e.errorMessage?.toString(),
                isEmulator = isEmu
            )
        } catch (e: Exception) {
            safeLogWarn(stage = "explicit_unexpected", type = e.javaClass.simpleName, isEmu = isEmu)
            // Conservar diagnóstico del primer intento si el fallback lanzó un fallo genérico
            mapGetCredentialException(
                type = firstAttempt.type,
                rawMessage = firstAttempt.errorMessage?.toString(),
                isEmulator = isEmu,
                isNoCredential = firstAttempt is NoCredentialException,
                isUnsupported = firstAttempt is GetCredentialUnsupportedException,
                isProviderConfig = firstAttempt is GetCredentialProviderConfigurationException
            )
        }
    }

    private fun parseCredentialResponse(
        response: GetCredentialResponse,
        isEmulator: Boolean
    ): GoogleSignInResult {
        val credential = response.credential
        return if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val email = googleCred.id.trim()
            val fullName = buildFullName(
                displayName = googleCred.displayName,
                givenName = googleCred.givenName,
                familyName = googleCred.familyName
            )
            GoogleSignInResult.Success(
                email = email,
                fullName = fullName,
                idToken = googleCred.idToken,
                photoUrl = googleCred.profilePictureUri?.toString().orEmpty()
            )
        } else {
            GoogleSignInResult.Error(
                message = "Google devolvió una credencial no esperada. Puedes escribir tu correo manualmente.",
                isEmulator = isEmulator
            )
        }
    }

    internal fun isLikelyEmulator(
        fingerprint: String = Build.FINGERPRINT.orEmpty(),
        model: String = Build.MODEL.orEmpty(),
        hardware: String = Build.HARDWARE.orEmpty(),
        manufacturer: String = Build.MANUFACTURER.orEmpty()
    ): Boolean {
        val fp = fingerprint.lowercase()
        val mod = model.lowercase()
        val hw = hardware.lowercase()
        val mfg = manufacturer.lowercase()
        return fp.startsWith("generic") ||
            fp.contains("vbox") ||
            fp.contains("emulator") ||
            fp.contains("test-keys") ||
            mod.contains("emulator") ||
            mod.contains("android sdk built for") ||
            mod.contains("bluestacks") ||
            hw.contains("goldfish") ||
            hw.contains("ranchu") ||
            hw.contains("vbox") ||
            hw.contains("bst") ||
            mfg.contains("genymotion") ||
            mfg.contains("bluestacks")
    }

    internal fun mapGetCredentialException(
        type: String,
        rawMessage: String?,
        isEmulator: Boolean,
        isNoCredential: Boolean = false,
        isUnsupported: Boolean = false,
        isProviderConfig: Boolean = false
    ): GoogleSignInResult {
        val detail = sanitizeErrorMessage(rawMessage)
        val suffix = if (detail != null) " ($detail)" else ""
        return when {
            isNoCredential -> GoogleSignInResult.Unavailable(
                message = if (isEmulator) {
                    "No se encontró una cuenta de Google disponible en este emulador$suffix. Verifica que hayas iniciado sesión en Play Store / Ajustes o continúa manualmente."
                } else {
                    "No hay cuentas de Google disponibles en este dispositivo$suffix. Revisa Ajustes → Cuentas / Play Store o continúa manualmente."
                },
                isEmulator = isEmulator
            )
            isUnsupported -> GoogleSignInResult.Unavailable(
                message = if (isEmulator) {
                    "Este emulador no soporta el selector moderno de Google (Credential Manager)$suffix. Actualiza Servicios de Google Play o escribe tu correo manualmente."
                } else {
                    "Este dispositivo no soporta el selector de Google (Credential Manager)$suffix. Actualiza Servicios de Google Play o escribe tu correo manualmente."
                },
                isEmulator = isEmulator
            )
            isProviderConfig -> GoogleSignInResult.Unavailable(
                message = if (isEmulator) {
                    "El proveedor de cuentas de Google no está listo en este emulador$suffix. Abre Play Store y actualiza Servicios de Google Play, o continúa manualmente."
                } else {
                    "Falta la configuración del proveedor de cuentas de Google (Servicios de Google Play)$suffix. Actualízalo o continúa manualmente."
                },
                isEmulator = isEmulator
            )
            else -> {
                val safeType = type.trim().ifEmpty { "GET_CREDENTIAL_ERROR" }
                    .substringAfterLast('.')
                    .take(48)
                GoogleSignInResult.Error(
                    message = "No se pudo abrir el selector de Google [$safeType]$suffix. Revisa tu conexión o escribe tu correo abajo.",
                    isEmulator = isEmulator
                )
            }
        }
    }

    internal fun sanitizeErrorMessage(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var clean = raw.replace(Regex("""\s+"""), " ").trim()
        // Ocultar posibles tokens JWT, correos electrónicos o valores Bearer si el proveedor los incluye
        clean = clean.replace(Regex("""eyJ[A-Za-z0-9_\-]+\.[A-Za-z0-9_\-]+\.[A-Za-z0-9_\-]*"""), "[oculto]")
        clean = clean.replace(Regex("""Bearer\s+\S+""", RegexOption.IGNORE_CASE), "Bearer [oculto]")
        clean = clean.replace(Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}"""), "[correo]")
        clean = clean.replace(Regex("""client[_\-]?secret\s*[:=]\s*\S+""", RegexOption.IGNORE_CASE), "secret=[oculto]")
        if (clean.length > MAX_ERROR_DETAIL_LEN) {
            clean = clean.take(MAX_ERROR_DETAIL_LEN - 1).trimEnd() + "…"
        }
        return clean.takeIf { it.isNotBlank() }
    }

    internal fun buildFullName(
        displayName: String?,
        givenName: String?,
        familyName: String?
    ): String {
        val cleanDisplay = displayName?.trim().orEmpty().replace(Regex("""\s+"""), " ")
        if (cleanDisplay.isNotEmpty()) return cleanDisplay
        return listOfNotNull(givenName?.trim(), familyName?.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    private fun safeLogWarn(stage: String, type: String, isEmu: Boolean) {
        val safeType = type.trim().ifEmpty { "UNKNOWN" }.substringAfterLast('.').take(48)
        runCatching {
            Log.w(TAG, "stage=$stage type=$safeType isEmulator=$isEmu")
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
