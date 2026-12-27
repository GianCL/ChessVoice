package com.chessvoice.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.engine.EngineRuntimeDiagnostics
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.GameUiState
import com.chessvoice.app.ui.TacticsUiState
import com.chessvoice.app.ui.components.AppBackgroundLayer
import com.chessvoice.app.ui.components.AppThemeQuickDialog
import com.chessvoice.app.ui.components.ChessVoiceBottomNavBar
import com.chessvoice.app.ui.components.ChessVoiceLogoMark
import com.chessvoice.app.ui.components.ClassicalMusicPickerDialog
import com.chessvoice.app.ui.components.DinosaurAvatar
import com.chessvoice.app.ui.components.LichessInsetDivider
import com.chessvoice.app.ui.components.LichessListRow
import com.chessvoice.app.ui.components.LichessListSection
import com.chessvoice.app.ui.components.LichessSectionHeader
import com.chessvoice.app.ui.components.LichessStatTile
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.components.ProfileAvatarImage
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.AppThemeMode
import com.chessvoice.core.data.ClassicalMusicCatalog
import com.chessvoice.core.data.CloudSyncStatus
import com.chessvoice.core.data.DinoTacticsSessionState
import com.chessvoice.core.data.MusicPlaybackOrder
import com.chessvoice.core.data.PlayerProfileState
import com.chessvoice.core.data.SavedGameRecord
import com.chessvoice.core.data.UserTrainingStats
import com.chessvoice.core.engine.DifficultyLevels30

/**
 * Pantalla de Inicio estilo **Modelo 3** (AUT-CHESSVOICE-37):
 * - Adaptable a los 8 temas web + radiante en tema **Claro**.
 * - Cabecera limpia con logo, subtítulo amigable y accesos rápidos **🎵** (playlist 5 Mozart + 5 Beethoven) y **🎨** (temas).
 * - Tarjeta de saludo compacta con foto real de Google, píldora verde de nube y enlace `Perfil ›`.
 * - Banner motivador con dinosaurio real (`¡Listo para jugar!`) y botón llamativo `▶ Jugar`.
 * - Fila de 5 mosaicos de estadísticas (`Partidas`, `Elo est.`, `Tácticas`, `Racha`, `Voz`).
 * - Lista clara de `Entrenamiento` con iconos `42 dp` translúcidos/pastel y `Historial y análisis`.
 */
