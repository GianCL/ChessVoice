package com.chessvoice.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import com.chessvoice.core.data.ClockVisualTheme
import com.chessvoice.core.data.FormattedClockDisplay
import com.chessvoice.core.data.LedThemeColorResolver

/**
 * Paleta de color de los temas visuales LED de torneo (`AUT-100` / `AUT-101`).
 */
data class LedClockPalette(
    val backdrop: Color,
    val panelFill: Color,
    val activeBorder: Color,
    val activeGlow: Color,
    val inactiveBorder: Color,
    val digitActive: Color,
    val digitInactive: Color,
    val ghostSegment: Color,
    val subBarFill: Color,
    val accentText: Color,
    val onAccent: Color,
    val mutedText: Color,
    val lowTimeColor: Color,
    val criticalColor: Color,
    val controlSurface: Color
) {
    companion object {
        fun forTheme(
            theme: ClockVisualTheme,
            appAccentColor: Color = Color(0xFF6EA8E5),
            boardDarkColor: Color = Color(0xFF2B3640),
            isDarkAppTheme: Boolean = true
        ): LedClockPalette = when (theme) {
            ClockVisualTheme.MATCH_APP_THEME -> {
                val d = LedThemeColorResolver.derive(
                    accentArgb = appAccentColor.toArgb(),
                    boardDarkArgb = boardDarkColor.toArgb(),
                    isDarkAppTheme = isDarkAppTheme
                )
                LedClockPalette(
                    backdrop = Color(d.backdropArgb),
                    panelFill = Color(d.panelFillArgb),
                    activeBorder = Color(d.activeBorderArgb),
                    activeGlow = Color(d.activeGlowArgb),
                    inactiveBorder = Color(d.inactiveBorderArgb),
                    digitActive = Color(d.digitActiveArgb),
                    digitInactive = Color(d.digitInactiveArgb),
                    ghostSegment = Color(d.ghostSegmentArgb),
                    subBarFill = Color(d.subBarFillArgb),
                    accentText = Color(d.accentTextArgb),
                    onAccent = Color(d.onAccentArgb),
                    mutedText = Color(d.mutedTextArgb),
                    lowTimeColor = Color(0xFFFFA726),
                    criticalColor = Color(0xFFFF4D4D),
                    controlSurface = Color(d.controlSurfaceArgb)
                )
            }
            ClockVisualTheme.AMBER_PRO -> LedClockPalette(
                backdrop = Color(0xFF191E20),
                panelFill = Color(0xFF111517),
                activeBorder = Color(0xFFF5A623),
                activeGlow = Color(0xFFFFB02E),
                inactiveBorder = Color(0xFF3A4347),
                digitActive = Color(0xFFFFFFFF),
                digitInactive = Color(0xFFD5DCE0),
                ghostSegment = Color(0xFFFFFFFF).copy(alpha = 0.055f),
                subBarFill = Color(0xFF171C1F),
                accentText = Color(0xFFF5A623),
                onAccent = Color(0xFF101314),
                mutedText = Color(0xFFC8D0D4),
                lowTimeColor = Color(0xFFFFA726),
                criticalColor = Color(0xFFFF4D4D),
                controlSurface = Color(0xFF202629)
            )
            ClockVisualTheme.OLED_PURE -> LedClockPalette(
                backdrop = Color(0xFF000000),
                panelFill = Color(0xFF000000),
                activeBorder = Color(0xFFF5A623),
                activeGlow = Color(0xFFFFFFFF),
                inactiveBorder = Color(0xFF2A2A2A),
                digitActive = Color(0xFFFFFFFF),
                digitInactive = Color(0xFFC0C0C0),
                ghostSegment = Color(0xFFFFFFFF).copy(alpha = 0.045f),
                subBarFill = Color(0xFF070707),
                accentText = Color(0xFFF5A623),
                onAccent = Color(0xFF101314),
                mutedText = Color(0xFFB3B3B3),
                lowTimeColor = Color(0xFFFFB300),
                criticalColor = Color(0xFFFF453A),
                controlSurface = Color(0xFF0E0E0E)
            )
            ClockVisualTheme.RETRO_GREEN -> LedClockPalette(
                backdrop = Color(0xFF051009),
                panelFill = Color(0xFF030A05),
                activeBorder = Color(0xFF22C55E),
                activeGlow = Color(0xFF39FF14),
                inactiveBorder = Color(0xFF1D3B28),
                digitActive = Color(0xFF39FF14),
                digitInactive = Color(0xFF22C55E).copy(alpha = 0.72f),
                ghostSegment = Color(0xFF39FF14).copy(alpha = 0.06f),
                subBarFill = Color(0xFF06130B),
                accentText = Color(0xFF39FF14),
                onAccent = Color(0xFF07140B),
                mutedText = Color(0xFF8FD9A8),
                lowTimeColor = Color(0xFFFACC15),
                criticalColor = Color(0xFFFF4D4D),
                controlSurface = Color(0xFF0A1B11)
            )
            ClockVisualTheme.TOURNAMENT_RED -> LedClockPalette(
                backdrop = Color(0xFF140707),
                panelFill = Color(0xFF0C0404),
                activeBorder = Color(0xFFFF4D4D),
                activeGlow = Color(0xFFFF6B6B),
                inactiveBorder = Color(0xFF421F1F),
                digitActive = Color(0xFFFF5252),
                digitInactive = Color(0xFFE06666).copy(alpha = 0.72f),
                ghostSegment = Color(0xFFFF4D4D).copy(alpha = 0.06f),
                subBarFill = Color(0xFF160808),
                accentText = Color(0xFFFF6B6B),
                onAccent = Color(0xFF1A0707),
                mutedText = Color(0xFFD6A8A8),
                lowTimeColor = Color(0xFFFF9800),
                criticalColor = Color(0xFFFF2D55),
                controlSurface = Color(0xFF1E0B0B)
            )
        }
    }
}

