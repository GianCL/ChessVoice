package com.chessvoice.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.DinosaurMatchOutcome

/**
 * Insignia limpia de resultado/candado para los **30 Dinosaurios (`AUT-94`)**.
 * **SIN estrellas**: únicamente **`Ganado`**, **`Tablas`** o **`Gana a <Anterior>`**.
 * `modifier: Modifier = Modifier` colocado primero (higiene `ModifierParameter`).
 */
@Composable
fun DinosaurOutcomeBadge(
    modifier: Modifier = Modifier,
    outcome: DinosaurMatchOutcome,
    isLocked: Boolean,
    requiredPreviousName: String = ""
) {
    when {
        isLocked -> LockedProgressPill(
            modifier = modifier,
            text = if (requiredPreviousName.isNotBlank()) {
                "Gana a $requiredPreviousName"
            } else {
                "Bloqueado"
            }
        )
        outcome == DinosaurMatchOutcome.WON -> Surface(
            color = ChessVoiceColors.AccentEmeraldSoft,
            shape = RoundedCornerShape(8.dp),
            modifier = modifier.border(1.dp, ChessVoiceColors.AccentEmerald.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = "Ganado",
                    tint = ChessVoiceColors.AccentEmerald,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "Ganado",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.AccentEmerald,
                    maxLines = 1
                )
            }
        }
        outcome == DinosaurMatchOutcome.DRAWN -> Surface(
            color = ChessVoiceColors.AccentGoldSoft,
            shape = RoundedCornerShape(8.dp),
            modifier = modifier.border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Handshake,
                    contentDescription = "Tablas",
                    tint = ChessVoiceColors.AccentGold,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "Tablas",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.AccentGold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun LockedProgressPill(
    modifier: Modifier = Modifier,
    text: String
) {
    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(8.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Bloqueado",
                tint = ChessVoiceColors.TextSecondary,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = text,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = ChessVoiceColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Aviso discreto para **Dino Tácticas** cuando el token Google expiró (`HTTP 401/403`, `AUT-94`).
 */
@Composable
fun AuthExpiredSyncBanner(
    modifier: Modifier = Modifier,
    onRevalidate: () -> Unit
) {
    Surface(
        color = ChessVoiceColors.AccentGoldSoft,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = ChessVoiceColors.AccentGold,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = "Sesión expirada. Revalida Google para sincronizar tu avance.",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = rememberBubbleClick(onRevalidate),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Spacer(modifier = Modifier.width(1.dp))
                Text(
                    text = "Revalidar",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD97706),
                    maxLines = 1
                )
            }
        }
    }
}
