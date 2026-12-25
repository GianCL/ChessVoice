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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
 * Estado visual de cada tarea en Dino Tácticas (`AUT-34` / `AUT-35`).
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
 * Elige la tarea destacada para "Continuar última tarea":
 * prioriza tareas `IN_PROGRESS` más recientes; si todas están completadas, la última jugada.
 */
internal fun resolveContinueDinoTask(
    tasks: List<DinoTaskIndexEntry>,
    bestByTask: Map<String, DinoTaskRecord>
): Pair<DinoTaskIndexEntry, DinoTaskRecord>? {
    return tasks.mapNotNull { task ->
        val record = bestByTask[task.id]
        if (record != null && record.completedCount > 0) task to record else null
    }.sortedWith(
        compareByDescending<Pair<DinoTaskIndexEntry, DinoTaskRecord>> { (task, record) ->
            resolveDinoTaskVisualStatus(record, task.exerciseCount) == DinoTaskVisualStatus.IN_PROGRESS
        }.thenByDescending { it.second.recordedAtEpochMs }
    ).firstOrNull()
}

/**
 * Cabecera refinada (`AUT-35`): selector segmentado con vidas/cronómetro claros,
 * tira compacta de reglas y tarjeta limpia de jugador.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .motionSizeTransition(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Selector segmentado principal con vidas + reloj en Competitivo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ChessVoiceColors.Surface.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(14.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Opción Competitivo
            Surface(
                color = if (isComp) ChessVoiceColors.AccentCyan.copy(alpha = 0.14f) else Color.Transparent,
                shape = RoundedCornerShape(11.dp),
                modifier = Modifier
                    .weight(1.22f)
                    .border(
                        width = if (isComp) 1.5.dp else 0.dp,
                        color = if (isComp) ChessVoiceColors.AccentCyan else Color.Transparent,
                        shape = RoundedCornerShape(11.dp)
                    )
                    .clickable { onSelectMode(DinoTacticsMode.COMPETITIVE) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Competitivo",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isComp) ChessVoiceColors.TextPrimary else ChessVoiceColors.TextSecondary,
                            maxLines = 1
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "3 vidas",
                                fontSize = 9.5.sp,
                                color = if (isComp) ChessVoiceColors.TextSecondary else ChessVoiceColors.TextSecondary.copy(alpha = 0.7f),
                                maxLines = 1
                            )
                            repeat(3) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = null,
                                    tint = if (isComp) ChessVoiceColors.ErrorCoral else ChessVoiceColors.TextSecondary.copy(alpha = 0.45f),
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        }
                    }
                    Surface(
                        color = if (isComp) ChessVoiceColors.SurfaceElevated else Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = if (isComp) ChessVoiceColors.AccentCyan.copy(alpha = 0.55f) else ChessVoiceColors.Divider.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = "Cronómetro",
                                tint = if (isComp) ChessVoiceColors.TextPrimary else ChessVoiceColors.TextSecondary,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "00:00",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isComp) ChessVoiceColors.TextPrimary else ChessVoiceColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // Opción Entrenamiento libre
            Surface(
                color = if (!isComp) ChessVoiceColors.AccentEmerald.copy(alpha = 0.16f) else Color.Transparent,
                shape = RoundedCornerShape(11.dp),
                modifier = Modifier
                    .weight(0.9f)
                    .border(
                        width = if (!isComp) 1.5.dp else 0.dp,
                        color = if (!isComp) ChessVoiceColors.AccentEmerald else Color.Transparent,
                        shape = RoundedCornerShape(11.dp)
                    )
                    .clickable { onSelectMode(DinoTacticsMode.FREE_TRAINING) }
            ) {
                Text(
                    text = "Entrenamiento libre",
                    fontSize = 11.5.sp,
                    fontWeight = if (!isComp) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = if (!isComp) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                    maxLines = 2,
                    lineHeight = 13.sp,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp)
                )
            }
        }

        // Tira compacta de reglas del modo activo
        Surface(
            color = ChessVoiceColors.Surface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = if (isComp) ChessVoiceColors.AccentCyan.copy(alpha = 0.28f) else ChessVoiceColors.AccentEmerald.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(10.dp)
                )
        ) {
            FlowRow(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (isComp) {
                    DinoRuleChip(
                        iconTint = ChessVoiceColors.ErrorCoral,
                        isHeart = true,
                        text = "3 vidas"
                    )
                    DinoRuleChip(
                        iconTint = ChessVoiceColors.AccentCyan,
                        isHeart = false,
                        text = "Fallo: vuelves al #1"
                    )
                    DinoRuleChip(
                        iconTint = ChessVoiceColors.AccentCyan,
                        isHeart = false,
                        text = "Sin pistas"
                    )
                    DinoRuleChip(
                        iconTint = ChessVoiceColors.AccentCyan,
                        isHeart = false,
                        text = "Ranking mundial"
                    )
                } else {
                    DinoRuleChip(
                        iconTint = ChessVoiceColors.AccentEmerald,
                        isHeart = false,
                        text = "Sin ranking"
                    )
                    DinoRuleChip(
                        iconTint = ChessVoiceColors.AccentEmerald,
                        isHeart = false,
                        text = "Pistas y Reina activas"
                    )
                    DinoRuleChip(
                        iconTint = ChessVoiceColors.AccentEmerald,
                        isHeart = false,
                        text = "Práctica a tu ritmo"
                    )
                }
            }
        }

        // Tarjeta limpia de jugador con avatar + ubicación + Editar perfil
        Surface(
            color = ChessVoiceColors.Surface.copy(alpha = 0.9f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.size(40.dp)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(ChessVoiceColors.AccentBlueSoft, CircleShape)
                            .border(1.5.dp, ChessVoiceColors.AccentCyan.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = progress.nickname.trim().take(1).uppercase().ifBlank { "J" },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentCyan
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .align(Alignment.BottomEnd)
                            .background(ChessVoiceColors.AccentGoldSoft, CircleShape)
                            .border(1.dp, ChessVoiceColors.AccentGold, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = ChessVoiceColors.AccentGold,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "Jugador: ${progress.nickname.ifBlank { "Jugador" }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = ChessVoiceColors.AccentCyan,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "${progress.city}, ${progress.countryCode} · $completedTasks/$totalTasks listas · $inProgressTasks en curso",
                            fontSize = 10.sp,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenProfileEditor,
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.85f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = ChessVoiceColors.AccentGoldSoft.copy(alpha = 0.45f),
                        contentColor = ChessVoiceColors.AccentGold
                    ),
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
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

@Composable
private fun DinoRuleChip(
    iconTint: Color,
    isHeart: Boolean,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = if (isHeart) Icons.Default.Favorite else Icons.Default.CheckCircle,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = text,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            color = ChessVoiceColors.TextSecondary,
            maxLines = 1
        )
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
                modifier = Modifier
                    .size(18.dp)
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
        color = if (selected) ChessVoiceColors.AccentCyan.copy(alpha = 0.16f) else ChessVoiceColors.Surface.copy(alpha = 0.72f),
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
            color = if (selected) ChessVoiceColors.TextPrimary else ChessVoiceColors.TextSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/**
 * Tarjeta destacada "CONTINUAR ÚLTIMA TAREA" con borde dorado, porcentaje y botón directo "Jugar".
 */
