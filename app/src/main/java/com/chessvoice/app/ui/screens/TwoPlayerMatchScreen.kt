package com.chessvoice.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chessvoice.app.core.sync.HttpRelayTransportAdapter
import com.chessvoice.app.core.sync.LanPeerDiscoveryService
import com.chessvoice.app.core.sync.LanWifiTransportAdapter
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.components.AnnotationReplayBar
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.components.rememberChessClockSoundPlayer
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BroadcastOutbox
import com.chessvoice.core.data.BroadcastSendOutcome
import com.chessvoice.core.data.ClockSwitchMode
import com.chessvoice.core.data.DiscoveredLanPeer
import com.chessvoice.core.data.GameReplayState
import com.chessvoice.core.data.LichessRelayContract
import com.chessvoice.core.data.LichessRelayPublishPayload
import com.chessvoice.core.data.LocalPlayerSide
import com.chessvoice.core.data.MatchActiveLinkStatus
import com.chessvoice.core.data.MatchChallengeStatus
import com.chessvoice.core.data.MatchDeviceRole
import com.chessvoice.core.data.MatchEventJournal
import com.chessvoice.core.data.MatchPairingInfo
import com.chessvoice.core.data.MatchPeerDiscoveryCodec
import com.chessvoice.core.data.MatchRematchStatus
import com.chessvoice.core.data.MatchSyncEvent
import com.chessvoice.core.data.MatchTransportAdapter
import com.chessvoice.core.data.MatchTransportMode
import com.chessvoice.core.data.MatchTransportRouter
import com.chessvoice.core.data.PendingChallenge
import com.chessvoice.core.data.SavedGameRecord
import com.chessvoice.core.data.TableVoiceSensitivity
import com.chessvoice.core.data.TwoPlayerApplyOutcome
import com.chessvoice.core.data.TwoPlayerChallengeCoordinator
import com.chessvoice.core.data.TwoPlayerInputMode
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchResult
import com.chessvoice.core.data.TwoPlayerMatchState
import com.chessvoice.core.data.TwoPlayerMoveEntry
import com.chessvoice.core.data.TwoPlayerSquareTapOutcome
import com.chessvoice.core.data.formatTwoPhoneConnectionBadge
import com.chessvoice.core.voice.AutoTurnMicPolicy
import com.chessvoice.core.voice.AutoTurnMicTurnTracker
import com.chessvoice.core.voice.ChessMoveSpeechFormatter
import com.chessvoice.core.voice.VoiceGameCommand
import com.chessvoice.core.voice.VoiceGameControlParser
import com.chessvoice.core.voice.VoicePipelineState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Modo **Partida 2 jugadores** (`AUT-28-TWO-PLAYERS-NO-BT-BIG-BOARD-AND-2PHONE-QA`):
 * - Tablero digital interactivo a ancho completo (colapsable y girable).
 * - Selector explícito **Voz** vs **Anotar / Tablero** (sin duplicar jugadas ni eco innecesario).
 * - Botón **Nueva partida** con sincronización `RESET` al par y limpieza de cola pendiente.
 * - Enlace de 2 celulares exclusivamente por **Red local (LAN/Wi-Fi)** e **Internet / Lichess**
 *   (sin Bluetooth), con estado explícito `2/2 conectados` / `Esperando par` / `Desconectado`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TwoPlayerMatchScreen(
    sharedClock: ChessClockState,
    onSharedClockChange: (ChessClockState) -> Unit,
    voiceState: VoiceBridgeState,
    preferences: AppPreferences = AppPreferences(),
    localDisplayName: String = "Jugador",
    localAccountHash: String = "",
    onMicClick: () -> Unit,
    onAutoStartListening: () -> Unit = {},
    onStopListening: () -> Unit = {},
    onSpeakMoveEcho: (String) -> Unit = {},
    onOpenFullClock: () -> Unit,
    onSaveAndOpenAnalysis: (SavedGameRecord) -> Unit,
    onSaveToLibrary: (SavedGameRecord) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clockSoundPlayer = rememberChessClockSoundPlayer()
    val ioScope = rememberCoroutineScope()

    var matchState by remember { mutableStateOf(TwoPlayerMatchState()) }
    var showBoard by remember { mutableStateOf(true) }
    var boardFlipped by remember { mutableStateOf(false) }
    var selectedSquare by remember { mutableStateOf<Square?>(null) }
    var legalTargets by remember { mutableStateOf<Set<Square>>(emptySet()) }
    var moveInput by remember { mutableStateOf("") }
    var pendingPromotions by remember { mutableStateOf<List<Move>>(emptyList()) }
    var pendingDisambiguation by remember { mutableStateOf<List<Move>>(emptyList()) }
    var disambiguationLabel by remember { mutableStateOf("") }

    // Diálogos compactos (ajustes secundarios fuera del flujo principal para priorizar tablero)
    var showTableModal by remember { mutableStateOf(false) }
    var showHeadersDialog by remember { mutableStateOf(false) }
    var showNewGameConfirm by remember { mutableStateOf(false) }
    var showUnlinkConfirm by remember { mutableStateOf(false) }
    var showResignConfirm by remember { mutableStateOf(false) }
    var showMultiLinkDialog by remember { mutableStateOf(false) }
    var isAppPaused by remember { mutableStateOf(false) }
    val turnMicTracker = remember { AutoTurnMicTurnTracker() }
    var capturedListeningEpoch by remember { mutableLongStateOf(turnMicTracker.currentEpoch) }
    var rematchStatus by remember { mutableStateOf(MatchRematchStatus.IDLE) }
    var incomingRematchFrom by remember { mutableStateOf("") }
    var replayState by remember { mutableStateOf(GameReplayState()) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(matchState.moves.size) {
        replayState = replayState.syncToTotal(matchState.moves.size)
    }
    LaunchedEffect(replayState.isPlaying, replayState.currentPly, replayState.totalPlies) {
        if (replayState.isPlaying) {
            delay(900L)
            replayState = replayState.tickAdvance()
        }
    }

    fun stopMicAndInvalidate() {
        turnMicTracker.invalidateAndAdvance()
        onStopListening()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isAppPaused = true
                stopMicAndInvalidate()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                isAppPaused = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var draftWhite by remember { mutableStateOf(matchState.whiteName) }
    var draftBlack by remember { mutableStateOf(matchState.blackName) }
    var draftEvent by remember { mutableStateOf(matchState.eventName) }
    var editingEntry by remember { mutableStateOf<TwoPlayerMoveEntry?>(null) }
    var editMoveText by remember { mutableStateOf("") }
    var editMoveNote by remember { mutableStateOf("") }

    // Voz y eco TTS half-duplex
    var lastConsumedTranscript by remember { mutableStateOf("") }
    var lastRecognizedText by remember { mutableStateOf("") }
    var voiceEchoEnabled by remember { mutableStateOf(true) }
    var echoGuardNonce by remember { mutableLongStateOf(0L) }
    var localEchoBlocking by remember { mutableStateOf(false) }
    var bannerText by remember { mutableStateOf<String?>(null) }

    // Estado multi-enlace agrupado en un solo holder (< 256 registros Dalvik, HOTFIX-AUT32-REGRESSION)
    val challengeCoordinator = remember { TwoPlayerChallengeCoordinator() }
    val linkUi = remember { TwoPlayerLinkUiHolder(challengeCoordinator.pairingInfo) }

    val eventJournal = remember(linkUi.pairingInfo.sessionId) {
        MatchEventJournal(linkUi.pairingInfo.sessionId, linkUi.pairingInfo.round, linkUi.pairingInfo.board)
    }
    val broadcastOutbox = remember(linkUi.pairingInfo.sessionId) { BroadcastOutbox() }
    var outboxPendingCount by remember(linkUi.pairingInfo.sessionId) { mutableIntStateOf(0) }
    var linkConflictCount by remember(linkUi.pairingInfo.sessionId) { mutableIntStateOf(0) }

    val latestMatchState by rememberUpdatedState(matchState)
    val latestSharedClock by rememberUpdatedState(sharedClock)
    val latestEventJournal by rememberUpdatedState(eventJournal)
    val latestOutbox by rememberUpdatedState(broadcastOutbox)
    val latestLocalName by rememberUpdatedState(localDisplayName.ifBlank { "Jugador" })
    val latestTransportMode by rememberUpdatedState(linkUi.transportMode)
    val latestTtsSpeakingOrBlocked by rememberUpdatedState(
        voiceState.pipelineState == VoicePipelineState.SPEAKING_TTS || localEchoBlocking
    )

    fun markSyncedNow() {
        linkUi.lastSyncLabel = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
    }

    fun applyUnlinkLocal(notifyPeer: Boolean, sendFn: (String, MatchSyncEvent) -> Unit, reasonMsg: String? = null) {
        stopMicAndInvalidate()
        rematchStatus = MatchRematchStatus.IDLE
        incomingRematchFrom = ""
        val result = challengeCoordinator.unlink(localDisplayName = latestLocalName, notifyPeer = notifyPeer)
        if (notifyPeer && result.unlinkEvent != null && result.previousPeerEndpoint.isNotBlank()) {
            val ev = result.unlinkEvent!!
            val target = result.previousPeerEndpoint
            ioScope.launch(Dispatchers.IO) { sendFn(target, ev) }
        }
        linkUi.pairingInfo = result.newPairingInfo
        linkUi.challengeStatus = MatchChallengeStatus.IDLE
        linkUi.pendingChallenge = null
        linkUi.linkedPeerName = ""
        linkUi.lanPeerInput = ""
        linkUi.linkStatus = MatchActiveLinkStatus.LOCAL
        outboxPendingCount = 0
        linkConflictCount = 0
        linkUi.lastSyncLabel = ""
        matchState = latestMatchState.copy(localSide = LocalPlayerSide.BOTH)
        selectedSquare = null
        legalTargets = emptySet()
        bannerText = reasonMsg ?: "Desvinculado. Sincronización detenida."
        linkUi.multiLinkHint = "Listo para desafiar a otro jugador."
    }

    val lanAdapter = remember(context) {
        LanWifiTransportAdapter(context = context.applicationContext) { incoming ->
            ioScope.launch(Dispatchers.Main) {
                val journalNow = latestEventJournal
                val outboxNow = latestOutbox
                val myLocalEp = LanPeerDiscoveryService.localSiteIpv4().let { ip ->
                    if (ip.isBlank()) "" else "$ip:${LanWifiTransportAdapter.DEFAULT_PORT}"
                }
                when (incoming.eventType) {
                    MatchSyncEvent.EVENT_TYPE_CHALLENGE_INVITE -> {
                        val decision = challengeCoordinator.onIncomingChallenge(
                            event = incoming,
                            localDisplayName = latestLocalName,
                            localEndpoint = myLocalEp
                        )
                        val reply = decision.replyEvent
                        if (reply != null && incoming.moveUci.isNotBlank()) {
                            ioScope.launch(Dispatchers.IO) {
                                // Respuesta automática OCUPADO si ya está en partida o con otro desafío
                                LanWifiTransportAdapter.sendTcpEvent(incoming.moveUci, reply)
                            }
                            return@launch
                        }
                        linkUi.challengeStatus = challengeCoordinator.status
                        linkUi.pendingChallenge = challengeCoordinator.pendingChallenge
                        LiveMirrorSessionConfigState.incomingChallengeMode =
                            com.chessvoice.core.data.ChallengeModeProposal.decode(incoming.discrepancyReason)
                        val modeSuffix = LiveMirrorSessionConfigState.incomingChallengeMode?.let { " · ${it.labelEs}" }.orEmpty()
                        bannerText = "${decision.messageEs}$modeSuffix"
                        linkUi.multiLinkHint = "${decision.messageEs}$modeSuffix"
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_CHALLENGE_ACCEPT,
                    MatchSyncEvent.EVENT_TYPE_CHALLENGE_REJECT,
                    MatchSyncEvent.EVENT_TYPE_CHALLENGE_BUSY -> {
                        val decision = challengeCoordinator.onChallengeResponse(incoming)
                        linkUi.challengeStatus = challengeCoordinator.status
                        linkUi.pendingChallenge = challengeCoordinator.pendingChallenge
                        if (decision.status == MatchChallengeStatus.ACCEPTED && decision.acceptedSessionId != null) {
                            val sid = decision.acceptedSessionId!!
                            linkUi.pairingInfo = challengeCoordinator.pairingInfo.copy(
                                sessionId = sid,
                                shortCode = sid.substringAfterLast('_', linkUi.pairingInfo.shortCode).take(8),
                                transportMode = latestTransportMode,
                                hostHint = decision.peerEndpoint.orEmpty()
                            )
                            linkUi.lanPeerInput = decision.peerEndpoint.orEmpty()
                            linkUi.linkedPeerName = decision.peerDisplayName.orEmpty()
                            val mySide = LocalPlayerSide.entries.firstOrNull { it.name == decision.assignedLocalSideName } ?: LocalPlayerSide.WHITE
                            val agreedMode = com.chessvoice.core.data.ChallengeModeProposal.decode(incoming.discrepancyReason)
                            val baseState = latestMatchState.copy(localSide = mySide, lastFeedback = decision.messageEs, lastIsError = false)
                            if (agreedMode != null) {
                                LiveMirrorSessionConfigState.applyAgreedChallengeMode(agreedMode)
                                matchState = agreedMode.applyToState(baseState)
                                onSharedClockChange(agreedMode.timeControl.applyToClock(latestSharedClock))
                            } else {
                                matchState = baseState
                            }
                            if (mySide == LocalPlayerSide.BLACK) boardFlipped = true
                            else if (mySide == LocalPlayerSide.WHITE) boardFlipped = false
                            linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                            markSyncedNow()
                        } else if (decision.status == MatchChallengeStatus.REJECTED || decision.status == MatchChallengeStatus.BUSY) {
                            linkUi.lanPeerInput = ""
                            linkUi.linkStatus = MatchActiveLinkStatus.LOCAL
                        }
                        bannerText = decision.messageEs
                        linkUi.multiLinkHint = decision.messageEs
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_UNLINK -> {
                        if (incoming.sessionId == challengeCoordinator.pairingInfo.sessionId) {
                            applyUnlinkLocal(
                                notifyPeer = false,
                                sendFn = { _, _ -> },
                                reasonMsg = "${MatchPeerDiscoveryCodec.sanitizeName(incoming.moveSan)} se desvinculó."
                            )
                        }
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_RESIGN -> {
                        if (challengeCoordinator.isSessionRevoked(incoming.sessionId)) return@launch
                        stopMicAndInvalidate()
                        val peerSide = LocalPlayerSide.entries.firstOrNull { it.name == incoming.moveSan }
                            ?: latestMatchState.localSide.opposite()
                        matchState = TwoPlayerMatchEngine.resign(latestMatchState, peerSide)
                        onSharedClockChange(latestSharedClock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
                        linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                        markSyncedNow()
                        bannerText = matchState.lastFeedback
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_REMATCH_REQUEST -> {
                        if (challengeCoordinator.isSessionRevoked(incoming.sessionId)) return@launch
                        stopMicAndInvalidate()
                        challengeCoordinator.onIncomingRematchRequest()
                        rematchStatus = MatchRematchStatus.PENDING_INCOMING
                        incomingRematchFrom = MatchPeerDiscoveryCodec.sanitizeName(incoming.moveSan)
                        bannerText = "$incomingRematchFrom solicita revancha (colores invertidos)."
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_REMATCH_ACCEPT -> {
                        stopMicAndInvalidate()
                        challengeCoordinator.onRematchAcceptedFromPeer(incoming)
                        linkUi.pairingInfo = challengeCoordinator.pairingInfo
                        LiveMirrorSessionConfigState.modeSyncCoordinator.rotateEpochForNewMatch()
                        LiveMirrorSessionConfigState.refreshModeSyncStatus(com.chessvoice.core.data.SharedMatchModeLockStatus.SYNCED)
                        rematchStatus = MatchRematchStatus.IDLE
                        incomingRematchFrom = ""
                        val nextState = TwoPlayerMatchEngine.startRematchSwapColors(latestMatchState)
                        matchState = nextState
                        onSharedClockChange(LiveMirrorSessionConfigState.selectedTimeControl.applyToClock(latestSharedClock))
                        if (nextState.localSide == LocalPlayerSide.BLACK) boardFlipped = true
                        else if (nextState.localSide == LocalPlayerSide.WHITE) boardFlipped = false
                        selectedSquare = null
                        legalTargets = emptySet()
                        pendingPromotions = emptyList()
                        pendingDisambiguation = emptyList()
                        disambiguationLabel = ""
                        moveInput = ""
                        outboxPendingCount = 0
                        linkConflictCount = 0
                        linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                        markSyncedNow()
                        bannerText = nextState.lastFeedback
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_REMATCH_DECLINE -> {
                        challengeCoordinator.onRematchDeclinedFromPeer()
                        rematchStatus = MatchRematchStatus.DECLINED
                        bannerText = "${MatchPeerDiscoveryCodec.sanitizeName(incoming.moveSan)} rechazó la revancha."
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_MODE_SYNC -> {
                        val dec = LiveMirrorSessionConfigState.modeSyncCoordinator.onIncomingModeSync(latestMatchState, incoming)
                        LiveMirrorSessionConfigState.refreshModeSyncStatus(dec.status)
                        if (dec.accepted) {
                            stopMicAndInvalidate()
                            matchState = dec.state
                            if (dec.state.blindfoldEnabled) {
                                selectedSquare = null
                                legalTargets = emptySet()
                            }
                            bannerText = dec.state.lastFeedback
                            val ack = dec.ackEvent
                            val target = linkUi.lanPeerInput
                            if (ack != null && target.isNotBlank()) {
                                ioScope.launch(Dispatchers.IO) { LanWifiTransportAdapter.sendTcpEvent(target, ack) }
                            }
                        }
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_MODE_SYNC_ACK -> {
                        if (LiveMirrorSessionConfigState.modeSyncCoordinator.onIncomingModeAck(incoming)) {
                            LiveMirrorSessionConfigState.refreshModeSyncStatus(com.chessvoice.core.data.SharedMatchModeLockStatus.SYNCED)
                            markSyncedNow()
                        }
                        return@launch
                    }
                }
                if (challengeCoordinator.isSessionRevoked(incoming.sessionId)) {
                    return@launch
                }
                if (incoming.eventType == MatchSyncEvent.EVENT_TYPE_SIDE_ASSIGNMENT) {
                    val senderSide = LocalPlayerSide.entries.firstOrNull { it.name == incoming.moveSan } ?: LocalPlayerSide.BOTH
                    val myNewSide = senderSide.opposite()
                    matchState = latestMatchState.copy(
                        localSide = myNewSide,
                        lastFeedback = "Bando sincronizado: juegas con ${myNewSide.labelEs}.",
                        lastIsError = false
                    )
                    if (myNewSide == LocalPlayerSide.BLACK) boardFlipped = true
                    else if (myNewSide == LocalPlayerSide.WHITE) boardFlipped = false
                    selectedSquare = null
                    legalTargets = emptySet()
                    linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                    markSyncedNow()
                    bannerText = matchState.lastFeedback
                    return@launch
                }
                if (incoming.eventType == MatchSyncEvent.EVENT_TYPE_RESET) {
                    stopMicAndInvalidate()
                    journalNow.resetSession()
                    outboxNow.clearSession()
                    LiveMirrorSessionConfigState.modeSyncCoordinator.rotateEpochForNewMatch()
                    LiveMirrorSessionConfigState.refreshModeSyncStatus(com.chessvoice.core.data.SharedMatchModeLockStatus.SYNCED)
                    matchState = TwoPlayerMatchEngine.resetMatch(latestMatchState)
                    val tcFromReset = com.chessvoice.core.data.TimeControlPreset.decode(incoming.discrepancyReason)
                    if (tcFromReset != null) {
                        LiveMirrorSessionConfigState.selectTimeControl(tcFromReset, isLocked = false)
                        onSharedClockChange(tcFromReset.applyToClock(latestSharedClock))
                    } else {
                        onSharedClockChange(LiveMirrorSessionConfigState.selectedTimeControl.applyToClock(latestSharedClock))
                    }
                    selectedSquare = null
                    legalTargets = emptySet()
                    pendingPromotions = emptyList()
                    pendingDisambiguation = emptyList()
                    disambiguationLabel = ""
                    moveInput = ""
                    outboxPendingCount = 0
                    linkConflictCount = 0
                    linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                    markSyncedNow()
                    bannerText = "Partida reiniciada desde el celular par."
                    return@launch
                }
                val res = journalNow.ingest(incoming)
                linkConflictCount = journalNow.discrepancyCount()
                linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                markSyncedNow()
                if (res.duplicate) return@launch
                if (res.conflictDetected) {
                    matchState = TwoPlayerMatchEngine.toggleMoveFlag(latestMatchState, incoming.ply, res.event.discrepancyReason)
                    linkUi.multiLinkHint = res.event.discrepancyReason
                    bannerText = res.event.discrepancyReason
                    return@launch
                }
                // Aplicar jugada remota válida sin reenviar al par ni disparar eco TTS duplicado.
                if (incoming.ply == latestMatchState.moves.size + 1) {
                    val remoteOut = TwoPlayerMatchEngine.applyRemoteMoveEvent(
                        state = latestMatchState,
                        clock = latestSharedClock,
                        moveUci = incoming.moveUci,
                        moveSan = incoming.moveSan,
                        remoteWhiteClockMs = incoming.whiteClockMs,
                        remoteBlackClockMs = incoming.blackClockMs,
                        nowMs = SystemClock.elapsedRealtime()
                    )
                    if (remoteOut is TwoPlayerApplyOutcome.Applied) {
                        stopMicAndInvalidate()
                        matchState = remoteOut.state
                        onSharedClockChange(remoteOut.clock)
                        val playClock = TwoPlayerMatchEngine.shouldPlayClockClick(
                            state = remoteOut.state,
                            clock = remoteOut.clock,
                            ttsActiveOrEchoBlocked = latestTtsSpeakingOrBlocked,
                            clockSwitched = true
                        )
                        clockSoundPlayer.playClick(enabled = playClock)
                        triggerTwoPlayerHaptic(context, illegal = false, enabled = remoteOut.clock.settings.vibratorEnabled)
                        selectedSquare = null
                        legalTargets = emptySet()
                        pendingPromotions = emptyList()
                        pendingDisambiguation = emptyList()
                        disambiguationLabel = ""
                        bannerText = remoteOut.state.lastFeedback
                    }
                }
            }
        }
    }
    val discoveryService = remember {
        LanPeerDiscoveryService(tcpPort = LanWifiTransportAdapter.DEFAULT_PORT) { peers ->
            ioScope.launch(Dispatchers.Main) {
                linkUi.discoveredPeers = peers
            }
        }
    }
    LaunchedEffect(localDisplayName, localAccountHash, linkUi.linkStatus, linkUi.challengeStatus) {
        discoveryService.localDisplayName = localDisplayName.ifBlank { "Jugador" }
        discoveryService.localAccountHash = localAccountHash
        discoveryService.localBusy = linkUi.linkStatus == MatchActiveLinkStatus.WIFI_LAN || linkUi.challengeStatus == MatchChallengeStatus.PENDING
    }
    val relayAdapter = remember { HttpRelayTransportAdapter() }
    val transportRouter = remember(lanAdapter, relayAdapter) {
        val relayAsPeer = object : MatchTransportAdapter {
            override val mode: MatchTransportMode = MatchTransportMode.RELAY_ONLY
            override fun isAvailable(): Boolean =
                LichessRelayContract.canPublish(relayAdapter.role) &&
                    LichessRelayContract.isValidRelayUrl(relayAdapter.relayBaseUrl)
            override fun send(event: MatchSyncEvent): Boolean {
                val pgn = eventJournal.buildConsolidatedPgn(
                    eventName = matchState.eventName,
                    siteName = matchState.siteName,
                    whiteName = matchState.whiteName,
                    blackName = matchState.blackName,
                    resultPgn = matchState.result.pgnValue,
                    timeControlLabel = sharedClock.preset.label
                )
                return relayAdapter.publish(
                    LichessRelayPublishPayload(
                        sessionId = event.sessionId,
                        round = event.round,
                        board = event.board,
                        seq = event.seq,
                        pgn = pgn,
                        senderRole = relayAdapter.role,
                        discrepancyCount = eventJournal.discrepancyCount()
                    )
                ) is BroadcastSendOutcome.Sent
            }
        }
        MatchTransportRouter(listOf(lanAdapter, relayAsPeer))
    }

    DisposableEffect(lanAdapter, discoveryService, LiveMirrorSessionConfigState.entryMode) {
        val shouldStartNet = com.chessvoice.core.data.SameDeviceBoardOrientationPolicy.shouldStartLanStack(
            LiveMirrorSessionConfigState.entryMode
        )
        if (shouldStartNet) {
            lanAdapter.startListener()
            discoveryService.start()
        }
        onDispose {
            discoveryService.close()
            lanAdapter.close()
        }
    }

    fun sendChallengeToPeer(peer: DiscoveredLanPeer) {
        val localIp = LanPeerDiscoveryService.localSiteIpv4()
        val localEp = if (localIp.isBlank()) "" else "$localIp:${LanWifiTransportAdapter.DEFAULT_PORT}"
        val proposed = LiveMirrorSessionConfigState.currentChallengeProposal()
        val inviteEv = challengeCoordinator.startOutgoingChallenge(
            peer = peer,
            senderDisplayName = latestLocalName,
            senderEndpoint = localEp,
            challengerSide = "WHITE",
            round = linkUi.pairingInfo.round,
            board = linkUi.pairingInfo.board
        ).copy(discrepancyReason = proposed.encode())
        linkUi.pairingInfo = challengeCoordinator.pairingInfo
        linkUi.challengeStatus = challengeCoordinator.status
        linkUi.pendingChallenge = challengeCoordinator.pendingChallenge
        linkUi.linkStatus = MatchActiveLinkStatus.RECONNECTING
        linkUi.multiLinkHint = "Desafío enviado a ${peer.safeDisplayName} (${proposed.labelEs})…"
        bannerText = linkUi.multiLinkHint
        ioScope.launch(Dispatchers.IO) {
            val sent = lanAdapter.sendDirect(peer.endpoint, inviteEv)
            if (!sent) {
                withContext(Dispatchers.Main) {
                    if (challengeCoordinator.status == MatchChallengeStatus.PENDING) {
                        linkUi.challengeStatus = MatchChallengeStatus.IDLE
                        linkUi.linkStatus = MatchActiveLinkStatus.LOCAL
                        linkUi.multiLinkHint = "No se pudo contactar a ${peer.safeDisplayName} en LAN."
                        bannerText = linkUi.multiLinkHint
                    }
                }
            }
        }
    }

    fun requestUnlinkWithConfirm() {
        if (matchState.moves.isNotEmpty()) {
            showUnlinkConfirm = true
        } else {
            applyUnlinkLocal(notifyPeer = true, sendFn = { ep, ev -> lanAdapter.sendDirect(ep, ev) })
        }
    }

    // Guarda half-duplex local solo en modo Voz
    LaunchedEffect(echoGuardNonce, matchState.voiceSensitivity) {
        if (echoGuardNonce > 0L) {
            localEchoBlocking = true
            delay(matchState.voiceSensitivity.postTtsGuardMs)
            localEchoBlocking = false
        }
    }
    val isVoiceMode = matchState.inputMode == TwoPlayerInputMode.VOICE
    val isMyTurnLocal = matchState.localSide.canMoveNow(matchState.sideToMove)
    val anyModalOpen = showTableModal || showHeadersDialog || showNewGameConfirm || showUnlinkConfirm ||
        showResignConfirm || showMultiLinkDialog || editingEntry != null ||
        rematchStatus == MatchRematchStatus.PENDING_INCOMING ||
        (linkUi.pendingChallenge?.incoming == true && linkUi.pendingChallenge?.status == MatchChallengeStatus.PENDING)
    val micBlockedByTts = !isVoiceMode ||
        voiceState.pipelineState == VoicePipelineState.SPEAKING_TTS ||
        voiceState.pipelineState == VoicePipelineState.ECHO_GUARD_COOLDOWN ||
        localEchoBlocking

    // Auto-mic por turno (`AUT-31`): solo en modo Voz, turno local, partida activa, sin TTS ni modales ni onPause ni replay
    LaunchedEffect(
        isVoiceMode,
        matchState.autoMicOnTurn,
        isMyTurnLocal,
        matchState.isFinished,
        micBlockedByTts,
        anyModalOpen,
        isAppPaused,
        replayState.isReviewing,
        voiceState.pipelineState,
        pendingDisambiguation.size,
        pendingPromotions.size
    ) {
        val canStart = AutoTurnMicPolicy.shouldAutoStartListening(
            isVoiceMode = isVoiceMode,
            autoMicOnTurn = matchState.autoMicOnTurn,
            isMyTurn = isMyTurnLocal,
            isGameActive = !matchState.isFinished && !replayState.isReviewing,
            isTtsSpeakingOrEchoBlocked = micBlockedByTts,
            isModalOpen = anyModalOpen,
            isAppPaused = isAppPaused,
            isAlreadyListening = voiceState.pipelineState != VoicePipelineState.IDLE,
            hasPendingDisambiguationOrPromotion = pendingDisambiguation.isNotEmpty() || pendingPromotions.isNotEmpty()
        )
        if (canStart) {
            capturedListeningEpoch = turnMicTracker.currentEpoch
            onAutoStartListening()
        } else if (
            (voiceState.pipelineState == VoicePipelineState.LISTENING_USER || voiceState.pipelineState == VoicePipelineState.PREPARING_MIC) &&
            (!isVoiceMode || !isMyTurnLocal || matchState.isFinished || replayState.isReviewing || anyModalOpen || isAppPaused)
        ) {
            stopMicAndInvalidate()
        }
    }

    fun performResignLocalAndSync() {
        stopMicAndInvalidate()
        val resigningSide = matchState.localSide
        val resigned = TwoPlayerMatchEngine.resign(matchState, resigningSide)
        matchState = resigned
        onSharedClockChange(sharedClock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
        bannerText = resigned.lastFeedback
        if (linkUi.lanPeerInput.isNotBlank()) {
            val ev = MatchSyncEvent(
                seq = 0L,
                sessionId = linkUi.pairingInfo.sessionId,
                round = linkUi.pairingInfo.round,
                board = linkUi.pairingInfo.board,
                moveSan = resigningSide.name,
                moveUci = "",
                ply = matchState.moves.size,
                whiteClockMs = sharedClock.whiteRemainingMs,
                blackClockMs = sharedClock.blackRemainingMs,
                senderRole = linkUi.deviceRole,
                eventType = MatchSyncEvent.EVENT_TYPE_RESIGN
            )
            val target = linkUi.lanPeerInput
            ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, ev) }
        }
    }

    fun performRematchAction() {
        stopMicAndInvalidate()
        if (linkUi.linkStatus == MatchActiveLinkStatus.WIFI_LAN && linkUi.lanPeerInput.isNotBlank()) {
            val ev = challengeCoordinator.startRematchRequest(latestLocalName)
            rematchStatus = MatchRematchStatus.PENDING_OUTGOING
            bannerText = "Solicitud de revancha enviada al par…"
            val target = linkUi.lanPeerInput
            ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, ev) }
        } else {
            val nextState = TwoPlayerMatchEngine.startRematchSwapColors(matchState)
            eventJournal.resetSession()
            broadcastOutbox.clearSession()
            LiveMirrorSessionConfigState.modeSyncCoordinator.rotateEpochForNewMatch()
            LiveMirrorSessionConfigState.refreshModeSyncStatus(com.chessvoice.core.data.SharedMatchModeLockStatus.SYNCED)
            matchState = nextState
            onSharedClockChange(LiveMirrorSessionConfigState.selectedTimeControl.applyToClock(sharedClock))
            if (nextState.localSide == LocalPlayerSide.BLACK) boardFlipped = true
            else if (nextState.localSide == LocalPlayerSide.WHITE) boardFlipped = false
            selectedSquare = null
            legalTargets = emptySet()
            moveInput = ""
            outboxPendingCount = 0
            linkConflictCount = 0
            bannerText = nextState.lastFeedback
        }
    }

    fun speakIfEnabled(text: String) {
        if (isVoiceMode && voiceEchoEnabled && text.isNotBlank()) {
            echoGuardNonce++
            onSpeakMoveEcho(text)
        }
    }

    fun dispatchEventAsync(ev: MatchSyncEvent, pgnSnap: String, requireSend: Boolean) {
        if (LiveMirrorSessionConfigState.isOfflineSameDevice) return
        lanAdapter.peerEndpoint = linkUi.lanPeerInput
        relayAdapter.relayBaseUrl = linkUi.relayUrlInput
        relayAdapter.role = linkUi.deviceRole
        val reqMode = linkUi.transportMode
        val curRole = linkUi.deviceRole
        val curRelayUrl = linkUi.relayUrlInput
        val hasTarget = linkUi.lanPeerInput.isNotBlank() || (curRole == MatchDeviceRole.ARBITER_BROADCASTER && LichessRelayContract.isValidRelayUrl(curRelayUrl))
        if (!hasTarget && !requireSend) return

        ioScope.launch(Dispatchers.IO) {
            val route = transportRouter.dispatch(reqMode, ev)
            if (route.queuedForOutbox && hasTarget) {
                broadcastOutbox.enqueue(ev, nowMs = SystemClock.elapsedRealtime())
                if (curRole == MatchDeviceRole.ARBITER_BROADCASTER && LichessRelayContract.isValidRelayUrl(curRelayUrl)) {
                    broadcastOutbox.flushDue(SystemClock.elapsedRealtime()) { pendingEv ->
                        relayAdapter.publish(
                            LichessRelayPublishPayload(
                                sessionId = pendingEv.sessionId,
                                round = pendingEv.round,
                                board = pendingEv.board,
                                seq = pendingEv.seq,
                                pgn = pgnSnap,
                                senderRole = curRole,
                                discrepancyCount = eventJournal.discrepancyCount()
                            )
                        )
                    }
                }
            }
            withContext(Dispatchers.Main) {
                linkUi.linkStatus = route.status
                outboxPendingCount = broadcastOutbox.pendingCount()
                if (!route.queuedForOutbox) markSyncedNow()
                linkUi.multiLinkHint = route.detailEs
            }
        }
    }

    fun assignLocalSide(side: LocalPlayerSide, notifyPeer: Boolean = true) {
        matchState = matchState.copy(
            localSide = side,
            lastFeedback = "Tu bando: ${side.labelEs}.",
            lastIsError = false
        )
        if (side == LocalPlayerSide.BLACK) boardFlipped = true
        else if (side == LocalPlayerSide.WHITE) boardFlipped = false
        selectedSquare = null
        legalTargets = emptySet()
        bannerText = matchState.lastFeedback
        if (notifyPeer) {
            val sideEv = MatchSyncEvent(
                seq = 0L,
                sessionId = linkUi.pairingInfo.sessionId,
                round = linkUi.pairingInfo.round,
                board = linkUi.pairingInfo.board,
                moveSan = side.name,
                moveUci = "",
                ply = 0,
                whiteClockMs = sharedClock.whiteRemainingMs,
                blackClockMs = sharedClock.blackRemainingMs,
                clockSwitchMode = matchState.clockSwitchMode.name,
                senderRole = linkUi.deviceRole,
                eventType = MatchSyncEvent.EVENT_TYPE_SIDE_ASSIGNMENT
            )
            dispatchEventAsync(sideEv, pgnSnap = "", requireSend = false)
        }
    }

    fun performResetMatch() {
        val resetSeq = eventJournal.nextLocalSeq()
        val resetClock = LiveMirrorSessionConfigState.selectedTimeControl.applyToClock(sharedClock)
        eventJournal.resetSession()
        broadcastOutbox.clearSession()
        matchState = TwoPlayerMatchEngine.resetMatch(matchState)
        onSharedClockChange(resetClock)
        selectedSquare = null
        legalTargets = emptySet()
        pendingPromotions = emptyList()
        pendingDisambiguation = emptyList()
        disambiguationLabel = ""
        moveInput = ""
        lastRecognizedText = ""
        outboxPendingCount = 0
        linkConflictCount = 0
        bannerText = "Nueva partida iniciada (${LiveMirrorSessionConfigState.selectedTimeControl.labelEs})."

        val resetEv = MatchSyncEvent(
            seq = resetSeq,
            sessionId = linkUi.pairingInfo.sessionId,
            round = linkUi.pairingInfo.round,
            board = linkUi.pairingInfo.board,
            moveSan = "RESET",
            moveUci = "",
            ply = 0,
            whiteClockMs = resetClock.whiteRemainingMs,
            blackClockMs = resetClock.blackRemainingMs,
            clockSwitchMode = matchState.clockSwitchMode.name,
            senderRole = linkUi.deviceRole,
            eventType = MatchSyncEvent.EVENT_TYPE_RESET,
            discrepancyReason = LiveMirrorSessionConfigState.selectedTimeControl.encode()
        )
        dispatchEventAsync(resetEv, pgnSnap = "", requireSend = false)
    }

    fun handleApplyOutcome(outcome: TwoPlayerApplyOutcome, boardBefore: ChessBoard = matchState.currentBoard) {
        when (outcome) {
            is TwoPlayerApplyOutcome.Applied -> {
                val statusAfter = outcome.state.currentBoard.gameStatus()
                val spoken = runCatching {
                    ChessMoveSpeechFormatter.formatSpokenMove(
                        boardBefore = boardBefore,
                        move = outcome.move,
                        statusAfter = statusAfter,
                        sanHint = outcome.san
                    )
                }.getOrDefault(outcome.san)
                matchState = outcome.state
                if (outcome.state.isFinished) {
                    onSharedClockChange(outcome.clock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
                } else if (outcome.clockSwitched) {
                    onSharedClockChange(outcome.clock)
                    val willSpeakEco = isVoiceMode && voiceEchoEnabled && spoken.isNotBlank()
                    val playClock = TwoPlayerMatchEngine.shouldPlayClockClick(
                        state = outcome.state,
                        clock = outcome.clock,
                        ttsActiveOrEchoBlocked = latestTtsSpeakingOrBlocked || willSpeakEco,
                        clockSwitched = outcome.clockSwitched
                    )
                    clockSoundPlayer.playClick(enabled = playClock)
                }
                val lastMove = outcome.state.moves.lastOrNull()
                if (lastMove != null) {
                    val ev = MatchSyncEvent(
                        seq = eventJournal.nextLocalSeq(),
                        sessionId = linkUi.pairingInfo.sessionId,
                        round = linkUi.pairingInfo.round,
                        board = linkUi.pairingInfo.board,
                        moveSan = lastMove.san,
                        moveUci = lastMove.uci,
                        ply = lastMove.ply,
                        whiteClockMs = outcome.clock.whiteRemainingMs,
                        blackClockMs = outcome.clock.blackRemainingMs,
                        clockSwitchMode = outcome.state.clockSwitchMode.name,
                        senderRole = linkUi.deviceRole
                    )
                    val ingested = eventJournal.ingest(ev)
                    linkConflictCount = eventJournal.discrepancyCount()
                    if (ingested.conflictDetected) {
                        matchState = TwoPlayerMatchEngine.toggleMoveFlag(matchState, lastMove.ply, ingested.event.discrepancyReason)
                    }
                    val pgnSnap = eventJournal.buildConsolidatedPgn(
                        eventName = outcome.state.eventName,
                        siteName = outcome.state.siteName,
                        whiteName = outcome.state.whiteName,
                        blackName = outcome.state.blackName,
                        resultPgn = outcome.state.result.pgnValue,
                        timeControlLabel = outcome.clock.preset.label
                    )
                    dispatchEventAsync(ev, pgnSnap, requireSend = false)
                }
                triggerTwoPlayerHaptic(context, illegal = false, enabled = sharedClock.settings.vibratorEnabled)
                selectedSquare = null
                legalTargets = emptySet()
                moveInput = ""
                pendingPromotions = emptyList()
                pendingDisambiguation = emptyList()
                disambiguationLabel = ""
                bannerText = outcome.state.lastFeedback
                speakIfEnabled(spoken)
            }
            is TwoPlayerApplyOutcome.PromotionRequired -> {
                pendingPromotions = outcome.candidates
                pendingDisambiguation = emptyList()
                bannerText = "Elige pieza de coronación (el reloj NO cambia todavía)."
                speakIfEnabled("Elige pieza de coronación.")
            }
            is TwoPlayerApplyOutcome.DisambiguationRequired -> {
                pendingDisambiguation = outcome.candidates
                disambiguationLabel = outcome.displayLabel
                pendingPromotions = emptyList()
                bannerText = "Jugada ambigua («${outcome.displayLabel}»): elige una opción."
                speakIfEnabled("Elige cuál de las ${outcome.candidates.size} jugadas quisiste decir.")
            }
            is TwoPlayerApplyOutcome.Illegal -> {
                matchState = matchState.copy(lastFeedback = outcome.reason, lastIsError = true)
                pendingDisambiguation = emptyList()
                triggerTwoPlayerHaptic(context, illegal = true, enabled = sharedClock.settings.vibratorEnabled)
                bannerText = outcome.reason
                speakIfEnabled(if (outcome.reason.contains("ambigua", ignoreCase = true)) "Jugada ambigua. Especifica pieza." else "Jugada ilegal.")
            }
        }
    }

    // Consume transcripción final en modo Voz (descartando resultados tardíos fuera de época/turno).
    LaunchedEffect(voiceState.lastFinalTranscript, isVoiceMode) {
        if (!isVoiceMode) return@LaunchedEffect
        val t = voiceState.lastFinalTranscript.trim()
        if (t.isNotEmpty() && t != lastConsumedTranscript) {
            lastConsumedTranscript = t
            if (isAppPaused || !turnMicTracker.isTranscriptFresh(capturedListeningEpoch)) {
                return@LaunchedEffect
            }
            when (VoiceGameControlParser.parse(t, pendingResignConfirmation = showResignConfirm, pendingDrawConfirmation = LiveMirrorSessionConfigState.pendingDrawOffer)) {
                VoiceGameCommand.CONFIRM_RESIGN -> {
                    showResignConfirm = false
                    performResignLocalAndSync()
                    return@LaunchedEffect
                }
                VoiceGameCommand.CANCEL_RESIGN -> {
                    showResignConfirm = false
                    bannerText = "Abandono cancelado. Continúa la partida."
                    return@LaunchedEffect
                }
                VoiceGameCommand.RESIGN -> {
                    if (!matchState.isFinished) {
                        stopMicAndInvalidate()
                        showResignConfirm = true
                        bannerText = "¿Seguro que deseas abandonar? Di «sí» o pulsa Abandonar."
                        speakIfEnabled("¿Seguro que deseas abandonar? Di sí para confirmar o no para continuar.")
                        return@LaunchedEffect
                    }
                }
                VoiceGameCommand.OFFER_DRAW -> {
                    if (!matchState.isFinished) {
                        stopMicAndInvalidate()
                        LiveMirrorSessionConfigState.openDrawOffer(if (matchState.sideToMove == ChessColor.WHITE) "Blancas" else "Negras")
                        bannerText = "Oferta de tablas. Di «acepto tablas» o «rechazo tablas»."
                        speakIfEnabled("Se ofrecen tablas. Di acepto tablas o rechazo tablas.")
                        return@LaunchedEffect
                    }
                }
                VoiceGameCommand.ACCEPT_DRAW -> {
                    if (!matchState.isFinished && LiveMirrorSessionConfigState.pendingDrawOffer) {
                        LiveMirrorSessionConfigState.clearDrawOffer()
                        matchState = TwoPlayerMatchEngine.closeWithDrawAgreement(matchState)
                        onSharedClockChange(sharedClock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
                        bannerText = matchState.lastFeedback
                        speakIfEnabled("Tablas acordadas.")
                        return@LaunchedEffect
                    }
                }
                VoiceGameCommand.DECLINE_DRAW -> {
                    if (LiveMirrorSessionConfigState.pendingDrawOffer) {
                        LiveMirrorSessionConfigState.clearDrawOffer()
                        bannerText = "Oferta de tablas rechazada. Continúa la partida."
                        return@LaunchedEffect
                    }
                }
                VoiceGameCommand.REMATCH -> {
                    if (matchState.isFinished) {
                        performRematchAction()
                        speakIfEnabled("Revancha solicitada.")
                        return@LaunchedEffect
                    }
                }
                VoiceGameCommand.NONE -> Unit
            }
            if (!isMyTurnLocal || matchState.isFinished || replayState.isReviewing) return@LaunchedEffect
            if (!matchState.voiceSensitivity.acceptsTranscript(t)) {
                bannerText = "Ruido breve descartado (${matchState.voiceSensitivity.labelEs}): «$t»"
                return@LaunchedEffect
            }
            lastRecognizedText = t
            moveInput = t
            val boardBefore = matchState.currentBoard
            val out = TwoPlayerMatchEngine.applyMoveInput(matchState, sharedClock, t, SystemClock.elapsedRealtime())
            handleApplyOutcome(out, boardBefore)
        }
    }

    // === DIÁLOGOS ===
    if (showResignConfirm) {
        AlertDialog(
            onDismissRequest = { showResignConfirm = false },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("¿Abandonar partida?", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Se cerrará la partida actual como abandono y se notificará al celular par si está conectado. También puedes decir «sí» o «no».",
                    fontSize = 12.5.sp,
                    color = ChessVoiceColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showResignConfirm = false
                    performResignLocalAndSync()
                }) { Text("Abandonar", color = ChessVoiceColors.ErrorCoral, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResignConfirm = false }) { Text("Cancelar") }
            }
        )
    }

    if (rematchStatus == MatchRematchStatus.PENDING_INCOMING) {
        AlertDialog(
            onDismissRequest = { },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Revancha solicitada", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "$incomingRematchFrom propone una revancha invirtiendo colores (Blancas ↔ Negras).",
                    fontSize = 12.5.sp,
                    color = ChessVoiceColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val (nextPairing, acceptEv) = challengeCoordinator.acceptRematch(latestLocalName)
                        linkUi.pairingInfo = nextPairing
                        rematchStatus = MatchRematchStatus.IDLE
                        incomingRematchFrom = ""
                        val nextState = TwoPlayerMatchEngine.startRematchSwapColors(latestMatchState)
                        matchState = nextState
                        onSharedClockChange(LiveMirrorSessionConfigState.selectedTimeControl.applyToClock(latestSharedClock))
                        if (nextState.localSide == LocalPlayerSide.BLACK) boardFlipped = true
                        else if (nextState.localSide == LocalPlayerSide.WHITE) boardFlipped = false
                        selectedSquare = null
                        legalTargets = emptySet()
                        moveInput = ""
                        outboxPendingCount = 0
                        linkConflictCount = 0
                        bannerText = nextState.lastFeedback
                        val target = linkUi.lanPeerInput
                        if (target.isNotBlank()) {
                            ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, acceptEv) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                ) { Text("Aceptar", color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = {
                    val decEv = challengeCoordinator.declineRematch(latestLocalName)
                    rematchStatus = MatchRematchStatus.IDLE
                    incomingRematchFrom = ""
                    val target = linkUi.lanPeerInput
                    if (target.isNotBlank()) {
                        ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, decEv) }
                    }
                    bannerText = "Revancha rechazada."
                }) { Text("Rechazar", color = ChessVoiceColors.ErrorCoral) }
            }
        )
    }
    if (showUnlinkConfirm) {
        AlertDialog(
            onDismissRequest = { showUnlinkConfirm = false },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("¿Desvincular celular par?", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Hay ${matchState.moves.size} semijugadas en la planilla. Al desvincular se detendrá la sincronización saliente y se invalidará la sesión actual (tu tablero local se conserva).",
                    fontSize = 12.5.sp,
                    color = ChessVoiceColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showUnlinkConfirm = false
                    applyUnlinkLocal(notifyPeer = true, sendFn = { ep, ev -> lanAdapter.sendDirect(ep, ev) })
                }) { Text("Desvincular", color = ChessVoiceColors.ErrorCoral, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showUnlinkConfirm = false }) { Text("Cancelar") }
            }
        )
    }

    linkUi.pendingChallenge?.takeIf { it.incoming && it.status == MatchChallengeStatus.PENDING }?.let { incomingCh ->
        AlertDialog(
            onDismissRequest = { },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Desafío recibido", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                val modeLine = LiveMirrorSessionConfigState.incomingChallengeMode?.labelEs?.let { "\nModo propuesto: $it" }.orEmpty()
                Text(
                    "${incomingCh.peerDisplayName} te desafía a una partida de 2 jugadores.$modeLine",
                    fontSize = 12.5.sp,
                    color = ChessVoiceColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val localIp = LanPeerDiscoveryService.localSiteIpv4()
                        val localEp = if (localIp.isBlank()) "" else "$localIp:${LanWifiTransportAdapter.DEFAULT_PORT}"
                        val decision = challengeCoordinator.acceptIncomingChallenge(latestLocalName, localEp)
                        if (decision != null) {
                            val sid = decision.acceptedSessionId.orEmpty()
                            linkUi.pairingInfo = challengeCoordinator.pairingInfo.copy(
                                sessionId = sid,
                                transportMode = linkUi.transportMode,
                                hostHint = decision.peerEndpoint.orEmpty()
                            )
                            linkUi.lanPeerInput = decision.peerEndpoint.orEmpty()
                            linkUi.linkedPeerName = decision.peerDisplayName.orEmpty()
                            linkUi.challengeStatus = MatchChallengeStatus.ACCEPTED
                            linkUi.pendingChallenge = challengeCoordinator.pendingChallenge
                            val mySide = LocalPlayerSide.entries.firstOrNull { it.name == decision.assignedLocalSideName } ?: LocalPlayerSide.BLACK
                            val agreedMode = LiveMirrorSessionConfigState.incomingChallengeMode
                            val baseState = latestMatchState.copy(localSide = mySide, lastFeedback = decision.messageEs, lastIsError = false)
                            if (agreedMode != null) {
                                LiveMirrorSessionConfigState.applyAgreedChallengeMode(agreedMode)
                                matchState = agreedMode.applyToState(baseState)
                                onSharedClockChange(agreedMode.timeControl.applyToClock(latestSharedClock))
                            } else {
                                matchState = baseState
                            }
                            if (mySide == LocalPlayerSide.BLACK) boardFlipped = true
                            else if (mySide == LocalPlayerSide.WHITE) boardFlipped = false
                            linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                            markSyncedNow()
                            bannerText = matchState.lastFeedback
                            linkUi.multiLinkHint = matchState.lastFeedback
                            decision.replyEvent?.let { reply ->
                                val ep = decision.peerEndpoint.orEmpty()
                                val enriched = agreedMode?.let { reply.copy(discrepancyReason = it.encode()) } ?: reply
                                ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(ep, enriched) }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                ) { Text("Aceptar", color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        val localIp = LanPeerDiscoveryService.localSiteIpv4()
                        val localEp = if (localIp.isBlank()) "" else "$localIp:${LanWifiTransportAdapter.DEFAULT_PORT}"
                        val dec = challengeCoordinator.rejectIncomingChallenge(latestLocalName, localEp, busy = true)
                        LiveMirrorSessionConfigState.incomingChallengeMode = null
                        linkUi.challengeStatus = MatchChallengeStatus.IDLE
                        linkUi.pendingChallenge = null
                        dec?.replyEvent?.let { reply ->
                            val ep = dec.peerEndpoint.orEmpty()
                            ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(ep, reply) }
                        }
                        bannerText = dec?.messageEs
                    }) { Text("Ocupado", color = ChessVoiceColors.AccentGold) }
                    TextButton(onClick = {
                        val localIp = LanPeerDiscoveryService.localSiteIpv4()
                        val localEp = if (localIp.isBlank()) "" else "$localIp:${LanWifiTransportAdapter.DEFAULT_PORT}"
                        val dec = challengeCoordinator.rejectIncomingChallenge(latestLocalName, localEp, busy = false)
                        LiveMirrorSessionConfigState.incomingChallengeMode = null
                        linkUi.challengeStatus = MatchChallengeStatus.IDLE
                        linkUi.pendingChallenge = null
                        dec?.replyEvent?.let { reply ->
                            val ep = dec.peerEndpoint.orEmpty()
                            ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(ep, reply) }
                        }
                        bannerText = dec?.messageEs
                    }) { Text("Rechazar", color = ChessVoiceColors.ErrorCoral) }
                }
            }
        )
    }

    if (showNewGameConfirm) {
        AlertDialog(
            onDismissRequest = { showNewGameConfirm = false },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("¿Nueva partida?", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Se reiniciará el tablero (${matchState.moves.size} semijugadas), el reloj, la cola local pendiente y se enviará RESET al celular par si está conectado.",
                    fontSize = 12.5.sp,
                    color = ChessVoiceColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showNewGameConfirm = false
                    performResetMatch()
                }) { Text("Reiniciar", color = ChessVoiceColors.ErrorCoral, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showNewGameConfirm = false }) { Text("Cancelar") }
            }
        )
    }

    if (showTableModal) {
        TwoPlayerTableOptionsDialog(
            matchState = matchState,
            voiceEchoEnabled = voiceEchoEnabled,
            onSelectClockSwitchMode = { mode ->
                matchState = matchState.copy(clockSwitchMode = mode)
                bannerText = "Modo de reloj: ${mode.labelEs}"
            },
            onSelectVoiceSensitivity = { sens ->
                matchState = matchState.copy(voiceSensitivity = sens)
            },
            onToggleRevealOnGameOver = {
                val nextReveal = !matchState.revealBoardOnGameOver
                matchState = matchState.copy(revealBoardOnGameOver = nextReveal)
                bannerText = if (nextReveal) "A ciegas: revelará el tablero al terminar." else "A ciegas estricto: tablero oculto al terminar."
            },
            onToggleAutoMicOnTurn = {
                val nextAuto = !matchState.autoMicOnTurn
                matchState = matchState.copy(autoMicOnTurn = nextAuto)
                if (!nextAuto) stopMicAndInvalidate()
                bannerText = if (nextAuto) "Auto-mic por turno activado." else "Auto-mic desactivado (solo botón manual)."
            },
            onToggleClockSound = {
                val nextEnabled = !matchState.clockSoundEnabled
                matchState = matchState.copy(clockSoundEnabled = nextEnabled)
                bannerText = if (nextEnabled) "Sonido de reloj activado." else "Sonido de reloj silenciado."
            },
            onToggleVoiceEcho = { voiceEchoEnabled = !voiceEchoEnabled },
            onApplyTimeControl = { tc ->
                onSharedClockChange(tc.applyToClock(sharedClock))
                bannerText = "Ritmo de reloj: ${tc.labelEs}"
            },
            onOpenHeadersDialog = {
                showTableModal = false
                draftWhite = matchState.whiteName
                draftBlack = matchState.blackName
                draftEvent = matchState.eventName
                showHeadersDialog = true
            },
            onDismiss = { showTableModal = false }
        )
    }

    if (pendingPromotions.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingPromotions = emptyList() },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Elige coronación", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    pendingPromotions.forEach { mv ->
                        val p = mv.promotion ?: return@forEach
                        Button(
                            onClick = {
                                val boardBefore = matchState.currentBoard
                                val out = TwoPlayerMatchEngine.applyResolvedMove(matchState, sharedClock, boardBefore, mv, SystemClock.elapsedRealtime())
                                handleApplyOutcome(out, boardBefore)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(p.sanLetter?.toString() ?: "P") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingPromotions = emptyList() }) { Text("Cancelar") }
            }
        )
    }

    if (showMultiLinkDialog) {
        TwoPlayerMultiLinkDialog(
            context = context,
            matchState = matchState,
            linkUi = linkUi,
            outboxPendingCount = outboxPendingCount,
            eventJournal = eventJournal,
            onAssignLocalSide = { side -> assignLocalSide(side, notifyPeer = true) },
            onChallengePeer = { peer -> sendChallengeToPeer(peer) },
            onRequestUnlink = { requestUnlinkWithConfirm() },
            onConflictResolved = { linkConflictCount = eventJournal.discrepancyCount() },
            onManualLinkParsed = { parsed ->
                linkUi.pairingInfo = parsed
                linkUi.transportMode = parsed.transportMode
                if (parsed.hostHint.isNotBlank()) linkUi.lanPeerInput = parsed.hostHint
                linkUi.joinCodeInput = ""
                linkUi.linkStatus = MatchActiveLinkStatus.RECONNECTING
                bannerText = "Sesión vinculada manualmente (R${parsed.round}/M${parsed.board})."
            },
            onBannerMessage = { msg -> bannerText = msg },
            onDismiss = { showMultiLinkDialog = false }
        )
    }

    if (showHeadersDialog) {
        AlertDialog(
            onDismissRequest = { showHeadersDialog = false },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Perfiles y cabecera PGN", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = draftWhite, onValueChange = { draftWhite = it }, label = { Text("Blancas") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draftBlack, onValueChange = { draftBlack = it }, label = { Text("Negras") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draftEvent, onValueChange = { draftEvent = it }, label = { Text("Evento PGN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    matchState = TwoPlayerMatchEngine.updateHeaders(matchState, draftWhite, draftBlack, draftEvent)
                    bannerText = matchState.lastFeedback
                    showHeadersDialog = false
                }) { Text("Guardar", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showHeadersDialog = false }) { Text("Cancelar") } }
        )
    }

    editingEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Jugada #${entry.ply} (${entry.moveNumber}. ${entry.san})", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editMoveText, onValueChange = { editMoveText = it }, label = { Text("Corregir jugada (SAN / ES / EN)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editMoveNote, onValueChange = { editMoveNote = it }, label = { Text("Nota (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(
                        onClick = {
                            matchState = TwoPlayerMatchEngine.toggleMoveFlag(matchState, entry.ply, editMoveNote)
                            bannerText = matchState.lastFeedback
                            editingEntry = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Flag, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (entry.flaggedForReview) "Quitar marca" else "Marcar para revisar", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = editMoveText.trim()
                    if (trimmed.equals(entry.san, ignoreCase = true) || trimmed.isEmpty()) {
                        matchState = TwoPlayerMatchEngine.setMoveNote(matchState, entry.ply, editMoveNote)
                        bannerText = matchState.lastFeedback
                    } else {
                        val boardBefore = matchState.boardAtPly(entry.ply - 1)
                        val out = TwoPlayerMatchEngine.replaceMoveAt(matchState, sharedClock, entry.ply, trimmed, SystemClock.elapsedRealtime())
                        handleApplyOutcome(
                            if (out is TwoPlayerApplyOutcome.Applied && editMoveNote.isNotBlank()) {
                                out.copy(state = TwoPlayerMatchEngine.setMoveNote(out.state, entry.ply, editMoveNote))
                            } else out,
                            boardBefore
                        )
                    }
                    editingEntry = null
                }) { Text("Aplicar", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { editingEntry = null }) { Text("Cerrar") } }
        )
    }

    // === UI PRINCIPAL (prioriza Tablero máximo + Reloj + Planilla) ===
    val scrollState = rememberScrollState()
    val isLichess = linkUi.relayUrlInput.contains("lichess", ignoreCase = true)
    val connectionBadge = formatTwoPhoneConnectionBadge(linkUi.linkStatus, outboxPendingCount, linkUi.lastSyncLabel, isLichess)
    val switchClockTurnManually: () -> Unit = {
        if (!LiveMirrorSessionConfigState.isUnlimitedTime) {
            val next = sharedClock.tapSide(matchState.activeClockSide, SystemClock.elapsedRealtime())
            if (next != sharedClock) {
                onSharedClockChange(next)
                val playClock = TwoPlayerMatchEngine.shouldPlayClockClick(
                    state = matchState,
                    clock = next,
                    ttsActiveOrEchoBlocked = latestTtsSpeakingOrBlocked,
                    clockSwitched = true
                )
                clockSoundPlayer.playClick(enabled = playClock)
                triggerTwoPlayerHaptic(context, illegal = false, enabled = next.settings.vibratorEnabled)
            }
        }
    }

    if (LiveMirrorSessionConfigState.isOfflineSameDevice) {
        val hidePiecesOff = TwoPlayerMatchEngine.shouldHideBoardPieces(matchState, isReviewingHistory = replayState.isReviewing)
        val flippedOff = com.chessvoice.core.data.SameDeviceBoardOrientationPolicy.resolveBoardFlipped(
            sameDeviceEnabled = true,
            mode = LiveMirrorSessionConfigState.sameDeviceOrientation,
            sideToMove = matchState.sideToMove,
            manualFlipped = boardFlipped
        )
        val rotateTopOff = LiveMirrorSessionConfigState.sameDeviceOrientation == com.chessvoice.core.data.SameDeviceOrientationMode.FACE_TO_FACE
        TwoPlayerOfflineCenteredLayout(
            context = context,
            matchState = matchState,
            sharedClock = sharedClock,
            preferences = preferences,
            effectiveFlipped = flippedOff,
            hidePiecesNow = hidePiecesOff,
            rotateTop180 = rotateTopOff,
            selectedSquare = selectedSquare,
            legalTargets = legalTargets,
            replayState = replayState,
            isVoiceMode = isVoiceMode,
            micBlockedByTts = micBlockedByTts,
            isModeLocked = LiveMirrorSessionConfigState.modeSyncCoordinator.isModeLocked(matchState),
            bannerText = bannerText,
            pendingDisambiguation = pendingDisambiguation,
            disambiguationLabel = disambiguationLabel,
            onAction = { act ->
                when (act) {
                    OfflineUiAction.Back -> onBack()
                    OfflineUiAction.FlipBoard -> boardFlipped = !boardFlipped
                    OfflineUiAction.OpenTableOptions -> showTableModal = true
                    OfflineUiAction.SwitchClockTurn -> switchClockTurnManually()
                    is OfflineUiAction.SquareClick -> if (!replayState.isReviewing && !matchState.isFinished) {
                        when (val tapOut = TwoPlayerMatchEngine.handleSquareTap(matchState, sharedClock, selectedSquare, act.square, SystemClock.elapsedRealtime())) {
                            is TwoPlayerSquareTapOutcome.Selected -> { selectedSquare = tapOut.square; legalTargets = tapOut.legalTargets }
                            is TwoPlayerSquareTapOutcome.Deselected -> { selectedSquare = null; legalTargets = emptySet() }
                            is TwoPlayerSquareTapOutcome.MoveOutcome -> { selectedSquare = null; legalTargets = emptySet(); handleApplyOutcome(tapOut.outcome, act.boardNow) }
                        }
                    }
                    is OfflineUiAction.SelectInputMode -> {
                        val res = LiveMirrorSessionConfigState.modeSyncCoordinator.trySelectLocalMode(
                            state = matchState, nextInputMode = act.mode, nextBlindfold = matchState.blindfoldEnabled,
                            isPeerConnected = false, sessionId = linkUi.pairingInfo.sessionId,
                            round = linkUi.pairingInfo.round, board = linkUi.pairingInfo.board, senderRole = linkUi.deviceRole
                        )
                        LiveMirrorSessionConfigState.refreshModeSyncStatus(res.status)
                        matchState = res.state; bannerText = res.state.lastFeedback
                    }
                    OfflineUiAction.ToggleBlindfold -> {
                        val res = LiveMirrorSessionConfigState.modeSyncCoordinator.trySelectLocalMode(
                            state = matchState, nextInputMode = matchState.inputMode, nextBlindfold = !matchState.blindfoldEnabled,
                            isPeerConnected = false, sessionId = linkUi.pairingInfo.sessionId,
                            round = linkUi.pairingInfo.round, board = linkUi.pairingInfo.board, senderRole = linkUi.deviceRole
                        )
                        LiveMirrorSessionConfigState.refreshModeSyncStatus(res.status)
                        matchState = res.state
                        if (res.changed && res.state.blindfoldEnabled) { selectedSquare = null; legalTargets = emptySet() }
                        bannerText = res.state.lastFeedback
                    }
                    OfflineUiAction.MicClick -> onMicClick()
                    is OfflineUiAction.PickDisambiguation -> handleApplyOutcome(TwoPlayerMatchEngine.applyResolvedMove(matchState, sharedClock, act.boardNow, act.move, SystemClock.elapsedRealtime()), act.boardNow)
                    OfflineUiAction.Undo -> { matchState = TwoPlayerMatchEngine.undoLastMove(matchState); selectedSquare = null; legalTargets = emptySet(); bannerText = matchState.lastFeedback }
                    OfflineUiAction.EditLast -> matchState.moves.lastOrNull()?.let { last -> editMoveText = last.san; editMoveNote = last.note; editingEntry = last }
                    OfflineUiAction.NewGameClick -> if (matchState.moves.isNotEmpty()) showNewGameConfirm = true else performResetMatch()
                    OfflineUiAction.OfferDrawClick -> LiveMirrorSessionConfigState.openDrawOffer(if (matchState.sideToMove == ChessColor.WHITE) "Blancas" else "Negras")
                    OfflineUiAction.ResignClick -> { stopMicAndInvalidate(); showResignConfirm = true }
                    is OfflineUiAction.SelectResult -> {
                        matchState = TwoPlayerMatchEngine.closeWithResult(matchState, act.result)
                        onSharedClockChange(sharedClock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
                        bannerText = matchState.lastFeedback
                    }
                    OfflineUiAction.RematchClick -> performRematchAction()
                    OfflineUiAction.SavePgn -> { onSaveToLibrary(TwoPlayerMatchEngine.toSavedGameRecord(matchState, sharedClock)); bannerText = "Partida guardada en Historial." }
                    OfflineUiAction.OpenAnalysis -> onSaveAndOpenAnalysis(TwoPlayerMatchEngine.toSavedGameRecord(matchState, sharedClock))
                    is OfflineUiAction.JumpToPly -> { stopMicAndInvalidate(); replayState = replayState.jumpTo(act.ply) }
                    OfflineUiAction.ReplayStart -> { stopMicAndInvalidate(); replayState = replayState.stepStart() }
                    OfflineUiAction.ReplayBack -> { stopMicAndInvalidate(); replayState = replayState.stepBack() }
                    OfflineUiAction.ReplayTogglePlay -> { stopMicAndInvalidate(); replayState = replayState.togglePlay() }
                    OfflineUiAction.ReplayForward -> { stopMicAndInvalidate(); replayState = replayState.stepForward() }
                    OfflineUiAction.ReplayEnd -> replayState = replayState.stepEnd()
                }
            }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(scrollState)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Cabecera compacta con Tablero / Girar / Nueva partida / Opciones mesa
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "2 jugadores · ${LiveMirrorSessionConfigState.entryMode.shortLabelEs}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val turnLabel = if (matchState.sideToMove == ChessColor.WHITE) "Blancas" else "Negras"
                val sideHint = if (matchState.localSide == LocalPlayerSide.BOTH) "" else " · Tú: ${matchState.localSide.labelEs}"
                Text(
                    text = if (matchState.isFinished) matchState.result.labelEs else "$turnLabel · Jug. ${matchState.moveNumber}$sideHint",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { showBoard = !showBoard }, modifier = Modifier.size(32.dp)) {
                Icon(if (showBoard) Icons.Default.GridOn else Icons.Default.GridOff, contentDescription = "Tablero", tint = if (showBoard) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
            if (showBoard) {
                IconButton(onClick = { boardFlipped = !boardFlipped }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.SwapVert, contentDescription = "Girar tablero", tint = ChessVoiceColors.AccentCyan, modifier = Modifier.size(18.dp))
                }
            }
            IconButton(
                onClick = { if (matchState.moves.isNotEmpty()) showNewGameConfirm = true else performResetMatch() },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Nueva partida", tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { showTableModal = true }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Tune, contentDescription = "Opciones de mesa", tint = ChessVoiceColors.TextPrimary, modifier = Modifier.size(18.dp))
            }
        }

        // Badge explícito Online (LAN/Internet/Lichess) vs Offline (1 celular sin red, AUT-61)
        if (!LiveMirrorSessionConfigState.isOfflineSameDevice) {
            TwoPlayerConnectionBadgeBar(
                connectionBadge = connectionBadge,
                linkStatus = linkUi.linkStatus,
                linkConflictCount = linkConflictCount,
                canUnlink = linkUi.linkStatus == MatchActiveLinkStatus.WIFI_LAN || linkUi.linkStatus == MatchActiveLinkStatus.RELAY_LIVE || linkUi.lanPeerInput.isNotBlank(),
                discoveredCount = linkUi.discoveredPeers.size,
                onOpenMultiLink = { showMultiLinkDialog = true },
                onRequestUnlink = { requestUnlinkWithConfirm() }
            )
            OtbMiniClockStrip(
                clock = sharedClock,
                onOpenFullClock = onOpenFullClock,
                onTogglePause = { onSharedClockChange(sharedClock.togglePause(SystemClock.elapsedRealtime())) },
                onSwitchTurn = switchClockTurnManually
            )
        } else if (LiveMirrorSessionConfigState.sameDeviceOrientation != com.chessvoice.core.data.SameDeviceOrientationMode.FACE_TO_FACE) {
            OtbMiniClockStrip(
                clock = sharedClock,
                onOpenFullClock = onOpenFullClock,
                onTogglePause = { onSharedClockChange(sharedClock.togglePause(SystemClock.elapsedRealtime())) },
                onSwitchTurn = switchClockTurnManually
            )
        }

        // Selector explícito: Voz | Tablero | A ciegas (`AUT-32`)
        TwoPlayerModeToggleRow(
            inputMode = matchState.inputMode,
            blindfoldEnabled = matchState.blindfoldEnabled,
            voicePipelineStateName = voiceState.pipelineState.name,
            isAppPaused = isAppPaused,
            isReviewingReplay = replayState.isReviewing,
            isModeLocked = LiveMirrorSessionConfigState.modeSyncCoordinator.isModeLocked(matchState),
            onSelectInputMode = { mode ->
                val isLinked = linkUi.linkStatus == MatchActiveLinkStatus.WIFI_LAN && linkUi.lanPeerInput.isNotBlank()
                val res = LiveMirrorSessionConfigState.modeSyncCoordinator.trySelectLocalMode(
                    state = matchState,
                    nextInputMode = mode,
                    nextBlindfold = matchState.blindfoldEnabled,
                    isPeerConnected = isLinked,
                    sessionId = linkUi.pairingInfo.sessionId,
                    round = linkUi.pairingInfo.round,
                    board = linkUi.pairingInfo.board,
                    senderRole = linkUi.deviceRole
                )
                LiveMirrorSessionConfigState.refreshModeSyncStatus(res.status)
                matchState = res.state
                bannerText = res.state.lastFeedback
                val syncEv = res.syncEvent
                val target = linkUi.lanPeerInput
                if (syncEv != null && target.isNotBlank()) {
                    ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, syncEv) }
                }
            },
            onToggleBlindfold = {
                val isLinked = linkUi.linkStatus == MatchActiveLinkStatus.WIFI_LAN && linkUi.lanPeerInput.isNotBlank()
                val res = LiveMirrorSessionConfigState.modeSyncCoordinator.trySelectLocalMode(
                    state = matchState,
                    nextInputMode = matchState.inputMode,
                    nextBlindfold = !matchState.blindfoldEnabled,
                    isPeerConnected = isLinked,
                    sessionId = linkUi.pairingInfo.sessionId,
                    round = linkUi.pairingInfo.round,
                    board = linkUi.pairingInfo.board,
                    senderRole = linkUi.deviceRole
                )
                LiveMirrorSessionConfigState.refreshModeSyncStatus(res.status)
                matchState = res.state
                if (res.changed && res.state.blindfoldEnabled) {
                    selectedSquare = null
                    legalTargets = emptySet()
                }
                bannerText = res.state.lastFeedback
                val syncEv = res.syncEvent
                val target = linkUi.lanPeerInput
                if (syncEv != null && target.isNotBlank()) {
                    ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, syncEv) }
                }
            }
        )

        // Tablero digital a ANCHO COMPLETO (muestra siempre la última jugada y soporta reproducción PGN)
        if (showBoard) {
            val displayPly = replayState.currentPly.coerceIn(0, matchState.moves.size)
            val curBoard = remember(matchState.moves, matchState.initialFen, displayPly) { matchState.boardAtPly(displayPly) }
            val curLastMove = remember(matchState.moves, matchState.initialFen, displayPly) { matchState.lastMoveAtPly(displayPly) }
            val hidePiecesNow = TwoPlayerMatchEngine.shouldHideBoardPieces(matchState, isReviewingHistory = replayState.isReviewing)
            val effectiveFlipped = com.chessvoice.core.data.SameDeviceBoardOrientationPolicy.resolveBoardFlipped(
                sameDeviceEnabled = LiveMirrorSessionConfigState.sameDeviceEnabled,
                mode = LiveMirrorSessionConfigState.sameDeviceOrientation,
                sideToMove = matchState.sideToMove,
                manualFlipped = boardFlipped
            )
            val rotateTop180 = LiveMirrorSessionConfigState.isOfflineSameDevice &&
                LiveMirrorSessionConfigState.sameDeviceOrientation == com.chessvoice.core.data.SameDeviceOrientationMode.FACE_TO_FACE
            if (rotateTop180) {
                val topCol = com.chessvoice.core.data.SameDeviceBoardOrientationPolicy.resolveTopColor(effectiveFlipped)
                val topIsWhite = topCol == ChessColor.WHITE
                FaceToFacePlayerClockBar(
                    color = topCol,
                    playerName = if (topIsWhite) matchState.whiteName else matchState.blackName,
                    remainingMs = if (topIsWhite) sharedClock.whiteRemainingMs else sharedClock.blackRemainingMs,
                    isActiveClock = sharedClock.phase == com.chessvoice.core.chess.ClockPhase.RUNNING &&
                        ((topIsWhite && sharedClock.activeSide == com.chessvoice.core.chess.ClockSide.WHITE) ||
                            (!topIsWhite && sharedClock.activeSide == com.chessvoice.core.chess.ClockSide.BLACK)),
                    isSideToMove = matchState.sideToMove == topCol,
                    rotationDegrees = 180f,
                    onTapSwitchTurn = switchClockTurnManually
                )
            }
            ChessBoardView(
                board = curBoard,
                palette = preferences.toBoardPalette(),
                pieceSet = preferences.pieceSet,
                flipped = effectiveFlipped,
                selectedSquare = if (replayState.isReviewing) null else selectedSquare,
                legalTargets = if (replayState.isReviewing) emptySet() else legalTargets,
                lastMove = if (hidePiecesNow) null else curLastMove,
                showCoordinates = preferences.showCoordinates,
                showLegalHints = !hidePiecesNow && !replayState.isReviewing,
                hidePieces = hidePiecesNow,
                rotateTopPieces180 = rotateTop180,
                enabled = !matchState.isFinished && !replayState.isReviewing,
                edgeToEdge = true,
                onSquareClick = { tapped ->
                    if (replayState.isReviewing || matchState.isFinished) return@ChessBoardView
                    when (val tapOut = TwoPlayerMatchEngine.handleSquareTap(matchState, sharedClock, selectedSquare, tapped, SystemClock.elapsedRealtime())) {
                        is TwoPlayerSquareTapOutcome.Selected -> {
                            selectedSquare = tapOut.square
                            legalTargets = tapOut.legalTargets
                        }
                        is TwoPlayerSquareTapOutcome.Deselected -> {
                            selectedSquare = null
                            legalTargets = emptySet()
                        }
                        is TwoPlayerSquareTapOutcome.MoveOutcome -> {
                            selectedSquare = null
                            legalTargets = emptySet()
                            handleApplyOutcome(tapOut.outcome, curBoard)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            if (rotateTop180) {
                val botCol = com.chessvoice.core.data.SameDeviceBoardOrientationPolicy.resolveBottomColor(effectiveFlipped)
                val botIsWhite = botCol == ChessColor.WHITE
                FaceToFacePlayerClockBar(
                    color = botCol,
                    playerName = if (botIsWhite) matchState.whiteName else matchState.blackName,
                    remainingMs = if (botIsWhite) sharedClock.whiteRemainingMs else sharedClock.blackRemainingMs,
                    isActiveClock = sharedClock.phase == com.chessvoice.core.chess.ClockPhase.RUNNING &&
                        ((botIsWhite && sharedClock.activeSide == com.chessvoice.core.chess.ClockSide.WHITE) ||
                            (!botIsWhite && sharedClock.activeSide == com.chessvoice.core.chess.ClockSide.BLACK)),
                    isSideToMove = matchState.sideToMove == botCol,
                    rotationDegrees = 0f,
                    onTapSwitchTurn = switchClockTurnManually
                )
            }
        }

        if (matchState.moves.isNotEmpty()) {
            AnnotationReplayBar(
                replayState = replayState,
                onStart = { stopMicAndInvalidate(); replayState = replayState.stepStart() },
                onBack = { stopMicAndInvalidate(); replayState = replayState.stepBack() },
                onTogglePlay = { stopMicAndInvalidate(); replayState = replayState.togglePlay() },
                onForward = { stopMicAndInvalidate(); replayState = replayState.stepForward() },
                onEnd = { replayState = replayState.stepEnd() }
            )
        }

        // Control compacto de voz (solo en modo Voz; en Tablero cada toque aplica directo sin paso de anotar)
        if (isVoiceMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onMicClick,
                    enabled = !micBlockedByTts && !matchState.isFinished && !replayState.isReviewing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (micBlockedByTts) ChessVoiceColors.SurfaceElevated else ChessVoiceColors.AccentEmerald
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Icon(
                        imageVector = if (micBlockedByTts) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "Dictar jugada",
                        tint = if (micBlockedByTts) ChessVoiceColors.TextSecondary else ChessVoiceColors.OnEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (micBlockedByTts) "Mic pausado" else "Dictar",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (micBlockedByTts) ChessVoiceColors.TextSecondary else ChessVoiceColors.OnEmerald
                    )
                }
                if (lastRecognizedText.isNotBlank()) {
                    Text(
                        text = "«$lastRecognizedText»",
                        fontSize = 11.sp,
                        color = ChessVoiceColors.AccentCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        bannerText?.let { msg ->
            Surface(
                color = if (matchState.lastIsError) ChessVoiceColors.ErrorCoral.copy(alpha = 0.18f) else ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(msg, fontSize = 11.sp, color = ChessVoiceColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }

        // Chips de desambiguación de 1 toque
        if (pendingDisambiguation.isNotEmpty()) {
            Surface(
                color = ChessVoiceColors.AccentBlueSoft,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, ChessVoiceColors.AccentBlue, RoundedCornerShape(10.dp))
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Elige jugada para «$disambiguationLabel»:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextPrimary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val boardBefore = matchState.currentBoard
                        pendingDisambiguation.forEach { cand ->
                            Button(
                                onClick = {
                                    handleApplyOutcome(TwoPlayerMatchEngine.applyResolvedMove(matchState, sharedClock, boardBefore, cand, SystemClock.elapsedRealtime()), boardBefore)
                                },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) { Text(ChessMoveSpeechFormatter.formatDisambiguationChipLabel(boardBefore, cand), fontSize = 11.sp) }
                        }
                    }
                }
            }
        }

        if (matchState.clockSwitchMode == ClockSwitchMode.MANUAL_TAP) {
            Button(
                onClick = switchClockTurnManually,
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(34.dp)
            ) {
                Text("Cambiar turno de reloj manualmente", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        TwoPlayerActionFooter(
            matchState = matchState,
            rematchStatus = rematchStatus,
            onUndo = {
                matchState = TwoPlayerMatchEngine.undoLastMove(matchState)
                selectedSquare = null
                legalTargets = emptySet()
                bannerText = matchState.lastFeedback
            },
            onEditLast = {
                val last = matchState.moves.lastOrNull() ?: return@TwoPlayerActionFooter
                editMoveText = last.san; editMoveNote = last.note; editingEntry = last
            },
            onSelectResult = { r ->
                matchState = TwoPlayerMatchEngine.closeWithResult(matchState, r)
                onSharedClockChange(sharedClock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
                bannerText = matchState.lastFeedback
            },
            onResignClick = {
                stopMicAndInvalidate()
                showResignConfirm = true
            },
            onRematchClick = { performRematchAction() },
            onSavePgn = {
                onSaveToLibrary(TwoPlayerMatchEngine.toSavedGameRecord(matchState, sharedClock))
                bannerText = "Partida guardada en Historial."
            },
            onOpenAnalysis = {
                onSaveAndOpenAnalysis(TwoPlayerMatchEngine.toSavedGameRecord(matchState, sharedClock))
            }
        )

        // Planilla numerada al fondo (`AUT-59`): chips estables sin re-layout previo del banner
        TwoPlayerScoresheetCard(
            context = context,
            matchState = matchState,
            sharedClockLabel = sharedClock.preset.label,
            replayState = replayState,
            onJumpToPly = { ply ->
                stopMicAndInvalidate()
                replayState = replayState.jumpTo(ply)
            },
            onPgnCopied = { }
        )
        Spacer(modifier = Modifier.height(6.dp))
    }
}

private fun triggerTwoPlayerHaptic(context: Context, illegal: Boolean, enabled: Boolean) {
    if (!enabled) return
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            if (illegal) {
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 60L, 50L, 90L), -1))
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(70L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}
