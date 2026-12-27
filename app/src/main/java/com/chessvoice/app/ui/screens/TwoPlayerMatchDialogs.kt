package com.chessvoice.app.ui.screens

import com.chessvoice.app.BuildConfig
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.chessvoice.app.ui.components.clickableWithBubble
import com.chessvoice.app.ui.components.rememberBubbleClick
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.tactics.LiveMirrorClient
import com.chessvoice.app.core.tactics.LivePresenceClient
import com.chessvoice.app.ui.components.AnimatedVoiceStatusDot
import com.chessvoice.app.ui.components.BlindfoldTwoPlayerLastMoveBridge
import com.chessvoice.app.ui.components.motionSizeTransition
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.ClockSwitchMode
import com.chessvoice.core.data.DiscoveredLanPeer
import com.chessvoice.core.data.LiveMirrorChannelConfig
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.LocalPlayerSide
import com.chessvoice.core.data.MatchActiveLinkStatus
import com.chessvoice.core.data.MatchChallengeStatus
import com.chessvoice.core.data.MatchDeviceRole
import com.chessvoice.core.data.MatchEventJournal
import com.chessvoice.core.data.MatchPairingInfo
import com.chessvoice.core.data.MatchPeerDiscoveryCodec
import com.chessvoice.core.data.MatchTransportMode
import com.chessvoice.core.data.PendingChallenge
import com.chessvoice.core.data.PresenceListFilter
import com.chessvoice.core.data.PresenceUser
import com.chessvoice.core.data.TableVoiceSensitivity
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchState
import com.chessvoice.core.data.UserPresenceStatus
import com.chessvoice.core.data.formatTwoPhoneConnectionBadge

/**
 * Controlador ligero de estado para la configuración de transmisión en vivo (`AUT-55`).
 * Mantiene `mode`, `tournamentRef` y `boardUid` fuera de `TwoPlayerMatchScreen` para no
 * incrementar registros Dalvik (`MAX_DEX_REGISTERS <= 228 < 256`).
 */
internal object LiveMirrorSessionConfigState {
    var config by mutableStateOf(LiveMirrorChannelConfig())
        private set
    var pendingDrawOffer by mutableStateOf(false)
    var pendingDrawOfferByLabel by mutableStateOf("")

    fun update(next: LiveMirrorChannelConfig) {
        config = next
    }

    fun selectMode(mode: com.chessvoice.core.data.BroadcastChannelMode) {
        config = config.withMode(mode)
    }

    fun updateTournamentRef(raw: String) {
        config = config.withTournamentRef(raw)
    }

    fun updateBoardUid(raw: String) {
        config = config.withBoardUid(raw)
    }

    fun openDrawOffer(offeringSideLabel: String) {
        pendingDrawOfferByLabel = offeringSideLabel
        pendingDrawOffer = true
    }

    fun clearDrawOffer() {
        pendingDrawOffer = false
        pendingDrawOfferByLabel = ""
    }

    val modeSyncCoordinator = com.chessvoice.core.data.SharedModeSyncCoordinator()
    var modeSyncStatusText by mutableStateOf("")
    var challengeModeProposal by mutableStateOf(com.chessvoice.core.data.ChallengeModeProposal())
    var incomingChallengeMode by mutableStateOf<com.chessvoice.core.data.ChallengeModeProposal?>(null)
    var entryMode by mutableStateOf(com.chessvoice.core.data.TwoPlayerEntryMode.ONLINE_TWO_DEVICES)
    var sameDeviceEnabled by mutableStateOf(false)
    var sameDeviceOrientation by mutableStateOf(com.chessvoice.core.data.SameDeviceOrientationMode.FACE_TO_FACE)
    var selectedTimeControl by mutableStateOf(com.chessvoice.core.data.TimeControlPreset.DEFAULT)

    val isUnlimitedTime: Boolean
        get() = selectedTimeControl.isUnlimited

    fun selectTimeControl(tc: com.chessvoice.core.data.TimeControlPreset, isLocked: Boolean): Boolean {
        if (isLocked) return false
        selectedTimeControl = tc
        challengeModeProposal = challengeModeProposal.copy(timeControl = tc)
        return true
    }

    val isOfflineSameDevice: Boolean
        get() = entryMode == com.chessvoice.core.data.TwoPlayerEntryMode.OFFLINE_SAME_DEVICE || sameDeviceEnabled

    fun selectEntryMode(mode: com.chessvoice.core.data.TwoPlayerEntryMode, isLocked: Boolean = false): Boolean {
        if (isLocked) return false
        entryMode = mode
        sameDeviceEnabled = mode == com.chessvoice.core.data.TwoPlayerEntryMode.OFFLINE_SAME_DEVICE
        if (sameDeviceEnabled) {
            sameDeviceOrientation = com.chessvoice.core.data.SameDeviceOrientationMode.FACE_TO_FACE
        }
        return true
    }

    fun toggleSameDevice(isLocked: Boolean): Boolean {
        if (isLocked) return false
        val next = !sameDeviceEnabled
        return selectEntryMode(
            if (next) com.chessvoice.core.data.TwoPlayerEntryMode.OFFLINE_SAME_DEVICE
            else com.chessvoice.core.data.TwoPlayerEntryMode.ONLINE_TWO_DEVICES,
            isLocked = false
        )
    }

    fun selectSameDeviceOrientation(mode: com.chessvoice.core.data.SameDeviceOrientationMode, isLocked: Boolean): Boolean {
        if (isLocked) return false
        sameDeviceOrientation = mode
        return true
    }

    fun refreshModeSyncStatus(status: com.chessvoice.core.data.SharedMatchModeLockStatus) {
        modeSyncStatusText = if (status == com.chessvoice.core.data.SharedMatchModeLockStatus.SYNCED) "" else status.labelEs
    }

