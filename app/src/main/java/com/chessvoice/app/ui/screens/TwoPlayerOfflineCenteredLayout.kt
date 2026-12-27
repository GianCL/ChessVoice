package com.chessvoice.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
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
import com.chessvoice.core.data.SameDeviceBoardOrientationPolicy
import com.chessvoice.core.data.TwoPlayerEntryMode
import com.chessvoice.core.data.TwoPlayerInputMode
import com.chessvoice.core.data.TwoPlayerMatchEngine
import com.chessvoice.core.data.TwoPlayerMatchResult
import com.chessvoice.core.data.TwoPlayerMatchState
import com.chessvoice.core.voice.ChessMoveSpeechFormatter

/**
 * Acción unificada para **2 jugadores · Offline** (`AUT-61D`):
 * colapsa 21 lambdas en un único parámetro `onAction` para mantener
 * `MAX_DEX_REGISTERS_2P << 256` en `TwoPlayerMatchScreen`.
 */
internal sealed interface OfflineUiAction {
    data object Back : OfflineUiAction
    data object FlipBoard : OfflineUiAction
    data object OpenTableOptions : OfflineUiAction
    data object SwitchClockTurn : OfflineUiAction
    data class SquareClick(val square: Square, val boardNow: ChessBoard) : OfflineUiAction
    data class SelectInputMode(val mode: TwoPlayerInputMode) : OfflineUiAction
    data object ToggleBlindfold : OfflineUiAction
    data object MicClick : OfflineUiAction
    data class PickDisambiguation(val move: Move, val boardNow: ChessBoard) : OfflineUiAction
    data object Undo : OfflineUiAction
    data object EditLast : OfflineUiAction
    data object NewGameClick : OfflineUiAction
    data object OfferDrawClick : OfflineUiAction
    data object ResignClick : OfflineUiAction
    data class SelectResult(val result: TwoPlayerMatchResult) : OfflineUiAction
    data object RematchClick : OfflineUiAction
    data object SavePgn : OfflineUiAction
    data object OpenAnalysis : OfflineUiAction
    data class JumpToPly(val ply: Int) : OfflineUiAction
    data object ReplayStart : OfflineUiAction
    data object ReplayBack : OfflineUiAction
    data object ReplayTogglePlay : OfflineUiAction
    data object ReplayForward : OfflineUiAction
    data object ReplayEnd : OfflineUiAction
}

/**
 * Estado puro JVM de hojas y diálogo automático de resultado para **2 jugadores · Offline**
 * (`AUT-61D-OFFLINE-CENTERED-LAYOUT`).
 */
data class OfflineCenteredSheetState(
    val showScoresheetSheet: Boolean = false,
    val showResultMenuDialog: Boolean = false,
    val resultDialogDismissedForGame: Boolean = false
) {
    fun planillaButtonLabel(plyCount: Int): String = "Planilla ($plyCount)"

    fun openScoresheet(): OfflineCenteredSheetState = copy(
        showScoresheetSheet = true,
        showResultMenuDialog = false,
        resultDialogDismissedForGame = true
    )

    fun dismissScoresheet(): OfflineCenteredSheetState = copy(showScoresheetSheet = false)

    fun openResultMenu(): OfflineCenteredSheetState = copy(
        showResultMenuDialog = true,
        showScoresheetSheet = false
    )

    fun dismissResultMenu(): OfflineCenteredSheetState = copy(showResultMenuDialog = false)

    fun dismissResultDialog(): OfflineCenteredSheetState = copy(resultDialogDismissedForGame = true)

    fun syncForGameFinished(isFinished: Boolean): OfflineCenteredSheetState =
        if (!isFinished && resultDialogDismissedForGame) copy(resultDialogDismissedForGame = false) else this

    fun shouldShowResultDialog(isFinished: Boolean): Boolean =
        isFinished && !resultDialogDismissedForGame && !showScoresheetSheet
}

