package com.chessvoice.app.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.components.AnimatedListCard
import com.chessvoice.app.ui.components.dinosaurAvatarDrawableRes
import com.chessvoice.app.ui.components.motionSizeTransition
import com.chessvoice.app.ui.components.rememberMotionDuration
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.DinoTacticsMode
import com.chessvoice.core.data.DinoTacticsProgressState
import com.chessvoice.core.data.DinoTaskIndexEntry
import com.chessvoice.core.data.DinoTaskRecord
import com.chessvoice.core.data.MotionTokens

/**
 * Estado visual y lógica pura gamificada de Dino Tácticas (`AUT-34`–`AUT-36`).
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

internal fun computeDinoTaskPercent(done: Int, total: Int): Int {
    val safeTotal = total.coerceAtLeast(1)
    val safeDone = done.coerceIn(0, safeTotal)
    return ((safeDone * 100L) / safeTotal).toInt().coerceIn(0, 100)
}

/**
 * Calcula estrellas infantiles (0..3) para una misión según progreso y vidas restantes (`AUT-94`):
 * `3 ⭐` requiere **`100 %`** completado con las **`3` vidas intactas (`livesLeft == 3`)**.
 */
internal fun computeDinoTaskStars(best: DinoTaskRecord?, fallbackTotal: Int): Int =
    com.chessvoice.core.data.ProgressionUnlockPolicy.computeDinoTaskStarsStrict(best, fallbackTotal)

internal fun computeTotalDinoStars(
    tasks: List<DinoTaskIndexEntry>,
    bestByTask: Map<String, DinoTaskRecord>
): Int = tasks.sumOf { task -> computeDinoTaskStars(bestByTask[task.id], task.exerciseCount) }

/**
 * Evolución visual de la mascota según las estrellas ganadas (recursos reales `dino_*.webp`).
 */
internal fun resolveDinoMascotKey(totalStars: Int, completedTasks: Int): String = when {
    totalStars >= 36 || completedTasks >= 12 -> "dino_tyrannosaurus_rex"
    totalStars >= 16 || completedTasks >= 6 -> "dino_stegosaurus"
    totalStars >= 6 || completedTasks >= 2 -> "dino_velociraptor"
    totalStars >= 1 || completedTasks >= 1 -> "dino_triceratops"
    else -> "dino_bebe"
}

/**
 * Elige la tarea destacada para "Continuar":
 * 1) Prioriza explícitamente `lastTaskId` (último tema abierto/jugado en AUT-71).
 * 2) Si no hay `lastTaskId` válido, prioriza `IN_PROGRESS` más recientes y luego la última jugada.
 */
internal fun resolveContinueDinoTask(
    tasks: List<DinoTaskIndexEntry>,
    bestByTask: Map<String, DinoTaskRecord>,
    lastTaskId: String = ""
): Pair<DinoTaskIndexEntry, DinoTaskRecord>? {
    if (lastTaskId.isNotBlank()) {
        val last = tasks.firstOrNull { it.id == lastTaskId }
        if (last != null) {
            val rec = bestByTask[last.id] ?: DinoTaskRecord(
                taskId = last.id,
                nickname = "",
                completedCount = 0,
                totalCount = last.exerciseCount,
                livesLeft = 3,
                elapsedMs = 0L
            )
            return last to rec
        }
    }
    return tasks.mapNotNull { task ->
        val record = bestByTask[task.id]
        if (record != null && record.completedCount > 0) task to record else null
    }.sortedWith(
        compareByDescending<Pair<DinoTaskIndexEntry, DinoTaskRecord>> { (task, record) ->
            resolveDinoTaskVisualStatus(record, task.exerciseCount) == DinoTaskVisualStatus.IN_PROGRESS
        }.thenByDescending { it.second.recordedAtEpochMs }
    ).firstOrNull()
}

private fun darkenColor(color: Color, factor: Float = 0.68f): Color = Color(
    red = (color.red * factor).coerceIn(0f, 1f),
    green = (color.green * factor).coerceIn(0f, 1f),
    blue = (color.blue * factor).coerceIn(0f, 1f),
    alpha = color.alpha
)

/**
 * Superficie con estética «juguete táctil» (borde redondeado + bisel inferior 3D que baja al pulsar).
 */
@Composable
private fun TactileToySurface(
    containerColor: Color,
    lipColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    borderColor: Color = Color.Transparent,
    borderWidth: Dp = 1.dp,
    cornerRadius: Dp = 22.dp,
    lipHeight: Dp = 4.dp,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressOffsetPx = if (pressed) 6f else 0f
    val shape = RoundedCornerShape(cornerRadius)

    Box(modifier = modifier) {
        // Bisel inferior 3D
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(top = lipHeight)
                .background(lipColor, shape)
        )
        // Cara principal táctil
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = lipHeight)
                .graphicsLayer { translationY = pressOffsetPx }
                .clip(shape)
                .background(containerColor, shape)
                .then(
                    if (borderColor != Color.Transparent) {
                        Modifier.border(borderWidth, borderColor, shape)
                    } else {
                        Modifier
                    }
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onClick)
                )
        ) {
            content()
        }
    }
}

