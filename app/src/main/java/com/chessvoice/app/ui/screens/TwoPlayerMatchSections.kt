package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.components.AnnotationReplayBar
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessClockState
import com.chessvoice.core.chess.ClockPhase
import com.chessvoice.core.chess.ClockSide
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.GameReplayState
import com.chessvoice.core.data.LocalPlayerSide
import com.chessvoice.core.data.MatchRematchStatus
import com.chessvoice.core.data.SameDeviceBoardOrientationPolicy
import com.chessvoice.core.data.SameDeviceOrientationMode
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchState
import com.chessvoice.core.data.TwoPlayerMoveEntry
import com.chessvoice.core.voice.ChessMoveSpeechFormatter

internal fun defaultTwoPlayerAppPreferences(): AppPreferences = AppPreferences()

internal fun createInitialTwoPlayerMatchState(): TwoPlayerMatchState = TwoPlayerMatchState()

/**
 * Holder de estado UI para `TwoPlayerMatchScreen` (`AUT-99`).
 * Agrupa 34 slots `remember` en una sola referencia para bajar `MAX_DEX_REGISTERS_2P`
 * ampliamente por debajo de `215` (límite ART `256`), manteniendo 100 % idéntica la lógica.
 */
internal class TwoPlayerUiFlagsHolder(
    initialWhite: String,
    initialBlack: String,
    initialEvent: String,
    initialEpoch: Long
) {
    var matchState by mutableStateOf(createInitialTwoPlayerMatchState())
    var selectedSquare by mutableStateOf<Square?>(null)
    var legalTargets by mutableStateOf<Set<Square>>(emptySet())
    var replayState by mutableStateOf(GameReplayState())
    var outboxPendingCount by mutableIntStateOf(0)
    var linkConflictCount by mutableIntStateOf(0)
    var showBoard by mutableStateOf(true)
    var boardFlipped by mutableStateOf(false)
    var moveInput by mutableStateOf("")
    var pendingPromotions by mutableStateOf<List<Move>>(emptyList())
    var pendingDisambiguation by mutableStateOf<List<Move>>(emptyList())
    var disambiguationLabel by mutableStateOf("")
    var showTableModal by mutableStateOf(false)
    var showHeadersDialog by mutableStateOf(false)
    var showNewGameConfirm by mutableStateOf(false)
    var showUnlinkConfirm by mutableStateOf(false)
    var showResignConfirm by mutableStateOf(false)
    var showMultiLinkDialog by mutableStateOf(false)
    var isAppPaused by mutableStateOf(false)
    var draftWhite by mutableStateOf(initialWhite)
    var draftBlack by mutableStateOf(initialBlack)
    var draftEvent by mutableStateOf(initialEvent)
    var editingEntry by mutableStateOf<TwoPlayerMoveEntry?>(null)
    var editMoveText by mutableStateOf("")
    var editMoveNote by mutableStateOf("")
    var lastConsumedTranscript by mutableStateOf("")
    var lastRecognizedText by mutableStateOf("")
    var voiceEchoEnabled by mutableStateOf(true)
    var echoGuardNonce by mutableLongStateOf(0L)
    var localEchoBlocking by mutableStateOf(false)
    var bannerText by mutableStateOf<String?>(null)
    var incomingRematchFrom by mutableStateOf("")
    var capturedListeningEpoch by mutableLongStateOf(initialEpoch)
    var rematchStatus by mutableStateOf(MatchRematchStatus.IDLE)
}

/**
 * Secciones UI y diálogos extraídos de `TwoPlayerMatchScreen.kt` (`AUT-99-DEX-HEADROOM-AND-AUDIT-POLISH`).
 * Mantiene comportamiento, textos y diseño 100 % idénticos, reduciendo la presión de registros DEX
 * en `TwoPlayerMatchScreen` por debajo de `215` (límite ART `256`).
 */
