package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.TacticsUiState
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.components.PromotionPickerDialog
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.TacticsDifficulty
import com.chessvoice.core.voice.VoicePipelineState

@Composable
fun TacticsScreen(
    tacticsState: TacticsUiState,
    voiceState: VoiceBridgeState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onSelectDifficulty: (TacticsDifficulty?) -> Unit,
    onSquareClick: (Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onMicClick: () -> Unit,
    onHintClick: () -> Unit,
    onRepeatClick: () -> Unit,
    onResetClick: () -> Unit,
    onNextClick: () -> Unit
) {
    val palette = preferences.boardTheme.toBoardPalette()
    val isListening = voiceState.pipelineState == VoicePipelineState.LISTENING_USER
    val puzzle = tacticsState.currentPuzzle
    val sideLabel = if (tacticsState.board.sideToMove == ChessColor.WHITE) "Juegan Blancas" else "Juegan Negras"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Cabecera
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Text("Tácticas", style = MaterialTheme.typography.headlineSmall, color = ChessVoiceColors.TextPrimary, modifier = Modifier.weight(1f))
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${tacticsState.progress.tacticalRating} Elo",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.AccentGold,
                        fontWeight = FontWeight.Bold
                    )
                    Text(" · ", color = ChessVoiceColors.TextSecondary)
                    Text(
                        "Racha ${tacticsState.progress.currentStreak}",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.AccentEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Chips de dificultad progresiva
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = tacticsState.selectedDifficulty == null,
                onClick = { onSelectDifficulty(null) },
                label = { Text("Progresivo", fontSize = 12.sp) }
            )
            for (diff in TacticsDifficulty.entries) {
                FilterChip(
                    selected = tacticsState.selectedDifficulty == diff,
                    onClick = { onSelectDifficulty(diff) },
                    label = { Text(diff.displayName, fontSize = 12.sp) }
                )
            }
        }

        // Info del reto actual
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "#${tacticsState.puzzleIndex + 1}/${tacticsState.totalInFilter}",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = ChessVoiceColors.AccentGold
            )
            Text(
                text = puzzle.title,
                style = MaterialTheme.typography.titleMedium,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                color = ChessVoiceColors.AccentGoldSoft,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            ) {
                Text(
                    text = "$sideLabel · ${puzzle.theme}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.AccentGold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            if (tacticsState.solvedCurrent) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Resuelto", tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(22.dp))
            }
        }

        // Tablero táctico al máximo ancho
        ChessBoardView(
            board = tacticsState.board,
            palette = palette,
            pieceSet = preferences.pieceSet,
            flipped = tacticsState.flipped,
            selectedSquare = tacticsState.selectedSquare,
            legalTargets = tacticsState.legalTargets,
            lastMove = tacticsState.lastMove,
            hintFromSquare = tacticsState.hintFromSquare,
            hintToSquare = tacticsState.hintToSquare,
            showCoordinates = preferences.showCoordinates,
            showLegalHints = preferences.showLegalMoveHints,
            enabled = !tacticsState.solvedCurrent,
            onSquareClick = onSquareClick
        )

        // Banner de guía táctica / resultado
        val displayMsg = if (voiceState.partialTranscript.isNotBlank()) {
            "Escuchando: «${voiceState.partialTranscript}»"
        } else {
            tacticsState.feedbackMessage
        }
        Surface(
            color = when {
                tacticsState.solvedCurrent -> ChessVoiceColors.AccentEmeraldSoft
                tacticsState.isErrorFeedback -> ChessVoiceColors.ErrorCoral.copy(alpha = 0.16f)
                else -> ChessVoiceColors.Surface
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    when {
                        tacticsState.solvedCurrent -> ChessVoiceColors.AccentEmerald
                        tacticsState.isErrorFeedback -> ChessVoiceColors.ErrorCoral
                        else -> ChessVoiceColors.Divider
                    },
                    RoundedCornerShape(14.dp)
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Lightbulb, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(displayMsg, style = MaterialTheme.typography.bodySmall, color = ChessVoiceColors.TextPrimary)
            }
        }

        // Botón grande Responder por voz + Pista (n/3)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onMicClick,
                enabled = !tacticsState.solvedCurrent,
                modifier = Modifier
                    .weight(1.3f)
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicOff,
                    contentDescription = "Hablar jugada",
                    tint = ChessVoiceColors.OnEmerald,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isListening) "Escuchando…" else "Responder por voz",
                    color = ChessVoiceColors.OnEmerald,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onHintClick,
                enabled = !tacticsState.solvedCurrent,
                modifier = Modifier
                    .weight(0.9f)
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold)
            ) {
                Icon(Icons.Default.Lightbulb, contentDescription = "Pista", tint = ChessVoiceColors.OnGold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Pista (${tacticsState.hintLevel}/3)", color = ChessVoiceColors.OnGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        // 3 botones inferiores cómodos
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onRepeatClick,
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Repetir", fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = onResetClick,
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reintentar", fontSize = 12.sp)
            }
            Button(
                onClick = onNextClick,
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (tacticsState.solvedCurrent) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceHighlight
                )
            ) {
                Text(
                    "Siguiente",
                    fontSize = 12.sp,
                    color = if (tacticsState.solvedCurrent) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    Icons.AutoMirrored.Filled.NavigateNext,
                    contentDescription = null,
                    tint = if (tacticsState.solvedCurrent) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    if (tacticsState.pendingPromotionMoves.isNotEmpty()) {
        PromotionPickerDialog(
            color = tacticsState.board.sideToMove,
            pieceSet = preferences.pieceSet,
            onSelect = onPromotionSelected,
            onDismiss = onDismissPromotion
        )
    }
}
