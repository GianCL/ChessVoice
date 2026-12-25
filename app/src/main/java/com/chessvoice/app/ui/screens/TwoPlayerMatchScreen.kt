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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Save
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import com.chessvoice.app.core.sync.BluetoothPermissionHelper
import com.chessvoice.app.core.sync.BluetoothRfcommTransportAdapter
import com.chessvoice.app.core.sync.HttpRelayTransportAdapter
import com.chessvoice.app.core.sync.LanWifiTransportAdapter
import com.chessvoice.app.core.voice.VoiceBridgeState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.components.rememberChessClockSoundPlayer
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.TwoPlayerSquareTapOutcome
import com.chessvoice.core.data.BroadcastOutbox
import com.chessvoice.core.data.BroadcastSendOutcome
import com.chessvoice.core.data.ClockSwitchMode
import com.chessvoice.core.data.LichessRelayContract
import com.chessvoice.core.data.LichessRelayPublishPayload
import com.chessvoice.core.data.MatchActiveLinkStatus
import com.chessvoice.core.data.MatchDeviceRole
import com.chessvoice.core.data.MatchEventJournal
import com.chessvoice.core.data.MatchPairingInfo
import com.chessvoice.core.data.MatchSyncEvent
import com.chessvoice.core.data.MatchTransportAdapter
import com.chessvoice.core.data.MatchTransportMode
import com.chessvoice.core.data.MatchTransportRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.chessvoice.core.data.SavedGameRecord
import com.chessvoice.core.data.TableVoiceSensitivity
import com.chessvoice.core.data.TwoPlayerApplyOutcome
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchResult
import com.chessvoice.core.data.TwoPlayerMatchState
import com.chessvoice.core.data.TwoPlayerMoveEntry
import com.chessvoice.core.voice.ChessMoveSpeechFormatter
import com.chessvoice.core.voice.VoicePipelineState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.QrCode2
import kotlinx.coroutines.delay

/**
 * Modo **Partida 2 jugadores** (`AUT-22-TWO-PLAYER-VOICE-PGN`):
 * - Reutiliza `sharedOtbClock` + `OtbMiniClockStrip` sin duplicar la máquina de estados del reloj.
 * - `clockSwitchMode`: `AUTO_ON_VOICE_MOVE` / `MANUAL_TAP` editable en vivo.
 * - Dictado por turno (SAN/ES+EN), planilla numerada en vivo, deshacer, editar última y cierre `1-0`/`0-1`/`1/2-1/2`.
 * - Guardado PGN local y apertura directa en Análisis/Visor.
 */
