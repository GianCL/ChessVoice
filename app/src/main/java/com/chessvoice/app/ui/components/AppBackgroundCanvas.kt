package com.chessvoice.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.R
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.ChessVoiceUiPalette
import com.chessvoice.core.data.AppBackgroundCatalog
import com.chessvoice.core.data.AppBackgroundDefinition
import com.chessvoice.core.data.MotionTokens

@DrawableRes
private fun backgroundDrawableRes(drawableKey: String?): Int? = when (drawableKey) {
    "bg_theme_clasico" -> R.drawable.bg_theme_clasico
    "bg_theme_bosque" -> R.drawable.bg_theme_bosque
    "bg_theme_oceano" -> R.drawable.bg_theme_oceano
    "bg_theme_hielo" -> R.drawable.bg_theme_hielo
    "bg_theme_dorado" -> R.drawable.bg_theme_dorado
    "bg_theme_rosa" -> R.drawable.bg_theme_rosa
    "bg_theme_volcan" -> R.drawable.bg_theme_volcan
    "bg_theme_noche" -> R.drawable.bg_theme_noche
    "bg_theme_claro" -> R.drawable.bg_theme_claro
    else -> null
}

/**
 * Renderiza el fondo ilustrado WebP seleccionado (o `Liso` vectorial) con `ContentScale.Crop`
 * y `Alignment.BottomCenter` para encuadrar correctamente en celular y tablet sin deformarse.
 * Aplica un velo sutil del tema activo para preservar contraste WCAG AA en tarjetas y textos.
 */
@Composable
fun AppBackgroundLayer(
    backgroundId: String,
    modifier: Modifier = Modifier,
    palette: ChessVoiceUiPalette = ChessVoiceColors.current,
    previewMode: Boolean = false,
    veilTint: Color? = null
) {
    val def = AppBackgroundCatalog.resolve(backgroundId)
    val resId = backgroundDrawableRes(def.drawableKey)
    val crossfadeDuration = if (previewMode) 0 else rememberMotionDuration(MotionTokens.SLOW_MS)
    val effectiveVeilBase = veilTint ?: palette.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(effectiveVeilBase)
    ) {
        Crossfade(
            targetState = resId,
            animationSpec = tween(durationMillis = crossfadeDuration),
            label = "appBackgroundScene",
            modifier = Modifier.fillMaxSize()
        ) { targetResId ->
            if (targetResId != null) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = targetResId),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.BottomCenter,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Velo translúcido protector para mantener contraste WCAG AA en todas las pantallas
                    val veilAlpha = if (previewMode) 0.08f else if (palette.isDark) 0.42f else 0.40f
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        effectiveVeilBase.copy(alpha = veilAlpha),
                                        effectiveVeilBase.copy(alpha = veilAlpha * 0.92f),
                                        effectiveVeilBase.copy(alpha = veilAlpha * 0.72f)
                                    )
                                )
                            )
                    )
                }
            } else {
                // Fondo `Liso minimalista`
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val topAlpha = if (previewMode) 0.28f else if (palette.isDark) 0.14f else 0.12f
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                palette.accentBlue.copy(alpha = topAlpha),
                                palette.background.copy(alpha = 0f),
                                palette.accentEmerald.copy(alpha = topAlpha * 0.45f)
                            )
                        )
                    )
                }
            }
        }
    }
}

/**
 * Cuadrícula visual de selección de fondo con miniaturas reales de los 9 fondos ilustrados + Liso.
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
                .height(64.dp)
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
