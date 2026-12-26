package com.chessvoice.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.components.LocalBoardBackdropPalette
import com.chessvoice.app.ui.components.motionSizeTransition
import com.chessvoice.app.ui.components.rememberMotionDuration
import com.chessvoice.app.ui.components.resolveHarmonizedChromeColors
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.DinoTacticsMode
import com.chessvoice.core.data.DinoTacticsSessionState
import com.chessvoice.core.data.MotionTokens

internal enum class DinoSolverFeedbackKind {
    INFO,
    SUCCESS,
    ERROR
}

internal enum class DinoTimerUrgency {
    CALM,
    WARN,
    URGENT
}

internal fun resolveSolverTimerUrgency(remainingSeconds: Int): DinoTimerUrgency = when {
    remainingSeconds > 20 -> DinoTimerUrgency.CALM
    remainingSeconds > 10 -> DinoTimerUrgency.WARN
    else -> DinoTimerUrgency.URGENT
}

internal fun resolveSolverFeedbackKind(session: DinoTacticsSessionState): DinoSolverFeedbackKind {
    if (session.errorResetTriggered || (session.finished && session.livesLeft == 0)) {
        return DinoSolverFeedbackKind.ERROR
    }
    if (session.finished && session.livesLeft > 0) {
        return DinoSolverFeedbackKind.SUCCESS
    }
    val msg = session.lastFeedbackEs.trim().lowercase()
    return when {
        msg.isEmpty() -> DinoSolverFeedbackKind.INFO
        msg.startsWith("fall") || msg.startsWith("incorrect") || msg.startsWith("no es") ||
            msg.startsWith("se agot") || msg.startsWith("ups") || msg.startsWith("error") ->
            DinoSolverFeedbackKind.ERROR
        msg.startsWith("¡") || msg.startsWith("excelente") || msg.startsWith("correct") ||
            msg.startsWith("muy bien") || msg.startsWith("genial") || msg.startsWith("acert") ->
            DinoSolverFeedbackKind.SUCCESS
        else -> DinoSolverFeedbackKind.INFO
    }
}

/**
 * Extrae una consigna breve y amigable para el banner de turno (p. ej. "Mate en 1").
 */