@Composable
fun TwoPlayerMatchScreen(
    sharedClock: ChessClockState,
    onSharedClockChange: (ChessClockState) -> Unit,
    voiceState: VoiceBridgeState,
    preferences: AppPreferences = AppPreferences(),
    onMicClick: () -> Unit,
    onSpeakMoveEcho: (String) -> Unit = {},
    onOpenFullClock: () -> Unit,
    onSaveAndOpenAnalysis: (SavedGameRecord) -> Unit,
    onSaveToLibrary: (SavedGameRecord) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clockSoundPlayer = rememberChessClockSoundPlayer()
    var matchState by remember { mutableStateOf(TwoPlayerMatchState()) }
    var showBoard by remember { mutableStateOf(true) }
    var boardFlipped by remember { mutableStateOf(false) }
    var selectedSquare by remember { mutableStateOf<Square?>(null) }
    var legalTargets by remember { mutableStateOf<Set<Square>>(emptySet()) }
    var showTableOptions by remember { mutableStateOf(false) }
    var moveInput by remember { mutableStateOf("") }
    var pendingPromotions by remember { mutableStateOf<List<Move>>(emptyList()) }
    var pendingDisambiguation by remember { mutableStateOf<List<Move>>(emptyList()) }
    var disambiguationLabel by remember { mutableStateOf("") }
    var showHeadersDialog by remember { mutableStateOf(false) }
    var draftWhite by remember { mutableStateOf(matchState.whiteName) }
    var draftBlack by remember { mutableStateOf(matchState.blackName) }
    var draftEvent by remember { mutableStateOf(matchState.eventName) }
    var editingEntry by remember { mutableStateOf<TwoPlayerMoveEntry?>(null) }
    var editMoveText by remember { mutableStateOf("") }
    var editMoveNote by remember { mutableStateOf("") }
    var lastConsumedTranscript by remember { mutableStateOf("") }
    var lastRecognizedText by remember { mutableStateOf("") }
    var voiceEchoEnabled by remember { mutableStateOf(true) }
    var echoGuardNonce by remember { mutableLongStateOf(0L) }
    var localEchoBlocking by remember { mutableStateOf(false) }
    var bannerText by remember { mutableStateOf<String?>(null) }
    // Estado multi-enlace / QR / BroadcastOutbox offline-first (cero secretos/tokens en APK).
    var pairingInfo by remember { mutableStateOf(MatchPairingInfo.generate()) }
    var transportMode by remember { mutableStateOf(MatchTransportMode.AUTO) }
    var deviceRole by remember { mutableStateOf(MatchDeviceRole.PLAYER) }
    var linkStatus by remember { mutableStateOf(MatchActiveLinkStatus.LOCAL) }
    var relayUrlInput by remember { mutableStateOf("") }
    var joinCodeInput by remember { mutableStateOf("") }
    var showMultiLinkDialog by remember { mutableStateOf(false) }
    var eventJournal by remember(pairingInfo.sessionId) { mutableStateOf(MatchEventJournal(pairingInfo.sessionId, pairingInfo.round, pairingInfo.board)) }
    val broadcastOutbox = remember(pairingInfo.sessionId) { BroadcastOutbox() }
    var outboxPendingCount by remember(pairingInfo.sessionId) { mutableStateOf(0) }
    var linkConflictCount by remember(pairingInfo.sessionId) { mutableStateOf(0) }
    var multiLinkHint by remember { mutableStateOf<String?>(null) }
    var lanPeerInput by remember { mutableStateOf("") }
    var btAddressInput by remember { mutableStateOf("") }
    var btStatus by remember { mutableStateOf(BluetoothPermissionHelper.check(context)) }
    val ioScope = rememberCoroutineScope()

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        btStatus = BluetoothPermissionHelper.check(context)
        multiLinkHint = btStatus.reasonEs
    }

    val lanAdapter = remember(context) {
        LanWifiTransportAdapter(context = context.applicationContext) { incoming ->
            ioScope.launch(Dispatchers.Main) {
                val res = eventJournal.ingest(incoming)
                linkConflictCount = eventJournal.discrepancyCount()
                if (res.conflictDetected) {
                    matchState = TwoPlayerMatchEngine.toggleMoveFlag(matchState, incoming.ply, res.event.discrepancyReason)
                    multiLinkHint = res.event.discrepancyReason
                }
            }
        }
    }
    val btAdapter = remember(context) {
        BluetoothRfcommTransportAdapter(context = context.applicationContext) { incoming ->
            ioScope.launch(Dispatchers.Main) {
                val res = eventJournal.ingest(incoming)
                linkConflictCount = eventJournal.discrepancyCount()
                if (res.conflictDetected) {
                    matchState = TwoPlayerMatchEngine.toggleMoveFlag(matchState, incoming.ply, res.event.discrepancyReason)
                    multiLinkHint = res.event.discrepancyReason
                }
            }
        }
    }
    val relayAdapter = remember { HttpRelayTransportAdapter() }
    val transportRouter = remember(lanAdapter, btAdapter, relayAdapter) {
        val relayAsPeerAdapter = object : MatchTransportAdapter {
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
                val payload = LichessRelayPublishPayload(
                    sessionId = event.sessionId,
                    round = event.round,
                    board = event.board,
                    seq = event.seq,
                    pgn = pgn,
                    senderRole = relayAdapter.role,
                    discrepancyCount = eventJournal.discrepancyCount()
                )
                return relayAdapter.publish(payload) is BroadcastSendOutcome.Sent
            }
        }
        MatchTransportRouter(listOf(lanAdapter, btAdapter, relayAsPeerAdapter))
    }

    DisposableEffect(lanAdapter, btAdapter) {
        onDispose {
            lanAdapter.close()
            btAdapter.close()
        }
    }

    // Bloqueo half-duplex local ajustado al perfil de sensibilidad/ruido en mesa.
    LaunchedEffect(echoGuardNonce, matchState.voiceSensitivity) {
        if (echoGuardNonce > 0L) {
            localEchoBlocking = true
            delay(matchState.voiceSensitivity.postTtsGuardMs)
            localEchoBlocking = false
        }
    }
    val micBlockedByTts = voiceState.pipelineState == VoicePipelineState.SPEAKING_TTS || localEchoBlocking

    fun speakIfEnabled(text: String) {
        if (voiceEchoEnabled && text.isNotBlank()) {
            echoGuardNonce++
            onSpeakMoveEcho(text)
        }
    }

    fun handleApplyOutcome(outcome: TwoPlayerApplyOutcome, boardBefore: com.chessvoice.core.chess.ChessBoard = matchState.currentBoard) {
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
                    clockSoundPlayer.playClick(enabled = outcome.clock.settings.soundsEnabled && !outcome.clock.muted)
                }
                // Registrar evento con seq/relojes en diario + cola offline-first sin detener el reloj.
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
                    // Despacho en hilo IO separado: nunca bloquea reloj, sonido ni eco TTS.
                    lanAdapter.peerEndpoint = lanPeerInput
                    btAdapter.targetDeviceAddress = btAddressInput
                    relayAdapter.relayBaseUrl = relayUrlInput
                    relayAdapter.role = deviceRole
                    val reqMode = transportMode
                    val curRole = deviceRole
                    val curRelayUrl = relayUrlInput
                    val curJournal = eventJournal
                    val curPgnSnap = curJournal.buildConsolidatedPgn(
                        eventName = outcome.state.eventName,
                        siteName = outcome.state.siteName,
                        whiteName = outcome.state.whiteName,
                        blackName = outcome.state.blackName,
                        resultPgn = outcome.state.result.pgnValue,
                        timeControlLabel = outcome.clock.preset.label
                    )
                    ioScope.launch(Dispatchers.IO) {
                        val route = transportRouter.dispatch(reqMode, ev)
                        if (route.queuedForOutbox && (curRole == MatchDeviceRole.ARBITER_BROADCASTER || lanPeerInput.isNotBlank() || btAddressInput.isNotBlank())) {
                            broadcastOutbox.enqueue(ev, nowMs = SystemClock.elapsedRealtime())
                            if (curRole == MatchDeviceRole.ARBITER_BROADCASTER && LichessRelayContract.isValidRelayUrl(curRelayUrl)) {
                                broadcastOutbox.flushDue(SystemClock.elapsedRealtime()) { pendingEv ->
                                    relayAdapter.publish(
                                        LichessRelayPublishPayload(
                                            sessionId = pendingEv.sessionId,
                                            round = pendingEv.round,
                                            board = pendingEv.board,
                                            seq = pendingEv.seq,
                                            pgn = curPgnSnap,
                                            senderRole = curRole,
                                            discrepancyCount = curJournal.discrepancyCount()
                                        )
                                    )
                                }
                            }
                        }
                        withContext(Dispatchers.Main) {
                            linkStatus = route.status
                            outboxPendingCount = broadcastOutbox.pendingCount()
                            multiLinkHint = route.detailEs
                        }
                    }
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
                bannerText = "Jugada ambigua («${outcome.displayLabel}»): elige una opción de 1 toque."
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

    // Consume transcripción final de voz aplicando filtro de sensibilidad de mesa.
    LaunchedEffect(voiceState.lastFinalTranscript) {
        val t = voiceState.lastFinalTranscript.trim()
        if (t.isNotEmpty() && t != lastConsumedTranscript) {
            lastConsumedTranscript = t
            if (!matchState.voiceSensitivity.acceptsTranscript(t)) {
                bannerText = "Ruido breve descartado (${matchState.voiceSensitivity.labelEs}): «$t»"
                return@LaunchedEffect
            }
            lastRecognizedText = t
            moveInput = t
            val boardBefore = matchState.currentBoard
            val outcome = TwoPlayerMatchEngine.applyMoveInput(
                state = matchState,
                clock = sharedClock,
                rawInput = t,
                nowMs = SystemClock.elapsedRealtime()
            )
            handleApplyOutcome(outcome, boardBefore)
        }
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
                                val out = TwoPlayerMatchEngine.applyResolvedMove(
                                    state = matchState,
                                    clock = sharedClock,
                                    boardBefore = boardBefore,
                                    move = mv,
                                    nowMs = SystemClock.elapsedRealtime()
                                )
                                handleApplyOutcome(out, boardBefore)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(p.sanLetter?.toString() ?: "P")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingPromotions = emptyList() }) { Text("Cancelar") }
            }
        )
    }

    if (showMultiLinkDialog) {
        val qrPayload = pairingInfo.copy(transportMode = transportMode).toQrPayload()
        AlertDialog(
            onDismissRequest = { showMultiLinkDialog = false },
            containerColor = ChessVoiceColors.Surface,
            title = {
                Text("Enlace 2 celulares · Relay", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Código corto: ${pairingInfo.shortCode} · Ronda ${pairingInfo.round} · Mesa ${pairingInfo.board}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.AccentGold
                    )
                    Text("Modo de transporte:", fontSize = 11.sp, color = ChessVoiceColors.TextSecondary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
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
                                        linkStatus = when (mode) {
                                            MatchTransportMode.WIFI_LAN -> MatchActiveLinkStatus.WIFI_LAN
                                            MatchTransportMode.BLUETOOTH -> MatchActiveLinkStatus.BLUETOOTH
                                            MatchTransportMode.RELAY_ONLY -> MatchActiveLinkStatus.RECONNECTING
                                            MatchTransportMode.AUTO -> MatchActiveLinkStatus.LOCAL
                                        }
                                        multiLinkHint = "Transporte: ${mode.labelEs} (fallback sin detener el reloj)."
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
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    if (deviceRole == MatchDeviceRole.ARBITER_BROADCASTER) {
                        OutlinedTextField(
                            value = relayUrlInput,
                            onValueChange = { relayUrlInput = it },
                            label = { Text("URL Relay HTTPS (sin token en APK)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = lanPeerInput,
                        onValueChange = { lanPeerInput = it },
                        label = { Text("IP:puerto par Wi-Fi/LAN (ej. 192.168.1.42:48787)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = btAddressInput,
                        onValueChange = { btAddressInput = it },
                        label = { Text("Dirección Bluetooth par (opcional)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!btStatus.ready && (transportMode == MatchTransportMode.BLUETOOTH || transportMode == MatchTransportMode.AUTO)) {
                        Surface(
                            color = ChessVoiceColors.AccentGoldSoft,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(btStatus.reasonEs, fontSize = 10.5.sp, color = ChessVoiceColors.TextPrimary)
                                if (btStatus.missingPermissions.isNotEmpty()) {
                                    TextButton(
                                        onClick = { btPermissionLauncher.launch(btStatus.missingPermissions.toTypedArray()) }
                                    ) {
                                        Text("Permitir Bluetooth", fontSize = 11.sp, color = ChessVoiceColors.AccentGold, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { joinCodeInput = it },
                        label = { Text("Unirse con código o URI QR", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Estado: ${broadcastOutbox.statusBadge(linkStatus)} · Conflictos: $linkConflictCount · Cola: $outboxPendingCount",
                        fontSize = 11.sp,
                        color = if (outboxPendingCount > 0 || linkConflictCount > 0) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald
                    )
                    multiLinkHint?.let { hint ->
                        Text(hint, fontSize = 10.5.sp, color = ChessVoiceColors.TextSecondary)
                    }
                    val conflicts = eventJournal.allConflicts()
                    if (conflicts.isNotEmpty()) {
                        Text("Resolver conflictos ⚑ (sin perder jugadas):", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.ErrorCoral)
                        conflicts.take(3).forEach { c ->
                            val primary = eventJournal.orderedEvents().firstOrNull { it.seq == c.seq }
                            Surface(
                                color = ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(c.discrepancyReason, fontSize = 10.sp, color = ChessVoiceColors.AccentGold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        if (primary != null) {
                                            OutlinedButton(
                                                onClick = {
                                                    eventJournal.resolveConflict(c.seq, primary.moveSan, primary.moveUci)
                                                    linkConflictCount = eventJournal.discrepancyCount()
                                                    multiLinkHint = "Conflicto seq=${c.seq} resuelto: ${primary.moveSan}."
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) { Text("Usar ${primary.moveSan}", fontSize = 10.sp) }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                eventJournal.resolveConflict(c.seq, c.moveSan, c.moveUci)
                                                linkConflictCount = eventJournal.discrepancyCount()
                                                multiLinkHint = "Conflicto seq=${c.seq} resuelto: ${c.moveSan}."
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) { Text("Usar ${c.moveSan}", fontSize = 10.sp) }
                                    }
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cb?.setPrimaryClip(ClipData.newPlainText("QR Mesa Reyes", qrPayload))
                                bannerText = "URI de emparejamiento QR copiado (${pairingInfo.shortCode})."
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
                                    joinCodeInput = ""
                                    bannerText = "Sesión vinculada: ${parsed.shortCode} (R${parsed.round}/M${parsed.board})."
                                } else {
                                    bannerText = "Código o URI QR no válido."
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) { Text("Vincular", fontSize = 11.sp) }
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
                    OutlinedTextField(
                        value = draftWhite,
                        onValueChange = { draftWhite = it },
                        label = { Text("Blancas") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TableVoiceSensitivity.QUICK_WHITE_PROFILES.forEach { preset ->
                            Surface(
                                color = if (draftWhite == preset) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { draftWhite = preset }
                            ) { Text(preset, fontSize = 10.5.sp, color = ChessVoiceColors.TextPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
                        }
                    }
                    OutlinedTextField(
                        value = draftBlack,
                        onValueChange = { draftBlack = it },
                        label = { Text("Negras") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TableVoiceSensitivity.QUICK_BLACK_PROFILES.forEach { preset ->
                            Surface(
                                color = if (draftBlack == preset) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { draftBlack = preset }
                            ) { Text(preset, fontSize = 10.5.sp, color = ChessVoiceColors.TextPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
                        }
                    }
                    OutlinedTextField(
                        value = draftEvent,
                        onValueChange = { draftEvent = it },
                        label = { Text("Evento PGN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TableVoiceSensitivity.QUICK_EVENT_PROFILES.forEach { preset ->
                            Surface(
                                color = if (draftEvent == preset) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { draftEvent = preset }
                            ) { Text(preset, fontSize = 10.5.sp, color = ChessVoiceColors.TextPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        matchState = TwoPlayerMatchEngine.updateHeaders(
                            state = matchState,
                            whiteName = draftWhite,
                            blackName = draftBlack,
                            eventName = draftEvent
                        )
                        bannerText = matchState.lastFeedback
                        showHeadersDialog = false
                    }
                ) { Text("Guardar", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showHeadersDialog = false }) { Text("Cancelar") }
            }
        )
    }

    editingEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Jugada #${entry.ply} (${entry.moveNumber}. ${entry.san})", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (entry.ply == matchState.moves.size) {
                            "Reemplaza la última jugada o márcala para revisar."
                        } else {
                            "Conserva las jugadas posteriores si siguen siendo legales."
                        },
                        fontSize = 11.5.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = editMoveText,
                        onValueChange = { editMoveText = it },
                        label = { Text("Corregir jugada (SAN / ES / EN)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editMoveNote,
                        onValueChange = { editMoveNote = it },
                        label = { Text("Nota de mesa (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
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
                        Text(if (entry.flaggedForReview) "Quitar marca de revisión" else "Marcar para revisar", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = editMoveText.trim()
                        if (trimmed.equals(entry.san, ignoreCase = true) || trimmed.isEmpty()) {
                            matchState = TwoPlayerMatchEngine.setMoveNote(matchState, entry.ply, editMoveNote)
                            bannerText = matchState.lastFeedback
                            editingEntry = null
                        } else {
                            val boardBefore = matchState.boardAtPly(entry.ply - 1)
                            val out = TwoPlayerMatchEngine.replaceMoveAt(
                                state = matchState,
                                clock = sharedClock,
                                ply = entry.ply,
                                newRawInput = trimmed,
                                nowMs = SystemClock.elapsedRealtime()
                            )
                            if (out is TwoPlayerApplyOutcome.Applied && editMoveNote.isNotBlank()) {
                                handleApplyOutcome(
                                    out.copy(state = TwoPlayerMatchEngine.setMoveNote(out.state, entry.ply, editMoveNote)),
                                    boardBefore
                                )
                            } else {
                                handleApplyOutcome(out, boardBefore)
                            }
                            editingEntry = null
                        }
                    }
                ) { Text("Aplicar", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { editingEntry = null }) { Text("Cerrar") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Cabecera compacta con controles de tablero digital (`Mostrar/Ocultar`, `Girar`, `Copiar PGN`)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("2 jugadores · Voz y PGN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val turnLabel = if (matchState.sideToMove == ChessColor.WHITE) "Blancas" else "Negras"
                Text(
                    text = if (matchState.isFinished) "Finalizada · ${matchState.result.labelEs}" else "Turno: $turnLabel · Jugada ${matchState.moveNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1
                )
            }
            IconButton(
                onClick = { showBoard = !showBoard },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = if (showBoard) Icons.Default.GridOn else Icons.Default.GridOff,
                    contentDescription = if (showBoard) "Ocultar tablero" else "Mostrar tablero",
                    tint = if (showBoard) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (showBoard) {
                IconButton(
                    onClick = {
                        boardFlipped = !boardFlipped
                        bannerText = if (boardFlipped) "Orientación: Negras abajo." else "Orientación: Blancas abajo."
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapVert,
                        contentDescription = if (boardFlipped) "Negras abajo" else "Blancas abajo",
                        tint = ChessVoiceColors.AccentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = {
                    val pgn = TwoPlayerMatchEngine.exportPgn(matchState, sharedClock.preset.label)
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("PGN 2 jugadores", pgn))
                    bannerText = "PGN copiado al portapapeles."
                },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copiar PGN", tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(17.dp))
            }
        }

        // Mini-barra compartida del reloj 7-segmentos (sin duplicar máquina de estados)
        val switchClockTurnManually: () -> Unit = {
            val next = sharedClock.tapSide(matchState.activeClockSide, SystemClock.elapsedRealtime())
            if (next != sharedClock) {
                onSharedClockChange(next)
                clockSoundPlayer.playClick(enabled = next.settings.soundsEnabled && !next.muted)
                triggerTwoPlayerHaptic(context, illegal = false, enabled = next.settings.vibratorEnabled)
            }
        }
        OtbMiniClockStrip(
            clock = sharedClock,
            onOpenFullClock = onOpenFullClock,
            onTogglePause = { onSharedClockChange(sharedClock.togglePause(SystemClock.elapsedRealtime())) },
            onSwitchTurn = switchClockTurnManually
        )

        // Estado compacto multi-enlace siempre visible (`Local / Wi-Fi / BT / Cola N / En vivo + ⚑ N`)
        val linkBadge = broadcastOutbox.statusBadge(linkStatus)
        val isReconnectingOrQueued = outboxPendingCount > 0 || linkStatus == MatchActiveLinkStatus.RECONNECTING
        Surface(
            color = if (isReconnectingOrQueued) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.SurfaceElevated,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (isReconnectingOrQueued) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                    RoundedCornerShape(10.dp)
                )
                .clickable { showMultiLinkDialog = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.QrCode2, contentDescription = "Enlace QR", tint = ChessVoiceColors.AccentCyan, modifier = Modifier.size(15.dp))
                    Text(
                        text = "$linkBadge · ${transportMode.labelEs}${if (linkConflictCount > 0) " · ⚑$linkConflictCount" else ""}" +
                            if (isReconnectingOrQueued) " · Reconectando" else "",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isReconnectingOrQueued) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text("Enlace / QR", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.AccentCyan)
            }
        }

        // Fila única compacta: Modo de reloj (Auto/Manual) + TTS + desplegable `Mesa` (Ruido + Editar PGN)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (matchState.clockSwitchMode == ClockSwitchMode.AUTO_ON_VOICE_MOVE) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentBlue,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        val nextMode = if (matchState.clockSwitchMode == ClockSwitchMode.AUTO_ON_VOICE_MOVE) {
                            ClockSwitchMode.MANUAL_TAP
                        } else {
                            ClockSwitchMode.AUTO_ON_VOICE_MOVE
                        }
                        matchState = matchState.copy(clockSwitchMode = nextMode)
                        bannerText = "Modo de reloj: ${nextMode.labelEs}"
                    }
            ) {
                Text(
                    text = "Reloj: ${if (matchState.clockSwitchMode == ClockSwitchMode.AUTO_ON_VOICE_MOVE) "Auto" else "Manual"}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (matchState.clockSwitchMode == ClockSwitchMode.AUTO_ON_VOICE_MOVE) ChessVoiceColors.OnEmerald else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            Surface(
                color = if (voiceEchoEnabled) ChessVoiceColors.AccentCyan.copy(alpha = 0.22f) else ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .border(
                        1.dp,
                        if (voiceEchoEnabled) ChessVoiceColors.AccentCyan else ChessVoiceColors.Divider,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable {
                        voiceEchoEnabled = !voiceEchoEnabled
                        bannerText = if (voiceEchoEnabled) "Eco TTS activado." else "Eco TTS silenciado."
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (voiceEchoEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "Eco TTS",
                        tint = if (voiceEchoEnabled) ChessVoiceColors.AccentCyan else ChessVoiceColors.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (voiceEchoEnabled) "TTS" else "Mute",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (voiceEchoEnabled) ChessVoiceColors.AccentCyan else ChessVoiceColors.TextSecondary
                    )
                }
            }
            Surface(
                color = if (showTableOptions) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .border(1.dp, if (showTableOptions) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                    .clickable { showTableOptions = !showTableOptions }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Default.Tune, contentDescription = "Opciones de mesa", tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(14.dp))
                    Text("Mesa", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.AccentGold)
                }
            }
        }

        // Panel desplegable compacto: Ruido, Modo de reloj y Perfiles PGN
        if (showTableOptions) {
            Surface(
                color = ChessVoiceColors.Surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ruido:", fontSize = 10.5.sp, color = ChessVoiceColors.TextSecondary)
                        TableVoiceSensitivity.entries.forEach { sens ->
                            val sel = matchState.voiceSensitivity == sens
                            Surface(
                                color = if (sel) ChessVoiceColors.AccentCyan.copy(alpha = 0.24f) else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, if (sel) ChessVoiceColors.AccentCyan else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                                    .clickable {
                                        matchState = matchState.copy(voiceSensitivity = sens)
                                        bannerText = "${sens.labelEs}: ${sens.descriptionEs}"
                                    }
                            ) {
                                Text(
                                    text = sens.labelEs,
                                    fontSize = 10.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (sel) ChessVoiceColors.AccentCyan else ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${matchState.whiteName} vs ${matchState.blackName} · ${matchState.eventName}",
                            fontSize = 10.5.sp,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Editar PGN",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentGold,
                            modifier = Modifier.clickable {
                                draftWhite = matchState.whiteName
                                draftBlack = matchState.blackName
                                draftEvent = matchState.eventName
                                showHeadersDialog = true
                            }
                        )
                    }
                }
            }
        }

        if (matchState.clockSwitchMode == ClockSwitchMode.MANUAL_TAP) {
            Button(
                onClick = switchClockTurnManually,
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(32.dp)
            ) {
                Text("Cambiar turno de reloj manualmente", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        // Tablero digital interactivo y colapsable (mismo motor, validación, reloj, sonido y BroadcastOutbox)
        if (showBoard) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val curBoard = remember(matchState.moves, matchState.initialFen) { matchState.currentBoard }
                val curLastMove = remember(matchState.moves, matchState.initialFen) { matchState.lastMove }
                ChessBoardView(
                    board = curBoard,
                    palette = preferences.toBoardPalette(),
                    pieceSet = preferences.pieceSet,
                    flipped = boardFlipped,
                    selectedSquare = selectedSquare,
                    legalTargets = legalTargets,
                    lastMove = curLastMove,
                    showCoordinates = preferences.showCoordinates,
                    showLegalHints = true,
                    enabled = !matchState.isFinished,
                    edgeToEdge = false,
                    onSquareClick = { tapped ->
                        val tapOut = TwoPlayerMatchEngine.handleSquareTap(
                            state = matchState,
                            clock = sharedClock,
                            selectedSquare = selectedSquare,
                            tappedSquare = tapped,
                            nowMs = SystemClock.elapsedRealtime()
                        )
                        when (tapOut) {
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
                    modifier = Modifier.widthIn(max = 280.dp)
                )
            }
        }

        // Dictado por turno (Voz + campo SAN/ES/EN)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = moveInput,
                onValueChange = { moveInput = it },
                placeholder = { Text("e4, Nf3, caballo efe tres…", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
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
                    contentDescription = if (micBlockedByTts) "Micrófono bloqueado durante eco TTS" else "Dictar jugada",
                    tint = if (micBlockedByTts) ChessVoiceColors.TextSecondary else ChessVoiceColors.OnEmerald
                )
            }
            IconButton(
                onClick = {
                    val boardBefore = matchState.currentBoard
                    val out = TwoPlayerMatchEngine.applyMoveInput(
                        state = matchState,
                        clock = sharedClock,
                        rawInput = moveInput,
                        nowMs = SystemClock.elapsedRealtime()
                    )
                    handleApplyOutcome(out, boardBefore)
                },
                modifier = Modifier
                    .size(44.dp)
                    .background(ChessVoiceColors.AccentBlue, RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Confirmar jugada", tint = Color.White)
            }
        }

        if (lastRecognizedText.isNotBlank()) {
            Text(
                text = "Reconocido: «$lastRecognizedText»${if (micBlockedByTts) " · Micrófono pausado (eco TTS)" else ""}",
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
                Text(
                    text = msg,
                    fontSize = 11.sp,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Chips de desambiguación de 1 toque (cuando el dictado coincide con > 1 jugada legal)
        if (pendingDisambiguation.isNotEmpty()) {
            Surface(
                color = ChessVoiceColors.AccentBlueSoft,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.AccentBlue, RoundedCornerShape(10.dp))
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Elige jugada exacta para «$disambiguationLabel»:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val boardBefore = matchState.currentBoard
                        pendingDisambiguation.forEach { cand ->
                            Button(
                                onClick = {
                                    val out = TwoPlayerMatchEngine.applyResolvedMove(
                                        state = matchState,
                                        clock = sharedClock,
                                        boardBefore = boardBefore,
                                        move = cand,
                                        nowMs = SystemClock.elapsedRealtime()
                                    )
                                    handleApplyOutcome(out, boardBefore)
                                },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    text = ChessMoveSpeechFormatter.formatDisambiguationChipLabel(boardBefore, cand),
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Planilla numerada en vivo (toca cualquier jugada para corregir o marcar)
        Surface(
            color = ChessVoiceColors.Surface.copy(alpha = 0.94f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 84.dp)
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Planilla en vivo (toca para editar/marcar)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.AccentGold)
                    if (matchState.flaggedMoveCount > 0) {
                        Text("⚑ ${matchState.flaggedMoveCount}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.ErrorCoral)
                    }
                }
                if (matchState.moves.isEmpty()) {
                    Text("Sin jugadas todavía. Dicta o escribe la primera jugada.", fontSize = 12.sp, color = ChessVoiceColors.TextSecondary)
                } else {
                    matchState.moves.chunked(2).forEach { pair ->
                        val w = pair[0]
                        val b = pair.getOrNull(1)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${w.moveNumber}.",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp,
                                color = ChessVoiceColors.TextSecondary
                            )
                            Surface(
                                color = if (w.flaggedForReview) ChessVoiceColors.AccentGoldSoft else Color.Transparent,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.clickable {
                                    editMoveText = w.san
                                    editMoveNote = w.note
                                    editingEntry = w
                                }
                            ) {
                                Text(
                                    text = "${w.san}${if (w.flaggedForReview) " ⚑" else ""}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    fontWeight = if (w.flaggedForReview) FontWeight.Bold else FontWeight.Normal,
                                    color = if (w.flaggedForReview) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (b != null) {
                                Surface(
                                    color = if (b.flaggedForReview) ChessVoiceColors.AccentGoldSoft else Color.Transparent,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        editMoveText = b.san
                                        editMoveNote = b.note
                                        editingEntry = b
                                    }
                                ) {
                                    Text(
                                        text = "${b.san}${if (b.flaggedForReview) " ⚑" else ""}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        fontWeight = if (b.flaggedForReview) FontWeight.Bold else FontWeight.Normal,
                                        color = if (b.flaggedForReview) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Controles de corrección: Deshacer / Editar última
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    matchState = TwoPlayerMatchEngine.undoLastMove(matchState)
                    selectedSquare = null
                    legalTargets = emptySet()
                    bannerText = matchState.lastFeedback
                },
                enabled = matchState.moves.isNotEmpty(),
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Deshacer", fontSize = 11.5.sp)
            }
            OutlinedButton(
                onClick = {
                    val last = matchState.moves.lastOrNull() ?: return@OutlinedButton
                    editMoveText = last.san
                    editMoveNote = last.note
                    editingEntry = last
                },
                enabled = matchState.moves.isNotEmpty(),
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Editar última", fontSize = 11.5.sp)
            }
        }

        // Cierre rápido 1-0 / 0-1 / 1/2-1/2
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                TwoPlayerMatchResult.WHITE_WIN,
                TwoPlayerMatchResult.DRAW,
                TwoPlayerMatchResult.BLACK_WIN
            ).forEach { r ->
                OutlinedButton(
                    onClick = {
                        matchState = TwoPlayerMatchEngine.closeWithResult(matchState, r)
                        bannerText = matchState.lastFeedback
                    },
                    modifier = Modifier.weight(1f).height(34.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text(r.pgnValue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Persistencia PGN y apertura directa en análisis/visor
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    val rec = TwoPlayerMatchEngine.toSavedGameRecord(matchState, sharedClock)
                    onSaveToLibrary(rec)
                    bannerText = "Partida guardada en Historial."
                },
                enabled = matchState.moves.isNotEmpty(),
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Guardar PGN", fontSize = 11.5.sp)
            }
            Button(
                onClick = {
                    val rec = TwoPlayerMatchEngine.toSavedGameRecord(matchState, sharedClock)
                    onSaveAndOpenAnalysis(rec)
                },
                enabled = matchState.moves.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                modifier = Modifier.weight(1.2f).height(40.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Analytics, contentDescription = null, tint = ChessVoiceColors.OnEmerald, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Abrir en análisis", color = ChessVoiceColors.OnEmerald, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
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