/**
 * Contenedor ligero fuera de `TwoPlayerMatchScreen` para no aumentar registros Dalvik
 * (`MAX_DEX_REGISTERS_2P < 256`).
 */
internal object OfflineCenteredUiController {
    var sheetState by mutableStateOf(OfflineCenteredSheetState())
        private set

    fun openScoresheet() {
        sheetState = sheetState.openScoresheet()
    }

    fun dismissScoresheet() {
        sheetState = sheetState.dismissScoresheet()
    }

    fun openResultMenu() {
        sheetState = sheetState.openResultMenu()
    }

    fun dismissResultMenu() {
        sheetState = sheetState.dismissResultMenu()
    }

    fun dismissResultDialog() {
        sheetState = sheetState.dismissResultDialog()
    }

    fun syncForMatch(isFinished: Boolean) {
        sheetState = sheetState.syncForGameFinished(isFinished)
    }

    fun reset() {
        sheetState = OfflineCenteredSheetState()
    }
}

/**
 * Reloj grande de torneo para **2 jugadores · Offline** (`AUT-61D`).
 * En `FACE_TO_FACE` el reloj superior recibe `rotationDegrees = 180f`.
 */
@Composable
internal fun TournamentFaceToFaceClockPanel(
    color: ChessColor,
    playerName: String,
    remainingMs: Long,
    isActiveClock: Boolean,
    isSideToMove: Boolean,
    rotationDegrees: Float,
    onTapSwitchTurn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isUnlimited = LiveMirrorSessionConfigState.isUnlimitedTime
    val activeGlow = isActiveClock && !isUnlimited
    val borderColor = when {
        activeGlow -> ChessVoiceColors.AccentGold
        isSideToMove -> ChessVoiceColors.AccentEmerald
        else -> ChessVoiceColors.Divider
    }
    val bgColor = when {
        activeGlow -> Color(0xFF332910)
        isSideToMove -> Color(0xFF172722)
        else -> ChessVoiceColors.SurfaceElevated
    }
    val clockColor = when {
        isUnlimited -> ChessVoiceColors.AccentCyan
        activeGlow -> ChessVoiceColors.AccentGold
        isSideToMove -> Color.White
        else -> ChessVoiceColors.TextSecondary
    }
    val badgeBg = when {
        activeGlow -> ChessVoiceColors.AccentGold
        isSideToMove -> ChessVoiceColors.AccentEmerald
        else -> Color.Transparent
    }
    val badgeFg = if (activeGlow || isSideToMove) Color(0xFF1A1E20) else ChessVoiceColors.TextSecondary
    val label = formatFaceToFacePlayerLabel(color, playerName, isSideToMove)

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(if (activeGlow || isSideToMove) 2.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(enabled = !isUnlimited, onClick = onTapSwitchTurn)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { rotationZ = rotationDegrees }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (color == ChessColor.WHITE) "♔" else "♚",
                        fontSize = 18.sp,
                        color = if (color == ChessColor.WHITE) Color.White else ChessVoiceColors.AccentGold
                    )
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        fontWeight = if (isSideToMove || activeGlow) FontWeight.Bold else FontWeight.Medium,
                        color = ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (activeGlow || isSideToMove) {
                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = when {
                                isUnlimited -> "TURNO · SIN RELOJ"
                                activeGlow -> "CORRIENDO · TOCA PARA CAMBIAR"
                                else -> "TURNO ACTUAL"
                            },
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            com.chessvoice.app.ui.components.CompactLedClockBlock(
                remainingMs = remainingMs,
                isActive = activeGlow,
                isUnlimited = isUnlimited
            )
        }
    }
}

