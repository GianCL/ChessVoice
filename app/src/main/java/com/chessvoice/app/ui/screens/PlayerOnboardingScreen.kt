package com.chessvoice.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.BuildConfig
import com.chessvoice.app.R
import com.chessvoice.app.core.auth.GoogleSignInHelper
import com.chessvoice.app.core.auth.GoogleSignInResult
import com.chessvoice.app.ui.components.CloudSyncStatusRow
import com.chessvoice.app.ui.components.TrophyShowcaseCard
import kotlinx.coroutines.launch
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.CloudSyncStatus
import com.chessvoice.core.data.DinoRankingComparator
import com.chessvoice.core.data.DinoTrophySummary
import com.chessvoice.core.data.PlayerProfileState

/**
 * Pantalla de bienvenida y perfil de jugador con Google (Gmail) — AUT-CHESSVOICE-23.
 * - **Sin alias separado:** el nombre público se genera automáticamente como `Nombre + inicial.`
 * - `email` y `fullName` permanecen privados y jamás se muestran en rankings públicos.
 */
@Composable
fun PlayerOnboardingScreen(
    initialProfile: PlayerProfileState,
    isEditingExisting: Boolean,
    trophySummary: DinoTrophySummary = DinoTrophySummary(),
    cloudSyncStatus: CloudSyncStatus = CloudSyncStatus(),
    isGoogleSignedIn: Boolean = false,
    onGoogleIdTokenReceived: (idToken: String, email: String, fullName: String, photoUrl: String) -> Unit = { _, _, _, _ -> },
    onSyncCloudNow: () -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    onBack: () -> Unit,
    onSaveProfile: (email: String, fullName: String, age: Int, academy: String, countryCode: String, city: String) -> Unit,
    onContinueOffline: () -> Unit
) {
    var email by remember(initialProfile.email) { mutableStateOf(initialProfile.email) }
    var fullName by remember(initialProfile.fullName) { mutableStateOf(initialProfile.fullName) }
    var ageText by remember(initialProfile.age) {
        mutableStateOf(if (initialProfile.age in PlayerProfileState.MIN_AGE..PlayerProfileState.MAX_AGE) initialProfile.age.toString() else "")
    }
    var academy by remember(initialProfile.academy) { mutableStateOf(initialProfile.academy) }
    var countryCode by remember(initialProfile.countryCode) { mutableStateOf(initialProfile.countryCode) }
    var city by remember(initialProfile.city) { mutableStateOf(initialProfile.city) }
    var isGoogleSignInBusy by remember { mutableStateOf(false) }
    var googleStatusBanner by remember { mutableStateOf<GoogleStatusBanner?>(null) }
    var showSignOutConfirmDialog by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    if (showSignOutConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirmDialog = false },
            title = { Text("¿Cerrar sesión?", color = ChessVoiceColors.TextPrimary) },
            text = {
                Text(
                    "Tu progreso guardado en la nube seguirá seguro en tu cuenta de Google.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ChessVoiceColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirmDialog = false
                        email = ""
                        fullName = ""
                        googleStatusBanner = null
                        onSignOutGoogle()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.ErrorCoral)
                ) {
                    Text("Cerrar sesión", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirmDialog = false }) {
                    Text("Cancelar", color = ChessVoiceColors.TextSecondary)
                }
            },
            containerColor = ChessVoiceColors.Surface
        )
    }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val googleOAuthConfigured = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    val parsedAge = ageText.toIntOrNull() ?: 0
    val previewDisplay = remember(fullName) { PlayerProfileState.formatPublicDisplayName(fullName) }
    val previewCategory = remember(parsedAge) { PlayerProfileState.categoryForAge(parsedAge) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        if (isEditingExisting) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
                }
                Text(
                    "Perfil de jugador / Gmail",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChessVoiceColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isEditingExisting) {
                Spacer(modifier = Modifier.height(8.dp))
                Image(
                    painter = painterResource(id = R.drawable.app_logo_3d),
                    contentDescription = "Reyes del Ajedrez",
                    modifier = Modifier.size(84.dp).clip(RoundedCornerShape(18.dp))
                )
                Text(
                    text = "Reyes del Ajedrez",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.TextPrimary
                )
                Text(
                    text = "Crea tu perfil de jugador para aparecer en el Ranking de Dino Tácticas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }

            if (isEditingExisting) {
                TrophyShowcaseCard(summary = trophySummary)
                CloudSyncStatusRow(
                    status = cloudSyncStatus,
                    onSyncNow = onSyncCloudNow
                )
                if (isGoogleSignedIn) {
                    OutlinedButton(
                        onClick = { showSignOutConfirmDialog = true },
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "Cerrar sesión",
                            color = ChessVoiceColors.ErrorCoral,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Botón oficial Google (Gmail) con Credential Manager nativo (AUT-CHESSVOICE-25B)
            Button(
                onClick = {
                    if (isGoogleSignInBusy) return@Button
                    isGoogleSignInBusy = true
                    googleStatusBanner = null
                    coroutineScope.launch {
                        val result = GoogleSignInHelper.signIn(
                            context = context,
                            webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
                        )
                        isGoogleSignInBusy = false
                        when (result) {
                            is GoogleSignInResult.Success -> {
                                if (result.email.isNotBlank()) {
                                    email = result.email.take(120)
                                }
                                if (result.fullName.isNotBlank()) {
                                    fullName = result.fullName.take(80)
                                }
                                if (result.idToken.isNotBlank() || result.photoUrl.isNotBlank()) {
                                    onGoogleIdTokenReceived(result.idToken, result.email, result.fullName, result.photoUrl)
                                }
                                validationError = null
                                googleStatusBanner = GoogleStatusBanner(
                                    tone = GoogleStatusTone.SUCCESS,
                                    message = "Cuenta Google seleccionada (${result.email}). Completa los datos restantes y pulsa Guardar."
                                )
                            }
                            GoogleSignInResult.Cancelled -> Unit
                            is GoogleSignInResult.Unavailable -> {
                                googleStatusBanner = GoogleStatusBanner(
                                    tone = GoogleStatusTone.WARNING,
                                    message = result.message,
                                    showRecoveryHint = true,
                                    isEmulator = result.isEmulator
                                )
                            }
                            is GoogleSignInResult.Error -> {
                                googleStatusBanner = GoogleStatusBanner(
                                    tone = GoogleStatusTone.ERROR,
                                    message = result.message,
                                    showRecoveryHint = true,
                                    isEmulator = result.isEmulator
                                )
                            }
                        }
                    }
                },
                enabled = !isGoogleSignInBusy,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
            ) {
                if (isGoogleSignInBusy) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Abriendo cuentas Google…", color = Color.White, fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(Icons.Default.AccountCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Continuar con Google (Gmail)", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }

            googleStatusBanner?.let { banner ->
                val bgColor = when (banner.tone) {
                    GoogleStatusTone.SUCCESS -> ChessVoiceColors.AccentEmeraldSoft
                    GoogleStatusTone.WARNING -> ChessVoiceColors.AccentGoldSoft
                    GoogleStatusTone.ERROR -> ChessVoiceColors.ErrorCoral.copy(alpha = 0.14f)
                }
                val accentColor = when (banner.tone) {
                    GoogleStatusTone.SUCCESS -> ChessVoiceColors.AccentEmerald
                    GoogleStatusTone.WARNING -> ChessVoiceColors.AccentGold
                    GoogleStatusTone.ERROR -> ChessVoiceColors.ErrorCoral
                }
                val icon = when (banner.tone) {
                    GoogleStatusTone.SUCCESS -> Icons.Default.CheckCircle
                    GoogleStatusTone.WARNING -> Icons.Default.WarningAmber
                    GoogleStatusTone.ERROR -> Icons.Default.ErrorOutline
                }
                Surface(
                    color = bgColor,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp).padding(top = 1.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = banner.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (banner.tone == GoogleStatusTone.SUCCESS) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextPrimary
                            )
                            if (banner.showRecoveryHint) {
                                Text(
                                    text = if (banner.isEmulator) {
                                        "Sugerencia (emulador): revisa tu cuenta Google en Ajustes → Cuentas / Play Store y actualiza Servicios de Google Play, o continúa manualmente / como invitado."
                                    } else {
                                        "Sugerencia: verifica tu cuenta en Ajustes → Cuentas / Play Store (y Servicios de Google Play al día), o continúa manualmente / como invitado."
                                    },
                                    fontSize = 10.sp,
                                    color = ChessVoiceColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (!googleOAuthConfigured && googleStatusBanner == null) {
                Surface(
                    color = ChessVoiceColors.AccentBlueSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "OAuth de Google no está configurado en esta compilación. Confirma tu correo Gmail abajo para guardar tu cuenta.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChessVoiceColors.TextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it.trim().take(120) },
                        label = { Text("Correo Gmail (privado)") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it.take(80) },
                        label = { Text("Nombre y apellido completo (obligatorio ranking)") },
                        placeholder = { Text("Ej. Mateo García") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Vista previa fija de privacidad (sin alias separado)
                    Surface(
                        color = ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Público en Ranking: $previewDisplay · $previewCategory",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.AccentEmerald
                                )
                                Text(
                                    text = "Tu correo y apellido completo son privados (solo para el organizador).",
                                    fontSize = 10.sp,
                                    color = ChessVoiceColors.TextSecondary
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ageText,
                            onValueChange = { ageText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Edad (4–99)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = countryCode,
                            onValueChange = { countryCode = it.uppercase().filter { c -> c in 'A'..'Z' }.take(2) },
                            label = { Text("País (ISO-2)") },
                            placeholder = { Text("PE") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it.take(40) },
                        label = { Text("Ciudad") },
                        placeholder = { Text("Lima, Cusco, Arequipa…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = academy,
                            onValueChange = { academy = it.take(60) },
                            label = { Text("Academia / Club") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { academy = PlayerProfileState.DEFAULT_ACADEMY },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Independ.", fontSize = 11.sp)
                        }
                    }

                    validationError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.ErrorCoral)
                    }

                    Button(
                        onClick = {
                            val cleanName = fullName.trim().replace(Regex("""\s+"""), " ")
                            val ageVal = ageText.toIntOrNull() ?: 0
                            when {
                                !PlayerProfileState.isValidEmail(email) ->
                                    validationError = "Revisa el formato del correo electrónico."
                                cleanName.length < 3 || !cleanName.contains(" ") ->
                                    validationError = "Escribe tu nombre y apellido completo (ej. Mateo García)."
                                ageVal !in PlayerProfileState.MIN_AGE..PlayerProfileState.MAX_AGE ->
                                    validationError = "Ingresa una edad válida entre 4 y 99."
                                city.trim().length < 2 ->
                                    validationError = "Ingresa tu ciudad."
                                else -> {
                                    validationError = null
                                    onSaveProfile(
                                        email.trim(),
                                        cleanName,
                                        ageVal,
                                        PlayerProfileState.cleanAcademy(academy),
                                        DinoRankingComparator.normalizeCountryCode(countryCode),
                                        DinoRankingComparator.cleanCityDisplay(city)
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                    ) {
                        Text(
                            if (isEditingExisting) "Guardar perfil" else "Guardar y entrar",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (!isEditingExisting) {
                OutlinedButton(
                    onClick = onContinueOffline,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Continuar como invitado")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

private enum class GoogleStatusTone {
    SUCCESS,
    WARNING,
    ERROR
}

private data class GoogleStatusBanner(
    val tone: GoogleStatusTone,
    val message: String,
    val showRecoveryHint: Boolean = false,
    val isEmulator: Boolean = false
)