/**
 * Hero Banner gamificado estilo Duolingo/ChessKid: mascota real evolutiva,
 * estrellas, progreso y único CTA principal «Continuar misión» (sin duplicados).
 */
@Composable
internal fun DinoHeroMissionBanner(
    selectedMode: DinoTacticsMode,
    progress: DinoTacticsProgressState,
    continueEntry: Pair<DinoTaskIndexEntry, DinoTaskRecord>?,
    completedTasks: Int,
    totalTasks: Int,
    totalStars: Int,
    isGoogleSignedIn: Boolean,
    onContinueClick: () -> Unit,
    onOpenProfileEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isComp = selectedMode == DinoTacticsMode.COMPETITIVE
    val mascotKey = remember(totalStars, completedTasks) {
        resolveDinoMascotKey(totalStars, completedTasks)
    }
    val accent = if (isComp) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald
    val ctaColor = if (isComp) ChessVoiceColors.AccentCyan else ChessVoiceColors.AccentEmerald
    val ctaTextColor = if (isComp) Color(0xFF071D26) else ChessVoiceColors.OnEmerald
    val playerName = progress.nickname.trim().ifBlank { "Campeón" }

    val hasMission = continueEntry != null
    val cTask = continueEntry?.first
    val cRecord = continueEntry?.second
    val total = if (cTask != null && cRecord != null) {
        cRecord.totalCount.coerceAtLeast(cTask.exerciseCount).coerceAtLeast(1)
    } else {
        totalTasks.coerceAtLeast(1)
    }
    val done = if (cRecord != null) cRecord.completedCount.coerceIn(0, total) else completedTasks.coerceIn(0, total)
    val percent = computeDinoTaskPercent(done, total)
    val progressDuration = rememberMotionDuration(MotionTokens.SLOW_MS)
    val animFraction by animateFloatAsState(
        targetValue = done.toFloat() / total.toFloat(),
        animationSpec = tween(durationMillis = progressDuration, easing = FastOutSlowInEasing),
        label = "dinoHeroProgress"
    )

    val cardShape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .motionSizeTransition()
    ) {
        // Bisel inferior sutil de la tarjeta héroe
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(top = 5.dp)
                .background(darkenColor(ChessVoiceColors.Surface, 0.62f), cardShape)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 5.dp)
                .clip(cardShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.20f),
                            ChessVoiceColors.Surface
                        )
                    )
                )
                .border(1.5.dp, accent.copy(alpha = 0.65f), cardShape)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Fila superior: mascota evolutiva + saludo/misión + chip estrellas/perfil
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .border(2.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = dinosaurAvatarDrawableRes(mascotKey)),
                        contentDescription = "Mascota Dino",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(56.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Chip compacto de estrellas
                        Surface(
                            color = ChessVoiceColors.AccentGoldSoft,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = ChessVoiceColors.AccentGold,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "$totalStars",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ChessVoiceColors.AccentGold
                                )
                            }
                        }

                        // Acceso limpio a perfil / Google
                        Surface(
                            color = ChessVoiceColors.SurfaceElevated,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(999.dp))
                                .clickable(onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onOpenProfileEditor))
                        ) {
                            Text(
                                text = if (isGoogleSignedIn) playerName else "Entrar · Google",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ChessVoiceColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = if (hasMission && cTask != null) "Continuar: ${cTask.title}" else "¡Hola, $playerName!",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = ChessVoiceColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 20.sp
                    )

                    Text(
                        text = if (hasMission) {
                            "$done de $total retos · $percent%"
                        } else {
                            "$completedTasks de $totalTasks misiones listas"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ChessVoiceColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }

            // Barra de progreso gruesa y alegre
            DinoChunkyProgressBar(
                fraction = animFraction,
                fillBrush = Brush.horizontalGradient(
                    colors = listOf(ChessVoiceColors.AccentCyan, accent)
                ),
                height = 11.dp
            )

            // CTA principal tipo botón 3D táctil
            TactileToySurface(
                containerColor = ctaColor,
                lipColor = darkenColor(ctaColor, 0.62f),
                cornerRadius = 16.dp,
                lipHeight = 4.dp,
                onClick = onContinueClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 11.dp, horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = ctaTextColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (hasMission) "Continuar misión" else "¡Empezar misión!",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ctaTextColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Selector de modo tipo juguete + únicamente 3 píldoras claras con icono.
 */
@Composable
internal fun DinoModeAndRulesBar(
    selectedMode: DinoTacticsMode,
    onSelectMode: (DinoTacticsMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isComp = selectedMode == DinoTacticsMode.COMPETITIVE
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TactileToySurface(
                containerColor = if (isComp) ChessVoiceColors.AccentGold else ChessVoiceColors.Surface,
                lipColor = if (isComp) darkenColor(ChessVoiceColors.AccentGold, 0.62f) else darkenColor(ChessVoiceColors.Surface, 0.65f),
                borderColor = if (isComp) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                borderWidth = 1.5.dp,
                cornerRadius = 16.dp,
                lipHeight = 3.dp,
                onClick = { onSelectMode(DinoTacticsMode.COMPETITIVE) },
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = if (isComp) Color(0xFF1F1600) else ChessVoiceColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Competitivo",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isComp) Color(0xFF1F1600) else ChessVoiceColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }

            TactileToySurface(
                containerColor = if (!isComp) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Surface,
                lipColor = if (!isComp) darkenColor(ChessVoiceColors.AccentEmerald, 0.62f) else darkenColor(ChessVoiceColors.Surface, 0.65f),
                borderColor = if (!isComp) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider,
                borderWidth = 1.5.dp,
                cornerRadius = 16.dp,
                lipHeight = 3.dp,
                onClick = { onSelectMode(DinoTacticsMode.FREE_TRAINING) },
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Lightbulb,
                        contentDescription = null,
                        tint = if (!isComp) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Libre",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (!isComp) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Exactamente 3 píldoras limpias con icono
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isComp) {
                DinoIconRulePill(Icons.Default.Favorite, "3 vidas", ChessVoiceColors.ErrorCoral, Modifier.weight(1f))
                DinoIconRulePill(Icons.Default.VisibilityOff, "Sin pistas", ChessVoiceColors.AccentCyan, Modifier.weight(1f))
                DinoIconRulePill(Icons.Default.EmojiEvents, "Top 100", ChessVoiceColors.AccentGold, Modifier.weight(1f))
            } else {
                DinoIconRulePill(Icons.Default.Lightbulb, "Pistas", ChessVoiceColors.AccentGold, Modifier.weight(1f))
                DinoIconRulePill(Icons.Default.Star, "Sin vidas", ChessVoiceColors.AccentEmerald, Modifier.weight(1f))
                DinoIconRulePill(Icons.Default.Timer, "Tu ritmo", ChessVoiceColors.AccentCyan, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DinoIconRulePill(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.Surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier.border(1.dp, tint.copy(alpha = 0.38f), RoundedCornerShape(999.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 1
            )
        }
    }
}

/**
 * Tira horizontal limpia de categorías con píldoras legibles para niños.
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
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                modifier = Modifier
                    .size(20.dp)
                    .padding(start = 2.dp)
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
        color = if (selected) ChessVoiceColors.AccentCyan else ChessVoiceColors.Surface,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier
            .border(
                width = 1.5.dp,
                color = if (selected) ChessVoiceColors.AccentCyan else ChessVoiceColors.Divider,
                shape = RoundedCornerShape(999.dp)
            )
            .clickable(onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onClick))
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color(0xFF071D26) else ChessVoiceColors.TextSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
        )
    }
}

/**
 * Tarjeta infantil «juguete táctil» (22.dp, bisel inferior 3D, barra gruesa, 0–3 estrellas).
 */
@Composable
internal fun DinoPremiumTaskCard(
    index: Int,
    task: DinoTaskIndexEntry,
    best: DinoTaskRecord?,
    formattedBestTime: String,
    onStartTask: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false,
    isLocked: Boolean = false
) {
    val status = resolveDinoTaskVisualStatus(best, task.exerciseCount)
    val isPending = status == DinoTaskVisualStatus.PENDING
    val isCompleted = status == DinoTaskVisualStatus.COMPLETED
    val isInProgress = status == DinoTaskVisualStatus.IN_PROGRESS

    val total = (best?.totalCount ?: task.exerciseCount).coerceAtLeast(task.exerciseCount).coerceAtLeast(1)
    val done = (best?.completedCount ?: 0).coerceIn(0, total)
    val stars = computeDinoTaskStars(best, task.exerciseCount)
    val progressDuration = rememberMotionDuration(MotionTokens.SLOW_MS)
    val animFraction by animateFloatAsState(
        targetValue = done.toFloat() / total.toFloat(),
        animationSpec = tween(durationMillis = progressDuration, easing = FastOutSlowInEasing),
        label = "dinoTaskProgress"
    )

    val accent = when {
        isCompleted -> ChessVoiceColors.AccentGold
        isInProgress -> ChessVoiceColors.AccentCyan
        else -> ChessVoiceColors.TextSecondary
    }
    val cardBg = when {
        isHighlighted && isInProgress -> ChessVoiceColors.AccentCyan.copy(alpha = 0.14f)
        isCompleted -> ChessVoiceColors.AccentGold.copy(alpha = 0.11f)
        else -> ChessVoiceColors.Surface
    }
    val lipColor = when {
        isCompleted -> darkenColor(ChessVoiceColors.AccentGold, 0.42f)
        isInProgress -> darkenColor(ChessVoiceColors.AccentCyan, 0.36f)
        else -> darkenColor(ChessVoiceColors.Surface, 0.62f)
    }
    val borderColor = when {
        isHighlighted && isInProgress -> ChessVoiceColors.AccentCyan
        isCompleted -> ChessVoiceColors.AccentGold.copy(alpha = 0.78f)
        isInProgress -> ChessVoiceColors.AccentCyan.copy(alpha = 0.68f)
        else -> ChessVoiceColors.Divider
    }
    val barBrush = when (status) {
        DinoTaskVisualStatus.COMPLETED -> SolidColor(ChessVoiceColors.AccentGold)
        DinoTaskVisualStatus.IN_PROGRESS -> Brush.horizontalGradient(
            listOf(ChessVoiceColors.AccentCyan, ChessVoiceColors.AccentEmerald)
        )
        DinoTaskVisualStatus.PENDING -> SolidColor(ChessVoiceColors.Divider)
    }
    val ctaBg = when {
        isCompleted -> ChessVoiceColors.AccentGold
        isInProgress -> ChessVoiceColors.AccentCyan
        else -> ChessVoiceColors.AccentEmerald
    }
    val ctaFg = when {
        isCompleted -> Color(0xFF1F1600)
        isInProgress -> Color(0xFF071D26)
        else -> ChessVoiceColors.OnEmerald
    }

    AnimatedListCard(index = index, modifier = modifier) {
        TactileToySurface(
            containerColor = cardBg,
            lipColor = lipColor,
            borderColor = borderColor,
            borderWidth = if (isHighlighted || isCompleted) 1.5.dp else 1.dp,
            cornerRadius = 22.dp,
            lipHeight = 4.dp,
            onClick = { if (!isLocked) onStartTask() },
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (isLocked) 0.68f else if (isPending) 0.90f else 1f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                // Cabecera: Medalla numérica + Título grande + Ranking
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .background(
                                color = if (isPending) ChessVoiceColors.SurfaceElevated else accent.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(15.dp)
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (isPending) ChessVoiceColors.Divider else accent.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(15.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLocked) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Bloqueada",
                                tint = ChessVoiceColors.TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        } else if (isCompleted) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = "Completada",
                                tint = ChessVoiceColors.AccentGold,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            Text(
                                text = "%02d".format(index + 1),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isPending) ChessVoiceColors.TextSecondary else accent
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (best != null && done > 0 && formattedBestTime.isNotBlank()) {
                                "${task.category} · $formattedBestTime"
                            } else {
                                "${task.category} · ${task.exerciseCount} retos"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Acceso al ranking con trofeo claro
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isPending) ChessVoiceColors.SurfaceElevated else ChessVoiceColors.AccentGoldSoft)
                            .clickable(onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onOpenLeaderboard)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = "Ranking",
                            tint = if (isPending) ChessVoiceColors.TextSecondary.copy(alpha = 0.55f) else ChessVoiceColors.AccentGold,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Barra de progreso gruesa + contador legible
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DinoChunkyProgressBar(
                        fraction = animFraction,
                        fillBrush = barBrush,
                        height = 10.dp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "$done/$total",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isPending) ChessVoiceColors.TextSecondary else ChessVoiceColors.TextPrimary
                    )
                }

                // Pie: 3 estrellas + botón táctil Jugar / Repetir
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DinoStarRow(earnedStars = stars)

                    if (isLocked) {
                        com.chessvoice.app.ui.components.LockedProgressPill(
                            text = "Consigue 3 ⭐ en la anterior"
                        )
                    } else {
                    Surface(
                        color = ctaBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .clickable(onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onStartTask))
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = ctaFg,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isCompleted) "Repetir" else "Jugar",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ctaFg,
                                maxLines = 1
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun DinoStarRow(
    earnedStars: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        for (i in 1..3) {
            val filled = i <= earnedStars
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint = if (filled) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary.copy(alpha = 0.28f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun DinoChunkyProgressBar(
    fraction: Float,
    fillBrush: Brush,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(ChessVoiceColors.SurfaceElevated)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .clip(RoundedCornerShape(999.dp))
                    .background(fillBrush)
            )
        }
    }
}
