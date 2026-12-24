package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.TacticsUiState
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.TacticsDifficulty
import com.chessvoice.core.voice.VoicePipelineState

/**
 * Pantalla activa de resolución de tácticas con diseño limpio estilo Lichess Mobile:
 * - Tablero edge-to-edge con arrastre, toque, animación y coronación inline.
 * - Validación por voz en español o tablero táctil, pistas progresivas en 3 niveles.
 */
@Composable
fun TacticsScreen(
    tacticsState: TacticsUiState,
    voiceState: VoiceBridgeState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onSelectDifficulty: (TacticsDifficulty?) -> Unit,
    onSquareClick: (Square) -> Unit,
    onMoveDrag: (Square, Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onMicClick: () -> Unit,
    onHintClick: () -> Unit,
    onRepeatClick: () -> Unit,
    onResetClick: () -> Unit,
    onNextClick: () -> Unit
) {
    val palette = preferences.toBoardPalette()
    val isListening = voiceState.pipelineState == VoicePipelineState.LISTENING_USER
    val puzzle = tacticsState.currentPuzzle
    val sideLabel = if (tacticsState.board.sideToMove == ChessColor.WHITE) "Juegan Blancas" else "Juegan Negras"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        // Cabecera compacta
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "#${tacticsState.puzzleIndex + 1}/${tacticsState.totalInFilter} · ${puzzle.title}",
                    style = MaterialTheme.typography.titleLarge,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$sideLabel · ${puzzle.theme}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(
                        "${tacticsState.progress.tacticalRating}",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.AccentGold
                    )
                    Text(" · ", color = ChessVoiceColors.TextSecondary)
                    Text(
                        "🔥${tacticsState.progress.currentStreak}",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.AccentEmerald
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Filtros de dificultad
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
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

            // Tablero edge-to-edge con arrastre + toque + animación + coronación inline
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
                edgeToEdge = true,
                pendingPromotionMoves = tacticsState.pendingPromotionMoves,
                onPromotionSelected = onPromotionSelected,
                onDismissPromotion = onDismissPromotion,
                onMoveDrag = onMoveDrag,
                onSquareClick = onSquareClick
            )

            // Retroalimentación clara
            Surface(
                color = when {
                    tacticsState.solvedCurrent -> ChessVoiceColors.AccentEmeraldSoft
                    tacticsState.isErrorFeedback -> ChessVoiceColors.ErrorCoral.copy(alpha = 0.16f)
                    else -> ChessVoiceColors.Surface
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = tacticsState.feedbackMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        tacticsState.solvedCurrent -> ChessVoiceColors.AccentEmerald
                        tacticsState.isErrorFeedback -> ChessVoiceColors.ErrorCoral
                        else -> ChessVoiceColors.TextPrimary
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }

            // Controles principales: Responder por voz + Pista
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onMicClick,
                    modifier = Modifier.weight(1.25f).height(46.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isListening) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentBlue
                    )
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isListening) "Escuchando…" else "Responder por voz",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                Button(
                    onClick = onHintClick,
                    enabled = !tacticsState.solvedCurrent,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.Surface)
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Pista (${tacticsState.hintLevel}/3)", color = ChessVoiceColors.TextPrimary, fontSize = 13.sp)
                }
            }

            // Acciones secundarias: Repetir / Reintentar / Siguiente
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onRepeatClick,
                    modifier = Modifier.weight(1f).height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Repetir", fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onResetClick,
                    modifier = Modifier.weight(1f).height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Volver a empezar", fontSize = 10.sp, maxLines = 1)
                }
                Button(
                    onClick = onNextClick,
                    modifier = Modifier.weight(1.05f).height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (tacticsState.solvedCurrent) ChessVoiceColors.AccentEmerald else ChessVoiceColors.SurfaceElevated
                    )
                ) {
                    Text(
                        "Siguiente",
                        fontSize = 12.sp,
                        maxLines = 1,
                        fontWeight = FontWeight.SemiBold,
                        color = if (tacticsState.solvedCurrent) Color.White else ChessVoiceColors.TextPrimary
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = if (tacticsState.solvedCurrent) Color.White else ChessVoiceColors.TextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
