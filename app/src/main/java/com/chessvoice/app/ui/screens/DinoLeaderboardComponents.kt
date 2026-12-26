package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.components.AnimatedListCard
import com.chessvoice.app.ui.components.motionSizeTransition
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.DinoLeaderboardEntry
import com.chessvoice.core.data.DinoLeaderboardGuards
import com.chessvoice.core.data.DinoRankingScope
import com.chessvoice.core.data.DinoScoreSubmitResult
import com.chessvoice.core.data.DinoTacticsProgressState
import com.chessvoice.core.data.DinoTaskRecord
import com.chessvoice.core.data.PlayerProfileState

/**
 * Componentes visuales refinados del Ranking Top 100 (`AUT-39-LEADERBOARD-PERSISTENCE-AND-POLISH`).
 */
internal fun isCurrentLeaderboardPlayer(
    entry: DinoLeaderboardEntry,
    progress: DinoTacticsProgressState
): Boolean =
    (entry.playerId.isNotBlank() && entry.playerId == progress.playerId) ||
        (entry.playerId.isBlank() && entry.nickname.equals(progress.nickname, ignoreCase = true))

internal fun extractCategoryBadgeLabel(rawCategory: String): String {
    val clean = rawCategory.trim()
    if (clean.isEmpty()) return ""
    if (clean.equals("Libre", ignoreCase = true)) return "Open"
    val subMatch = Regex("(?i)sub[-\\s]?(\\d{1,2})").find(clean)
    if (subMatch != null) return "Sub-${subMatch.groupValues[1]}"
    return if (clean.length <= 10) clean else clean.take(9).trimEnd() + "…"
}

@Composable
internal fun resolveCategoryBadgeColor(badgeLabel: String): Color = when {
    badgeLabel.equals("Sub-8", ignoreCase = true) || badgeLabel.equals("Sub-10", ignoreCase = true) -> ChessVoiceColors.AccentCyan
    badgeLabel.equals("Sub-12", ignoreCase = true) -> ChessVoiceColors.AccentEmerald
    badgeLabel.equals("Sub-14", ignoreCase = true) -> Color(0xFFB388FF)
    badgeLabel.startsWith("Sub-", ignoreCase = true) -> ChessVoiceColors.AccentGold
    else -> ChessVoiceColors.AccentBlue
}