/**
 * Display LED 7-segmentos de calidad torneo en Compose `Canvas` (`AUT-100`).
 * - Segmentos hexagonales biselados de alto contraste (sin fuentes externas).
 * - Segmentos fantasma apagados (`88:88` / `8:88:88` / `88.8` sutiles).
 * - Inclinación óptica opcional (`~5.5°`) al estilo reloj digital profesional.
 * - Dos puntos (`:`) con pulso suave en el reloj activo y décimas `.d` bajo `20 s`.
 * - Glow sutil detrás de los segmentos encendidos para mayor nitidez y presencia.
 */
@Composable
fun LedSevenSegmentDisplay(
    display: FormattedClockDisplay,
    digitColor: Color,
    ghostColor: Color,
    modifier: Modifier = Modifier,
    colonAlpha: Float = 1f,
    slantEnabled: Boolean = true,
    showGlow: Boolean = true,
    isUnlimited: Boolean = false
) {
    Canvas(modifier = modifier) {
        if (isUnlimited) {
            drawInfinitySymbol(digitColor, showGlow)
            return@Canvas
        }
        val main = display.mainText
        if (main.isEmpty()) return@Canvas

        // Anchos relativos constantes por carácter para evitar saltos de layout
        val digitAspect = 0.56f
        val gapRatio = 0.21f
        val colonRatio = 0.36f
        val tenthsScale = 0.66f
        val dotRatio = 0.28f

        fun charUnit(ch: Char): Float = when (ch) {
            ':' -> colonRatio
            else -> 1.0f
        }

        val mainUnits = main.sumOf { charUnit(it).toDouble() }.toFloat() +
            gapRatio * (main.length - 1).coerceAtLeast(0)
        val tenthsUnits = if (display.tenthsText != null) {
            gapRatio + dotRatio + gapRatio * 0.55f + tenthsScale
        } else {
            0f
        }
        val totalUnits = mainUnits + tenthsUnits
        val slantExtra = if (slantEnabled) 0.14f else 0f

        val maxHByWidth = size.width / ((totalUnits * digitAspect) + slantExtra)
        val digitH = minOf(size.height * 0.96f, maxHByWidth).coerceAtLeast(18f)
        val digitW = digitH * digitAspect
        val colonW = digitW * colonRatio
        val gap = digitW * gapRatio
        val totalW = totalUnits * digitW
        val startX = (size.width - totalW) * 0.5f
        val startY = (size.height - digitH) * 0.5f
        val segT = (digitW * 0.18f).coerceAtLeast(2.2f)
        val skewX = if (slantEnabled) -0.095f else 0f // ~5.4° inclinación clásica hacia la derecha

        val canvas = drawContext.canvas
        canvas.save()
        if (slantEnabled) {
            // Inclinación centrada horizontalmente sin desplazar el bloque
            canvas.translate(-skewX * (size.height * 0.5f), 0f)
            canvas.skew(skewX, 0f)
        }
        try {
            var x = startX
            main.forEach { ch ->
                if (ch == ':') {
                    val dotSize = segT * 1.12f
                    val cx = x + (colonW - dotSize) * 0.5f
                    val topDotY = startY + digitH * 0.29f - dotSize * 0.5f
                    val botDotY = startY + digitH * 0.71f - dotSize * 0.5f
                    // Fantasma de los dos puntos
                    drawRect(ghostColor, topLeft = Offset(cx, topDotY), size = Size(dotSize, dotSize))
                    drawRect(ghostColor, topLeft = Offset(cx, botDotY), size = Size(dotSize, dotSize))
                    // Dos puntos con pulso
                    val cColor = digitColor.copy(alpha = (digitColor.alpha * colonAlpha).coerceIn(0f, 1f))
                    if (showGlow && colonAlpha > 0.2f) {
                        val gPad = dotSize * 0.35f
                        val glow = cColor.copy(alpha = 0.22f * colonAlpha)
                        drawRect(glow, topLeft = Offset(cx - gPad, topDotY - gPad), size = Size(dotSize + gPad * 2f, dotSize + gPad * 2f))
                        drawRect(glow, topLeft = Offset(cx - gPad, botDotY - gPad), size = Size(dotSize + gPad * 2f, dotSize + gPad * 2f))
                    }
                    drawRect(cColor, topLeft = Offset(cx, topDotY), size = Size(dotSize, dotSize))
                    drawRect(cColor, topLeft = Offset(cx, botDotY), size = Size(dotSize, dotSize))
                    x += colonW + gap
                } else {
                    drawSevenSegmentCell(
                        ch = ch,
                        x = x,
                        y = startY,
                        w = digitW,
                        h = digitH,
                        t = segT,
                        activeColor = digitColor,
                        ghostColor = ghostColor,
                        showGlow = showGlow
                    )
                    x += digitW + gap
                }
            }

            // Décimas de segundo (`.d`) alineadas a la base, más compactas
            val tenths = display.tenthsText
            if (tenths != null && tenths.isNotEmpty()) {
                val tH = digitH * tenthsScale
                val tW = digitW * tenthsScale
                val tSeg = (segT * tenthsScale).coerceAtLeast(1.8f)
                val dotW = digitW * dotRatio
                val dotSize = (tSeg * 1.35f).coerceAtLeast(3f)
                val baseY = startY + digitH - tH

                val dx = x + (dotW - dotSize) * 0.5f
                val dy = startY + digitH - dotSize - tSeg * 0.2f
                drawRect(ghostColor, topLeft = Offset(dx, dy), size = Size(dotSize, dotSize))
                if (showGlow) {
                    val gPad = dotSize * 0.35f
                    drawRect(
                        digitColor.copy(alpha = 0.22f),
                        topLeft = Offset(dx - gPad, dy - gPad),
                        size = Size(dotSize + gPad * 2f, dotSize + gPad * 2f)
                    )
                }
                drawRect(digitColor, topLeft = Offset(dx, dy), size = Size(dotSize, dotSize))

                x += dotW + gap * 0.55f
                drawSevenSegmentCell(
                    ch = tenths[0],
                    x = x,
                    y = baseY,
                    w = tW,
                    h = tH,
                    t = tSeg,
                    activeColor = digitColor,
                    ghostColor = ghostColor,
                    showGlow = showGlow
                )
            }
        } finally {
            canvas.restore()
        }
    }
}

