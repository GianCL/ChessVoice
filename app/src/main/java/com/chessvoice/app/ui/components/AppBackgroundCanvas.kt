package com.chessvoice.app.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.ChessVoiceUiPalette
import com.chessvoice.core.data.AppBackgroundCatalog
import com.chessvoice.core.data.AppBackgroundDefinition

/**
 * Renderiza cualquiera de los 6 fondos vectoriales ligeros (0 KB de imágenes) adaptados al tema activo.
 * Mantiene opacidad baja para garantizar contraste WCAG AA en tarjetas, banners y textos.
 */
@Composable
fun AppBackgroundLayer(
    backgroundId: String,
    modifier: Modifier = Modifier,
    palette: ChessVoiceUiPalette = ChessVoiceColors.current,
    previewMode: Boolean = false
) {
    val resolvedId = AppBackgroundCatalog.resolve(backgroundId).id
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        when (resolvedId) {
            "chessboard" -> drawChessboardBg(palette, previewMode)
            "starry_night" -> drawStarryNightBg(palette, previewMode)
            "jurassic_jungle" -> drawJurassicJungleBg(palette, previewMode)
            "adventure_sky" -> drawAdventureSkyBg(palette, previewMode)
            "royal_kingdom" -> drawRoyalKingdomBg(palette, previewMode)
            else -> drawMinimalSmoothBg(palette, previewMode)
        }
    }
}

private fun DrawScope.drawChessboardBg(p: ChessVoiceUiPalette, preview: Boolean) {
    val alpha = if (preview) 0.14f else if (p.isDark) 0.032f else 0.036f
    val sqColor = p.textPrimary.copy(alpha = alpha)
    val cols = if (preview) 4 else 6
    val sq = size.width / cols
    val rows = (size.height / sq).toInt() + 1
    for (r in 0..rows) {
        for (c in 0 until cols) {
            if ((r + c) % 2 == 0) {
                drawRect(color = sqColor, topLeft = Offset(c * sq, r * sq), size = Size(sq, sq))
            }
        }
    }
}

private fun DrawScope.drawStarryNightBg(p: ChessVoiceUiPalette, preview: Boolean) {
    val glowAlpha = if (preview) 0.30f else if (p.isDark) 0.14f else 0.12f
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(p.accentBlue.copy(alpha = glowAlpha), Color.Transparent),
            center = Offset(size.width * 0.78f, size.height * 0.16f),
            radius = size.maxDimension * 0.72f
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(p.accentGold.copy(alpha = glowAlpha * 0.6f), Color.Transparent),
            center = Offset(size.width * 0.18f, size.height * 0.78f),
            radius = size.maxDimension * 0.55f
        )
    )

    val starColor = (if (p.isDark) p.textPrimary else p.accentBlue).copy(alpha = if (preview) 0.62f else 0.22f)
    val goldStar = p.accentGold.copy(alpha = if (preview) 0.72f else 0.28f)
    val pts = listOf(
        Offset(0.12f, 0.14f) to 2.2f,
        Offset(0.28f, 0.24f) to 1.6f,
        Offset(0.45f, 0.10f) to 2.6f,
        Offset(0.68f, 0.19f) to 1.9f,
        Offset(0.86f, 0.12f) to 2.8f,
        Offset(0.76f, 0.34f) to 1.7f,
        Offset(0.16f, 0.44f) to 2.0f,
        Offset(0.88f, 0.52f) to 2.3f,
        Offset(0.32f, 0.66f) to 1.8f,
        Offset(0.64f, 0.72f) to 2.4f,
        Offset(0.14f, 0.84f) to 2.1f,
        Offset(0.84f, 0.88f) to 1.9f
    )
    val scale = if (preview) 0.85f else 1.45f
    pts.forEachIndexed { idx, (rel, r) ->
        val c = Offset(size.width * rel.x, size.height * rel.y)
        drawCircle(color = if (idx % 3 == 0) goldStar else starColor, radius = r * scale, center = c)
    }
    // Líneas tenues de constelación
    val lineColor = starColor.copy(alpha = starColor.alpha * 0.55f)
    drawLine(lineColor, Offset(size.width * 0.12f, size.height * 0.14f), Offset(size.width * 0.28f, size.height * 0.24f), strokeWidth = 1f)
    drawLine(lineColor, Offset(size.width * 0.28f, size.height * 0.24f), Offset(size.width * 0.45f, size.height * 0.10f), strokeWidth = 1f)
    drawLine(lineColor, Offset(size.width * 0.68f, size.height * 0.19f), Offset(size.width * 0.86f, size.height * 0.12f), strokeWidth = 1f)
    drawLine(lineColor, Offset(size.width * 0.68f, size.height * 0.19f), Offset(size.width * 0.76f, size.height * 0.34f), strokeWidth = 1f)
}