/**
 * Layout centrado de torneo exclusivo para **`OFFLINE_SAME_DEVICE`** (`AUT-61D`).
 * Deja intacto el flujo de **`2 jugadores · Online`** y mantiene `MAX_DEX_REGISTERS_2P < 256`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TwoPlayerOfflineCenteredLayout(
    context: Context,
    matchState: TwoPlayerMatchState,
    sharedClock: ChessClockState,
    preferences: AppPreferences,
    effectiveFlipped: Boolean,
    hidePiecesNow: Boolean,
    rotateTop180: Boolean,
    selectedSquare: Square?,
    legalTargets: Set<Square>,
    replayState: GameReplayState,
    isVoiceMode: Boolean,
    micBlockedByTts: Boolean,
    isModeLocked: Boolean,
    bannerText: String?,
    pendingDisambiguation: List<Move>,
    disambiguationLabel: String,
    onAction: (OfflineUiAction) -> Unit
) {
    OfflineCenteredUiController.syncForMatch(matchState.isFinished)
    val sheetState = OfflineCenteredUiController.sheetState
    var showPaceDialog by remember { mutableStateOf(false) }
    val holder = com.chessvoice.core.data.ActiveSessionProClockHolder
    LaunchedEffect(matchState.moves.size) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (matchState.moves.isEmpty()) {
            holder.resetTwoPlayerPace(now)
        } else {
            // Quien acaba de mover es el opuesto a `sideToMove`
            val mover = if (matchState.sideToMove == ChessColor.WHITE) ChessColor.BLACK else ChessColor.WHITE
            holder.recordTwoPlayerMoveDuration(mover, now)
        }
    }
    if (showPaceDialog) {
        com.chessvoice.app.ui.components.ClockPaceChartDialog(
            whiteDurationsMs = holder.twoPlayerWhiteDurationsMs,
            blackDurationsMs = holder.twoPlayerBlackDurationsMs,
            whiteLabel = matchState.whiteName.ifBlank { "Blancas" },
            blackLabel = matchState.blackName.ifBlank { "Negras" },
            onDismiss = { showPaceDialog = false }
        )
    }
    val displayPly = replayState.currentPly.coerceIn(0, matchState.moves.size)
    val curBoard = remember(matchState.moves, matchState.initialFen, displayPly) { matchState.boardAtPly(displayPly) }
    val curLastMove = remember(matchState.moves, matchState.initialFen, displayPly) { matchState.lastMoveAtPly(displayPly) }
    val topRot = SameDeviceBoardOrientationPolicy.resolveTopHeaderRotationDegrees(
        TwoPlayerEntryMode.OFFLINE_SAME_DEVICE,
        LiveMirrorSessionConfigState.sameDeviceOrientation
    )
    val topCol = SameDeviceBoardOrientationPolicy.resolveTopColor(effectiveFlipped)
    val botCol = SameDeviceBoardOrientationPolicy.resolveBottomColor(effectiveFlipped)
    val topIsWhite = topCol == ChessColor.WHITE
    val botIsWhite = botCol == ChessColor.WHITE
    val clockRunning = sharedClock.phase == ClockPhase.RUNNING && !matchState.isFinished

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 1. Cabecera compacta (sin truncado en 720p)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onAction(OfflineUiAction.Back) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "2 jugadores · Offline",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val turnLabel = if (matchState.sideToMove == ChessColor.WHITE) "Blancas" else "Negras"
                Text(
                    text = if (matchState.isFinished) matchState.result.labelEs else "$turnLabel · Jug. ${matchState.moveNumber} · ${LiveMirrorSessionConfigState.selectedTimeControl.labelEs}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (matchState.moves.isNotEmpty()) {
                IconButton(onClick = { showPaceDialog = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.BarChart, contentDescription = "Ver ritmo", tint = ChessVoiceColors.AccentBlue, modifier = Modifier.size(19.dp))
                }
            }
            IconButton(onClick = { onAction(OfflineUiAction.FlipBoard) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.SwapVert, contentDescription = "Girar tablero", tint = ChessVoiceColors.AccentCyan, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = { onAction(OfflineUiAction.OpenTableOptions) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Tune, contentDescription = "Opciones de mesa", tint = ChessVoiceColors.TextPrimary, modifier = Modifier.size(19.dp))
            }
        }

        // 2. Bloque central: Reloj superior 180° + Tablero maximizado + Reloj inferior 0°
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TournamentFaceToFaceClockPanel(
                color = topCol,
                playerName = if (topIsWhite) matchState.whiteName else matchState.blackName,
                remainingMs = if (topIsWhite) sharedClock.whiteRemainingMs else sharedClock.blackRemainingMs,
                isActiveClock = clockRunning &&
                    ((topIsWhite && sharedClock.activeSide == ClockSide.WHITE) ||
                        (!topIsWhite && sharedClock.activeSide == ClockSide.BLACK)),
                isSideToMove = matchState.sideToMove == topCol && !matchState.isFinished,
                rotationDegrees = topRot,
                onTapSwitchTurn = { onAction(OfflineUiAction.SwitchClockTurn) }
            )

            Spacer(modifier = Modifier.height(8.dp))

            ChessBoardView(
                board = curBoard,
                palette = preferences.toBoardPalette(),
                pieceSet = preferences.pieceSet,
                flipped = effectiveFlipped,
                selectedSquare = if (replayState.isReviewing) null else selectedSquare,
                legalTargets = if (replayState.isReviewing) emptySet() else legalTargets,
                lastMove = curLastMove,
                showCoordinates = preferences.showCoordinates,
                showLegalHints = !hidePiecesNow && !replayState.isReviewing,
                hidePieces = hidePiecesNow,
                rotateTopPieces180 = rotateTop180,
                enabled = !matchState.isFinished && !replayState.isReviewing,
                edgeToEdge = true,
                onSquareClick = { tapped -> onAction(OfflineUiAction.SquareClick(tapped, curBoard)) },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            TournamentFaceToFaceClockPanel(
                color = botCol,
                playerName = if (botIsWhite) matchState.whiteName else matchState.blackName,
                remainingMs = if (botIsWhite) sharedClock.whiteRemainingMs else sharedClock.blackRemainingMs,
                isActiveClock = clockRunning &&
                    ((botIsWhite && sharedClock.activeSide == ClockSide.WHITE) ||
                        (!botIsWhite && sharedClock.activeSide == ClockSide.BLACK)),
                isSideToMove = matchState.sideToMove == botCol && !matchState.isFinished,
                rotationDegrees = 0f,
                onTapSwitchTurn = { onAction(OfflineUiAction.SwitchClockTurn) }
            )

            if (isVoiceMode) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = { onAction(OfflineUiAction.MicClick) },
                    enabled = !micBlockedByTts && !matchState.isFinished && !replayState.isReviewing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (micBlockedByTts) ChessVoiceColors.SurfaceElevated else ChessVoiceColors.AccentEmerald
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(38.dp)
                ) {
                    Icon(
                        imageVector = if (micBlockedByTts) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "Dictar jugada",
                        tint = if (micBlockedByTts) ChessVoiceColors.TextSecondary else ChessVoiceColors.OnEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (micBlockedByTts) "Mic pausado" else "Dictar jugada",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (micBlockedByTts) ChessVoiceColors.TextSecondary else ChessVoiceColors.OnEmerald
                    )
                }
            }

            if (pendingDisambiguation.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = ChessVoiceColors.AccentBlueSoft,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, ChessVoiceColors.AccentBlue, RoundedCornerShape(10.dp))
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Elige jugada para «$disambiguationLabel»:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextPrimary)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pendingDisambiguation.forEach { cand ->
                                Button(
                                    onClick = { onAction(OfflineUiAction.PickDisambiguation(cand, curBoard)) },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) { Text(ChessMoveSpeechFormatter.formatDisambiguationChipLabel(curBoard, cand), fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }

            if (!bannerText.isNullOrBlank() && (matchState.lastIsError || isModeLocked || replayState.isReviewing)) {
                Spacer(modifier = Modifier.height(5.dp))
                Surface(
                    color = if (matchState.lastIsError) ChessVoiceColors.ErrorCoral.copy(alpha = 0.2f) else ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = bannerText,
                        fontSize = 10.5.sp,
                        color = ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // 3. Barra inferior compacta: Voz/Tablero + Planilla (N) + Tablas / Fin
        Surface(
            color = ChessVoiceColors.Surface.copy(alpha = 0.94f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 6.dp)
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.alpha(if (isModeLocked) 0.58f else 1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(TwoPlayerInputMode.VOICE to "Voz", TwoPlayerInputMode.SCORE_BOARD to "Tablero").forEach { (m, txt) ->
                        val sel = matchState.inputMode == m
                        Surface(
                            color = if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .border(1.dp, if (sel) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
                                .clickable { onAction(OfflineUiAction.SelectInputMode(m)) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp)
                            ) {
                                if (isModeLocked && !sel) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = ChessVoiceColors.TextSecondary, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                }
                                Text(
                                    text = txt,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) Color.White else ChessVoiceColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { OfflineCenteredUiController.openScoresheet() },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).height(36.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, tint = ChessVoiceColors.AccentCyan, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = sheetState.planillaButtonLabel(matchState.moves.size),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { OfflineCenteredUiController.openResultMenu() },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.Flag, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Tablas / Fin",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.AccentGold,
                        maxLines = 1
                    )
                }
            }
        }
    }

    // Hoja deslizable de Planilla y acciones PGN
    if (sheetState.showScoresheetSheet) {
        val mSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { OfflineCenteredUiController.dismissScoresheet() },
            sheetState = mSheetState,
            containerColor = ChessVoiceColors.Surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (matchState.moves.isNotEmpty()) {
                    AnnotationReplayBar(
                        replayState = replayState,
                        onStart = { onAction(OfflineUiAction.ReplayStart) },
                        onBack = { onAction(OfflineUiAction.ReplayBack) },
                        onTogglePlay = { onAction(OfflineUiAction.ReplayTogglePlay) },
                        onForward = { onAction(OfflineUiAction.ReplayForward) },
                        onEnd = { onAction(OfflineUiAction.ReplayEnd) }
                    )
                }
                TwoPlayerScoresheetCard(
                    context = context,
                    matchState = matchState,
                    sharedClockLabel = sharedClock.preset.label,
                    replayState = replayState,
                    onJumpToPly = { ply -> onAction(OfflineUiAction.JumpToPly(ply)) },
                    onPgnCopied = { }
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onAction(OfflineUiAction.Undo) },
                        enabled = matchState.moves.isNotEmpty() && !matchState.isFinished,
                        modifier = Modifier.weight(1f).height(38.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Deshacer", fontSize = 11.5.sp) }
                    OutlinedButton(
                        onClick = {
                            OfflineCenteredUiController.dismissScoresheet()
                            onAction(OfflineUiAction.EditLast)
                        },
                        enabled = matchState.moves.isNotEmpty() && !matchState.isFinished,
                        modifier = Modifier.weight(1f).height(38.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Editar última", fontSize = 11.5.sp) }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onAction(OfflineUiAction.SavePgn) },
                        enabled = matchState.moves.isNotEmpty(),
                        modifier = Modifier.weight(1f).height(38.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Guardar PGN", fontSize = 11.5.sp) }
                    Button(
                        onClick = {
                            OfflineCenteredUiController.dismissScoresheet()
                            onAction(OfflineUiAction.OpenAnalysis)
                        },
                        enabled = matchState.moves.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                        modifier = Modifier.weight(1f).height(38.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Análisis", fontSize = 11.5.sp, color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold) }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Menú rápido "Tablas / Fin"
    if (sheetState.showResultMenuDialog) {
        AlertDialog(
            onDismissRequest = { OfflineCenteredUiController.dismissResultMenu() },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Tablas / Fin de partida", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!matchState.isFinished) {
                        Button(
                            onClick = {
                                OfflineCenteredUiController.dismissResultMenu()
                                onAction(OfflineUiAction.OfferDrawClick)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Ofrecer tablas (1/2-1/2)", color = Color(0xFF1A1E20), fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = {
                                OfflineCenteredUiController.dismissResultMenu()
                                onAction(OfflineUiAction.ResignClick)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Abandonar", color = ChessVoiceColors.ErrorCoral, fontWeight = FontWeight.Bold) }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf(
                                TwoPlayerMatchResult.WHITE_WIN to "1-0",
                                TwoPlayerMatchResult.DRAW to "1/2-1/2",
                                TwoPlayerMatchResult.BLACK_WIN to "0-1"
                            ).forEach { (res, lbl) ->
                                OutlinedButton(
                                    onClick = {
                                        OfflineCenteredUiController.dismissResultMenu()
                                        onAction(OfflineUiAction.SelectResult(res))
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f).height(34.dp)
                                ) { Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                        if (!isModeLocked) {
                            OutlinedButton(
                                onClick = {
                                    OfflineCenteredUiController.dismissResultMenu()
                                    onAction(OfflineUiAction.ToggleBlindfold)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (matchState.blindfoldEnabled) "Desactivar modo A ciegas" else "Activar modo A ciegas",
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                    if (!isModeLocked) {
                        OutlinedButton(
                            onClick = {
                                OfflineCenteredUiController.dismissResultMenu()
                                onAction(OfflineUiAction.OpenTableOptions)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Ritmo de reloj: ${LiveMirrorSessionConfigState.selectedTimeControl.labelEs}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            OfflineCenteredUiController.dismissResultMenu()
                            onAction(OfflineUiAction.NewGameClick)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = ChessVoiceColors.AccentCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nueva partida", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { OfflineCenteredUiController.dismissResultMenu() }) {
                    Text("Cerrar", color = ChessVoiceColors.TextSecondary)
                }
            }
        )
    }

    // Confirmación explícita de oferta de tablas en modo Offline (`AUT-61D`)
    if (LiveMirrorSessionConfigState.pendingDrawOffer && !matchState.isFinished) {
        AlertDialog(
            onDismissRequest = { LiveMirrorSessionConfigState.clearDrawOffer() },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("Oferta de tablas", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                val fromLabel = LiveMirrorSessionConfigState.pendingDrawOfferByLabel.ifBlank { "El turno actual" }
                Text(
                    "$fromLabel ofrece tablas (1/2-1/2). ¿Confirmas cerrar la partida en empate?",
                    fontSize = 12.sp,
                    color = ChessVoiceColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    LiveMirrorSessionConfigState.clearDrawOffer()
                    onAction(OfflineUiAction.SelectResult(TwoPlayerMatchResult.DRAW))
                }) { Text("Aceptar tablas", color = ChessVoiceColors.AccentGold, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { LiveMirrorSessionConfigState.clearDrawOffer() }) { Text("Rechazar") }
            }
        )
    }

    // Diálogo automático al finalizar partida (mate, bandera, tablas o abandono)
    if (sheetState.shouldShowResultDialog(matchState.isFinished)) {
        AlertDialog(
            onDismissRequest = { OfflineCenteredUiController.dismissResultDialog() },
            containerColor = ChessVoiceColors.Surface,
            title = {
                Text(
                    text = "Resultado: ${matchState.result.pgnValue}",
                    color = ChessVoiceColors.AccentGold,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = matchState.result.labelEs,
                    fontSize = 13.sp,
                    color = ChessVoiceColors.TextPrimary
                )
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { OfflineCenteredUiController.dismissResultDialog() },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier.weight(0.8f)
                    ) {
                        Text("Cerrar", fontSize = 11.5.sp, color = ChessVoiceColors.TextSecondary, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { OfflineCenteredUiController.openScoresheet() },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1.1f).height(38.dp)
                    ) {
                        Text("Ver planilla", fontSize = 11.sp, color = ChessVoiceColors.AccentCyan, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            OfflineCenteredUiController.reset()
                            onAction(OfflineUiAction.RematchClick)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1.05f).height(38.dp)
                    ) {
                        Text("Revancha", fontSize = 11.5.sp, color = ChessVoiceColors.OnEmerald, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        )
    }
}
