package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.chessvoice.app.core.audio.BoardSoundEffect
import com.chessvoice.app.core.audio.BoardSoundManager
import com.chessvoice.app.core.tactics.LiveMatchBroadcastClient
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.components.KeepScreenOnEffect
import com.chessvoice.app.ui.components.clickableWithBubble
import com.chessvoice.app.ui.components.rememberBubbleClick
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.SanCodec
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BlindfoldIllegalLossPolicy
import com.chessvoice.core.data.BlindfoldTapPolicy
import com.chessvoice.core.data.BlindfoldTapResolution
import com.chessvoice.core.data.ChallengeGameMode
import com.chessvoice.core.data.LiveChallengePayload
import com.chessvoice.core.data.LiveMatchSnapshot
import com.chessvoice.core.data.LivePresencePolicy
import com.chessvoice.core.data.OnlineChallengePvpPolicy
import com.chessvoice.core.data.OnlineChallengeWireEvent
import com.chessvoice.core.data.OnlineClockSyncState
import com.chessvoice.core.data.OnlinePremove
import com.chessvoice.core.data.PremoveTapOutcome
import com.chessvoice.core.voice.ChessMoveSpeechFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pantalla dedicada de partida **Online PvP real persona vs. persona (`AUT-85`)**:
 * - Sincronizada vía Cloudflare Worker (`POST /api/live/update` + `GET /api/live/state` cada `1_800 ms` en `RESUMED`).
 * - **Cero bot / Stockfish / Rodent**: ambos jugadores mueven en su turno validando con `:core-chess`.
 * - Soporta `TWO_PLAYER_STANDARD`, `TWO_PLAYER_BLINDFOLD` (`hidePieces = true`, `2 ilegales = derrota`)
 *   y `DINO_TACTICS_DUEL` (duelo PvP sincronizado).
 * - Aislada fuera de `TwoPlayerMatchScreen.kt` y `TwoPlayerMatchDialogs.kt` para no elevar `MAX_DEX_REGISTERS_2P`.
 */
