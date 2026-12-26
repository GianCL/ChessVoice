package com.chessvoice.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.core.engine.GameReviewSummary
import com.chessvoice.core.engine.MoveClassification
import com.chessvoice.core.engine.MoveReviewEntry
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Helpers puros para comentarios breves en español y salto al siguiente error crítico (`AUT-89`).
 */
object MoveReviewCommentFormatter {

    val CRITICAL_CLASSES: Set<MoveClassification> = setOf(
        MoveClassification.INACCURACY,
        MoveClassification.MISTAKE,
        MoveClassification.BLUNDER,
        MoveClassification.MISS
    )

    fun formatShortCommentEs(entry: MoveReviewEntry): String {
        val evalStr = entry.evalAfterCpWhite?.let { cp ->
            String.format(Locale.US, "%+.2f", cp / 100.0)
        } ?: ""
        val bestHint = entry.bestMoveSan?.takeIf { it.isNotBlank() }?.let { " Mejor era $it." }.orEmpty()
        return when (entry.classification) {
            MoveClassification.BRILLIANT -> "¡Brillante! Sacrificas material para ganar ventaja."
            MoveClassification.GREAT -> "¡Gran jugada! Encontraste la única respuesta fuerte."
            MoveClassification.BEST -> "La mejor jugada de la posición."
            MoveClassification.EXCELLENT -> "Excelente jugada, mantienes la precisión."
            MoveClassification.GOOD -> "Buena jugada, sólida y clara."
            MoveClassification.BOOK -> "Jugada teórica de libro."
            MoveClassification.INACCURACY -> "Imprecisión${if (evalStr.isNotEmpty()) " ($evalStr)" else ""}.$bestHint"
            MoveClassification.MISTAKE -> "Error${if (evalStr.isNotEmpty()) " ($evalStr)" else ""}.$bestHint"
            MoveClassification.BLUNDER -> "Error grave${if (evalStr.isNotEmpty()) ": evaluación $evalStr" else ""}.$bestHint"
            MoveClassification.MISS -> "Oportunidad perdida.$bestHint"
        }
    }

    fun findNextCriticalPly(summary: GameReviewSummary, currentPly: Int): Int? {
        val criticalPlies = summary.entries
            .filter { it.classification in CRITICAL_CLASSES }
            .map { it.ply }
        if (criticalPlies.isEmpty()) return null
        return criticalPlies.firstOrNull { it > currentPly } ?: criticalPlies.first()
    }
}

/**
 * Badge 100 % vectorial propio en Compose `Canvas` (`AUT-89`, estilo limpio con aro blanco fino,
 * sombra sutil y micro-animación *pop* elástica ~`180 ms` respetando `reducedMotion`).
 */
@Composable
fun MoveReviewBadge(
    classification: MoveClassification,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    animatePop: Boolean = false,
    reducedMotion: Boolean = false
) {
    MoveReviewBadgeBySymbol(
        symbol = classification.symbol,
        color = Color(classification.argbHex),
        size = size,
        animatePop = animatePop,
        reducedMotion = reducedMotion,
        modifier = modifier
    )
}

@Composable
fun MoveReviewBadgeBySymbol(
    symbol: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    animatePop: Boolean = false,
    reducedMotion: Boolean = false
) {
    val scale = remember(symbol, color) { Animatable(if (animatePop && !reducedMotion) 0.55f else 1f) }
    LaunchedEffect(symbol, color, animatePop, reducedMotion) {
        if (animatePop && !reducedMotion) {
            scale.snapTo(0.55f)
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        } else {
            scale.snapTo(1f)
        }
    }

    val isTextLight = color != Color(0xFFF7C631)
    val ink = if (isTextLight) Color.White else Color(0xFF1F1600)

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .shadow(elevation = 3.dp, shape = androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            // Disco de color + aro blanco fino propio
            drawCircle(color = color, radius = r, center = center)
            drawCircle(
                color = Color.White,
                radius = (r - 0.8f.dp.toPx()).coerceAtLeast(1f),
                center = center,
                style = Stroke(width = 1.4f.dp.toPx())
            )

            // Iconos vectoriales puros para categorías no textuales
            val strokeW = (this.size.minDimension * 0.13f).coerceAtLeast(1.4f)
            when (symbol) {
                "★" -> {
                    val path = Path()
                    val outer = r * 0.56f
                    val inner = r * 0.25f
                    for (i in 0 until 10) {
                        val angle = Math.toRadians((-90.0 + i * 36.0))
                        val rad = if (i % 2 == 0) outer else inner
                        val x = center.x + (rad * cos(angle)).toFloat()
                        val y = center.y + (rad * sin(angle)).toFloat()
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    drawPath(path = path, color = ink)
                }
                "✓" -> {
                    val path = Path().apply {
                        moveTo(center.x - r * 0.36f, center.y + r * 0.02f)
                        lineTo(center.x - r * 0.08f, center.y + r * 0.32f)
                        lineTo(center.x + r * 0.40f, center.y - r * 0.26f)
                    }
                    drawPath(
                        path = path,
                        color = ink,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                "○" -> {
                    drawCircle(
                        color = ink,
                        radius = r * 0.34f,
                        center = center,
                        style = Stroke(width = strokeW)
                    )
                }
                "×" -> {
                    val d = r * 0.30f
                    drawLine(ink, Offset(center.x - d, center.y - d), Offset(center.x + d, center.y + d), strokeWidth = strokeW, cap = StrokeCap.Round)
                    drawLine(ink, Offset(center.x + d, center.y - d), Offset(center.x - d, center.y + d), strokeWidth = strokeW, cap = StrokeCap.Round)
                }
                "📖" -> {
                    // Icono vectorial minimalista de libro abierto
                    val w = r * 0.42f
                    val h = r * 0.30f
                    val path = Path().apply {
                        moveTo(center.x, center.y - h * 0.65f)
                        lineTo(center.x - w, center.y - h * 0.85f)
                        lineTo(center.x - w, center.y + h * 0.65f)
                        lineTo(center.x, center.y + h * 0.90f)
                        lineTo(center.x + w, center.y + h * 0.65f)
                        lineTo(center.x + w, center.y - h * 0.85f)
                        close()
                    }
                    drawPath(
                        path = path,
                        color = ink,
                        style = Stroke(width = (strokeW * 0.8f).coerceAtLeast(1.1f), join = StrokeJoin.Round)
                    )
                    drawLine(
                        color = ink,
                        start = Offset(center.x, center.y - h * 0.65f),
                        end = Offset(center.x, center.y + h * 0.90f),
                        strokeWidth = (strokeW * 0.8f).coerceAtLeast(1.1f)
                    )
                    // Línea sutil interior en cada página
                    drawRect(
                        color = ink.copy(alpha = 0.25f),
                        topLeft = Offset(center.x - w * 0.72f, center.y - h * 0.3f),
                        size = Size(w * 0.45f, h * 0.16f)
                    )
                    drawRect(
                        color = ink.copy(alpha = 0.25f),
                        topLeft = Offset(center.x + w * 0.28f, center.y - h * 0.3f),
                        size = Size(w * 0.45f, h * 0.16f)
                    )
                }
            }
        }

        if (symbol !in setOf("★", "✓", "○", "×", "📖")) {
            Text(
                text = symbol,
                color = ink,
                fontSize = when {
                    size <= 16.dp -> if (symbol.length >= 2) 7.sp else 9.sp
                    size <= 22.dp -> if (symbol.length >= 2) 8.5.sp else 11.sp
                    else -> if (symbol.length >= 2) 10.sp else 12.5.sp
                },
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}