@Composable
internal fun DinoContinueTaskCard(
    task: DinoTaskIndexEntry,
    record: DinoTaskRecord,
    formattedBestTime: String,
    onStartTask: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val total = record.totalCount.coerceAtLeast(task.exerciseCount).coerceAtLeast(1)
    val done = record.completedCount.coerceIn(0, total)
    val percent = computeDinoTaskPercent(done, total)
    val targetFraction = done.toFloat() / total.toFloat()
    val progressDuration = rememberMotionDuration(MotionTokens.SLOW_MS)
    val animFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = progressDuration, easing = FastOutSlowInEasing),
        label = "dinoContinueProgress"
    )
    val barBrush = Brush.horizontalGradient(
        colors = listOf(ChessVoiceColors.AccentCyan, ChessVoiceColors.AccentGold)
    )

    Column(modifier = modifier.fillMaxWidth()) {
        // Etiqueta superior tipo pestaña dorada
        Surface(
            color = ChessVoiceColors.AccentGold,
            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomEnd = 4.dp, bottomStart = 2.dp),
            modifier = Modifier.padding(start = 10.dp)
        ) {
            Text(
                text = "CONTINUAR ÚLTIMA TAREA",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp,
                color = Color(0xFF1A1E20),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        Surface(
            color = Color.Transparent,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.verticalGradient(
                        listOf(
                            ChessVoiceColors.AccentGold.copy(alpha = 0.16f),
                            ChessVoiceColors.Surface.copy(alpha = 0.94f)
                        )
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
                .border(1.5.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
                .clickable(onClick = onStartTask)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$done / $total ejercicios completados",
                            fontSize = 11.sp,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenLeaderboard),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = "Ranking",
                            tint = ChessVoiceColors.AccentGold,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                // Barra degradada + porcentaje
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(ChessVoiceColors.SurfaceElevated)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animFraction.coerceIn(0f, 1f))
                                .height(7.dp)
                                .background(barBrush, RoundedCornerShape(4.dp))
                        )
                    }
                    Text(
                        text = "$percent%",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary
                    )
                }

                // Mejor marca + CTA Jugar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Mejor: $done/$total · ${record.livesLeft} vidas · $formattedBestTime",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = ChessVoiceColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Button(
                        onClick = onStartTask,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChessVoiceColors.AccentCyan,
                            contentColor = Color(0xFF0A1920)
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Jugar", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Tarjeta premium de estrategia (`AUT-35`): contraste reforzado en "En curso",
 * atenuación y trofeo neutro en "Pendiente", barra degradada y CTA claro "Jugar".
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
    isHighlighted: Boolean = false
) {
    val status = resolveDinoTaskVisualStatus(best, task.exerciseCount)
    val isPending = status == DinoTaskVisualStatus.PENDING
    val isCompleted = status == DinoTaskVisualStatus.COMPLETED
    val isInProgress = status == DinoTaskVisualStatus.IN_PROGRESS

    val total = (best?.totalCount ?: task.exerciseCount).coerceAtLeast(task.exerciseCount).coerceAtLeast(1)
    val done = (best?.completedCount ?: 0).coerceIn(0, total)
    val targetFraction = done.toFloat() / total.toFloat()
    val progressDuration = rememberMotionDuration(MotionTokens.SLOW_MS)
    val animFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = progressDuration, easing = FastOutSlowInEasing),
        label = "dinoTaskProgress"
    )

    val borderColor = when {
        isHighlighted && isInProgress -> ChessVoiceColors.AccentCyan
        isCompleted -> ChessVoiceColors.AccentGold.copy(alpha = 0.82f)
        isInProgress -> ChessVoiceColors.AccentCyan.copy(alpha = 0.72f)
        else -> ChessVoiceColors.Divider.copy(alpha = 0.58f)
    }
    val borderWidth = if (isHighlighted && isInProgress) 1.5.dp else 1.dp

    val cardBg = when {
        isHighlighted && isInProgress -> ChessVoiceColors.AccentCyan.copy(alpha = 0.10f)
        isCompleted -> ChessVoiceColors.AccentGold.copy(alpha = 0.08f)
        isInProgress -> ChessVoiceColors.Surface
        else -> ChessVoiceColors.Surface.copy(alpha = 0.62f)
    }

    val badgeBg = when (status) {
        DinoTaskVisualStatus.COMPLETED -> ChessVoiceColors.AccentGoldSoft
        DinoTaskVisualStatus.IN_PROGRESS -> ChessVoiceColors.AccentBlueSoft
        DinoTaskVisualStatus.PENDING -> ChessVoiceColors.SurfaceElevated.copy(alpha = 0.6f)
    }
    val badgeFg = when (status) {
        DinoTaskVisualStatus.COMPLETED -> ChessVoiceColors.AccentGold
        DinoTaskVisualStatus.IN_PROGRESS -> ChessVoiceColors.AccentCyan
        DinoTaskVisualStatus.PENDING -> ChessVoiceColors.TextSecondary.copy(alpha = 0.7f)
    }
    val trophyTint = when (status) {
        DinoTaskVisualStatus.COMPLETED, DinoTaskVisualStatus.IN_PROGRESS -> ChessVoiceColors.AccentGold
        DinoTaskVisualStatus.PENDING -> ChessVoiceColors.TextSecondary.copy(alpha = 0.42f)
    }
    val barBrush = when (status) {
        DinoTaskVisualStatus.COMPLETED -> SolidColor(ChessVoiceColors.AccentGold)
        DinoTaskVisualStatus.IN_PROGRESS -> Brush.horizontalGradient(
            listOf(ChessVoiceColors.AccentCyan, ChessVoiceColors.AccentGold)
        )
        DinoTaskVisualStatus.PENDING -> SolidColor(ChessVoiceColors.Divider)
    }

    AnimatedListCard(index = index, modifier = modifier) {
        Surface(
            color = cardBg,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (isPending) 0.78f else 1f)
                .border(borderWidth, borderColor, RoundedCornerShape(14.dp))
                .clickable(onClick = onStartTask)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Cabecera: Título + Trofeo (ranking) + Badge numérico #01..
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isPending) FontWeight.Medium else FontWeight.Bold,
                            color = if (isPending) ChessVoiceColors.TextPrimary.copy(alpha = 0.82f) else ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${task.category} · ${task.exerciseCount} ejercicios",
                            fontSize = 10.5.sp,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenLeaderboard),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = "Ranking",
                            tint = trophyTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = badgeFg.copy(alpha = if (isPending) 0.25f else 0.45f),
                            shape = RoundedCornerShape(7.dp)
                        )
                    ) {
                        Text(
                            text = "#%02d".format(index + 1),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // Barra de progreso degradada + contador done/total
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(ChessVoiceColors.SurfaceElevated)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animFraction.coerceIn(0f, 1f))
                                .height(6.dp)
                                .background(barBrush, RoundedCornerShape(3.dp))
                        )
                    }
                    if (!isPending) {
                        Text(
                            text = "$done/$total",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary
                        )
                    }
                }

                // Pie: Mejor marca / estado + CTA "Jugar"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (best != null && done > 0) {
                            "Mejor: $done/$total · ${best.livesLeft} vidas · $formattedBestTime"
                        } else {
                            "0 / $total completados"
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        color = if (isCompleted) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    if (isHighlighted && isInProgress) {
                        Button(
                            onClick = onStartTask,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ChessVoiceColors.AccentCyan,
                                contentColor = Color(0xFF0A1920)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 3.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("Jugar", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                    } else if (!isPending) {
                        Surface(
                            color = if (isCompleted) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.AccentCyan.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .border(
                                    width = 1.dp,
                                    color = if (isCompleted) ChessVoiceColors.AccentGold.copy(alpha = 0.65f) else ChessVoiceColors.AccentCyan.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable(onClick = onStartTask)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = if (isCompleted) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentCyan,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Jugar",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCompleted) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentCyan,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Jugar ›",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = ChessVoiceColors.TextSecondary.copy(alpha = 0.72f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