private fun DrawScope.drawSevenSegmentCell(
    ch: Char,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    t: Float,
    activeColor: Color,
    ghostColor: Color,
    showGlow: Boolean
) {
    // Máscara de segmentos: a(top), b(tr), c(br), d(bot), e(bl), f(tl), g(mid)
    val mask = when (ch) {
        '0' -> 0b1111110
        '1' -> 0b0110000
        '2' -> 0b1101101
        '3' -> 0b1111001
        '4' -> 0b0110011
        '5' -> 0b1011011
        '6' -> 0b1011111
        '7' -> 0b1110000
        '8' -> 0b1111111
        '9' -> 0b1111011
        '-' -> 0b0000001
        else -> 0
    }
    val g = t * 0.14f
    val midY = y + h * 0.5f
    val ht = t * 0.5f
    val hLen = w - t - g * 2f
    val vLen = h * 0.5f - t * 0.5f - g * 2f

    fun buildHPath(sx: Float, sy: Float, len: Float, thick: Float): Path {
        val half = thick * 0.5f
        return Path().apply {
            moveTo(sx, sy)
            lineTo(sx + half, sy - half)
            lineTo(sx + len - half, sy - half)
            lineTo(sx + len, sy)
            lineTo(sx + len - half, sy + half)
            lineTo(sx + half, sy + half)
            close()
        }
    }

    fun buildVPath(sx: Float, sy: Float, len: Float, thick: Float): Path {
        val half = thick * 0.5f
        return Path().apply {
            moveTo(sx, sy)
            lineTo(sx + half, sy + half)
            lineTo(sx + half, sy + len - half)
            lineTo(sx, sy + len)
            lineTo(sx - half, sy + len - half)
            lineTo(sx - half, sy + half)
            close()
        }
    }

    fun paintH(bit: Int, sx: Float, sy: Float) {
        if (hLen <= t) return
        val on = (mask and bit) != 0
        if (on) {
            if (showGlow) {
                drawPath(buildHPath(sx - 1.5f, sy, hLen + 3f, t * 1.48f), activeColor.copy(alpha = 0.18f))
            }
            drawPath(buildHPath(sx, sy, hLen, t), activeColor)
        } else {
            drawPath(buildHPath(sx, sy, hLen, t), ghostColor)
        }
    }

    fun paintV(bit: Int, sx: Float, sy: Float) {
        if (vLen <= t) return
        val on = (mask and bit) != 0
        if (on) {
            if (showGlow) {
                drawPath(buildVPath(sx, sy - 1.5f, vLen + 3f, t * 1.48f), activeColor.copy(alpha = 0.18f))
            }
            drawPath(buildVPath(sx, sy, vLen, t), activeColor)
        } else {
            drawPath(buildVPath(sx, sy, vLen, t), ghostColor)
        }
    }

    paintH(0b1000000, x + ht + g, y + ht)         // a
    paintV(0b0100000, x + w - ht, y + ht + g)     // b
    paintV(0b0010000, x + w - ht, midY + g)       // c
    paintH(0b0001000, x + ht + g, y + h - ht)     // d
    paintV(0b0000100, x + ht, midY + g)           // e
    paintV(0b0000010, x + ht, y + ht + g)         // f
    paintH(0b0000001, x + ht + g, midY)           // g
}

private fun DrawScope.drawInfinitySymbol(color: Color, showGlow: Boolean) {
    val r = minOf(size.height * 0.28f, size.width * 0.16f).coerceAtLeast(16f)
    val cy = size.height * 0.5f
    val leftCx = size.width * 0.5f - r * 1.05f
    val rightCx = size.width * 0.5f + r * 1.05f
    val strokeW = (r * 0.28f).coerceAtLeast(6f)
    val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW)
    if (showGlow) {
        val gStroke = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW * 1.8f)
        val gColor = color.copy(alpha = 0.20f)
        drawCircle(gColor, radius = r, center = Offset(leftCx, cy), style = gStroke)
        drawCircle(gColor, radius = r, center = Offset(rightCx, cy), style = gStroke)
    }
    drawCircle(color, radius = r, center = Offset(leftCx, cy), style = stroke)
    drawCircle(color, radius = r, center = Offset(rightCx, cy), style = stroke)
}
