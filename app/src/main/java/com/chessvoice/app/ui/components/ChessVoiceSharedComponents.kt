package com.chessvoice.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.R
import com.chessvoice.app.ui.AppScreen
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.personalities.PersonalityProfile
import com.chessvoice.core.voice.VoicePipelineState

@Composable
fun OpponentPortrait(
    profile: PersonalityProfile,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    circular: Boolean = false,
    showOnlineDot: Boolean = false,
    highlighted: Boolean = false
) {
    val tier = dinosaurTierForProfile(profile)
    val shape = if (circular) CircleShape else RoundedCornerShape(10.dp)
    val borderColor = if (highlighted) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider
    Box(modifier = modifier.size(size)) {
        DinosaurAvatar(
            tier = tier,
            size = size,
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(ChessVoiceColors.SurfaceElevated)
                .border(if (highlighted) 1.5.dp else 1.dp, borderColor, shape)
        )
        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size.value * 0.24f).dp.coerceIn(9.dp, 13.dp))
                    .clip(CircleShape)
                    .background(ChessVoiceColors.AccentEmerald)
                    .border(1.5.dp, ChessVoiceColors.Surface, CircleShape)
            )
        }
    }
}

/**
 * Emblema compacto de Chess Voice (caballo vectorial Cburnett + onda de voz discreta).
 */
@Composable
fun ChessVoiceLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val surface = ChessVoiceColors.Surface
    val divider = ChessVoiceColors.Divider
    val waveColor = ChessVoiceColors.AccentBlue
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(surface)
            .border(1.dp, divider, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.piece_wn),
                contentDescription = "Reyes del Ajedrez",
                modifier = Modifier.size(size * 0.56f)
            )
            Spacer(modifier = Modifier.width(1.dp))
            Canvas(modifier = Modifier.size(width = size * 0.22f, height = size * 0.44f)) {
                val barW = this.size.width / 5f
                val heights = floatArrayOf(0.45f, 0.95f, 0.62f)
                heights.forEachIndexed { idx, frac ->
                    val h = this.size.height * frac
                    drawRoundRect(
                        color = waveColor,
                        topLeft = Offset(idx * barW * 1.7f, (this.size.height - h) / 2f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW, barW)
                    )
                }
            }
        }
    }
}

/**
 * Título de sección compacto estilo Lichess Mobile.
 */