private fun DrawScope.drawJurassicJungleBg(p: ChessVoiceUiPalette, preview: Boolean) {
    val leafAlpha = if (preview) 0.30f else if (p.isDark) 0.10f else 0.11f
    val leafColor = p.accentEmerald.copy(alpha = leafAlpha)
    val leafAlt = p.accentGold.copy(alpha = leafAlpha * 0.55f)

    // Curva orgánica inferior
    val groundPath = Path().apply {
        moveTo(0f, size.height * 0.84f)
        quadraticTo(size.width * 0.32f, size.height * 0.76f, size.width * 0.64f, size.height * 0.86f)
        quadraticTo(size.width * 0.86f, size.height * 0.92f, size.width, size.height * 0.82f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(groundPath, color = leafColor)

    // Silueta de hoja en esquina superior izquierda
    val topLeftLeaf = Path().apply {
        moveTo(0f, 0f)
        quadraticTo(size.width * 0.26f, size.height * 0.05f, size.width * 0.28f, size.height * 0.24f)
        quadraticTo(size.width * 0.10f, size.height * 0.22f, 0f, size.height * 0.10f)
        close()
    }
    drawPath(topLeftLeaf, color = leafColor)

    // Silueta de hoja en borde derecho
    val rightLeaf = Path().apply {
        moveTo(size.width, size.height * 0.18f)
        quadraticTo(size.width * 0.74f, size.height * 0.26f, size.width * 0.78f, size.height * 0.44f)
        quadraticTo(size.width * 0.94f, size.height * 0.42f, size.width, size.height * 0.34f)
        close()
    }
    drawPath(rightLeaf, color = leafAlt)

    // Pequeña hoja inferior derecha
    val bottomLeaf = Path().apply {
        moveTo(size.width, size.height * 0.66f)
        quadraticTo(size.width * 0.76f, size.height * 0.72f, size.width * 0.72f, size.height * 0.88f)
        quadraticTo(size.width * 0.90f, size.height * 0.88f, size.width, size.height * 0.78f)
        close()
    }
    drawPath(bottomLeaf, color = leafColor)
}

private fun DrawScope.drawAdventureSkyBg(p: ChessVoiceUiPalette, preview: Boolean) {
    val haloAlpha = if (preview) 0.34f else if (p.isDark) 0.15f else 0.22f
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                p.accentBlue.copy(alpha = haloAlpha),
                p.background.copy(alpha = 0f)
            ),
            startY = 0f,
            endY = size.height * 0.58f
        )
    )
    // Sol / halo suave superior derecho
    drawCircle(
        color = p.accentGold.copy(alpha = if (preview) 0.36f else if (p.isDark) 0.11f else 0.18f),
        radius = size.width * 0.24f,
        center = Offset(size.width * 0.86f, size.height * 0.10f)
    )

    val cloudColor = (if (p.isDark) p.textPrimary else Color.White).copy(alpha = if (preview) 0.38f else if (p.isDark) 0.06f else 0.52f)
    fun drawCloud(cx: Float, cy: Float, w: Float) {
        val h = w * 0.34f
        drawRoundRect(
            color = cloudColor,
            topLeft = Offset(cx - w / 2f, cy - h / 2f),
            size = Size(w, h),
            cornerRadius = CornerRadius(h, h)
        )
        drawCircle(color = cloudColor, radius = h * 0.62f, center = Offset(cx - w * 0.18f, cy - h * 0.42f))
        drawCircle(color = cloudColor, radius = h * 0.50f, center = Offset(cx + w * 0.14f, cy - h * 0.34f))
    }
    drawCloud(size.width * 0.20f, size.height * 0.14f, size.width * 0.34f)
    drawCloud(size.width * 0.80f, size.height * 0.46f, size.width * 0.30f)
    drawCloud(size.width * 0.24f, size.height * 0.80f, size.width * 0.38f)
}

