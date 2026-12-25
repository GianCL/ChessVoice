package com.chessvoice.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.data.GameReplayState

/**
 * Barra compacta reutilizable para reproducir partidas desde su anotación/PGN (`AUT-32`).
 */
@Composable
fun AnnotationReplayBar(
    replayState: GameReplayState,
    onStart: () -> Unit,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onForward: () -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (replayState.isReviewing) ChessVoiceColors.AccentBlueSoft else ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .motionSizeTransition()
            .border(
                1.dp,
                if (replayState.isReviewing) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider,
                RoundedCornerShape(10.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onStart,
                enabled = replayState.canStepBack,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Inicio", modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onBack,
                enabled = replayState.canStepBack,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Anterior", modifier = Modifier.size(20.dp))
            }
            IconButton(
                onClick = onTogglePlay,
                enabled = replayState.totalPlies > 0,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = if (replayState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (replayState.isPlaying) "Pausar" else "Reproducir",
                    tint = if (replayState.totalPlies > 0) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onForward,
                enabled = replayState.canStepForward,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Siguiente", modifier = Modifier.size(20.dp))
            }
            IconButton(
                onClick = onEnd,
                enabled = replayState.canStepForward,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Default.SkipNext, contentDescription = "Final", modifier = Modifier.size(18.dp))
            }
            Text(
                text = "${replayState.currentPly}/${replayState.totalPlies}${if (replayState.isReviewing) " · PGN" else ""}",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (replayState.isReviewing) ChessVoiceColors.AccentCyan else ChessVoiceColors.TextSecondary,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
    }
}
