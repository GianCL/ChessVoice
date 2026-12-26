package com.chessvoice.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Piece
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.BoardAnimationStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val LocalBoardAnimationStyle = staticCompositionLocalOf { BoardAnimationStyle.PLAYFUL }

/**
 * Bus ligero global (`AUT-82`) para propagar eventos de temblor (*shake*) por error o
 * jugada ilegal hacia el tablero activo sin engordar `TwoPlayerMatchScreen.kt`.
 */
object BoardFeedbackBus {
    private val _errorShakeSeq = MutableStateFlow(0)
    val errorShakeSeq: StateFlow<Int> = _errorShakeSeq.asStateFlow()

    fun emitErrorShake() {
        _errorShakeSeq.value = _errorShakeSeq.value + 1
    }
}

data class CaptureFadeEffect(
    val square: Square,
    val piece: Piece
)

data class BoardAnimationFlags(
    val enableSlide: Boolean,
    val enableBouncySpring: Boolean,
    val enableKnightHop: Boolean,
    val enableCaptureParticles: Boolean,
    val enableCastlingPair: Boolean,
    val enablePromotionFlash: Boolean,
    val enableCheckShake: Boolean,
    val enableMateConfetti: Boolean,
    val enableTacticFeedback: Boolean
)

/**
 * Política pura de animaciones infantiles/tácticas del tablero (`AUT-69-BOARD-ANIMATIONS-KIDS`).
 * Garantía estricta de A ciegas: cuando `hidePieces == true`, TODOS los efectos quedan desactivados
 * para jamás delatar la posición ni el tipo de pieza.
 */
object BoardAnimationPolicy {

    const val SUBTLE_SLIDE_MS: Int = 160
    const val CAPTURE_BURST_MS: Int = 340
    const val PROMOTION_FLASH_MS: Int = 460
    const val CHECK_SHAKE_MS: Int = 260
    const val TACTIC_SHAKE_MS: Int = 240
    const val TACTIC_BURST_MS: Int = 420
    const val STORM_MOVE_PULSE_MS: Int = 260
    const val CONFETTI_DURATION_MS: Int = 1800

    /**
     * Política pura de temblor (*shake*) en error/jugada ilegal/tiempo agotado (`AUT-82`):
     * se desactiva estrictamente en A ciegas (`hidePieces == true`), modo `OFF` o movimiento reducido.
     */
    fun shouldTriggerErrorShake(
        style: BoardAnimationStyle,
        hidePieces: Boolean,
        reducedMotion: Boolean = false
    ): Boolean = !hidePieces && !reducedMotion && style != BoardAnimationStyle.OFF

    /**
     * Pulso radial unificado estilo Puzzle Storm (`AUT-78`) en cada jugada:
     * jamás se dispara cuando `hidePieces == true` (modo A ciegas) ni con `OFF`.
     */
    fun shouldTriggerStormMovePulse(style: BoardAnimationStyle, hidePieces: Boolean): Boolean =
        !hidePieces && style == BoardAnimationStyle.PLAYFUL

    fun resolveFlags(style: BoardAnimationStyle, hidePieces: Boolean): BoardAnimationFlags {
        if (hidePieces || style == BoardAnimationStyle.OFF) {
            return BoardAnimationFlags(
                enableSlide = false,
                enableBouncySpring = false,
                enableKnightHop = false,
                enableCaptureParticles = false,
                enableCastlingPair = false,
                enablePromotionFlash = false,
                enableCheckShake = false,
                enableMateConfetti = false,
                enableTacticFeedback = false
            )
        }
        return if (style == BoardAnimationStyle.SUBTLE) {
            BoardAnimationFlags(
                enableSlide = true,
                enableBouncySpring = false,
                enableKnightHop = false,
                enableCaptureParticles = false,
                enableCastlingPair = true,
                enablePromotionFlash = true,
                enableCheckShake = false,
                enableMateConfetti = false,
                enableTacticFeedback = false
            )
        } else {
            BoardAnimationFlags(
                enableSlide = true,
                enableBouncySpring = true,
                enableKnightHop = true,
                enableCaptureParticles = true,
                enableCastlingPair = true,
                enablePromotionFlash = true,
                enableCheckShake = true,
                enableMateConfetti = true,
                enableTacticFeedback = true
            )
        }
    }