    fun currentChallengeProposal(): com.chessvoice.core.data.ChallengeModeProposal =
        challengeModeProposal.copy(
            officialTournament = config.mode == com.chessvoice.core.data.BroadcastChannelMode.OFFICIAL_BROADCAST,
            epoch = modeSyncCoordinator.sessionEpoch,
            timeControl = selectedTimeControl
        )

    fun applyAgreedChallengeMode(proposal: com.chessvoice.core.data.ChallengeModeProposal) {
        val nextChannel = if (proposal.officialTournament) {
            com.chessvoice.core.data.BroadcastChannelMode.OFFICIAL_BROADCAST
        } else {
            com.chessvoice.core.data.BroadcastChannelMode.CASUAL_MIRROR
        }
        config = config.withMode(nextChannel)
        selectedTimeControl = proposal.timeControl
        challengeModeProposal = proposal
        incomingChallengeMode = null
        refreshModeSyncStatus(com.chessvoice.core.data.SharedMatchModeLockStatus.SYNCED)
    }

    fun reset() {
        config = LiveMirrorChannelConfig()
        clearDrawOffer()
        modeSyncCoordinator.rotateEpochForNewMatch()
        modeSyncStatusText = ""
        incomingChallengeMode = null
    }
}

/**
 * Diálogos extraídos de `TwoPlayerMatchScreen` (`HOTFIX-AUT32-REGRESSION`) para mantener
 * la presión de registros Dalvik muy por debajo del límite de 256 (`VerifyError` R8/ART).
 * Conserva el 100 % de las funciones de `AUT-29`..`AUT-32` y conecta `LiveMirrorModeConfigDialog` (`AUT-55`).
 */
