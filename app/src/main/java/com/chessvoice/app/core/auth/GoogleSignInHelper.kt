package com.chessvoice.app.core.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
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
    data class Unavailable(val message: String) : GoogleSignInResult
    data class Error(val message: String) : GoogleSignInResult
}

/**
 * Helper nativo de Google Sign-In mediante **AndroidX Credential Manager** (AUT-CHESSVOICE-25B).
 * Usa exclusivamente `GetGoogleIdOption` con el `GOOGLE_WEB_CLIENT_ID` del proyecto OAuth oficial.
 * Nunca almacena ni envía el `idToken` a servidores de terceros; únicamente extrae `email` y
 * `displayName` para autocompletar el perfil local del jugador.
 */
object GoogleSignInHelper {

    suspend fun signIn(context: Context, webClientId: String): GoogleSignInResult {
        val cleanClientId = webClientId.trim()
        if (cleanClientId.isEmpty()) {
            return GoogleSignInResult.Unavailable(
                "OAuth de Google no está configurado en esta compilación. Confirma tu correo abajo o continúa sin cuenta."
            )
        }

        val activity = context.findActivity()
            ?: return GoogleSignInResult.Error(
                "No se pudo obtener la ventana activa para abrir Google. Puedes ingresar tu correo manualmente."
            )

        return try {
            val credentialManager = CredentialManager.create(activity)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(cleanClientId)
                .setAutoSelectEnabled(false)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val response = credentialManager.getCredential(
                request = request,
                context = activity
            )

            val credential = response.credential
            if (credential is CustomCredential &&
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
                    "Google devolvió una credencial no esperada. Puedes escribir tu correo manualmente."
                )
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInResult.Cancelled
        } catch (_: NoCredentialException) {
            GoogleSignInResult.Unavailable(
                "No hay cuentas de Google disponibles en este dispositivo. Puedes escribir tu correo abajo o seguir en modo offline."
            )
        } catch (e: GoogleIdTokenParsingException) {
            GoogleSignInResult.Error(
                "No se pudo leer la cuenta de Google (${e.message ?: "token inválido"}). Ingresa tu correo manualmente."
            )
        } catch (e: GetCredentialException) {
            GoogleSignInResult.Error(
                "No se pudo abrir el selector de Google (${e.type}). Revisa tu conexión o escribe tu correo abajo."
            )
        } catch (e: Exception) {
            GoogleSignInResult.Error(
                "Error inesperado al iniciar con Google (${e.javaClass.simpleName}). Puedes continuar de forma manual."
            )
        }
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

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
