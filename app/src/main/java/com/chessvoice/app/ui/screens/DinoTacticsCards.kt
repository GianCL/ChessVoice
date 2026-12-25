package com.chessvoice.app.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.components.AnimatedListCard
import com.chessvoice.app.ui.components.motionSizeTransition
import com.chessvoice.app.ui.components.rememberMotionDuration
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.DinoTacticsMode
import com.chessvoice.core.data.DinoTacticsProgressState
import com.chessvoice.core.data.DinoTaskIndexEntry
import com.chessvoice.core.data.DinoTaskRecord
import com.chessvoice.core.data.MotionTokens

/**
 * Estado visual de cada tarea en Dino Tácticas (`AUT-34-DINO-TACTICS-PREMIUM-UI`).
 */
internal enum class DinoTaskVisualStatus(val labelEs: String) {
    PENDING("Pendiente"),
    IN_PROGRESS("En curso"),
    COMPLETED("Completada")
}

internal fun resolveDinoTaskVisualStatus(best: DinoTaskRecord?, fallbackTotal: Int): DinoTaskVisualStatus {
    if (best == null || best.completedCount <= 0) return DinoTaskVisualStatus.PENDING
    val total = best.totalCount.coerceAtLeast(fallbackTotal).coerceAtLeast(1)
    return if (best.completedCount >= total) DinoTaskVisualStatus.COMPLETED else DinoTaskVisualStatus.IN_PROGRESS
}

/**
 * Encabezado premium de modo, reglas compactas y tarjeta limpia del jugador.
 */
@Composable
internal fun DinoHeaderSummaryCard(
    selectedMode: DinoTacticsMode,
    progress: DinoTacticsProgressState,
    completedTasks: Int,
    inProgressTasks: Int,
    totalTasks: Int,
    isGoogleSignedIn: Boolean,
    onSelectMode: (DinoTacticsMode) -> Unit,
    onOpenProfileEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isComp = selectedMode == DinoTacticsMode.COMPETITIVE
    Card(
        colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            .motionSizeTransition()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Selector segmentado de alto contraste
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ChessVoiceColors.SurfaceElevated, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    color = if (isComp) ChessVoiceColors.AccentGold else Color.Transparent,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectMode(DinoTacticsMode.COMPETITIVE) }
                ) {
                    Text(
                        text = "Competitivo (3 vidas)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = if (isComp) Color(0xFF1A1E20) else ChessVoiceColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                    )
                }
                Surface(
                    color = if (!isComp) ChessVoiceColors.AccentEmerald else Color.Transparent,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectMode(DinoTacticsMode.FREE_TRAINING) }
                ) {
                    Text(
                        text = "Entrenamiento libre",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = if (!isComp) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                    )
                }
            }

            // Regla compacta diferenciada por modo
            Surface(
                color = if (isComp) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.AccentEmeraldSoft,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isComp) {
                        "3 vidas · Fallo = vuelve al #1 (reloj sigue) · Sin pistas · Top 100"
                    } else {
                        "Sin ranking · Pistas y Reina activas · Práctica a tu ritmo"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isComp) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            // Tarjeta limpia de jugador + mini métricas
            Surface(
                color = ChessVoiceColors.SurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(ChessVoiceColors.AccentBlueSoft, CircleShape)
                            .border(1.dp, ChessVoiceColors.AccentBlue, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = progress.nickname.trim().take(1).uppercase().ifBlank { "J" },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentCyan
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = progress.nickname.ifBlank { "Jugador" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${progress.city}, ${progress.countryCode} · $completedTasks/$totalTasks listas · $inProgressTasks en curso",
                            fontSize = 10.sp,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenProfileEditor,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = if (isGoogleSignedIn) "Editar perfil" else "Google",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tira horizontal de colecciones con estado activo de alto contraste e indicador de scroll.
 */
@Composable
internal fun DinoCategoryFilterStrip(
    categories: List<Pair<String, Int>>,
    totalTasks: Int,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState)
                .motionSizeTransition(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DinoFilterPill(
                label = "Todas ($totalTasks)",
                selected = selectedCategory == null,
                onClick = { onSelectCategory(null) }
            )
            categories.forEach { (cat, count) ->
                DinoFilterPill(
                    label = "$cat ($count)",
                    selected = selectedCategory == cat,
                    onClick = { onSelectCategory(cat) }
                )
            }
        }
        if (scrollState.canScrollForward) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Más colecciones",
                tint = ChessVoiceColors.AccentCyan,
                modifier = Modifier.size(18.dp).padding(start = 2.dp)
            )
        }
    }
}