    /** Arco parabólico normalizado [0..1] para el salto de caballo (pico en progress=0.5). */
    fun computeKnightArcOffsetRatio(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return 4f * p * (1f - p)
    }

    /** Escala suave 1.0 -> 1.15 -> 1.0 durante el salto del caballo. */
    fun computeKnightScale(progress: Float): Float =
        1f + 0.15f * computeKnightArcOffsetRatio(progress)

    /** Devuelve `(rookFrom, rookTo)` cuando el movimiento del rey es enroque corto o largo. */
    fun computeCastlingRookMove(kingMove: Move): Pair<Square, Square>? {
        val rank = kingMove.from.rank
        return when {
            kingMove.isCastleKingSide -> Square.of(7, rank) to Square.of(5, rank)
            kingMove.isCastleQueenSide -> Square.of(0, rank) to Square.of(3, rank)
            else -> null
        }
    }

    /** Micro-sacudida amortiguada (±3 dp) para el rey en jaque. */
    fun computeCheckShakeOffsetDp(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return sin(p * PI * 4.0).toFloat() * (1f - p) * 3f
    }

    /** Micro-sacudida horizontal rápida (150 ms) para error en Tácticas / Puzzle Storm. */
    fun computeErrorShakeOffsetDp(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        return sin(p * PI * 5.0).toFloat() * (1f - p) * 6f
    }

    /**
     * Resuelve de forma estricta la pieza y casilla capturadas (`AUT-71`):
     * - Valida que `prevBoard` transicione realmente a `currentBoard` mediante `move`
     *   (evita fantasmas/peones obsoletos al cambiar de ejercicio, resetear o saltar en replay).
     * - Para `en passant`, toma el peón rival de `(move.to.file, move.from.rank)`.
     * - Nunca usa un peón hardcodeado: devuelve `null` si no hay pieza rival exacta verificable.
     */
    fun resolveCaptureEffect(
        prevBoard: ChessBoard?,
        currentBoard: ChessBoard,
        move: Move?
    ): CaptureFadeEffect? {
        if (prevBoard == null || move == null) return null
        val moverBefore = prevBoard.pieceAt(move.from) ?: return null
        val moverAfter = currentBoard.pieceAt(move.to) ?: return null
        if (moverBefore.color != moverAfter.color) return null
        if (prevBoard.sideToMove != moverBefore.color || currentBoard.sideToMove == moverBefore.color) return null
        val expectedType = move.promotion ?: moverBefore.type
        if (moverAfter.type != expectedType) return null
        if (currentBoard.pieceAt(move.from) != null) return null

        return if (move.isEnPassant) {
            val epSq = Square.of(move.to.file, move.from.rank)
            val epVictim = prevBoard.pieceAt(epSq) ?: return null
            if (epVictim.color == moverBefore.color || epVictim.type != PieceType.PAWN) return null
            if (currentBoard.pieceAt(epSq) != null) return null
            CaptureFadeEffect(square = epSq, piece = epVictim)
        } else {
            val victim = prevBoard.pieceAt(move.to) ?: return null
            if (victim.color == moverBefore.color) return null
            CaptureFadeEffect(square = move.to, piece = victim)
        }
    }
}

private data class SparkSpec(
    val angleRad: Float,
    val distanceFactor: Float,
    val sizeFactor: Float,
    val color: Color
)

