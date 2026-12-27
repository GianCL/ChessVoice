package com.chessvoice.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.repeatOnLifecycle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.chessvoice.app.core.voice.VoiceMatchForegroundService
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.ChessVoiceController
import com.chessvoice.app.ui.screens.AcademyLessonScreen
import com.chessvoice.app.ui.screens.BlindfoldGameScreen
import com.chessvoice.app.ui.screens.CoordinatesTrainerScreen
import com.chessvoice.app.ui.screens.DinoTacticsScreen
import com.chessvoice.app.ui.screens.GameScreen
import com.chessvoice.app.ui.screens.HistoryAnalysisScreen
import com.chessvoice.app.ui.screens.LearnScreen
import com.chessvoice.app.ui.screens.MainMenuScreen
import com.chessvoice.app.ui.screens.MatchSetupScreen
import com.chessvoice.app.ui.screens.MoreScreen
import com.chessvoice.app.ui.screens.OpponentsScreen
import com.chessvoice.app.ui.screens.PhysicalBoardScreen
import com.chessvoice.app.ui.screens.PlayerOnboardingScreen
import com.chessvoice.app.ui.screens.PuzzleStormScreen
import com.chessvoice.app.ui.screens.SettingsScreen
import com.chessvoice.app.ui.screens.StatsScreen
import com.chessvoice.app.ui.screens.TacticsHubScreen
import com.chessvoice.app.ui.screens.TacticsScreen
import com.chessvoice.app.ui.screens.VoiceCalibrationScreen
import com.chessvoice.app.ui.screens.VoiceLabScreen
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.ChessVoiceTheme
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.data.AppThemeMode

class MainActivity : ComponentActivity() {

