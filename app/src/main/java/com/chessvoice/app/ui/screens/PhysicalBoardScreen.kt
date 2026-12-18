package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.components.Voice4StatePillRow
import com.chessvoice.app.ui.components.VoiceVisualState
import com.chessvoice.app.ui.components.resolveVoiceVisualState
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.voice.VoiceInputMode
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

@Composable
fun PhysicalBoardScreen(
    gameState: GameUiState,
    clockStateFlow: StateFlow<ClockUiState>,
    voiceState: VoiceBridgeState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onSwitchToDigitalBoard: () -> Unit,
    onMicClick: () -> Unit,
    onToggleContinuousVoice: () -> Unit,
    onRepeatLastMove: () -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onPauseVoice: () -> Unit,
    onSquareClick: (Square) -> Unit
) {
    var showVerificationBoard by remember { mutableStateOf(false) }
    val visualVoiceState = resolveVoiceVisualState(voiceState.pipelineState, gameState.engineThinking)
    val isContinuous = voiceState.inputMode == VoiceInputMode.AUTO_ON_USER_TURN
    val clock by clockStateFlow.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Barra superior: Atrás + Insignia MODO TABLERO FÍSICO + Ver digital
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Menú", tint = ChessVoiceColors.TextPrimary)
            }
            Surface(
                color = ChessVoiceColors.AccentEmeraldSoft,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.border(1.dp, ChessVoiceColors.AccentEmerald.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(ChessVoiceColors.AccentEmerald))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "MODO TABLERO FÍSICO",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.AccentEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            IconButton(onClick = onSwitchToDigitalBoard, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.GridOn, contentDescription = "Ver tablero digital", tint = ChessVoiceColors.TextPrimary)
            }
        }

        // Info rival + relojes
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${gameState.personality.personaName} · ~${gameState.personality.targetElo} Elo",
                style = MaterialTheme.typography.bodyMedium,
                color = ChessVoiceColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (gameState.timeControlEnabled) {
                val wSec = (clock.whiteRemainingMs / 1000L).coerceAtLeast(0L)
                val bSec = (clock.blackRemainingMs / 1000L).coerceAtLeast(0L)
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
                ) {
                    Text(
                        text = String.format(Locale.US, "%02d:%02d / %02d:%02d", wSec / 60, wSec % 60, bSec / 60, bSec % 60),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = ChessVoiceColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // 2. Tarjeta gigante: Última jugada de la máquina
        Card(
            colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Última jugada de la máquina",
                    style = MaterialTheme.typography.labelMedium,
                    color = ChessVoiceColors.TextSecondary
                )
                val mainAnnouncement = gameState.lastMachineMoveAnnouncement.ifBlank { "Esperando primera jugada" }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = mainAnnouncement,
                        style = MaterialTheme.typography.headlineMedium,
                        color = ChessVoiceColors.TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    if (gameState.lastMachineMoveSan.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = ChessVoiceColors.AccentGoldSoft,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.border(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        ) {
                            Text(
                                text = gameState.lastMachineMoveSan,
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = FontFamily.Monospace,
                                color = ChessVoiceColors.AccentGold,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                val turnColorText = if (gameState.userColor == ChessColor.WHITE) "blancas" else "negras"
                val fullMove = (gameState.moveHistorySan.size / 2) + 1
                Text(
                    text = if (gameState.isUserTurn) "Jugada $fullMove · Tu turno con $turnColorText" else "Turno de ${gameState.personality.personaName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ChessVoiceColors.AccentEmerald
                )

                Button(
                    onClick = onRepeatLastMove,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentGold)
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = ChessVoiceColors.OnGold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Repetir en voz alta", color = ChessVoiceColors.OnGold, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 3. Núcleo central luminoso de micrófono
        val coreColor = when (visualVoiceState) {
            VoiceVisualState.LISTENING -> ChessVoiceColors.AccentEmerald
            VoiceVisualState.THINKING -> ChessVoiceColors.AccentGold
            VoiceVisualState.SPEAKING -> ChessVoiceColors.AccentCyan
            VoiceVisualState.DISABLED -> ChessVoiceColors.SurfaceHighlight
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(116.dp)
                    .clip(CircleShape)
                    .background(coreColor.copy(alpha = 0.16f))
                    .clickable { onMicClick() }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(coreColor)
                ) {
                    Icon(
                        imageVector = if (visualVoiceState == VoiceVisualState.LISTENING) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = "Micrófono",
                        tint = if (visualVoiceState == VoiceVisualState.DISABLED) ChessVoiceColors.TextPrimary else ChessVoiceColors.OnEmerald,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
            Text(
                text = visualVoiceState.label.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.titleMedium,
                color = if (visualVoiceState == VoiceVisualState.DISABLED) ChessVoiceColors.TextSecondary else coreColor,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            val spokenPrompt = when {
                voiceState.partialTranscript.isNotBlank() -> "«${voiceState.partialTranscript}»"
                voiceState.lastFinalTranscript.isNotBlank() -> "«${voiceState.lastFinalTranscript}»"
                else -> gameState.feedbackBanner
            }
            if (spokenPrompt.isNotBlank()) {
                Text(
                    text = spokenPrompt,
                    style = MaterialTheme.typography.titleMedium,
                    color = ChessVoiceColors.TextPrimary,
                    textAlign = TextAlign.Center
                )
            }
        }

        // 4. Cuadrícula 2x2 sin cortes de los 4 estados de voz
        Voice4StatePillRow(
            activeState = visualVoiceState,
            transcriptText = "",
            compact2x2 = true
        )

        // 5. Selector grande Manual / Continua
        Surface(
            color = ChessVoiceColors.Surface,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(14.dp))
                .padding(4.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (!isContinuous) ChessVoiceColors.AccentGold else Color.Transparent)
                        .clickable { if (isContinuous) onToggleContinuousVoice() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Manual",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (!isContinuous) ChessVoiceColors.OnGold else ChessVoiceColors.TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isContinuous) ChessVoiceColors.AccentEmerald else Color.Transparent)
                        .clickable { if (!isContinuous) onToggleContinuousVoice() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Continua",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isContinuous) ChessVoiceColors.OnEmerald else ChessVoiceColors.TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 6. Tablero desplegable de comprobación física (posición real de :core-chess)
        Surface(
            color = ChessVoiceColors.Surface,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showVerificationBoard = !showVerificationBoard },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ver tablero de comprobación", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary)
                        val recentMoves = gameState.moveHistorySan.chunked(2).takeLast(4).mapIndexed { i, p ->
                            val moveNo = (gameState.moveHistorySan.chunked(2).size - gameState.moveHistorySan.chunked(2).takeLast(4).size) + i + 1
                            if (p.size == 2) "$moveNo. ${p[0]} ${p[1]}" else "$moveNo. ${p[0]}"
                        }.joinToString(" ")
                        Text(
                            text = recentMoves.ifBlank { "Posición inicial" },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                    Icon(
                        imageVector = if (showVerificationBoard) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = ChessVoiceColors.TextSecondary
                    )
                }
                if (showVerificationBoard) {
                    ChessBoardView(
                        board = gameState.board,
                        palette = preferences.boardTheme.toBoardPalette(),
                        pieceSet = preferences.pieceSet,
                        flipped = gameState.flipped,
                        selectedSquare = gameState.selectedSquare,
                        legalTargets = gameState.legalTargets,
                        lastMove = gameState.lastMove,
                        showCoordinates = preferences.showCoordinates,
                        showLegalHints = preferences.showLegalMoveHints,
                        enabled = gameState.isUserTurn,
                        onSquareClick = onSquareClick
                    )
                }
            }
        }

        // 7. 3 botones grandes de utilidad rápida
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PhysicalBottomAction(Icons.AutoMirrored.Filled.Undo, "Deshacer", false, onUndo, Modifier.weight(1f))
            PhysicalBottomAction(Icons.Default.Lightbulb, "Pista", true, onHint, Modifier.weight(1f))
            PhysicalBottomAction(Icons.Default.MicOff, "Pausar voz", false, onPauseVoice, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PhysicalBottomAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlightGold: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(14.dp))
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = label, tint = if (highlightGold) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (highlightGold) ChessVoiceColors.AccentGold else ChessVoiceColors.TextPrimary)
        }
    }
}