@Composable
private fun DinoFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) ChessVoiceColors.AccentBlue else ChessVoiceColors.Surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) ChessVoiceColors.AccentCyan else ChessVoiceColors.Divider,
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else ChessVoiceColors.TextSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        )
    }
}

/**
 * Tarjeta premium de tarea PGN con badge numérico, barra de progreso visual y estados diferenciados.
 * Reutiliza `AnimatedListCard` (`AUT-33`) respetando `isReducedMotion`.
 */
@Composable
internal fun DinoPremiumTaskCard(
    index: Int,
    task: DinoTaskIndexEntry,
    best: DinoTaskRecord?,
    formattedBestTime: String,
    onStartTask: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = resolveDinoTaskVisualStatus(best, task.exerciseCount)
    val total = (best?.totalCount ?: task.exerciseCount).coerceAtLeast(task.exerciseCount).coerceAtLeast(1)
    val done = (best?.completedCount ?: 0).coerceIn(0, total)
    val targetFraction = done.toFloat() / total.toFloat()
    val progressDuration = rememberMotionDuration(MotionTokens.SLOW_MS)
    val animFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = progressDuration, easing = FastOutSlowInEasing),
        label = "dinoTaskProgress"
    )

    val borderColor = when (status) {
        DinoTaskVisualStatus.COMPLETED -> ChessVoiceColors.AccentGold.copy(alpha = 0.72f)
        DinoTaskVisualStatus.IN_PROGRESS -> ChessVoiceColors.AccentCyan.copy(alpha = 0.55f)
        DinoTaskVisualStatus.PENDING -> ChessVoiceColors.Divider
    }
    val badgeBg = when (status) {
        DinoTaskVisualStatus.COMPLETED -> ChessVoiceColors.AccentGoldSoft
        DinoTaskVisualStatus.IN_PROGRESS -> ChessVoiceColors.AccentBlueSoft
        DinoTaskVisualStatus.PENDING -> ChessVoiceColors.SurfaceElevated
    }
    val badgeFg = when (status) {
        DinoTaskVisualStatus.COMPLETED -> ChessVoiceColors.AccentGold
        DinoTaskVisualStatus.IN_PROGRESS -> ChessVoiceColors.AccentCyan
        DinoTaskVisualStatus.PENDING -> ChessVoiceColors.TextSecondary
    }
    val barColor = when (status) {
        DinoTaskVisualStatus.COMPLETED -> ChessVoiceColors.AccentGold
        DinoTaskVisualStatus.IN_PROGRESS -> ChessVoiceColors.AccentEmerald
        DinoTaskVisualStatus.PENDING -> ChessVoiceColors.Divider
    }

    AnimatedListCard(index = index, modifier = modifier) {
        Surface(
            color = ChessVoiceColors.Surface,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                .clickable(onClick = onStartTask)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Badge numérico de tarea
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(badgeBg, RoundedCornerShape(10.dp))
                        .border(1.dp, badgeFg.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (status == DinoTaskVisualStatus.COMPLETED) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = "Completada",
                            tint = ChessVoiceColors.AccentGold,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text(
                            text = "%02d".format(index + 1),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        // Píldora de estado
                        Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (status == DinoTaskVisualStatus.COMPLETED) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = badgeFg, modifier = Modifier.size(10.dp))
                                } else if (status == DinoTaskVisualStatus.IN_PROGRESS) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = badgeFg, modifier = Modifier.size(10.dp))
                                }
                                Text(
                                    text = status.labelEs,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Text(
                        text = "${task.category} · ${task.exerciseCount} ejercicios",
                        fontSize = 10.5.sp,
                        color = ChessVoiceColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Barra de progreso visual (`completados / total`)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(ChessVoiceColors.SurfaceElevated)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animFraction.coerceIn(0f, 1f))
                                .height(5.dp)
                                .background(barColor, RoundedCornerShape(3.dp))
                        )
                    }

                    if (best != null) {
                        Text(
                            text = "Mejor: $done/$total · ${best.livesLeft} vidas · $formattedBestTime",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = if (status == DinoTaskVisualStatus.COMPLETED) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald,
                            maxLines = 1
                        )
                    }
                }

                IconButton(onClick = onOpenLeaderboard, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = "Ranking",
                        tint = ChessVoiceColors.AccentGold,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
