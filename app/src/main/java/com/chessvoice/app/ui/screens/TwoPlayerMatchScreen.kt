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
    var showAdvancedDiagnostics by remember { mutableStateOf(false) }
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

    // Estado multi-enlace LAN / Internet / Lichess (cero Bluetooth, cero tokens en APK, sin código obligatorio)
    val challengeCoordinator = remember { TwoPlayerChallengeCoordinator() }
    var pairingInfo by remember { mutableStateOf(challengeCoordinator.pairingInfo) }
    var challengeStatus by remember { mutableStateOf(MatchChallengeStatus.IDLE) }
    var pendingChallenge by remember { mutableStateOf<PendingChallenge?>(null) }
    var linkedPeerName by remember { mutableStateOf("") }
    var discoveredPeers by remember { mutableStateOf<List<DiscoveredLanPeer>>(emptyList()) }
    var peerSearchQuery by remember { mutableStateOf("") }
    var transportMode by remember { mutableStateOf(MatchTransportMode.AUTO) }
    var deviceRole by remember { mutableStateOf(MatchDeviceRole.PLAYER) }
    var linkStatus by remember { mutableStateOf(MatchActiveLinkStatus.LOCAL) }
    var lanPeerInput by remember { mutableStateOf("") }
    var relayUrlInput by remember { mutableStateOf("") }
    var joinCodeInput by remember { mutableStateOf("") }
    var lastSyncLabel by remember { mutableStateOf("") }
    var multiLinkHint by remember { mutableStateOf<String?>(null) }

    val eventJournal = remember(pairingInfo.sessionId) {
        MatchEventJournal(pairingInfo.sessionId, pairingInfo.round, pairingInfo.board)
    }
    val broadcastOutbox = remember(pairingInfo.sessionId) { BroadcastOutbox() }
    var outboxPendingCount by remember(pairingInfo.sessionId) { mutableIntStateOf(0) }
    var linkConflictCount by remember(pairingInfo.sessionId) { mutableIntStateOf(0) }

    val latestMatchState by rememberUpdatedState(matchState)
    val latestSharedClock by rememberUpdatedState(sharedClock)
    val latestEventJournal by rememberUpdatedState(eventJournal)
    val latestOutbox by rememberUpdatedState(broadcastOutbox)
    val latestLocalName by rememberUpdatedState(localDisplayName.ifBlank { "Jugador" })
    val latestTransportMode by rememberUpdatedState(transportMode)
    val latestTtsSpeakingOrBlocked by rememberUpdatedState(
        voiceState.pipelineState == VoicePipelineState.SPEAKING_TTS || localEchoBlocking
    )

    fun markSyncedNow() {
        lastSyncLabel = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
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
        pairingInfo = result.newPairingInfo
        challengeStatus = MatchChallengeStatus.IDLE
        pendingChallenge = null
        linkedPeerName = ""
        lanPeerInput = ""
        linkStatus = MatchActiveLinkStatus.LOCAL
        outboxPendingCount = 0
        linkConflictCount = 0
        lastSyncLabel = ""
        matchState = latestMatchState.copy(localSide = LocalPlayerSide.BOTH)
        selectedSquare = null
        legalTargets = emptySet()
        bannerText = reasonMsg ?: "Desvinculado. Sincronización detenida."
        multiLinkHint = "Listo para desafiar a otro jugador sin código."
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
                        challengeStatus = challengeCoordinator.status
                        pendingChallenge = challengeCoordinator.pendingChallenge
                        bannerText = decision.messageEs
                        multiLinkHint = decision.messageEs
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_CHALLENGE_ACCEPT,
                    MatchSyncEvent.EVENT_TYPE_CHALLENGE_REJECT,
                    MatchSyncEvent.EVENT_TYPE_CHALLENGE_BUSY -> {
                        val decision = challengeCoordinator.onChallengeResponse(incoming)
                        challengeStatus = challengeCoordinator.status
                        pendingChallenge = challengeCoordinator.pendingChallenge
                        if (decision.status == MatchChallengeStatus.ACCEPTED && decision.acceptedSessionId != null) {
                            val sid = decision.acceptedSessionId!!
                            pairingInfo = challengeCoordinator.pairingInfo.copy(
                                sessionId = sid,
                                shortCode = sid.substringAfterLast('_', pairingInfo.shortCode).take(8),
                                transportMode = latestTransportMode,
                                hostHint = decision.peerEndpoint.orEmpty()
                            )
                            lanPeerInput = decision.peerEndpoint.orEmpty()
                            linkedPeerName = decision.peerDisplayName.orEmpty()
                            val mySide = LocalPlayerSide.entries.firstOrNull { it.name == decision.assignedLocalSideName } ?: LocalPlayerSide.WHITE
                            matchState = latestMatchState.copy(localSide = mySide, lastFeedback = decision.messageEs, lastIsError = false)
                            if (mySide == LocalPlayerSide.BLACK) boardFlipped = true
                            else if (mySide == LocalPlayerSide.WHITE) boardFlipped = false
                            linkStatus = MatchActiveLinkStatus.WIFI_LAN
                            markSyncedNow()
                        } else if (decision.status == MatchChallengeStatus.REJECTED || decision.status == MatchChallengeStatus.BUSY) {
                            lanPeerInput = ""
                            linkStatus = MatchActiveLinkStatus.LOCAL
                        }
                        bannerText = decision.messageEs
                        multiLinkHint = decision.messageEs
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
                        linkStatus = MatchActiveLinkStatus.WIFI_LAN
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
                        pairingInfo = challengeCoordinator.pairingInfo
                        rematchStatus = MatchRematchStatus.IDLE
                        incomingRematchFrom = ""
                        val nextState = TwoPlayerMatchEngine.startRematchSwapColors(latestMatchState)
                        matchState = nextState
                        onSharedClockChange(latestSharedClock.reset())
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
                        linkStatus = MatchActiveLinkStatus.WIFI_LAN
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
                    linkStatus = MatchActiveLinkStatus.WIFI_LAN
                    markSyncedNow()
                    bannerText = matchState.lastFeedback
                    return@launch
                }
                if (incoming.eventType == MatchSyncEvent.EVENT_TYPE_RESET) {
                    stopMicAndInvalidate()
                    journalNow.resetSession()
                    outboxNow.clearSession()
                    matchState = TwoPlayerMatchEngine.resetMatch(latestMatchState)
                    onSharedClockChange(latestSharedClock.reset())
                    selectedSquare = null
                    legalTargets = emptySet()
                    pendingPromotions = emptyList()
                    pendingDisambiguation = emptyList()
                    disambiguationLabel = ""
                    moveInput = ""
                    outboxPendingCount = 0
                    linkConflictCount = 0
                    linkStatus = MatchActiveLinkStatus.WIFI_LAN
                    markSyncedNow()
                    bannerText = "Partida reiniciada desde el celular par."
                    return@launch
                }
                val res = journalNow.ingest(incoming)
                linkConflictCount = journalNow.discrepancyCount()
                linkStatus = MatchActiveLinkStatus.WIFI_LAN
                markSyncedNow()
                if (res.duplicate) return@launch
                if (res.conflictDetected) {
                    matchState = TwoPlayerMatchEngine.toggleMoveFlag(latestMatchState, incoming.ply, res.event.discrepancyReason)
                    multiLinkHint = res.event.discrepancyReason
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
                discoveredPeers = peers
            }
        }
    }
    LaunchedEffect(localDisplayName, localAccountHash, linkStatus, challengeStatus) {
        discoveryService.localDisplayName = localDisplayName.ifBlank { "Jugador" }
        discoveryService.localAccountHash = localAccountHash
        discoveryService.localBusy = linkStatus == MatchActiveLinkStatus.WIFI_LAN || challengeStatus == MatchChallengeStatus.PENDING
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

    DisposableEffect(lanAdapter, discoveryService) {
        lanAdapter.startListener()
        discoveryService.start()
        onDispose {
            discoveryService.close()
            lanAdapter.close()
        }
    }

    fun sendChallengeToPeer(peer: DiscoveredLanPeer) {
        val localIp = LanPeerDiscoveryService.localSiteIpv4()
        val localEp = if (localIp.isBlank()) "" else "$localIp:${LanWifiTransportAdapter.DEFAULT_PORT}"
        val inviteEv = challengeCoordinator.startOutgoingChallenge(
            peer = peer,
            senderDisplayName = latestLocalName,
            senderEndpoint = localEp,
            challengerSide = "WHITE",
            round = pairingInfo.round,
            board = pairingInfo.board
        )
        pairingInfo = challengeCoordinator.pairingInfo
        challengeStatus = challengeCoordinator.status
        pendingChallenge = challengeCoordinator.pendingChallenge
        linkStatus = MatchActiveLinkStatus.RECONNECTING
        multiLinkHint = "Desafío enviado a ${peer.safeDisplayName} (Pendiente)…"
        bannerText = multiLinkHint
        ioScope.launch(Dispatchers.IO) {
            val sent = lanAdapter.sendDirect(peer.endpoint, inviteEv)
            if (!sent) {
                withContext(Dispatchers.Main) {
                    if (challengeCoordinator.status == MatchChallengeStatus.PENDING) {
                        challengeStatus = MatchChallengeStatus.IDLE
                        linkStatus = MatchActiveLinkStatus.LOCAL
                        multiLinkHint = "No se pudo contactar a ${peer.safeDisplayName} en LAN."
                        bannerText = multiLinkHint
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
        (pendingChallenge?.incoming == true && pendingChallenge?.status == MatchChallengeStatus.PENDING)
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
        bannerText = resigned.lastFeedback
        if (lanPeerInput.isNotBlank()) {
            val ev = MatchSyncEvent(
                seq = 0L,
                sessionId = pairingInfo.sessionId,
                round = pairingInfo.round,
                board = pairingInfo.board,
                moveSan = resigningSide.name,
                moveUci = "",
                ply = matchState.moves.size,
                whiteClockMs = sharedClock.whiteRemainingMs,
                blackClockMs = sharedClock.blackRemainingMs,
                senderRole = deviceRole,
                eventType = MatchSyncEvent.EVENT_TYPE_RESIGN
            )
            val target = lanPeerInput
            ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, ev) }
        }
    }

    fun performRematchAction() {
        stopMicAndInvalidate()
        if (linkStatus == MatchActiveLinkStatus.WIFI_LAN && lanPeerInput.isNotBlank()) {
            val ev = challengeCoordinator.startRematchRequest(latestLocalName)
            rematchStatus = MatchRematchStatus.PENDING_OUTGOING
            bannerText = "Solicitud de revancha enviada al par…"
            val target = lanPeerInput
            ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, ev) }
        } else {
            val nextState = TwoPlayerMatchEngine.startRematchSwapColors(matchState)
            eventJournal.resetSession()
            broadcastOutbox.clearSession()
            matchState = nextState
            onSharedClockChange(sharedClock.reset())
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
        lanAdapter.peerEndpoint = lanPeerInput
        relayAdapter.relayBaseUrl = relayUrlInput
        relayAdapter.role = deviceRole
        val reqMode = transportMode
        val curRole = deviceRole
        val curRelayUrl = relayUrlInput
        val hasTarget = lanPeerInput.isNotBlank() || (curRole == MatchDeviceRole.ARBITER_BROADCASTER && LichessRelayContract.isValidRelayUrl(curRelayUrl))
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
                linkStatus = route.status
                outboxPendingCount = broadcastOutbox.pendingCount()
                if (!route.queuedForOutbox) markSyncedNow()
                multiLinkHint = route.detailEs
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
                sessionId = pairingInfo.sessionId,
                round = pairingInfo.round,
                board = pairingInfo.board,
                moveSan = side.name,
                moveUci = "",
                ply = 0,
                whiteClockMs = sharedClock.whiteRemainingMs,
                blackClockMs = sharedClock.blackRemainingMs,
                clockSwitchMode = matchState.clockSwitchMode.name,
                senderRole = deviceRole,
                eventType = MatchSyncEvent.EVENT_TYPE_SIDE_ASSIGNMENT
            )
            dispatchEventAsync(sideEv, pgnSnap = "", requireSend = false)
        }
    }

    fun performResetMatch() {
        val resetSeq = eventJournal.nextLocalSeq()
        val resetClock = sharedClock.reset()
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
        bannerText = "Nueva partida iniciada."

        val resetEv = MatchSyncEvent(
            seq = resetSeq,
            sessionId = pairingInfo.sessionId,
            round = pairingInfo.round,
            board = pairingInfo.board,
            moveSan = "RESET",
            moveUci = "",
            ply = 0,
            whiteClockMs = resetClock.whiteRemainingMs,
            blackClockMs = resetClock.blackRemainingMs,
            clockSwitchMode = matchState.clockSwitchMode.name,
            senderRole = deviceRole,
            eventType = MatchSyncEvent.EVENT_TYPE_RESET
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
                if (outcome.clockSwitched) {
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
                        sessionId = pairingInfo.sessionId,
                        round = pairingInfo.round,
                        board = pairingInfo.board,
                        moveSan = lastMove.san,
                        moveUci = lastMove.uci,
                        ply = lastMove.ply,
                        whiteClockMs = outcome.clock.whiteRemainingMs,
                        blackClockMs = outcome.clock.blackRemainingMs,
                        clockSwitchMode = outcome.state.clockSwitchMode.name,
                        senderRole = deviceRole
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
            when (VoiceGameControlParser.parse(t, pendingResignConfirmation = showResignConfirm)) {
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
                        pairingInfo = nextPairing
                        rematchStatus = MatchRematchStatus.IDLE
                        incomingRematchFrom = ""
                        val nextState = TwoPlayerMatchEngine.startRematchSwapColors(latestMatchState)
                        matchState = nextState
                        onSharedClockChange(latestSharedClock.reset())
                        if (nextState.localSide == LocalPlayerSide.BLACK) boardFlipped = true
                        else if (nextState.localSide == LocalPlayerSide.WHITE) boardFlipped = false
                        selectedSquare = null
                        legalTargets = emptySet()
                        moveInput = ""
                        outboxPendingCount = 0
                        linkConflictCount = 0
                        bannerText = nextState.lastFeedback
                        val target = lanPeerInput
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
                    val target = lanPeerInput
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

    pendingChallenge?.takeIf { it.incoming && it.status == MatchChallengeStatus.PENDING }?.let { incomingCh ->
        AlertDialog(
            onDismissRequest = { },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Desafío recibido", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${incomingCh.peerDisplayName} te desafía a una partida de 2 jugadores por Wi-Fi/LAN. No necesitas escribir ningún código.",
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
                            pairingInfo = challengeCoordinator.pairingInfo.copy(
                                sessionId = sid,
                                transportMode = transportMode,
                                hostHint = decision.peerEndpoint.orEmpty()
                            )
                            lanPeerInput = decision.peerEndpoint.orEmpty()
                            linkedPeerName = decision.peerDisplayName.orEmpty()
                            challengeStatus = MatchChallengeStatus.ACCEPTED
                            pendingChallenge = challengeCoordinator.pendingChallenge
                            val mySide = LocalPlayerSide.entries.firstOrNull { it.name == decision.assignedLocalSideName } ?: LocalPlayerSide.BLACK
                            matchState = latestMatchState.copy(localSide = mySide, lastFeedback = decision.messageEs, lastIsError = false)
                            if (mySide == LocalPlayerSide.BLACK) boardFlipped = true
                            else if (mySide == LocalPlayerSide.WHITE) boardFlipped = false
                            linkStatus = MatchActiveLinkStatus.WIFI_LAN
                            markSyncedNow()
                            bannerText = decision.messageEs
                            multiLinkHint = decision.messageEs
                            decision.replyEvent?.let { reply ->
                                val ep = decision.peerEndpoint.orEmpty()
                                ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(ep, reply) }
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
                        challengeStatus = MatchChallengeStatus.IDLE
                        pendingChallenge = null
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
                        challengeStatus = MatchChallengeStatus.IDLE
                        pendingChallenge = null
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
        AlertDialog(
            onDismissRequest = { showTableModal = false },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Opciones de mesa", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Modo de cambio de reloj:", fontSize = 11.5.sp, color = ChessVoiceColors.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        ClockSwitchMode.entries.forEach { mode ->
                            val sel = matchState.clockSwitchMode == mode
                            Surface(
                                color = if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                                    .clickable {
                                        matchState = matchState.copy(clockSwitchMode = mode)
                                        bannerText = "Modo de reloj: ${mode.labelEs}"
                                    }
                            ) {
                                Text(
                                    text = if (mode == ClockSwitchMode.AUTO_ON_VOICE_MOVE) "Auto" else "Manual",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = if (sel) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                                    modifier = Modifier.padding(vertical = 7.dp)
                                )
                            }
                        }
                    }

                    Text("Sensibilidad / ruido en mesa (Voz):", fontSize = 11.5.sp, color = ChessVoiceColors.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                        TableVoiceSensitivity.entries.forEach { sens ->
                            val sel = matchState.voiceSensitivity == sens
                            Surface(
                                color = if (sel) ChessVoiceColors.AccentCyan.copy(alpha = 0.24f) else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, if (sel) ChessVoiceColors.AccentCyan else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                                    .clickable { matchState = matchState.copy(voiceSensitivity = sens) }
                            ) {
                                Text(
                                    text = sens.labelEs,
                                    fontSize = 10.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    color = if (sel) ChessVoiceColors.AccentCyan else ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val nextReveal = !matchState.revealBoardOnGameOver
                            matchState = matchState.copy(revealBoardOnGameOver = nextReveal)
                            bannerText = if (nextReveal) "A ciegas: revelará el tablero al terminar." else "A ciegas estricto: tablero oculto al terminar."
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            if (matchState.revealBoardOnGameOver) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (matchState.revealBoardOnGameOver) "Revelar al terminar: Sí" else "Revelar al terminar: Estricto",
                            fontSize = 12.sp
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val nextAuto = !matchState.autoMicOnTurn
                            matchState = matchState.copy(autoMicOnTurn = nextAuto)
                            if (!nextAuto) stopMicAndInvalidate()
                            bannerText = if (nextAuto) "Auto-mic por turno activado." else "Auto-mic desactivado (solo botón manual)."
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            if (matchState.autoMicOnTurn) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (matchState.autoMicOnTurn) "Auto-mic por turno: Activado" else "Auto-mic por turno: Manual", fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            val nextEnabled = !matchState.clockSoundEnabled
                            matchState = matchState.copy(clockSoundEnabled = nextEnabled)
                            bannerText = if (nextEnabled) "Sonido de reloj activado." else "Sonido de reloj silenciado."
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            if (matchState.clockSoundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (matchState.clockSoundEnabled) "Sonido de reloj: Activado" else "Sonido de reloj: Silenciado", fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { voiceEchoEnabled = !voiceEchoEnabled },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            if (voiceEchoEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (voiceEchoEnabled) "Eco TTS: Activado" else "Eco TTS: Silenciado", fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            showTableModal = false
                            draftWhite = matchState.whiteName
                            draftBlack = matchState.blackName
                            draftEvent = matchState.eventName
                            showHeadersDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Editar cabeceras PGN (${matchState.whiteName} vs ${matchState.blackName})", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTableModal = false }) {
                    Text("Listo", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold)
                }
            }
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
        val qrPayload = pairingInfo.copy(transportMode = transportMode, hostHint = lanPeerInput.trim()).toQrPayload()
        val isLichess = relayUrlInput.contains("lichess", ignoreCase = true)
        val filteredPeers = MatchPeerDiscoveryCodec.findMatchingPeers(discoveredPeers, peerSearchQuery)
        val canUnlink = linkStatus != MatchActiveLinkStatus.LOCAL || lanPeerInput.isNotBlank() || pendingChallenge != null
        AlertDialog(
            onDismissRequest = { showMultiLinkDialog = false },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Desafiar y enlazar (LAN / Internet)", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Estado principal + botón Desvincular
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatTwoPhoneConnectionBadge(linkStatus, outboxPendingCount, lastSyncLabel, isLichess),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (linkStatus == MatchActiveLinkStatus.WIFI_LAN || linkStatus == MatchActiveLinkStatus.RELAY_LIVE) {
                                    ChessVoiceColors.AccentEmerald
                                } else {
                                    ChessVoiceColors.AccentGold
                                }
                            )
                            if (challengeStatus != MatchChallengeStatus.IDLE || linkedPeerName.isNotBlank()) {
                                Text(
                                    text = if (linkedPeerName.isNotBlank()) "Par: $linkedPeerName · ${challengeStatus.labelEs}" else "Estado desafío: ${challengeStatus.labelEs}",
                                    fontSize = 10.sp,
                                    color = ChessVoiceColors.TextSecondary
                                )
                            }
                        }
                        if (canUnlink) {
                            OutlinedButton(
                                onClick = { requestUnlinkWithConfirm() },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("Desvincular", fontSize = 10.5.sp, color = ChessVoiceColors.ErrorCoral, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Flujo primario SIN código obligatorio: buscar por cuenta/correo y desafiar
                    OutlinedTextField(
                        value = peerSearchQuery,
                        onValueChange = { peerSearchQuery = it },
                        label = { Text("Buscar por cuenta o correo", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Conectados en Wi-Fi / LAN (${filteredPeers.size}):",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary
                    )
                    if (filteredPeers.isEmpty()) {
                        Surface(color = ChessVoiceColors.SurfaceElevated, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Buscando celulares en tu Wi-Fi o Hotspot local… Abre «2 jugadores» en el otro equipo (sin internet ni código).",
                                fontSize = 10.5.sp,
                                color = ChessVoiceColors.TextSecondary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    } else {
                        filteredPeers.take(6).forEach { peer ->
                            Surface(
                                color = ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(peer.safeDisplayName, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${peer.hostOnly}${if (peer.busy) " · Ocupado" else " · Disponible"}",
                                            fontSize = 9.5.sp,
                                            color = if (peer.busy) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald
                                        )
                                    }
                                    Button(
                                        onClick = { sendChallengeToPeer(peer) },
                                        enabled = !peer.busy,
                                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text("Desafiar", fontSize = 10.5.sp, color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Fix 720 px: FlowRow evita recorte del 3.er chip (Internet / Lichess)
                    Text("Canal de transporte (sin Bluetooth):", fontSize = 11.sp, color = ChessVoiceColors.TextSecondary)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        MatchTransportMode.entries.forEach { mode ->
                            val sel = transportMode == mode
                            Surface(
                                color = if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .border(1.dp, if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                                    .clickable {
                                        transportMode = mode
                                        pairingInfo = pairingInfo.copy(transportMode = mode)
                                        multiLinkHint = "Canal seleccionado: ${mode.labelEs}"
                                    }
                            ) {
                                Text(
                                    text = mode.labelEs,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    Text("Tu bando en mesa (se sincroniza con el par):", fontSize = 11.sp, color = ChessVoiceColors.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                        LocalPlayerSide.entries.forEach { side ->
                            val sel = matchState.localSide == side
                            Surface(
                                color = if (sel) ChessVoiceColors.AccentGold else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, if (sel) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                                    .clickable { assignLocalSide(side, notifyPeer = true) }
                            ) {
                                Text(
                                    text = if (side == LocalPlayerSide.BOTH) "Ambos" else side.labelEs,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = if (sel) Color(0xFF1A1E20) else ChessVoiceColors.TextSecondary,
                                    modifier = Modifier.padding(vertical = 5.dp)
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { assignLocalSide(TwoPlayerMatchEngine.swapLocalSide(matchState).localSide, notifyPeer = true) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Cambiar colores (Blancas ↔ Negras)", fontSize = 11.sp) }

                    Text("Rol de este celular:", fontSize = 11.sp, color = ChessVoiceColors.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        MatchDeviceRole.entries.forEach { role ->
                            val sel = deviceRole == role
                            Surface(
                                color = if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                                    .clickable { deviceRole = role }
                            ) {
                                Text(
                                    text = role.labelEs,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) Color.White else ChessVoiceColors.TextSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 5.dp)
                                )
                            }
                        }
                    }
                    if (deviceRole == MatchDeviceRole.ARBITER_BROADCASTER) {
                        OutlinedTextField(
                            value = relayUrlInput,
                            onValueChange = { relayUrlInput = it },
                            label = { Text("URL Relay / Lichess Broadcast (HTTPS, sin token)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    multiLinkHint?.let { Text(it, fontSize = 10.5.sp, color = ChessVoiceColors.TextSecondary) }
                    val conflicts = eventJournal.allConflicts()
                    if (conflicts.isNotEmpty()) {
                        Text("Resolver conflictos ⚑:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.ErrorCoral)
                        conflicts.take(3).forEach { c ->
                            val primary = eventJournal.orderedEvents().firstOrNull { it.seq == c.seq }
                            Surface(color = ChessVoiceColors.SurfaceElevated, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(c.discrepancyReason, fontSize = 10.sp, color = ChessVoiceColors.AccentGold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        if (primary != null) {
                                            OutlinedButton(
                                                onClick = {
                                                    eventJournal.resolveConflict(c.seq, primary.moveSan, primary.moveUci)
                                                    linkConflictCount = eventJournal.discrepancyCount()
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) { Text("Usar ${primary.moveSan}", fontSize = 10.sp) }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                eventJournal.resolveConflict(c.seq, c.moveSan, c.moveUci)
                                                linkConflictCount = eventJournal.discrepancyCount()
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) { Text("Usar ${c.moveSan}", fontSize = 10.sp) }
                                    }
                                }
                            }
                        }
                    }

                    // Nota breve de uso sin internet (Hotspot LAN, sin Bluetooth)
                    Surface(
                        color = ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Hotspot sin internet: activa Zona Wi-Fi en un celular y conecta el otro a esa red. UDP 48788 y TCP 48787 funcionan offline (sin Bluetooth).",
                            fontSize = 10.sp,
                            color = ChessVoiceColors.TextSecondary,
                            modifier = Modifier.padding(8.dp)
                        )
                    }

                    // Sección secundaria/diagnóstico (el código ya NO es obligatorio para unirse)
                    Surface(
                        color = ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdvancedDiagnostics = !showAdvancedDiagnostics }
                    ) {
                        Text(
                            text = if (showAdvancedDiagnostics) "Avanzado / Diagnóstico ▾" else "Avanzado / Diagnóstico ▸",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ChessVoiceColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    if (showAdvancedDiagnostics) {
                        Text(
                            text = "ID sesión (diagnóstico): ${pairingInfo.shortCode} · R${pairingInfo.round} · M${pairingInfo.board}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                        OutlinedTextField(
                            value = lanPeerInput,
                            onValueChange = { lanPeerInput = it },
                            label = { Text("IP:puerto manual (opcional)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = { joinCodeInput = it },
                            label = { Text("Código o URI QR (opcional)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cb?.setPrimaryClip(ClipData.newPlainText("QR Mesa Reyes", qrPayload))
                                    bannerText = "URI QR copiado (${pairingInfo.shortCode})."
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("Copiar QR", fontSize = 11.sp) }
                            OutlinedButton(
                                onClick = {
                                    val parsed = MatchPairingInfo.parseQrPayload(joinCodeInput)
                                    if (parsed != null) {
                                        pairingInfo = parsed
                                        transportMode = parsed.transportMode
                                        if (parsed.hostHint.isNotBlank()) lanPeerInput = parsed.hostHint
                                        joinCodeInput = ""
                                        linkStatus = MatchActiveLinkStatus.RECONNECTING
                                        bannerText = "Sesión vinculada manualmente (R${parsed.round}/M${parsed.board})."
                                    } else {
                                        bannerText = "Código o URI QR no válido."
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("Vincular", fontSize = 11.sp) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMultiLinkDialog = false }) { Text("Listo", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold) }
            }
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
    val isLichess = relayUrlInput.contains("lichess", ignoreCase = true)
    val connectionBadge = formatTwoPhoneConnectionBadge(linkStatus, outboxPendingCount, lastSyncLabel, isLichess)
    val switchClockTurnManually: () -> Unit = {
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
                Text("2 jugadores", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextPrimary, maxLines = 1)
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

        // Badge explícito de conexión de los 2 celulares + acceso Enlace / QR
        Surface(
            color = if (linkStatus == MatchActiveLinkStatus.WIFI_LAN || linkStatus == MatchActiveLinkStatus.RELAY_LIVE) {
                ChessVoiceColors.AccentEmeraldSoft
            } else {
                ChessVoiceColors.SurfaceElevated
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (linkStatus == MatchActiveLinkStatus.WIFI_LAN || linkStatus == MatchActiveLinkStatus.RELAY_LIVE) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                    RoundedCornerShape(10.dp)
                )
                .clickable { showMultiLinkDialog = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.QrCode2, contentDescription = "Enlace QR", tint = ChessVoiceColors.AccentCyan, modifier = Modifier.size(15.dp))
                    Text(
                        text = "$connectionBadge${if (linkConflictCount > 0) " · ⚑$linkConflictCount" else ""}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (linkStatus == MatchActiveLinkStatus.RECONNECTING) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (linkStatus == MatchActiveLinkStatus.WIFI_LAN || linkStatus == MatchActiveLinkStatus.RELAY_LIVE || lanPeerInput.isNotBlank()) {
                        Text(
                            text = "Desvincular",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.ErrorCoral,
                            modifier = Modifier.clickable { requestUnlinkWithConfirm() }
                        )
                    }
                    Text(
                        text = if (discoveredPeers.isNotEmpty() && linkStatus == MatchActiveLinkStatus.LOCAL) "Desafiar (${discoveredPeers.size})" else "Enlace / QR",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.AccentCyan
                    )
                }
            }
        }

        // Reloj compacto compartido
        OtbMiniClockStrip(
            clock = sharedClock,
            onOpenFullClock = onOpenFullClock,
            onTogglePause = { onSharedClockChange(sharedClock.togglePause(SystemClock.elapsedRealtime())) },
            onSwitchTurn = switchClockTurnManually
        )

        // Selector explícito: Voz | Anotar / Tablero | A ciegas (`AUT-32`)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            TwoPlayerInputMode.entries.forEach { mode ->
                val sel = matchState.inputMode == mode
                Surface(
                    color = if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                        .clickable {
                            matchState = matchState.copy(inputMode = mode)
                            bannerText = if (mode == TwoPlayerInputMode.VOICE) {
                                "Modo Voz activo: micrófono y eco TTS habilitados."
                            } else {
                                "Modo Anotar / Tablero activo: voz pausada para evitar duplicados."
                            }
                        }
                ) {
                    Text(
                        text = if (mode == TwoPlayerInputMode.VOICE) "Voz" else "Tablero",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = if (sel) Color.White else ChessVoiceColors.TextSecondary,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
            Surface(
                color = if (matchState.blindfoldEnabled) ChessVoiceColors.AccentGold else ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .border(1.dp, if (matchState.blindfoldEnabled) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                    .clickable {
                        val nextBlind = !matchState.blindfoldEnabled
                        matchState = matchState.copy(blindfoldEnabled = nextBlind)
                        if (nextBlind) {
                            selectedSquare = null
                            legalTargets = emptySet()
                            bannerText = "A ciegas activo: piezas ocultas localmente (la sincronización sigue igual)."
                        } else {
                            bannerText = "Tablero visible restaurado."
                        }
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = if (matchState.blindfoldEnabled) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "A ciegas",
                        tint = if (matchState.blindfoldEnabled) Color(0xFF1A1E20) else ChessVoiceColors.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "A ciegas",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (matchState.blindfoldEnabled) Color(0xFF1A1E20) else ChessVoiceColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Tablero digital a ANCHO COMPLETO (muestra siempre la última jugada y soporta reproducción PGN)
        if (showBoard) {
            val displayPly = replayState.currentPly.coerceIn(0, matchState.moves.size)
            val curBoard = remember(matchState.moves, matchState.initialFen, displayPly) { matchState.boardAtPly(displayPly) }
            val curLastMove = remember(matchState.moves, matchState.initialFen, displayPly) { matchState.lastMoveAtPly(displayPly) }
            val hidePiecesNow = TwoPlayerMatchEngine.shouldHideBoardPieces(matchState, isReviewingHistory = replayState.isReviewing)
            ChessBoardView(
                board = curBoard,
                palette = preferences.toBoardPalette(),
                pieceSet = preferences.pieceSet,
                flipped = boardFlipped,
                selectedSquare = if (replayState.isReviewing) null else selectedSquare,
                legalTargets = if (replayState.isReviewing) emptySet() else legalTargets,
                lastMove = if (hidePiecesNow) null else curLastMove,
                showCoordinates = preferences.showCoordinates,
                showLegalHints = !hidePiecesNow && !replayState.isReviewing,
                hidePieces = hidePiecesNow,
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

        // Barra de entrada compacta (muestra Mic solo cuando está activo modo Voz)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = moveInput,
                onValueChange = { moveInput = it },
                placeholder = {
                    Text(if (isVoiceMode) "Dicta o escribe jugada…" else "Anotar jugada (e4, Ce2, O-O)…", fontSize = 12.sp)
                },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            if (isVoiceMode) {
                IconButton(
                    onClick = onMicClick,
                    enabled = !micBlockedByTts,
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            if (micBlockedByTts) ChessVoiceColors.SurfaceElevated else ChessVoiceColors.AccentEmerald,
                            RoundedCornerShape(10.dp)
                        )
                ) {
                    Icon(
                        imageVector = if (micBlockedByTts) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "Dictar jugada",
                        tint = if (micBlockedByTts) ChessVoiceColors.TextSecondary else ChessVoiceColors.OnEmerald
                    )
                }
            }
            IconButton(
                onClick = {
                    if (matchState.isFinished || replayState.isReviewing) return@IconButton
                    val boardBefore = matchState.currentBoard
                    handleApplyOutcome(TwoPlayerMatchEngine.applyMoveInput(matchState, sharedClock, moveInput, SystemClock.elapsedRealtime()), boardBefore)
                },
                enabled = !matchState.isFinished && !replayState.isReviewing,
                modifier = Modifier
                    .size(44.dp)
                    .background(if (matchState.isFinished || replayState.isReviewing) ChessVoiceColors.SurfaceElevated else ChessVoiceColors.AccentBlue, RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Confirmar jugada", tint = Color.White)
            }
        }

        if (isVoiceMode && lastRecognizedText.isNotBlank()) {
            Text(
                text = "Reconocido: «$lastRecognizedText»${if (micBlockedByTts) " · Mic pausado (TTS)" else ""}",
                fontSize = 11.sp,
                color = ChessVoiceColors.AccentCyan
            )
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

        // Planilla numerada en vivo (tocar jugada para editar o marcar ⚑)
        Surface(
            color = ChessVoiceColors.Surface.copy(alpha = 0.94f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp, max = 220.dp)
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Planilla (${matchState.moves.size} semijug.)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.AccentGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (matchState.flaggedMoveCount > 0) {
                            Text("⚑ ${matchState.flaggedMoveCount}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.ErrorCoral)
                        }
                        Text(
                            text = "Copiar PGN",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentCyan,
                            modifier = Modifier.clickable {
                                val pgn = TwoPlayerMatchEngine.exportPgn(matchState, sharedClock.preset.label)
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cb?.setPrimaryClip(ClipData.newPlainText("PGN 2 jugadores", pgn))
                                bannerText = "PGN copiado al portapapeles."
                            }
                        )
                    }
                }
                if (matchState.moves.isEmpty()) {
                    Text("Sin jugadas todavía.", fontSize = 12.sp, color = ChessVoiceColors.TextSecondary)
                } else {
                    matchState.moves.chunked(2).forEach { pair ->
                        val w = pair[0]
                        val b = pair.getOrNull(1)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${w.moveNumber}.", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = ChessVoiceColors.TextSecondary)
                            val wActive = replayState.currentPly == w.ply
                            Surface(
                                color = when {
                                    wActive -> ChessVoiceColors.AccentBlueSoft
                                    w.flaggedForReview -> ChessVoiceColors.AccentGoldSoft
                                    else -> Color.Transparent
                                },
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.clickable {
                                    stopMicAndInvalidate()
                                    replayState = replayState.jumpTo(w.ply)
                                }
                            ) {
                                Text(
                                    "${w.san}${if (w.flaggedForReview) " ⚑" else ""}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    fontWeight = if (wActive) FontWeight.Bold else FontWeight.Normal,
                                    color = if (w.flaggedForReview) ChessVoiceColors.AccentGold else if (wActive) ChessVoiceColors.AccentCyan else ChessVoiceColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                            if (b != null) {
                                val bActive = replayState.currentPly == b.ply
                                Surface(
                                    color = when {
                                        bActive -> ChessVoiceColors.AccentBlueSoft
                                        b.flaggedForReview -> ChessVoiceColors.AccentGoldSoft
                                        else -> Color.Transparent
                                    },
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        stopMicAndInvalidate()
                                        replayState = replayState.jumpTo(b.ply)
                                    }
                                ) {
                                    Text(
                                        "${b.san}${if (b.flaggedForReview) " ⚑" else ""}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        fontWeight = if (bActive) FontWeight.Bold else FontWeight.Normal,
                                        color = if (b.flaggedForReview) ChessVoiceColors.AccentGold else if (bActive) ChessVoiceColors.AccentCyan else ChessVoiceColors.TextPrimary,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Controles de corrección y cierre
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    matchState = TwoPlayerMatchEngine.undoLastMove(matchState)
                    selectedSquare = null
                    legalTargets = emptySet()
                    bannerText = matchState.lastFeedback
                },
                enabled = matchState.moves.isNotEmpty(),
                modifier = Modifier.weight(1f).height(36.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Deshacer", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = {
                    val last = matchState.moves.lastOrNull() ?: return@OutlinedButton
                    editMoveText = last.san; editMoveNote = last.note; editingEntry = last
                },
                enabled = matchState.moves.isNotEmpty(),
                modifier = Modifier.weight(1f).height(36.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Editar última", fontSize = 11.sp)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(TwoPlayerMatchResult.WHITE_WIN, TwoPlayerMatchResult.DRAW, TwoPlayerMatchResult.BLACK_WIN).forEach { r ->
                OutlinedButton(
                    onClick = { matchState = TwoPlayerMatchEngine.closeWithResult(matchState, r); bannerText = matchState.lastFeedback },
                    modifier = Modifier.weight(1f).height(32.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) { Text(r.pgnValue, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        }

        if (!matchState.isFinished) {
            OutlinedButton(
                onClick = {
                    stopMicAndInvalidate()
                    showResignConfirm = true
                },
                modifier = Modifier.fillMaxWidth().height(34.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Flag, contentDescription = null, tint = ChessVoiceColors.ErrorCoral, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Abandonar partida", fontSize = 11.5.sp, color = ChessVoiceColors.ErrorCoral, fontWeight = FontWeight.Bold)
            }
        } else {
            Button(
                onClick = { performRematchAction() },
                enabled = rematchStatus != MatchRematchStatus.PENDING_OUTGOING,
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold),
                modifier = Modifier.fillMaxWidth().height(36.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFF1A1E20), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (rematchStatus == MatchRematchStatus.PENDING_OUTGOING) "Revancha enviada…" else "Revancha (invertir colores)",
                    fontSize = 11.5.sp,
                    color = Color(0xFF1A1E20),
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    onSaveToLibrary(TwoPlayerMatchEngine.toSavedGameRecord(matchState, sharedClock))
                    bannerText = "Partida guardada en Historial."
                },
                enabled = matchState.moves.isNotEmpty(),
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Guardar PGN", fontSize = 11.sp)
            }
            Button(
                onClick = { onSaveAndOpenAnalysis(TwoPlayerMatchEngine.toSavedGameRecord(matchState, sharedClock)) },
                enabled = matchState.moves.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                modifier = Modifier.weight(1.2f).height(38.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Analytics, contentDescription = null, tint = ChessVoiceColors.OnEmerald, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Análisis", color = ChessVoiceColors.OnEmerald, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }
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
