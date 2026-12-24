package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.CoordinatesUiState
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.voice.VoicePipelineState

/**
 * Entrenador interactivo de coordenadas (táctil y por voz en español),
 * inspirado directamente en el módulo de coordenadas de Lichess Mobile.
 * Fundamental para dominar el juego manos libres con tablero físico.
 */
@Composable
fun CoordinatesTrainerScreen(
    state: CoordinatesUiState,
    voiceState: VoiceBridgeState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onSquareClick: (Square) -> Unit,
    onToggleSide: () -> Unit,
    onReset: () -> Unit,
    onSpeakTarget: () -> Unit,
    onMicClick: () -> Unit
) {
    val palette = preferences.toBoardPalette()
    val emptyBoard = remember { ChessBoard.initial() }
    val isListening = voiceState.pipelineState == VoicePipelineState.LISTENING_USER
    val feedbackColor = when (state.lastFeedbackCorrect) {
        true -> ChessVoiceColors.AccentEmerald.copy(alpha = 0.65f)
        false -> ChessVoiceColors.ErrorCoral.copy(alpha = 0.65f)
        null -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        // Barra superior compacta
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Entrenar coordenadas", style = MaterialTheme.typography.titleLarge, color = ChessVoiceColors.TextPrimary)
                Text(
                    text = if (state.flipped) "Perspectiva de Negras" else "Perspectiva de Blancas",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary
                )
            }
            IconButton(onClick = onToggleSide) {
                Icon(Icons.Default.FlipCameraAndroid, contentDescription = "Cambiar perspectiva", tint = ChessVoiceColors.TextPrimary)
            }
            IconButton(onClick = onReset) {
                Icon(Icons.Default.Refresh, contentDescription = "Reiniciar", tint = ChessVoiceColors.TextSecondary)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Objetivo destacado + métricas reales de sesión
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Encuentra:", style = MaterialTheme.typography.bodyMedium, color = ChessVoiceColors.TextSecondary)
                        Text(
                            text = state.targetSquare.algebraic,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.AccentBlue
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CoordMetricBadge("Aciertos", "${state.hits}/${state.attempts}", ChessVoiceColors.AccentEmerald)
                    CoordMetricBadge("Racha", "${state.currentStreak}", ChessVoiceColors.AccentGold)
                }
            }

            // Tablero edge-to-edge SIN coordenadas visibles para entrenar visión real del tablero
            ChessBoardView(
                board = emptyBoard,
                palette = palette,
                pieceSet = preferences.pieceSet,
                flipped = state.flipped,
                selectedSquare = null,
                legalTargets = emptySet(),
                lastMove = null,
                highlightSquare = state.lastFeedbackSquare,
                highlightSquareColor = feedbackColor,
                showCoordinates = false,
                showLegalHints = false,
                enabled = true,
                edgeToEdge = true,
                onSquareClick = onSquareClick
            )

            // Retroalimentación + controles de voz discretos
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
            ) {
                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = when (state.lastFeedbackCorrect) {
                        true -> ChessVoiceColors.AccentEmerald
                        false -> ChessVoiceColors.ErrorCoral
                        null -> ChessVoiceColors.TextSecondary
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onMicClick,
                    modifier = Modifier.weight(1.2f).height(46.dp),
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
                        text = if (isListening) "Escuchando…" else "Decir casilla",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                OutlinedButton(
                    onClick = onSpeakTarget,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Escuchar", fontSize = 13.sp)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun CoordMetricBadge(label: String, value: String, color: Color) {
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = color, fontSize = 14.sp)
            Text(label, style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
        }
    }
}