private val CAPTURE_SPARKS: List<SparkSpec> = listOf(
    SparkSpec(0.10f, 0.72f, 0.15f, Color(0xFFFFD54F)),
    SparkSpec(0.88f, 0.64f, 0.13f, Color(0xFFFFB74D)),
    SparkSpec(1.65f, 0.76f, 0.16f, Color(0xFFFFFFFF)),
    SparkSpec(2.42f, 0.62f, 0.13f, Color(0xFFFF8A65)),
    SparkSpec(3.20f, 0.74f, 0.15f, Color(0xFFFFD54F)),
    SparkSpec(4.02f, 0.66f, 0.14f, Color(0xFFFFFFFF)),
    SparkSpec(4.80f, 0.78f, 0.16f, Color(0xFFFFCA28)),
    SparkSpec(5.55f, 0.68f, 0.13f, Color(0xFFFFA726))
)

private val SUCCESS_SPARKS: List<SparkSpec> = listOf(
    SparkSpec(0.0f, 0.90f, 0.18f, Color(0xFF69F0AE)),
    SparkSpec(0.78f, 0.78f, 0.16f, Color(0xFFFFD54F)),
    SparkSpec(1.57f, 0.92f, 0.18f, Color(0xFF80E27E)),
    SparkSpec(2.35f, 0.80f, 0.16f, Color(0xFFFFEE58)),
    SparkSpec(3.14f, 0.88f, 0.17f, Color(0xFF69F0AE)),
    SparkSpec(3.92f, 0.76f, 0.15f, Color(0xFFFFD54F)),
    SparkSpec(4.71f, 0.94f, 0.18f, Color(0xFF00E676)),
    SparkSpec(5.49f, 0.82f, 0.16f, Color(0xFFFFF59D))
)

private data class ConfettiSpec(
    val xFrac: Float,
    val speed: Float,
    val drift: Float,
    val phase: Float,
    val wRatio: Float,
    val hRatio: Float,
    val color: Color
)

private val CONFETTI_PIECES: List<ConfettiSpec> = List(28) { i ->
    val colors = listOf(
        Color(0xFFFFD54F),
        Color(0xFF69F0AE),
        Color(0xFF64B5F6),
        Color(0xFFFF8A65),
        Color(0xFFCE93D8),
        Color(0xFFFFFFFF)
    )
    ConfettiSpec(
        xFrac = ((i * 37) % 94 + 3) / 100f,
        speed = 0.78f + (i % 5) * 0.13f,
        drift = ((i % 7) - 3) * 0.04f,
        phase = (i % 6) * 0.07f,
        wRatio = 0.022f + (i % 3) * 0.005f,
        hRatio = 0.012f + (i % 2) * 0.005f,
        color = colors[i % colors.size]
    )
}

/**
 * Capa superpuesta ligera en `Canvas` (0 KB de recursos externos) para chispas de captura,
 * destello de coronación, explosión de acierto táctico y confeti de jaque mate.
 */