@Composable
fun OnlineChallengeMatchScreen(
    challenge: LiveChallengePayload,
    localPlayerId: String,
    localDisplayName: String,
    preferences: AppPreferences,
    onBack: () -> Unit,
    opponentNameHint: String = "",
    onSpeakMove: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    KeepScreenOnEffect()

    val initialSides = remember(challenge.challengeId, localPlayerId, localDisplayName, opponentNameHint) {
        OnlineChallengePvpPolicy.resolveSides(
            challenge = challenge,
            localPlayerId = localPlayerId,
            localDisplayName = localDisplayName,
            opponentNameFallback = opponentNameHint
        )
    }
    val initialMatchId = remember(challenge.activeMatchId, challenge.challengeId) {
        challenge.activeMatchId?.takeIf { it.isNotBlank() }
            ?: OnlineChallengePvpPolicy.nextRematchMatchId(challenge.challengeId)
    }
    val (baseClockMs, incrementMs) = remember(challenge.timeControl) {
        OnlineChallengePvpPolicy.parseTimeControlMs(challenge.timeControl)
    }
    val isBlindfold = challenge.gameMode == ChallengeGameMode.TWO_PLAYER_BLINDFOLD

    var matchId by remember(initialMatchId) { mutableStateOf(initialMatchId) }
    var mySide by remember(initialSides.mySide) { mutableStateOf(initialSides.mySide) }
    var whiteName by remember(initialSides.whiteName) { mutableStateOf(initialSides.whiteName) }
    var blackName by remember(initialSides.blackName) { mutableStateOf(initialSides.blackName) }
    val opponentSide = mySide.opposite
    val opponentShortName = remember(whiteName, blackName, mySide, opponentNameHint) {
        OnlineChallengePvpPolicy.resolveSafeOpponentDisplayName(
            preferred = if (mySide == ChessColor.WHITE) blackName else whiteName,
            remoteFallback = opponentNameHint
        )
    }
    val localShortName = remember(localDisplayName) {
        LivePresencePolicy.formatPlayerShortName(localDisplayName).ifBlank { "Tú" }
    }

    var board by remember { mutableStateOf(ChessBoard.initial()) }
    var boardFen by remember { mutableStateOf(ChessBoard.initial().toFen()) }
    var lastMove by remember { mutableStateOf<Move?>(null) }
    var lastMoveUci by remember { mutableStateOf("") }
    var lastMoveSan by remember { mutableStateOf("") }
    var lastMoveSpokenPhrase by remember { mutableStateOf("") }
    var speakRivalMoves by remember { mutableStateOf(false) }
    var moveHistoryUci by remember { mutableStateOf<List<String>>(emptyList()) }
    val openingDb = com.chessvoice.app.core.personalities.rememberLichessOpenings()
    val detectedOpening = remember(openingDb, moveHistoryUci) {
        openingDb.detectByUci(moveHistoryUci)
    }
    var selectedSquare by remember { mutableStateOf<Square?>(null) }
    var premove by remember { mutableStateOf<OnlinePremove?>(null) }
    var pendingPromotions by remember { mutableStateOf<List<Move>>(emptyList()) }
    var clockSync by remember(baseClockMs, incrementMs) {
        mutableStateOf(
            OnlineClockSyncState(
                whiteRemainingMsAtSync = baseClockMs,
                blackRemainingMsAtSync = baseClockMs,
                incrementMs = incrementMs,
                sideToMove = ChessColor.WHITE,
                isRunning = false
            )
        )
    }
    var whiteClockMs by remember { mutableLongStateOf(baseClockMs) }
    var blackClockMs by remember { mutableLongStateOf(baseClockMs) }
    var localWhiteDurationsMs by remember(matchId) { mutableStateOf<List<Long>>(emptyList()) }
    var localBlackDurationsMs by remember(matchId) { mutableStateOf<List<Long>>(emptyList()) }
    var lastTurnStartMs by remember(matchId) { mutableLongStateOf(System.currentTimeMillis()) }
    var showPaceDialog by remember { mutableStateOf(false) }
    var timedOutSide by remember { mutableStateOf<ChessColor?>(null) }
    var illegalCount by remember { mutableIntStateOf(0) }
    var wireEvent by remember { mutableStateOf(OnlineChallengeWireEvent(isBlindfold = isBlindfold)) }
    var isFinished by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var isSyncOnline by remember { mutableStateOf(true) }
    var showResignDialog by remember { mutableStateOf(false) }
    var moveBurstKey by remember { mutableIntStateOf(0) }
    var lastMoveFlashKey by remember { mutableIntStateOf(0) }
    var errorShakeKey by remember { mutableIntStateOf(0) }
    var hasMovedAny by remember { mutableStateOf(false) }

    val soundManager = remember(context) { BoardSoundManager(context) }
    DisposableEffect(soundManager) {
        onDispose { soundManager.release() }
    }
    LaunchedEffect(preferences.boardSoundsEnabled, preferences.soundEffectsVolume, preferences.hapticFeedbackEnabled) {
        soundManager.configure(
            soundsEnabled = preferences.boardSoundsEnabled,
            volume = preferences.soundEffectsVolume,
            hapticEnabled = preferences.hapticFeedbackEnabled
        )
        soundManager.ensurePreloadedAsync()
    }

    val isMyTurn = OnlineChallengePvpPolicy.isMyTurn(board, mySide, isFinished)

    val moveToUci: (Move) -> String = { mv ->
        val promo = when (mv.promotion) {
            PieceType.QUEEN -> "q"
            PieceType.ROOK -> "r"
            PieceType.BISHOP -> "b"
            PieceType.KNIGHT -> "n"
            else -> ""
        }
        "${mv.from.algebraic}${mv.to.algebraic}$promo"
    }

    val applyClockFromTimedSnapshot: (com.chessvoice.app.core.tactics.LiveTimedSnapshotResult, ChessColor, Boolean) -> Unit =
        { timed, sideAfter, finishedFlag ->
            val snap = timed.snapshot
            if (snap.serverNowMs > 0L) {
                val offset = OnlineChallengePvpPolicy.computeClockOffsetMs(
                    serverNowMs = snap.serverNowMs,
                    reqStartMs = timed.reqStartMs,
                    reqEndMs = timed.reqEndMs
                )
                val updatedSync = OnlineClockSyncState(
                    serverNowMs = snap.serverNowMs,
                    clockOffsetMs = offset,
                    turnStartedAtMs = snap.turnStartedAtMs,
                    whiteRemainingMsAtSync = snap.whiteRemainingMs.coerceAtLeast(0L),
                    blackRemainingMsAtSync = snap.blackRemainingMs.coerceAtLeast(0L),
                    incrementMs = snap.incrementMs.takeIf { it >= 0L } ?: incrementMs,
                    sideToMove = sideAfter,
                    isRunning = !finishedFlag && snap.turnStartedAtMs > 0L
                )
                clockSync = updatedSync
                val (dispW, dispB) = OnlineChallengePvpPolicy.computeDisplayClocks(updatedSync, System.currentTimeMillis())
                whiteClockMs = dispW
                blackClockMs = dispB
            }
        }

    val pushSnapshot: (String, String, String, Boolean) -> Unit = { fen, uci, modeWire, finished ->
        val sideAfter = if (fen.substringAfter(' ').startsWith("b")) ChessColor.BLACK else ChessColor.WHITE
        val snap = LiveMatchSnapshot(
            matchId = matchId,
            whiteName = whiteName,
            blackName = blackName,
            mode = modeWire,
            fen = fen,
            lastMoveUci = uci,
            status = if (finished) "finished" else "active",
            updatedAtMs = System.currentTimeMillis(),
            whiteRemainingMs = whiteClockMs.coerceAtLeast(0L),
            blackRemainingMs = blackClockMs.coerceAtLeast(0L),
            incrementMs = incrementMs
        )
        scope.launch {
            val ack = LiveMatchBroadcastClient.shared.updateLiveMatchWithAck(snap)
            isSyncOnline = ack != null
            if (ack != null) {
                applyClockFromTimedSnapshot(ack, sideAfter, finished)
            }
        }
    }

    val executeLocalMove: (Move) -> Unit = { move ->
        val before = board.copy()
        val next = board.copy()
        if (next.makeMove(move)) {
            val uci = moveToUci(move)
            val nextFen = next.toFen()
            val statusAfter = next.gameStatus()
            val endedNow = statusAfter !is GameStatus.Ongoing
            board = next
            boardFen = nextFen
            lastMove = move
            lastMoveUci = uci
            lastMoveSan = runCatching { SanCodec.toSan(before, move) }.getOrDefault(move.to.algebraic)
            lastMoveSpokenPhrase = runCatching {
                ChessMoveSpeechFormatter.formatNaturalMovePhrase(before, move)
            }.getOrDefault(move.to.algebraic)
            moveHistoryUci = moveHistoryUci + uci
            selectedSquare = null
            pendingPromotions = emptyList()
            premove = null
            hasMovedAny = true
            statusMessage = ""
            // Optimista hasta recibir el ACK autoritativo del Worker (~200 ms)
            val localNow = System.currentTimeMillis()
            val spentLocal = (localNow - lastTurnStartMs).coerceAtLeast(0L)
            if (mySide == ChessColor.WHITE) {
                localWhiteDurationsMs = (localWhiteDurationsMs + spentLocal).takeLast(com.chessvoice.core.data.ProLedClockState.MAX_MOVE_DURATION_ENTRIES)
            } else {
                localBlackDurationsMs = (localBlackDurationsMs + spentLocal).takeLast(com.chessvoice.core.data.ProLedClockState.MAX_MOVE_DURATION_ENTRIES)
            }
            lastTurnStartMs = localNow
            val (curW, curB) = OnlineChallengePvpPolicy.computeDisplayClocks(clockSync, localNow)
            val nextW = if (mySide == ChessColor.WHITE) curW + incrementMs else curW
            val nextB = if (mySide == ChessColor.BLACK) curB + incrementMs else curB
            whiteClockMs = nextW.coerceAtLeast(0L)
            blackClockMs = nextB.coerceAtLeast(0L)
            clockSync = clockSync.copy(
                turnStartedAtMs = if (endedNow) 0L else localNow + clockSync.clockOffsetMs,
                whiteRemainingMsAtSync = nextW.coerceAtLeast(0L),
                blackRemainingMsAtSync = nextB.coerceAtLeast(0L),
                sideToMove = next.sideToMove,
                isRunning = !endedNow
            )
            wireEvent = OnlineChallengeWireEvent(isBlindfold = isBlindfold)
            soundManager.playForAppliedMove(before, move, statusAfter)
            lastMoveFlashKey++
            if (!isBlindfold) moveBurstKey++
            if (endedNow) {
                isFinished = true
                statusMessage = OnlineChallengePvpPolicy.formatResultBanner(next, mySide, wireEvent).orEmpty()
            }
            pushSnapshot(
                nextFen,
                uci,
                OnlineChallengePvpPolicy.encodeWireMode(challenge.gameMode),
                endedNow
            )
        } else {
            selectedSquare = null
            soundManager.playIllegalMove()
            if (!isBlindfold) errorShakeKey++
        }
    }

    // Publicación inicial para que el rival y los espectadores encuentren la sala inmediatamente
    LaunchedEffect(matchId, mySide) {
        if (mySide == ChessColor.WHITE) {
            pushSnapshot(
                boardFen,
                "",
                OnlineChallengePvpPolicy.encodeWireMode(challenge.gameMode),
                false
            )
        }
    }

    // Sondeo real del estado remoto exclusivamente en RESUMED (900 ms, AUT-93)
    LaunchedEffect(lifecycleOwner, matchId) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val timed = LiveMatchBroadcastClient.shared.fetchLiveMatchStateTimed(matchId)
                if (timed != null) {
                    val snap = timed.snapshot
                    isSyncOnline = true
                    val remoteRival = if (opponentSide == ChessColor.WHITE) snap.whiteName else snap.blackName
                    val currentRival = if (opponentSide == ChessColor.WHITE) whiteName else blackName
                    if (OnlineChallengePvpPolicy.isMeaningfulPlayerName(remoteRival) &&
                        !OnlineChallengePvpPolicy.isMeaningfulPlayerName(currentRival)
                    ) {
                        val safeRemote = OnlineChallengePvpPolicy.resolveSafeOpponentDisplayName(remoteRival)
                        if (opponentSide == ChessColor.WHITE) whiteName = safeRemote else blackName = safeRemote
                    }
                    val sync = OnlineChallengePvpPolicy.reconcileRemoteSnapshot(
                        localBoard = board,
                        localFen = boardFen,
                        localLastMoveUci = lastMoveUci,
                        localFinished = isFinished,
                        snapshot = snap
                    )
                    applyClockFromTimedSnapshot(
                        timed,
                        sync.board.sideToMove,
                        sync.isRemoteFinished || isFinished
                    )
                    if (sync.applied) {
                        val beforeBoard = board.copy()
                        board = sync.board
                        boardFen = sync.board.toFen()
                        lastMove = sync.lastMove
                        lastMoveUci = sync.lastMoveUci
                        wireEvent = sync.event
                        selectedSquare = null
                        pendingPromotions = emptyList()
                        if (sync.isNewMove) {
                            hasMovedAny = true
                            if (sync.lastMoveUci.isNotBlank()) {
                                moveHistoryUci = moveHistoryUci + sync.lastMoveUci
                            }
                            val movedSide = sync.board.sideToMove.opposite
                            val resolvedMove = sync.lastMove?.let { mv ->
                                beforeBoard.legalMoves().firstOrNull {
                                    it.from == mv.from && it.to == mv.to && it.promotion == mv.promotion
                                } ?: mv
                            }
                            if (resolvedMove != null) {
                                lastMoveSan = runCatching { SanCodec.toSan(beforeBoard, resolvedMove) }
                                    .getOrDefault(resolvedMove.to.algebraic)
                                val phrase = runCatching {
                                    ChessMoveSpeechFormatter.formatNaturalMovePhrase(beforeBoard, resolvedMove)
                                }.getOrDefault(resolvedMove.to.algebraic)
                                lastMoveSpokenPhrase = phrase
                                if (isBlindfold && speakRivalMoves && movedSide == opponentSide) {
                                    onSpeakMove?.invoke("Rival juega $phrase.")
                                }
                                soundManager.playForAppliedMove(beforeBoard, resolvedMove, sync.board.gameStatus())
                            } else {
                                lastMoveSan = sync.lastMoveUci.takeLast(2)
                                soundManager.play(BoardSoundEffect.MOVE)
                            }
                            lastMoveFlashKey++
                            if (!isBlindfold) moveBurstKey++
                        }
                        if (sync.isRemoteFinished && !isFinished) {
                            isFinished = true
                            premove = null
                            val banner = OnlineChallengePvpPolicy.formatResultBanner(
                                board = sync.board,
                                mySide = mySide,
                                event = sync.event,
                                timedOutSide = timedOutSide
                            )
                            statusMessage = banner ?: "Partida finalizada"
                            val st = sync.board.gameStatus()
                            when {
                                sync.event.drawAgreed -> soundManager.play(BoardSoundEffect.DRAW)
                                sync.event.resignedBy == mySide || sync.event.illegalsLossBy == mySide ->
                                    soundManager.play(BoardSoundEffect.DEFEAT)
                                sync.event.resignedBy == opponentSide || sync.event.illegalsLossBy == opponentSide ->
                                    soundManager.play(BoardSoundEffect.VICTORY)
                                st is GameStatus.Checkmate && st.winner == mySide ->
                                    soundManager.play(BoardSoundEffect.VICTORY)
                                st is GameStatus.Checkmate ->
                                    soundManager.play(BoardSoundEffect.DEFEAT)
                                else -> soundManager.play(BoardSoundEffect.DRAW)
                            }
                        } else if (!sync.isRemoteFinished && sync.isNewMove && premove != null && sync.board.sideToMove == mySide) {
                            // AUT-93: Ejecutar Premove automáticamente si sigue siendo legal; si no, limpiar sin penalizar
                            val armed = premove
                            val legalPm = OnlineChallengePvpPolicy.validatePremoveForBoard(
                                board = sync.board,
                                mySide = mySide,
                                premove = armed,
                                autoPromoteQueen = true
                            )
                            premove = null
                            if (legalPm != null) {
                                executeLocalMove(legalPm)
                            } else if (armed != null) {
                                statusMessage = "Premove cancelado (ya no es legal)"
                            }
                        }
                    }
                }
                delay(OnlineChallengePvpPolicy.POLL_INTERVAL_MS)
            }
        }
    }

    // Reloj fluido cada 100 ms derivado del timestamp autoritativo del servidor (AUT-93)
    LaunchedEffect(lifecycleOwner, isFinished, clockSync) {
        if (isFinished || !clockSync.isRunning) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (!isFinished && clockSync.isRunning) {
                val (dispW, dispB) = OnlineChallengePvpPolicy.computeDisplayClocks(
                    clockSync,
                    System.currentTimeMillis()
                )
                whiteClockMs = dispW
                blackClockMs = dispB
                val timedOutNow = when {
                    clockSync.sideToMove == ChessColor.WHITE && dispW == 0L -> ChessColor.WHITE
                    clockSync.sideToMove == ChessColor.BLACK && dispB == 0L -> ChessColor.BLACK
                    else -> null
                }
                if (timedOutNow != null) {
                    timedOutSide = timedOutNow
                    isFinished = true
                    premove = null
                    statusMessage = OnlineChallengePvpPolicy.formatResultBanner(
                        board, mySide, wireEvent, timedOutNow
                    ).orEmpty()
                    soundManager.play(if (mySide == timedOutNow) BoardSoundEffect.DEFEAT else BoardSoundEffect.VICTORY)
                    if (mySide == timedOutNow) {
                        pushSnapshot(
                            boardFen,
                            lastMoveUci,
                            OnlineChallengePvpPolicy.encodeWireMode(challenge.gameMode, resignedBy = timedOutNow),
                            true
                        )
                    }
                    break
                }
                delay(OnlineChallengePvpPolicy.CLOCK_TICK_MS)
            }
        }
    }

    val applyLocalMove: (Move) -> Unit = executeLocalMove

    val handleIllegalInBlindfold: () -> Unit = {
        val eval = BlindfoldIllegalLossPolicy.evaluate(illegalCount, OnlineChallengePvpPolicy.MAX_BLINDFOLD_ILLEGALS)
        illegalCount = eval.illegalCount
        statusMessage = eval.messageEs
        soundManager.playIllegalMove()
        if (eval.isDefeat) {
            isFinished = true
            val ev = OnlineChallengeWireEvent(isBlindfold = true, illegalsLossBy = mySide)
            wireEvent = ev
            statusMessage = eval.messageEs
            soundManager.play(BoardSoundEffect.DEFEAT)
            pushSnapshot(
                boardFen,
                lastMoveUci,
                OnlineChallengePvpPolicy.encodeWireMode(challenge.gameMode, illegalsLossBy = mySide),
                true
            )
        }
    }

    val startRematch: () -> Unit = {
        val nextSide = OnlineChallengePvpPolicy.flipSide(mySide)
        val oldWhite = whiteName
        val oldBlack = blackName
        val nextMatchId = OnlineChallengePvpPolicy.nextRematchMatchId()
        mySide = nextSide
        whiteName = oldBlack
        blackName = oldWhite
        matchId = nextMatchId
        val fresh = ChessBoard.initial()
        board = fresh
        boardFen = fresh.toFen()
        lastMove = null
        lastMoveUci = ""
        lastMoveSan = ""
        lastMoveSpokenPhrase = ""
        moveHistoryUci = emptyList()
        selectedSquare = null
        premove = null
        pendingPromotions = emptyList()
        whiteClockMs = baseClockMs
        blackClockMs = baseClockMs
        clockSync = OnlineClockSyncState(
            whiteRemainingMsAtSync = baseClockMs,
            blackRemainingMsAtSync = baseClockMs,
            incrementMs = incrementMs,
            sideToMove = ChessColor.WHITE,
            isRunning = false
        )
        timedOutSide = null
        illegalCount = 0
        wireEvent = OnlineChallengeWireEvent(isBlindfold = isBlindfold)
        isFinished = false
        hasMovedAny = false
        statusMessage = "Revancha iniciada · Juegas con ${if (nextSide == ChessColor.WHITE) "Blancas" else "Negras"}"
        pushSnapshot(
            fresh.toFen(),
            "",
            OnlineChallengePvpPolicy.encodeWireMode(challenge.gameMode),
            false
        )
    }

    if (showResignDialog) {
        AlertDialog(
            onDismissRequest = { showResignDialog = false },
            containerColor = ChessVoiceColors.Surface,
            title = { Text("¿Abandonar la partida?", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Se enviará la derrota al rival (${opponentShortName}).",
                    color = ChessVoiceColors.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = rememberBubbleClick {
                        showResignDialog = false
                        isFinished = true
                        val ev = OnlineChallengeWireEvent(isBlindfold = isBlindfold, resignedBy = mySide)
                        wireEvent = ev
                        statusMessage = OnlineChallengePvpPolicy.formatResultBanner(board, mySide, ev).orEmpty()
                        soundManager.play(BoardSoundEffect.DEFEAT)
                        pushSnapshot(
                            boardFen,
                            lastMoveUci,
                            OnlineChallengePvpPolicy.encodeWireMode(challenge.gameMode, resignedBy = mySide),
                            true
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.ErrorCoral)
                ) {
                    Text("Abandonar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = rememberBubbleClick { showResignDialog = false }) {
                    Text("Cancelar", color = ChessVoiceColors.TextSecondary)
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val labels = mapOf(
                        PieceType.QUEEN to "Dama",
                        PieceType.ROOK to "Torre",
                        PieceType.BISHOP to "Alfil",
                        PieceType.KNIGHT to "Caballo"
                    )
                    pendingPromotions.forEach { pm ->
                        val pType = pm.promotion ?: return@forEach
                        Button(
                            onClick = rememberBubbleClick { applyLocalMove(pm) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(labels[pType] ?: pType.name, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    val legalTargets = remember(board, selectedSquare, isBlindfold, isMyTurn) {
        if (isBlindfold || !isMyTurn || selectedSquare == null) {
            emptySet()
        } else {
            board.legalMovesFrom(selectedSquare!!).map { it.to }.toSet()
        }
    }
    val modeLabel = when (challenge.gameMode) {
        ChallengeGameMode.TWO_PLAYER_BLINDFOLD -> "A ciegas Online"
        ChallengeGameMode.DINO_TACTICS_DUEL -> "Duelo PvP Online"
        ChallengeGameMode.TWO_PLAYER_STANDARD -> "Online PvP"
    }
    val rivalClockMs = if (mySide == ChessColor.WHITE) blackClockMs else whiteClockMs
    val myClockMs = if (mySide == ChessColor.WHITE) whiteClockMs else blackClockMs
    val rivalOffersDraw = !isFinished && wireEvent.drawOfferBy == opponentSide

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Cabecera compacta
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = rememberBubbleClick(onBack)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isSyncOnline) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentGold)
                    )
                    Text(
                        text = "$modeLabel · ${challenge.timeControl}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "vs $opponentShortName · Sala ${matchId.takeLast(8)} · Sin motor",
                    fontSize = 11.sp,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isBlindfold) {
                Surface(
                    color = ChessVoiceColors.AccentGoldSoft,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.border(1.dp, ChessVoiceColors.AccentGold, RoundedCornerShape(8.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.VisibilityOff, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(13.dp))
                        Text(
                            text = "Il. $illegalCount/${OnlineChallengePvpPolicy.MAX_BLINDFOLD_ILLEGALS}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentGold
                        )
                    }
                }
            }
        }

        if (showPaceDialog) {
            com.chessvoice.app.ui.components.ClockPaceChartDialog(
                whiteDurationsMs = localWhiteDurationsMs,
                blackDurationsMs = localBlackDurationsMs,
                onDismiss = { showPaceDialog = false }
            )
        }
        // Reloj del rival
        OnlinePlayerClockStrip(
            name = opponentShortName,
            sideLabel = if (opponentSide == ChessColor.WHITE) "Blancas" else "Negras",
            clockMs = rivalClockMs,
            active = !isFinished && board.sideToMove == opponentSide,
            onOpenPace = if (localWhiteDurationsMs.isNotEmpty() || localBlackDurationsMs.isNotEmpty()) ({ showPaceDialog = true }) else null
        )

        // Banner de turno o resultado
        val bannerText = when {
            isFinished -> statusMessage.ifBlank {
                OnlineChallengePvpPolicy.formatResultBanner(board, mySide, wireEvent, timedOutSide) ?: "Partida finalizada"
            }
            rivalOffersDraw -> "$opponentShortName ofrece tablas"
            statusMessage.isNotBlank() -> statusMessage
            isMyTurn -> "Tu turno (${if (mySide == ChessColor.WHITE) "Blancas" else "Negras"})"
            else -> "Turno de $opponentShortName"
        }
        Surface(
            color = when {
                isFinished -> ChessVoiceColors.AccentBlueSoft
                rivalOffersDraw -> ChessVoiceColors.AccentGoldSoft
                isMyTurn -> ChessVoiceColors.AccentEmeraldSoft
                else -> ChessVoiceColors.SurfaceElevated
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    when {
                        isFinished -> ChessVoiceColors.AccentBlue
                        rivalOffersDraw -> ChessVoiceColors.AccentGold
                        isMyTurn -> ChessVoiceColors.AccentEmerald
                        else -> ChessVoiceColors.Divider
                    },
                    RoundedCornerShape(10.dp)
                )
        ) {
            Text(
                text = bannerText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        val lastMoveByMe = OnlineChallengePvpPolicy.resolveLastMoveByMe(board, mySide, lastMove != null)
        val lastMoveBorderColor = OnlineChallengePvpPolicy.resolveLastMoveBorderSide(lastMoveByMe)?.let { Color(it.hexColor) }
        val displayLastSan = lastMoveSan.ifBlank { lastMove?.to?.algebraic ?: lastMoveUci.takeLast(2) }
        if (detectedOpening != null || (lastMove != null && lastMoveByMe != null) || premove != null || (isBlindfold && onSpeakMove != null)) {
            Row(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                detectedOpening?.let { op ->
                    com.chessvoice.app.core.personalities.CompactOpeningBadgeChip(match = op)
                }
                premove?.let { pm ->
                    Surface(
                        color = Color(0x2906B6D4),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(1.dp, Color(0xFF06B6D4), RoundedCornerShape(999.dp))
                            .clip(RoundedCornerShape(999.dp))
                            .clickableWithBubble { premove = null }
                    ) {
                        Text(
                            text = "Premove: ${pm.from.algebraic}→${pm.to.algebraic} ×",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF06B6D4),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (lastMove != null && lastMoveByMe != null && displayLastSan.isNotBlank()) {
                    val chipColor = Color(
                        if (lastMoveByMe) 0xFF22C55EL else 0xFFEF4444L
                    )
                    Surface(
                        color = chipColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.border(1.dp, chipColor, RoundedCornerShape(999.dp))
                    ) {
                        Text(
                            text = if (lastMoveByMe) "Última: $displayLastSan" else "Rival: $displayLastSan",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = chipColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (isBlindfold && onSpeakMove != null) {
                    val voiceColor = if (speakRivalMoves) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary
                    Surface(
                        color = if (speakRivalMoves) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (speakRivalMoves) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                                RoundedCornerShape(999.dp)
                            )
                            .clip(RoundedCornerShape(999.dp))
                            .clickableWithBubble {
                                val nextEnabled = !speakRivalMoves
                                speakRivalMoves = nextEnabled
                                if (nextEnabled && lastMoveSpokenPhrase.isNotBlank()) {
                                    val prefix = if (lastMoveByMe == false) "Rival jugó " else "Última jugada "
                                    onSpeakMove("$prefix$lastMoveSpokenPhrase.")
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (speakRivalMoves) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                contentDescription = "Lectura por voz con Reina",
                                tint = voiceColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Voz",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = voiceColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Tablero sincronizado Online PvP
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            ChessBoardView(
                board = board,
                palette = preferences.toBoardPalette(),
                pieceSet = preferences.pieceSet,
                flipped = mySide == ChessColor.BLACK,
                selectedSquare = selectedSquare,
                legalTargets = legalTargets,
                lastMove = lastMove,
                showCoordinates = preferences.showCoordinates,
                showLegalHints = !isBlindfold && preferences.showLegalMoveHints,
                hidePieces = isBlindfold,
                enabled = !isFinished,
                edgeToEdge = !preferences.showBoardFrame,
                tacticSuccessBurstKey = moveBurstKey,
                tacticErrorShakeKey = errorShakeKey,
                highlightLastMoveBorder = lastMoveBorderColor != null,
                lastMoveBorderColor = lastMoveBorderColor,
                lastMoveFlashKey = lastMoveFlashKey,
                premoveFromSquare = premove?.from,
                premoveToSquare = premove?.to,
                onMoveDrag = if (isBlindfold) null else { from, to ->
                    if (!isMyTurn) {
                        premove = OnlinePremove(from = from, to = to, promotion = PieceType.QUEEN)
                        selectedSquare = null
                        statusMessage = "Premove listo: ${from.algebraic}→${to.algebraic}"
                        return@ChessBoardView
                    }
                    val matching = board.legalMoves().filter { it.from == from && it.to == to }
                    when {
                        matching.size == 1 -> applyLocalMove(matching.first())
                        matching.size > 1 -> pendingPromotions = matching
                        else -> {
                            soundManager.playIllegalMove()
                            errorShakeKey++
                        }
                    }
                },
                onSquareClick = { tapped ->
                    if (isFinished) return@ChessBoardView
                    if (!isMyTurn) {
                        // AUT-93: Permitir armar/cancelar Premove origen→destino mientras juega el rival
                        when (
                            val pmRes = OnlineChallengePvpPolicy.handlePremoveTap(
                                board = board,
                                mySide = mySide,
                                currentPremove = premove,
                                selectedSquare = selectedSquare,
                                tappedSquare = tapped,
                                isBlindfold = isBlindfold,
                                autoPromoteQueen = true
                            )
                        ) {
                            is PremoveTapOutcome.Selected -> selectedSquare = pmRes.square
                            PremoveTapOutcome.Cleared -> {
                                selectedSquare = null
                                premove = null
                            }
                            is PremoveTapOutcome.Armed -> {
                                selectedSquare = null
                                premove = pmRes.premove
                                statusMessage = "Premove listo: ${pmRes.premove.from.algebraic}→${pmRes.premove.to.algebraic}"
                            }
                        }
                        return@ChessBoardView
                    }
                    // AUT-93: One-Tap Move desactivado siempre en Online PvP (exige origen → destino)
                    when (
                        val res = BlindfoldTapPolicy.handleTap(
                            board = board,
                            selectedSquare = selectedSquare,
                            tappedSquare = tapped,
                            allowOneTapWhenNonStrict = OnlineChallengePvpPolicy.shouldAllowOneTapMove()
                        )
                    ) {
                        is BlindfoldTapResolution.Selected -> selectedSquare = res.square
                        BlindfoldTapResolution.Deselected -> selectedSquare = null
                        is BlindfoldTapResolution.LegalMove -> applyLocalMove(res.move)
                        is BlindfoldTapResolution.PromotionRequired -> pendingPromotions = res.moves
                        is BlindfoldTapResolution.IllegalAttempt -> {
                            selectedSquare = null
                            if (isBlindfold) {
                                handleIllegalInBlindfold()
                            } else {
                                statusMessage = res.reasonEs
                                soundManager.playIllegalMove()
                                errorShakeKey++
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )
        }

        // Mi reloj
        OnlinePlayerClockStrip(
            name = localShortName,
            sideLabel = if (mySide == ChessColor.WHITE) "Blancas" else "Negras",
            clockMs = myClockMs,
            active = !isFinished && isMyTurn
        )

        // Barra inferior de acciones
        if (isFinished) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = rememberBubbleClick(onBack),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Inicio", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = rememberBubbleClick(startRematch),
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = ChessVoiceColors.OnEmerald)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Revancha", color = ChessVoiceColors.OnEmerald, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (rivalOffersDraw) {
                    Button(
                        onClick = rememberBubbleClick {
                            isFinished = true
                            val ev = OnlineChallengeWireEvent(isBlindfold = isBlindfold, drawAgreed = true)
                            wireEvent = ev
                            statusMessage = OnlineChallengePvpPolicy.formatResultBanner(board, mySide, ev).orEmpty()
                            soundManager.play(BoardSoundEffect.DRAW)
                            pushSnapshot(
                                boardFen,
                                lastMoveUci,
                                OnlineChallengePvpPolicy.encodeWireMode(challenge.gameMode, drawAgreed = true),
                                true
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Handshake, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF1F1600))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Aceptar tablas", color = Color(0xFF1F1600), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = rememberBubbleClick {
                            wireEvent = OnlineChallengeWireEvent(isBlindfold = isBlindfold, drawOfferBy = mySide)
                            statusMessage = "Tablas ofrecidas a $opponentShortName"
                            pushSnapshot(
                                boardFen,
                                lastMoveUci,
                                OnlineChallengePvpPolicy.encodeWireMode(challenge.gameMode, drawOfferBy = mySide),
                                false
                            )
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Handshake, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tablas", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = rememberBubbleClick { showResignDialog = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Flag, contentDescription = null, tint = ChessVoiceColors.ErrorCoral, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Abandonar", color = ChessVoiceColors.ErrorCoral, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}

@Composable
private fun OnlinePlayerClockStrip(
    name: String,
    sideLabel: String,
    clockMs: Long,
    active: Boolean,
    onOpenPace: (() -> Unit)? = null
) {
    Surface(
        color = if (active) ChessVoiceColors.SurfaceElevated else ChessVoiceColors.Surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = sideLabel,
                        fontSize = 10.5.sp,
                        color = if (active) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary
                    )
                    if (onOpenPace != null) {
                        Text(
                            text = "Ver ritmo",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentBlue,
                            modifier = Modifier.clickable(onClick = onOpenPace)
                        )
                    }
                }
            }
            com.chessvoice.app.ui.components.CompactLedClockChip(
                remainingMs = clockMs,
                isActive = active,
                digitHeight = 16.dp,
                horizontalPadding = 7.dp,
                verticalPadding = 3.dp
            )
        }
    }
}
