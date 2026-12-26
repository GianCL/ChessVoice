package com.chessvoice.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.alpha
import com.chessvoice.core.data.MotionTokens
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.R
import com.chessvoice.app.ui.theme.BoardPalette
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Piece
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.BlindfoldLastMovePolicy
import com.chessvoice.core.data.PieceSetId
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Puente ligero de `lastMove` para **A ciegas pactado** en 2 jugadores Online (`AUT-70`),
 * permitiendo mostrar `from→to` cuando `hidePieces == true` sin modificar `TwoPlayerMatchScreen.kt`
 * (mantiene `MAX_DEX_REGISTERS_2P < 256`). Se valida siempre contra el tablero actual.
 */
object BlindfoldTwoPlayerLastMoveBridge {
    var current by mutableStateOf<Move?>(null)

    fun resolveFor(board: ChessBoard): Move? {
        val candidate = current ?: return null
        return if (BlindfoldLastMovePolicy.matchesBoardPosition(board, candidate)) candidate else null
    }

    fun clear() {
        current = null
    }
}

fun Piece.toDrawableRes(pieceSet: PieceSetId = PieceSetId.CBURNETT): Int = when (pieceSet) {
    PieceSetId.CBURNETT -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_wb
        Piece.WHITE_ROOK -> R.drawable.piece_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_wq
        Piece.WHITE_KING -> R.drawable.piece_wk
        Piece.BLACK_PAWN -> R.drawable.piece_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_bb
        Piece.BLACK_ROOK -> R.drawable.piece_br
        Piece.BLACK_QUEEN -> R.drawable.piece_bq
        Piece.BLACK_KING -> R.drawable.piece_bk
    }
    PieceSetId.MERIDA -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_merida_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_merida_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_merida_wb
        Piece.WHITE_ROOK -> R.drawable.piece_merida_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_merida_wq
        Piece.WHITE_KING -> R.drawable.piece_merida_wk
        Piece.BLACK_PAWN -> R.drawable.piece_merida_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_merida_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_merida_bb
        Piece.BLACK_ROOK -> R.drawable.piece_merida_br
        Piece.BLACK_QUEEN -> R.drawable.piece_merida_bq
        Piece.BLACK_KING -> R.drawable.piece_merida_bk
    }
    PieceSetId.KOSAL -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_kosal_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_kosal_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_kosal_wb
        Piece.WHITE_ROOK -> R.drawable.piece_kosal_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_kosal_wq
        Piece.WHITE_KING -> R.drawable.piece_kosal_wk
        Piece.BLACK_PAWN -> R.drawable.piece_kosal_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_kosal_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_kosal_bb
        Piece.BLACK_ROOK -> R.drawable.piece_kosal_br
        Piece.BLACK_QUEEN -> R.drawable.piece_kosal_bq
        Piece.BLACK_KING -> R.drawable.piece_kosal_bk
    }
    PieceSetId.CHESSNUT -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_chessnut_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_chessnut_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_chessnut_wb
        Piece.WHITE_ROOK -> R.drawable.piece_chessnut_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_chessnut_wq
        Piece.WHITE_KING -> R.drawable.piece_chessnut_wk
        Piece.BLACK_PAWN -> R.drawable.piece_chessnut_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_chessnut_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_chessnut_bb
        Piece.BLACK_ROOK -> R.drawable.piece_chessnut_br
        Piece.BLACK_QUEEN -> R.drawable.piece_chessnut_bq
        Piece.BLACK_KING -> R.drawable.piece_chessnut_bk
    }
    PieceSetId.FANTASY -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_fantasy_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_fantasy_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_fantasy_wb
        Piece.WHITE_ROOK -> R.drawable.piece_fantasy_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_fantasy_wq
        Piece.WHITE_KING -> R.drawable.piece_fantasy_wk
        Piece.BLACK_PAWN -> R.drawable.piece_fantasy_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_fantasy_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_fantasy_bb
        Piece.BLACK_ROOK -> R.drawable.piece_fantasy_br
        Piece.BLACK_QUEEN -> R.drawable.piece_fantasy_bq
        Piece.BLACK_KING -> R.drawable.piece_fantasy_bk
    }
    PieceSetId.SPATIAL -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_spatial_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_spatial_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_spatial_wb
        Piece.WHITE_ROOK -> R.drawable.piece_spatial_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_spatial_wq
        Piece.WHITE_KING -> R.drawable.piece_spatial_wk
        Piece.BLACK_PAWN -> R.drawable.piece_spatial_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_spatial_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_spatial_bb
        Piece.BLACK_ROOK -> R.drawable.piece_spatial_br
        Piece.BLACK_QUEEN -> R.drawable.piece_spatial_bq
        Piece.BLACK_KING -> R.drawable.piece_spatial_bk
    }
    PieceSetId.CELTIC -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_celtic_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_celtic_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_celtic_wb
        Piece.WHITE_ROOK -> R.drawable.piece_celtic_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_celtic_wq
        Piece.WHITE_KING -> R.drawable.piece_celtic_wk
        Piece.BLACK_PAWN -> R.drawable.piece_celtic_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_celtic_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_celtic_bb
        Piece.BLACK_ROOK -> R.drawable.piece_celtic_br
        Piece.BLACK_QUEEN -> R.drawable.piece_celtic_bq
        Piece.BLACK_KING -> R.drawable.piece_celtic_bk
    }
    PieceSetId.MPCHESS -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_mpchess_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_mpchess_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_mpchess_wb
        Piece.WHITE_ROOK -> R.drawable.piece_mpchess_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_mpchess_wq
        Piece.WHITE_KING -> R.drawable.piece_mpchess_wk
        Piece.BLACK_PAWN -> R.drawable.piece_mpchess_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_mpchess_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_mpchess_bb
        Piece.BLACK_ROOK -> R.drawable.piece_mpchess_br
        Piece.BLACK_QUEEN -> R.drawable.piece_mpchess_bq
        Piece.BLACK_KING -> R.drawable.piece_mpchess_bk
    }
    PieceSetId.KIWEN_SUWI -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_kiwen_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_kiwen_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_kiwen_wb
        Piece.WHITE_ROOK -> R.drawable.piece_kiwen_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_kiwen_wq
        Piece.WHITE_KING -> R.drawable.piece_kiwen_wk
        Piece.BLACK_PAWN -> R.drawable.piece_kiwen_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_kiwen_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_kiwen_bb
        Piece.BLACK_ROOK -> R.drawable.piece_kiwen_br
        Piece.BLACK_QUEEN -> R.drawable.piece_kiwen_bq
        Piece.BLACK_KING -> R.drawable.piece_kiwen_bk
    }
}