internal fun extractShortPuzzleGoal(rawTitle: String, fallbackCategory: String): String {
    val cleaned = rawTitle
        .replace(Regex("^#?\\d+[.)\\s:-]*"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
    val mateMatch = Regex("(?i)mate\\s+en\\s+\\d+").find(cleaned)
    if (mateMatch != null) {
        return mateMatch.value.replaceFirstChar { it.uppercase() }
    }
    val base = cleaned.ifBlank { fallbackCategory.trim() }.ifBlank { "Reto táctico" }
    return if (base.length <= 24) base else base.take(23).trimEnd() + "…"
}

/**
 * Cabecera y temporizador unificados de alto contraste para la pantalla de resolución.
 */
@Composable
internal fun DinoSolverHeaderCard(
    taskTitle: String,
    session: DinoTacticsSessionState,
    formattedElapsed: String,
    formattedRemaining: String,
    onBack: () -> Unit,
    onOpenPalette: () -> Unit,
    onRestartClick: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isComp = session.mode == DinoTacticsMode.COMPETITIVE
    val urgency = resolveSolverTimerUrgency(session.exerciseRemainingSeconds)
    val animDur = rememberMotionDuration(MotionTokens.BASE_MS)
    val chrome = resolveHarmonizedChromeColors(
        baseSurface = ChessVoiceColors.Surface,
        baseBorder = ChessVoiceColors.Divider,
        baseNavBg = ChessVoiceColors.NavBarBackground,
        baseNavIndicator = ChessVoiceColors.NavIndicator,
        backdrop = LocalBoardBackdropPalette.current,
        isDark = ChessVoiceColors.current.isDark
    )
    val targetTimerColor = when (urgency) {
        DinoTimerUrgency.CALM -> ChessVoiceColors.AccentBlue
        DinoTimerUrgency.WARN -> ChessVoiceColors.AccentGold
        DinoTimerUrgency.URGENT -> ChessVoiceColors.ErrorCoral
    }
    val timerColor by animateColorAsState(
        targetValue = targetTimerColor,
        animationSpec = tween(durationMillis = animDur),
        label = "dinoSolverTimerColor"
    )
    val headerBorder = if (isComp) {
        ChessVoiceColors.AccentGold.copy(alpha = 0.50f)
    } else {
        ChessVoiceColors.AccentBlue.copy(alpha = 0.55f)
    }

    Surface(
        color = chrome.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .border(1.dp, headerBorder, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Fila 1: Volver + Título/Modo + Acciones compactas
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onBack), modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                        tint = ChessVoiceColors.TextPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = taskTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isComp) "Competitivo" else "Entrenamiento libre",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isComp) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentBlue,
                        maxLines = 1
                    )
                }
                DinoSolverActionIcon(
                    icon = Icons.Default.Palette,
                    contentDescription = "Tema de tablero",
                    tint = ChessVoiceColors.AccentGold,
                    onClick = onOpenPalette
                )
                DinoSolverActionIcon(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Reiniciar",
                    tint = ChessVoiceColors.AccentBlue,
                    onClick = onRestartClick
                )
                DinoSolverActionIcon(
                    icon = Icons.Default.EmojiEvents,
                    contentDescription = "Ranking",
                    tint = ChessVoiceColors.AccentBlue,
                    onClick = onOpenLeaderboard
                )
            }

            // Fila 2: Vidas | Ejercicio X/Y | Reloj total
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ChessVoiceColors.SurfaceElevated, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (isComp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                        for (i in 1..DinoTacticsSessionState.MAX_LIVES) {
                            Icon(
                                imageVector = if (i <= session.livesLeft) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Vida",
                                tint = if (i <= session.livesLeft) ChessVoiceColors.ErrorCoral else ChessVoiceColors.TextSecondary.copy(alpha = 0.5f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        color = ChessVoiceColors.AccentBlueSoft,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "Libre",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ChessVoiceColors.AccentBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = "Ejercicio ${session.currentIndex + 1}/${session.totalCount}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ChessVoiceColors.TextPrimary
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(14.dp))
                    Text(
                        text = formattedElapsed,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ChessVoiceColors.AccentGold
                    )
                }
            }

            // Fila 3 (solo Competitivo): cuenta regresiva de 60 s integrada
            if (isComp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(ChessVoiceColors.SurfaceElevated)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(session.exerciseTimeFraction.coerceIn(0f, 1f))
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(timerColor)
                        )
                    }
                    Surface(
                        color = timerColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.border(1.dp, timerColor.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                    ) {
                        Text(
                            text = formattedRemaining,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = timerColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DinoSolverActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = CircleShape,
        modifier = Modifier
            .size(30.dp)
            .border(1.dp, ChessVoiceColors.Divider, CircleShape)
    ) {
        IconButton(onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onClick), modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Banner de reto y turno: ficha visual clara (`Juegan Blancas` / `Juegan Negras`) + consigna corta.
 */
@Composable
internal fun DinoSolverTurnBanner(
    isWhiteTurn: Boolean,
    shortGoal: String,
    modifier: Modifier = Modifier
) {
    val accent = if (isWhiteTurn) ChessVoiceColors.AccentBlue else ChessVoiceColors.AccentGold
    val chrome = resolveHarmonizedChromeColors(
        baseSurface = ChessVoiceColors.Surface,
        baseBorder = ChessVoiceColors.Divider,
        baseNavBg = ChessVoiceColors.NavBarBackground,
        baseNavIndicator = ChessVoiceColors.NavIndicator,
        backdrop = LocalBoardBackdropPalette.current,
        isDark = ChessVoiceColors.current.isDark
    )
    Surface(
        color = chrome.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.2.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                // Ficha visual del bando en juego
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isWhiteTurn) Color.White else Color(0xFF141820))
                        .border(
                            width = 2.dp,
                            color = if (isWhiteTurn) Color(0xFF334155) else Color(0xFFE5E7EB),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isWhiteTurn) "♔" else "♚",
                        fontSize = 14.sp,
                        color = if (isWhiteTurn) Color(0xFF111827) else Color.White
                    )
                }
                Text(
                    text = if (isWhiteTurn) "Juegan Blancas" else "Juegan Negras",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1
                )
            }

            Surface(
                color = accent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            ) {
                Text(
                    text = shortGoal,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * Marco suave de 20.dp para mejorar lectura y encuadre del tablero táctico.
 */
@Composable
internal fun DinoSolverBoardFrame(
    isWhiteTurn: Boolean,
    modifier: Modifier = Modifier,
    boardPalette: com.chessvoice.app.ui.theme.BoardPalette? = null,
    content: @Composable () -> Unit
) {
    if (!com.chessvoice.app.ui.components.LocalShowBoardFrame.current) {
        Box(modifier = modifier.fillMaxWidth()) { content() }
        return
    }
    // Acompaña el halo ambiental del tema de tablero activo sin duplicar el marco exterior
    val ambientGlow = com.chessvoice.app.ui.components.LocalBoardBackdropPalette.current?.ambientGlow
        ?: boardPalette?.hintHighlight?.copy(alpha = 0.18f)
        ?: Color.Transparent
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ambientGlow.copy(alpha = (ambientGlow.alpha * 0.35f).coerceIn(0f, 0.16f)))
    ) {
        content()
    }
}

/**
 * Tarjeta inferior útil: racha actual, mejor marca, regla compacta y feedback visual claro.
 */