@Composable
fun MainMenuScreen(
    gameState: GameUiState,
    tacticsState: TacticsUiState,
    voiceState: VoiceBridgeState,
    engineDiagnostics: EngineRuntimeDiagnostics,
    stats: UserTrainingStats,
    savedGames: List<SavedGameRecord>,
    themeMode: AppThemeMode,
    selectedAppThemeId: String = "",
    selectedBackgroundId: String = "chessboard",
    backgroundMusicEnabled: Boolean = false,
    backgroundMusicTrackId: String = ClassicalMusicCatalog.DEFAULT_TRACK_ID,
    backgroundMusicOrder: MusicPlaybackOrder = MusicPlaybackOrder.PLAYLIST_LOOP,
    musicSourceMode: com.chessvoice.core.data.MusicSourceMode = com.chessvoice.core.data.MusicSourceMode.APP_CATALOG,
    customMusicFolderUri: String? = null,
    customMusicFolderLabel: String = "",
    academyCompletedLessons: Int = 0,
    academyTotalLessons: Int = 21,
    dinoSession: DinoTacticsSessionState? = null,
    dinoBestCompleted: Int = 0,
    dinoBestTotal: Int = 50,
    dinoBestLives: Int = 3,
    showOtbCameraLab: Boolean = false,
    usageCounts: Map<String, Int> = emptyMap(),
    usageLastSeenMs: Map<String, Long> = emptyMap(),
    playerProfile: PlayerProfileState = PlayerProfileState(),
    cloudSyncStatus: CloudSyncStatus = CloudSyncStatus(),
    smartUpdateState: com.chessvoice.app.core.updater.SmartUpdateState = com.chessvoice.app.core.updater.SmartUpdateState(),
    onInstallReadyUpdate: () -> Unit = {},
    onOpenAccountSettings: () -> Unit = {},
    onOpenGoogleSignIn: () -> Unit = {},
    onSelectAppTheme: (String) -> Unit = {},
    onSelectBackground: (String) -> Unit = {},
    onSyncBoardTheme: (String) -> Unit = {},
    onToggleMusicEnabled: (Boolean) -> Unit = {},
    onSelectMusicTrack: (String) -> Unit = {},
    onSelectMusicOrder: (MusicPlaybackOrder) -> Unit = {},
    onSelectCustomMusicFolder: (String, String) -> Unit = { _, _ -> },
    onClearCustomMusicFolder: () -> Unit = {},
    onToggleMusic: () -> Unit = {},
    onToggleTheme: () -> Unit,
    onResumeActiveGame: () -> Unit,
    onOpenPlaySetup: () -> Unit,
    onOpenDinoTactics: () -> Unit = {},
    onOpenClock: () -> Unit = {},
    onOpenTwoPlayerMatch: () -> Unit = {},
    onOpenTwoPlayerOnline: () -> Unit = onOpenTwoPlayerMatch,
    onOpenTwoPlayerOffline: () -> Unit = onOpenTwoPlayerMatch,
    onLaunchAcceptedChallenge: ((com.chessvoice.core.data.LiveChallengePayload) -> Unit)? = null,
    onOpenOtbCameraLab: () -> Unit = {},
    onOpenAcademy: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenPhysicalBoardSetup: () -> Unit,
    onOpenBlindfoldSetup: () -> Unit,
    onOpenTactics: () -> Unit,
    onOpenCoordinates: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenHistory: () -> Unit,
    onNavigateTab: (AppScreen) -> Unit
) {
    var showAppThemeDialog by remember { mutableStateOf(false) }
    var showMusicPickerDialog by remember { mutableStateOf(false) }
    var showTwoPlayerEntryDialog by remember { mutableStateOf(false) }
    var showAcademyPresenceDialog by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var spectatorTarget by remember { mutableStateOf<com.chessvoice.core.data.CombinedPresenceEntry?>(null) }
    var challengeTarget by remember { mutableStateOf<com.chessvoice.core.data.CombinedPresenceEntry?>(null) }
    var incomingChallenge by remember { mutableStateOf<com.chessvoice.core.data.LiveChallengePayload?>(null) }
    var incomingChallenges by remember { mutableStateOf<List<com.chessvoice.core.data.LiveChallengePayload>>(emptyList()) }
    var consumedChallengeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingOutgoingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingOutgoingTargetNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var pendingOutgoingTargetIds by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var challengedPlayerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var outgoingChallengeState by remember { mutableStateOf(com.chessvoice.core.data.OutgoingChallengeUiState()) }
    val cancelOutgoingChallenge: () -> Unit = {
        val cancelId = outgoingChallengeState.challengeId
        if (cancelId.isNotBlank()) {
            pendingOutgoingTargetIds[cancelId]?.let { tid ->
                challengedPlayerIds = com.chessvoice.core.data.LiveSpectatorPolicy.rollbackPlayerChallenged(challengedPlayerIds, tid)
            }
            pendingOutgoingIds = pendingOutgoingIds - cancelId
            pendingOutgoingTargetNames = pendingOutgoingTargetNames - cancelId
            pendingOutgoingTargetIds = pendingOutgoingTargetIds - cancelId
        } else {
            pendingOutgoingIds = emptySet()
            pendingOutgoingTargetNames = emptyMap()
            pendingOutgoingTargetIds = emptyMap()
            challengedPlayerIds = emptySet()
        }
        outgoingChallengeState = com.chessvoice.core.data.LiveSpectatorPolicy.cancelOutgoingChallengeUi()
    }
    val launchChallengeIfNew: (com.chessvoice.core.data.LiveChallengePayload) -> Unit = { ch ->
        if (com.chessvoice.core.data.LiveSpectatorPolicy.shouldAutoLaunchAccepted(ch, consumedChallengeIds)) {
            val isSender = ch.challengeId in pendingOutgoingIds ||
                (playerProfile.playerId.isNotBlank() && playerProfile.playerId == ch.fromPlayerId)
            val trackedTargetName = pendingOutgoingTargetNames[ch.challengeId].orEmpty()
            val enriched = if (isSender && ch.toName.isBlank() && trackedTargetName.isNotBlank()) {
                ch.copy(toName = trackedTargetName)
            } else {
                ch
            }
            pendingOutgoingTargetIds[ch.challengeId]?.let { tid ->
                challengedPlayerIds = com.chessvoice.core.data.LiveSpectatorPolicy.rollbackPlayerChallenged(challengedPlayerIds, tid)
            }
            consumedChallengeIds = consumedChallengeIds + ch.challengeId
            pendingOutgoingIds = pendingOutgoingIds - ch.challengeId
            pendingOutgoingTargetNames = pendingOutgoingTargetNames - ch.challengeId
            pendingOutgoingTargetIds = pendingOutgoingTargetIds - ch.challengeId
            outgoingChallengeState = com.chessvoice.core.data.LiveSpectatorPolicy.cancelOutgoingChallengeUi()
            incomingChallenges = incomingChallenges.filterNot { it.challengeId == ch.challengeId }
            if (incomingChallenge?.challengeId == ch.challengeId) incomingChallenge = null
            showNotificationsSheet = false
            showAcademyPresenceDialog = false
            if (onLaunchAcceptedChallenge != null) {
                onLaunchAcceptedChallenge(enriched)
            } else {
                when (enriched.gameMode) {
                    com.chessvoice.core.data.ChallengeGameMode.DINO_TACTICS_DUEL -> onOpenDinoTactics()
                    com.chessvoice.core.data.ChallengeGameMode.TWO_PLAYER_BLINDFOLD -> onOpenBlindfoldSetup()
                    else -> onOpenTwoPlayerOnline()
                }
            }
        }
    }
    var presenceFilter by remember { mutableStateOf(com.chessvoice.core.data.PresenceListFilter.ALL) }
    var remotePresenceUsers by remember { mutableStateOf<List<com.chessvoice.core.data.PresenceUser>>(emptyList()) }
    var presenceLoaded by remember { mutableStateOf(false) }
    var presenceOffline by remember { mutableStateOf(false) }
    var presenceRefreshing by remember { mutableStateOf(false) }
    var presenceNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var presenceWindowMs by remember { mutableLongStateOf(com.chessvoice.core.data.LivePresencePolicy.ONLINE_WINDOW_MS) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val presenceScope = rememberCoroutineScope()
    val localPresenceIdentity = remember(
        playerProfile.playerId,
        playerProfile.displayName,
        playerProfile.fullName,
        playerProfile.countryCode,
        playerProfile.offlineOnly
    ) {
        com.chessvoice.app.core.tactics.LivePresenceClient.resolveIdentity(playerProfile)
    }
    val refreshPresenceOnce: suspend () -> Unit = {
        presenceRefreshing = true
        val snapshot = com.chessvoice.app.core.tactics.LivePresenceClient.shared.fetchPresenceSnapshot(
            localPresenceIdentity?.playerId.orEmpty()
        )
        if (snapshot != null) {
            remotePresenceUsers = snapshot.users
            presenceNowMs = snapshot.serverNowMs
            presenceWindowMs = snapshot.onlineWindowMs
            presenceOffline = false
        } else {
            presenceNowMs = System.currentTimeMillis()
            presenceOffline = true
        }
        localPresenceIdentity?.let { id ->
            val inbox = com.chessvoice.app.core.tactics.LiveMatchBroadcastClient.shared.fetchChallengeInbox(id.playerId)
            if (inbox != null) {
                val acceptedReady = inbox.firstOrNull {
                    com.chessvoice.core.data.LiveSpectatorPolicy.shouldAutoLaunchAccepted(it, consumedChallengeIds)
                }
                if (acceptedReady != null) {
                    launchChallengeIfNew(acceptedReady)
                }
                val pending = inbox.filter {
                    it.status == com.chessvoice.core.data.LiveChallengeStatus.PENDING &&
                        it.challengeId !in consumedChallengeIds
                }
                incomingChallenges = pending
                if (pending.isNotEmpty() && incomingChallenge == null && !showNotificationsSheet) {
                    incomingChallenge = pending.first()
                } else if (pending.isEmpty()) {
                    incomingChallenge = null
                }
            }
        }
        presenceLoaded = true
        presenceRefreshing = false
    }
    LaunchedEffect(lifecycleOwner, localPresenceIdentity) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                refreshPresenceOnce()
                delay(com.chessvoice.core.data.LivePresencePolicy.HOME_POLL_INTERVAL_MS)
            }
        }
    }
    // AUT-86: sondeo rápido (~2.5 s) en RESUMED mientras el emisor tiene un desafío enviado en espera
    LaunchedEffect(lifecycleOwner, localPresenceIdentity, pendingOutgoingIds) {
        val id = localPresenceIdentity ?: return@LaunchedEffect
        if (pendingOutgoingIds.isEmpty()) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (pendingOutgoingIds.isNotEmpty()) {
                val outgoing = com.chessvoice.app.core.tactics.LiveMatchBroadcastClient.shared
                    .fetchOutgoingChallenges(id.playerId)
                if (outgoing != null) {
                    val accepted = com.chessvoice.core.data.LiveSpectatorPolicy.findFirstAcceptedOutgoing(
                        outgoing = outgoing,
                        trackedIds = pendingOutgoingIds,
                        consumedChallengeIds = consumedChallengeIds
                    )
                    if (accepted != null) {
                        launchChallengeIfNew(accepted)
                        break
                    }
                    val rejected = com.chessvoice.core.data.LiveSpectatorPolicy.findRejectedOutgoing(
                        outgoing = outgoing,
                        trackedIds = pendingOutgoingIds
                    )
                    if (rejected != null) {
                        val rivalName = pendingOutgoingTargetNames[rejected.challengeId]
                            ?: outgoingChallengeState.targetName
                        pendingOutgoingTargetIds[rejected.challengeId]?.let { tid ->
                            challengedPlayerIds = com.chessvoice.core.data.LiveSpectatorPolicy
                                .rollbackPlayerChallenged(challengedPlayerIds, tid)
                        }
                        pendingOutgoingIds = pendingOutgoingIds - rejected.challengeId
                        pendingOutgoingTargetNames = pendingOutgoingTargetNames - rejected.challengeId
                        pendingOutgoingTargetIds = pendingOutgoingTargetIds - rejected.challengeId
                        outgoingChallengeState = com.chessvoice.core.data.LiveSpectatorPolicy
                            .resolveOutgoingChallengeUiFromStatus(
                                current = outgoingChallengeState.copy(targetName = rivalName.ifBlank { "Rival" }),
                                status = rejected.status
                            )
                    }
                }
                delay(com.chessvoice.core.data.LiveSpectatorPolicy.OUTGOING_POLL_INTERVAL_MS)
            }
        }
    }
    val allPresenceEntries = remember(remotePresenceUsers, presenceNowMs, presenceWindowMs, localPresenceIdentity) {
        com.chessvoice.core.data.LivePresencePolicy.mergeLanAndRemote(
            lanPeers = emptyList(),
            remoteUsers = remotePresenceUsers,
            nowMs = presenceNowMs,
            filter = com.chessvoice.core.data.PresenceListFilter.ALL,
            excludePlayerId = localPresenceIdentity?.playerId.orEmpty(),
            windowMs = presenceWindowMs
        )
    }
    val filteredPresenceEntries = remember(allPresenceEntries, presenceFilter) {
        if (presenceFilter == com.chessvoice.core.data.PresenceListFilter.ONLINE) {
            allPresenceEntries.filter { it.status == com.chessvoice.core.data.UserPresenceStatus.ONLINE }
        } else {
            allPresenceEntries
        }
    }
    val presenceSummary = remember(allPresenceEntries, presenceNowMs, presenceLoaded) {
        if (!presenceLoaded) null else com.chessvoice.core.data.LivePresencePolicy.computeSummary(allPresenceEntries, presenceNowMs)
    }
    val bubblePlayer = com.chessvoice.app.ui.components.LocalMenuBubblePlayer.current
    val tapBubble: (() -> Unit) -> (() -> Unit) = { action ->
        {
            bubblePlayer?.playBubble()
            action()
        }
    }

    if (showAcademyPresenceDialog) {
        com.chessvoice.app.ui.components.AcademyLivePresenceDialog(
            entries = filteredPresenceEntries,
            nowMs = presenceNowMs,
            filter = presenceFilter,
            isRefreshing = presenceRefreshing,
            isOffline = presenceOffline,
            onSelectFilter = { presenceFilter = it },
            onRefresh = {
                bubblePlayer?.playBubble()
                presenceScope.launch { refreshPresenceOnce() }
            },
            onChallengeLanPeer = {
                bubblePlayer?.playBubble()
                showAcademyPresenceDialog = false
                onOpenTwoPlayerOnline()
            },
            onChallengeRemote = { entry ->
                challengeTarget = entry
            },
            onWatchLive = { entry ->
                spectatorTarget = entry
            },
            outgoingChallengeState = outgoingChallengeState,
            challengedPlayerIds = challengedPlayerIds,
            onCancelOutgoing = cancelOutgoingChallenge,
            onDismissOutgoing = {
                outgoingChallengeState = com.chessvoice.core.data.LiveSpectatorPolicy.cancelOutgoingChallengeUi()
            },
            onDismiss = { showAcademyPresenceDialog = false }
        )
    }

    spectatorTarget?.let { target ->
        val matchId = target.activeMatchId
        if (matchId != null) {
            com.chessvoice.app.ui.components.LiveSpectatorDialog(
                matchId = matchId,
                fallbackTitle = target.displayName,
                boardPalette = com.chessvoice.app.ui.theme.LocalBoardPalette.current,
                pieceSet = com.chessvoice.core.data.PieceSetId.CBURNETT,
                onDismiss = { spectatorTarget = null }
            )
        }
    }

    challengeTarget?.let { target ->
        com.chessvoice.app.ui.components.ChallengeGamePickerDialog(
            targetPlayerName = target.displayName,
            onSendChallenge = { mode, timeControl, side, taskId ->
                val toId = target.id.removePrefix("rem:").removePrefix("lan:")
                val me = localPresenceIdentity
                if (me != null) {
                    val ch = com.chessvoice.core.data.LiveSpectatorPolicy.createOutgoingChallenge(
                        fromPlayerId = me.playerId,
                        fromName = me.displayName,
                        toPlayerId = toId,
                        gameMode = mode,
                        timeControl = timeControl,
                        suggestedSide = side,
                        taskId = taskId,
                        toName = target.displayName
                    )
                    if (ch != null) {
                        val rivalShort = com.chessvoice.core.data.LivePresencePolicy
                            .formatPlayerShortName(target.displayName)
                            .ifBlank { target.displayName }
                        // Optimista instantáneo en el mismo frame (antes del HTTP, AUT-93)
                        challengedPlayerIds = com.chessvoice.core.data.LiveSpectatorPolicy
                            .markPlayerChallengedOptimistic(challengedPlayerIds, toId)
                        pendingOutgoingIds = pendingOutgoingIds + ch.challengeId
                        pendingOutgoingTargetNames = pendingOutgoingTargetNames + (ch.challengeId to rivalShort)
                        pendingOutgoingTargetIds = pendingOutgoingTargetIds + (ch.challengeId to toId)
                        outgoingChallengeState = com.chessvoice.core.data.LiveSpectatorPolicy
                            .startOutgoingChallengeUi(ch.challengeId, rivalShort)
                        presenceScope.launch {
                            val sent = runCatching {
                                com.chessvoice.app.core.tactics.LiveMatchBroadcastClient.shared.sendChallenge(ch)
                            }.getOrDefault(false)
                            if (!sent && ch.challengeId in pendingOutgoingIds) {
                                challengedPlayerIds = com.chessvoice.core.data.LiveSpectatorPolicy
                                    .rollbackPlayerChallenged(challengedPlayerIds, toId)
                                pendingOutgoingIds = pendingOutgoingIds - ch.challengeId
                                pendingOutgoingTargetNames = pendingOutgoingTargetNames - ch.challengeId
                                pendingOutgoingTargetIds = pendingOutgoingTargetIds - ch.challengeId
                                outgoingChallengeState = com.chessvoice.core.data.LiveSpectatorPolicy
                                    .resolveOutgoingChallengeSendError(rivalShort)
                            }
                        }
                    } else {
                        outgoingChallengeState = com.chessvoice.core.data.LiveSpectatorPolicy
                            .resolveOutgoingChallengeSendError(target.displayName)
                    }
                }
                challengeTarget = null
            },
            onDismiss = { challengeTarget = null }
        )
    }

    if (showNotificationsSheet) {
        val readyVer = if (smartUpdateState.isReadyToInstall) {
            smartUpdateState.releaseInfo?.versionName
                ?: smartUpdateState.policy?.latestVersionName
                ?: "nueva"
        } else {
            null
        }
        com.chessvoice.app.ui.components.NotificationsBellSheet(
            incomingChallenges = incomingChallenges,
            readyUpdateVersionName = readyVer,
            onRespondChallenge = { ch, status ->
                val me = localPresenceIdentity
                incomingChallenges = incomingChallenges.filterNot { it.challengeId == ch.challengeId }
                if (incomingChallenge?.challengeId == ch.challengeId) incomingChallenge = null
                if (status == com.chessvoice.core.data.LiveChallengeStatus.ACCEPTED) {
                    val optimistic = com.chessvoice.core.data.LiveSpectatorPolicy.applyChallengeResponse(ch, status)
                    if (me != null) {
                        presenceScope.launch {
                            val serverUpdated = com.chessvoice.app.core.tactics.LiveMatchBroadcastClient.shared.respondToChallenge(
                                challengeId = ch.challengeId,
                                playerId = me.playerId,
                                status = status
                            )
                            launchChallengeIfNew(serverUpdated ?: optimistic)
                        }
                    } else {
                        launchChallengeIfNew(optimistic)
                    }
                } else if (me != null) {
                    presenceScope.launch {
                        com.chessvoice.app.core.tactics.LiveMatchBroadcastClient.shared.respondToChallenge(
                            challengeId = ch.challengeId,
                            playerId = me.playerId,
                            status = status
                        )
                    }
                }
            },
            onInstallReadyUpdate = {
                showNotificationsSheet = false
                onInstallReadyUpdate()
            },
            onOpenPlayersList = {
                showNotificationsSheet = false
                showAcademyPresenceDialog = true
                presenceScope.launch { refreshPresenceOnce() }
            },
            onDismiss = { showNotificationsSheet = false }
        )
    }

    incomingChallenge?.let { ch ->
        com.chessvoice.app.ui.components.IncomingChallengeBannerDialog(
            challenge = ch,
            onRespond = { status ->
                val me = localPresenceIdentity
                incomingChallenge = null
                incomingChallenges = incomingChallenges.filterNot { it.challengeId == ch.challengeId }
                if (status == com.chessvoice.core.data.LiveChallengeStatus.ACCEPTED) {
                    val optimistic = com.chessvoice.core.data.LiveSpectatorPolicy.applyChallengeResponse(ch, status)
                    if (me != null) {
                        presenceScope.launch {
                            val serverUpdated = com.chessvoice.app.core.tactics.LiveMatchBroadcastClient.shared.respondToChallenge(
                                challengeId = ch.challengeId,
                                playerId = me.playerId,
                                status = status
                            )
                            launchChallengeIfNew(serverUpdated ?: optimistic)
                        }
                    } else {
                        launchChallengeIfNew(optimistic)
                    }
                } else if (me != null) {
                    presenceScope.launch {
                        com.chessvoice.app.core.tactics.LiveMatchBroadcastClient.shared.respondToChallenge(
                            challengeId = ch.challengeId,
                            playerId = me.playerId,
                            status = status
                        )
                    }
                }
            },
            onDismiss = { incomingChallenge = null }
        )
    }

    if (showTwoPlayerEntryDialog) {
        TwoPlayerEntrySplitDialog(
            onSelectOnline = {
                showTwoPlayerEntryDialog = false
                onOpenTwoPlayerOnline()
            },
            onSelectOffline = {
                showTwoPlayerEntryDialog = false
                onOpenTwoPlayerOffline()
            },
            onDismiss = { showTwoPlayerEntryDialog = false }
        )
    }

    if (showAppThemeDialog) {
        AppThemeQuickDialog(
            selectedThemeId = selectedAppThemeId.ifBlank { if (themeMode == AppThemeMode.LIGHT) "claro" else "clasico" },
            onSelectTheme = onSelectAppTheme,
            onSyncBoardTheme = onSyncBoardTheme,
            selectedBackgroundId = selectedBackgroundId,
            onSelectBackground = onSelectBackground,
            onDismiss = { showAppThemeDialog = false }
        )
    }

    if (showMusicPickerDialog) {
        ClassicalMusicPickerDialog(
            enabled = backgroundMusicEnabled,
            selectedTrackId = backgroundMusicTrackId,
            playbackOrder = backgroundMusicOrder,
            musicSourceMode = musicSourceMode,
            customMusicFolderUri = customMusicFolderUri,
            customMusicFolderLabel = customMusicFolderLabel,
            onToggleEnabled = onToggleMusicEnabled,
            onSelectTrack = onSelectMusicTrack,
            onSelectOrder = onSelectMusicOrder,
            onSelectCustomFolder = onSelectCustomMusicFolder,
            onClearCustomFolder = onClearCustomMusicFolder,
            onDismiss = { showMusicPickerDialog = false }
        )
    }

    val isDark = ChessVoiceColors.current.isDark
    val activeTrack = remember(backgroundMusicTrackId) { ClassicalMusicCatalog.resolve(backgroundMusicTrackId) }
    val bannerDinoTier = remember(gameState.hasActiveGame, gameState.difficultyTier) {
        if (gameState.hasActiveGame) gameState.difficultyTier else DifficultyLevels30.all.first()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 15.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Cabecera limpia y flexible (AUT-98: sin truncar «Reyes del Ajedrez» en 720p/1080p)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChessVoiceLogoMark(size = 36.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        androidx.compose.foundation.layout.BoxWithConstraints(
                            modifier = Modifier.weight(1f)
                        ) {
                            val titleSp = resolveMainMenuHeaderTitleSp(
                                availableWidthDp = maxWidth.value,
                                fontScale = density.fontScale
                            )
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Reyes del Ajedrez",
                                    fontSize = titleSp.sp,
                                    letterSpacing = (-0.3).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (backgroundMusicEnabled) {
                                        "♪ ${activeTrack.composer} · ${activeTrack.title}"
                                    } else {
                                        "Entrena y diviértete como un maestro"
                                    },
                                    fontSize = 11.5.sp,
                                    color = if (backgroundMusicEnabled) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val bellBadgeCount = incomingChallenges.size + if (smartUpdateState.isReadyToInstall) 1 else 0
                        Box(modifier = Modifier.size(36.dp)) {
                            Surface(
                                color = if (bellBadgeCount > 0) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.Surface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .size(36.dp)
                                    .border(
                                        width = 1.dp,
                                        color = if (bellBadgeCount > 0) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        bubblePlayer?.playBubble()
                                        showNotificationsSheet = true
                                        presenceScope.launch { refreshPresenceOnce() }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = "Notificaciones y desafíos",
                                        tint = if (bellBadgeCount > 0) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (bellBadgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(15.dp)
                                        .clip(CircleShape)
                                        .background(ChessVoiceColors.ErrorCoral),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (bellBadgeCount > 9) "9+" else bellBadgeCount.toString(),
                                        color = Color.White,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Surface(
                            color = if (backgroundMusicEnabled) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.Surface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .size(36.dp)
                                .border(
                                    width = 1.dp,
                                    color = if (backgroundMusicEnabled) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    bubblePlayer?.playBubble()
                                    showMusicPickerDialog = true
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (backgroundMusicEnabled) Icons.Default.MusicNote else Icons.Default.MusicOff,
                                    contentDescription = "Playlist electrónica",
                                    tint = if (backgroundMusicEnabled) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Surface(
                            color = ChessVoiceColors.Surface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .size(36.dp)
                                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                                .clickable {
                                    bubblePlayer?.playBubble()
                                    showAppThemeDialog = true
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Palette,
                                    contentDescription = "Cambiar tema de apariencia",
                                    tint = ChessVoiceColors.AccentBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 1B. Aviso discreto de actualización lista descargada en segundo plano (AUT-79)
                if (smartUpdateState.isReadyToInstall) {
                    val verName = smartUpdateState.releaseInfo?.versionName
                        ?: smartUpdateState.policy?.latestVersionName
                        ?: "nueva"
                    com.chessvoice.app.ui.components.SmartUpdateReadyBanner(
                        versionName = verName,
                        onInstallClick = onInstallReadyUpdate
                    )
                }

                // 1C. Banner claro de desafío enviado en espera / error / rechazo (AUT-86, AUT-92)
                com.chessvoice.app.ui.components.OutgoingChallengeStatusBanner(
                    state = outgoingChallengeState,
                    onCancel = cancelOutgoingChallenge,
                    onDismiss = {
                        outgoingChallengeState = com.chessvoice.core.data.LiveSpectatorPolicy.cancelOutgoingChallengeUi()
                    }
                )

                // 2. Tarjeta de saludo compacta con foto Google y píldora verde de sincronización
                val isGoogleSignedIn = playerProfile.isGoogleSessionActive(cloudSyncStatus.isSignedIn)
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(if (isDark) 0.dp else 2.dp, RoundedCornerShape(16.dp))
                        .border(1.dp, ChessVoiceColors.Divider.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                        .clickable {
                            bubblePlayer?.playBubble()
                            if (isGoogleSignedIn) onOpenAccountSettings() else onOpenGoogleSignIn()
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfileAvatarImage(
                            localAvatarPath = playerProfile.localAvatarPath,
                            initials = playerProfile.avatarInitials,
                            isGoogleSignedIn = isGoogleSignedIn,
                            size = 40.dp
                        )
                        if (isGoogleSignedIn) {
                            val cloudLabel = when {
                                cloudSyncStatus.isSyncing -> "Sincronizando…"
                                cloudSyncStatus.lastSyncSucceeded -> "Sincronizado"
                                else -> "Nube activa"
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "Hola, ${playerProfile.displayName}",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    color = ChessVoiceColors.AccentEmeraldSoft,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = "☁ $cloudLabel · ${playerProfile.category}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ChessVoiceColors.AccentEmerald,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = "Perfil ›",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ChessVoiceColors.AccentBlue
                            )
                        } else {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Modo invitado",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary
                                )
                                Text(
                                    text = "Conecta Google para guardar progreso",
                                    fontSize = 12.sp,
                                    color = ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = ChessVoiceColors.AccentBlue,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.clickable(onClick = tapBubble(onOpenGoogleSignIn))
                            ) {
                                Text(
                                    text = "Iniciar sesión",
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // 3. CTA principal «Continuar (X/N)» con vidas restantes + accesos directos (AUT-21)
                val ctaDone = dinoSession?.completedCount ?: dinoBestCompleted
                val ctaTotal = (dinoSession?.totalCount ?: dinoBestTotal).coerceAtLeast(1)
                val ctaLives = (dinoSession?.livesLeft ?: dinoBestLives).coerceIn(0, DinoTacticsSessionState.MAX_LIVES)
                val bannerBrush = Brush.horizontalGradient(
                    colors = if (isDark) {
                        listOf(
                            ChessVoiceColors.SurfaceElevated.copy(alpha = 0.94f),
                            ChessVoiceColors.AccentBlue.copy(alpha = 0.28f)
                        )
                    } else {
                        listOf(
                            Color(0xFFE3F2FD).copy(alpha = 0.95f),
                            Color(0xFFFFF8E1).copy(alpha = 0.95f)
                        )
                    }
                )
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(if (isDark) 0.dp else 3.dp, RoundedCornerShape(20.dp))
                        .background(bannerBrush, RoundedCornerShape(20.dp))
                        .border(1.dp, ChessVoiceColors.AccentBlue.copy(alpha = 0.40f), RoundedCornerShape(20.dp))
                        .clickable(onClick = tapBubble(onOpenDinoTactics))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DinosaurAvatar(
                                tier = bannerDinoTier,
                                size = 60.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "¡Listo para entrenar!",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    for (i in 1..DinoTacticsSessionState.MAX_LIVES) {
                                        Icon(
                                            imageVector = Icons.Default.Favorite,
                                            contentDescription = null,
                                            tint = if (i <= ctaLives) ChessVoiceColors.ErrorCoral else ChessVoiceColors.TextSecondary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = "Vidas $ctaLives/${DinoTacticsSessionState.MAX_LIVES}",
                                        fontSize = 12.sp,
                                        color = ChessVoiceColors.TextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Surface(
                                    color = ChessVoiceColors.AccentBlue,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.clickable(onClick = tapBubble(onOpenDinoTactics))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Continuar ($ctaDone/$ctaTotal)",
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp
                                        )
                                    }
                                }
                            }
                        }

                        // Accesos directos sin duplicados: Ejercicios · Reloj · Físico/OTB · Nube (`AUT-100`)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            HomeShortcutChip(
                                label = "Ejercicios",
                                icon = Icons.Default.Extension,
                                tint = ChessVoiceColors.AccentGold,
                                onClick = tapBubble(onOpenDinoTactics),
                                modifier = Modifier.weight(1.18f)
                            )
                            HomeShortcutChip(
                                label = "Reloj",
                                icon = Icons.Default.Timer,
                                tint = Color(0xFFF5A623),
                                onClick = tapBubble(onOpenClock),
                                modifier = Modifier.weight(0.95f)
                            )
                            HomeShortcutChip(
                                label = if (showOtbCameraLab) "OTB" else "Físico",
                                icon = Icons.Default.GraphicEq,
                                tint = ChessVoiceColors.AccentEmerald,
                                onClick = tapBubble(if (showOtbCameraLab) onOpenOtbCameraLab else onOpenPhysicalBoardSetup),
                                modifier = Modifier.weight(0.95f)
                            )
                            HomeShortcutChip(
                                label = "Nube",
                                icon = Icons.Default.CloudDone,
                                tint = ChessVoiceColors.AccentCyan,
                                onClick = tapBubble(onOpenSettings),
                                modifier = Modifier.weight(0.92f)
                            )
                        }
                    }
                }

                // 4. Fila de 5 mosaicos de estadísticas reales
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    LichessStatTile(
                        label = "Partidas",
                        value = stats.totalGames.toString(),
                        icon = Icons.Default.SportsEsports,
                        iconTint = ChessVoiceColors.AccentBlue,
                        onClick = onOpenStats,
                        modifier = Modifier.weight(1f)
                    )
                    LichessStatTile(
                        label = "Elo est.",
                        value = stats.currentEstimatedElo?.toString() ?: "—",
                        icon = Icons.Default.EmojiEvents,
                        iconTint = ChessVoiceColors.AccentGold,
                        valueColor = if (stats.currentEstimatedElo != null) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary,
                        onClick = onOpenStats,
                        modifier = Modifier.weight(1f)
                    )
                    LichessStatTile(
                        label = "Tácticas",
                        value = "${tacticsState.progress.tacticalRating}",
                        icon = Icons.Default.Extension,
                        iconTint = ChessVoiceColors.AccentEmerald,
                        onClick = onOpenTactics,
                        modifier = Modifier.weight(1f)
                    )
                    LichessStatTile(
                        label = "Racha",
                        value = "${tacticsState.progress.bestStreak}",
                        icon = Icons.Default.LocalFireDepartment,
                        iconTint = ChessVoiceColors.AccentGold,
                        onClick = onOpenTactics,
                        modifier = Modifier.weight(1f)
                    )
                    LichessStatTile(
                        label = "Voz",
                        value = stats.voiceAccuracyPercent?.let { "$it%" } ?: "—",
                        icon = Icons.Default.Mic,
                        iconTint = ChessVoiceColors.AccentCyan,
                        onClick = onOpenStats,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Tarjeta compacta de presencia en vivo estilo Academia (AUT-73)
                com.chessvoice.app.ui.components.AcademyPresenceSummaryCard(
                    summary = presenceSummary,
                    isOffline = presenceOffline,
                    onClick = {
                        bubblePlayer?.playBubble()
                        showAcademyPresenceDialog = true
                        presenceScope.launch { refreshPresenceOnce() }
                    }
                )

                // Tarjeta «Continuar partida» si existe una partida activa real
                if (gameState.hasActiveGame && !gameState.isGameOver) {
                    Surface(
                        color = ChessVoiceColors.Surface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ChessVoiceColors.AccentEmerald.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                            .clickable(onClick = tapBubble(onResumeActiveGame))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 13.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OpponentPortrait(
                                profile = gameState.personality,
                                size = 40.dp,
                                circular = true,
                                showOnlineDot = true
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val oppTier = gameState.difficultyTier
                                Text(
                                    text = "Continuar vs ${oppTier.avatarName}",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val turnLabel = if (gameState.isUserTurn) "Tu turno" else "Pensando…"
                                Text(
                                    text = "Jugada ${gameState.moveHistorySan.size / 2 + 1} · $turnLabel · ${oppTier.displayLabel}",
                                    fontSize = 12.sp,
                                    color = ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = tapBubble(onResumeActiveGame),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Seguir", color = ChessVoiceColors.OnEmerald, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // 5. Sección Entrenamiento (tarjetas ordenadas de lo más usado a lo menos usado, AUT-71)
                data class HomeTrainingItem(
                    val key: String,
                    val title: String,
                    val subtitle: String,
                    val icon: androidx.compose.ui.graphics.vector.ImageVector,
                    val tint: Color,
                    val onClick: () -> Unit
                )
                val trainingKeyOrder = remember(usageCounts, usageLastSeenMs) {
                    com.chessvoice.core.data.SmartUsageOrder.sortByUsage(
                        items = listOf(
                            AppScreen.MATCH_SETUP.name,
                            AppScreen.PHYSICAL_BOARD.name,
                            AppScreen.TWO_PLAYER_MATCH.name,
                            AppScreen.BLINDFOLD.name,
                            AppScreen.DINO_TACTICS.name,
                            AppScreen.COORDINATES.name
                        ),
                        keySelector = { it },
                        usageCounts = usageCounts,
                        lastUsedMs = usageLastSeenMs
                    )
                }
                val trainingByKey = mapOf(
                    AppScreen.MATCH_SETUP.name to HomeTrainingItem(
                        key = AppScreen.MATCH_SETUP.name,
                        title = "Jugar contra la máquina",
                        subtitle = "30 niveles y dinosaurios · Reloj opcional",
                        icon = Icons.Default.SmartToy,
                        tint = ChessVoiceColors.AccentBlue,
                        onClick = onOpenPlaySetup
                    ),
                    AppScreen.PHYSICAL_BOARD.name to HomeTrainingItem(
                        key = AppScreen.PHYSICAL_BOARD.name,
                        title = "Modo tablero físico",
                        subtitle = "Entrena manos libres con voz en español",
                        icon = Icons.Default.GraphicEq,
                        tint = ChessVoiceColors.AccentEmerald,
                        onClick = onOpenPhysicalBoardSetup
                    ),
                    AppScreen.TWO_PLAYER_MATCH.name to HomeTrainingItem(
                        key = AppScreen.TWO_PLAYER_MATCH.name,
                        title = "2 jugadores",
                        subtitle = "Online (2 celulares) o Offline (1 celular frente a frente)",
                        icon = Icons.Default.Timer,
                        tint = ChessVoiceColors.AccentBlue,
                        onClick = { showTwoPlayerEntryDialog = true }
                    ),
                    AppScreen.BLINDFOLD.name to HomeTrainingItem(
                        key = AppScreen.BLINDFOLD.name,
                        title = "Partida a ciegas",
                        subtitle = "Entrenamiento sin tablero, 100% por voz",
                        icon = Icons.Default.VisibilityOff,
                        tint = ChessVoiceColors.AccentGold,
                        onClick = onOpenBlindfoldSetup
                    ),
                    AppScreen.DINO_TACTICS.name to HomeTrainingItem(
                        key = AppScreen.DINO_TACTICS.name,
                        title = "Entrenamiento de tácticas",
                        subtitle = "Resueltos ${tacticsState.progress.solvedPuzzleIds.size}/20 · Racha ${tacticsState.progress.currentStreak}",
                        icon = Icons.Default.Extension,
                        tint = ChessVoiceColors.AccentGold,
                        onClick = onOpenDinoTactics
                    ),
                    AppScreen.COORDINATES.name to HomeTrainingItem(
                        key = AppScreen.COORDINATES.name,
                        title = "Entrenar coordenadas",
                        subtitle = "Domina las casillas por tacto o voz",
                        icon = Icons.Default.GridOn,
                        tint = ChessVoiceColors.AccentCyan,
                        onClick = onOpenCoordinates
                    )
                )
                val orderedTrainingItems = trainingKeyOrder.mapNotNull { trainingByKey[it] }
                LichessSectionHeader(title = "Entrenamiento")
                LichessListSection {
                    orderedTrainingItems.forEachIndexed { idx, item ->
                        if (idx > 0) LichessInsetDivider()
                        LichessListRow(
                            title = item.title,
                            subtitle = item.subtitle,
                            icon = item.icon,
                            iconTint = item.tint,
                            showChevron = true,
                            onClick = tapBubble(item.onClick)
                        )
                    }
                }

                // 6. Sección Historial y análisis
                LichessSectionHeader(
                    title = "Historial y análisis",
                    trailingActionLabel = if (savedGames.isNotEmpty()) "${savedGames.size} partidas ›" else "Abrir ›",
                    onTrailingClick = onOpenHistory
                )
                LichessListSection {
                    LichessListRow(
                        title = "Revisar partidas con Stockfish",
                        subtitle = if (savedGames.isEmpty()) {
                            "Tus partidas guardadas aparecerán aquí para analizar jugada a jugada"
                        } else {
                            "Última: ${savedGames.first().title} (${savedGames.first().moveCount} jugadas)"
                        },
                        icon = Icons.Default.Analytics,
                        iconTint = ChessVoiceColors.AccentBlue,
                        showChevron = true,
                        onClick = tapBubble(onOpenHistory)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        ChessVoiceBottomNavBar(
            currentScreen = AppScreen.MENU,
            onNavigate = onNavigateTab
        )
    }
}

@Composable
private fun HomeShortcutChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.Surface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(11.dp),
        modifier = modifier
            .border(1.dp, ChessVoiceColors.Divider.copy(alpha = 0.75f), RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Calcula un tamaño `sp` adaptable para **«Reyes del Ajedrez»** en la cabecera del menú (`AUT-98`),
 * evitando elipsis en `360 dp` (`720×1600`), `1080p` y escalas de accesibilidad `1.15×–1.3×`.
 */
internal fun resolveMainMenuHeaderTitleSp(
    availableWidthDp: Float,
    fontScale: Float
): Float {
    val safeScale = fontScale.coerceIn(0.85f, 1.5f)
    val baseDp = when {
        availableWidthDp >= 200f -> 20.0f
        availableWidthDp >= 175f -> 18.2f
        else -> 16.8f
    }
    return (baseDp / safeScale).coerceIn(12.0f, 20.5f)
}
