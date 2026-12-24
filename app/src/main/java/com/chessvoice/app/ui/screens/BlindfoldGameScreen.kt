package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.ClockUiState
import com.chessvoice.app.ui.GameUiState
import com.chessvoice.app.ui.components.BackgroundContinuityCard
import com.chessvoice.app.ui.components.KeepScreenOnEffect
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.components.NewGameProtectionDialog
import com.chessvoice.app.ui.components.OpponentPortrait
import com.chessvoice.app.ui.components.VoiceDisplayPhase
import com.chessvoice.app.ui.components.resolveVoiceDisplayPhase
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.Move
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.voice.ChessMoveSpeechFormatter
import com.chessvoice.core.voice.VoiceInputMode
import com.chessvoice.core.voice.VoiceRuntimeDiagnostics
import kotlinx.coroutines.flow.StateFlow

/**
 * Modalidad independiente de entrenamiento A CIEGAS (AUT-CHESSVOICE-12 Sección 6):
 * - NUNCA muestra el tablero durante el entrenamiento a ciegas.
 * - Prioriza confirmación hablada dual, control total por voz y comandos naturales.
 * - Muestra métricas separadas de errores de ajedrez (jugadas ilegales) vs. errores de reconocimiento.
 */
@Composable
fun BlindfoldGameScreen(
    gameState: GameUiState,
    clockStateFlow: StateFlow<ClockUiState>,
    voiceState: VoiceBridgeState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onRestartSameConfig: () -> Unit,
    onOpenNewSetup: () -> Unit,
    onToggleShowPosition: () -> Unit,
    onToggleBackgroundContinuity: (Boolean) -> Unit,
    isBatteryUnrestricted: Boolean,
    oemBatteryGuidance: String,
    runtimeDiagnosticsFlow: StateFlow<VoiceRuntimeDiagnostics>? = null,
    onOpenBatterySettings: () -> Unit,
    onMicClick: () -> Unit,
    onToggleContinuousVoice: () -> Unit,
    onRepeatLastMove: () -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onPauseOrResume: () -> Unit,
    onConfirmPending: () -> Unit,
    onCancelPending: () -> Unit,
    onResolveAmbiguous: (Move) -> Unit
) {
    var showNewGameDialog by remember { mutableStateOf(false) }
    val phase = resolveVoiceDisplayPhase(
        pipelineState = voiceState.pipelineState,
        engineThinking = gameState.engineThinking
    )
    val isContinuous = voiceState.inputMode == VoiceInputMode.AUTO_ON_USER_TURN
    val moveNumber = (gameState.moveHistorySan.size / 2) + 1
    KeepScreenOnEffect()
    val phaseAccent = when {
        gameState.isGamePaused -> ChessVoiceColors.AccentGold
        phase == VoiceDisplayPhase.PREPARING -> ChessVoiceColors.AccentGold
        phase == VoiceDisplayPhase.LISTENING -> ChessVoiceColors.AccentEmerald
        phase == VoiceDisplayPhase.THINKING -> ChessVoiceColors.AccentGold
        phase == VoiceDisplayPhase.SPEAKING -> ChessVoiceColors.AccentCyan
        else -> ChessVoiceColors.AccentBlue
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        // Cabecera limpia sin tablero
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Icon(
                imageVector = Icons.Default.VisibilityOff,
                contentDescription = null,
                tint = ChessVoiceColors.AccentGold,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Partida a ciegas",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChessVoiceColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                val oppTier = gameState.difficultyTier
                Text(
                    text = "Contra ${oppTier.avatarName} · Jugada $moveNumber · Sin tablero",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (gameState.timeControlEnabled) {
                IsolatedBlindfoldClockBadge(
                    clockStateFlow = clockStateFlow,
                    userColor = gameState.userColor
                )
            }
            IconButton(onClick = { showNewGameDialog = true }) {
                Icon(Icons.Default.Refresh, contentDescription = "Volver a empezar", tint = ChessVoiceColors.AccentEmerald)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Tarjeta de rival y última comunicación hablada (cero tablero visual)
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OpponentPortrait(
                        profile = gameState.personality,
                        size = 64.dp,
                        circular = true,
                        highlighted = true
                    )
                    val oppTier = gameState.difficultyTier
                    Text(
                        text = "${oppTier.avatarName} · ${oppTier.displayLabel}",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChessVoiceColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = gameState.lastMachineMoveAnnouncement.ifBlank {
                            if (gameState.moveHistorySan.isEmpty()) {
                                "Entrenamiento mental sin tablero. Dicta tu primera jugada en voz alta."
                            } else {
                                gameState.lastSpokenAnnouncement
                            }
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = ChessVoiceColors.AccentEmerald,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold
                    )
                    if (gameState.feedbackBanner.isNotBlank()) {
                        Text(
                            text = gameState.feedbackBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (gameState.isFeedbackError) ChessVoiceColors.ErrorCoral else ChessVoiceColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (voiceState.partialTranscript.isNotBlank()) {
                        Text(
                            text = "Escuchando: «${voiceState.partialTranscript}»",
                            style = MaterialTheme.typography.labelMedium,
                            color = ChessVoiceColors.AccentCyan
                        )
                    }
                }
            }

            // Confirmación pendiente (confusión fonética, ambigüedad o abandono)
            if (gameState.pendingConfirmationPrompt != null) {
                Surface(
                    color = ChessVoiceColors.AccentBlueSoft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.AccentBlue, RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = gameState.pendingConfirmationPrompt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ChessVoiceColors.TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                        if (gameState.ambiguousCandidates.size >= 2) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (cand in gameState.ambiguousCandidates.take(2)) {
                                    Button(
                                        onClick = { onResolveAmbiguous(cand) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            ChessMoveSpeechFormatter.formatDisambiguationChipLabel(gameState.board, cand),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onConfirmPending,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Confirmar (Sí)", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onCancelPending,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Corregir (No)", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Botón ergonómico de micrófono central
            Box(
                modifier = Modifier
                    .size(108.dp)
                    .clip(CircleShape)
                    .background(phaseAccent.copy(alpha = 0.16f))
                    .border(2.5.dp, phaseAccent, CircleShape)
                    .clickable(onClick = onMicClick),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (phase == VoiceDisplayPhase.DISABLED || gameState.isGamePaused) {
                            Icons.Default.MicOff
                        } else {
                            Icons.Default.Mic
                        },
                        contentDescription = "Micrófono",
                        tint = phaseAccent,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = when {
                            gameState.isGamePaused -> "En pausa"
                            phase == VoiceDisplayPhase.PREPARING -> "Preparando…"
                            phase == VoiceDisplayPhase.LISTENING -> "Escuchando"
                            phase == VoiceDisplayPhase.THINKING -> "Pensando"
                            phase == VoiceDisplayPhase.SPEAKING -> "Hablando"
                            else -> "Hablar"
                        },
                        color = phaseAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Contadores separados: Errores de ajedrez vs Errores de reconocimiento (Sección 6)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BlindfoldStatPill(
                    label = "Errores de ajedrez",
                    value = gameState.sessionChessErrors.toString(),
                    accent = ChessVoiceColors.AccentGold,
                    modifier = Modifier.weight(1f)
                )
                BlindfoldStatPill(
                    label = "Errores de voz",
                    value = gameState.sessionRecognitionErrors.toString(),
                    accent = ChessVoiceColors.AccentCyan,
                    modifier = Modifier.weight(1f)
                )
                BlindfoldStatPill(
                    label = "Aprendizajes",
                    value = gameState.learnedCorrectionsCount.toString(),
                    accent = ChessVoiceColors.AccentEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            // Consulta opcional «Ver posición» / «Ocultar posición» (oculta por defecto, solo lectura)
            Surface(
                color = ChessVoiceColors.Surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleShowPosition)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (gameState.showPositionOverlay) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            tint = ChessVoiceColors.AccentGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (gameState.showPositionOverlay) "Ocultar posición" else "Ver posición",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ChessVoiceColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (gameState.showPositionOverlay) "Solo lectura" else "Oculto por defecto",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                    if (gameState.showPositionOverlay) {
                        ChessBoardView(
                            board = gameState.board,
                            palette = preferences.toBoardPalette(),
                            pieceSet = preferences.pieceSet,
                            flipped = gameState.flipped,
                            selectedSquare = null,
                            legalTargets = emptySet(),
                            lastMove = gameState.lastMove,
                            showCoordinates = preferences.showCoordinates,
                            showLegalHints = false,
                            enabled = false,
                            edgeToEdge = false,
                            onSquareClick = {},
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }

            // Acciones rápidas de voz (adaptadas a pantallas pequeñas)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val compactPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                OutlinedButton(
                    onClick = onRepeatLastMove,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Repetir", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onUndo,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Retrocede", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onPauseOrResume,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Icon(
                        if (gameState.isGamePaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(if (gameState.isGamePaused) "Seguir" else "Pausa", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val compactPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                OutlinedButton(
                    onClick = onToggleContinuousVoice,
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Text(if (isContinuous) "Continua: SÍ" else "Modo manual", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onHint,
                    modifier = Modifier.weight(0.8f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Pista", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { showNewGameDialog = true },
                    modifier = Modifier.weight(1.3f),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = compactPadding
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Volver a empezar", fontSize = 10.sp, maxLines = 1, softWrap = false)
                }
            }

            // Continuidad opcional con pantalla apagada / minimizada
            BackgroundContinuityCard(
                enabled = gameState.backgroundContinuityActive,
                gameOver = gameState.isGameOver,
                isBatteryUnrestricted = isBatteryUnrestricted,
                oemBatteryGuidance = oemBatteryGuidance,
                runtimeDiagnosticsFlow = runtimeDiagnosticsFlow,
                onToggle = onToggleBackgroundContinuity,
                onOpenBatterySettings = onOpenBatterySettings
            )

            Text(
                text = "Comandos: «Retrocede», «Atrás», «Repite la jugada», «Ver posición», «Ocultar posición», «Pausa», «Continúa», «Nueva partida», «Abandonar partida».",
                style = MaterialTheme.typography.labelSmall,
                color = ChessVoiceColors.TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }

    if (showNewGameDialog) {
        NewGameProtectionDialog(
            gameState = gameState,
            onDismiss = { showNewGameDialog = false },
            onRestartSameConfig = onRestartSameConfig,
            onChangeSetup = onOpenNewSetup
        )
    }
}

@Composable
private fun BlindfoldStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Text(
                text = label,
                color = ChessVoiceColors.TextSecondary,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun IsolatedBlindfoldClockBadge(
    clockStateFlow: StateFlow<ClockUiState>,
    userColor: com.chessvoice.core.chess.Color
) {
    val clockState by clockStateFlow.collectAsState()
    val myMs = if (userColor == com.chessvoice.core.chess.Color.WHITE) {
        clockState.whiteRemainingMs
    } else {
        clockState.blackRemainingMs
    }
    val sec = (myMs / 1000L).coerceAtLeast(0L)
    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = "%02d:%02d".format(sec / 60L, sec % 60L),
            color = ChessVoiceColors.TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