private fun squareToGrid(sq: Square, flipped: Boolean): Pair<Int, Int> {
    val col = if (flipped) 7 - sq.file else sq.file
    val row = if (flipped) sq.rank else 7 - sq.rank
    return col to row
}

private fun offsetToSquare(pos: Offset, boardPx: Float, flipped: Boolean): Square? {
    if (boardPx <= 0f || pos.x < 0f || pos.y < 0f || pos.x >= boardPx || pos.y >= boardPx) return null
    val sqPx = boardPx / 8f
    val col = (pos.x / sqPx).toInt().coerceIn(0, 7)
    val row = (pos.y / sqPx).toInt().coerceIn(0, 7)
    val file = if (flipped) 7 - col else col
    val rank = if (flipped) row else 7 - row
    return Square.of(file, rank)
}

/**
 * Tablero profesional de Chess Voice v1.1 inspirado en `flutter-chessground` de Lichess:
 * - Aprovechamiento total del ancho de pantalla (edge-to-edge).
 * - Interacción táctil fluida mediante pulsación (tap-tap) Y arrastre directo (drag-and-drop)
 *   con pieza elevada sobre el dedo y halo de destino.
 * - Animación suave de desplazamiento (165 ms) en jugadas por toque, voz o Stockfish.
 * - Resaltado radial de jaque, triángulos de esquina para capturas y puntos centrados para casillas libres.
 * - Selector inline de coronación directamente sobre la columna destino (orden Dama, Caballo, Torre, Alfil).
 */
