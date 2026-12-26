package com.chessvoice.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.BuildConfig
import com.chessvoice.app.core.engine.EngineRuntimeDiagnostics
import com.chessvoice.app.core.resources.ResourceManagerSnapshot
import com.chessvoice.app.core.updater.OfficialUpdateChannel
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.core.voice.VoicePermissionStatus
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.UpdaterUiState
import com.chessvoice.app.ui.components.AppThemePreviewGrid
import com.chessvoice.app.ui.components.BoardThemePreviewGrid
import com.chessvoice.app.ui.components.PieceSetPreviewGrid
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.CloudSyncStatusRow
import com.chessvoice.app.ui.components.ProfileAvatarImage
import com.chessvoice.app.ui.components.TrophyShowcaseCard
import com.chessvoice.app.ui.components.toDrawableRes
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.Piece
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.AppThemeMode
import com.chessvoice.core.data.BoardThemeId
import com.chessvoice.core.data.CloudSyncStatus
import com.chessvoice.core.data.DinoTrophySummary
import com.chessvoice.core.data.PerformanceMode
import com.chessvoice.core.data.PieceSetId
import com.chessvoice.core.data.PlayerProfileState
import com.chessvoice.core.voice.LearnedPronunciationEntry
import com.chessvoice.core.voice.NeuralVoiceCatalog
import com.chessvoice.core.voice.NeuralVoicePackState
import com.chessvoice.core.voice.ReinaSpeechEngineMode
import com.chessvoice.core.voice.RecurringConfusionSummary
import com.chessvoice.core.voice.VoiceCalibrationProfile
import com.chessvoice.core.voice.VoiceConfirmationMode
import com.chessvoice.core.voice.VoiceFailureSessionSummary
import com.chessvoice.core.voice.VoiceInputMode
import com.chessvoice.core.voice.VoiceRuntimeDiagnostics
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    voiceState: VoiceBridgeState,
    engineDiagnostics: EngineRuntimeDiagnostics,
    resourceSnapshot: ResourceManagerSnapshot = ResourceManagerSnapshot(),
    updaterState: UpdaterUiState,
    onBack: () -> Unit,
    onUpdatePreferences: ((AppPreferences) -> AppPreferences) -> Unit,
    onTestVoice: () -> Unit,
    onTestBoardSound: () -> Unit = {},
    onTestRepeatCue: () -> Unit = {},
    onTestListenReadyCue: () -> Unit = {},
    neuralPackState: NeuralVoicePackState = NeuralVoicePackState.NotDownloaded,
    neuralPackStates: Map<String, NeuralVoicePackState> = emptyMap(),
    activeNeuralVoiceId: String = NeuralVoiceCatalog.defaultPack.id,
    onSelectNeuralVoice: (String) -> Unit = {},
    onStartNeuralDownload: (String) -> Unit = {},
    onCancelNeuralDownload: (String) -> Unit = {},
    onDeleteNeuralPack: (String) -> Unit = {},
    onTestNeuralVoice: (String) -> Unit = {},
    learnedPronunciationsCount: Int = 0,
    learnedEntries: List<LearnedPronunciationEntry> = emptyList(),
    recurringConfusions: List<RecurringConfusionSummary> = emptyList(),
    permissionStatus: VoicePermissionStatus = VoicePermissionStatus(),
    runtimeDiagnostics: VoiceRuntimeDiagnostics = VoiceRuntimeDiagnostics(),
    onRequestMicPermission: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    onRefreshPermissions: () -> Unit = {},
    onDeleteLearnedPronunciation: (String) -> Unit = {},
    onClearLearnedPronunciations: () -> Unit = {},
    onOpenVoiceCalibration: () -> Unit = {},
    onOpenGuidedCalibration: () -> Unit = {},
    playerProfile: PlayerProfileState = PlayerProfileState(),
    trophySummary: DinoTrophySummary = DinoTrophySummary(),
    cloudSyncStatus: CloudSyncStatus = CloudSyncStatus(),
    isGoogleSignedIn: Boolean = false,
    onSyncCloudNow: () -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    onOpenPlayerProfile: () -> Unit = {},
    onResetGuidedCalibration: () -> Unit = {},
    calibrationProfile: VoiceCalibrationProfile = VoiceCalibrationProfile(),
    onOpenVoiceLab: () -> Unit = {},
    voiceFailureCount: Int = 0,
    voiceFailureSummary: VoiceFailureSessionSummary = VoiceFailureSessionSummary(),
    onExportFailureReport: () -> Unit = {},
    onExportLastSessionReport: () -> Unit = {},
    onClearFailureReport: () -> Unit = {},
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    onNavigateTab: (AppScreen) -> Unit,
    nnuePackState: com.chessvoice.core.engine.NnuePackState = com.chessvoice.core.engine.NnuePackState.NotDownloaded,
    onDownloadNnue: () -> Unit = {},
    onCancelNnue: () -> Unit = {},
    onDeleteNnue: () -> Unit = {}
) {
    var showSignOutConfirmDialog by remember { mutableStateOf(false) }
    val bubble = com.chessvoice.app.ui.components.LocalMenuBubblePlayer.current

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
                    onClick = { bubble?.playBubble(); showSignOutConfirmDialog = false; onSignOutGoogle() },
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.ErrorCoral)
                ) {
                    Text("Cerrar sesión", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { bubble?.playBubble(); showSignOutConfirmDialog = false }) {
                    Text("Cancelar", color = ChessVoiceColors.TextSecondary)
                }
            },
            containerColor = ChessVoiceColors.Surface
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { bubble?.playBubble(); onBack() }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column {
                Text("Ajustes", style = MaterialTheme.typography.headlineSmall, color = ChessVoiceColors.TextPrimary)
                Text("Reyes del Ajedrez · Entrenamiento profesional", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // === 0. PERFIL DE JUGADOR / CUENTA GMAIL (AUT-CHESSVOICE-23) ===
            SettingsSectionCard(title = "Perfil de jugador / Cuenta Gmail") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileAvatarImage(
                        localAvatarPath = playerProfile.localAvatarPath,
                        initials = playerProfile.avatarInitials,
                        isGoogleSignedIn = isGoogleSignedIn,
                        size = 40.dp
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (playerProfile.fullName.isNotBlank()) {
                                "${playerProfile.displayName} · ${playerProfile.category}"
                            } else {
                                "Sin perfil registrado (modo offline)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Text(
                            text = "${playerProfile.academy} · ${playerProfile.city}, ${playerProfile.countryCode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                    OutlinedButton(onClick = { bubble?.playBubble(); onOpenPlayerProfile() }, shape = RoundedCornerShape(8.dp)) {
                        Text("Editar", fontSize = 11.sp)
                    }
                }
                TrophyShowcaseCard(summary = trophySummary)
                CloudSyncStatusRow(
                    status = cloudSyncStatus,
                    onSyncNow = onSyncCloudNow,
                    onReauthenticateGoogle = onOpenPlayerProfile
                )
                if (isGoogleSignedIn) {
                    OutlinedButton(
                        onClick = { bubble?.playBubble(); showSignOutConfirmDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "Cerrar sesión",
                            color = ChessVoiceColors.ErrorCoral,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    Button(
                        onClick = { bubble?.playBubble(); onOpenPlayerProfile() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
                    ) {
                        Text(
                            text = "Continuar con Google (Gmail)",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // === 1. TEMA UNIFICADO, PIEZAS Y TABLERO CON VISTA PREVIA ===
            SettingsSectionCard(title = "Tema, piezas y tablero") {
                val resolvedAppTheme = preferences.resolvedAppTheme()
                Text(
                    "Tema de la app: ${resolvedAppTheme.icon} ${resolvedAppTheme.displayName}",
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    "Se aplica al instante en toda la app: tablero, fondo, cabeceras, tarjetas y botones.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
                AppThemePreviewGrid(
                    selectedThemeId = resolvedAppTheme.id,
                    onSelectTheme = { themeId ->
                        onUpdatePreferences { it.withSelectedAppThemeAndSync(themeId) }
                    },
                    columns = 3
                )

                // Vista previa REAL combinada de Tablero + Piezas seleccionados
                val resolvedBoardTheme = preferences.resolvedBoardTheme()
                val activeBoardPalette = preferences.toBoardPalette()
                Text("Vista previa actual (${preferences.pieceSet.displayName} + ${resolvedBoardTheme.displayName})", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                ) {
                    val samplePieces = listOf(Piece.WHITE_KING, Piece.WHITE_QUEEN, Piece.WHITE_KNIGHT, Piece.BLACK_ROOK, Piece.BLACK_BISHOP, Piece.BLACK_PAWN)
                    samplePieces.forEachIndexed { idx, piece ->
                        val bg = if (idx % 2 == 0) activeBoardPalette.lightSquare else activeBoardPalette.darkSquare
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = piece.toDrawableRes(preferences.pieceSet)),
                                contentDescription = piece.name,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                }

                // Selector independiente de conjunto de piezas (licencia abierta apta para Google Play)
                Text("Conjunto de piezas (${PieceSetId.entries.size} estilos libres)", style = MaterialTheme.typography.labelMedium)
                PieceSetPreviewGrid(
                    selectedPieceSet = preferences.pieceSet,
                    onSelectPieceSet = { setId -> onUpdatePreferences { it.copy(pieceSet = setId) } },
                    columns = 3
                )

                // Selector visual global unificado de temas (con miniatura 4×4)
                Text("Estilos de tablero", style = MaterialTheme.typography.labelMedium)
                Text(
                    "Al elegir un estilo se actualiza toda la app con su paleta y fondo correspondiente.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
                BoardThemePreviewGrid(
                    selectedThemeId = resolvedBoardTheme.id,
                    onSelectTheme = { themeId ->
                        onUpdatePreferences { it.withUnifiedThemeFromBoard(themeId) }
                    },
                    columns = 3
                )

                com.chessvoice.app.ui.components.BoardBorderStylePickerSection(
                    selectedBorderStyle = preferences.resolvedBorderStyle(),
                    palette = preferences.toBoardPalette(),
                    showCoordinates = preferences.showCoordinates,
                    onSelectBorderStyle = { style -> onUpdatePreferences { it.withBorderStyle(style) } }
                )
                com.chessvoice.app.ui.components.BoardCoordinatesControlSection(
                    showCoordinates = preferences.showCoordinates,
                    selectedStyle = preferences.resolvedCoordinateStyle(),
                    palette = preferences.toBoardPalette(),
                    onToggleShow = { on -> onUpdatePreferences { it.copy(showCoordinates = on) } },
                    onSelectStyle = { style -> onUpdatePreferences { it.withCoordinateStyle(style) } }
                )
                com.chessvoice.app.ui.components.BoardAnimationStylePickerSection(
                    selectedStyle = preferences.resolvedAnimationStyle(),
                    onSelectStyle = { style -> onUpdatePreferences { it.withAnimationStyle(style) } }
                )
                SettingSwitchRow(
                    title = "Marco exterior del tablero",
                    checked = preferences.showBoardFrame,
                    onCheckedChange = { on -> onUpdatePreferences { it.copy(showBoardFrame = on) } }
                )
                SettingSwitchRow(
                    title = "Mostrar destinos legales al seleccionar pieza",
                    checked = preferences.showLegalMoveHints,
                    onCheckedChange = { on -> onUpdatePreferences { it.copy(showLegalMoveHints = on) } }
                )
                SettingSwitchRow(
                    title = "Toque directo (si solo una pieza puede ir a la casilla, muévela)",
                    checked = preferences.oneTapSmartMove,
                    onCheckedChange = { on -> onUpdatePreferences { it.copy(oneTapSmartMove = on) } }
                )
            }

            // === 2. TECNOLOGÍA CHESS VOICE (100 % OFFLINE) ===
            SettingsSectionCard(title = "Tecnología de voz Chess Voice (offline)") {
                Surface(
                    color = ChessVoiceColors.AccentEmeraldSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${voiceState.asrStatus.displayLabel} · " +
                                if (voiceState.ttsOfflineAvailable) "TTS español local activo" else "TTS del sistema",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.AccentEmerald
                        )
                        Text(
                            text = "Síntesis: ${voiceState.ttsBackendLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                }

                SettingSwitchRow(
                    title = "Anunciar jugadas por voz (tablero físico y a ciegas)",
                    checked = preferences.ttsEnabled,
                    onCheckedChange = { on -> onUpdatePreferences { it.copy(ttsEnabled = on) } }
                )
                SettingSwitchRow(
                    title = "Anunciar jugadas por voz en tablero digital (desactivado por defecto)",
                    checked = preferences.digitalBoardVoiceAnnouncements,
                    onCheckedChange = { on -> onUpdatePreferences { it.copy(digitalBoardVoiceAnnouncements = on) } }
                )
                SettingSwitchRow(
                    title = "Anuncio completo (pieza, color y casilla origen)",
                    checked = preferences.verboseMoveAnnouncement,
                    onCheckedChange = { on -> onUpdatePreferences { it.copy(verboseMoveAnnouncement = on) } }
                )
                SettingSwitchRow(
                    title = "Escucha continua por defecto al iniciar partida",
                    checked = preferences.defaultVoiceInputMode == VoiceInputMode.AUTO_ON_USER_TURN,
                    onCheckedChange = { on ->
                        onUpdatePreferences {
                            it.copy(
                                defaultVoiceInputMode = if (on) VoiceInputMode.AUTO_ON_USER_TURN else VoiceInputMode.MANUAL_PUSH_TO_TALK
                            )
                        }
                    }
                )

                // === MODOS DE CONFIRMACIÓN HABLADA DE REINA (AUT-12D Sección 5) ===
                Text("Confirmación de jugadas por voz (Reina)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (mode in VoiceConfirmationMode.entries) {
                        FilterChip(
                            selected = preferences.voiceConfirmationMode == mode,
                            onClick = { bubble?.playBubble(); onUpdatePreferences { it.copy(voiceConfirmationMode = mode) } },
                            label = { Text(mode.displayName, fontSize = 11.sp) }
                        )
                    }
                }
                Text(
                    text = when (preferences.voiceConfirmationMode) {
                        VoiceConfirmationMode.DIRECT_MODE ->
                            "Predeterminado: ejecuta al instante jugadas legales claras sin Sí/No; ante duda o ambigüedad pide «Repite»."
                        VoiceConfirmationMode.SMART_CONFIRM ->
                            "Opcional: ejecuta directo las jugadas seguras y pide confirmación Sí/No solo ante incertidumbre o ambigüedad."
                        VoiceConfirmationMode.ALWAYS_CONFIRM ->
                            "Opcional: pregunta antes de ejecutar cada jugada por voz (p. ej. «¿Caballo efe tres?»)."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )

                // === AVISO ANTE JUGADA NO ENTENDIDA (AUT-12N: SONIDO CORTO O VOZ «REPITE») ===
                Text("Aviso cuando no se entiende la jugada", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = preferences.useSoundCueForRepeat,
                        onClick = {
                            bubble?.playBubble()
                            onUpdatePreferences { it.copy(useSoundCueForRepeat = true) }
                            onTestRepeatCue()
                        },
                        label = { Text("Sonido corto", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = !preferences.useSoundCueForRepeat,
                        onClick = { bubble?.playBubble(); onUpdatePreferences { it.copy(useSoundCueForRepeat = false) } },
                        label = { Text("Voz «Repite»", fontSize = 11.sp) }
                    )
                }
                Text(
                    text = if (preferences.useSoundCueForRepeat) {
                        "Predeterminado: reproduce un earcon breve (180 ms, sin demoras ni eco del TTS) y mantiene la pausa automática del micrófono."
                    } else {
                        "Respaldo: pronuncia «Repite.» mediante síntesis de voz local."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
                SettingSwitchRow(
                    title = "Sonido al empezar a escuchar",
                    checked = preferences.playListenReadyCue,
                    onCheckedChange = { on ->
                        onUpdatePreferences { it.copy(playListenReadyCue = on) }
                        if (on) onTestListenReadyCue()
                    }
                )
                Text(
                    text = "Tono ascendente muy suave (120 ms) al terminar de hablar la app para evitar hablar encima del TTS.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )

                // === VOZ DE REINA: SUPERTONIC 3 FEMENINA F1 (AUT-13E, SHERPA-ONNX, COSTE $0) ===
                Text("Voz de Reina (Offline \$0 · sherpa-onnx v1.13.8)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (mode in ReinaSpeechEngineMode.entries) {
                        FilterChip(
                            selected = preferences.reinaSpeechEngineModeKey == mode.key,
                            onClick = { bubble?.playBubble(); onUpdatePreferences { it.copy(reinaSpeechEngineModeKey = mode.key) } },
                            label = { Text(mode.displayName, fontSize = 11.sp) }
                        )
                    }
                }
                Text(
                    text = "Voz neuronal oficial única · Frase de prueba: \"${NeuralVoiceCatalog.COMPARISON_TEST_PHRASE}\" · Respaldo automático a Android TTS si no está descargada.",
                    fontSize = 9.sp,
                    color = ChessVoiceColors.TextSecondary
                )
                val isNeuralMode = preferences.reinaSpeechEngineModeKey == ReinaSpeechEngineMode.REINA_NEURAL_OFFLINE.key
                for (spec in NeuralVoiceCatalog.availablePacks) {
                    val vState = neuralPackStates[spec.id] ?: neuralPackState
                    val isSelectedVoice = activeNeuralVoiceId == spec.id
                    val isActive = isNeuralMode && isSelectedVoice && vState is NeuralVoicePackState.Ready
                    val statusText = when {
                        isActive -> "Activa (44.1 kHz · sherpa-onnx)"
                        vState is NeuralVoicePackState.Ready -> "Lista (${String.format(Locale.US, "%.1f", vState.sizeBytes / (1024.0 * 1024.0))} MB)"
                        vState is NeuralVoicePackState.Downloading -> "Descargando ${vState.progressPercent} %"
                        vState is NeuralVoicePackState.Verifying -> "Verificando SHA-256…"
                        vState is NeuralVoicePackState.Error -> "Error: ${vState.message}"
                        else -> "No descargada (respaldo Android TTS)"
                    }
                    Surface(
                        color = ChessVoiceColors.AccentEmeraldSoft,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.5.dp,
                                color = if (isActive) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentGold,
                                shape = RoundedCornerShape(10.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = spec.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", spec.approxTotalDownloadMb)} MB",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = ChessVoiceColors.AccentGold
                                )
                            }
                            Text(
                                text = "${spec.styleAccentLabel} · $statusText",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = when {
                                    isActive -> ChessVoiceColors.AccentEmerald
                                    vState is NeuralVoicePackState.Error -> ChessVoiceColors.ErrorCoral
                                    vState is NeuralVoicePackState.Ready -> ChessVoiceColors.AccentBlue
                                    else -> ChessVoiceColors.TextSecondary
                                }
                            )
                            Text(
                                text = "${spec.licenseLabel} / ${spec.datasetLicenseLabel}",
                                fontSize = 9.sp,
                                color = ChessVoiceColors.TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                when (vState) {
                                    is NeuralVoicePackState.Downloading -> {
                                        OutlinedButton(
                                            onClick = { bubble?.playBubble(); onCancelNeuralDownload(spec.id) },
                                            modifier = Modifier.weight(1f).height(34.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) { Text("Cancelar", fontSize = 10.sp) }
                                    }
                                    is NeuralVoicePackState.Ready -> {
                                        if (!isActive) {
                                            OutlinedButton(
                                                onClick = { bubble?.playBubble(); onSelectNeuralVoice(spec.id) },
                                                modifier = Modifier.height(34.dp),
                                                shape = RoundedCornerShape(8.dp)
                                            ) { Text("Usar", fontSize = 10.sp) }
                                        }
                                        OutlinedButton(
                                            onClick = { bubble?.playBubble(); onTestNeuralVoice(spec.id) },
                                            modifier = Modifier.weight(1f).height(34.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) { Text("Probar voz", fontSize = 10.sp) }
                                        OutlinedButton(
                                            onClick = { bubble?.playBubble(); onDeleteNeuralPack(spec.id) },
                                            modifier = Modifier.height(34.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) { Text("Eliminar", fontSize = 10.sp) }
                                    }
                                    else -> {
                                        OutlinedButton(
                                            onClick = { bubble?.playBubble(); onStartNeuralDownload(spec.id) },
                                            modifier = Modifier.weight(1f).height(34.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) { Text("Descargar", fontSize = 10.sp) }
                                        OutlinedButton(
                                            onClick = { bubble?.playBubble(); onTestNeuralVoice(spec.id) },
                                            modifier = Modifier.height(34.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) { Text("Probar voz", fontSize = 10.sp) }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Velocidad de pronunciación", style = MaterialTheme.typography.labelMedium)
                    Text(String.format(Locale.US, "%.2fx", preferences.ttsSpeechRate), fontFamily = FontFamily.Monospace, color = ChessVoiceColors.AccentEmerald)
                }
                Slider(
                    value = preferences.ttsSpeechRate,
                    onValueChange = { v -> onUpdatePreferences { it.copy(ttsSpeechRate = v) } },
                    valueRange = 0.6f..1.6f
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Tono de voz", style = MaterialTheme.typography.labelMedium)
                    Text(String.format(Locale.US, "%.2f", preferences.ttsPitch), fontFamily = FontFamily.Monospace, color = ChessVoiceColors.AccentEmerald)
                }
                Slider(
                    value = preferences.ttsPitch,
                    onValueChange = { v -> onUpdatePreferences { it.copy(ttsPitch = v) } },
                    valueRange = 0.75f..1.3f
                )

                if (voiceState.availableSpanishVoices.isNotEmpty()) {
                    Text("Voz española instalada", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = preferences.ttsVoiceName == null,
                            onClick = { bubble?.playBubble(); onUpdatePreferences { it.copy(ttsVoiceName = null) } },
                            label = { Text("Predeterminada", fontSize = 11.sp) }
                        )
                        for (voiceName in voiceState.availableSpanishVoices.take(8)) {
                            FilterChip(
                                selected = preferences.ttsVoiceName == voiceName,
                                onClick = { bubble?.playBubble(); onUpdatePreferences { it.copy(ttsVoiceName = voiceName) } },
                                label = { Text(voiceName.substringAfterLast('-').take(16), fontSize = 11.sp) }
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { bubble?.playBubble(); onTestVoice() },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Probar pronunciación en español")
                }

                Button(
                    onClick = { bubble?.playBubble(); onOpenVoiceCalibration() },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
                ) {
                    Text("Calibración inteligente y verificación de voz", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }

                // Perfil local privado de preferencias de voz (editable, eliminable, 100 % offline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Perfil local de preferencias de voz", style = MaterialTheme.typography.labelMedium, color = ChessVoiceColors.TextPrimary)
                        Text(
                            text = "$learnedPronunciationsCount preferencias confirmadas · Ajusta prioridades N-best localmente (sin grabaciones ni reentrenamiento neuronal).",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                    if (learnedPronunciationsCount > 0) {
                        OutlinedButton(
                            onClick = { bubble?.playBubble(); onClearLearnedPronunciations() },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Reiniciar", fontSize = 11.sp)
                        }
                    }
                }

                if (recurringConfusions.isNotEmpty()) {
                    Text("Confusiones recurrentes detectadas:", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.AccentGold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (c in recurringConfusions.take(5)) {
                            Surface(
                                color = ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "«${c.heardToken}» → «${c.intendedToken}» (×${c.count})",
                                    fontSize = 10.sp,
                                    color = ChessVoiceColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (learnedEntries.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (entry in learnedEntries.take(8)) {
                            Surface(
                                color = ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "«${entry.heardNormalized}» → «${entry.canonicalPhrase}»",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ChessVoiceColors.TextPrimary
                                        )
                                        val statusTag = if (entry.provisional) "Provisional" else "Confirmada"
                                        Text(
                                            text = "$statusTag · ${entry.confusionCategory} · ×${entry.confirmations}",
                                            fontSize = 10.sp,
                                            color = if (entry.provisional) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald
                                        )
                                    }
                                    IconButton(
                                        onClick = { bubble?.playBubble(); onDeleteLearnedPronunciation(entry.heardNormalized) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Eliminar preferencia",
                                            tint = ChessVoiceColors.TextSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // === 2A. PERMISOS Y VOZ (DETALLES INTERNOS SOLO EN DEBUG) ===
            SettingsSectionCard(title = if (BuildConfig.DEBUG) "Diagnóstico de voz y permisos" else "Permisos y voz") {
                PermissionDiagnosticRow(
                    label = "Micrófono",
                    ok = permissionStatus.micPermissionGranted && !permissionStatus.systemMicMuted,
                    statusText = when {
                        !permissionStatus.micPermissionGranted -> "Pendiente"
                        permissionStatus.systemMicMuted -> "Silenciado por OS"
                        else -> "Concedido"
                    },
                    actionLabel = if (!permissionStatus.micPermissionGranted) "Autorizar" else null,
                    onAction = onRequestMicPermission
                )
                if (permissionStatus.notificationsRequired) {
                    PermissionDiagnosticRow(
                        label = "Notificaciones (pantalla apagada)",
                        ok = permissionStatus.notificationsGranted,
                        statusText = if (permissionStatus.notificationsGranted) "Activas" else "Desactivadas",
                        actionLabel = if (!permissionStatus.notificationsGranted) "Abrir" else null,
                        onAction = onOpenNotificationSettings
                    )
                }
                PermissionDiagnosticRow(
                    label = "Batería en segundo plano",
                    ok = permissionStatus.batteryUnrestricted,
                    statusText = if (permissionStatus.batteryUnrestricted) "Sin restricciones" else "Restringida",
                    actionLabel = if (!permissionStatus.batteryUnrestricted) "Ajustar" else null,
                    onAction = onOpenBatterySettings
                )
                if (!permissionStatus.batteryUnrestricted && permissionStatus.oemGuidance.isNotBlank()) {
                    Text(
                        text = permissionStatus.oemGuidance,
                        style = MaterialTheme.typography.labelSmall,
                        color = ChessVoiceColors.AccentGold
                    )
                }
                if (BuildConfig.DEBUG) {
                    Surface(
                        color = ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Señal: ${runtimeDiagnostics.signalHealthLabel} · PCM: ${runtimeDiagnostics.pcmFramesReceived} · RMS: ${runtimeDiagnostics.lastRmsDb.toInt()} dB",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = if (runtimeDiagnostics.digitalSilenceDetected || runtimeDiagnostics.clientSilencedByOs) {
                                    ChessVoiceColors.AccentGold
                                } else {
                                    ChessVoiceColors.AccentEmerald
                                }
                            )
                            Text(
                                text = "Err: ${runtimeDiagnostics.audioReadErrors} · Rec: ${runtimeDiagnostics.recoveryAttempts} · TTSw: ${runtimeDiagnostics.ttsWatchdogRecoveries} · Vosk: ${if (voiceState.asrStatus.name.contains("VOSK")) "Listo" else "Bajo demanda"}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = ChessVoiceColors.TextSecondary
                            )
                            Text(
                                text = "Sin grabaciones almacenadas ni envío a servidores.",
                                fontSize = 9.sp,
                                color = ChessVoiceColors.TextSecondary
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { bubble?.playBubble(); onRefreshPermissions() },
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Actualizar estado de permisos", fontSize = 12.sp)
                }
                if (BuildConfig.DEBUG) {
                    OutlinedButton(
                        onClick = { bubble?.playBubble(); onOpenVoiceLab() },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Abrir diagnóstico y trazas de voz", fontSize = 12.sp, color = ChessVoiceColors.AccentEmerald)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (BuildConfig.DEBUG) {
                            Text(
                                text = voiceFailureSummary.toUiLabel(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (voiceFailureCount > 0) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { bubble?.playBubble(); onExportLastSessionReport() },
                                    modifier = Modifier.weight(1f).height(36.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Exportar última partida (.txt)", fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = { bubble?.playBubble(); onExportFailureReport() },
                                    modifier = Modifier.weight(1f).height(36.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Exportar historial (.txt)", fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            OutlinedButton(
                                onClick = { bubble?.playBubble(); onClearFailureReport() },
                                modifier = Modifier.fillMaxWidth().height(34.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Limpiar fallos", fontSize = 10.sp, maxLines = 1)
                            }
                            Spacer(Modifier.height(2.dp))
                        }
                        Text(
                            text = if (calibrationProfile.isCalibrated) "Voz calibrada" else "Calibración pendiente",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (calibrationProfile.isCalibrated) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { bubble?.playBubble(); onOpenGuidedCalibration() },
                                modifier = Modifier.weight(1f).height(36.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Calibrar mi voz (30 s)", fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { bubble?.playBubble(); onResetGuidedCalibration() },
                                modifier = Modifier.height(36.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Restablecer calibración", fontSize = 9.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // === 2B. SONIDOS DEL TABLERO Y VIBRACIÓN (INDEPENDIENTE DE LA VOZ) ===
            SettingsSectionCard(title = "Sonidos del tablero y vibración") {
                SettingSwitchRow(
                    title = "Sonidos de piezas y eventos del tablero",
                    checked = preferences.boardSoundsEnabled,
                    onCheckedChange = { on -> onUpdatePreferences { it.copy(boardSoundsEnabled = on) } }
                )
                SettingSwitchRow(
                    title = "Sonido de burbuja en botones del menú",
                    checked = preferences.menuSoundsEnabled,
                    onCheckedChange = { on -> onUpdatePreferences { it.copy(menuSoundsEnabled = on) } }
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Volumen de efectos del tablero", style = MaterialTheme.typography.labelMedium)
                    Text("${(preferences.soundEffectsVolume * 100).roundToInt()} %", fontFamily = FontFamily.Monospace, color = ChessVoiceColors.AccentEmerald)
                }
                Slider(
                    value = preferences.soundEffectsVolume,
                    onValueChange = { v -> onUpdatePreferences { it.copy(soundEffectsVolume = v) } },
                    valueRange = 0f..1f,
                    enabled = preferences.boardSoundsEnabled
                )
                SettingSwitchRow(
                    title = "Vibración suave al jugar o capturar",
                    checked = preferences.hapticFeedbackEnabled,
                    onCheckedChange = { on -> onUpdatePreferences { it.copy(hapticFeedbackEnabled = on) } }
                )
                SettingSwitchRow(
                    title = "Música de fondo (10 pistas CC0 / carpeta propia)",
                    checked = preferences.backgroundMusicEnabled,
                    onCheckedChange = { on -> onUpdatePreferences { it.copy(backgroundMusicEnabled = on) } }
                )
                com.chessvoice.app.ui.components.CustomMusicFolderControls(
                    sourceMode = com.chessvoice.core.data.MusicSourceMode.fromKey(preferences.musicSourceMode),
                    folderUri = preferences.customMusicFolderUri,
                    folderLabel = preferences.customMusicFolderLabel,
                    onFolderSelected = { uri, label ->
                        onUpdatePreferences {
                            it.copy(
                                musicSourceMode = com.chessvoice.core.data.MusicSourceMode.CUSTOM_FOLDER.name,
                                customMusicFolderUri = uri,
                                customMusicFolderLabel = label,
                                backgroundMusicEnabled = true
                            )
                        }
                    },
                    onClearFolder = {
                        onUpdatePreferences {
                            it.copy(
                                musicSourceMode = com.chessvoice.core.data.MusicSourceMode.APP_CATALOG.name,
                                customMusicFolderUri = null,
                                customMusicFolderLabel = ""
                            )
                        }
                    }
                )
                val currentTrack = com.chessvoice.core.data.ClassicalMusicCatalog.resolve(preferences.backgroundMusicTrackId)
                val currentOrder = com.chessvoice.core.data.MusicPlaybackOrder.fromKey(preferences.backgroundMusicOrder)
                Text(
                    text = "Pista: ${currentTrack.composer} — ${currentTrack.title} · Modo: ${currentOrder.displayName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.chessvoice.core.data.MusicPlaybackOrder.entries.forEach { mode ->
                        val active = currentOrder == mode
                        Surface(
                            color = if (active) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    bubble?.playBubble()
                                    onUpdatePreferences { it.copy(backgroundMusicOrder = mode.name) }
                                }
                        ) {
                            Text(
                                text = mode.displayName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else ChessVoiceColors.TextPrimary,
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { bubble?.playBubble(); onTestBoardSound() },
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    enabled = preferences.boardSoundsEnabled
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Probar sonido de jugada", fontSize = 12.sp)
                }
            }

            // === 3. MOTOR DE AJEDREZ ===
            SettingsSectionCard(title = "Motor de ajedrez") {
                Surface(
                    color = if (engineDiagnostics.isStockfishActive) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.AccentGoldSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (engineDiagnostics.isStockfishActive) {
                            "Verificado por UCI: ${engineDiagnostics.engineIdName}"
                        } else {
                            "Motor activo: ${engineDiagnostics.engineIdName}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (engineDiagnostics.isStockfishActive) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentGold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
                engineDiagnostics.fallbackReason?.let { reason ->
                    Text("Motivo de respaldo: $reason", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.ErrorCoral)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Tiempo de pensamiento", style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextSecondary)
                    Text("${preferences.defaultThinkingTimeMs} ms", fontFamily = FontFamily.Monospace, color = ChessVoiceColors.AccentEmerald)
                }
                Slider(
                    value = preferences.defaultThinkingTimeMs.toFloat(),
                    onValueChange = { v ->
                        val snapped = ((v / 50f).roundToInt() * 50L).coerceIn(200L, 3000L)
                        onUpdatePreferences { it.copy(defaultThinkingTimeMs = snapped) }
                    },
                    valueRange = 200f..3000f
                )
                com.chessvoice.app.ui.components.NnuePackSettingsCard(
                    state = nnuePackState,
                    onDownload = onDownloadNnue,
                    onCancel = onCancelNnue,
                    onDelete = onDeleteNnue
                )
                HorizontalDivider(color = ChessVoiceColors.Divider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Asistencia online (Cloud Eval + Syzygy)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Text(
                            text = "Envía solo el FEN público a Lichess (timeout 2.5 s; Syzygy ≤ 7 piezas). Si está apagado o sin red, usa Stockfish 19 100 % offline.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = preferences.useOnlineAnalysisAssist,
                        onCheckedChange = { enabled ->
                            onUpdatePreferences { it.copy(useOnlineAnalysisAssist = enabled) }
                        }
                    )
                }
            }

            // === 3B. RENDIMIENTO, BATERÍA Y PROTECCIÓN TÉRMICA ===
            SettingsSectionCard(title = "Rendimiento, batería y temperatura") {
                val health = resourceSnapshot.health
                val budget = resourceSnapshot.budget
                val statusColor = if (budget.thermalThrottleActive) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald
                val statusBg = if (budget.thermalThrottleActive) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.AccentEmeraldSoft

                Surface(
                    color = statusBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Estado motor: ${resourceSnapshot.activeNativeEngineState.displayName} · Térmico: ${health.effectiveThermalLevel.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor
                        )
                        Text(
                            text = "Perfil adaptativo: ${budget.hardwareTier.displayName} (${health.totalRamMb / 1024} GB RAM · ${health.cpuCores} núcleos · ${if (health.is64BitAbi) "64-bit" else "32-bit"})",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                        Text(
                            text = "Límites activos: ${budget.maxThreads} hilo(s) · Hash ${budget.maxHashMb} MiB · Motor ${budget.stockfishIdleTimeoutMs / 1000L} s · Voz ${budget.voskIdleTimeoutMs / 1000L} s",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.TextSecondary
                        )
                        budget.throttleReason?.let { reason ->
                            Text(
                                text = "Protección activa: $reason",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChessVoiceColors.AccentGold
                            )
                        }
                        budget.userAdvisoryBanner?.let { advisory ->
                            Text(
                                text = advisory,
                                style = MaterialTheme.typography.labelSmall,
                                color = ChessVoiceColors.AccentGold
                            )
                        }
                    }
                }

                Text("Modo de rendimiento (respeta siempre límites térmicos)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (mode in PerformanceMode.entries) {
                        FilterChip(
                            selected = preferences.performanceMode == mode,
                            onClick = { bubble?.playBubble(); onUpdatePreferences { it.copy(performanceMode = mode) } },
                            label = { Text(mode.displayName, fontSize = 11.sp) }
                        )
                    }
                }
                Text(
                    text = "${preferences.performanceMode.summary} No altera el estilo ni la dificultad de las personalidades.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )

                if (preferences.performanceMode == PerformanceMode.CUSTOM) {
                    val custom = preferences.customPerformanceLimits
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Máximo de hilos", style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextSecondary)
                        Text("${custom.maxThreads}", fontFamily = FontFamily.Monospace, color = ChessVoiceColors.AccentEmerald)
                    }
                    Slider(
                        value = custom.maxThreads.toFloat(),
                        onValueChange = { v ->
                            onUpdatePreferences {
                                it.copy(customPerformanceLimits = it.customPerformanceLimits.copy(maxThreads = v.roundToInt().coerceIn(1, 4)))
                            }
                        },
                        valueRange = 1f..4f,
                        steps = 2
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Memoria Hash máxima", style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextSecondary)
                        Text("${custom.maxHashMb} MiB", fontFamily = FontFamily.Monospace, color = ChessVoiceColors.AccentEmerald)
                    }
                    Slider(
                        value = custom.maxHashMb.toFloat(),
                        onValueChange = { v ->
                            val snapped = ((v / 8f).roundToInt() * 8).coerceIn(8, 64)
                            onUpdatePreferences {
                                it.copy(customPerformanceLimits = it.customPerformanceLimits.copy(maxHashMb = snapped))
                            }
                        },
                        valueRange = 8f..64f,
                        steps = 6
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Retención en espera", style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextSecondary)
                        Text("${custom.idleTimeoutSeconds} s", fontFamily = FontFamily.Monospace, color = ChessVoiceColors.AccentEmerald)
                    }
                    Slider(
                        value = custom.idleTimeoutSeconds.toFloat(),
                        onValueChange = { v ->
                            val snapped = ((v / 15f).roundToInt() * 15).coerceIn(15, 300)
                            onUpdatePreferences {
                                it.copy(customPerformanceLimits = it.customPerformanceLimits.copy(idleTimeoutSeconds = snapped))
                            }
                        },
                        valueRange = 15f..300f
                    )
                }
            }

            // === 4. ACTUALIZACIONES ONLINE (GITHUB RELEASES) ===
            SettingsSectionCard(title = "Actualizaciones online (GitHub Releases)") {
                Text(
                    text = if (BuildConfig.DEBUG) {
                        "Versión ${BuildConfig.VERSION_NAME} (código ${BuildConfig.VERSION_CODE}) · Android 8+"
                    } else {
                        "Versión ${BuildConfig.VERSION_NAME}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = ChessVoiceColors.TextPrimary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (BuildConfig.DEBUG) {
                            "HTTPS · SHA-256 · Firma (Android 8/9+) · Anti-downgrade"
                        } else {
                            "Actualizaciones oficiales verificadas"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = if (BuildConfig.DEBUG) FontFamily.Monospace else FontFamily.Default,
                        color = ChessVoiceColors.TextSecondary
                    )
                }

                SettingSwitchRow(
                    title = "Comprobación automática al abrir",
                    checked = preferences.autoCheckUpdates,
                    onCheckedChange = { on -> onUpdatePreferences { it.copy(autoCheckUpdates = on) } }
                )

                if (BuildConfig.DEBUG) {
                    SettingSwitchRow(
                        title = "Incluir versiones de prueba (pre-releases)",
                        checked = preferences.includePrereleaseUpdates,
                        onCheckedChange = { on -> onUpdatePreferences { it.copy(includePrereleaseUpdates = on) } }
                    )

                    val (effectiveOwner, effectiveRepo) = OfficialUpdateChannel.resolveRepo(
                        preferences.updateRepoOwner,
                        preferences.updateRepoName
                    )
                    Surface(
                        color = ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Canal oficial: github.com/$effectiveOwner/$effectiveRepo",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                color = ChessVoiceColors.TextPrimary
                            )
                            Text(
                                text = "Configurado automáticamente · Verificación criptográfica v2/v3 + SHA-256",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChessVoiceColors.TextSecondary
                            )
                        }
                    }
                }

                Text(updaterState.statusMessage, style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.AccentGold)

                updaterState.availableRelease?.let { rel ->
                    if (rel.releaseNotes.isNotBlank()) {
                        Text(
                            text = rel.releaseNotes.take(280),
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                }

                if (updaterState.downloading) {
                    LinearProgressIndicator(progress = { updaterState.downloadProgress }, modifier = Modifier.fillMaxWidth())
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { bubble?.playBubble(); onCheckUpdates() },
                        enabled = !updaterState.checking && !updaterState.downloading,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold)
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = ChessVoiceColors.OnGold, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (updaterState.checking) "Comprobando…" else "Buscar actualización", color = ChessVoiceColors.OnGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    if (updaterState.availableRelease != null) {
                        Button(
                            onClick = { bubble?.playBubble(); onDownloadUpdate() },
                            enabled = !updaterState.downloading,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = ChessVoiceColors.OnEmerald, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Instalar ${updaterState.availableRelease.versionName}", color = ChessVoiceColors.OnEmerald, fontSize = 12.sp)
                        }
                    }
                }

                if (updaterState.needsUnknownSourcesPermission) {
                    OutlinedButton(onClick = { bubble?.playBubble(); onOpenUnknownSourcesSettings() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Abrir permiso de instalación de aplicaciones")
                    }
                }
            }

            // === 5. LICENCIAS ===
            SettingsSectionCard(title = "Licencias de código abierto") {
                Text(
                    text = "• Stockfish NNUE: GNU GPLv3 (official-stockfish/Stockfish)\n" +
                        "• Piezas Cburnett (Colin M. L. Burnett) y Mérida (Armando H. Marroquín): GNU GPLv2+\n" +
                        "• Piezas Kosal (Philatype): CC BY 4.0\n" +
                        "• Vosk ASR + modelo español: Apache License 2.0 (Alpha Cephei)\n" +
                        "• Tácticas: Colección abierta CC0 / dominio público (compatible con Lichess CC0)\n" +
                        "• Sin recursos propietarios de Chess.com ni Chessmaster.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        ChessVoiceBottomNavBar(
            currentScreen = AppScreen.SETTINGS,
            onNavigate = onNavigateTab
        )
    }
}

@Composable
private fun ThemeModeOption(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bubble = com.chessvoice.app.ui.components.LocalMenuBubblePlayer.current
    Surface(
        color = if (selected) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(46.dp)
            .border(
                if (selected) 1.5.dp else 1.dp,
                if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                RoundedCornerShape(12.dp)
            )
            .clickable {
                bubble?.playBubble()
                onClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary)
        }
    }
}

@Composable
private fun PermissionDiagnosticRow(
    label: String,
    ok: Boolean,
    statusText: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextPrimary)
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = if (ok) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentGold
            )
        }
        if (actionLabel != null) {
            OutlinedButton(
                onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onAction),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(actionLabel, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = ChessVoiceColors.AccentBlue,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = ChessVoiceColors.TextPrimary,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = com.chessvoice.app.ui.components.rememberBubbleAction(onCheckedChange)
        )
    }
}