@Composable
fun LichessSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingActionLabel: String? = null,
    onTrailingClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Bold,
            color = ChessVoiceColors.TextPrimary
        )
        if (trailingActionLabel != null && onTrailingClick != null) {
            Text(
                text = trailingActionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = ChessVoiceColors.AccentBlue,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickableWithBubble(onClick = onTrailingClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Contenedor agrupado amigable y moderno:
 * fondo del tema activo, esquinas `18.dp` y borde suave `1.dp` para relieve sutil.
 */
@Composable
fun LichessListSection(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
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
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, chrome.border.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun LichessInsetDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 72.dp, end = 14.dp),
        thickness = 0.75.dp,
        color = ChessVoiceColors.Divider.copy(alpha = 0.65f)
    )
}

/**
 * Fila moderna y legible para niños: icono envuelto en caja redondeada translúcida (`42.dp`),
 * título `16.sp` SemiBold y descripción `13.sp` con interlineado cómodo.
 */
@Composable
fun LichessListRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    iconTint: Color = ChessVoiceColors.AccentBlue,
    trailingText: String? = null,
    showChevron: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickableWithBubble(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconTint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    lineHeight = 17.5.sp,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!trailingText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = ChessVoiceColors.TextSecondary
            )
        }
        if (showChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = ChessVoiceColors.TextSecondary.copy(alpha = 0.85f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Mosaico de estadística protagonista y legible para niños (`16.dp` radius, borde suave `1.dp`).
 */
@Composable
fun LichessStatTile(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    iconTint: Color = ChessVoiceColors.TextSecondary,
    valueColor: Color = ChessVoiceColors.TextPrimary,
    onClick: (() -> Unit)? = null
) {
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .border(1.dp, ChessVoiceColors.Divider.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickableWithBubble(onClick = onClick) else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = ChessVoiceColors.TextSecondary,
                maxLines = 1,
                softWrap = false
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(21.dp)
            )
            Text(
                text = value,
                fontSize = 18.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Los 4 estados explícitos de voz para entrenamiento con tablero digital o físico:
 * Escuchando / Pensando / Hablando / Desactivado.
 */
enum class VoiceDisplayPhase(val label: String) {
    PREPARING("Preparando mic…"),
    LISTENING("Escuchando"),
    THINKING("Pensando"),
    SPEAKING("Hablando"),
    DISABLED("Desactivado")
}

fun resolveVoiceDisplayPhase(
    pipelineState: VoicePipelineState,
    engineThinking: Boolean
): VoiceDisplayPhase = when {
    pipelineState == VoicePipelineState.PREPARING_MIC -> VoiceDisplayPhase.PREPARING
    pipelineState == VoicePipelineState.LISTENING_USER -> VoiceDisplayPhase.LISTENING
    pipelineState == VoicePipelineState.SPEAKING_TTS ||
        pipelineState == VoicePipelineState.ECHO_GUARD_COOLDOWN -> VoiceDisplayPhase.SPEAKING
    engineThinking -> VoiceDisplayPhase.THINKING
    else -> VoiceDisplayPhase.DISABLED
}

@Composable
fun Voice4StatePillRow(
    phase: VoiceDisplayPhase,
    detailText: String,
    modifier: Modifier = Modifier
) {
    val activeColor = when (phase) {
        VoiceDisplayPhase.PREPARING -> ChessVoiceColors.AccentGold
        VoiceDisplayPhase.LISTENING -> ChessVoiceColors.AccentEmerald
        VoiceDisplayPhase.THINKING -> ChessVoiceColors.AccentGold
        VoiceDisplayPhase.SPEAKING -> ChessVoiceColors.AccentCyan
        VoiceDisplayPhase.DISABLED -> ChessVoiceColors.TextSecondary
    }
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VoicePhaseDot(VoiceDisplayPhase.LISTENING, phase == VoiceDisplayPhase.LISTENING, ChessVoiceColors.AccentEmerald)
            VoicePhaseDot(VoiceDisplayPhase.THINKING, phase == VoiceDisplayPhase.THINKING, ChessVoiceColors.AccentGold)
            VoicePhaseDot(VoiceDisplayPhase.SPEAKING, phase == VoiceDisplayPhase.SPEAKING, ChessVoiceColors.AccentCyan)
            VoicePhaseDot(VoiceDisplayPhase.DISABLED, phase == VoiceDisplayPhase.DISABLED, ChessVoiceColors.TextSecondary)
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = null,
                tint = activeColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = phase.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = activeColor
            )
            if (detailText.isNotBlank()) {
                Text(
                    text = "· $detailText",
                    style = MaterialTheme.typography.bodySmall,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun VoicePhaseDot(
    target: VoiceDisplayPhase,
    active: Boolean,
    color: Color
) {
    Box(
        modifier = Modifier
            .size(if (active) 8.dp else 5.dp)
            .clip(CircleShape)
            .background(if (active) color else color.copy(alpha = 0.25f))
    )
}

/**
 * Barra de navegación inferior de 5 secciones estilo Lichess Mobile:
 * Inicio · Ejercicios · Aprender · Jugar · Más
 */
@Composable
fun ChessVoiceBottomNavBar(
    currentScreen: AppScreen,
    onNavigate: (AppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    data class NavTab(
        val screen: AppScreen,
        val label: String,
        val selectedIcon: ImageVector,
        val unselectedIcon: ImageVector,
        val isActive: (AppScreen) -> Boolean
    )

    val tabs = listOf(
        NavTab(AppScreen.MENU, "Inicio", Icons.Filled.Home, Icons.Outlined.Home) { it == AppScreen.MENU },
        NavTab(AppScreen.TACTICS_HUB, "Ejercicios", Icons.Filled.Extension, Icons.Outlined.Extension) {
            it == AppScreen.TACTICS_HUB || it == AppScreen.TACTICS
        },
        NavTab(AppScreen.LEARN, "Aprender", Icons.Filled.School, Icons.Outlined.School) {
            it == AppScreen.LEARN || it == AppScreen.COORDINATES
        },
        NavTab(AppScreen.MATCH_SETUP, "Jugar", Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports) {
            it == AppScreen.MATCH_SETUP || it == AppScreen.OPPONENTS
        },
        NavTab(AppScreen.MORE, "Más", Icons.Filled.Menu, Icons.Outlined.Menu) {
            it == AppScreen.MORE || it == AppScreen.HISTORY || it == AppScreen.STATS || it == AppScreen.SETTINGS
        }
    )

    val bubblePlayer = LocalMenuBubblePlayer.current
    val chrome = resolveHarmonizedChromeColors(
        baseSurface = ChessVoiceColors.Surface,
        baseBorder = ChessVoiceColors.Divider,
        baseNavBg = ChessVoiceColors.NavBarBackground,
        baseNavIndicator = ChessVoiceColors.NavIndicator,
        backdrop = LocalBoardBackdropPalette.current,
        isDark = ChessVoiceColors.current.isDark
    )

    Surface(
        color = chrome.navBarBackground,
        tonalElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.75.dp, color = chrome.border.copy(alpha = 0.78f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (tab in tabs) {
                    val active = tab.isActive(currentScreen)
                    val contentColor = if (active) ChessVoiceColors.TextPrimary else ChessVoiceColors.TextSecondary.copy(alpha = 0.85f)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                bubblePlayer?.playBubble()
                                onNavigate(tab.screen)
                            }
                            .padding(vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) chrome.navIndicator else Color.Transparent)
                                .padding(horizontal = 14.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (active) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = tab.label,
                            fontSize = 11.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