@Composable
internal fun DinoLeaderboardScopeTabs(
    selectedScope: DinoRankingScope,
    cityLabel: String,
    countryCode: String,
    onSelectScope: (DinoRankingScope) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .motionSizeTransition(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DinoRankingScope.entries.forEach { s ->
            val selected = selectedScope == s
            val label = when (s) {
                DinoRankingScope.LOCAL -> "Local"
                DinoRankingScope.CITY -> "Ciudad ($cityLabel)"
                DinoRankingScope.COUNTRY -> "País ($countryCode)"
                DinoRankingScope.GLOBAL -> "Mundial"
            }
            Surface(
                color = if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.Surface,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) ChessVoiceColors.AccentGold else ChessVoiceColors.Divider,
                        shape = RoundedCornerShape(999.dp)
                    )
                    .clickable { onSelectScope(s) }
            ) {
                Text(
                    text = label,
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (selected) Color(0xFF1F1600) else ChessVoiceColors.TextSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
internal fun DinoBestMarkCard(
    localBest: DinoTaskRecord,
    formattedTime: String,
    lastSubmit: DinoScoreSubmitResult?,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    listOf(
                        ChessVoiceColors.AccentBlue.copy(alpha = 0.22f),
                        ChessVoiceColors.Surface
                    )
                ),
                RoundedCornerShape(18.dp)
            )
            .border(1.2.dp, ChessVoiceColors.AccentCyan.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(ChessVoiceColors.AccentBlueSoft)
                        .border(1.2.dp, ChessVoiceColors.AccentCyan, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = localBest.nickname.trim().take(1).uppercase().ifBlank { "J" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ChessVoiceColors.AccentCyan
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tu mejor marca",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.AccentCyan
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        DinoCountryFlagBadge(countryCode = localBest.countryCode, compact = true)
                        val localTitle = PlayerProfileState.sanitizeFideTitle(localBest.fideTitle, localBest.fideId)
                        if (localTitle.isNotEmpty()) {
                            DinoFideTitleBadge(title = localTitle)
                        }
                        val localLabel = PlayerProfileState.formatFullIdentityDisplay(
                            givenNames = localBest.givenNames,
                            paternalSurname = localBest.paternalSurname,
                            maternalSurname = localBest.maternalSurname,
                            fallbackDisplayName = localBest.nickname
                        )
                        Text(
                            text = localLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    val localSub = buildList {
                        if (localBest.academy.isNotBlank() && !localBest.academy.equals(PlayerProfileState.DEFAULT_ACADEMY, ignoreCase = true)) {
                            add(localBest.academy)
                        }
                        if (localBest.city.isNotBlank()) add(localBest.city)
                    }.joinToString(" · ")
                    if (localSub.isNotEmpty()) {
                        Text(
                            text = localSub,
                            fontSize = 9.5.sp,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DinoMetricMiniChip("${localBest.completedCount}/${localBest.totalCount}", ChessVoiceColors.AccentEmerald, Modifier.weight(1f))
                DinoMetricMiniChip("${localBest.livesLeft} vidas", ChessVoiceColors.ErrorCoral, Modifier.weight(1f))
                DinoMetricMiniChip(formattedTime, ChessVoiceColors.AccentGold, Modifier.weight(1f))
            }

            if (lastSubmit != null && !lastSubmit.inAnyTop100) {
                Text(
                    text = "Fuera del Top 100 online — tu marca sigue guardada en Local.",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ChessVoiceColors.AccentGold
                )
            }
        }
    }
}

@Composable
private fun DinoMetricMiniChip(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = tint.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier.border(1.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = tint,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

@Composable
internal fun DinoPremiumPodiumCard(
    topEntries: List<DinoLeaderboardEntry>,
    formattedTime: (Long) -> String,
    modifier: Modifier = Modifier
) {
    val first = topEntries.firstOrNull { it.rank == 1 } ?: topEntries.getOrNull(0) ?: return
    val second = topEntries.firstOrNull { it.rank == 2 } ?: topEntries.getOrNull(1)
    val third = topEntries.firstOrNull { it.rank == 3 } ?: topEntries.getOrNull(2)

    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        ChessVoiceColors.AccentGold.copy(alpha = 0.14f),
                        ChessVoiceColors.Surface
                    )
                ),
                RoundedCornerShape(20.dp)
            )
            .border(1.3.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = ChessVoiceColors.AccentGold,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Podio",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ChessVoiceColors.AccentGold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                DinoPremiumPodiumStep(
                    entry = second,
                    medal = "🥈",
                    placeLabel = "2.º",
                    accent = Color(0xFFCFD8DC),
                    stepHeight = 96.dp,
                    formattedTime = formattedTime,
                    modifier = Modifier.weight(1f)
                )
                DinoPremiumPodiumStep(
                    entry = first,
                    medal = "🏆",
                    placeLabel = "1.º",
                    accent = ChessVoiceColors.AccentGold,
                    stepHeight = 118.dp,
                    formattedTime = formattedTime,
                    modifier = Modifier.weight(1.12f)
                )
                DinoPremiumPodiumStep(
                    entry = third,
                    medal = "🥉",
                    placeLabel = "3.º",
                    accent = Color(0xFFCD7F32),
                    stepHeight = 86.dp,
                    formattedTime = formattedTime,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DinoPremiumPodiumStep(
    entry: DinoLeaderboardEntry?,
    medal: String,
    placeLabel: String,
    accent: Color,
    stepHeight: Dp,
    formattedTime: (Long) -> String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(stepHeight)
            .background(
                Brush.verticalGradient(
                    listOf(
                        if (entry != null) accent.copy(alpha = 0.22f) else ChessVoiceColors.SurfaceElevated,
                        if (entry != null) accent.copy(alpha = 0.08f) else ChessVoiceColors.SurfaceElevated
                    )
                ),
                RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
            )
            .border(
                width = if (placeLabel == "1.º" && entry != null) 1.5.dp else 1.dp,
                color = if (entry != null) accent.copy(alpha = 0.72f) else ChessVoiceColors.Divider,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
            )
            .padding(horizontal = 5.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = medal, fontSize = if (placeLabel == "1.º") 22.sp else 17.sp)
        Spacer(modifier = Modifier.height(2.dp))
        if (entry != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                DinoCountryFlagBadge(countryCode = entry.countryCode, compact = true)
                if (entry.validFideTitle.isNotEmpty()) {
                    DinoFideTitleBadge(title = entry.validFideTitle)
                }
                Text(
                    text = entry.rankingLabel,
                    fontSize = if (placeLabel == "1.º") 10.sp else 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            Text(
                text = "${entry.completedCount}/${entry.totalCount} · ${entry.livesLeft}❤",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.AccentEmerald,
                maxLines = 1
            )
            Text(
                text = formattedTime(entry.elapsedMs),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1
            )
        } else {
            Text(
                text = "—",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ChessVoiceColors.TextSecondary,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
            Text(
                text = placeLabel,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.TextSecondary
            )
        }
    }
}

@Composable
internal fun DinoLeaderboardColumnsHeader(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Pos.", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextSecondary, modifier = Modifier.width(36.dp))
        Text("Jugador", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextSecondary, modifier = Modifier.weight(1f))
        Text("Pts", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ChessVoiceColors.TextSecondary, textAlign = TextAlign.End, modifier = Modifier.width(48.dp))
        Box(modifier = Modifier.width(34.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Favorite, contentDescription = "Vidas", tint = ChessVoiceColors.TextSecondary, modifier = Modifier.size(11.dp))
        }
        Box(modifier = Modifier.width(50.dp), contentAlignment = Alignment.CenterEnd) {
            Icon(Icons.Default.Timer, contentDescription = "Tiempo", tint = ChessVoiceColors.TextSecondary, modifier = Modifier.size(11.dp))
        }
    }
}

@Composable
internal fun DinoLeaderboardRowCard(
    index: Int,
    entry: DinoLeaderboardEntry,
    isCurrentPlayer: Boolean,
    formattedTime: String,
    modifier: Modifier = Modifier
) {
    val medal = when (entry.rank) {
        1 -> "🏆"
        2 -> "🥈"
        3 -> "🥉"
        else -> "#${entry.rank}"
    }
    val categoryBadge = extractCategoryBadgeLabel(entry.category)
    val badgeColor = resolveCategoryBadgeColor(categoryBadge)
    val flagEmoji = DinoLeaderboardGuards.countryFlagEmoji(entry.countryCode)
    val subParts = buildList {
        if (entry.academy.isNotBlank() && !entry.academy.equals("Independiente", ignoreCase = true)) {
            add(entry.academy)
        }
        val location = buildList {
            if (entry.city.isNotBlank()) add(entry.city)
            val cc = entry.countryCode.trim().uppercase()
            if (cc.isNotBlank()) add(cc)
        }.joinToString(" · ")
        if (location.isNotEmpty()) {
            add(if (flagEmoji.isNotEmpty()) "$flagEmoji $location" else location)
        }
    }

    AnimatedListCard(index = index, modifier = modifier) {
        Surface(
            color = if (isCurrentPlayer) ChessVoiceColors.AccentGoldSoft else ChessVoiceColors.Surface,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = if (isCurrentPlayer) 1.4.dp else 1.dp,
                    color = if (isCurrentPlayer) ChessVoiceColors.AccentGold.copy(alpha = 0.8f) else ChessVoiceColors.Divider.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = medal,
                    fontSize = if (entry.rank in 1..3) 14.sp else 11.sp,
                    fontFamily = if (entry.rank in 1..3) FontFamily.Default else FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isCurrentPlayer) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary,
                    modifier = Modifier.width(36.dp)
                )

                Column(
                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (entry.validFideTitle.isNotEmpty()) {
                            DinoFideTitleBadge(title = entry.validFideTitle)
                        }
                        Text(
                            text = entry.rankingLabel,
                            fontSize = 12.sp,
                            fontWeight = if (isCurrentPlayer) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = ChessVoiceColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (categoryBadge.isNotEmpty()) {
                            Surface(
                                color = badgeColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.border(0.8.dp, badgeColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            ) {
                                Text(
                                    text = categoryBadge,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = badgeColor,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (isCurrentPlayer) {
                            Surface(
                                color = ChessVoiceColors.AccentGold,
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = "TÚ",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF1F1600),
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    if (subParts.isNotEmpty()) {
                        Text(
                            text = subParts.joinToString(" · "),
                            fontSize = 9.5.sp,
                            color = ChessVoiceColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = "${entry.completedCount}/${entry.totalCount}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.AccentEmerald,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(48.dp)
                )
                Text(
                    text = "${entry.livesLeft}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.ErrorCoral,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(34.dp)
                )
                Text(
                    text = formattedTime,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ChessVoiceColors.AccentGold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(50.dp)
                )
            }
        }
    }
}

@Composable
internal fun DinoFideTitleBadge(
    title: String,
    modifier: Modifier = Modifier
) {
    val clean = title.trim().uppercase()
    if (clean !in PlayerProfileState.ALLOWED_FIDE_TITLES) return
    Surface(
        color = ChessVoiceColors.AccentGold,
        shape = RoundedCornerShape(4.dp),
        modifier = modifier
    ) {
        Text(
            text = clean,
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF1F1600),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}

@Composable
internal fun DinoCountryFlagBadge(
    countryCode: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val cc = countryCode.trim().uppercase()
    val flag = DinoLeaderboardGuards.countryFlagEmoji(cc)
    if (flag.isEmpty() && cc.isEmpty()) return
    val text = if (compact) {
        flag.ifEmpty { cc }
    } else {
        DinoLeaderboardGuards.formatCountryBadge(cc)
    }
    if (compact && flag.isNotEmpty()) {
        Text(
            text = text,
            fontSize = 12.sp,
            modifier = modifier
        )
    } else {
        Surface(
            color = ChessVoiceColors.SurfaceElevated,
            shape = RoundedCornerShape(6.dp),
            modifier = modifier.border(0.8.dp, ChessVoiceColors.Divider, RoundedCornerShape(6.dp))
        ) {
            Text(
                text = text,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
internal fun DinoGuestAccountNoticeCard(
    onOpenProfileEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.AccentGoldSoft,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Modo invitado",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ChessVoiceColors.AccentGold
                )
                Text(
                    text = "Configura el nombre de tu cuenta para guardar progreso y entrar al ranking.",
                    fontSize = 10.5.sp,
                    color = ChessVoiceColors.TextPrimary
                )
            }
            Surface(
                color = ChessVoiceColors.AccentBlue,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.clickable(onClick = onOpenProfileEditor)
            ) {
                Text(
                    text = "Configurar",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
internal fun DinoLeaderboardEmptyCard(
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = null,
                tint = ChessVoiceColors.TextSecondary.copy(alpha = 0.45f),
                modifier = Modifier.size(30.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = ChessVoiceColors.TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}
