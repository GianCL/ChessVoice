package com.chessvoice.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.chessvoice.app.core.auth.ExternalChessClient
import com.chessvoice.app.core.auth.ExternalImportResult
import com.chessvoice.app.core.auth.FideLookupClient
import com.chessvoice.app.core.auth.FideLookupResult
import com.chessvoice.app.core.auth.GoogleSignInHelper
import com.chessvoice.app.core.auth.GoogleSignInResult
import com.chessvoice.app.ui.components.CloudSyncStatusRow
import com.chessvoice.app.ui.components.TrophyShowcaseCard
import kotlinx.coroutines.launch
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.CloudSyncStatus
import com.chessvoice.core.data.CountryCityCatalog
import com.chessvoice.core.data.DinoLeaderboardGuards
import com.chessvoice.core.data.DinoRankingComparator
import com.chessvoice.core.data.ExternalChessStatsParser
import com.chessvoice.core.data.ExternalPlatform
import com.chessvoice.core.data.RatingSource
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
    onSaveProfile: (
        email: String,
        fullName: String,
        age: Int,
        academy: String,
        countryCode: String,
        city: String
    ) -> Unit,
    onContinueOffline: () -> Unit,
    onSaveProfileExtended: ((
        email: String,
        fullName: String,
        paternalSurname: String,
        maternalSurname: String,
        fideId: String,
        fideTitle: String,
        fideRating: Int,
        birthYear: Int,
        age: Int,
        academy: String,
        countryCode: String,
        city: String
    ) -> Unit)? = null,
    onSaveExternalAccounts: ((
        fideRapidRating: Int,
        fideBlitzRating: Int,
        ratingMonth: String,
        lichessUsername: String,
        chessComUsername: String
    ) -> Unit)? = null
) {
    val initialSplit = remember(initialProfile.givenNames, initialProfile.fullName, initialProfile.paternalSurname, initialProfile.maternalSurname) {
        if (initialProfile.givenNames.isNotBlank() || initialProfile.paternalSurname.isNotBlank() || initialProfile.maternalSurname.isNotBlank()) {
            val f = initialProfile.givenNames.ifBlank { PlayerProfileState.splitFullName(initialProfile.fullName).first }
            Triple(f, initialProfile.paternalSurname, initialProfile.maternalSurname)
        } else {
            PlayerProfileState.splitFullName(initialProfile.fullName)
        }
    }
    var email by remember(initialProfile.email) { mutableStateOf(initialProfile.email) }
    var firstName by remember(initialSplit.first) { mutableStateOf(initialSplit.first) }
    var paternalSurname by remember(initialSplit.second) { mutableStateOf(initialSplit.second) }
    var maternalSurname by remember(initialSplit.third) { mutableStateOf(initialSplit.third) }
    var fideId by remember(initialProfile.fideId) { mutableStateOf(initialProfile.fideId) }
    var fideTitle by remember(initialProfile.fideTitle) { mutableStateOf(initialProfile.fideTitle) }
    var fideRating by remember(initialProfile.fideRating) { mutableIntStateOf(initialProfile.fideRating) }
    var fideRapidRating by remember(initialProfile.fideRapidRating) { mutableIntStateOf(initialProfile.fideRapidRating) }
    var fideBlitzRating by remember(initialProfile.fideBlitzRating) { mutableIntStateOf(initialProfile.fideBlitzRating) }
    var ratingMonth by remember(initialProfile.ratingMonth) { mutableStateOf(initialProfile.ratingMonth) }
    var lichessUsername by remember(initialProfile.lichessUsername) { mutableStateOf(initialProfile.lichessUsername) }
    var chessComUsername by remember(initialProfile.chessComUsername) { mutableStateOf(initialProfile.chessComUsername) }
    var isLichessBusy by remember { mutableStateOf(false) }
    var isChessComBusy by remember { mutableStateOf(false) }
    var extStatusMsg by remember { mutableStateOf<String?>(null) }
    var isFideBusy by remember { mutableStateOf(false) }
    var fideStatusMsg by remember { mutableStateOf<String?>(null) }
    var fideStatusIsError by remember { mutableStateOf(false) }
    var birthYearText by remember(initialProfile.birthYear, initialProfile.age) {
        val migrated = initialProfile.migrateLegacyAgeToBirthYear().birthYear
        mutableStateOf(if (PlayerProfileState.isValidBirthYear(migrated)) migrated.toString() else "")
    }
    var academy by remember(initialProfile.academy) {
        mutableStateOf(PlayerProfileState.formatAcademyInputInitial(initialProfile.academy))
    }
    var countryCode by remember(initialProfile.countryCode) { mutableStateOf(initialProfile.countryCode) }
    var city by remember(initialProfile.countryCode, initialProfile.city) {
        mutableStateOf(CountryCityCatalog.resolveCityForCountry(initialProfile.countryCode, initialProfile.city))
    }
    var customCityMode by remember(initialProfile.countryCode, initialProfile.city) {
        val resolvedCity = CountryCityCatalog.resolveCityForCountry(initialProfile.countryCode, initialProfile.city)
        mutableStateOf(
            resolvedCity.isNotBlank() &&
                !CountryCityCatalog.isCuratedCity(initialProfile.countryCode, resolvedCity)
        )
    }
    val combinedFullName = listOf(firstName.trim(), paternalSurname.trim(), maternalSurname.trim())
        .filter { it.isNotBlank() }
        .joinToString(" ")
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
                        firstName = ""
                        paternalSurname = ""
                        maternalSurname = ""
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

    val currentYearVal = remember { PlayerProfileState.currentYear() }
    val parsedBirthYear = birthYearText.toIntOrNull() ?: 0
    val parsedAge = PlayerProfileState.effectiveAgeFor(parsedBirthYear, 0, currentYearVal)
    val previewIdentity = remember(firstName, paternalSurname, maternalSurname, countryCode, city, academy, fideTitle, parsedAge) {
        buildRankingPreviewLine(
            givenNames = firstName,
            paternalSurname = paternalSurname,
            maternalSurname = maternalSurname,
            countryCode = countryCode,
            city = city,
            academy = academy,
            category = PlayerProfileState.categoryForAge(parsedAge)
        )
    }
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
                                    val sp = PlayerProfileState.splitFullName(result.fullName.take(80))
                                    firstName = sp.first
                                    if (sp.second.isNotBlank()) paternalSurname = sp.second
                                    if (sp.third.isNotBlank()) maternalSurname = sp.third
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

                    // AUT-50: Consulta asistida opcional por ID FIDE (caché + timeout + fallback manual)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = fideId,
                            onValueChange = { raw ->
                                val nextDigits = raw.filter(Char::isDigit).take(10)
                                val changed = nextDigits != fideId
                                fideId = nextDigits
                                // AUT-50/52/84: si se borra o cambia el ID FIDE se limpian título, Elos y mes previos
                                if (nextDigits.isBlank() || changed) {
                                    fideTitle = ""
                                    fideRating = 0
                                    fideRapidRating = 0
                                    fideBlitzRating = 0
                                    ratingMonth = ""
                                    fideStatusMsg = null
                                }
                            },
                            label = { Text("ID FIDE (opcional)") },
                            placeholder = { Text("Ej. 3800001") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                if (isFideBusy) return@OutlinedButton
                                isFideBusy = true
                                fideStatusMsg = null
                                coroutineScope.launch {
                                    val res = FideLookupClient.lookupByFideId(fideId)
                                    isFideBusy = false
                                    when (res) {
                                        is FideLookupResult.Success -> {
                                            val info = res.info
                                            fideId = info.fideId
                                            if (info.firstName.isNotBlank()) firstName = info.firstName
                                            if (info.paternalSurname.isNotBlank()) paternalSurname = info.paternalSurname
                                            if (info.maternalSurname.isNotBlank()) maternalSurname = info.maternalSurname
                                            if (info.countryCode.isNotBlank()) {
                                                countryCode = info.countryCode
                                                if (!CountryCityCatalog.isCuratedCity(countryCode, city)) {
                                                    city = CountryCityCatalog.citiesOnlyForCountry(countryCode).firstOrNull().orEmpty()
                                                    customCityMode = false
                                                }
                                            }
                                            fideTitle = PlayerProfileState.sanitizeFideTitle(info.title, info.fideId)
                                            fideRating = info.rating
                                            fideRapidRating = info.rapidRating
                                            fideBlitzRating = info.blitzRating
                                            ratingMonth = info.ratingMonth
                                            fideStatusIsError = false
                                            val resolvedNow = PlayerProfileState.resolveUnifiedRating(
                                                classic = info.rating,
                                                rapid = info.rapidRating,
                                                blitz = info.blitzRating,
                                                ratingMonth = info.ratingMonth
                                            )
                                            val extra = buildList {
                                                if (fideTitle.isNotBlank()) add(fideTitle)
                                                if (resolvedNow.value > 0) add("Elo ${resolvedNow.value} (${resolvedNow.source.labelEs})")
                                                if (resolvedNow.month.isNotBlank()) add(resolvedNow.month)
                                            }.joinToString(" · ")
                                            fideStatusMsg = if (extra.isNotEmpty()) {
                                                "Datos precargados ($extra). Revisa antes de guardar."
                                            } else {
                                                "Datos FIDE precargados. Revisa antes de guardar."
                                            }
                                        }
                                        FideLookupResult.InvalidId -> {
                                            fideStatusIsError = true
                                            fideStatusMsg = "Ingresa un ID FIDE válido (5 a 10 dígitos)."
                                        }
                                        FideLookupResult.NotFound -> {
                                            fideStatusIsError = true
                                            fideStatusMsg = "ID FIDE no encontrado. Puedes completar tus datos manualmente."
                                        }
                                        is FideLookupResult.Unavailable -> {
                                            fideStatusIsError = false
                                            fideStatusMsg = res.reasonEs
                                        }
                                    }
                                }
                            },
                            enabled = !isFideBusy,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(50.dp)
                        ) {
                            if (isFideBusy) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Default.Search, contentDescription = "Consultar FIDE", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Buscar", fontSize = 11.5.sp)
                            }
                        }
                    }

                    fideStatusMsg?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 10.5.sp,
                            color = if (fideStatusIsError) ChessVoiceColors.ErrorCoral else ChessVoiceColors.AccentBlue
                        )
                    }

                    // AUT-52: resumen único de Elo por cascada FIDE Clásico → Rápidas → Blitz
                    val liveUnifiedRating = PlayerProfileState.resolveUnifiedRating(
                        classic = fideRating,
                        rapid = fideRapidRating,
                        blitz = fideBlitzRating,
                        ratingMonth = ratingMonth
                    )
                    if (liveUnifiedRating.source != RatingSource.NONE) {
                        val monthTag = if (liveUnifiedRating.month.isNotBlank()) " · ${liveUnifiedRating.month}" else ""
                        Text(
                            text = "Elo unificado: ${liveUnifiedRating.value} · ${liveUnifiedRating.source.labelEs}$monthTag",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ChessVoiceColors.AccentBlue
                        )
                    }

                    OutlinedTextField(
                        value = firstName,
                        onValueChange = { firstName = it.take(40) },
                        label = { Text("Nombres") },
                        placeholder = { Text("Ej. Mateo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = paternalSurname,
                            onValueChange = { paternalSurname = it.take(40) },
                            label = { Text("Apellido paterno") },
                            placeholder = { Text("Ej. García") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maternalSurname,
                            onValueChange = { maternalSurname = it.take(40) },
                            label = { Text("Apellido materno") },
                            placeholder = { Text("Ej. López") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Vista previa fija de ranking completo (+ título FIDE si aplica)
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
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = ChessVoiceColors.AccentBlue, modifier = Modifier.size(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (fideTitle.isNotBlank()) {
                                        DinoFideTitleBadge(title = fideTitle)
                                    }
                                    Text(
                                        text = "Ranking: $previewIdentity",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ChessVoiceColors.AccentBlue
                                    )
                                }
                                Text(
                                    text = if (parsedAge > 0) {
                                        "Tu correo permanece privado · Categoría automática: $previewCategory ($parsedAge años)."
                                    } else {
                                        "Tu correo permanece privado. El ranking muestra tus datos deportivos."
                                    },
                                    fontSize = 10.sp,
                                    color = ChessVoiceColors.TextSecondary
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = birthYearText,
                            onValueChange = { birthYearText = it.filter(Char::isDigit).take(4) },
                            label = { Text("Año de nacimiento") },
                            placeholder = { Text("Ej. 2014") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = countryCode,
                            onValueChange = { raw ->
                                val nextCc = raw.uppercase().filter { c -> c in 'A'..'Z' }.take(2)
                                countryCode = nextCc
                                if (nextCc.length == 2) {
                                    val resolved = CountryCityCatalog.resolveCityForCountry(nextCc, city)
                                    city = resolved
                                    customCityMode = resolved.isNotBlank() && !CountryCityCatalog.isCuratedCity(nextCc, resolved)
                                }
                            },
                            label = { Text("País (ISO-2)") },
                            placeholder = { Text("PE") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Selector rápido de países con bandera
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CountryCityCatalog.countries.forEach { c ->
                            val selected = countryCode.equals(c.code, ignoreCase = true)
                            Surface(
                                color = if (selected) ChessVoiceColors.AccentBlueSoft else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider,
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                    .clickable {
                                        countryCode = c.code
                                        val resolved = CountryCityCatalog.resolveCityForCountry(c.code, city)
                                        city = resolved
                                        customCityMode = resolved.isNotBlank() && !CountryCityCatalog.isCuratedCity(c.code, resolved)
                                    }
                            ) {
                                Text(
                                    text = "${DinoLeaderboardGuards.countryFlagEmoji(c.code)} ${c.code}",
                                    fontSize = 10.5.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (selected) ChessVoiceColors.AccentBlue else ChessVoiceColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Selector curado de ciudad por país + opción "Otra"
                    val cityOptions = remember(countryCode) { CountryCityCatalog.citiesForCountry(countryCode) }
                    Text(
                        text = "Ciudad (${DinoLeaderboardGuards.formatCountryBadge(countryCode).ifBlank { countryCode }})",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChessVoiceColors.TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        cityOptions.forEach { opt ->
                            val isOther = opt == CountryCityCatalog.OTHER_CITY_OPTION
                            val selected = if (isOther) customCityMode else (!customCityMode && city.equals(opt, ignoreCase = true))
                            Surface(
                                color = if (selected) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider,
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                    .clickable {
                                        if (isOther) {
                                            customCityMode = true
                                        } else {
                                            customCityMode = false
                                            city = opt
                                        }
                                    }
                            ) {
                                Text(
                                    text = opt,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else ChessVoiceColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    if (customCityMode || cityOptions.size <= 1) {
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it.take(40) },
                            label = { Text("Otra ciudad") },
                            placeholder = { Text("Escribe tu ciudad…") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = academy,
                            onValueChange = { academy = it.take(60) },
                            label = { Text("Academia / Club (opcional)") },
                            placeholder = { Text("Ej. Club Reyes") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { academy = "" },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Limpiar", fontSize = 11.sp)
                        }
                    }

                    // AUT-52 + AUT-63: Vinculación Lichess (OAuth 2.0 PKCE + solo lectura) y Chess.com (solo lectura)
                    val lichessContext = androidx.compose.ui.platform.LocalContext.current
                    val lichessVerified = com.chessvoice.app.core.auth.LichessOAuthUiState.verifiedUsername
                    val lichessConnecting = com.chessvoice.app.core.auth.LichessOAuthUiState.isConnecting
                    val lichessOAuthMsg = com.chessvoice.app.core.auth.LichessOAuthUiState.statusMessage
                    LaunchedEffect(Unit) {
                        com.chessvoice.app.core.auth.LichessOAuthUiState.hydrate(lichessContext)
                    }
                    LaunchedEffect(lichessVerified) {
                        if (lichessVerified.isNotBlank()) {
                            lichessUsername = ExternalChessStatsParser.sanitizeUsername(lichessVerified)
                        }
                    }
                    Text(
                        text = "Cuentas externas (solo lectura · opcional)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChessVoiceColors.TextSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = lichessUsername,
                            onValueChange = { lichessUsername = ExternalChessStatsParser.sanitizeUsername(it) },
                            label = { Text("Usuario Lichess") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                if (isLichessBusy) return@OutlinedButton
                                isLichessBusy = true
                                extStatusMsg = null
                                coroutineScope.launch {
                                    val res = ExternalChessClient.fetchPublicSummary(ExternalPlatform.LICHESS, lichessUsername)
                                    isLichessBusy = false
                                    extStatusMsg = when (res) {
                                        is ExternalImportResult.Success -> {
                                            val s = res.summary
                                            "Lichess ${s.username}: ${s.wins}V/${s.draws}E/${s.losses}D · Ráp ${s.rapidRating} · Blitz ${s.blitzRating}"
                                        }
                                        ExternalImportResult.InvalidUsername -> "Usuario Lichess inválido."
                                        ExternalImportResult.NotFound -> "Usuario Lichess no encontrado."
                                        is ExternalImportResult.Unavailable -> res.reasonEs
                                    }
                                }
                            },
                            enabled = !isLichessBusy,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(if (isLichessBusy) "…" else "Importar", fontSize = 11.sp)
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (lichessVerified.isNotBlank()) {
                            Surface(
                                color = ChessVoiceColors.AccentEmeraldSoft,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, ChessVoiceColors.AccentEmerald, RoundedCornerShape(8.dp))
                            ) {
                                Text(
                                    text = "✓ Lichess verificada: $lichessVerified",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.AccentEmerald,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    com.chessvoice.app.core.auth.LichessOAuthUiState.disconnect(lichessContext)
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Desconectar", fontSize = 10.5.sp, color = ChessVoiceColors.ErrorCoral)
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (!lichessConnecting) {
                                        com.chessvoice.app.core.auth.LichessOAuthUiState.startOAuthFlow(lichessContext)
                                    }
                                },
                                enabled = !lichessConnecting,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (lichessConnecting) "Conectando con Lichess…" else "Conectar con Lichess",
                                    color = ChessVoiceColors.OnEmerald,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                    lichessOAuthMsg?.let { oauthMsg ->
                        Text(oauthMsg, fontSize = 10.sp, color = ChessVoiceColors.AccentCyan)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = chessComUsername,
                            onValueChange = { chessComUsername = ExternalChessStatsParser.sanitizeUsername(it) },
                            label = { Text("Usuario Chess.com") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                if (isChessComBusy) return@OutlinedButton
                                isChessComBusy = true
                                extStatusMsg = null
                                coroutineScope.launch {
                                    val res = ExternalChessClient.fetchPublicSummary(ExternalPlatform.CHESS_COM, chessComUsername)
                                    isChessComBusy = false
                                    extStatusMsg = when (res) {
                                        is ExternalImportResult.Success -> {
                                            val s = res.summary
                                            "Chess.com ${s.username}: ${s.wins}V/${s.draws}E/${s.losses}D · Ráp ${s.rapidRating} · Blitz ${s.blitzRating}"
                                        }
                                        ExternalImportResult.InvalidUsername -> "Usuario Chess.com inválido."
                                        ExternalImportResult.NotFound -> "Usuario Chess.com no encontrado."
                                        is ExternalImportResult.Unavailable -> res.reasonEs
                                    }
                                }
                            },
                            enabled = !isChessComBusy,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(if (isChessComBusy) "…" else "Importar", fontSize = 11.sp)
                        }
                    }
                    Text(
                        text = "¿No recuerdas tu usuario de Chess.com? Abrir Chess.com",
                        fontSize = 10.sp,
                        color = ChessVoiceColors.TextSecondary,
                        modifier = Modifier.clickable {
                            com.chessvoice.app.core.auth.LichessOAuthUiState.launchCustomTabOrBrowser(
                                lichessContext,
                                com.chessvoice.app.core.auth.LichessOAuthPkce.CHESS_COM_HELP_URL
                            )
                        }
                    )
                    extStatusMsg?.let { msg ->
                        Text(msg, fontSize = 10.sp, color = ChessVoiceColors.AccentBlue)
                    }

                    validationError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.ErrorCoral)
                    }

                    Button(
                        onClick = {
                            val cleanFirst = firstName.trim().replace(Regex("""\s+"""), " ")
                            val cleanPat = paternalSurname.trim().replace(Regex("""\s+"""), " ")
                            val cleanMat = maternalSurname.trim().replace(Regex("""\s+"""), " ")
                            val cleanCombined = listOf(cleanFirst, cleanPat, cleanMat).filter { it.isNotBlank() }.joinToString(" ")
                            val birthYearVal = birthYearText.toIntOrNull() ?: 0
                            val validYear = PlayerProfileState.isValidBirthYear(birthYearVal, currentYearVal)
                            val ageVal = if (validYear) (currentYearVal - birthYearVal) else 0
                            when {
                                !PlayerProfileState.isValidEmail(email) ->
                                    validationError = "Revisa el formato del correo electrónico."
                                !DinoLeaderboardGuards.isValidRankedName(cleanFirst) ->
                                    validationError = "Escribe tus nombres reales (sin textos genéricos)."
                                !PlayerProfileState.hasValidBothSurnames(cleanPat, cleanMat) ->
                                    validationError = "Ingresa ambos apellidos (paterno y materno) para el ranking competitivo."
                                !validYear ->
                                    validationError = "Ingresa un año de nacimiento válido (${currentYearVal - PlayerProfileState.MAX_AGE}–${currentYearVal - PlayerProfileState.MIN_AGE})."
                                city.trim().length < 2 ->
                                    validationError = "Selecciona o escribe tu ciudad."
                                else -> {
                                    validationError = null
                                    val cleanAcademy = PlayerProfileState.cleanAcademy(academy)
                                    val cleanCc = DinoRankingComparator.normalizeCountryCode(countryCode)
                                    val cleanCity = DinoRankingComparator.cleanCityDisplay(city)
                                    if (onSaveProfileExtended != null) {
                                        onSaveProfileExtended(
                                            email.trim(),
                                            cleanCombined,
                                            cleanPat,
                                            cleanMat,
                                            fideId.filter(Char::isDigit).take(10),
                                            fideTitle,
                                            fideRating,
                                            birthYearVal,
                                            ageVal,
                                            cleanAcademy,
                                            cleanCc,
                                            cleanCity
                                        )
                                        onSaveExternalAccounts?.invoke(
                                            fideRapidRating,
                                            fideBlitzRating,
                                            ratingMonth,
                                            lichessUsername,
                                            chessComUsername
                                        )
                                    } else {
                                        onSaveProfile(
                                            email.trim(),
                                            cleanCombined,
                                            ageVal,
                                            cleanAcademy,
                                            cleanCc,
                                            cleanCity
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
                    ) {
                        Text(
                            if (isEditingExisting) "Guardar perfil" else "Guardar y entrar",
                            color = MaterialTheme.colorScheme.onPrimary,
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

internal fun buildRankingPreviewLine(
    givenNames: String,
    paternalSurname: String,
    maternalSurname: String,
    countryCode: String,
    city: String,
    academy: String,
    category: String
): String {
    val identity = PlayerProfileState.formatFullIdentityDisplay(
        givenNames = givenNames,
        paternalSurname = paternalSurname,
        maternalSurname = maternalSurname,
        fallbackDisplayName = ""
    )
    if (identity.isBlank()) return "Completa nombres y apellidos"
    val parts = buildList {
        add(identity)
        if (category.isNotBlank()) add(category)
        val loc = listOf(DinoLeaderboardGuards.formatCountryBadge(countryCode), city.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (loc.isNotBlank()) add(loc)
        val acad = PlayerProfileState.formatAcademyInputInitial(academy)
        if (acad.isNotBlank()) add(acad)
    }
    return parts.joinToString(" · ")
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
