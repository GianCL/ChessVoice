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
    preferences: AppPreferences = defaultTwoPlayerAppPreferences(),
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


    // Diálogos compactos (ajustes secundarios fuera del flujo principal para priorizar tablero)
    val turnMicTracker = remember { AutoTurnMicTurnTracker() }
    val ui = remember { val init = createInitialTwoPlayerMatchState(); TwoPlayerUiFlagsHolder(init.whiteName, init.blackName, init.eventName, turnMicTracker.currentEpoch) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(ui.matchState.moves.size) {
        ui.replayState = ui.replayState.syncToTotal(ui.matchState.moves.size)
    }
    LaunchedEffect(ui.replayState.isPlaying, ui.replayState.currentPly, ui.replayState.totalPlies) {
        if (ui.replayState.isPlaying) {
            delay(900L)
            ui.replayState = ui.replayState.tickAdvance()
        }
    }

    fun stopMicAndInvalidate() {
        turnMicTracker.invalidateAndAdvance()
        onStopListening()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                ui.isAppPaused = true
                stopMicAndInvalidate()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                ui.isAppPaused = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Voz y eco TTS half-duplex

    // Estado multi-enlace agrupado en un solo holder (< 256 registros Dalvik, HOTFIX-AUT32-REGRESSION)
    val challengeCoordinator = remember { TwoPlayerChallengeCoordinator() }
    val linkUi = remember { TwoPlayerLinkUiHolder(challengeCoordinator.pairingInfo) }

    val eventJournal = remember(linkUi.pairingInfo.sessionId) {
        MatchEventJournal(linkUi.pairingInfo.sessionId, linkUi.pairingInfo.round, linkUi.pairingInfo.board)
    }
    val broadcastOutbox = remember(linkUi.pairingInfo.sessionId) { BroadcastOutbox() }
    LaunchedEffect(linkUi.pairingInfo.sessionId) { ui.outboxPendingCount = 0; ui.linkConflictCount = 0 }

    val latestSharedClock by rememberUpdatedState(sharedClock)
    val latestEventJournal by rememberUpdatedState(eventJournal)
    val latestOutbox by rememberUpdatedState(broadcastOutbox)
    val latestLocalName by rememberUpdatedState(localDisplayName.ifBlank { "Jugador" })
    val latestTransportMode by rememberUpdatedState(linkUi.transportMode)
    val latestTtsSpeakingOrBlocked by rememberUpdatedState(
        voiceState.pipelineState == VoicePipelineState.SPEAKING_TTS || ui.localEchoBlocking
    )

    fun markSyncedNow() {
        linkUi.lastSyncLabel = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
    }

    fun applyUnlinkLocal(notifyPeer: Boolean, sendFn: (String, MatchSyncEvent) -> Unit, reasonMsg: String? = null) {
        stopMicAndInvalidate()
        ui.rematchStatus = MatchRematchStatus.IDLE
        ui.incomingRematchFrom = ""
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
        ui.outboxPendingCount = 0
        ui.linkConflictCount = 0
        linkUi.lastSyncLabel = ""
        ui.matchState = ui.matchState.copy(localSide = LocalPlayerSide.BOTH)
        ui.selectedSquare = null
        ui.legalTargets = emptySet()
        ui.bannerText = reasonMsg ?: "Desvinculado. Sincronización detenida."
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
                        ui.bannerText = "${decision.messageEs}$modeSuffix"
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
                            val baseState = ui.matchState.copy(localSide = mySide, lastFeedback = decision.messageEs, lastIsError = false)
                            if (agreedMode != null) {
                                LiveMirrorSessionConfigState.applyAgreedChallengeMode(agreedMode)
                                ui.matchState = agreedMode.applyToState(baseState)
                                onSharedClockChange(agreedMode.timeControl.applyToClock(latestSharedClock))
                            } else {
                                ui.matchState = baseState
                            }
                            if (mySide == LocalPlayerSide.BLACK) ui.boardFlipped = true
                            else if (mySide == LocalPlayerSide.WHITE) ui.boardFlipped = false
                            linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                            markSyncedNow()
                        } else if (decision.status == MatchChallengeStatus.REJECTED || decision.status == MatchChallengeStatus.BUSY) {
                            linkUi.lanPeerInput = ""
                            linkUi.linkStatus = MatchActiveLinkStatus.LOCAL
                        }
                        ui.bannerText = decision.messageEs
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
                            ?: ui.matchState.localSide.opposite()
                        ui.matchState = TwoPlayerMatchEngine.resign(ui.matchState, peerSide)
                        onSharedClockChange(latestSharedClock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
                        linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                        markSyncedNow()
                        ui.bannerText = ui.matchState.lastFeedback
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_REMATCH_REQUEST -> {
                        if (challengeCoordinator.isSessionRevoked(incoming.sessionId)) return@launch
                        stopMicAndInvalidate()
                        challengeCoordinator.onIncomingRematchRequest()
                        ui.rematchStatus = MatchRematchStatus.PENDING_INCOMING
                        ui.incomingRematchFrom = MatchPeerDiscoveryCodec.sanitizeName(incoming.moveSan)
                        ui.bannerText = "${ui.incomingRematchFrom} solicita revancha (colores invertidos)."
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_REMATCH_ACCEPT -> {
                        stopMicAndInvalidate()
                        challengeCoordinator.onRematchAcceptedFromPeer(incoming)
                        linkUi.pairingInfo = challengeCoordinator.pairingInfo
                        LiveMirrorSessionConfigState.modeSyncCoordinator.rotateEpochForNewMatch()
                        LiveMirrorSessionConfigState.refreshModeSyncStatus(com.chessvoice.core.data.SharedMatchModeLockStatus.SYNCED)
                        ui.rematchStatus = MatchRematchStatus.IDLE
                        ui.incomingRematchFrom = ""
                        val nextState = TwoPlayerMatchEngine.startRematchSwapColors(ui.matchState)
                        ui.matchState = nextState
                        onSharedClockChange(LiveMirrorSessionConfigState.selectedTimeControl.applyToClock(latestSharedClock))
                        if (nextState.localSide == LocalPlayerSide.BLACK) ui.boardFlipped = true
                        else if (nextState.localSide == LocalPlayerSide.WHITE) ui.boardFlipped = false
                        ui.selectedSquare = null
                        ui.legalTargets = emptySet()
                        ui.pendingPromotions = emptyList()
                        ui.pendingDisambiguation = emptyList()
                        ui.disambiguationLabel = ""
                        ui.moveInput = ""
                        ui.outboxPendingCount = 0
                        ui.linkConflictCount = 0
                        linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                        markSyncedNow()
                        ui.bannerText = nextState.lastFeedback
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_REMATCH_DECLINE -> {
                        challengeCoordinator.onRematchDeclinedFromPeer()
                        ui.rematchStatus = MatchRematchStatus.DECLINED
                        ui.bannerText = "${MatchPeerDiscoveryCodec.sanitizeName(incoming.moveSan)} rechazó la revancha."
                        return@launch
                    }
                    MatchSyncEvent.EVENT_TYPE_MODE_SYNC -> {
                        val dec = LiveMirrorSessionConfigState.modeSyncCoordinator.onIncomingModeSync(ui.matchState, incoming)
                        LiveMirrorSessionConfigState.refreshModeSyncStatus(dec.status)
                        if (dec.accepted) {
                            stopMicAndInvalidate()
                            ui.matchState = dec.state
                            if (dec.state.blindfoldEnabled) {
                                ui.selectedSquare = null
                                ui.legalTargets = emptySet()
                            }
                            ui.bannerText = dec.state.lastFeedback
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
                    ui.matchState = ui.matchState.copy(
                        localSide = myNewSide,
                        lastFeedback = "Bando sincronizado: juegas con ${myNewSide.labelEs}.",
                        lastIsError = false
                    )
                    if (myNewSide == LocalPlayerSide.BLACK) ui.boardFlipped = true
                    else if (myNewSide == LocalPlayerSide.WHITE) ui.boardFlipped = false
                    ui.selectedSquare = null
                    ui.legalTargets = emptySet()
                    linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                    markSyncedNow()
                    ui.bannerText = ui.matchState.lastFeedback
                    return@launch
                }
                if (incoming.eventType == MatchSyncEvent.EVENT_TYPE_RESET) {
                    stopMicAndInvalidate()
                    journalNow.resetSession()
                    outboxNow.clearSession()
                    LiveMirrorSessionConfigState.modeSyncCoordinator.rotateEpochForNewMatch()
                    LiveMirrorSessionConfigState.refreshModeSyncStatus(com.chessvoice.core.data.SharedMatchModeLockStatus.SYNCED)
                    ui.matchState = TwoPlayerMatchEngine.resetMatch(ui.matchState)
                    val tcFromReset = com.chessvoice.core.data.TimeControlPreset.decode(incoming.discrepancyReason)
                    if (tcFromReset != null) {
                        LiveMirrorSessionConfigState.selectTimeControl(tcFromReset, isLocked = false)
                        onSharedClockChange(tcFromReset.applyToClock(latestSharedClock))
                    } else {
                        onSharedClockChange(LiveMirrorSessionConfigState.selectedTimeControl.applyToClock(latestSharedClock))
                    }
                    ui.selectedSquare = null
                    ui.legalTargets = emptySet()
                    ui.pendingPromotions = emptyList()
                    ui.pendingDisambiguation = emptyList()
                    ui.disambiguationLabel = ""
                    ui.moveInput = ""
                    ui.outboxPendingCount = 0
                    ui.linkConflictCount = 0
                    linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                    markSyncedNow()
                    ui.bannerText = "Partida reiniciada desde el celular par."
                    return@launch
                }
                val res = journalNow.ingest(incoming)
                ui.linkConflictCount = journalNow.discrepancyCount()
                linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                markSyncedNow()
                if (res.duplicate) return@launch
                if (res.conflictDetected) {
                    ui.matchState = TwoPlayerMatchEngine.toggleMoveFlag(ui.matchState, incoming.ply, res.event.discrepancyReason)
                    linkUi.multiLinkHint = res.event.discrepancyReason
                    ui.bannerText = res.event.discrepancyReason
                    return@launch
                }
                // Aplicar jugada remota válida sin reenviar al par ni disparar eco TTS duplicado.
                if (incoming.ply == ui.matchState.moves.size + 1) {
                    val remoteOut = TwoPlayerMatchEngine.applyRemoteMoveEvent(
                        state = ui.matchState,
                        clock = latestSharedClock,
                        moveUci = incoming.moveUci,
                        moveSan = incoming.moveSan,
                        remoteWhiteClockMs = incoming.whiteClockMs,
                        remoteBlackClockMs = incoming.blackClockMs,
                        nowMs = SystemClock.elapsedRealtime()
                    )
                    if (remoteOut is TwoPlayerApplyOutcome.Applied) {
                        stopMicAndInvalidate()
                        ui.matchState = remoteOut.state
                        onSharedClockChange(remoteOut.clock)
                        val playClock = TwoPlayerMatchEngine.shouldPlayClockClick(
                            state = remoteOut.state,
                            clock = remoteOut.clock,
                            ttsActiveOrEchoBlocked = latestTtsSpeakingOrBlocked,
                            clockSwitched = true
                        )
                        clockSoundPlayer.playClick(enabled = playClock)
                        triggerTwoPlayerHaptic(context, illegal = false, enabled = remoteOut.clock.settings.vibratorEnabled)
                        ui.selectedSquare = null
                        ui.legalTargets = emptySet()
                        ui.pendingPromotions = emptyList()
                        ui.pendingDisambiguation = emptyList()
                        ui.disambiguationLabel = ""
                        ui.bannerText = remoteOut.state.lastFeedback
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
                    eventName = ui.matchState.eventName,
                    siteName = ui.matchState.siteName,
                    whiteName = ui.matchState.whiteName,
                    blackName = ui.matchState.blackName,
                    resultPgn = ui.matchState.result.pgnValue,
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
        ui.bannerText = linkUi.multiLinkHint
        ioScope.launch(Dispatchers.IO) {
            val sent = lanAdapter.sendDirect(peer.endpoint, inviteEv)
            if (!sent) {
                withContext(Dispatchers.Main) {
                    if (challengeCoordinator.status == MatchChallengeStatus.PENDING) {
                        linkUi.challengeStatus = MatchChallengeStatus.IDLE
                        linkUi.linkStatus = MatchActiveLinkStatus.LOCAL
                        linkUi.multiLinkHint = "No se pudo contactar a ${peer.safeDisplayName} en LAN."
                        ui.bannerText = linkUi.multiLinkHint
                    }
                }
            }
        }
    }

    fun requestUnlinkWithConfirm() {
        if (ui.matchState.moves.isNotEmpty()) {
            ui.showUnlinkConfirm = true
        } else {
            applyUnlinkLocal(notifyPeer = true, sendFn = { ep, ev -> lanAdapter.sendDirect(ep, ev) })
        }
    }

    // Guarda half-duplex local solo en modo Voz
    LaunchedEffect(ui.echoGuardNonce, ui.matchState.voiceSensitivity) {
        if (ui.echoGuardNonce > 0L) {
            ui.localEchoBlocking = true
            delay(ui.matchState.voiceSensitivity.postTtsGuardMs)
            ui.localEchoBlocking = false
        }
    }
    val isVoiceMode = ui.matchState.inputMode == TwoPlayerInputMode.VOICE
    val isMyTurnLocal = ui.matchState.localSide.canMoveNow(ui.matchState.sideToMove)
    val anyModalOpen = ui.showTableModal || ui.showHeadersDialog || ui.showNewGameConfirm || ui.showUnlinkConfirm ||
        ui.showResignConfirm || ui.showMultiLinkDialog || ui.editingEntry != null ||
        ui.rematchStatus == MatchRematchStatus.PENDING_INCOMING ||
        (linkUi.pendingChallenge?.incoming == true && linkUi.pendingChallenge?.status == MatchChallengeStatus.PENDING)
    val micBlockedByTts = !isVoiceMode ||
        voiceState.pipelineState == VoicePipelineState.SPEAKING_TTS ||
        voiceState.pipelineState == VoicePipelineState.ECHO_GUARD_COOLDOWN ||
        ui.localEchoBlocking

    // Auto-mic por turno (`AUT-31`): solo en modo Voz, turno local, partida activa, sin TTS ni modales ni onPause ni replay
    LaunchedEffect(
        isVoiceMode,
        ui.matchState.autoMicOnTurn,
        isMyTurnLocal,
        ui.matchState.isFinished,
        micBlockedByTts,
        anyModalOpen,
        ui.isAppPaused,
        ui.replayState.isReviewing,
        voiceState.pipelineState,
        ui.pendingDisambiguation.size,
        ui.pendingPromotions.size
    ) {
        val canStart = AutoTurnMicPolicy.shouldAutoStartListening(
            isVoiceMode = isVoiceMode,
            autoMicOnTurn = ui.matchState.autoMicOnTurn,
            isMyTurn = isMyTurnLocal,
            isGameActive = !ui.matchState.isFinished && !ui.replayState.isReviewing,
            isTtsSpeakingOrEchoBlocked = micBlockedByTts,
            isModalOpen = anyModalOpen,
            isAppPaused = ui.isAppPaused,
            isAlreadyListening = voiceState.pipelineState != VoicePipelineState.IDLE,
            hasPendingDisambiguationOrPromotion = ui.pendingDisambiguation.isNotEmpty() || ui.pendingPromotions.isNotEmpty()
        )
        if (canStart) {
            ui.capturedListeningEpoch = turnMicTracker.currentEpoch
            onAutoStartListening()
        } else if (
            (voiceState.pipelineState == VoicePipelineState.LISTENING_USER || voiceState.pipelineState == VoicePipelineState.PREPARING_MIC) &&
            (!isVoiceMode || !isMyTurnLocal || ui.matchState.isFinished || ui.replayState.isReviewing || anyModalOpen || ui.isAppPaused)
        ) {
            stopMicAndInvalidate()
        }
    }

    fun performResignLocalAndSync() {
        stopMicAndInvalidate()
        val resigningSide = ui.matchState.localSide
        val resigned = TwoPlayerMatchEngine.resign(ui.matchState, resigningSide)
        ui.matchState = resigned
        onSharedClockChange(sharedClock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
        ui.bannerText = resigned.lastFeedback
        if (linkUi.lanPeerInput.isNotBlank()) {
            val ev = MatchSyncEvent(
                seq = 0L,
                sessionId = linkUi.pairingInfo.sessionId,
                round = linkUi.pairingInfo.round,
                board = linkUi.pairingInfo.board,
                moveSan = resigningSide.name,
                moveUci = "",
                ply = ui.matchState.moves.size,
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
            ui.rematchStatus = MatchRematchStatus.PENDING_OUTGOING
            ui.bannerText = "Solicitud de revancha enviada al par…"
            val target = linkUi.lanPeerInput
            ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, ev) }
        } else {
            val nextState = TwoPlayerMatchEngine.startRematchSwapColors(ui.matchState)
            eventJournal.resetSession()
            broadcastOutbox.clearSession()
            LiveMirrorSessionConfigState.modeSyncCoordinator.rotateEpochForNewMatch()
            LiveMirrorSessionConfigState.refreshModeSyncStatus(com.chessvoice.core.data.SharedMatchModeLockStatus.SYNCED)
            ui.matchState = nextState
            onSharedClockChange(LiveMirrorSessionConfigState.selectedTimeControl.applyToClock(sharedClock))
            if (nextState.localSide == LocalPlayerSide.BLACK) ui.boardFlipped = true
            else if (nextState.localSide == LocalPlayerSide.WHITE) ui.boardFlipped = false
            ui.selectedSquare = null
            ui.legalTargets = emptySet()
            ui.moveInput = ""
            ui.outboxPendingCount = 0
            ui.linkConflictCount = 0
            ui.bannerText = nextState.lastFeedback
        }
    }

    fun speakIfEnabled(text: String) {
        if (isVoiceMode && ui.voiceEchoEnabled && text.isNotBlank()) {
            ui.echoGuardNonce++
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
                ui.outboxPendingCount = broadcastOutbox.pendingCount()
                if (!route.queuedForOutbox) markSyncedNow()
                linkUi.multiLinkHint = route.detailEs
            }
        }
    }

    fun assignLocalSide(side: LocalPlayerSide, notifyPeer: Boolean = true) {
        ui.matchState = ui.matchState.copy(
            localSide = side,
            lastFeedback = "Tu bando: ${side.labelEs}.",
            lastIsError = false
        )
        if (side == LocalPlayerSide.BLACK) ui.boardFlipped = true
        else if (side == LocalPlayerSide.WHITE) ui.boardFlipped = false
        ui.selectedSquare = null
        ui.legalTargets = emptySet()
        ui.bannerText = ui.matchState.lastFeedback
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
                clockSwitchMode = ui.matchState.clockSwitchMode.name,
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
        ui.matchState = TwoPlayerMatchEngine.resetMatch(ui.matchState)
        onSharedClockChange(resetClock)
        ui.selectedSquare = null
        ui.legalTargets = emptySet()
        ui.pendingPromotions = emptyList()
        ui.pendingDisambiguation = emptyList()
        ui.disambiguationLabel = ""
        ui.moveInput = ""
        ui.lastRecognizedText = ""
        ui.outboxPendingCount = 0
        ui.linkConflictCount = 0
        ui.bannerText = "Nueva partida iniciada (${LiveMirrorSessionConfigState.selectedTimeControl.labelEs})."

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
            clockSwitchMode = ui.matchState.clockSwitchMode.name,
            senderRole = linkUi.deviceRole,
            eventType = MatchSyncEvent.EVENT_TYPE_RESET,
            discrepancyReason = LiveMirrorSessionConfigState.selectedTimeControl.encode()
        )
        dispatchEventAsync(resetEv, pgnSnap = "", requireSend = false)
    }

    fun handleApplyOutcome(outcome: TwoPlayerApplyOutcome, boardBefore: ChessBoard = ui.matchState.currentBoard) {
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
                ui.matchState = outcome.state
                if (outcome.state.isFinished) {
                    onSharedClockChange(outcome.clock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
                } else if (outcome.clockSwitched) {
                    onSharedClockChange(outcome.clock)
                    val willSpeakEco = isVoiceMode && ui.voiceEchoEnabled && spoken.isNotBlank()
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
                    ui.linkConflictCount = eventJournal.discrepancyCount()
                    if (ingested.conflictDetected) {
                        ui.matchState = TwoPlayerMatchEngine.toggleMoveFlag(ui.matchState, lastMove.ply, ingested.event.discrepancyReason)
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
                ui.selectedSquare = null
                ui.legalTargets = emptySet()
                ui.moveInput = ""
                ui.pendingPromotions = emptyList()
                ui.pendingDisambiguation = emptyList()
                ui.disambiguationLabel = ""
                ui.bannerText = outcome.state.lastFeedback
                speakIfEnabled(spoken)
            }
            is TwoPlayerApplyOutcome.PromotionRequired -> {
                ui.pendingPromotions = outcome.candidates
                ui.pendingDisambiguation = emptyList()
                ui.bannerText = "Elige pieza de coronación (el reloj NO cambia todavía)."
                speakIfEnabled("Elige pieza de coronación.")
            }
            is TwoPlayerApplyOutcome.DisambiguationRequired -> {
                ui.pendingDisambiguation = outcome.candidates
                ui.disambiguationLabel = outcome.displayLabel
                ui.pendingPromotions = emptyList()
                ui.bannerText = "Jugada ambigua («${outcome.displayLabel}»): elige una opción."
                speakIfEnabled("Elige cuál de las ${outcome.candidates.size} jugadas quisiste decir.")
            }
            is TwoPlayerApplyOutcome.Illegal -> {
                ui.matchState = ui.matchState.copy(lastFeedback = outcome.reason, lastIsError = true)
                ui.pendingDisambiguation = emptyList()
                triggerTwoPlayerHaptic(context, illegal = true, enabled = sharedClock.settings.vibratorEnabled)
                ui.bannerText = outcome.reason
                speakIfEnabled(if (outcome.reason.contains("ambigua", ignoreCase = true)) "Jugada ambigua. Especifica pieza." else "Jugada ilegal.")
            }
        }
    }

    // Consume transcripción final en modo Voz (descartando resultados tardíos fuera de época/turno).
    LaunchedEffect(voiceState.lastFinalTranscript, isVoiceMode) {
        if (!isVoiceMode) return@LaunchedEffect
        val t = voiceState.lastFinalTranscript.trim()
        if (t.isNotEmpty() && t != ui.lastConsumedTranscript) {
            ui.lastConsumedTranscript = t
            if (ui.isAppPaused || !turnMicTracker.isTranscriptFresh(ui.capturedListeningEpoch)) {
                return@LaunchedEffect
            }
            when (VoiceGameControlParser.parse(t, pendingResignConfirmation = ui.showResignConfirm, pendingDrawConfirmation = LiveMirrorSessionConfigState.pendingDrawOffer)) {
                VoiceGameCommand.CONFIRM_RESIGN -> {
                    ui.showResignConfirm = false
                    performResignLocalAndSync()
                    return@LaunchedEffect
                }
                VoiceGameCommand.CANCEL_RESIGN -> {
                    ui.showResignConfirm = false
                    ui.bannerText = "Abandono cancelado. Continúa la partida."
                    return@LaunchedEffect
                }
                VoiceGameCommand.RESIGN -> {
                    if (!ui.matchState.isFinished) {
                        stopMicAndInvalidate()
                        ui.showResignConfirm = true
                        ui.bannerText = "¿Seguro que deseas abandonar? Di «sí» o pulsa Abandonar."
                        speakIfEnabled("¿Seguro que deseas abandonar? Di sí para confirmar o no para continuar.")
                        return@LaunchedEffect
                    }
                }
                VoiceGameCommand.OFFER_DRAW -> {
                    if (!ui.matchState.isFinished) {
                        stopMicAndInvalidate()
                        LiveMirrorSessionConfigState.openDrawOffer(if (ui.matchState.sideToMove == ChessColor.WHITE) "Blancas" else "Negras")
                        ui.bannerText = "Oferta de tablas. Di «acepto tablas» o «rechazo tablas»."
                        speakIfEnabled("Se ofrecen tablas. Di acepto tablas o rechazo tablas.")
                        return@LaunchedEffect
                    }
                }
                VoiceGameCommand.ACCEPT_DRAW -> {
                    if (!ui.matchState.isFinished && LiveMirrorSessionConfigState.pendingDrawOffer) {
                        LiveMirrorSessionConfigState.clearDrawOffer()
                        ui.matchState = TwoPlayerMatchEngine.closeWithDrawAgreement(ui.matchState)
                        onSharedClockChange(sharedClock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
                        ui.bannerText = ui.matchState.lastFeedback
                        speakIfEnabled("Tablas acordadas.")
                        return@LaunchedEffect
                    }
                }
                VoiceGameCommand.DECLINE_DRAW -> {
                    if (LiveMirrorSessionConfigState.pendingDrawOffer) {
                        LiveMirrorSessionConfigState.clearDrawOffer()
                        ui.bannerText = "Oferta de tablas rechazada. Continúa la partida."
                        return@LaunchedEffect
                    }
                }
                VoiceGameCommand.REMATCH -> {
                    if (ui.matchState.isFinished) {
                        performRematchAction()
                        speakIfEnabled("Revancha solicitada.")
                        return@LaunchedEffect
                    }
                }
                VoiceGameCommand.NONE -> Unit
            }
            if (!isMyTurnLocal || ui.matchState.isFinished || ui.replayState.isReviewing) return@LaunchedEffect
            if (!ui.matchState.voiceSensitivity.acceptsTranscript(t)) {
                ui.bannerText = "Ruido breve descartado (${ui.matchState.voiceSensitivity.labelEs}): «$t»"
                return@LaunchedEffect
            }
            ui.lastRecognizedText = t
            ui.moveInput = t
            val boardBefore = ui.matchState.currentBoard
            val out = TwoPlayerMatchEngine.applyMoveInput(ui.matchState, sharedClock, t, SystemClock.elapsedRealtime())
            handleApplyOutcome(out, boardBefore)
        }
    }

    // === DIÁLOGOS ===
    if (ui.showResignConfirm) {
        TwoPlayerConfirmDialog(
            title = "¿Abandonar partida?",
            body = "Se cerrará la partida actual como abandono y se notificará al celular par si está conectado. También puedes decir «sí» o «no».",
            confirmLabel = "Abandonar",
            onConfirm = {
                ui.showResignConfirm = false
                performResignLocalAndSync()
            },
            onDismiss = { ui.showResignConfirm = false }
        )
    }

    if (ui.rematchStatus == MatchRematchStatus.PENDING_INCOMING) {
        TwoPlayerIncomingRematchDialog(
            fromName = ui.incomingRematchFrom,
            onAccept = {
                val (nextPairing, acceptEv) = challengeCoordinator.acceptRematch(latestLocalName)
                linkUi.pairingInfo = nextPairing
                ui.rematchStatus = MatchRematchStatus.IDLE
                ui.incomingRematchFrom = ""
                val nextState = TwoPlayerMatchEngine.startRematchSwapColors(ui.matchState)
                ui.matchState = nextState
                onSharedClockChange(LiveMirrorSessionConfigState.selectedTimeControl.applyToClock(latestSharedClock))
                if (nextState.localSide == LocalPlayerSide.BLACK) ui.boardFlipped = true
                else if (nextState.localSide == LocalPlayerSide.WHITE) ui.boardFlipped = false
                ui.selectedSquare = null
                ui.legalTargets = emptySet()
                ui.moveInput = ""
                ui.outboxPendingCount = 0
                ui.linkConflictCount = 0
                ui.bannerText = nextState.lastFeedback
                val target = linkUi.lanPeerInput
                if (target.isNotBlank()) {
                    ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, acceptEv) }
                }
            },
            onDecline = {
                val decEv = challengeCoordinator.declineRematch(latestLocalName)
                ui.rematchStatus = MatchRematchStatus.IDLE
                ui.incomingRematchFrom = ""
                val target = linkUi.lanPeerInput
                if (target.isNotBlank()) {
                    ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, decEv) }
                }
                ui.bannerText = "Revancha rechazada."
            }
        )
    }
    if (ui.showUnlinkConfirm) {
        TwoPlayerConfirmDialog(
            title = "¿Desvincular celular par?",
            body = "Hay ${ui.matchState.moves.size} semijugadas en la planilla. Al desvincular se detendrá la sincronización saliente y se invalidará la sesión actual (tu tablero local se conserva).",
            confirmLabel = "Desvincular",
            onConfirm = {
                ui.showUnlinkConfirm = false
                applyUnlinkLocal(notifyPeer = true, sendFn = { ep, ev -> lanAdapter.sendDirect(ep, ev) })
            },
            onDismiss = { ui.showUnlinkConfirm = false }
        )
    }

    linkUi.pendingChallenge?.takeIf { it.incoming && it.status == MatchChallengeStatus.PENDING }?.let { incomingCh ->
        TwoPlayerIncomingChallengeDialog(
            peerDisplayName = incomingCh.peerDisplayName,
            proposedModeLabel = LiveMirrorSessionConfigState.incomingChallengeMode?.labelEs,
            onAccept = {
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
                    val baseState = ui.matchState.copy(localSide = mySide, lastFeedback = decision.messageEs, lastIsError = false)
                    if (agreedMode != null) {
                        LiveMirrorSessionConfigState.applyAgreedChallengeMode(agreedMode)
                        ui.matchState = agreedMode.applyToState(baseState)
                        onSharedClockChange(agreedMode.timeControl.applyToClock(latestSharedClock))
                    } else {
                        ui.matchState = baseState
                    }
                    if (mySide == LocalPlayerSide.BLACK) ui.boardFlipped = true
                    else if (mySide == LocalPlayerSide.WHITE) ui.boardFlipped = false
                    linkUi.linkStatus = MatchActiveLinkStatus.WIFI_LAN
                    markSyncedNow()
                    ui.bannerText = ui.matchState.lastFeedback
                    linkUi.multiLinkHint = ui.matchState.lastFeedback
                    decision.replyEvent?.let { reply ->
                        val ep = decision.peerEndpoint.orEmpty()
                        val enriched = agreedMode?.let { reply.copy(discrepancyReason = it.encode()) } ?: reply
                        ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(ep, enriched) }
                    }
                }
            },
            onBusy = {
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
                ui.bannerText = dec?.messageEs
            },
            onDecline = {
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
                ui.bannerText = dec?.messageEs
            }
        )
    }

    if (ui.showNewGameConfirm) {
        TwoPlayerConfirmDialog(
            title = "¿Nueva partida?",
            body = "Se reiniciará el tablero (${ui.matchState.moves.size} semijugadas), el reloj, la cola local pendiente y se enviará RESET al celular par si está conectado.",
            confirmLabel = "Reiniciar",
            onConfirm = {
                ui.showNewGameConfirm = false
                performResetMatch()
            },
            onDismiss = { ui.showNewGameConfirm = false }
        )
    }

    if (ui.showTableModal) {
        TwoPlayerTableOptionsDialog(
            matchState = ui.matchState,
            voiceEchoEnabled = ui.voiceEchoEnabled,
            onSelectClockSwitchMode = { mode ->
                ui.matchState = ui.matchState.copy(clockSwitchMode = mode)
                ui.bannerText = "Modo de reloj: ${mode.labelEs}"
            },
            onSelectVoiceSensitivity = { sens ->
                ui.matchState = ui.matchState.copy(voiceSensitivity = sens)
            },
            onToggleRevealOnGameOver = {
                val nextReveal = !ui.matchState.revealBoardOnGameOver
                ui.matchState = ui.matchState.copy(revealBoardOnGameOver = nextReveal)
                ui.bannerText = if (nextReveal) "A ciegas: revelará el tablero al terminar." else "A ciegas estricto: tablero oculto al terminar."
            },
            onToggleAutoMicOnTurn = {
                val nextAuto = !ui.matchState.autoMicOnTurn
                ui.matchState = ui.matchState.copy(autoMicOnTurn = nextAuto)
                if (!nextAuto) stopMicAndInvalidate()
                ui.bannerText = if (nextAuto) "Auto-mic por turno activado." else "Auto-mic desactivado (solo botón manual)."
            },
            onToggleClockSound = {
                val nextEnabled = !ui.matchState.clockSoundEnabled
                ui.matchState = ui.matchState.copy(clockSoundEnabled = nextEnabled)
                ui.bannerText = if (nextEnabled) "Sonido de reloj activado." else "Sonido de reloj silenciado."
            },
            onToggleVoiceEcho = { ui.voiceEchoEnabled = !ui.voiceEchoEnabled },
            onApplyTimeControl = { tc ->
                onSharedClockChange(tc.applyToClock(sharedClock))
                ui.bannerText = "Ritmo de reloj: ${tc.labelEs}"
            },
            onOpenHeadersDialog = {
                ui.showTableModal = false
                ui.draftWhite = ui.matchState.whiteName
                ui.draftBlack = ui.matchState.blackName
                ui.draftEvent = ui.matchState.eventName
                ui.showHeadersDialog = true
            },
            onDismiss = { ui.showTableModal = false }
        )
    }

    if (ui.pendingPromotions.isNotEmpty()) {
        TwoPlayerPromotionDialog(
            promotions = ui.pendingPromotions,
            onPick = { mv ->
                val boardBefore = ui.matchState.currentBoard
                val out = TwoPlayerMatchEngine.applyResolvedMove(ui.matchState, sharedClock, boardBefore, mv, SystemClock.elapsedRealtime())
                handleApplyOutcome(out, boardBefore)
            },
            onDismiss = { ui.pendingPromotions = emptyList() }
        )
    }

    if (ui.showMultiLinkDialog) {
        TwoPlayerMultiLinkDialog(
            context = context,
            matchState = ui.matchState,
            linkUi = linkUi,
            outboxPendingCount = ui.outboxPendingCount,
            eventJournal = eventJournal,
            onAssignLocalSide = { side -> assignLocalSide(side, notifyPeer = true) },
            onChallengePeer = { peer -> sendChallengeToPeer(peer) },
            onRequestUnlink = { requestUnlinkWithConfirm() },
            onConflictResolved = { ui.linkConflictCount = eventJournal.discrepancyCount() },
            onManualLinkParsed = { parsed ->
                linkUi.pairingInfo = parsed
                linkUi.transportMode = parsed.transportMode
                if (parsed.hostHint.isNotBlank()) linkUi.lanPeerInput = parsed.hostHint
                linkUi.joinCodeInput = ""
                linkUi.linkStatus = MatchActiveLinkStatus.RECONNECTING
                ui.bannerText = "Sesión vinculada manualmente (R${parsed.round}/M${parsed.board})."
            },
            onBannerMessage = { msg -> ui.bannerText = msg },
            onDismiss = { ui.showMultiLinkDialog = false }
        )
    }

    if (ui.showHeadersDialog) {
        TwoPlayerHeadersDialog(
            white = ui.draftWhite,
            black = ui.draftBlack,
            event = ui.draftEvent,
            onWhiteChange = { ui.draftWhite = it },
            onBlackChange = { ui.draftBlack = it },
            onEventChange = { ui.draftEvent = it },
            onSave = {
                ui.matchState = TwoPlayerMatchEngine.updateHeaders(ui.matchState, ui.draftWhite, ui.draftBlack, ui.draftEvent)
                ui.bannerText = ui.matchState.lastFeedback
                ui.showHeadersDialog = false
            },
            onDismiss = { ui.showHeadersDialog = false }
        )
    }

    ui.editingEntry?.let { entry ->
        TwoPlayerEditMoveDialog(
            entry = entry,
            editMoveText = ui.editMoveText,
            editMoveNote = ui.editMoveNote,
            onMoveTextChange = { ui.editMoveText = it },
            onMoveNoteChange = { ui.editMoveNote = it },
            onToggleFlag = {
                ui.matchState = TwoPlayerMatchEngine.toggleMoveFlag(ui.matchState, entry.ply, ui.editMoveNote)
                ui.bannerText = ui.matchState.lastFeedback
                ui.editingEntry = null
            },
            onApply = {
                val trimmed = ui.editMoveText.trim()
                if (trimmed.equals(entry.san, ignoreCase = true) || trimmed.isEmpty()) {
                    ui.matchState = TwoPlayerMatchEngine.setMoveNote(ui.matchState, entry.ply, ui.editMoveNote)
                    ui.bannerText = ui.matchState.lastFeedback
                } else {
                    val boardBefore = ui.matchState.boardAtPly(entry.ply - 1)
                    val out = TwoPlayerMatchEngine.replaceMoveAt(ui.matchState, sharedClock, entry.ply, trimmed, SystemClock.elapsedRealtime())
                    handleApplyOutcome(
                        if (out is TwoPlayerApplyOutcome.Applied && ui.editMoveNote.isNotBlank()) {
                            out.copy(state = TwoPlayerMatchEngine.setMoveNote(out.state, entry.ply, ui.editMoveNote))
                        } else out,
                        boardBefore
                    )
                }
                ui.editingEntry = null
            },
            onDismiss = { ui.editingEntry = null }
        )
    }

    // === UI PRINCIPAL (prioriza Tablero máximo + Reloj + Planilla) ===
    val scrollState = rememberScrollState()
    val isLichess = linkUi.relayUrlInput.contains("lichess", ignoreCase = true)
    val connectionBadge = formatTwoPhoneConnectionBadge(linkUi.linkStatus, ui.outboxPendingCount, linkUi.lastSyncLabel, isLichess)
    val switchClockTurnManually: () -> Unit = {
        if (!LiveMirrorSessionConfigState.isUnlimitedTime) {
            val next = sharedClock.tapSide(ui.matchState.activeClockSide, SystemClock.elapsedRealtime())
            if (next != sharedClock) {
                onSharedClockChange(next)
                val playClock = TwoPlayerMatchEngine.shouldPlayClockClick(
                    state = ui.matchState,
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
        val hidePiecesOff = TwoPlayerMatchEngine.shouldHideBoardPieces(ui.matchState, isReviewingHistory = ui.replayState.isReviewing)
        val flippedOff = com.chessvoice.core.data.SameDeviceBoardOrientationPolicy.resolveBoardFlipped(
            sameDeviceEnabled = true,
            mode = LiveMirrorSessionConfigState.sameDeviceOrientation,
            sideToMove = ui.matchState.sideToMove,
            manualFlipped = ui.boardFlipped
        )
        val rotateTopOff = LiveMirrorSessionConfigState.sameDeviceOrientation == com.chessvoice.core.data.SameDeviceOrientationMode.FACE_TO_FACE
        TwoPlayerOfflineCenteredLayout(
            context = context,
            matchState = ui.matchState,
            sharedClock = sharedClock,
            preferences = preferences,
            effectiveFlipped = flippedOff,
            hidePiecesNow = hidePiecesOff,
            rotateTop180 = rotateTopOff,
            selectedSquare = ui.selectedSquare,
            legalTargets = ui.legalTargets,
            replayState = ui.replayState,
            isVoiceMode = isVoiceMode,
            micBlockedByTts = micBlockedByTts,
            isModeLocked = LiveMirrorSessionConfigState.modeSyncCoordinator.isModeLocked(ui.matchState),
            bannerText = ui.bannerText,
            pendingDisambiguation = ui.pendingDisambiguation,
            disambiguationLabel = ui.disambiguationLabel,
            onAction = { act ->
                when (act) {
                    OfflineUiAction.Back -> onBack()
                    OfflineUiAction.FlipBoard -> ui.boardFlipped = !ui.boardFlipped
                    OfflineUiAction.OpenTableOptions -> ui.showTableModal = true
                    OfflineUiAction.SwitchClockTurn -> switchClockTurnManually()
                    is OfflineUiAction.SquareClick -> if (!ui.replayState.isReviewing && !ui.matchState.isFinished) {
                        when (val tapOut = TwoPlayerMatchEngine.handleSquareTap(ui.matchState, sharedClock, ui.selectedSquare, act.square, SystemClock.elapsedRealtime())) {
                            is TwoPlayerSquareTapOutcome.Selected -> { ui.selectedSquare = tapOut.square; ui.legalTargets = tapOut.legalTargets }
                            is TwoPlayerSquareTapOutcome.Deselected -> { ui.selectedSquare = null; ui.legalTargets = emptySet() }
                            is TwoPlayerSquareTapOutcome.MoveOutcome -> { ui.selectedSquare = null; ui.legalTargets = emptySet(); handleApplyOutcome(tapOut.outcome, act.boardNow) }
                        }
                    }
                    is OfflineUiAction.SelectInputMode -> {
                        val res = LiveMirrorSessionConfigState.modeSyncCoordinator.trySelectLocalMode(
                            state = ui.matchState, nextInputMode = act.mode, nextBlindfold = ui.matchState.blindfoldEnabled,
                            isPeerConnected = false, sessionId = linkUi.pairingInfo.sessionId,
                            round = linkUi.pairingInfo.round, board = linkUi.pairingInfo.board, senderRole = linkUi.deviceRole
                        )
                        LiveMirrorSessionConfigState.refreshModeSyncStatus(res.status)
                        ui.matchState = res.state; ui.bannerText = res.state.lastFeedback
                    }
                    OfflineUiAction.ToggleBlindfold -> {
                        val res = LiveMirrorSessionConfigState.modeSyncCoordinator.trySelectLocalMode(
                            state = ui.matchState, nextInputMode = ui.matchState.inputMode, nextBlindfold = !ui.matchState.blindfoldEnabled,
                            isPeerConnected = false, sessionId = linkUi.pairingInfo.sessionId,
                            round = linkUi.pairingInfo.round, board = linkUi.pairingInfo.board, senderRole = linkUi.deviceRole
                        )
                        LiveMirrorSessionConfigState.refreshModeSyncStatus(res.status)
                        ui.matchState = res.state
                        if (res.changed && res.state.blindfoldEnabled) { ui.selectedSquare = null; ui.legalTargets = emptySet() }
                        ui.bannerText = res.state.lastFeedback
                    }
                    OfflineUiAction.MicClick -> onMicClick()
                    is OfflineUiAction.PickDisambiguation -> handleApplyOutcome(TwoPlayerMatchEngine.applyResolvedMove(ui.matchState, sharedClock, act.boardNow, act.move, SystemClock.elapsedRealtime()), act.boardNow)
                    OfflineUiAction.Undo -> { ui.matchState = TwoPlayerMatchEngine.undoLastMove(ui.matchState); ui.selectedSquare = null; ui.legalTargets = emptySet(); ui.bannerText = ui.matchState.lastFeedback }
                    OfflineUiAction.EditLast -> ui.matchState.moves.lastOrNull()?.let { last -> ui.editMoveText = last.san; ui.editMoveNote = last.note; ui.editingEntry = last }
                    OfflineUiAction.NewGameClick -> if (ui.matchState.moves.isNotEmpty()) ui.showNewGameConfirm = true else performResetMatch()
                    OfflineUiAction.OfferDrawClick -> LiveMirrorSessionConfigState.openDrawOffer(if (ui.matchState.sideToMove == ChessColor.WHITE) "Blancas" else "Negras")
                    OfflineUiAction.ResignClick -> { stopMicAndInvalidate(); ui.showResignConfirm = true }
                    is OfflineUiAction.SelectResult -> {
                        ui.matchState = TwoPlayerMatchEngine.closeWithResult(ui.matchState, act.result)
                        onSharedClockChange(sharedClock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
                        ui.bannerText = ui.matchState.lastFeedback
                    }
                    OfflineUiAction.RematchClick -> performRematchAction()
                    OfflineUiAction.SavePgn -> { onSaveToLibrary(TwoPlayerMatchEngine.toSavedGameRecord(ui.matchState, sharedClock)); ui.bannerText = "Partida guardada en Historial." }
                    OfflineUiAction.OpenAnalysis -> onSaveAndOpenAnalysis(TwoPlayerMatchEngine.toSavedGameRecord(ui.matchState, sharedClock))
                    is OfflineUiAction.JumpToPly -> { stopMicAndInvalidate(); ui.replayState = ui.replayState.jumpTo(act.ply) }
                    OfflineUiAction.ReplayStart -> { stopMicAndInvalidate(); ui.replayState = ui.replayState.stepStart() }
                    OfflineUiAction.ReplayBack -> { stopMicAndInvalidate(); ui.replayState = ui.replayState.stepBack() }
                    OfflineUiAction.ReplayTogglePlay -> { stopMicAndInvalidate(); ui.replayState = ui.replayState.togglePlay() }
                    OfflineUiAction.ReplayForward -> { stopMicAndInvalidate(); ui.replayState = ui.replayState.stepForward() }
                    OfflineUiAction.ReplayEnd -> ui.replayState = ui.replayState.stepEnd()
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
        TwoPlayerOnlineHeaderBar(
            entryModeLabel = LiveMirrorSessionConfigState.entryMode.shortLabelEs,
            matchState = ui.matchState,
            showBoard = ui.showBoard,
            onBack = onBack,
            onToggleShowBoard = { ui.showBoard = !ui.showBoard },
            onFlipBoard = { ui.boardFlipped = !ui.boardFlipped },
            onNewGameClick = { if (ui.matchState.moves.isNotEmpty()) ui.showNewGameConfirm = true else performResetMatch() },
            onOpenTableOptions = { ui.showTableModal = true }
        )

        // Badge explícito Online (LAN/Internet/Lichess) vs Offline (1 celular sin red, AUT-61)
        if (!LiveMirrorSessionConfigState.isOfflineSameDevice) {
            TwoPlayerConnectionBadgeBar(
                connectionBadge = connectionBadge,
                linkStatus = linkUi.linkStatus,
                linkConflictCount = ui.linkConflictCount,
                canUnlink = linkUi.linkStatus == MatchActiveLinkStatus.WIFI_LAN || linkUi.linkStatus == MatchActiveLinkStatus.RELAY_LIVE || linkUi.lanPeerInput.isNotBlank(),
                discoveredCount = linkUi.discoveredPeers.size,
                onOpenMultiLink = { ui.showMultiLinkDialog = true },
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
            inputMode = ui.matchState.inputMode,
            blindfoldEnabled = ui.matchState.blindfoldEnabled,
            voicePipelineStateName = voiceState.pipelineState.name,
            isAppPaused = ui.isAppPaused,
            isReviewingReplay = ui.replayState.isReviewing,
            isModeLocked = LiveMirrorSessionConfigState.modeSyncCoordinator.isModeLocked(ui.matchState),
            onSelectInputMode = { mode ->
                val isLinked = linkUi.linkStatus == MatchActiveLinkStatus.WIFI_LAN && linkUi.lanPeerInput.isNotBlank()
                val res = LiveMirrorSessionConfigState.modeSyncCoordinator.trySelectLocalMode(
                    state = ui.matchState,
                    nextInputMode = mode,
                    nextBlindfold = ui.matchState.blindfoldEnabled,
                    isPeerConnected = isLinked,
                    sessionId = linkUi.pairingInfo.sessionId,
                    round = linkUi.pairingInfo.round,
                    board = linkUi.pairingInfo.board,
                    senderRole = linkUi.deviceRole
                )
                LiveMirrorSessionConfigState.refreshModeSyncStatus(res.status)
                ui.matchState = res.state
                ui.bannerText = res.state.lastFeedback
                val syncEv = res.syncEvent
                val target = linkUi.lanPeerInput
                if (syncEv != null && target.isNotBlank()) {
                    ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, syncEv) }
                }
            },
            onToggleBlindfold = {
                val isLinked = linkUi.linkStatus == MatchActiveLinkStatus.WIFI_LAN && linkUi.lanPeerInput.isNotBlank()
                val res = LiveMirrorSessionConfigState.modeSyncCoordinator.trySelectLocalMode(
                    state = ui.matchState,
                    nextInputMode = ui.matchState.inputMode,
                    nextBlindfold = !ui.matchState.blindfoldEnabled,
                    isPeerConnected = isLinked,
                    sessionId = linkUi.pairingInfo.sessionId,
                    round = linkUi.pairingInfo.round,
                    board = linkUi.pairingInfo.board,
                    senderRole = linkUi.deviceRole
                )
                LiveMirrorSessionConfigState.refreshModeSyncStatus(res.status)
                ui.matchState = res.state
                if (res.changed && res.state.blindfoldEnabled) {
                    ui.selectedSquare = null
                    ui.legalTargets = emptySet()
                }
                ui.bannerText = res.state.lastFeedback
                val syncEv = res.syncEvent
                val target = linkUi.lanPeerInput
                if (syncEv != null && target.isNotBlank()) {
                    ioScope.launch(Dispatchers.IO) { lanAdapter.sendDirect(target, syncEv) }
                }
            }
        )

        // Tablero digital a ANCHO COMPLETO (muestra siempre la última jugada y soporta reproducción PGN)
        if (ui.showBoard) {
            val displayPly = ui.replayState.currentPly.coerceIn(0, ui.matchState.moves.size)
            val curBoard = remember(ui.matchState.moves, ui.matchState.initialFen, displayPly) { ui.matchState.boardAtPly(displayPly) }
            val curLastMove = remember(ui.matchState.moves, ui.matchState.initialFen, displayPly) { ui.matchState.lastMoveAtPly(displayPly) }
            TwoPlayerOnlineBoardSection(
                matchState = ui.matchState,
                sharedClock = sharedClock,
                preferences = preferences,
                replayState = ui.replayState,
                curBoard = curBoard,
                curLastMove = curLastMove,
                selectedSquare = ui.selectedSquare,
                legalTargets = ui.legalTargets,
                boardFlipped = ui.boardFlipped,
                sameDeviceEnabled = LiveMirrorSessionConfigState.sameDeviceEnabled,
                sameDeviceOrientation = LiveMirrorSessionConfigState.sameDeviceOrientation,
                isOfflineSameDevice = LiveMirrorSessionConfigState.isOfflineSameDevice,
                onTapSwitchTurn = switchClockTurnManually,
                onSquareClick = { tapped ->
                    if (ui.replayState.isReviewing || ui.matchState.isFinished) return@TwoPlayerOnlineBoardSection
                    when (val tapOut = TwoPlayerMatchEngine.handleSquareTap(ui.matchState, sharedClock, ui.selectedSquare, tapped, SystemClock.elapsedRealtime())) {
                        is TwoPlayerSquareTapOutcome.Selected -> {
                            ui.selectedSquare = tapOut.square
                            ui.legalTargets = tapOut.legalTargets
                        }
                        is TwoPlayerSquareTapOutcome.Deselected -> {
                            ui.selectedSquare = null
                            ui.legalTargets = emptySet()
                        }
                        is TwoPlayerSquareTapOutcome.MoveOutcome -> {
                            ui.selectedSquare = null
                            ui.legalTargets = emptySet()
                            handleApplyOutcome(tapOut.outcome, curBoard)
                        }
                    }
                },
                onReplayStart = { stopMicAndInvalidate(); ui.replayState = ui.replayState.stepStart() },
                onReplayBack = { stopMicAndInvalidate(); ui.replayState = ui.replayState.stepBack() },
                onReplayTogglePlay = { stopMicAndInvalidate(); ui.replayState = ui.replayState.togglePlay() },
                onReplayForward = { stopMicAndInvalidate(); ui.replayState = ui.replayState.stepForward() },
                onReplayEnd = { ui.replayState = ui.replayState.stepEnd() }
            )
        } else if (ui.matchState.moves.isNotEmpty()) {
            AnnotationReplayBar(
                replayState = ui.replayState,
                onStart = { stopMicAndInvalidate(); ui.replayState = ui.replayState.stepStart() },
                onBack = { stopMicAndInvalidate(); ui.replayState = ui.replayState.stepBack() },
                onTogglePlay = { stopMicAndInvalidate(); ui.replayState = ui.replayState.togglePlay() },
                onForward = { stopMicAndInvalidate(); ui.replayState = ui.replayState.stepForward() },
                onEnd = { ui.replayState = ui.replayState.stepEnd() }
            )
        }

        // Control compacto de voz + banner
        TwoPlayerVoiceAndBannerSection(
            isVoiceMode = isVoiceMode,
            micBlockedByTts = micBlockedByTts,
            isFinished = ui.matchState.isFinished,
            isReviewing = ui.replayState.isReviewing,
            lastRecognizedText = ui.lastRecognizedText,
            bannerText = ui.bannerText,
            lastIsError = ui.matchState.lastIsError,
            onMicClick = onMicClick
        )

        // Chips de desambiguación de 1 toque
        if (ui.pendingDisambiguation.isNotEmpty()) {
            val boardBefore = ui.matchState.currentBoard
            TwoPlayerDisambiguationBar(
                disambiguationLabel = ui.disambiguationLabel,
                boardBefore = boardBefore,
                candidates = ui.pendingDisambiguation,
                onPickMove = { cand ->
                    handleApplyOutcome(
                        TwoPlayerMatchEngine.applyResolvedMove(ui.matchState, sharedClock, boardBefore, cand, SystemClock.elapsedRealtime()),
                        boardBefore
                    )
                }
            )
        }

        if (ui.matchState.clockSwitchMode == ClockSwitchMode.MANUAL_TAP) {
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
            matchState = ui.matchState,
            rematchStatus = ui.rematchStatus,
            onUndo = {
                ui.matchState = TwoPlayerMatchEngine.undoLastMove(ui.matchState)
                ui.selectedSquare = null
                ui.legalTargets = emptySet()
                ui.bannerText = ui.matchState.lastFeedback
            },
            onEditLast = {
                val last = ui.matchState.moves.lastOrNull() ?: return@TwoPlayerActionFooter
                ui.editMoveText = last.san; ui.editMoveNote = last.note; ui.editingEntry = last
            },
            onSelectResult = { r ->
                ui.matchState = TwoPlayerMatchEngine.closeWithResult(ui.matchState, r)
                onSharedClockChange(sharedClock.pauseOnLifecycle(SystemClock.elapsedRealtime()))
                ui.bannerText = ui.matchState.lastFeedback
            },
            onResignClick = {
                stopMicAndInvalidate()
                ui.showResignConfirm = true
            },
            onRematchClick = { performRematchAction() },
            onSavePgn = {
                onSaveToLibrary(TwoPlayerMatchEngine.toSavedGameRecord(ui.matchState, sharedClock))
                ui.bannerText = "Partida guardada en Historial."
            },
            onOpenAnalysis = {
                onSaveAndOpenAnalysis(TwoPlayerMatchEngine.toSavedGameRecord(ui.matchState, sharedClock))
            }
        )

        // Planilla numerada al fondo (`AUT-59`): chips estables sin re-layout previo del banner
        TwoPlayerScoresheetCard(
            context = context,
            matchState = ui.matchState,
            sharedClockLabel = sharedClock.preset.label,
            replayState = ui.replayState,
            onJumpToPly = { ply ->
                stopMicAndInvalidate()
                ui.replayState = ui.replayState.jumpTo(ply)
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