@Composable
fun ChessBoardView(
    board: ChessBoard,
    palette: BoardPalette,
    pieceSet: PieceSetId = PieceSetId.CBURNETT,
    flipped: Boolean,
    selectedSquare: Square?,
    legalTargets: Set<Square>,
    lastMove: Move?,
    hintFromSquare: Square? = null,
    hintToSquare: Square? = null,
    highlightSquare: Square? = null,
    highlightSquareColor: Color? = null,
    classificationBadgeSquare: Square? = null,
    classificationBadgeSymbol: String? = null,
    classificationBadgeColor: Color? = null,
    showCoordinates: Boolean = true,
    showLegalHints: Boolean = true,
    hidePieces: Boolean = false,
    rotateTopPieces180: Boolean = false,
    enabled: Boolean = true,
    edgeToEdge: Boolean = true,
    compactPreview: Boolean = false,
    pendingPromotionMoves: List<Move> = emptyList(),
    onPromotionSelected: ((PieceType) -> Unit)? = null,
    onDismissPromotion: (() -> Unit)? = null,
    onMoveDrag: ((from: Square, to: Square) -> Unit)? = null,
    onSquareClick: (Square) -> Unit,
    modifier: Modifier = Modifier,
    tacticSuccessBurstKey: Int = 0,
    tacticErrorShakeKey: Int = 0,
    highlightLastMoveBorder: Boolean = false,
    lastMoveBorderColor: Color? = null,
    lastMoveFlashKey: Int = 0,
    premoveFromSquare: Square? = null,
    premoveToSquare: Square? = null
) {
    val animStyle = LocalBoardAnimationStyle.current
    val animFlags = BoardAnimationPolicy.resolveFlags(animStyle, hidePieces = hidePieces || compactPreview)
    val effectiveLastMove = lastMove ?: if (hidePieces && !compactPreview) {
        BlindfoldTwoPlayerLastMoveBridge.resolveFor(board)
    } else {
        null
    }
    val blindfoldMask = BlindfoldLastMovePolicy.resolveMask(
        hidePieces = hidePieces,
        hasLastMove = effectiveLastMove != null
    )
    val isCheckmateNow = remember(board, hidePieces, compactPreview) {
        !hidePieces && !compactPreview && board.gameStatus() is com.chessvoice.core.chess.GameStatus.Checkmate
    }
    val checkedKingSquare = remember(board) {
        if (board.inCheck(board.sideToMove)) {
            (0..63).firstOrNull { idx ->
                val p = board.pieceAt(idx)
                p != null && p.color == board.sideToMove && p.type == PieceType.KING
            }?.let { Square(it) }
        } else {
            null
        }
    }

    // Estado de arrastre activo
    var draggingFrom by remember { mutableStateOf<Square?>(null) }
    var draggingPiece by remember { mutableStateOf<Piece?>(null) }
    var dragFingerPos by remember { mutableStateOf<Offset?>(null) }
    var dragHoverSquare by remember { mutableStateOf<Square?>(null) }
    var lastDroppedMove by remember { mutableStateOf<Pair<Square, Square>?>(null) }

    // Animaciones del tablero (AUT-69: rebote, salto de caballo, captura, enroque, coronación, jaque, mate)
    val slideProgress = remember { Animatable(1f) }
    val captureProgress = remember { Animatable(1f) }
    val promotionProgress = remember { Animatable(1f) }
    val checkShakeProgress = remember { Animatable(1f) }
    val stormPulseProgress = remember { Animatable(1f) }
    val tacticBurstProgress = remember { Animatable(1f) }
    val tacticShakeProgress = remember { Animatable(1f) }
    val lastMoveFlashProgress = remember { Animatable(1f) }
    val confettiProgress = remember { Animatable(1f) }
    var animatedMove by remember { mutableStateOf<Move?>(null) }
    var stormPulseSquare by remember { mutableStateOf<Square?>(null) }
    var captureSquare by remember { mutableStateOf<Square?>(null) }
    var capturedPieceFade by remember { mutableStateOf<Piece?>(null) }
    var promotionSquare by remember { mutableStateOf<Square?>(null) }
    var previousBoardSnapshot by remember { mutableStateOf<ChessBoard?>(null) }
    val slideDurationMs = rememberMotionDuration(MotionTokens.BASE_MS)
    val hidePiecesAlpha by animateFloatAsState(
        targetValue = if (hidePieces) 0f else 1f,
        animationSpec = tween(durationMillis = slideDurationMs, easing = FastOutSlowInEasing),
        label = "hidePiecesAlpha"
    )
    val checkGlowAlpha by animateFloatAsState(
        targetValue = if (checkedKingSquare != null) 1f else 0f,
        animationSpec = tween(durationMillis = slideDurationMs, easing = FastOutSlowInEasing),
        label = "checkGlowAlpha"
    )

    LaunchedEffect(lastMove, board, compactPreview, slideDurationMs, hidePieces, animStyle) {
        val prev = previousBoardSnapshot
        previousBoardSnapshot = board
        if (!animFlags.enableSlide || lastMove == null || slideDurationMs == 0) {
            animatedMove = null
            captureSquare = null
            capturedPieceFade = null
            promotionSquare = null
            stormPulseSquare = null
            slideProgress.snapTo(1f)
            captureProgress.snapTo(1f)
            promotionProgress.snapTo(1f)
            stormPulseProgress.snapTo(1f)
            return@LaunchedEffect
        }
        val enableStormPulse = BoardAnimationPolicy.shouldTriggerStormMovePulse(animStyle, hidePieces)
        if (enableStormPulse) {
            stormPulseSquare = lastMove.to
            stormPulseProgress.snapTo(0f)
        } else {
            stormPulseSquare = null
        }
        val captureEffect = if (animFlags.enableCaptureParticles) {
            BoardAnimationPolicy.resolveCaptureEffect(prev, board, lastMove)
        } else {
            null
        }
        if (captureEffect != null) {
            capturedPieceFade = captureEffect.piece
            captureSquare = captureEffect.square
            captureProgress.snapTo(0f)
        } else {
            capturedPieceFade = null
            captureSquare = null
        }
        if (lastMove.promotion != null && animFlags.enablePromotionFlash) {
            promotionSquare = lastMove.to
            promotionProgress.snapTo(0f)
        } else {
            promotionSquare = null
        }
        if (lastDroppedMove == (lastMove.from to lastMove.to)) {
            lastDroppedMove = null
            animatedMove = null
            slideProgress.snapTo(1f)
        } else {
            animatedMove = lastMove
            slideProgress.snapTo(0f)
            if (animFlags.enableBouncySpring) {
                slideProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            } else {
                slideProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = BoardAnimationPolicy.SUBTLE_SLIDE_MS,
                        easing = FastOutSlowInEasing
                    )
                )
            }
            animatedMove = null
        }
        if (captureSquare != null) {
            captureProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = BoardAnimationPolicy.CAPTURE_BURST_MS, easing = FastOutSlowInEasing)
            )
            captureSquare = null
            capturedPieceFade = null
        }
        if (promotionSquare != null) {
            promotionProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = BoardAnimationPolicy.PROMOTION_FLASH_MS, easing = FastOutSlowInEasing)
            )
            promotionSquare = null
        }
        if (stormPulseSquare != null) {
            stormPulseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = BoardAnimationPolicy.STORM_MOVE_PULSE_MS, easing = FastOutSlowInEasing)
            )
            stormPulseSquare = null
        }
    }

    LaunchedEffect(checkedKingSquare, animFlags.enableCheckShake) {
        if (checkedKingSquare != null && animFlags.enableCheckShake) {
            checkShakeProgress.snapTo(0f)
            checkShakeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = BoardAnimationPolicy.CHECK_SHAKE_MS)
            )
        } else {
            checkShakeProgress.snapTo(1f)
        }
    }

    LaunchedEffect(isCheckmateNow, animFlags.enableMateConfetti) {
        if (isCheckmateNow && animFlags.enableMateConfetti) {
            confettiProgress.snapTo(0f)
            confettiProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = BoardAnimationPolicy.CONFETTI_DURATION_MS)
            )
        } else {
            confettiProgress.snapTo(1f)
        }
    }

    LaunchedEffect(tacticSuccessBurstKey, animFlags.enableTacticFeedback) {
        if (tacticSuccessBurstKey > 0 && animFlags.enableTacticFeedback) {
            tacticBurstProgress.snapTo(0f)
            tacticBurstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = BoardAnimationPolicy.TACTIC_BURST_MS)
            )
        }
    }

    val globalErrorShakeSeq by BoardFeedbackBus.errorShakeSeq.collectAsState()
    var lastSeenGlobalShake by remember { mutableIntStateOf(globalErrorShakeSeq) }
    val shouldAllowErrorShake = BoardAnimationPolicy.shouldTriggerErrorShake(
        style = animStyle,
        hidePieces = hidePieces,
        reducedMotion = slideDurationMs == 0
    )

    LaunchedEffect(tacticErrorShakeKey, globalErrorShakeSeq, shouldAllowErrorShake) {
        val globalFired = globalErrorShakeSeq != lastSeenGlobalShake
        lastSeenGlobalShake = globalErrorShakeSeq
        if (!compactPreview && shouldAllowErrorShake && (tacticErrorShakeKey > 0 || globalFired)) {
            tacticShakeProgress.snapTo(0f)
            tacticShakeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = BoardAnimationPolicy.TACTIC_SHAKE_MS)
            )
        }
    }

    LaunchedEffect(lastMoveFlashKey, animStyle) {
        if (!compactPreview &&
            lastMoveFlashKey > 0 &&
            animStyle != com.chessvoice.core.data.BoardAnimationStyle.OFF &&
            slideDurationMs > 0
        ) {
            lastMoveFlashProgress.snapTo(0f)
            lastMoveFlashProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing)
            )
        } else {
            lastMoveFlashProgress.snapTo(1f)
        }
    }

    val latestBoard by rememberUpdatedState(board)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestFlipped by rememberUpdatedState(flipped)
    val latestOnSquareClick by rememberUpdatedState(onSquareClick)
    val latestOnMoveDrag by rememberUpdatedState(onMoveDrag)
    val latestHasPromotion by rememberUpdatedState(pendingPromotionMoves.isNotEmpty())

    val showFrame = BoardFramePolicy.resolveShouldDrawFrame(LocalShowBoardFrame.current, compactPreview)
    val boardCornerDp = BoardFramePolicy.resolveBoardCornerDp(showFrame, edgeToEdge, compactPreview)
    val boardShape = RoundedCornerShape(boardCornerDp.dp)
    val density = LocalDensity.current
    val coordinateStyle = LocalBoardCoordinateStyle.current
    val borderStyle = LocalBoardBorderStyle.current

    val boardGrid: @Composable () -> Unit = {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(boardShape)
    ) {
        val boardWidthDp = maxWidth
        val squareSizeDp = boardWidthDp / 8f
        val boardPx = with(density) { boardWidthDp.toPx() }
        val squarePx = boardPx / 8f
        val dragSlopPx = with(density) { 10.dp.toPx() }

        val gestureModifier = if (!compactPreview) {
            Modifier.pointerInput(boardPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled || latestHasPromotion) return@awaitEachGesture

                    val startPos = down.position
                    val startSq = offsetToSquare(startPos, boardPx, latestFlipped) ?: return@awaitEachGesture
                    val startPiece = latestBoard.pieceAt(startSq)
                    val canDrag = !hidePieces &&
                        latestOnMoveDrag != null &&
                        startPiece != null &&
                        startPiece.color == latestBoard.sideToMove

                    var isDragging = false
                    var lastPos = startPos

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            // Liberación del dedo
                            if (isDragging) {
                                val targetSq = offsetToSquare(lastPos, boardPx, latestFlipped)
                                draggingFrom = null
                                draggingPiece = null
                                dragFingerPos = null
                                dragHoverSquare = null
                                if (targetSq != null && targetSq != startSq) {
                                    lastDroppedMove = startSq to targetSq
                                    latestOnMoveDrag?.invoke(startSq, targetSq)
                                }
                            } else {
                                latestOnSquareClick(startSq)
                            }
                            break
                        }

                        lastPos = change.position
                        if (!isDragging && canDrag) {
                            val dist = hypot(lastPos.x - startPos.x, lastPos.y - startPos.y)
                            if (dist > dragSlopPx) {
                                isDragging = true
                                draggingFrom = startSq
                                draggingPiece = startPiece
                                dragFingerPos = lastPos
                                dragHoverSquare = offsetToSquare(lastPos, boardPx, latestFlipped)
                                // Seleccionar origen para iluminar destinos legales durante el arrastre
                                latestOnSquareClick(startSq)
                            }
                        }

                        if (isDragging) {
                            change.consume()
                            dragFingerPos = lastPos
                            dragHoverSquare = offsetToSquare(lastPos, boardPx, latestFlipped)
                        }
                    }
                }
            }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier)
        ) {
            // 1. Capa vectorial de casillas, resaltados, jaque radial, destinos legales y flecha de pista
            Canvas(modifier = Modifier.fillMaxSize()) {
                val sqSize = size.width / 8f

                for (row in 0..7) {
                    val rank = if (flipped) row else 7 - row
                    for (col in 0..7) {
                        val file = if (flipped) 7 - col else col
                        val sq = Square.of(file, rank)
                        val isLight = sq.isLightSquare
                        val isLastMove = blindfoldMask.showLastMove && effectiveLastMove != null && (sq == effectiveLastMove.from || sq == effectiveLastMove.to)
                        val isSelected = selectedSquare == sq || (blindfoldMask.allowDrag && draggingFrom == sq)
                        val topLeft = Offset(col * sqSize, row * sqSize)

                        val baseColor = when {
                            isLastMove -> if (isLight) palette.lastMoveLight else palette.lastMoveDark
                            else -> if (isLight) palette.lightSquare else palette.darkSquare
                        }
                        drawRect(color = baseColor, topLeft = topLeft, size = Size(sqSize, sqSize))

                        // Resaltado de Premove armado en cian suave (Online PvP, AUT-93)
                        if (sq == premoveFromSquare || sq == premoveToSquare) {
                            val pmBorderW = 2.5.dp.toPx()
                            drawRect(
                                color = Color(0x5206B6D4),
                                topLeft = topLeft,
                                size = Size(sqSize, sqSize)
                            )
                            drawRect(
                                color = Color(0xFF06B6D4),
                                topLeft = Offset(topLeft.x + pmBorderW / 2f, topLeft.y + pmBorderW / 2f),
                                size = Size(sqSize - pmBorderW, sqSize - pmBorderW),
                                style = Stroke(width = pmBorderW)
                            )
                        }

                        // Contorno bien visible de última jugada + destello ~550 ms en destino (AUT-92, AUT-93)
                        if (isLastMove && highlightLastMoveBorder && lastMoveBorderColor != null) {
                            val flashP = lastMoveFlashProgress.value
                            val isDest = effectiveLastMove != null && sq == effectiveLastMove.to
                            val pulseBoost = if (isDest && flashP < 1f) (1f - flashP) else 0f
                            val borderW = (3.5f + pulseBoost * 2.5f).dp.toPx()
                            if (isDest && pulseBoost > 0.01f) {
                                drawRect(
                                    color = lastMoveBorderColor.copy(alpha = 0.48f * pulseBoost),
                                    topLeft = topLeft,
                                    size = Size(sqSize, sqSize)
                                )
                            }
                            drawRect(
                                color = lastMoveBorderColor,
                                topLeft = Offset(topLeft.x + borderW / 2f, topLeft.y + borderW / 2f),
                                size = Size(sqSize - borderW, sqSize - borderW),
                                style = Stroke(width = borderW)
                            )
                        }

                        // Textura sutil de veta de madera para temas de acabado madera (AUT-CHESSVOICE-25)
                        if (palette.woodGrain) {
                            val grainColor = if (isLight) Color(0x0E6E4726) else Color(0x14FFFFFF)
                            val strokeW = (sqSize * 0.025f).coerceAtLeast(1f)
                            drawLine(
                                color = grainColor,
                                start = Offset(topLeft.x, topLeft.y + sqSize * 0.28f),
                                end = Offset(topLeft.x + sqSize, topLeft.y + sqSize * 0.22f),
                                strokeWidth = strokeW
                            )
                            drawLine(
                                color = grainColor,
                                start = Offset(topLeft.x, topLeft.y + sqSize * 0.62f),
                                end = Offset(topLeft.x + sqSize, topLeft.y + sqSize * 0.56f),
                                strokeWidth = strokeW
                            )
                            drawLine(
                                color = grainColor,
                                start = Offset(topLeft.x, topLeft.y + sqSize * 0.88f),
                                end = Offset(topLeft.x + sqSize, topLeft.y + sqSize * 0.82f),
                                strokeWidth = strokeW
                            )
                        }

                        if (isSelected) {
                            if (hidePieces) {
                                // En modo a ciegas: solo un borde sutil sin revelar si hay pieza
                                val borderW = (sqSize * 0.08f).coerceAtLeast(2.5f)
                                drawRect(
                                    color = palette.selectedSquare.copy(alpha = 0.85f),
                                    topLeft = Offset(topLeft.x + borderW / 2f, topLeft.y + borderW / 2f),
                                    size = Size(sqSize - borderW, sqSize - borderW),
                                    style = Stroke(width = borderW)
                                )
                            } else {
                                drawRect(color = palette.selectedSquare, topLeft = topLeft, size = Size(sqSize, sqSize))
                            }
                        }

                        if (highlightSquare == sq && highlightSquareColor != null) {
                            drawRect(color = highlightSquareColor, topLeft = topLeft, size = Size(sqSize, sqSize))
                        }

                        // Resaltado radial de jaque estilo Lichess chessground (oculto en modo a ciegas)
                        if (!hidePieces && sq == checkedKingSquare) {
                            val center = Offset(topLeft.x + sqSize / 2f, topLeft.y + sqSize / 2f)
                            drawRect(
                                brush = Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0.0f to palette.checkCenter.copy(alpha = 0.92f * checkGlowAlpha),
                                        0.55f to palette.checkCenter.copy(alpha = 0.58f * checkGlowAlpha),
                                        1.0f to palette.checkEdge
                                    ),
                                    center = center,
                                    radius = sqSize * 0.62f
                                ),
                                topLeft = topLeft,
                                size = Size(sqSize, sqSize)
                            )
                        }

                        // Indicadores de destino legal estilo chessground:
                        // ocultos siempre en modo a ciegas (hidePieces == true) para no delatar piezas
                        if (showLegalHints && !hidePieces && !compactPreview && sq in legalTargets) {
                            val hasPiece = board.pieceAt(sq) != null
                            if (hasPiece) {
                                val tri = sqSize * 0.24f
                                val tl = Path().apply {
                                    moveTo(topLeft.x, topLeft.y)
                                    lineTo(topLeft.x + tri, topLeft.y)
                                    lineTo(topLeft.x, topLeft.y + tri)
                                    close()
                                }
                                val tr = Path().apply {
                                    moveTo(topLeft.x + sqSize, topLeft.y)
                                    lineTo(topLeft.x + sqSize - tri, topLeft.y)
                                    lineTo(topLeft.x + sqSize, topLeft.y + tri)
                                    close()
                                }
                                val bl = Path().apply {
                                    moveTo(topLeft.x, topLeft.y + sqSize)
                                    lineTo(topLeft.x + tri, topLeft.y + sqSize)
                                    lineTo(topLeft.x, topLeft.y + sqSize - tri)
                                    close()
                                }
                                val br = Path().apply {
                                    moveTo(topLeft.x + sqSize, topLeft.y + sqSize)
                                    lineTo(topLeft.x + sqSize - tri, topLeft.y + sqSize)
                                    lineTo(topLeft.x + sqSize, topLeft.y + sqSize - tri)
                                    close()
                                }
                                drawPath(tl, palette.validMoveDot)
                                drawPath(tr, palette.validMoveDot)
                                drawPath(bl, palette.validMoveDot)
                                drawPath(br, palette.validMoveDot)
                            } else {
                                drawCircle(
                                    color = palette.validMoveDot,
                                    radius = sqSize * 0.145f,
                                    center = Offset(topLeft.x + sqSize / 2f, topLeft.y + sqSize / 2f)
                                )
                            }
                        }

                        // Resaltado discreto de pista (origen / destino)
                        if (sq == hintFromSquare || sq == hintToSquare) {
                            drawRect(
                                color = palette.hintHighlight,
                                topLeft = Offset(topLeft.x + sqSize * 0.04f, topLeft.y + sqSize * 0.04f),
                                size = Size(sqSize * 0.92f, sqSize * 0.92f),
                                style = Stroke(width = sqSize * 0.075f)
                            )
                        }
                    }
                }

                // Flecha limpia de pista cuando existen origen y destino
                if (hintFromSquare != null && hintToSquare != null && !compactPreview) {
                    val (fc, fr) = squareToGrid(hintFromSquare, flipped)
                    val (tc, tr) = squareToGrid(hintToSquare, flipped)
                    val start = Offset((fc + 0.5f) * sqSize, (fr + 0.5f) * sqSize)
                    val end = Offset((tc + 0.5f) * sqSize, (tr + 0.5f) * sqSize)
                    drawLine(
                        color = palette.hintHighlight.copy(alpha = 0.78f),
                        start = start,
                        end = end,
                        strokeWidth = sqSize * 0.14f,
                        cap = StrokeCap.Round
                    )
                }

                // Halo circular estilo chessground sobre la casilla destino durante arrastre
                val hover = dragHoverSquare
                if (hover != null && draggingFrom != null) {
                    val (hc, hr) = squareToGrid(hover, flipped)
                    val center = Offset((hc + 0.5f) * sqSize, (hr + 0.5f) * sqSize)
                    drawCircle(
                        color = Color(0x36000000),
                        radius = sqSize * 0.95f,
                        center = center
                    )
                }
            }

            // 2. Coordenadas interiores solo cuando se elige `INSIDE` (en el resto van en el borde exterior)
            if (showCoordinates && !compactPreview && (coordinateStyle == com.chessvoice.core.data.BoardCoordinateStyle.INSIDE || !showFrame)) {
                BoardCoordinateLayer(
                    palette = palette,
                    flipped = flipped,
                    squarePx = squarePx,
                    squareSizeDp = squareSizeDp,
                    style = coordinateStyle
                )
            }

            // 3. Piezas (AUT-69: rebote, salto de caballo, enroque simultáneo, fade-out de captura y micro-shake de jaque)
            val piecePadding = if (compactPreview) 0.5.dp else 2.dp
            val activeSlideMove = animatedMove
            val castlingRookAnim = if (activeSlideMove != null && animFlags.enableCastlingPair) {
                BoardAnimationPolicy.computeCastlingRookMove(activeSlideMove)
            } else {
                null
            }
            val t = slideProgress.value
            val clampedT = t.coerceIn(0f, 1f)
            val checkShakePx = if (animFlags.enableCheckShake && checkShakeProgress.value < 1f) {
                with(density) { BoardAnimationPolicy.computeCheckShakeOffsetDp(checkShakeProgress.value).dp.toPx() }
            } else {
                0f
            }
            val tacticShakePx = if (shouldAllowErrorShake && tacticShakeProgress.value < 1f) {
                with(density) { BoardAnimationPolicy.computeErrorShakeOffsetDp(tacticShakeProgress.value).dp.toPx() }
            } else {
                0f
            }

            // Pieza capturada encogiéndose y desvaneciéndose antes de desaparecer
            val fadeCap = capturedPieceFade
            val fadeSq = captureSquare
            if (fadeCap != null && fadeSq != null && captureProgress.value < 1f && hidePiecesAlpha > 0.01f) {
                val (cc, cr) = squareToGrid(fadeSq, flipped)
                val cp = captureProgress.value
                Image(
                    painter = painterResource(id = fadeCap.toDrawableRes(pieceSet)),
                    contentDescription = null,
                    modifier = Modifier
                        .offset { IntOffset((cc * squarePx).roundToInt(), (cr * squarePx).roundToInt()) }
                        .size(squareSizeDp)
                        .padding(piecePadding)
                        .graphicsLayer {
                            val s = (1f - cp * 0.55f).coerceAtLeast(0.1f)
                            scaleX = s
                            scaleY = s
                            alpha = (1f - cp).coerceIn(0f, 1f) * hidePiecesAlpha
                        }
                )
            }

            for (idx in 0..63) {
                if (hidePiecesAlpha <= 0.01f) break
                val sq = Square(idx)
                val piece = board.pieceAt(sq) ?: continue
                if (sq == draggingFrom) continue

                val (destCol, destRow) = squareToGrid(sq, flipped)
                val isMovingPrimary = activeSlideMove != null && sq == activeSlideMove.to && clampedT < 1f
                val isMovingRook = castlingRookAnim != null && sq == castlingRookAnim.second && clampedT < 1f
                val isKnightHop = isMovingPrimary && animFlags.enableKnightHop && piece.type == PieceType.KNIGHT
                val hopOffsetPx = if (isKnightHop) {
                    -BoardAnimationPolicy.computeKnightArcOffsetRatio(clampedT) * squarePx * 0.42f
                } else {
                    0f
                }
                val hopScale = if (isKnightHop) BoardAnimationPolicy.computeKnightScale(clampedT) else 1f
                val kingShake = if (sq == checkedKingSquare) checkShakePx else 0f

                val (drawX, drawY) = when {
                    isMovingPrimary -> {
                        val (fromCol, fromRow) = squareToGrid(activeSlideMove.from, flipped)
                        ((fromCol + (destCol - fromCol) * t) * squarePx) to ((fromRow + (destRow - fromRow) * t) * squarePx + hopOffsetPx)
                    }
                    isMovingRook -> {
                        val (fromCol, fromRow) = squareToGrid(castlingRookAnim.first, flipped)
                        ((fromCol + (destCol - fromCol) * t) * squarePx) to ((fromRow + (destRow - fromRow) * t) * squarePx)
                    }
                    else -> (destCol * squarePx) to (destRow * squarePx)
                }

                Image(
                    painter = painterResource(id = piece.toDrawableRes(pieceSet)),
                    contentDescription = if (compactPreview) null else "${piece.type.name} ${sq.algebraic}",
                    modifier = Modifier
                        .offset { IntOffset((drawX + kingShake + tacticShakePx).roundToInt(), drawY.roundToInt()) }
                        .size(squareSizeDp)
                        .padding(piecePadding)
                        .graphicsLayer {
                            val topColor = if (flipped) ChessColor.WHITE else ChessColor.BLACK
                            rotationZ = if (rotateTopPieces180 && piece.color == topColor) 180f else 0f
                            scaleX = hopScale
                            scaleY = hopScale
                        }
                        .alpha(hidePiecesAlpha)
                )
            }

            // 3b. Capa ligera Canvas para partículas de captura, destello de coronación, acierto táctico y confeti de mate
            if (!hidePieces && !compactPreview) {
                val capCenter = captureSquare?.let { sq ->
                    val (c, r) = squareToGrid(sq, flipped)
                    Offset((c + 0.5f) * squarePx, (r + 0.5f) * squarePx)
                }
                val promoCenter = promotionSquare?.let { sq ->
                    val (c, r) = squareToGrid(sq, flipped)
                    Offset((c + 0.5f) * squarePx, (r + 0.5f) * squarePx)
                }
                val pulseCenter = stormPulseSquare?.let { sq ->
                    val (c, r) = squareToGrid(sq, flipped)
                    Offset((c + 0.5f) * squarePx, (r + 0.5f) * squarePx)
                }
                BoardEffectsOverlayCanvas(
                    captureCenterPx = capCenter,
                    captureProgress = captureProgress.value,
                    promotionCenterPx = promoCenter,
                    promotionProgress = promotionProgress.value,
                    successBurstProgress = tacticBurstProgress.value,
                    confettiProgress = confettiProgress.value,
                    squarePx = squarePx,
                    movePulseCenterPx = pulseCenter,
                    movePulseProgress = stormPulseProgress.value
                )
            }

            // 4. Pieza flotante elevada durante arrastre (1.55x y desplazada arriba del dedo como chessground)
            val dPiece = draggingPiece
            val dPos = dragFingerPos
            if (dPiece != null && dPos != null) {
                val dragSizeDp = squareSizeDp * 1.55f
                val dragSizePx = squarePx * 1.55f
                val liftY = squarePx * 0.55f
                Image(
                    painter = painterResource(id = dPiece.toDrawableRes(pieceSet)),
                    contentDescription = null,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (dPos.x - dragSizePx / 2f).roundToInt(),
                                (dPos.y - dragSizePx / 2f - liftY).roundToInt()
                            )
                        }
                        .size(dragSizeDp)
                        .graphicsLayer {
                            val topColor = if (flipped) ChessColor.WHITE else ChessColor.BLACK
                            rotationZ = if (rotateTopPieces180 && dPiece.color == topColor) 180f else 0f
                        }
                )
            }

            // 5. Badge vectorial propio estilo Chess.com sobre la casilla destino (AUT-89)
            if (classificationBadgeSquare != null && !classificationBadgeSymbol.isNullOrBlank() && classificationBadgeColor != null) {
                val (bc, br) = squareToGrid(classificationBadgeSquare, flipped)
                val badgeSizeDp = (squareSizeDp * 0.48f).coerceIn(18.dp, 26.dp)
                val badgeSizePx = with(density) { badgeSizeDp.toPx() }
                MoveReviewBadgeBySymbol(
                    symbol = classificationBadgeSymbol,
                    color = classificationBadgeColor,
                    size = badgeSizeDp,
                    animatePop = true,
                    reducedMotion = animStyle == com.chessvoice.core.data.BoardAnimationStyle.OFF,
                    modifier = Modifier.offset {
                        IntOffset(
                            ((bc + 1) * squarePx - badgeSizePx * 0.85f).roundToInt(),
                            (br * squarePx - badgeSizePx * 0.15f).coerceAtLeast(0f).roundToInt()
                        )
                    }
                )
            }

            // 6. Selector inline de coronación estilo Lichess chessground (Dama, Caballo, Torre, Alfil)
            if (pendingPromotionMoves.isNotEmpty() && onPromotionSelected != null && onDismissPromotion != null) {
                val promoTarget = pendingPromotionMoves.first().to
                val promoColor = board.sideToMove
                val (promoCol, promoRow) = squareToGrid(promoTarget, flipped)
                val isAtTop = promoRow == 0
                val rolesTopDown = listOf(PieceType.QUEEN, PieceType.KNIGHT, PieceType.ROOK, PieceType.BISHOP)
                val orderedRoles = if (isAtTop) rolesTopDown else rolesTopDown.reversed()
                val startRow = if (isAtTop) 0 else 4

                // Scrim semitransparente para cancelar tocando fuera
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x99000000))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismissPromotion
                        )
                )

                // Columna de 4 piezas exactamente sobre la columna de coronación
                Column(
                    modifier = Modifier
                        .offset { IntOffset((promoCol * squarePx).roundToInt(), (startRow * squarePx).roundToInt()) }
                        .shadow(8.dp, RoundedCornerShape(6.dp))
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFF2F4F7))
                ) {
                    for (role in orderedRoles) {
                        Box(
                            modifier = Modifier
                                .size(squareSizeDp)
                                .clickable { onPromotionSelected(role) }
                                .padding(3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = Piece.of(promoColor, role).toDrawableRes(pieceSet)),
                                contentDescription = role.name,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
    }

    if (showFrame) {
        BoardOuterFrameContainer(
            palette = palette,
            flipped = flipped,
            showCoordinates = showCoordinates,
            coordinateStyle = coordinateStyle,
            borderStyle = borderStyle,
            modifier = modifier,
            content = boardGrid
        )
    } else {
        Box(modifier = modifier) {
            boardGrid()
        }
    }
}

@Composable
fun PromotionPickerDialog(
    color: ChessColor,
    pieceSet: PieceSetId = PieceSetId.CBURNETT,
    onSelect: (PieceType) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        PieceType.QUEEN to "Dama",
        PieceType.KNIGHT to "Caballo",
        PieceType.ROOK to "Torre",
        PieceType.BISHOP to "Alfil"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Elegir coronación") },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for ((type, label) in options) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ChessVoiceColors.SurfaceElevated,
                        modifier = Modifier
                            .clickable { onSelect(type) }
                            .padding(2.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = Piece.of(color, type).toDrawableRes(pieceSet)),
                                contentDescription = label,
                                modifier = Modifier.size(46.dp)
                            )
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