private fun DrawScope.drawRoyalKingdomBg(p: ChessVoiceUiPalette, preview: Boolean) {
    val waveAlpha = if (preview) 0.28f else if (p.isDark) 0.09f else 0.10f
    val goldWave = p.accentGold.copy(alpha = waveAlpha)
    val blueWave = p.accentBlue.copy(alpha = waveAlpha * 0.85f)

    // Onda superior real
    val topWave = Path().apply {
        moveTo(0f, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, size.height * 0.14f)
        cubicTo(
            size.width * 0.68f, size.height * 0.24f,
            size.width * 0.34f, size.height * 0.06f,
            0f, size.height * 0.18f
        )
        close()
    }
    drawPath(topWave, color = blueWave)

    // Onda inferior dorada
    val bottomWave = Path().apply {
        moveTo(0f, size.height * 0.86f)
        cubicTo(
            size.width * 0.36f, size.height * 0.78f,
            size.width * 0.70f, size.height * 0.94f,
            size.width, size.height * 0.80f
        )
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(bottomWave, color = goldWave)

    // Marca de agua geométrica de corona muy tenue
    val crownStroke = p.accentGold.copy(alpha = if (preview) 0.46f else if (p.isDark) 0.09f else 0.14f)
    val cw = size.width * (if (preview) 0.34f else 0.26f)
    val ch = cw * 0.62f
    val ox = size.width * (if (preview) 0.50f else 0.76f) - cw / 2f
    val oy = size.height * (if (preview) 0.50f else 0.44f) - ch / 2f
    val crown = Path().apply {
        moveTo(ox, oy + ch)
        lineTo(ox + cw * 0.08f, oy + ch * 0.28f)
        lineTo(ox + cw * 0.32f, oy + ch * 0.60f)
        lineTo(ox + cw * 0.50f, oy)
        lineTo(ox + cw * 0.68f, oy + ch * 0.60f)
        lineTo(ox + cw * 0.92f, oy + ch * 0.28f)
        lineTo(ox + cw, oy + ch)
        close()
    }
    drawPath(crown, color = crownStroke, style = Stroke(width = if (preview) 2f else 3f))
}

private fun DrawScope.drawMinimalSmoothBg(p: ChessVoiceUiPalette, preview: Boolean) {
    val topAlpha = if (preview) 0.26f else if (p.isDark) 0.12f else 0.10f
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                p.accentBlue.copy(alpha = topAlpha),
                p.background.copy(alpha = 0f),
                p.accentEmerald.copy(alpha = topAlpha * 0.45f)
            )
        )
    )
}

/**
 * Cuadrícula visual de selección de fondo (mini vistas previas vectoriales).
 */
@Composable
fun AppBackgroundPreviewGrid(
    selectedBackgroundId: String,
    onSelectBackground: (String) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 3
) {
    val resolvedSelected = AppBackgroundCatalog.resolve(selectedBackgroundId).id
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppBackgroundCatalog.all.chunked(columns).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { bg ->
                    AppBackgroundMiniCard(
                        def = bg,
                        selected = bg.id == resolvedSelected,
                        onClick = { onSelectBackground(bg.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AppBackgroundMiniCard(
    def: AppBackgroundDefinition,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) ChessVoiceColors.AccentEmeraldSoft else ChessVoiceColors.SurfaceElevated)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(0.75.dp, ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
        ) {
            AppBackgroundLayer(
                backgroundId = def.id,
                previewMode = true,
                modifier = Modifier.fillMaxSize()
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(16.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(ChessVoiceColors.AccentEmerald),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Activo",
                        tint = ChessVoiceColors.OnEmerald,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${def.icon} ${def.displayName}",
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