    private lateinit var controller: ChessVoiceController
    private var pendingEnableBackgroundContinuity: Boolean = false

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        controller.onMicPermissionResult()
        if (granted) {
            if (pendingEnableBackgroundContinuity) {
                pendingEnableBackgroundContinuity = false
                requestNotifOrEnableBackgroundContinuity()
            } else {
                controller.onMicButtonPressed()
            }
        } else {
            pendingEnableBackgroundContinuity = false
        }
    }

    private val notificationsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        if (pendingEnableBackgroundContinuity) {
            pendingEnableBackgroundContinuity = false
            controller.setBackgroundVoiceContinuity(true)
        }
    }

    private fun requestNotifOrEnableBackgroundContinuity() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingEnableBackgroundContinuity = true
            notificationsPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            controller.setBackgroundVoiceContinuity(true)
        }
    }

    private fun handleBackgroundContinuityToggle(enabled: Boolean) {
        if (!enabled) {
            pendingEnableBackgroundContinuity = false
            controller.setBackgroundVoiceContinuity(false)
            return
        }
        if (!controller.voiceBridge.hasRecordAudioPermission()) {
            pendingEnableBackgroundContinuity = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        requestNotifOrEnableBackgroundContinuity()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::controller.isInitialized) {
            val isLight = !controller.preferences.value.resolvedAppTheme().isDark
            com.chessvoice.app.ui.components.ImmersiveSystemBarsHelper.applyImmersiveNavigation(
                window = window,
                view = window.decorView,
                isLightTheme = isLight,
                immersiveEnabled = true
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        controller = (application as ChessVoiceApplication).controller
        com.chessvoice.app.core.auth.LichessOAuthUiState.hydrate(this)
        handleReturnFromNotificationIntent(intent)
        handleLichessOAuthIntent(intent)

        setContent {
            val preferences by controller.preferences.collectAsState()
            val resolvedAppTheme = preferences.resolvedAppTheme()
            val view = LocalView.current
            val isLightTheme = !resolvedAppTheme.isDark
            SideEffect {
                com.chessvoice.app.ui.components.ImmersiveSystemBarsHelper.applyImmersiveNavigation(
                    window = window,
                    view = view,
                    isLightTheme = isLightTheme,
                    immersiveEnabled = true
                )
            }

            val coordinateActions = remember(preferences.showCoordinates, preferences.coordinateStyleName) {
                com.chessvoice.app.ui.components.BoardCoordinateActions(
                    showCoordinates = preferences.showCoordinates,
                    coordinateStyle = preferences.resolvedCoordinateStyle(),
                    onToggleShow = { on -> controller.updatePreferences { it.copy(showCoordinates = on) } },
                    onSelectStyle = { style -> controller.updatePreferences { it.withCoordinateStyle(style) } }
                )
            }

            val borderActions = remember(preferences.borderStyleName) {
                com.chessvoice.app.ui.components.BoardBorderActions(
                    borderStyle = preferences.resolvedBorderStyle(),
                    onSelectBorderStyle = { style -> controller.updatePreferences { it.withBorderStyle(style) } }
                )
            }

            val boardBackdrop = remember(preferences.selectedBoardThemeId, preferences.boardTheme, resolvedAppTheme.isDark) {
                com.chessvoice.app.ui.components.resolveBoardBackdropPalette(
                    palette = preferences.toBoardPalette(),
                    isDarkApp = resolvedAppTheme.isDark
                )
            }

            ChessVoiceTheme(
                appTheme = resolvedAppTheme,
                boardPalette = preferences.toBoardPalette()
            ) {
                val menuBubblePlayer = com.chessvoice.app.ui.components.rememberMenuBubbleSoundPlayer(
                    menuSoundsEnabled = preferences.menuSoundsEnabled,
                    voicePipelineState = com.chessvoice.core.voice.VoicePipelineState.IDLE
                )
                androidx.compose.runtime.LaunchedEffect(controller, menuBubblePlayer) {
                    controller.voiceState.collect { st ->
                        menuBubblePlayer.voicePipelineState = st.pipelineState
                    }
                }
                androidx.compose.runtime.CompositionLocalProvider(
                    com.chessvoice.app.ui.components.LocalBoardCoordinateStyle provides preferences.resolvedCoordinateStyle(),
                    com.chessvoice.app.ui.components.LocalBoardCoordinateActions provides coordinateActions,
                    com.chessvoice.app.ui.components.LocalBoardBorderStyle provides preferences.resolvedBorderStyle(),
                    com.chessvoice.app.ui.components.LocalBoardBorderActions provides borderActions,
                    com.chessvoice.app.ui.components.LocalShowBoardFrame provides preferences.showBoardFrame,
                    com.chessvoice.app.ui.components.LocalBoardAnimationStyle provides preferences.resolvedAnimationStyle(),
                    com.chessvoice.app.ui.components.LocalMenuBubblePlayer provides menuBubblePlayer,
                    com.chessvoice.app.ui.components.LocalBoardBackdropPalette provides boardBackdrop
                ) {
                val screen by controller.screen.collectAsState()
                val smartUpdater = remember(applicationContext) {
                    com.chessvoice.app.core.updater.SmartBackgroundUpdater(applicationContext)
                }
                val smartUpdateState by smartUpdater.state.collectAsState()
                val mainLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                androidx.compose.runtime.LaunchedEffect(mainLifecycleOwner, smartUpdater) {
                    mainLifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                        smartUpdater.checkAndDownloadSilently()
                    }
                }
                // AUT-97: Latido global de presencia en RESUMED para toda la app (sin depender solo de Inicio).
                val liveProfile by controller.playerProfile.collectAsState()
                val liveActivity = when (screen) {
                    AppScreen.DINO_TACTICS -> com.chessvoice.core.data.LiveActivityType.DINO_TACTICS
                    AppScreen.LEARN, AppScreen.BEGINNER_LEARN, AppScreen.ACADEMY_LESSON ->
                        com.chessvoice.core.data.LiveActivityType.ACADEMY
                    AppScreen.TWO_PLAYER_MATCH, AppScreen.ONLINE_CHALLENGE_MATCH ->
                        com.chessvoice.core.data.LiveActivityType.PLAYING_2P
                    AppScreen.BLINDFOLD -> com.chessvoice.core.data.LiveActivityType.PLAYING_BLINDFOLD
                    AppScreen.GAME, AppScreen.PHYSICAL_BOARD ->
                        com.chessvoice.core.data.LiveActivityType.PLAYING_BOT
                    else -> com.chessvoice.core.data.LiveActivityType.IDLE
                }
                val liveIdentityKey = remember(
                    liveProfile.playerId,
                    liveProfile.displayName,
                    liveProfile.fullName,
                    liveProfile.countryCode,
                    liveProfile.offlineOnly
                ) {
                    com.chessvoice.app.core.tactics.LivePresenceClient.resolveIdentity(liveProfile)
                }
                androidx.compose.runtime.LaunchedEffect(mainLifecycleOwner, liveIdentityKey, liveActivity) {
                    if (liveIdentityKey == null) return@LaunchedEffect
                    mainLifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                        while (true) {
                            val freshId = com.chessvoice.app.core.tactics.LivePresenceClient
                                .resolveIdentity(controller.playerProfile.value)
                            if (freshId == null) break
                            val ok = com.chessvoice.app.core.tactics.LivePresenceClient.shared.sendPing(
                                identity = freshId,
                                activityType = liveActivity
                            )
                            kotlinx.coroutines.delay(
                                if (ok) {
                                    com.chessvoice.core.data.LivePresencePolicy.PING_INTERVAL_MS
                                } else {
                                    com.chessvoice.core.data.LivePresencePolicy.PING_RETRY_DELAY_MS
                                }
                            )
                        }
                    }
                }
                if (smartUpdateState.isForceUpdateRequired) {
                    com.chessvoice.app.ui.components.ForceUpdateRequiredDialog(
                        state = smartUpdateState,
                        onUpdateNow = { smartUpdater.installReadyUpdate() }
                    )
                }
                val puzzlePackManager = remember(applicationContext) {
                    com.chessvoice.core.engine.PuzzlePackManager(
                        java.io.File(applicationContext.filesDir, "puzzle_packs")
                    )
                }
                var activeStormPackId by remember { mutableStateOf<String?>(null) }
                var activeStormPackTitle by remember { mutableStateOf<String?>(null) }
                var activeStormMode by remember {
                    mutableStateOf(com.chessvoice.core.engine.StormMode.STORM_3MIN)
                }
                val nnuePackManager = remember(applicationContext) {
                    com.chessvoice.core.engine.NnuePackManager(
                        nnueDir = java.io.File(applicationContext.filesDir, "nnue")
                    ).also { mgr ->
                        mgr.onPackChanged = {
                            controller.engineGateway.stockfish.resetAfterNnueChange()
                        }
                    }
                }
                val nnuePackState by nnuePackManager.state.collectAsState()
                val showBoardBackdrop = screen in setOf(
                    AppScreen.GAME,
                    AppScreen.DINO_TACTICS,
                    AppScreen.PUZZLE_STORM,
                    AppScreen.TACTICS,
                    AppScreen.TACTICS_HUB,
                    AppScreen.BLINDFOLD,
                    AppScreen.ACADEMY_LESSON,
                    AppScreen.HISTORY,
                    AppScreen.PHYSICAL_BOARD,
                    AppScreen.COORDINATES,
                    AppScreen.TWO_PLAYER_MATCH,
                    AppScreen.ONLINE_CHALLENGE_MATCH
                )
                val isUnifiedThemeScreen = screen in setOf(
                    AppScreen.MENU,
                    AppScreen.TACTICS_HUB,
                    AppScreen.LEARN,
                    AppScreen.BEGINNER_LEARN,
                    AppScreen.MATCH_SETUP,
                    AppScreen.MORE,
                    AppScreen.SETTINGS,
                    AppScreen.OPPONENTS,
                    AppScreen.STATS,
                    AppScreen.GAME,
                    AppScreen.DINO_TACTICS,
                    AppScreen.PUZZLE_STORM,
                    AppScreen.TACTICS,
                    AppScreen.BLINDFOLD,
                    AppScreen.ACADEMY_LESSON,
                    AppScreen.HISTORY,
                    AppScreen.PHYSICAL_BOARD,
                    AppScreen.COORDINATES,
                    AppScreen.TWO_PLAYER_MATCH,
                    AppScreen.ONLINE_CHALLENGE_MATCH
                )
                val activeBgId = remember(
                    preferences.selectedBackgroundId,
                    preferences.selectedAppThemeId,
                    preferences.themeMode,
                    preferences.selectedBoardThemeId,
                    preferences.boardTheme,
                    preferences.syncBackgroundWithBoardTheme,
                    isUnifiedThemeScreen
                ) {
                    preferences.resolvedGlobalBackgroundId(isUnifiedScreen = isUnifiedThemeScreen)
                }
                val activeVeilTint = if (
                    isUnifiedThemeScreen &&
                    preferences.syncBackgroundWithBoardTheme &&
                    resolvedAppTheme.matchingBoardThemeId != null
                ) {
                    boardBackdrop.topColor
                } else {
                    null
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ChessVoiceColors.Background
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // AUT-21 / AUT-46 / AUT-47: fondo visual global sincronizado con el tema activo
                        com.chessvoice.app.ui.components.AppBackgroundLayer(
                            backgroundId = activeBgId,
                            modifier = Modifier.fillMaxSize(),
                            veilTint = activeVeilTint
                        )
                        // AUT-44: tinte ambiental reactivo sincronizado con el tema de tablero activo
                        if (showBoardBackdrop) {
                            com.chessvoice.app.ui.components.BoardThemeBackdropLayer(
                                backdrop = boardBackdrop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (screen == AppScreen.SIMPLE_CLOCK) {
                                        Modifier
                                    } else {
                                        Modifier.safeDrawingPadding()
                                    }
                                )
                        ) {
                        var sharedOtbClock by remember { mutableStateOf(com.chessvoice.core.chess.ChessClockState()) }
                        var clockReturnScreen by remember { mutableStateOf(AppScreen.MENU) }
                        var clockOpenedStandalone by remember { mutableStateOf(true) }

                        // Mantiene el reloj 7-segmentos corriendo sin pérdida al alternar entre OTB y reloj.
                        androidx.compose.runtime.LaunchedEffect(sharedOtbClock.phase) {
                            while (sharedOtbClock.phase == com.chessvoice.core.chess.ClockPhase.RUNNING) {
                                kotlinx.coroutines.delay(100L)
                                sharedOtbClock = sharedOtbClock.tick(android.os.SystemClock.elapsedRealtime())
                            }
                        }

                        val handleMicClick: () -> Unit = {
                            if (controller.voiceBridge.hasRecordAudioPermission()) {
                                controller.onMicButtonPressed()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }

                        val handleToggleContinuous: () -> Unit = {
                            if (!controller.voiceBridge.hasRecordAudioPermission()) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                controller.toggleContinuousVoiceMode()
                            }
                        }

                        // AUT-CHESSVOICE-12C: recoger cada StateFlow únicamente en la pantalla que lo consume,
                        // evitando recomposiciones cruzadas en todo el árbol raíz de Compose.
                        com.chessvoice.app.ui.components.AppScreenEnterContainer(screenKey = screen) {
                        when (screen) {
                            AppScreen.PLAYER_ONBOARDING -> {
                                val prof by controller.playerProfile.collectAsState()
                                val editing by controller.editingExistingProfile.collectAsState()
                                val dinoProgress by controller.dinoTacticsProgress.collectAsState()
                                val cloudSyncStatus by controller.cloudSyncStatus.collectAsState()
                                val isGoogleSignedIn = prof.isGoogleSessionActive(cloudSyncStatus.isSignedIn)
                                val trophySummary = remember(dinoProgress) { dinoProgress.computeTrophySummary() }
                                PlayerOnboardingScreen(
                                    initialProfile = prof,
                                    isEditingExisting = editing,
                                    trophySummary = trophySummary,
                                    cloudSyncStatus = cloudSyncStatus,
                                    isGoogleSignedIn = isGoogleSignedIn,
                                    onGoogleIdTokenReceived = { tok, em, fn, photo ->
                                        controller.onGoogleIdTokenReceived(tok, em, fn, photo)
                                    },
                                    onSyncCloudNow = { controller.syncCloudProgressNow() },
                                    onSignOutGoogle = { controller.signOutGoogleAccount() },
                                    onBack = { controller.navigateTo(AppScreen.SETTINGS) },
                                    onSaveProfile = { email, fullName, age, academy, cc, city ->
                                        controller.savePlayerProfile(email, fullName, age, academy, cc, city)
                                    },
                                    onSaveProfileExtended = { email, fullName, pat, mat, fideId, fideTitle, fideRating, birthYear, age, academy, cc, city ->
                                        controller.savePlayerProfile(
                                            email = email,
                                            fullName = fullName,
                                            age = age,
                                            academy = academy,
                                            countryCode = cc,
                                            city = city,
                                            paternalSurname = pat,
                                            maternalSurname = mat,
                                            fideId = fideId,
                                            fideTitle = fideTitle,
                                            fideRating = fideRating,
                                            birthYear = birthYear
                                        )
                                    },
                                    onSaveExternalAccounts = { fideRapid, fideBlitz, ratingMonth, lichess, chessCom ->
                                        val p = controller.playerProfile.value
                                        controller.savePlayerProfile(
                                            email = p.email,
                                            fullName = p.fullName,
                                            age = p.effectiveAge(),
                                            academy = p.academy,
                                            countryCode = p.countryCode,
                                            city = p.city,
                                            paternalSurname = p.paternalSurname,
                                            maternalSurname = p.maternalSurname,
                                            fideId = p.fideId,
                                            fideTitle = p.fideTitle,
                                            fideRating = p.fideRating,
                                            birthYear = p.birthYear,
                                            fideRapidRating = fideRapid,
                                            fideBlitzRating = fideBlitz,
                                            ratingMonth = ratingMonth,
                                            lichessUsername = lichess,
                                            chessComUsername = chessCom
                                        )
                                    },
                                    onContinueOffline = { controller.continueWithoutAccountOffline() }
                                )
                            }

                            AppScreen.MENU -> {
                                val gameState by controller.gameState.collectAsState()
                                val tacticsState by controller.tacticsState.collectAsState()
                                val voiceState by controller.voiceState.collectAsState()
                                val engineDiagnostics by controller.engineDiagnostics.collectAsState()
                                val stats by controller.stats.collectAsState()
                                val savedGames by controller.savedGames.collectAsState()
                                val homeProfile by controller.playerProfile.collectAsState()
                                val homeSync by controller.cloudSyncStatus.collectAsState()
                                val homeAcademy by controller.academyProgress.collectAsState()
                                val homeDinoState by controller.dinoTacticsState.collectAsState()
                                val homeDinoProgress by controller.dinoTacticsProgress.collectAsState()
                                MainMenuScreen(
                                    gameState = gameState,
                                    tacticsState = tacticsState,
                                    voiceState = voiceState,
                                    engineDiagnostics = engineDiagnostics,
                                    stats = stats,
                                    savedGames = savedGames,
                                    themeMode = preferences.themeMode,
                                    selectedAppThemeId = resolvedAppTheme.id,
                                    selectedBackgroundId = preferences.selectedBackgroundId,
                                    backgroundMusicEnabled = preferences.backgroundMusicEnabled,
                                    backgroundMusicTrackId = preferences.backgroundMusicTrackId,
                                    backgroundMusicOrder = com.chessvoice.core.data.MusicPlaybackOrder.fromKey(preferences.backgroundMusicOrder),
                                    musicSourceMode = com.chessvoice.core.data.MusicSourceMode.fromKey(preferences.musicSourceMode),
                                    customMusicFolderUri = preferences.customMusicFolderUri,
                                    customMusicFolderLabel = preferences.customMusicFolderLabel,
                                    academyCompletedLessons = homeAcademy.completedLessonIds.size,
                                    academyTotalLessons = com.chessvoice.core.data.AcademyCatalog.allLessons.size,
                                    dinoSession = homeDinoState.session,
                                    dinoBestCompleted = homeDinoProgress.bestByTask.values.maxOfOrNull { it.completedCount } ?: 0,
                                    dinoBestTotal = homeDinoProgress.bestByTask.values.maxOfOrNull { it.totalCount } ?: 50,
                                    dinoBestLives = homeDinoProgress.bestByTask.values.maxOfOrNull { it.livesLeft } ?: 3,
                                    showOtbCameraLab = BuildConfig.ENABLE_OTB_CAMERA_LAB,
                                    usageCounts = preferences.usageCounts,
                                    usageLastSeenMs = preferences.usageLastSeenMs,
                                    playerProfile = homeProfile,
                                    cloudSyncStatus = homeSync,
                                    smartUpdateState = smartUpdateState,
                                    onInstallReadyUpdate = { smartUpdater.installReadyUpdate() },
                                    onOpenAccountSettings = { controller.navigateTo(AppScreen.SETTINGS) },
                                    onOpenGoogleSignIn = { controller.openPlayerProfileEditor() },
                                    onSelectAppTheme = { id ->
                                        controller.updatePreferences { it.withSelectedAppThemeAndSync(id) }
                                    },
                                    onSelectBackground = { id ->
                                        val paired = com.chessvoice.core.data.AppBackgroundCatalog.resolve(id).pairedThemeId
                                        if (paired != null) {
                                            controller.updatePreferences { it.withSelectedAppThemeAndSync(paired) }
                                        }
                                    },
                                    onSyncBoardTheme = { boardId ->
                                        controller.updatePreferences { it.withUnifiedThemeFromBoard(boardId) }
                                    },
                                    onToggleMusicEnabled = { on ->
                                        controller.updatePreferences { it.copy(backgroundMusicEnabled = on) }
                                    },
                                    onSelectMusicTrack = { trackId ->
                                        controller.updatePreferences { it.copy(backgroundMusicTrackId = trackId) }
                                    },
                                    onSelectMusicOrder = { order ->
                                        controller.updatePreferences { it.copy(backgroundMusicOrder = order.name) }
                                    },
                                    onSelectCustomMusicFolder = { uri, label ->
                                        controller.updatePreferences {
                                            it.copy(
                                                musicSourceMode = com.chessvoice.core.data.MusicSourceMode.CUSTOM_FOLDER.name,
                                                customMusicFolderUri = uri,
                                                customMusicFolderLabel = label,
                                                backgroundMusicEnabled = true
                                            )
                                        }
                                    },
                                    onClearCustomMusicFolder = {
                                        controller.updatePreferences {
                                            it.copy(
                                                musicSourceMode = com.chessvoice.core.data.MusicSourceMode.APP_CATALOG.name,
                                                customMusicFolderUri = null,
                                                customMusicFolderLabel = ""
                                            )
                                        }
                                    },
                                    onToggleMusic = { controller.toggleBackgroundMusic() },
                                    onToggleTheme = { controller.toggleThemeMode() },
                                    onResumeActiveGame = { controller.resumeActiveGame() },
                                    onOpenPlaySetup = { controller.openMatchSetup(physicalBoardMode = false, blindfoldMode = false) },
                                    onOpenDinoTactics = { controller.openDinoTacticsHub() },
                                    onOpenClock = {
                                        clockReturnScreen = AppScreen.MENU
                                        clockOpenedStandalone = true
                                        controller.navigateTo(AppScreen.SIMPLE_CLOCK)
                                    },
                                    onOpenTwoPlayerMatch = {
                                        com.chessvoice.app.ui.screens.LiveMirrorSessionConfigState.selectEntryMode(
                                            com.chessvoice.core.data.TwoPlayerEntryMode.ONLINE_TWO_DEVICES
                                        )
                                        controller.navigateTo(AppScreen.TWO_PLAYER_MATCH)
                                    },
                                    onOpenTwoPlayerOnline = {
                                        com.chessvoice.app.ui.screens.LiveMirrorSessionConfigState.selectEntryMode(
                                            com.chessvoice.core.data.TwoPlayerEntryMode.ONLINE_TWO_DEVICES
                                        )
                                        controller.navigateTo(AppScreen.TWO_PLAYER_MATCH)
                                    },
                                    onOpenTwoPlayerOffline = {
                                        com.chessvoice.app.ui.screens.LiveMirrorSessionConfigState.selectEntryMode(
                                            com.chessvoice.core.data.TwoPlayerEntryMode.OFFLINE_SAME_DEVICE
                                        )
                                        controller.navigateTo(AppScreen.TWO_PLAYER_MATCH)
                                    },
                                    onLaunchAcceptedChallenge = { ch ->
                                        val myId = com.chessvoice.app.core.tactics.LivePresenceClient
                                            .loadLocalIdentity(this@MainActivity)?.playerId
                                            ?.ifBlank { controller.playerProfile.value.playerId }
                                            ?: controller.playerProfile.value.playerId
                                        val hint = if (myId.isNotBlank() && myId == ch.fromPlayerId) {
                                            ch.toName
                                        } else {
                                            ch.fromName
                                        }
                                        com.chessvoice.app.ui.components.AcceptedChallengeLaunchState.setAccepted(ch, hint)
                                        controller.navigateTo(AppScreen.ONLINE_CHALLENGE_MATCH)
                                    },
                                    onOpenOtbCameraLab = { controller.navigateTo(AppScreen.OTB_CAMERA_LAB) },
                                    onOpenAcademy = { controller.navigateTo(AppScreen.LEARN) },
                                    onOpenSettings = { controller.navigateTo(AppScreen.SETTINGS) },
                                    onOpenPhysicalBoardSetup = { controller.openMatchSetup(physicalBoardMode = true, blindfoldMode = false) },
                                    onOpenBlindfoldSetup = { controller.openMatchSetup(physicalBoardMode = false, blindfoldMode = true) },
                                    onOpenTactics = { controller.navigateTo(AppScreen.TACTICS_HUB) },
                                    onOpenCoordinates = { controller.navigateTo(AppScreen.COORDINATES) },
                                    onOpenStats = { controller.navigateTo(AppScreen.STATS) },
                                    onOpenHistory = { controller.navigateTo(AppScreen.HISTORY) },
                                    onNavigateTab = { controller.navigateTo(it) }
                                )
                            }

                            AppScreen.TACTICS_HUB -> {
                                val tacticsState by controller.tacticsState.collectAsState()
                                val packManifest by puzzlePackManager.manifest.collectAsState()
                                val packStates by puzzlePackManager.states.collectAsState()
                                LaunchedEffect(puzzlePackManager) {
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        puzzlePackManager.fetchManifestOrFallback()
                                    }
                                }
                                TacticsHubScreen(
                                    tacticsState = tacticsState,
                                    preferences = preferences,
                                    onOpenDifficulty = { diff ->
                                        controller.selectTacticsDifficulty(diff)
                                        controller.navigateTo(AppScreen.TACTICS)
                                    },
                                    onOpenPuzzleById = { controller.openTacticsPuzzleById(it) },
                                    onOpenStats = { controller.navigateTo(AppScreen.STATS) },
                                    onNavigateTab = { controller.navigateTo(it) },
                                    onOpenDinoTactics = { controller.openDinoTacticsHub() },
                                    onOpenPuzzleStorm = {
                                        activeStormPackId = null
                                        activeStormPackTitle = null
                                        activeStormMode = com.chessvoice.core.engine.StormMode.STORM_3MIN
                                        controller.navigateTo(AppScreen.PUZZLE_STORM)
                                    },
                                    puzzlePackEntries = packManifest.packs,
                                    puzzlePackStates = packStates,
                                    onDownloadPuzzlePack = { puzzlePackManager.startDownloadAsync(it) },
                                    onCancelPuzzlePack = { puzzlePackManager.cancelDownload(it) },
                                    onDeletePuzzlePack = { puzzlePackManager.deletePack(it) },
                                    onPlayPuzzlePack = { entry, mode ->
                                        activeStormPackId = entry.id
                                        activeStormPackTitle = entry.titleEs
                                        activeStormMode = mode
                                        controller.navigateTo(AppScreen.PUZZLE_STORM)
                                    },
                                    onSpeakText = { spoken ->
                                        controller.voiceBridge.speak(spoken, forceEvenIfDisabled = true)
                                    }
                                )
                            }

                            AppScreen.PUZZLE_STORM -> {
                                val packManifest by puzzlePackManager.manifest.collectAsState()
                                val packStates by puzzlePackManager.states.collectAsState()
                                val stormEntry = packManifest.packs.firstOrNull { it.id == "storm_basic" }
                                val stormState = packStates["storm_basic"]
                                    ?: com.chessvoice.core.engine.PuzzlePackState.NotDownloaded
                                val tacticsState by controller.tacticsState.collectAsState()
                                PuzzleStormScreen(
                                    preferences = preferences,
                                    onBack = { controller.navigateTo(AppScreen.TACTICS_HUB) },
                                    packManager = puzzlePackManager,
                                    activePackId = activeStormPackId,
                                    activePackTitle = activeStormPackTitle,
                                    stormMode = activeStormMode,
                                    stormPackEntry = stormEntry,
                                    stormPackState = stormState,
                                    onDownloadStormPack = { puzzlePackManager.startDownloadAsync("storm_basic") },
                                    onCancelStormPack = { puzzlePackManager.cancelDownload("storm_basic") },
                                    initialTargetElo = tacticsState.progress.tacticalRating
                                )
                            }

                            AppScreen.DINO_TACTICS -> {
                                val dinoState by controller.dinoTacticsState.collectAsState()
                                val dinoProgress by controller.dinoTacticsProgress.collectAsState()
                                val dinoProfile by controller.playerProfile.collectAsState()
                                val dinoSync by controller.cloudSyncStatus.collectAsState()
                                DinoTacticsScreen(
                                    state = dinoState,
                                    progress = dinoProgress,
                                    preferences = preferences,
                                    isGoogleSignedIn = dinoProfile.isGoogleSessionActive(dinoSync.isSignedIn),
                                    isSyncAuthExpired = dinoSync.isAuthExpired,
                                    onBack = { controller.navigateTo(AppScreen.TACTICS_HUB) },
                                    onSelectMode = { controller.selectDinoTacticsMode(it) },
                                    onOpenProfileEditor = { controller.openPlayerProfileEditor() },
                                    onStartTask = { controller.startDinoTask(it) },
                                    onExitTaskToList = { controller.exitDinoTaskToList() },
                                    onOpenLeaderboard = { controller.openDinoLeaderboard(it) },
                                    onSelectLeaderboardScope = { controller.selectDinoLeaderboardScope(it) },
                                    onRefreshLeaderboard = { controller.refreshDinoLeaderboard() },
                                    onCloseLeaderboard = { controller.closeDinoLeaderboard() },
                                    onSquareClick = { controller.onDinoSquareClicked(it) },
                                    onMoveDrag = { from, to -> controller.onDinoMoveDragged(from, to) },
                                    onPromotionSelected = { controller.onDinoPromotionSelected(it) },
                                    onDismissPromotion = { controller.dismissDinoPromotion() },
                                    onHintClick = { controller.requestDinoHint() },
                                    onSpeakClick = { controller.speakDinoExercise() },
                                    onRestartTask = { controller.restartActiveDinoTask() },
                                    onSelectBoardTheme = { id ->
                                        controller.updatePreferences { it.withUnifiedThemeFromBoard(id) }
                                    },
                                    onSelectPieceSet = { setId ->
                                        controller.updatePreferences { it.copy(pieceSet = setId) }
                                    },
                                    onTimerPausedChanged = { paused ->
                                        controller.setDinoTimerPaused(paused)
                                    }
                                )
                            }

                            AppScreen.LEARN -> {
                                val openingGuide = remember { controller.loadOpeningGuideOffline() }
                                val coachProgress by controller.coachProgress.collectAsState()
                                val academyProgress by controller.academyProgress.collectAsState()
                                val coachRec = remember(coachProgress) { controller.buildCoachRecommendation() }
                                val recommendedModId = remember(coachProgress.topWeaknessMotifName) {
                                    com.chessvoice.core.data.AcademyCatalog.recommendedModuleIdForMotif(
                                        coachProgress.topWeaknessMotifName
                                    )
                                }
                                LearnScreen(
                                    onOpenCoordinates = { controller.navigateTo(AppScreen.COORDINATES) },
                                    onOpenPhysicalBoard = { controller.openMatchSetup(physicalBoardMode = true) },
                                    onOpenAnalysis = { controller.navigateTo(AppScreen.HISTORY) },
                                    onOpenOpponents = { controller.navigateTo(AppScreen.OPPONENTS) },
                                    onSelectOpponentForStudy = { controller.selectOpponentAndOpenSetup(it) },
                                    onNavigateTab = { controller.navigateTo(it) },
                                    openingGuideEntries = openingGuide,
                                    coachProgress = coachProgress,
                                    coachRecommendation = coachRec,
                                    onSelectRecommendedDino = { level ->
                                        controller.selectOpponentTierAndOpenSetup(
                                            com.chessvoice.core.engine.DifficultyLevels30.byLevel(level)
                                        )
                                    },
                                    onSpeakCoachSummary = { controller.speakCoachSummary() },
                                    academyProgress = academyProgress,
                                    recommendedAcademyModuleId = recommendedModId,
                                    onOpenAcademyModule = { controller.openAcademyModule(it) },
                                    onOpenDinoTactics = { controller.openDinoTacticsHub() },
                                    onOpenBeginnerLearn = { controller.navigateTo(AppScreen.BEGINNER_LEARN) },
                                    useOnlineAnalysisAssist = preferences.useOnlineAnalysisAssist
                                )
                            }

                            AppScreen.BEGINNER_LEARN -> {
                                com.chessvoice.app.ui.screens.BeginnerLearnScreen(
                                    preferences = preferences,
                                    onSpeakText = { spoken ->
                                        controller.voiceBridge.speak(spoken, forceEvenIfDisabled = true)
                                    },
                                    onProgressChanged = { controller.onBeginnerLessonProgressSaved() },
                                    onBack = { controller.navigateTo(AppScreen.LEARN) }
                                )
                            }

                            AppScreen.ACADEMY_LESSON -> {
                                val academyState by controller.academyState.collectAsState()
                                AcademyLessonScreen(
                                    state = academyState,
                                    preferences = preferences,
                                    onBack = { controller.navigateTo(AppScreen.LEARN) },
                                    onSquareClick = { controller.onAcademySquareClicked(it) },
                                    onMoveDrag = { from, to -> controller.onAcademyMoveDragged(from, to) },
                                    onPromotionSelected = { controller.onAcademyPromotionSelected(it) },
                                    onDismissPromotion = { controller.dismissAcademyPromotion() },
                                    onHintClick = { controller.requestAcademyHint() },
                                    onResetClick = { controller.resetCurrentAcademyLesson() },
                                    onSpeakLesson = { controller.speakCurrentAcademyLesson() },
                                    onNextLesson = { controller.nextAcademyLesson() },
                                    onQuizPassed = { controller.recordAcademyQuizPassed() },
                                    onOpenRelatedOpening = { controller.navigateTo(AppScreen.LEARN) }
                                )
                            }

                            AppScreen.COORDINATES -> {
                                val coordinatesState by controller.coordinatesState.collectAsState()
                                val voiceState by controller.voiceState.collectAsState()
                                CoordinatesTrainerScreen(
                                    state = coordinatesState,
                                    voiceState = voiceState,
                                    preferences = preferences,
                                    onBack = { controller.navigateTo(AppScreen.LEARN) },
                                    onSquareClick = { controller.onCoordinatesSquareClicked(it) },
                                    onToggleSide = { controller.toggleCoordinatesSide() },
                                    onReset = { controller.resetCoordinatesSession() },
                                    onSpeakTarget = { controller.speakCurrentCoordinateTarget() },
                                    onMicClick = handleMicClick
                                )
                            }

                            AppScreen.OPPONENTS -> {
                                val setupConfig by controller.setupConfig.collectAsState()
                                OpponentsScreen(
                                    selectedLevel = setupConfig.resolvedTier.level,
                                    dinosaurResults = preferences.dinosaurResults,
                                    onBack = { controller.navigateTo(AppScreen.MATCH_SETUP) },
                                    onSelectOpponentTier = { controller.selectOpponentTierAndOpenSetup(it) },
                                    onNavigateTab = { controller.navigateTo(it) }
                                )
                            }

                            AppScreen.MATCH_SETUP -> {
                                val setupConfig by controller.setupConfig.collectAsState()
                                MatchSetupScreen(
                                    config = setupConfig,
                                    engineDisplayName = controller.engineGateway.engineDisplayName,
                                    dinosaurResults = preferences.dinosaurResults,
                                    onChangeOpponent = { controller.navigateTo(AppScreen.OPPONENTS) },
                                    onUpdateConfig = { controller.updateSetupConfig(it) },
                                    onStartMatch = { controller.startNewGame(it) },
                                    onNavigateTab = { controller.navigateTo(it) },
                                    nnuePackState = nnuePackState,
                                    onDownloadNnue = { nnuePackManager.startDownloadAsync() },
                                    onCancelNnue = { nnuePackManager.cancelDownload() }
                                )
                            }

                            AppScreen.GAME -> {
                                val gameState by controller.gameState.collectAsState()
                                val voiceState by controller.voiceState.collectAsState()
                                GameScreen(
                                    gameState = gameState,
                                    clockStateFlow = controller.clockState,
                                    voiceState = voiceState,
                                    preferences = preferences,
                                    onBack = { controller.navigateTo(AppScreen.MENU) },
                                    onOpenPhysicalMode = { controller.navigateTo(AppScreen.PHYSICAL_BOARD) },
                                    onRestartSameConfig = { controller.restartCurrentGameWithSameConfig() },
                                    onOpenNewSetup = { controller.openEditNewGameSetup() },
                                    onSquareClick = { controller.onGameSquareClicked(it) },
                                    onMoveDrag = { from, to -> controller.onGameMoveDragged(from, to) },
                                    onPromotionSelected = { controller.onGamePromotionSelected(it) },
                                    onDismissPromotion = { controller.dismissGamePromotion() },
                                    onResolveAmbiguous = { controller.resolveAmbiguousMove(it) },
                                    onConfirmPending = { controller.confirmPendingVoiceAction() },
                                    onCancelPending = { controller.requestVoiceCorrectionFromButton() },
                                    onMicClick = handleMicClick,
                                    onToggleContinuousVoice = handleToggleContinuous,
                                    onRepeatLastMove = { controller.repeatLastSpokenMove() },
                                    onUndo = { controller.undoLastMoveInGame() },
                                    onFlipBoard = { controller.toggleBoardFlip() },
                                    onSaveGame = { controller.saveCurrentGameToLibrary(it) },
                                    onHint = { controller.requestGameHint() },
                                    onAnalyzeGame = { controller.analyzeActiveFinishedGame() },
                                    onUpdateVoiceQuickSettings = { ttsOn, rate ->
                                        controller.updatePreferences {
                                            it.copy(ttsEnabled = ttsOn, ttsSpeechRate = rate)
                                        }
                                    },
                                    onSelectBoardTheme = { id ->
                                        controller.updatePreferences { it.withUnifiedThemeFromBoard(id) }
                                    },
                                    onSelectPieceSet = { setId ->
                                        controller.updatePreferences { it.copy(pieceSet = setId) }
                                    },
                                    pgnProvider = { controller.getCurrentGamePgn() }
                                )
                            }

                            AppScreen.PHYSICAL_BOARD -> {
                                val gameState by controller.gameState.collectAsState()
                                val voiceState by controller.voiceState.collectAsState()
                                PhysicalBoardScreen(
                                    gameState = gameState,
                                    clockStateFlow = controller.clockState,
                                    voiceState = voiceState,
                                    preferences = preferences,
                                    onBack = { controller.navigateTo(AppScreen.MENU) },
                                    onSwitchToDigitalBoard = { controller.navigateTo(AppScreen.GAME) },
                                    onRestartSameConfig = { controller.restartCurrentGameWithSameConfig() },
                                    onOpenNewSetup = { controller.openEditNewGameSetup() },
                                    onToggleShowPosition = { controller.toggleShowPositionOverlay() },
                                    onToggleBackgroundContinuity = { handleBackgroundContinuityToggle(it) },
                                    isBatteryUnrestricted = controller.isIgnoringBatteryOptimizations(),
                                    oemBatteryGuidance = controller.batteryOemGuidance(),
                                    runtimeDiagnosticsFlow = controller.voiceRuntimeDiagnostics,
                                    onOpenBatterySettings = {
                                        runCatching { startActivity(controller.buildBatterySettingsIntent()) }
                                    },
                                    onMicClick = handleMicClick,
                                    onToggleContinuousVoice = handleToggleContinuous,
                                    onRepeatLastMove = { controller.repeatLastSpokenMove() },
                                    onUndo = { controller.undoLastMoveInGame() },
                                    onHint = { controller.requestGameHint() },
                                    onPauseOrResume = { controller.toggleGamePause() },
                                    onSquareClick = { controller.onGameSquareClicked(it) },
                                    onMoveDrag = { from, to -> controller.onGameMoveDragged(from, to) },
                                    onPromotionSelected = { controller.onGamePromotionSelected(it) },
                                    onDismissPromotion = { controller.dismissGamePromotion() },
                                    onConfirmPending = { controller.confirmPendingVoiceAction() },
                                    onCancelPending = { controller.cancelPendingVoiceAction() },
                                    sharedClock = sharedOtbClock,
                                    onOpenFullClock = {
                                        clockReturnScreen = AppScreen.PHYSICAL_BOARD
                                        clockOpenedStandalone = false
                                        controller.navigateTo(AppScreen.SIMPLE_CLOCK)
                                    },
                                    onToggleClockPause = {
                                        sharedOtbClock = sharedOtbClock.togglePause(android.os.SystemClock.elapsedRealtime())
                                    }
                                )
                            }

                            AppScreen.BLINDFOLD -> {
                                val gameState by controller.gameState.collectAsState()
                                val voiceState by controller.voiceState.collectAsState()
                                BlindfoldGameScreen(
                                    gameState = gameState,
                                    clockStateFlow = controller.clockState,
                                    voiceState = voiceState,
                                    preferences = preferences,
                                    onBack = { controller.navigateTo(AppScreen.MENU) },
                                    onRestartSameConfig = { controller.restartCurrentGameWithSameConfig() },
                                    onOpenNewSetup = { controller.openEditNewGameSetup() },
                                    onToggleShowPosition = { controller.toggleShowPositionOverlay() },
                                    onToggleBackgroundContinuity = { handleBackgroundContinuityToggle(it) },
                                    isBatteryUnrestricted = controller.isIgnoringBatteryOptimizations(),
                                    oemBatteryGuidance = controller.batteryOemGuidance(),
                                    runtimeDiagnosticsFlow = controller.voiceRuntimeDiagnostics,
                                    onOpenBatterySettings = {
                                        runCatching { startActivity(controller.buildBatterySettingsIntent()) }
                                    },
                                    onMicClick = handleMicClick,
                                    onToggleContinuousVoice = handleToggleContinuous,
                                    onRepeatLastMove = { controller.repeatLastSpokenMove() },
                                    onUndo = { controller.undoLastMoveInGame() },
                                    onHint = { controller.requestGameHint() },
                                    onPauseOrResume = { controller.toggleGamePause() },
                                    onConfirmPending = { controller.confirmPendingVoiceAction() },
                                    onCancelPending = { controller.requestVoiceCorrectionFromButton() },
                                    onResolveAmbiguous = { controller.resolveAmbiguousMove(it) },
                                    onBlindfoldBoardMove = { from, to -> controller.onGameMoveDragged(from, to) }
                                )
                            }

                            AppScreen.TACTICS -> {
                                val tacticsState by controller.tacticsState.collectAsState()
                                val voiceState by controller.voiceState.collectAsState()
                                TacticsScreen(
                                    tacticsState = tacticsState,
                                    voiceState = voiceState,
                                    preferences = preferences,
                                    onBack = { controller.navigateTo(AppScreen.TACTICS_HUB) },
                                    onSelectDifficulty = { controller.selectTacticsDifficulty(it) },
                                    onSquareClick = { controller.onTacticsSquareClicked(it) },
                                    onMoveDrag = { from, to -> controller.onTacticsMoveDragged(from, to) },
                                    onPromotionSelected = { controller.onTacticsPromotionSelected(it) },
                                    onDismissPromotion = { controller.dismissTacticsPromotion() },
                                    onMicClick = handleMicClick,
                                    onHintClick = { controller.requestTacticsHint() },
                                    onRepeatClick = { controller.repeatTacticsInstruction() },
                                    onResetClick = { controller.resetCurrentTacticsPuzzle() },
                                    onNextClick = { controller.nextTacticsPuzzle() }
                                )
                            }

                            AppScreen.MORE -> {
                                val savedGames by controller.savedGames.collectAsState()
                                val engineDiagnostics by controller.engineDiagnostics.collectAsState()
                                val updaterState by controller.updaterState.collectAsState()
                                MoreScreen(
                                    savedGames = savedGames,
                                    engineDiagnostics = engineDiagnostics,
                                    updaterState = updaterState,
                                    onOpenHistory = { controller.navigateTo(AppScreen.HISTORY) },
                                    onOpenStats = { controller.navigateTo(AppScreen.STATS) },
                                    onOpenCoordinates = { controller.navigateTo(AppScreen.COORDINATES) },
                                    onOpenPhysicalBoard = { controller.openMatchSetup(physicalBoardMode = true, blindfoldMode = false) },
                                    onOpenClock = {
                                        clockReturnScreen = AppScreen.MORE
                                        clockOpenedStandalone = true
                                        controller.navigateTo(AppScreen.SIMPLE_CLOCK)
                                    },
                                    onOpenBlindfold = { controller.openMatchSetup(physicalBoardMode = false, blindfoldMode = true) },
                                    onOpenOpponents = { controller.navigateTo(AppScreen.OPPONENTS) },
                                    onOpenOtbCameraLab = { controller.navigateTo(AppScreen.OTB_CAMERA_LAB) },
                                    onOpenSettings = { controller.navigateTo(AppScreen.SETTINGS) },
                                    onNavigateTab = { controller.navigateTo(it) }
                                )
                            }

                            AppScreen.HISTORY -> {
                                val savedGames by controller.savedGames.collectAsState()
                                val analysisState by controller.analysisState.collectAsState()
                                val historyProfile by controller.playerProfile.collectAsState()
                                HistoryAnalysisScreen(
                                    savedGames = savedGames,
                                    analysisState = analysisState,
                                    preferences = preferences,
                                    onBack = { controller.navigateTo(AppScreen.MORE) },
                                    onOpenStats = { controller.navigateTo(AppScreen.STATS) },
                                    onResumeSavedGame = { controller.loadSavedGame(it) },
                                    onSelectForAnalysis = { controller.openGameForAnalysis(it) },
                                    onDeleteSavedGame = { controller.deleteSavedGame(it) },
                                    onStepAnalysisPly = { controller.stepAnalysisToPly(it) },
                                    onStartGameReview = { controller.startFullGameReview() },
                                    onCancelGameReview = { controller.cancelGameReview() },
                                    onSpeakReviewSummary = { controller.speakGameReviewSummary() },
                                    onExplainWithCoach = { controller.explainCurrentAnalysisMoveWithCoach() },
                                    onSpeakCoachExplanation = { controller.speakCurrentCoachExplanation() },
                                    onShareAnnotatedPgn = {
                                        controller.buildAnnotatedReviewPgn()?.let { (pgn, title) ->
                                            startActivity(Intent.createChooser(controller.buildSharePgnIntent(pgn, title), "Exportar PGN anotado"))
                                        }
                                    },
                                    onSharePgn = { pgn, title ->
                                        startActivity(Intent.createChooser(controller.buildSharePgnIntent(pgn, title), "Exportar PGN"))
                                    },
                                    onNavigateTab = { controller.navigateTo(it) },
                                    linkedLichessUsername = historyProfile.lichessUsername,
                                    linkedChessComUsername = historyProfile.chessComUsername,
                                    onImportExternalGame = { controller.openCustomRecordForAnalysis(it) }
                                )
                            }

                            AppScreen.STATS -> {
                                val stats by controller.stats.collectAsState()
                                val tacticsState by controller.tacticsState.collectAsState()
                                StatsScreen(
                                    stats = stats,
                                    tacticsProgress = tacticsState.progress,
                                    onBack = { controller.navigateTo(AppScreen.MORE) },
                                    onOpenHistory = { controller.navigateTo(AppScreen.HISTORY) },
                                    onNavigateTab = { controller.navigateTo(it) }
                                )
                            }

                            AppScreen.OTB_CAMERA_LAB -> {
                                if (BuildConfig.ENABLE_OTB_CAMERA_LAB) {
                                    com.chessvoice.app.ui.screens.OtbCameraScreen(
                                        boardPalette = preferences.toBoardPalette(),
                                        pieceSet = preferences.pieceSet,
                                        sharedClock = sharedOtbClock,
                                        onOpenFullClock = {
                                            clockReturnScreen = AppScreen.OTB_CAMERA_LAB
                                            clockOpenedStandalone = false
                                            controller.navigateTo(AppScreen.SIMPLE_CLOCK)
                                        },
                                        onToggleClockPause = {
                                            sharedOtbClock = sharedOtbClock.togglePause(android.os.SystemClock.elapsedRealtime())
                                        },
                                        onBack = { controller.navigateTo(AppScreen.MORE) },
                                        onSpeakValidatedMove = { spoken ->
                                            controller.voiceBridge.speak(spoken, forceEvenIfDisabled = true)
                                        }
                                    )
                                } else {
                                    LaunchedEffect(Unit) { controller.navigateTo(AppScreen.MORE) }
                                }
                            }

                            AppScreen.SIMPLE_CLOCK -> {
                                com.chessvoice.app.ui.screens.SimpleChessClockScreen(
                                    externalClock = if (clockOpenedStandalone) null else sharedOtbClock,
                                    onExternalClockChange = if (clockOpenedStandalone) null else { next -> sharedOtbClock = next },
                                    manageTickLoopInternally = clockOpenedStandalone,
                                    standaloneMode = clockOpenedStandalone,
                                    onBack = { controller.navigateTo(clockReturnScreen) }
                                )
                            }

                            AppScreen.TWO_PLAYER_MATCH -> {
                                val voiceState by controller.voiceState.collectAsState()
                                val twoPlayerProfile by controller.playerProfile.collectAsState()
                                val twoPlayerDisplayName = twoPlayerProfile.displayName.ifBlank { "Jugador" }
                                val twoPlayerAccountHash = com.chessvoice.core.data.MatchPeerDiscoveryCodec.hashAccountKey(twoPlayerProfile.email)
                                com.chessvoice.app.ui.screens.TwoPlayerMatchScreen(
                                    sharedClock = sharedOtbClock,
                                    onSharedClockChange = { sharedOtbClock = it },
                                    voiceState = voiceState,
                                    preferences = preferences,
                                    localDisplayName = twoPlayerDisplayName,
                                    localAccountHash = twoPlayerAccountHash,
                                    onMicClick = handleMicClick,
                                    onAutoStartListening = {
                                        if (controller.voiceBridge.hasRecordAudioPermission() &&
                                            controller.voiceState.value.pipelineState == com.chessvoice.core.voice.VoicePipelineState.IDLE
                                        ) {
                                            controller.onMicButtonPressed()
                                        }
                                    },
                                    onStopListening = {
                                        controller.voiceBridge.stopListening()
                                    },
                                    onSpeakMoveEcho = { spoken ->
                                        controller.voiceBridge.speak(spoken, forceEvenIfDisabled = true)
                                    },
                                    onOpenFullClock = {
                                        clockReturnScreen = AppScreen.TWO_PLAYER_MATCH
                                        clockOpenedStandalone = false
                                        controller.navigateTo(AppScreen.SIMPLE_CLOCK)
                                    },
                                    onSaveToLibrary = { controller.saveCustomRecordToLibrary(it) },
                                    onSaveAndOpenAnalysis = { controller.openCustomRecordForAnalysis(it) },
                                    onBack = { controller.navigateTo(AppScreen.MENU) }
                                )
                            }

                            AppScreen.ONLINE_CHALLENGE_MATCH -> {
                                val onlineChallenge = com.chessvoice.app.ui.components.AcceptedChallengeLaunchState.activeChallenge
                                val onlineProfile by controller.playerProfile.collectAsState()
                                val onlineIdentity = remember(this@MainActivity, onlineProfile.playerId, onlineProfile.offlineOnly) {
                                    com.chessvoice.app.core.tactics.LivePresenceClient.loadLocalIdentity(this@MainActivity)
                                }
                                if (onlineChallenge != null) {
                                    com.chessvoice.app.ui.screens.OnlineChallengeMatchScreen(
                                        challenge = onlineChallenge,
                                        localPlayerId = onlineIdentity?.playerId ?: onlineProfile.playerId,
                                        localDisplayName = onlineIdentity?.displayName ?: onlineProfile.displayName.ifBlank { "Jugador" },
                                        opponentNameHint = com.chessvoice.app.ui.components.AcceptedChallengeLaunchState.opponentDisplayNameHint,
                                        preferences = preferences,
                                        onSpeakMove = { spoken ->
                                            controller.voiceBridge.speak(spoken, forceEvenIfDisabled = true)
                                        },
                                        onBack = {
                                            com.chessvoice.app.ui.components.AcceptedChallengeLaunchState.clear()
                                            controller.navigateTo(AppScreen.MENU)
                                        }
                                    )
                                } else {
                                    LaunchedEffect(Unit) { controller.navigateTo(AppScreen.MENU) }
                                }
                            }

                            AppScreen.SETTINGS -> {
                                val voiceState by controller.voiceState.collectAsState()
                                val engineDiagnostics by controller.engineDiagnostics.collectAsState()
                                val resourceSnapshot by controller.resourceSnapshot.collectAsState()
                                val updaterState by controller.updaterState.collectAsState()
                                val learnedEntries by controller.learnedEntries.collectAsState()
                                val recurringConfusions by controller.recurringConfusions.collectAsState()
                                val permissionStatus by controller.permissionStatus.collectAsState()
                                val runtimeDiagnostics by controller.voiceRuntimeDiagnostics.collectAsState()
                                val voiceFailureCount by controller.voiceFailureCount.collectAsState()
                                val voiceFailureSummary by controller.voiceFailureSessionSummary.collectAsState()
                                val calibrationProfile by controller.calibrationProfile.collectAsState()
                                val neuralPackState by controller.neuralPackState.collectAsState()
                                val neuralPackStates by controller.neuralPackStates.collectAsState()
                                val activeNeuralVoiceId by controller.activeNeuralVoiceId.collectAsState()
                                val playerProfile by controller.playerProfile.collectAsState()
                                val dinoProgress by controller.dinoTacticsProgress.collectAsState()
                                val cloudSyncStatus by controller.cloudSyncStatus.collectAsState()
                                val isGoogleSignedIn = playerProfile.isGoogleSessionActive(cloudSyncStatus.isSignedIn)
                                val trophySummary = remember(dinoProgress) { dinoProgress.computeTrophySummary() }
                                SettingsScreen(
                                    preferences = preferences,
                                    playerProfile = playerProfile,
                                    trophySummary = trophySummary,
                                    cloudSyncStatus = cloudSyncStatus,
                                    isGoogleSignedIn = isGoogleSignedIn,
                                    onSyncCloudNow = { controller.syncCloudProgressNow() },
                                    onSignOutGoogle = { controller.signOutGoogleAccount() },
                                    onOpenPlayerProfile = { controller.openPlayerProfileEditor() },
                                    voiceState = voiceState,
                                    engineDiagnostics = engineDiagnostics,
                                    resourceSnapshot = resourceSnapshot,
                                    updaterState = updaterState,
                                    onBack = { controller.navigateTo(AppScreen.MORE) },
                                    onUpdatePreferences = { controller.updatePreferences(it) },
                                    onTestVoice = { controller.testVoiceSynthesis() },
                                    onTestBoardSound = { controller.testBoardSound() },
                                    onTestRepeatCue = { controller.testRepeatCue() },
                                    onTestListenReadyCue = { controller.testListenReadyCue() },
                                    neuralPackState = neuralPackState,
                                    neuralPackStates = neuralPackStates,
                                    activeNeuralVoiceId = activeNeuralVoiceId,
                                    onSelectNeuralVoice = { controller.selectNeuralVoice(it) },
                                    onStartNeuralDownload = { controller.startNeuralVoiceDownload(it) },
                                    onCancelNeuralDownload = { controller.cancelNeuralVoiceDownload(it) },
                                    onDeleteNeuralPack = { controller.deleteNeuralVoicePack(it) },
                                    onTestNeuralVoice = { controller.testNeuralVoice(it) },
                                    learnedPronunciationsCount = learnedEntries.size,
                                    learnedEntries = learnedEntries,
                                    recurringConfusions = recurringConfusions,
                                    permissionStatus = permissionStatus,
                                    runtimeDiagnostics = runtimeDiagnostics,
                                    onRequestMicPermission = {
                                        if (!controller.voiceBridge.hasRecordAudioPermission()) {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                        controller.refreshVoicePermissionStatus()
                                    },
                                    onOpenNotificationSettings = {
                                        runCatching { startActivity(controller.buildAppNotificationSettingsIntent()) }
                                    },
                                    onOpenBatterySettings = {
                                        runCatching { startActivity(controller.buildBatterySettingsIntent()) }
                                    },
                                    onRefreshPermissions = { controller.refreshVoicePermissionStatus() },
                                    onDeleteLearnedPronunciation = { controller.deleteLearnedPronunciation(it) },
                                    onClearLearnedPronunciations = { controller.clearLearnedPronunciations() },
                                    onOpenVoiceCalibration = { controller.openVoiceCalibration() },
                                    onOpenGuidedCalibration = {
                                        controller.openVoiceCalibration(com.chessvoice.app.ui.VoiceCalibrationMode.PIECES_AND_LETTERS)
                                    },
                                    onResetGuidedCalibration = { controller.resetGuidedCalibrationProfile() },
                                    calibrationProfile = calibrationProfile,
                                    onOpenVoiceLab = { controller.openVoiceLab() },
                                    voiceFailureCount = voiceFailureCount,
                                    voiceFailureSummary = voiceFailureSummary,
                                    onExportFailureReport = {
                                        startActivity(
                                            Intent.createChooser(
                                                controller.buildShareVoiceFailureReportIntent(onlyLastSession = false),
                                                "Exportar historial de fallos (.txt)"
                                            )
                                        )
                                    },
                                    onExportLastSessionReport = {
                                        startActivity(
                                            Intent.createChooser(
                                                controller.buildShareVoiceFailureReportIntent(onlyLastSession = true),
                                                "Exportar última partida (.txt)"
                                            )
                                        )
                                    },
                                    onClearFailureReport = { controller.clearVoiceFailureReport() },
                                    onCheckUpdates = { controller.checkUpdatesManually() },
                                    onDownloadUpdate = { controller.downloadAndInstallUpdate() },
                                    onOpenUnknownSourcesSettings = {
                                        startActivity(controller.buildUnknownSourcesIntent())
                                    },
                                    onNavigateTab = { controller.navigateTo(it) },
                                    nnuePackState = nnuePackState,
                                    onDownloadNnue = { nnuePackManager.startDownloadAsync() },
                                    onCancelNnue = { nnuePackManager.cancelDownload() },
                                    onDeleteNnue = { nnuePackManager.deletePack() }
                                )
                            }

                            AppScreen.VOICE_CALIBRATION -> {
                                val calibrationState by controller.calibrationState.collectAsState()
                                val voiceState by controller.voiceState.collectAsState()
                                val recurringConfusions by controller.recurringConfusions.collectAsState()
                                VoiceCalibrationScreen(
                                    calibrationState = calibrationState,
                                    voiceState = voiceState,
                                    audioDiagnosticsFlow = controller.audioDiagnostics,
                                    recurringConfusions = recurringConfusions,
                                    onBack = { controller.closeVoiceCalibration() },
                                    onSelectMode = { controller.selectCalibrationMode(it) },
                                    onPracticeErrors = { controller.practiceCalibrationErrors() },
                                    onStartCapture = {
                                        if (controller.voiceBridge.hasRecordAudioPermission()) {
                                            controller.startCalibrationSampleCapture()
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    onStopCapture = { controller.stopCalibrationSampleCapture() },
                                    onSaveCorrection = { controller.saveCalibrationCorrectionAndAdvance() },
                                    onSkip = { controller.skipCalibrationSample() },
                                    onReset = { controller.resetVoiceCalibration() }
                                )
                            }

                            AppScreen.VOICE_LAB -> {
                                if (BuildConfig.DEBUG) {
                                    val labState by controller.voiceLabState.collectAsState()
                                    val traces by controller.pipelineTraces.collectAsState()
                                    val permissionStatus by controller.permissionStatus.collectAsState()
                                    val voiceFailureCount by controller.voiceFailureCount.collectAsState()
                                    val voiceFailureSummary by controller.voiceFailureSessionSummary.collectAsState()
                                    val calibrationProfile by controller.calibrationProfile.collectAsState()
                                    VoiceLabScreen(
                                        labState = labState,
                                        traces = traces,
                                        permissionStatus = permissionStatus,
                                        onBack = { controller.closeVoiceLab() },
                                        onTestMicStart = {
                                            if (controller.voiceBridge.hasRecordAudioPermission()) {
                                                controller.testLabCommandWithMic()
                                            } else {
                                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        onTestMicStop = { controller.stopLabMicTest() },
                                        onTestPhraseText = { controller.testLabPhraseText(it) },
                                        onRunBenchmark = { controller.runGoldenAudioBenchmark(it) },
                                        onExportDiagnostics = {
                                            startActivity(
                                                Intent.createChooser(
                                                    controller.buildShareVoiceDiagnosticsIntent(),
                                                    "Exportar diagnóstico de voz"
                                                )
                                            )
                                        },
                                        onClearTraces = { controller.clearVoiceTraces() },
                                        voiceFailureCount = voiceFailureCount,
                                        voiceFailureSummary = voiceFailureSummary,
                                        calibrationProfile = calibrationProfile,
                                        onExportFailureReport = {
                                            startActivity(
                                                Intent.createChooser(
                                                    controller.buildShareVoiceFailureReportIntent(onlyLastSession = false),
                                                    "Exportar historial de fallos (.txt)"
                                                )
                                            )
                                        },
                                        onExportLastSessionReport = {
                                            startActivity(
                                                Intent.createChooser(
                                                    controller.buildShareVoiceFailureReportIntent(onlyLastSession = true),
                                                    "Exportar última partida (.txt)"
                                                )
                                            )
                                        },
                                        onClearFailureReport = { controller.clearVoiceFailureReport() },
                                        onOpenGuidedCalibration = {
                                            controller.openVoiceCalibration(com.chessvoice.app.ui.VoiceCalibrationMode.PIECES_AND_LETTERS)
                                        },
                                        onResetGuidedCalibration = { controller.resetGuidedCalibrationProfile() }
                                    )
                                } else {
                                    LaunchedEffect(Unit) { controller.navigateTo(AppScreen.SETTINGS) }
                                }
                            }
                        }
                        }
                        }
                    }
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReturnFromNotificationIntent(intent)
        handleLichessOAuthIntent(intent)
    }

    private fun handleLichessOAuthIntent(intent: Intent?) {
        val rawUri = intent?.data?.toString() ?: return
        if (!com.chessvoice.app.core.auth.LichessOAuthPkce.isLichessRedirectUri(rawUri)) return
        com.chessvoice.app.core.auth.LichessOAuthUiState.handleRedirectUri(
            context = this,
            rawUri = rawUri,
            onVerified = { verifiedUser ->
                if (::controller.isInitialized) {
                    val p = controller.playerProfile.value
                    controller.savePlayerProfile(
                        email = p.email,
                        fullName = p.fullName,
                        age = p.effectiveAge(),
                        academy = p.academy,
                        countryCode = p.countryCode,
                        city = p.city,
                        paternalSurname = p.paternalSurname,
                        maternalSurname = p.maternalSurname,
                        fideId = p.fideId,
                        fideTitle = p.fideTitle,
                        fideRating = p.fideRating,
                        birthYear = p.birthYear,
                        fideRapidRating = p.fideRapidRating,
                        fideBlitzRating = p.fideBlitzRating,
                        ratingMonth = p.ratingMonth,
                        lichessUsername = verifiedUser,
                        chessComUsername = p.chessComUsername
                    )
                }
            }
        )
    }

    private fun handleReturnFromNotificationIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(VoiceMatchForegroundService.EXTRA_RETURN_TO_ACTIVE_MATCH, false) == true &&
            ::controller.isInitialized &&
            controller.gameState.value.hasActiveGame
        ) {
            controller.resumeActiveGame()
        }
    }

    override fun onResume() {
        super.onResume()
        controller.onResumeApp()
    }

    override fun onPause() {
        super.onPause()
        controller.onPauseApp()
    }

    override fun onStop() {
        super.onStop()
        controller.onStopApp()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::controller.isInitialized) {
            controller.onTrimMemory(level)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // El controlador vive a nivel de Application para soportar continuidad con pantalla apagada
        // y reapertura sin pérdida de partida. Si el servicio no está activo, onStopApp() ya liberó recursos.
        if (isFinishing && ::controller.isInitialized && !controller.isBackgroundContinuityRunning()) {
            controller.onStopApp()
        }
    }
}