@Composable
fun BoardEffectsOverlayCanvas(
    captureCenterPx: Offset?,
    captureProgress: Float,
    promotionCenterPx: Offset?,
    promotionProgress: Float,
    successBurstProgress: Float,
    confettiProgress: Float,
    squarePx: Float,
    modifier: Modifier = Modifier,
    movePulseCenterPx: Offset? = null,
    movePulseProgress: Float = 1f
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        // Pulso radial unificado estilo Puzzle Storm en la casilla de llegada (AUT-78)
        if (movePulseCenterPx != null && movePulseProgress in 0.001f..0.999f) {
            val alpha = (1f - movePulseProgress).coerceIn(0f, 1f)
            val radius = squarePx * (0.34f + movePulseProgress * 0.42f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF69F0AE).copy(alpha = 0.42f * alpha),
                        Color(0xFFFFD54F).copy(alpha = 0.24f * alpha),
                        Color.Transparent
                    ),
                    center = movePulseCenterPx,
                    radius = radius
                ),
                radius = radius,
                center = movePulseCenterPx
            )
        }

        // Destello radial dorado en coronación
        if (promotionCenterPx != null && promotionProgress in 0.001f..0.999f) {
            val alpha = (1f - promotionProgress).coerceIn(0f, 1f)
            val radius = squarePx * (0.45f + promotionProgress * 0.75f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFE082).copy(alpha = 0.85f * alpha),
                        Color(0xFFFFB300).copy(alpha = 0.45f * alpha),
                        Color.Transparent
                    ),
                    center = promotionCenterPx,
                    radius = radius
                ),
                radius = radius,
                center = promotionCenterPx
            )
        }

        // Partículas / estrellas vectoriales de captura
        if (captureCenterPx != null && captureProgress in 0.001f..0.999f) {
            drawSparkBurst(captureCenterPx, captureProgress, squarePx, CAPTURE_SPARKS)
        }

        // Explosión verde/dorada de acierto en Tácticas y Puzzle Storm
        if (successBurstProgress in 0.001f..0.999f) {
            drawSparkBurst(
                center = Offset(size.width / 2f, size.height / 2f),
                progress = successBurstProgress,
                baseSizePx = squarePx * 2.1f,
                sparks = SUCCESS_SPARKS
            )
        }

        // Lluvia ligera de confeti en jaque mate
        if (confettiProgress in 0.001f..0.999f) {
            val globalFade = if (confettiProgress > 0.75f) {
                ((1f - confettiProgress) / 0.25f).coerceIn(0f, 1f)
            } else {
                1f
            }
            for (c in CONFETTI_PIECES) {
                val localP = ((confettiProgress - c.phase) / (1f - c.phase).coerceAtLeast(0.2f))
                if (localP <= 0f || localP >= 1.1f) continue
                val cx = (c.xFrac + sin(localP * 6.0 + c.phase * 10.0).toFloat() * c.drift) * size.width
                val cy = (localP * c.speed * 1.15f - 0.08f) * size.height
                val w = size.width * c.wRatio
                val h = size.width * c.hRatio
                rotate(degrees = localP * 320f + c.phase * 180f, pivot = Offset(cx, cy)) {
                    drawRect(
                        color = c.color.copy(alpha = 0.92f * globalFade),
                        topLeft = Offset(cx - w / 2f, cy - h / 2f),
                        size = Size(w, h)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawSparkBurst(
    center: Offset,
    progress: Float,
    baseSizePx: Float,
    sparks: List<SparkSpec>
) {
    val alpha = (1f - progress).coerceIn(0f, 1f)
    val eased = 1f - (1f - progress) * (1f - progress)
    for (s in sparks) {
        val dist = baseSizePx * s.distanceFactor * eased
        val px = center.x + cos(s.angleRad) * dist
        val py = center.y + sin(s.angleRad) * dist
        val r = (baseSizePx * s.sizeFactor * (1f - progress * 0.45f)).coerceAtLeast(2f)
        val star = Path().apply {
            moveTo(px, py - r)
            lineTo(px + r * 0.34f, py - r * 0.34f)
            lineTo(px + r, py)
            lineTo(px + r * 0.34f, py + r * 0.34f)
            lineTo(px, py + r)
            lineTo(px - r * 0.34f, py + r * 0.34f)
            lineTo(px - r, py)
            lineTo(px - r * 0.34f, py - r * 0.34f)
            close()
        }
        drawPath(star, color = s.color.copy(alpha = alpha))
    }
}

/**
 * Selector compacto en **Ajustes → Tema, piezas y tablero** para `BoardAnimationStyle`.
 */
@Composable
fun BoardAnimationStylePickerSection(
    selectedStyle: BoardAnimationStyle,
    onSelectStyle: (BoardAnimationStyle) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Animaciones del tablero",
            style = MaterialTheme.typography.titleSmall,
            color = ChessVoiceColors.TextPrimary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BoardAnimationStyle.entries.forEach { style ->
                val selected = style == selectedStyle
                Surface(
                    color = if (selected) ChessVoiceColors.AccentBlueSoft else ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectStyle(style) }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = style.displayNameEs,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) ChessVoiceColors.AccentBlue else ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = style.shortHintEs,
                            fontSize = 9.5.sp,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