@Composable
internal fun TwoPlayerTableOptionsDialog(
    matchState: TwoPlayerMatchState,
    voiceEchoEnabled: Boolean,
    onSelectClockSwitchMode: (ClockSwitchMode) -> Unit,
    onSelectVoiceSensitivity: (TableVoiceSensitivity) -> Unit,
    onToggleRevealOnGameOver: () -> Unit,
    onToggleAutoMicOnTurn: () -> Unit,
    onToggleClockSound: () -> Unit,
    onToggleVoiceEcho: () -> Unit,
    onApplyTimeControl: (com.chessvoice.core.data.TimeControlPreset) -> Unit = {},
    onOpenHeadersDialog: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showLiveMirrorDialog by remember { mutableStateOf(false) }
    val mirrorConfig = LiveMirrorSessionConfigState.config

    if (showLiveMirrorDialog) {
        LiveMirrorModeConfigDialog(
            selectedMode = mirrorConfig.mode,
            tournamentRef = mirrorConfig.tournamentRef,
            boardUid = mirrorConfig.boardUid,
            onSelectMode = { LiveMirrorSessionConfigState.selectMode(it) },
            onTournamentRefChange = { LiveMirrorSessionConfigState.updateTournamentRef(it) },
            onBoardUidChange = { LiveMirrorSessionConfigState.updateBoardUid(it) },
            onShareMirror = {
                val activeConfig = LiveMirrorSessionConfigState.config
                showLiveMirrorDialog = false
                onDismiss()
                LiveMirrorClient.shareAndPushMatchMirror(
                    context = context,
                    matchState = matchState,
                    clockLabel = "",
                    config = activeConfig,
                    afterOverlayDismiss = true
                )
            },
            onDismiss = { showLiveMirrorDialog = false }
        )
        return
    }

    val isModeLocked = LiveMirrorSessionConfigState.modeSyncCoordinator.isModeLocked(matchState)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = { Text("Opciones de mesa", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Modalidad de partida:", fontSize = 11.5.sp, color = ChessVoiceColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    com.chessvoice.core.data.TwoPlayerEntryMode.entries.forEach { em ->
                        val sel = LiveMirrorSessionConfigState.entryMode == em
                        Surface(
                            color = if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                                .clickableWithBubble { LiveMirrorSessionConfigState.selectEntryMode(em, isModeLocked) }
                        ) {
                            Text(
                                text = em.shortLabelEs,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                color = if (sel) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
                if (LiveMirrorSessionConfigState.isOfflineSameDevice) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                        com.chessvoice.core.data.SameDeviceOrientationMode.entries.forEach { om ->
                            val sel = LiveMirrorSessionConfigState.sameDeviceOrientation == om
                            Surface(
                                color = if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                                    .clickableWithBubble { LiveMirrorSessionConfigState.selectSameDeviceOrientation(om, isModeLocked) }
                            ) {
                                Text(
                                    text = om.labelEs,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = if (sel) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
                if (isModeLocked) {
                    Text(
                        com.chessvoice.core.data.SharedModeSyncCoordinator.MODE_LOCKED_MESSAGE,
                        fontSize = 10.sp,
                        color = ChessVoiceColors.AccentGold
                    )
                }
                Text("Modo de cambio de reloj:", fontSize = 11.5.sp, color = ChessVoiceColors.TextSecondary)
                var localProCfg by remember { mutableStateOf(com.chessvoice.core.data.ActiveSessionProClockHolder.twoPlayerProConfig) }
                com.chessvoice.app.ui.components.ClassicTimeControlPicker(
                    selected = LiveMirrorSessionConfigState.selectedTimeControl,
                    enabled = !isModeLocked,
                    compact = true,
                    proConfig = localProCfg,
                    onProConfigChange = { nextCfg ->
                        localProCfg = nextCfg
                        com.chessvoice.core.data.ActiveSessionProClockHolder.twoPlayerProConfig = nextCfg
                    },
                    lockedNotice = "Tiempo fijado durante la partida — aplica en Nueva partida o Revancha.",
                    onSelect = { tc ->
                        if (LiveMirrorSessionConfigState.selectTimeControl(tc, isModeLocked)) {
                            onApplyTimeControl(tc)
                        }
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ClockSwitchMode.entries.forEach { mode ->
                        val sel = matchState.clockSwitchMode == mode
                        Surface(
                            color = if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                                .clickableWithBubble { onSelectClockSwitchMode(mode) }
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
                                .clickableWithBubble { onSelectVoiceSensitivity(sens) }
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
                    onClick = rememberBubbleClick(onToggleRevealOnGameOver),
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
                    onClick = rememberBubbleClick(onToggleAutoMicOnTurn),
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
                    onClick = rememberBubbleClick(onToggleClockSound),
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
                    onClick = rememberBubbleClick(onToggleVoiceEcho),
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
                    onClick = rememberBubbleClick { showLiveMirrorDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "Transmisión: ${mirrorConfig.summaryLabelEs}",
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = rememberBubbleClick(onOpenHeadersDialog),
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
            TextButton(onClick = rememberBubbleClick(onDismiss)) {
                Text("Listo", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold)
            }
        }
    )
}

/**
 * Agrupador de estado de enlace/diálogos para reducir la presión de registros Dalvik en
 * `TwoPlayerMatchScreen` (`HOTFIX-AUT32-REGRESSION`: `< 256` registros sin quitar funciones).
 */
internal class TwoPlayerLinkUiHolder(initialPairing: MatchPairingInfo) {
    var pairingInfo by mutableStateOf(initialPairing)
    var challengeStatus by mutableStateOf(MatchChallengeStatus.IDLE)
    var pendingChallenge by mutableStateOf<PendingChallenge?>(null)
    var linkedPeerName by mutableStateOf("")
    var discoveredPeers by mutableStateOf<List<DiscoveredLanPeer>>(emptyList())
    var peerSearchQuery by mutableStateOf("")
    var transportMode by mutableStateOf(MatchTransportMode.AUTO)
    var deviceRole by mutableStateOf(MatchDeviceRole.PLAYER)
    var linkStatus by mutableStateOf(MatchActiveLinkStatus.LOCAL)
    var lanPeerInput by mutableStateOf("")
    var relayUrlInput by mutableStateOf("")
    var joinCodeInput by mutableStateOf("")
    var lastSyncLabel by mutableStateOf("")
    var multiLinkHint by mutableStateOf<String?>(null)
    var showAdvancedDiagnostics by mutableStateOf(false)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TwoPlayerMultiLinkDialog(
    context: Context,
    matchState: TwoPlayerMatchState,
    linkUi: TwoPlayerLinkUiHolder,
    outboxPendingCount: Int,
    eventJournal: MatchEventJournal,
    onAssignLocalSide: (LocalPlayerSide) -> Unit,
    onChallengePeer: (DiscoveredLanPeer) -> Unit,
    onRequestUnlink: () -> Unit,
    onConflictResolved: () -> Unit,
    onManualLinkParsed: (MatchPairingInfo) -> Unit,
    onBannerMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val pairingInfo = linkUi.pairingInfo
    val transportMode = linkUi.transportMode
    val deviceRole = linkUi.deviceRole
    val linkStatus = linkUi.linkStatus
    val challengeStatus = linkUi.challengeStatus
    val pendingChallenge = linkUi.pendingChallenge
    val linkedPeerName = linkUi.linkedPeerName
    val discoveredPeers = linkUi.discoveredPeers
    val peerSearchQuery = linkUi.peerSearchQuery
    val lanPeerInput = linkUi.lanPeerInput
    val relayUrlInput = linkUi.relayUrlInput
    val joinCodeInput = linkUi.joinCodeInput
    val lastSyncLabel = linkUi.lastSyncLabel
    val multiLinkHint = linkUi.multiLinkHint
    val showAdvancedDiagnostics = linkUi.showAdvancedDiagnostics
    val onPeerSearchQueryChange: (String) -> Unit = { linkUi.peerSearchQuery = it }
    val onLanPeerInputChange: (String) -> Unit = { linkUi.lanPeerInput = it }
    val onRelayUrlInputChange: (String) -> Unit = { linkUi.relayUrlInput = it }
    val onJoinCodeInputChange: (String) -> Unit = { linkUi.joinCodeInput = it }
    val onSelectTransportMode: (MatchTransportMode) -> Unit = { mode ->
        linkUi.transportMode = mode
        linkUi.pairingInfo = linkUi.pairingInfo.copy(transportMode = mode)
        linkUi.multiLinkHint = "Canal seleccionado: ${mode.labelEs}"
    }
    val onSelectDeviceRole: (MatchDeviceRole) -> Unit = { linkUi.deviceRole = it }
    val onToggleAdvancedDiagnostics: () -> Unit = { linkUi.showAdvancedDiagnostics = !linkUi.showAdvancedDiagnostics }
    val qrPayload = pairingInfo.copy(transportMode = transportMode, hostHint = lanPeerInput.trim()).toQrPayload()
    val isLichess = relayUrlInput.contains("lichess", ignoreCase = true)
    val lifecycleOwner = LocalLifecycleOwner.current
    val localIdentity = remember(context) { LivePresenceClient.loadLocalIdentity(context) }
    var presenceFilter by remember { mutableStateOf(PresenceListFilter.ALL) }
    var remotePresenceUsers by remember { mutableStateOf<List<PresenceUser>>(emptyList()) }
    var remotePresenceAvailable by remember { mutableStateOf(false) }
    var presenceNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var presenceWindowMs by remember { mutableLongStateOf(LivePresencePolicy.ONLINE_WINDOW_MS) }

    LaunchedEffect(lifecycleOwner, localIdentity) {
        while (true) {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                // Heartbeat global gestionado por MainActivity (AUT-97); solo consultar snapshot con serverNowMs.
                val snapshot = LivePresenceClient.shared.fetchPresenceSnapshot(localIdentity?.playerId.orEmpty())
                if (snapshot != null) {
                    remotePresenceUsers = snapshot.users
                    presenceNowMs = snapshot.serverNowMs
                    presenceWindowMs = snapshot.onlineWindowMs
                    remotePresenceAvailable = true
                } else {
                    presenceNowMs = System.currentTimeMillis()
                    remotePresenceAvailable = false
                }
            }
            kotlinx.coroutines.delay(LivePresencePolicy.PING_INTERVAL_MS)
        }
    }

    val combinedEntries = remember(discoveredPeers, remotePresenceUsers, peerSearchQuery, presenceFilter, presenceNowMs, presenceWindowMs, localIdentity) {
        LivePresencePolicy.mergeLanAndRemote(
            lanPeers = discoveredPeers,
            remoteUsers = remotePresenceUsers,
            nowMs = presenceNowMs,
            query = peerSearchQuery,
            filter = presenceFilter,
            excludePlayerId = localIdentity?.playerId.orEmpty(),
            windowMs = presenceWindowMs
        )
    }
    val onlineCount = remember(discoveredPeers, remotePresenceUsers, presenceNowMs, presenceWindowMs, localIdentity) {
        LivePresencePolicy.mergeLanAndRemote(
            lanPeers = discoveredPeers,
            remoteUsers = remotePresenceUsers,
            nowMs = presenceNowMs,
            filter = PresenceListFilter.ONLINE,
            excludePlayerId = localIdentity?.playerId.orEmpty(),
            windowMs = presenceWindowMs
        ).size
    }
    val canUnlink = linkStatus != MatchActiveLinkStatus.LOCAL || lanPeerInput.isNotBlank() || pendingChallenge != null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = { Text("Desafiar y enlazar", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            onClick = rememberBubbleClick(onRequestUnlink),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("Desvincular", fontSize = 10.5.sp, color = ChessVoiceColors.ErrorCoral, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                OutlinedTextField(
                    value = peerSearchQuery,
                    onValueChange = onPeerSearchQueryChange,
                    label = { Text("Buscar por cuenta o correo", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val chProposal = LiveMirrorSessionConfigState.currentChallengeProposal()
                Text("Modo del desafío: ${chProposal.labelEs}", fontSize = 10.5.sp, color = ChessVoiceColors.AccentCyan, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val chips = listOf(
                        Triple("Tablero", chProposal.inputMode == com.chessvoice.core.data.TwoPlayerInputMode.SCORE_BOARD) {
                            LiveMirrorSessionConfigState.challengeModeProposal = chProposal.copy(inputMode = com.chessvoice.core.data.TwoPlayerInputMode.SCORE_BOARD)
                        },
                        Triple("Voz", chProposal.inputMode == com.chessvoice.core.data.TwoPlayerInputMode.VOICE) {
                            LiveMirrorSessionConfigState.challengeModeProposal = chProposal.copy(inputMode = com.chessvoice.core.data.TwoPlayerInputMode.VOICE)
                        },
                        Triple("A ciegas", chProposal.blindfoldEnabled && !chProposal.blindfoldStrict) {
                            val nextBlind = !(chProposal.blindfoldEnabled && !chProposal.blindfoldStrict)
                            LiveMirrorSessionConfigState.challengeModeProposal = chProposal.copy(
                                blindfoldEnabled = nextBlind,
                                blindfoldStrict = false
                            )
                        },
                        Triple("A ciegas pactado", chProposal.blindfoldStrict) {
                            val nextStrict = !chProposal.blindfoldStrict
                            LiveMirrorSessionConfigState.challengeModeProposal = chProposal.copy(
                                blindfoldEnabled = nextStrict,
                                blindfoldStrict = nextStrict
                            )
                        },
                        Triple("Oficial", chProposal.officialTournament) {
                            val nextOff = !chProposal.officialTournament
                            LiveMirrorSessionConfigState.selectMode(
                                if (nextOff) com.chessvoice.core.data.BroadcastChannelMode.OFFICIAL_BROADCAST
                                else com.chessvoice.core.data.BroadcastChannelMode.CASUAL_MIRROR
                            )
                            LiveMirrorSessionConfigState.challengeModeProposal = chProposal.copy(officialTournament = nextOff)
                        }
                    )
                    chips.forEach { (label, sel, onClickChip) ->
                        Surface(
                            color = if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .border(1.dp, if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider, RoundedCornerShape(6.dp))
                                .clickableWithBubble { onClickChip() }
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Color.White else ChessVoiceColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "Ritmo del desafío: ${chProposal.timeControl.labelEs}",
                    fontSize = 10.5.sp,
                    color = ChessVoiceColors.TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                com.chessvoice.app.ui.components.ClassicTimeControlPicker(
                    selected = LiveMirrorSessionConfigState.selectedTimeControl,
                    enabled = !LiveMirrorSessionConfigState.modeSyncCoordinator.isModeLocked(matchState),
                    compact = true,
                    lockedNotice = "Tiempo fijado durante la partida.",
                    onSelect = { tc ->
                        LiveMirrorSessionConfigState.selectTimeControl(
                            tc,
                            LiveMirrorSessionConfigState.modeSyncCoordinator.isModeLocked(matchState)
                        )
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (remotePresenceAvailable) "Jugadores (${combinedEntries.size} · $onlineCount en línea):" else "Conectados en Wi-Fi / LAN (${combinedEntries.size}):",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        PresenceListFilter.entries.forEach { f ->
                            val sel = presenceFilter == f
                            Surface(
                                color = if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .border(1.dp, if (sel) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider, RoundedCornerShape(6.dp))
                                    .clickableWithBubble { presenceFilter = f }
                            ) {
                                Text(
                                    text = f.labelEs,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
                if (combinedEntries.isEmpty()) {
                    Surface(color = ChessVoiceColors.SurfaceElevated, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (presenceFilter == PresenceListFilter.ONLINE) {
                                "No hay jugadores conectados ahora. Abre «2 jugadores» en el otro celular."
                            } else {
                                "Buscando jugadores en tu red Wi-Fi… Abre «2 jugadores» en el otro celular."
                            },
                            fontSize = 10.5.sp,
                            color = ChessVoiceColors.TextSecondary,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                } else {
                    combinedEntries.take(20).forEach { entry ->
                        val isOnline = entry.status == UserPresenceStatus.ONLINE
                        val lanPeer = entry.lanPeer
                        val dotColor = if (isOnline) ChessVoiceColors.AccentEmerald else Color(0xFF7B8794)
                        val relLabel = LivePresencePolicy.formatRelativeLastSeen(entry.lastSeenMs, presenceNowMs)
                        val statusLine = buildString {
                            append(if (isOnline) "En línea" else relLabel)
                            if (entry.isLanLocal) {
                                append(if (BuildConfig.DEBUG && lanPeer != null) " · ${lanPeer.hostOnly}" else " · Wi-Fi")
                            } else if (entry.countryCode.isNotBlank()) {
                                append(" · ${entry.countryCode}")
                            }
                            if (entry.busy) append(" · Ocupado")
                        }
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.displayName,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ChessVoiceColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = statusLine,
                                            fontSize = 9.5.sp,
                                            color = when {
                                                entry.busy -> ChessVoiceColors.AccentGold
                                                isOnline -> ChessVoiceColors.AccentEmerald
                                                else -> ChessVoiceColors.TextSecondary
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (isOnline && lanPeer != null) {
                                    Button(
                                        onClick = rememberBubbleClick { onChallengePeer(lanPeer) },
                                        enabled = !entry.busy,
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
                }

                Text("Modo de conexión:", fontSize = 11.sp, color = ChessVoiceColors.TextSecondary)
                FlowRow(
                    modifier = Modifier.fillMaxWidth().motionSizeTransition(),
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
                                .clickableWithBubble { onSelectTransportMode(mode) }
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
                                .clickableWithBubble { onAssignLocalSide(side) }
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
                    onClick = rememberBubbleClick { onAssignLocalSide(TwoPlayerMatchEngine.swapLocalSide(matchState).localSide) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("Cambiar colores (Blancas ↔ Negras)", fontSize = 11.sp) }

                if (BuildConfig.DEBUG) {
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
                                    .clickableWithBubble { onSelectDeviceRole(role) }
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
                            onValueChange = onRelayUrlInputChange,
                            label = { Text("URL Relay / Lichess Broadcast (HTTPS, sin token)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                multiLinkHint?.let { Text(it, fontSize = 10.5.sp, color = ChessVoiceColors.TextSecondary) }
                if (BuildConfig.DEBUG) {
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
                                                onClick = rememberBubbleClick {
                                                    eventJournal.resolveConflict(c.seq, primary.moveSan, primary.moveUci)
                                                    onConflictResolved()
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) { Text("Usar ${primary.moveSan}", fontSize = 10.sp) }
                                        }
                                        OutlinedButton(
                                            onClick = rememberBubbleClick {
                                                eventJournal.resolveConflict(c.seq, c.moveSan, c.moveUci)
                                                onConflictResolved()
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) { Text("Usar ${c.moveSan}", fontSize = 10.sp) }
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Sin internet: activa la Zona Wi-Fi en un celular y conecta el otro a esa red.",
                        fontSize = 10.sp,
                        color = ChessVoiceColors.TextSecondary,
                        modifier = Modifier.padding(8.dp)
                    )
                }

                if (BuildConfig.DEBUG) {
                    Surface(
                        color = ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickableWithBubble { onToggleAdvancedDiagnostics() }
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
                            onValueChange = onLanPeerInputChange,
                            label = { Text("IP:puerto manual (opcional)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = onJoinCodeInputChange,
                            label = { Text("Código o URI QR (opcional)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = rememberBubbleClick {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cb?.setPrimaryClip(ClipData.newPlainText("QR Mesa Reyes", qrPayload))
                                    onBannerMessage("URI QR copiado (${pairingInfo.shortCode}).")
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("Copiar QR", fontSize = 11.sp) }
                            OutlinedButton(
                                onClick = rememberBubbleClick {
                                    val parsed = MatchPairingInfo.parseQrPayload(joinCodeInput)
                                    if (parsed != null) {
                                        onManualLinkParsed(parsed)
                                    } else {
                                        onBannerMessage("Código o URI QR no válido.")
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("Vincular", fontSize = 11.sp) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = rememberBubbleClick(onDismiss)) { Text("Listo", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
internal fun LiveMirrorModeConfigDialog(
    selectedMode: com.chessvoice.core.data.BroadcastChannelMode,
    tournamentRef: String,
    boardUid: String,
    onSelectMode: (com.chessvoice.core.data.BroadcastChannelMode) -> Unit,
    onTournamentRefChange: (String) -> Unit,
    onBoardUidChange: (String) -> Unit,
    onShareMirror: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = { Text("Transmisión en vivo", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Canal de publicación:", fontSize = 11.5.sp, color = ChessVoiceColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    com.chessvoice.core.data.BroadcastChannelMode.entries.forEach { mode ->
                        val sel = selectedMode == mode
                        Surface(
                            color = if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                                .clickableWithBubble { onSelectMode(mode) }
                        ) {
                            Text(
                                text = mode.labelEs,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                color = if (sel) Color.White else ChessVoiceColors.TextSecondary,
                                modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
                            )
                        }
                    }
                }
                if (selectedMode == com.chessvoice.core.data.BroadcastChannelMode.OFFICIAL_BROADCAST) {
                    OutlinedTextField(
                        value = tournamentRef,
                        onValueChange = { onTournamentRefChange(it.take(60)) },
                        label = { Text("Referencia de torneo (opcional)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = boardUid,
                        onValueChange = { onBoardUidChange(it.take(40)) },
                        label = { Text("ID de mesa / boardUid (opcional)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Fair play: en modo torneo las mejores jugadas se ocultan en vivo y se habilitan al cerrar. El resultado pasa a cola pending_arbiter.",
                        fontSize = 10.sp,
                        color = ChessVoiceColors.AccentGold
                    )
                } else {
                    Text(
                        text = "Espejo propio sin token con expiración automática de 1 hora.",
                        fontSize = 10.sp,
                        color = ChessVoiceColors.TextSecondary
                    )
                }
                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val relayLabel = LiveMirrorClient.relayStatusLabelEs(LiveMirrorClient.shared.lastRelayStatus)
                    val propSuffix = if (LiveMirrorClient.shared.lastProposalSubmitted) " · Propuesta enviada" else ""
                    Text(
                        text = "Estado relé: $relayLabel$propSuffix",
                        fontSize = 10.sp,
                        color = ChessVoiceColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                OutlinedButton(
                    onClick = rememberBubbleClick(onShareMirror),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Compartir enlace espejo", fontSize = 11.5.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = rememberBubbleClick(onDismiss)) {
                Text("Listo", color = ChessVoiceColors.AccentBlue, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
internal fun TwoPlayerScoresheetCard(
    context: Context,
    matchState: TwoPlayerMatchState,
    sharedClockLabel: String,
    replayState: com.chessvoice.core.data.GameReplayState,
    onJumpToPly: (Int) -> Unit,
    onPgnCopied: () -> Unit
) {
    val mirrorConfig = LiveMirrorSessionConfigState.config
    var copiedNotice by remember { mutableStateOf("") }
    val bridgeLastMove = matchState.lastMoveAtPly(replayState.currentPly.coerceIn(0, matchState.moves.size))
    SideEffect {
        BlindfoldTwoPlayerLastMoveBridge.current = bridgeLastMove
    }
    DisposableEffect(Unit) {
        onDispose { BlindfoldTwoPlayerLastMoveBridge.clear() }
    }
    LaunchedEffect(matchState.moves.size, matchState.result, mirrorConfig) {
        LiveMirrorClient.autoSyncMatchSnapshotAsync(
            matchState = matchState,
            clockLabel = sharedClockLabel,
            config = mirrorConfig
        )
    }
    LaunchedEffect(copiedNotice) {
        if (copiedNotice.isNotEmpty()) {
            kotlinx.coroutines.delay(2_200L)
            copiedNotice = ""
        }
    }
    Surface(
        color = ChessVoiceColors.Surface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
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
                Text(
                    "Planilla (${matchState.moves.size} semijug.)",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.AccentGold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (matchState.flaggedMoveCount > 0) {
                        Text(
                            "⚑ ${matchState.flaggedMoveCount}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.ErrorCoral
                        )
                    }
                    Surface(
                        color = ChessVoiceColors.AccentBlue.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .border(1.dp, ChessVoiceColors.AccentBlue.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .clickableWithBubble {
                                LiveMirrorClient.shareAndPushMatchMirror(
                                    context = context,
                                    matchState = matchState,
                                    clockLabel = sharedClockLabel,
                                    config = mirrorConfig,
                                    afterOverlayDismiss = false
                                )
                            }
                    ) {
                        Text(
                            text = "Espejo",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentBlue,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = ChessVoiceColors.AccentGold.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .clickableWithBubble {
                                val rawPgn = TwoPlayerMatchEngine.exportPgn(matchState, sharedClockLabel)
                                LiveMirrorClient.copyAndSharePgn(
                                    context = context,
                                    rawPgn = rawPgn,
                                    afterOverlayDismiss = false
                                )
                            }
                    ) {
                        Text(
                            text = "Lichess",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentGold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = ChessVoiceColors.AccentCyan.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .border(1.dp, ChessVoiceColors.AccentCyan.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                            .clickableWithBubble {
                                val pgn = com.chessvoice.core.data.LichessPgnExporter.sanitizeRawPgnForExport(
                                    TwoPlayerMatchEngine.exportPgn(matchState, sharedClockLabel)
                                )
                                LiveMirrorClient.copyToClipboard(context, "PGN 2 jugadores", pgn)
                                copiedNotice = "PGN copiado al portapapeles."
                                onPgnCopied()
                            }
                    ) {
                        Text(
                            text = "Copiar PGN",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentCyan,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            if (copiedNotice.isNotEmpty()) {
                Text(
                    text = copiedNotice,
                    fontSize = 10.sp,
                    color = ChessVoiceColors.AccentEmerald,
                    maxLines = 1
                )
            }
            if (matchState.moves.isEmpty()) {
                Text("Sin jugadas todavía.", fontSize = 12.sp, color = ChessVoiceColors.TextSecondary)
            } else {
                matchState.moves.chunked(2).forEach { pair ->
                    val w = pair[0]
                    val b = pair.getOrNull(1)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${w.moveNumber}.",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                        val wActive = replayState.currentPly == w.ply
                        Surface(
                            color = when {
                                wActive -> ChessVoiceColors.AccentBlueSoft
                                w.flaggedForReview -> ChessVoiceColors.AccentGoldSoft
                                else -> Color.Transparent
                            },
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.clickableWithBubble { onJumpToPly(w.ply) }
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
                                modifier = Modifier.clickableWithBubble { onJumpToPly(b.ply) }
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
}

@Composable
internal fun TwoPlayerModeToggleRow(
    inputMode: com.chessvoice.core.data.TwoPlayerInputMode,
    blindfoldEnabled: Boolean,
    voicePipelineStateName: String = "IDLE",
    isAppPaused: Boolean = false,
    isReviewingReplay: Boolean = false,
    isModeLocked: Boolean = false,
    onSelectInputMode: (com.chessvoice.core.data.TwoPlayerInputMode) -> Unit,
    onToggleBlindfold: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
    Row(
        modifier = Modifier.fillMaxWidth().alpha(if (isModeLocked) 0.62f else 1f),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        com.chessvoice.core.data.TwoPlayerInputMode.entries.forEach { mode ->
            val sel = inputMode == mode
            Surface(
                color = if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .border(1.dp, if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                    .clickableWithBubble { onSelectInputMode(mode) }
            ) {
                if (mode == com.chessvoice.core.data.TwoPlayerInputMode.VOICE) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                    ) {
                        AnimatedVoiceStatusDot(
                            pipelineStateName = voicePipelineStateName,
                            isAppPaused = isAppPaused,
                            isReviewingReplay = isReviewingReplay
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Voz",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) Color.White else ChessVoiceColors.TextSecondary
                        )
                    }
                } else {
                    Text(
                        text = "Tablero",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = if (sel) Color.White else ChessVoiceColors.TextSecondary,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
        }
        Surface(
            color = if (blindfoldEnabled) ChessVoiceColors.AccentGold else ChessVoiceColors.SurfaceElevated,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .weight(1f)
                .border(1.dp, if (blindfoldEnabled) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                .clickableWithBubble(onClick = onToggleBlindfold)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = if (blindfoldEnabled) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = "A ciegas",
                    tint = if (blindfoldEnabled) Color(0xFF1A1E20) else ChessVoiceColors.TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "A ciegas",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (blindfoldEnabled) Color(0xFF1A1E20) else ChessVoiceColors.TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
    val statusNote = when {
        isModeLocked -> com.chessvoice.core.data.SharedModeSyncCoordinator.MODE_LOCKED_MESSAGE
        LiveMirrorSessionConfigState.modeSyncStatusText.isNotBlank() -> LiveMirrorSessionConfigState.modeSyncStatusText
        else -> ""
    }
    if (statusNote.isNotBlank()) {
        Text(
            text = statusNote,
            fontSize = 10.sp,
            color = if (isModeLocked) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentCyan,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    }
}

@Composable
internal fun TwoPlayerActionFooter(
    matchState: TwoPlayerMatchState,
    rematchStatus: com.chessvoice.core.data.MatchRematchStatus,
    onUndo: () -> Unit,
    onEditLast: () -> Unit,
    onSelectResult: (com.chessvoice.core.data.TwoPlayerMatchResult) -> Unit,
    onResignClick: () -> Unit,
    onRematchClick: () -> Unit,
    onSavePgn: () -> Unit,
    onOpenAnalysis: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
            onClick = rememberBubbleClick(onUndo),
            enabled = matchState.moves.isNotEmpty(),
            modifier = Modifier.weight(1f).height(36.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("Deshacer", fontSize = 11.sp)
        }
        OutlinedButton(
            onClick = rememberBubbleClick(onEditLast),
            enabled = matchState.moves.isNotEmpty(),
            modifier = Modifier.weight(1f).height(36.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("Editar última", fontSize = 11.sp)
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            com.chessvoice.core.data.TwoPlayerMatchResult.WHITE_WIN,
            com.chessvoice.core.data.TwoPlayerMatchResult.DRAW,
            com.chessvoice.core.data.TwoPlayerMatchResult.BLACK_WIN
        ).forEach { r ->
            OutlinedButton(
                onClick = rememberBubbleClick { onSelectResult(r) },
                modifier = Modifier.weight(1f).height(32.dp),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
            ) { Text(r.pgnValue, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
    }

    if (!matchState.isFinished) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = rememberBubbleClick {
                    val sideLabel = if (matchState.sideToMove == com.chessvoice.core.chess.Color.WHITE) "Blancas" else "Negras"
                    LiveMirrorSessionConfigState.openDrawOffer(sideLabel)
                },
                modifier = Modifier.weight(1f).height(34.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Ofrecer tablas", fontSize = 11.sp, color = ChessVoiceColors.AccentGold, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            OutlinedButton(
                onClick = rememberBubbleClick(onResignClick),
                modifier = Modifier.weight(1f).height(34.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Abandonar", fontSize = 11.sp, color = ChessVoiceColors.ErrorCoral, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    } else {
        Button(
            onClick = rememberBubbleClick(onRematchClick),
            enabled = rematchStatus != com.chessvoice.core.data.MatchRematchStatus.PENDING_OUTGOING,
            colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold),
            modifier = Modifier.fillMaxWidth().height(36.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(
                text = if (rematchStatus == com.chessvoice.core.data.MatchRematchStatus.PENDING_OUTGOING) "Revancha enviada…" else "Revancha (invertir colores)",
                fontSize = 11.5.sp,
                color = Color(0xFF1A1E20),
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (LiveMirrorSessionConfigState.pendingDrawOffer && !matchState.isFinished) {
        AlertDialog(
            onDismissRequest = { LiveMirrorSessionConfigState.clearDrawOffer() },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Oferta de tablas", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                val fromLabel = LiveMirrorSessionConfigState.pendingDrawOfferByLabel.ifBlank { "El turno actual" }
                Text(
                    "$fromLabel ofrece tablas (1/2-1/2). ¿Confirmas cerrar la partida en empate? También puedes decir «acepto tablas» o «rechazo tablas».",
                    fontSize = 12.sp,
                    color = ChessVoiceColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = rememberBubbleClick {
                    LiveMirrorSessionConfigState.clearDrawOffer()
                    onSelectResult(com.chessvoice.core.data.TwoPlayerMatchResult.DRAW)
                }) { Text("Aceptar tablas", color = ChessVoiceColors.AccentGold, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = rememberBubbleClick { LiveMirrorSessionConfigState.clearDrawOffer() }) { Text("Rechazar") }
            }
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
            onClick = rememberBubbleClick(onSavePgn),
            enabled = matchState.moves.isNotEmpty(),
            modifier = Modifier.weight(1f).height(38.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("Guardar PGN", fontSize = 11.sp)
        }
        Button(
            onClick = rememberBubbleClick(onOpenAnalysis),
            enabled = matchState.moves.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
            modifier = Modifier.weight(1.2f).height(38.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("Análisis", color = ChessVoiceColors.OnEmerald, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun TwoPlayerConnectionBadgeBar(
    connectionBadge: String,
    linkStatus: MatchActiveLinkStatus,
    linkConflictCount: Int,
    canUnlink: Boolean,
    discoveredCount: Int,
    onOpenMultiLink: () -> Unit,
    onRequestUnlink: () -> Unit
) {
    val context = LocalContext.current
    // Heartbeat global gestionado en MainActivity (AUT-97); sin sendPing redundante aquí.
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
            .clickableWithBubble(onClick = onOpenMultiLink)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$connectionBadge${if (linkConflictCount > 0) " · ⚑$linkConflictCount" else ""}",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (linkStatus == MatchActiveLinkStatus.RECONNECTING) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canUnlink) {
                    Text(
                        text = "Desvincular",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.ErrorCoral,
                        modifier = Modifier.clickableWithBubble(onClick = onRequestUnlink)
                    )
                }
                Text(
                    text = if (discoveredCount > 0 && linkStatus == MatchActiveLinkStatus.LOCAL) "Desafiar ($discoveredCount)" else "Conectar",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.AccentCyan
                )
            }
        }
    }
}

/**
 * Selector limpio de entrada desde Inicio para separar **2 jugadores (Online)** y
 * **2 jugadores (Offline · 1 celular)** (`AUT-61`).
 */
@Composable
internal fun TwoPlayerEntrySplitDialog(
    onSelectOnline: () -> Unit,
    onSelectOffline: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = {
            Text(
                text = "2 jugadores",
                color = ChessVoiceColors.TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.AccentBlue, RoundedCornerShape(12.dp))
                        .clickableWithBubble(onClick = onSelectOnline)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "2 jugadores (Online)",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentBlue
                        )
                        Text(
                            text = "2 celulares por Wi-Fi/LAN, Internet o Lichess · Desafío y revancha sincronizados.",
                            fontSize = 11.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                }
                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.AccentEmerald, RoundedCornerShape(12.dp))
                        .clickableWithBubble(onClick = onSelectOffline)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "2 jugadores (Offline · 1 celular)",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentEmerald
                        )
                        Text(
                            text = "Frente a frente en 1 teléfono · Piezas y reloj del rival invertidos 180°, sin red ni par.",
                            fontSize = 11.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = rememberBubbleClick(onDismiss)) {
                Text("Cancelar", color = ChessVoiceColors.TextSecondary)
            }
        }
    )
}

/**
 * Etiqueta limpia para `FaceToFacePlayerClockBar` (`AUT-61C`):
 * evita `"Blancas · Blancas"`, `"Negras · Negras"` y cruces `"Blancas · Negras"` tras Revancha
 * cuando el jugador conserva un nombre genérico de color o vacío.
 */
internal fun formatFaceToFacePlayerLabel(
    color: com.chessvoice.core.chess.Color,
    playerName: String,
    isSideToMove: Boolean
): String {
    val labelColor = if (color == com.chessvoice.core.chess.Color.WHITE) "Blancas" else "Negras"
    val trimmed = playerName.trim()
    val isGeneric = trimmed.isEmpty() ||
        trimmed.equals("Blancas", ignoreCase = true) ||
        trimmed.equals("Negras", ignoreCase = true) ||
        trimmed.equals("White", ignoreCase = true) ||
        trimmed.equals("Black", ignoreCase = true)
    val base = if (isGeneric) labelColor else "$trimmed · $labelColor"
    return if (isSideToMove) "$base · Tu turno" else base
}

/**
 * Barra individual de reloj y jugador para **Offline · 1 celular (Frente a frente)** (`AUT-61`).
 * El bando superior recibe `rotationDegrees = 180f` para que ambos jugadores lean su reloj y nombre
 * correctamente sin girar el tablero ni alterar el mapeo táctil.
 */
@Composable
internal fun FaceToFacePlayerClockBar(
    color: com.chessvoice.core.chess.Color,
    playerName: String,
    remainingMs: Long,
    isActiveClock: Boolean,
    isSideToMove: Boolean,
    rotationDegrees: Float,
    onTapSwitchTurn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isActiveClock) ChessVoiceColors.AccentGold else if (isSideToMove) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider
    val bgColor = if (isActiveClock) Color(0xFF2B2412) else ChessVoiceColors.SurfaceElevated
    var showPace by remember { mutableStateOf(false) }
    if (showPace) {
        com.chessvoice.app.ui.components.ClockPaceChartDialog(
            whiteDurationsMs = com.chessvoice.core.data.ActiveSessionProClockHolder.twoPlayerWhiteDurationsMs,
            blackDurationsMs = com.chessvoice.core.data.ActiveSessionProClockHolder.twoPlayerBlackDurationsMs,
            onDismiss = { showPace = false }
        )
    }
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onTapSwitchTurn)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { rotationZ = rotationDegrees }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (color == com.chessvoice.core.chess.Color.WHITE) "♔" else "♚",
                    fontSize = 14.sp,
                    color = if (color == com.chessvoice.core.chess.Color.WHITE) Color.White else ChessVoiceColors.AccentGold
                )
                Text(
                    text = formatFaceToFacePlayerLabel(color, playerName, isSideToMove),
                    fontSize = 11.5.sp,
                    fontWeight = if (isSideToMove) FontWeight.Bold else FontWeight.Medium,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (com.chessvoice.core.data.ActiveSessionProClockHolder.twoPlayerWhiteDurationsMs.isNotEmpty() ||
                    com.chessvoice.core.data.ActiveSessionProClockHolder.twoPlayerBlackDurationsMs.isNotEmpty()
                ) {
                    IconButton(onClick = { showPace = true }, modifier = Modifier.size(26.dp)) {
                        Icon(
                            imageVector = Icons.Default.Analytics,
                            contentDescription = "Ver ritmo",
                            tint = ChessVoiceColors.AccentBlue,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                com.chessvoice.app.ui.components.CompactLedClockChip(
                    remainingMs = remainingMs,
                    isActive = isActiveClock,
                    digitHeight = 16.dp,
                    horizontalPadding = 7.dp,
                    verticalPadding = 3.dp
                )
            }
        }
    }
}