@Composable
internal fun TwoPlayerOnlineHeaderBar(
    entryModeLabel: String,
    matchState: TwoPlayerMatchState,
    showBoard: Boolean,
    onBack: () -> Unit,
    onToggleShowBoard: () -> Unit,
    onFlipBoard: () -> Unit,
    onNewGameClick: () -> Unit,
    onOpenTableOptions: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "2 jugadores · $entryModeLabel",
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
        IconButton(onClick = onToggleShowBoard, modifier = Modifier.size(32.dp)) {
            Icon(
                if (showBoard) Icons.Default.GridOn else Icons.Default.GridOff,
                contentDescription = "Tablero",
                tint = if (showBoard) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        if (showBoard) {
            IconButton(onClick = onFlipBoard, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.SwapVert, contentDescription = "Girar tablero", tint = ChessVoiceColors.AccentCyan, modifier = Modifier.size(18.dp))
            }
        }
        IconButton(onClick = onNewGameClick, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Refresh, contentDescription = "Nueva partida", tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onOpenTableOptions, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Tune, contentDescription = "Opciones de mesa", tint = ChessVoiceColors.TextPrimary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun TwoPlayerOnlineBoardSection(
    matchState: TwoPlayerMatchState,
    sharedClock: ChessClockState,
    preferences: AppPreferences,
    replayState: GameReplayState,
    curBoard: ChessBoard,
    curLastMove: Move?,
    selectedSquare: Square?,
    legalTargets: Set<Square>,
    boardFlipped: Boolean,
    sameDeviceEnabled: Boolean,
    sameDeviceOrientation: SameDeviceOrientationMode,
    isOfflineSameDevice: Boolean,
    onTapSwitchTurn: () -> Unit,
    onSquareClick: (Square) -> Unit,
    onReplayStart: () -> Unit,
    onReplayBack: () -> Unit,
    onReplayTogglePlay: () -> Unit,
    onReplayForward: () -> Unit,
    onReplayEnd: () -> Unit
) {
    val hidePiecesNow = TwoPlayerMatchEngine.shouldHideBoardPieces(matchState, isReviewingHistory = replayState.isReviewing)
    val effectiveFlipped = SameDeviceBoardOrientationPolicy.resolveBoardFlipped(
        sameDeviceEnabled = sameDeviceEnabled,
        mode = sameDeviceOrientation,
        sideToMove = matchState.sideToMove,
        manualFlipped = boardFlipped
    )
    val rotateTop180 = isOfflineSameDevice && sameDeviceOrientation == SameDeviceOrientationMode.FACE_TO_FACE
    if (rotateTop180) {
        val topCol = SameDeviceBoardOrientationPolicy.resolveTopColor(effectiveFlipped)
        val topIsWhite = topCol == ChessColor.WHITE
        FaceToFacePlayerClockBar(
            color = topCol,
            playerName = if (topIsWhite) matchState.whiteName else matchState.blackName,
            remainingMs = if (topIsWhite) sharedClock.whiteRemainingMs else sharedClock.blackRemainingMs,
            isActiveClock = sharedClock.phase == ClockPhase.RUNNING &&
                ((topIsWhite && sharedClock.activeSide == ClockSide.WHITE) ||
                    (!topIsWhite && sharedClock.activeSide == ClockSide.BLACK)),
            isSideToMove = matchState.sideToMove == topCol,
            rotationDegrees = 180f,
            onTapSwitchTurn = onTapSwitchTurn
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
        onSquareClick = onSquareClick,
        modifier = Modifier.fillMaxWidth()
    )
    if (rotateTop180) {
        val botCol = SameDeviceBoardOrientationPolicy.resolveBottomColor(effectiveFlipped)
        val botIsWhite = botCol == ChessColor.WHITE
        FaceToFacePlayerClockBar(
            color = botCol,
            playerName = if (botIsWhite) matchState.whiteName else matchState.blackName,
            remainingMs = if (botIsWhite) sharedClock.whiteRemainingMs else sharedClock.blackRemainingMs,
            isActiveClock = sharedClock.phase == ClockPhase.RUNNING &&
                ((botIsWhite && sharedClock.activeSide == ClockSide.WHITE) ||
                    (!botIsWhite && sharedClock.activeSide == ClockSide.BLACK)),
            isSideToMove = matchState.sideToMove == botCol,
            rotationDegrees = 0f,
            onTapSwitchTurn = onTapSwitchTurn
        )
    }
    if (matchState.moves.isNotEmpty()) {
        AnnotationReplayBar(
            replayState = replayState,
            onStart = onReplayStart,
            onBack = onReplayBack,
            onTogglePlay = onReplayTogglePlay,
            onForward = onReplayForward,
            onEnd = onReplayEnd
        )
    }
}

@Composable
internal fun TwoPlayerVoiceAndBannerSection(
    isVoiceMode: Boolean,
    micBlockedByTts: Boolean,
    isFinished: Boolean,
    isReviewing: Boolean,
    lastRecognizedText: String,
    bannerText: String?,
    lastIsError: Boolean,
    onMicClick: () -> Unit
) {
    if (isVoiceMode) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onMicClick,
                enabled = !micBlockedByTts && !isFinished && !isReviewing,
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
            color = if (lastIsError) ChessVoiceColors.ErrorCoral.copy(alpha = 0.18f) else ChessVoiceColors.SurfaceElevated,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                msg,
                fontSize = 11.sp,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
internal fun TwoPlayerDisambiguationBar(
    disambiguationLabel: String,
    boardBefore: ChessBoard,
    candidates: List<Move>,
    onPickMove: (Move) -> Unit
) {
    if (candidates.isEmpty()) return
    Surface(
        color = ChessVoiceColors.AccentBlueSoft,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.AccentBlue, RoundedCornerShape(10.dp))
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                "Elige jugada para «$disambiguationLabel»:",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.TextPrimary
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                candidates.forEach { cand ->
                    Button(
                        onClick = { onPickMove(cand) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(ChessMoveSpeechFormatter.formatDisambiguationChipLabel(boardBefore, cand), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TwoPlayerConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    confirmColor: Color = ChessVoiceColors.ErrorCoral,
    dismissLabel: String = "Cancelar",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = { Text(title, color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = { Text(body, fontSize = 12.5.sp, color = ChessVoiceColors.TextSecondary) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = confirmColor, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(dismissLabel) }
        }
    )
}

@Composable
internal fun TwoPlayerIncomingRematchDialog(
    fromName: String,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { },
        containerColor = ChessVoiceColors.Surface,
        title = { Text("Revancha solicitada", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "$fromName propone una revancha invirtiendo colores (Blancas ↔ Negras).",
                fontSize = 12.5.sp,
                color = ChessVoiceColors.TextSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
            ) { Text("Aceptar", color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDecline) { Text("Rechazar", color = ChessVoiceColors.ErrorCoral) }
        }
    )
}

@Composable
internal fun TwoPlayerIncomingChallengeDialog(
    peerDisplayName: String,
    proposedModeLabel: String?,
    onAccept: () -> Unit,
    onBusy: () -> Unit,
    onDecline: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { },
        containerColor = ChessVoiceColors.Surface,
        title = { Text("Desafío recibido", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            val modeLine = proposedModeLabel?.let { "\nModo propuesto: $it" }.orEmpty()
            Text(
                "$peerDisplayName te desafía a una partida de 2 jugadores.$modeLine",
                fontSize = 12.5.sp,
                color = ChessVoiceColors.TextSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
            ) { Text("Aceptar", color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onBusy) { Text("Ocupado", color = ChessVoiceColors.AccentGold) }
                TextButton(onClick = onDecline) { Text("Rechazar", color = ChessVoiceColors.ErrorCoral) }
            }
        }
    )
}

@Composable
internal fun TwoPlayerPromotionDialog(
    promotions: List<Move>,
    onPick: (Move) -> Unit,
    onDismiss: () -> Unit
) {
    if (promotions.isEmpty()) return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = { Text("Elige coronación", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                promotions.forEach { mv ->
                    val p = mv.promotion ?: return@forEach
                    Button(
                        onClick = { onPick(mv) },
                        modifier = Modifier.weight(1f)
                    ) { Text(p.sanLetter?.toString() ?: "P") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
internal fun TwoPlayerHeadersDialog(
    white: String,
    black: String,
    event: String,
    onWhiteChange: (String) -> Unit,
    onBlackChange: (String) -> Unit,
    onEventChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = { Text("Perfiles y cabecera PGN", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = white, onValueChange = onWhiteChange, label = { Text("Blancas") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = black, onValueChange = onBlackChange, label = { Text("Negras") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = event, onValueChange = onEventChange, label = { Text("Evento PGN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = onSave) { Text("Guardar", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
internal fun TwoPlayerEditMoveDialog(
    entry: TwoPlayerMoveEntry,
    editMoveText: String,
    editMoveNote: String,
    onMoveTextChange: (String) -> Unit,
    onMoveNoteChange: (String) -> Unit,
    onToggleFlag: () -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChessVoiceColors.Surface,
        title = { Text("Jugada #${entry.ply} (${entry.moveNumber}. ${entry.san})", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = editMoveText, onValueChange = onMoveTextChange, label = { Text("Corregir jugada (SAN / ES / EN)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = editMoveNote, onValueChange = onMoveNoteChange, label = { Text("Nota (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = onToggleFlag,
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
            TextButton(onClick = onApply) { Text("Aplicar", color = ChessVoiceColors.AccentEmerald, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}