@Composable
internal fun DinoSolverStatusCard(
    session: DinoTacticsSessionState,
    onHintClick: () -> Unit,
    onSpeakClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val kind = resolveSolverFeedbackKind(session)
    val chrome = resolveHarmonizedChromeColors(
        baseSurface = ChessVoiceColors.Surface,
        baseBorder = ChessVoiceColors.Divider,
        baseNavBg = ChessVoiceColors.NavBarBackground,
        baseNavIndicator = ChessVoiceColors.NavIndicator,
        backdrop = LocalBoardBackdropPalette.current,
        isDark = ChessVoiceColors.current.isDark
    )
    val accent = when (kind) {
        DinoSolverFeedbackKind.SUCCESS -> ChessVoiceColors.AccentEmerald
        DinoSolverFeedbackKind.ERROR -> ChessVoiceColors.ErrorCoral
        DinoSolverFeedbackKind.INFO -> ChessVoiceColors.AccentBlue
    }
    val bannerIcon = when (kind) {
        DinoSolverFeedbackKind.SUCCESS -> Icons.Default.CheckCircle
        DinoSolverFeedbackKind.ERROR -> Icons.Default.Warning
        DinoSolverFeedbackKind.INFO -> Icons.Default.Star
    }
    val defaultPrompt = if (session.hintsAllowed) {
        "Encuentra la mejor jugada. Puedes pedir pista o escuchar a Reina."
    } else {
        "Encuentra la mejor jugada antes de que se acabe el tiempo."
    }
    val feedbackText = session.lastFeedbackEs.trim().ifBlank { defaultPrompt }

    Surface(
        color = chrome.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.2.dp, accent.copy(alpha = 0.52f), RoundedCornerShape(18.dp))
            .motionSizeTransition()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Mini fila de métricas: Racha | Máx | Regla
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DinoSolverMiniPill(
                    text = "Racha: ${session.currentIndex}",
                    tint = ChessVoiceColors.AccentGold,
                    modifier = Modifier.weight(1f)
                )
                DinoSolverMiniPill(
                    text = "Máx: ${session.completedCount}/${session.totalCount}",
                    tint = ChessVoiceColors.AccentBlue,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(999.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (session.hintsAllowed) Icons.Default.Lightbulb else Icons.Default.VisibilityOff,
                            contentDescription = null,
                            tint = if (session.hintsAllowed) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (session.hintsAllowed) "Con pistas" else "Sin pistas",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }

            // Banner visual de estado / feedback
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = bannerIcon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = feedbackText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ChessVoiceColors.TextPrimary
                    )
                }
            }

            // Ayudas (solo en Entrenamiento libre)
            if (session.hintsAllowed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onHintClick),
                        modifier = Modifier.weight(1f).height(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Lightbulb, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Pista", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onSpeakClick),
                        modifier = Modifier.weight(1f).height(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = ChessVoiceColors.AccentBlue, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Reina", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun DinoSolverMiniPill(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = tint.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier.border(1.dp, tint.copy(alpha = 0.38f), RoundedCornerShape(999.dp))
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = tint,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Tarjeta final gamificada al completar el mazo o perder las 3 vidas.
 */
@Composable
internal fun DinoSolverFinishedCard(
    session: DinoTacticsSessionState,
    formattedElapsed: String,
    onOpenLeaderboard: () -> Unit,
    onRestartTask: () -> Unit,
    modifier: Modifier = Modifier,
    isGuestMode: Boolean = false,
    onNextTask: (() -> Unit)? = null,
    nextTaskTitle: String = ""
) {
    val isComp = session.mode == DinoTacticsMode.COMPETITIVE
    val outOfLives = session.livesLeft == 0
    val accent = if (outOfLives) ChessVoiceColors.ErrorCoral else ChessVoiceColors.AccentGold
    val earnedStars = when {
        session.completedCount >= session.totalCount && session.livesLeft >= 2 -> 3
        session.completedCount * 2 >= session.totalCount.coerceAtLeast(1) -> 2
        session.completedCount > 0 -> 1
        else -> 0
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.18f), ChessVoiceColors.Surface)
                )
            )
            .border(1.5.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (outOfLives) "¡Buen intento!" else "¡Misión completada!",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ChessVoiceColors.TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (i in 1..3) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = if (i <= earnedStars) ChessVoiceColors.AccentGold else ChessVoiceColors.TextSecondary.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Text(
                text = "Puntaje: ${session.completedCount}/${session.totalCount} · Vidas: ${session.livesLeft}/${DinoTacticsSessionState.MAX_LIVES} · Tiempo: $formattedElapsed",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.TextSecondary
            )

            if (isComp) {
                Text(
                    text = if (isGuestMode) {
                        "Configura tu cuenta para guardar progreso y entrar al ranking."
                    } else {
                        "Tu marca quedó guardada en tu ranking local."
                    },
                    fontSize = 10.5.sp,
                    color = if (isGuestMode) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentBlue,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onNextTask != null) {
                Button(
                    onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onNextTask),
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    val label = if (nextTaskTitle.isNotBlank()) "Siguiente tema → $nextTaskTitle" else "Siguiente tema →"
                    Text(
                        text = label,
                        color = ChessVoiceColors.OnEmerald,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onOpenLeaderboard),
                    modifier = Modifier.weight(1f).height(36.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.SurfaceElevated),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Ver ranking", color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                }
                Button(
                    onClick = com.chessvoice.app.ui.components.rememberBubbleClick(onRestartTask),
                    modifier = Modifier.weight(1f).height(36.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Volver a jugar", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}
