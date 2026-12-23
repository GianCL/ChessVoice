package com.chessvoice.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.GameUiState
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.voice.VoiceRuntimeDiagnostics
import kotlinx.coroutines.flow.StateFlow

/**
 * Diálogo unificado de «Nueva partida» para las 3 modalidades (Tablero digital, Tablero físico, A ciegas):
 * - Protege contra reinicios accidentales cuando existe una partida activa con jugadas en curso.
 * - Conserva la configuración actual como opción rápida («Misma configuración») y permite editarla («Cambiar ajustes»).
 */
@Composable
fun NewGameProtectionDialog(
    gameState: GameUiState,
    onDismiss: () -> Unit,
    onRestartSameConfig: () -> Unit,
    onChangeSetup: () -> Unit
) {
    val activeWithMoves = gameState.hasMovesInProgress
    val colorText = if (gameState.userColor == ChessColor.WHITE) "Blancas" else "Negras"
    val clockText = if (gameState.timeControlEnabled) {
        "${gameState.clockConfig.initialMinutes}+${gameState.clockConfig.incrementSeconds}"
    } else {
        "Sin reloj"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (activeWithMoves) "¿Iniciar nueva partida?" else "Nueva partida",
                style = MaterialTheme.typography.titleLarge,
                color = ChessVoiceColors.TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (activeWithMoves) {
                    Text(
                        text = "Tienes una partida en curso (${gameState.moveHistorySan.size} medias jugadas). Si reinicias ahora, se sustituirá la partida actual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ChessVoiceColors.AccentGold
                    )
                }
                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Configuración actual",
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                        val oppTier = com.chessvoice.core.engine.DifficultyLevels30.closestForElo(gameState.personality.targetElo)
                        Text(
                            text = "${oppTier.avatarName} (${oppTier.displayLabel}) · $colorText · $clockText",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ChessVoiceColors.TextPrimary
                        )
                    }
                }
                Button(
                    onClick = {
                        onDismiss()
                        onRestartSameConfig()
                    },
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Misma configuración", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onChangeSetup()
                    },
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cambiar ajustes", fontSize = 13.sp)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

/**
 * Control opcional y explícito de continuidad con pantalla apagada / minimizada
 * (exclusivo para Tablero físico y Partida a ciegas).
 */
@Composable
fun BackgroundContinuityCard(
    enabled: Boolean,
    gameOver: Boolean,
    isBatteryUnrestricted: Boolean,
    oemBatteryGuidance: String,
    runtimeDiagnosticsFlow: StateFlow<VoiceRuntimeDiagnostics>? = null,
    onToggle: (Boolean) -> Unit,
    onOpenBatterySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (enabled) ChessVoiceColors.AccentEmerald else ChessVoiceColors.Divider
    var showDiagnostics by remember { mutableStateOf(false) }
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Headphones,
                    contentDescription = null,
                    tint = if (enabled) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentBlue,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Continuar con pantalla apagada",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ChessVoiceColors.TextPrimary
                    )
                    Text(
                        text = if (enabled) {
                            "Servicio activo · Notificación con Volver, Pausar y Finalizar."
                        } else {
                            "Mantiene voz, reloj y rival activos al bloquear o minimizar."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (enabled) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary
                    )
                }
                Switch(
                    checked = enabled,
                    enabled = !gameOver,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ChessVoiceColors.AccentEmerald
                    )
                )
            }
            if (enabled && !isBatteryUnrestricted) {
                Surface(
                    color = ChessVoiceColors.AccentGoldSoft,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BatteryAlert,
                            contentDescription = null,
                            tint = ChessVoiceColors.AccentGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = oemBatteryGuidance,
                            style = MaterialTheme.typography.labelSmall,
                            color = ChessVoiceColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenBatterySettings) {
                            Text("Batería", fontSize = 11.sp, color = ChessVoiceColors.AccentGold)
                        }
                    }
                }
            }
            if (enabled && runtimeDiagnosticsFlow != null) {
                Text(
                    text = if (showDiagnostics) "Ocultar diagnóstico local de voz" else "Ver diagnóstico local de voz",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.AccentBlue,
                    modifier = Modifier
                        .clickable { showDiagnostics = !showDiagnostics }
                        .padding(vertical = 2.dp)
                )
                if (showDiagnostics) {
                    val diag by runtimeDiagnosticsFlow.collectAsState()
                    Surface(
                        color = ChessVoiceColors.SurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            val line1 = "FG:${if (diag.serviceForegroundActive) "ON" else "OFF"} · WL:${if (diag.wakeLockHeld) "ON" else "OFF"} · Mic:${if (diag.audioRecordingActive) "ON" else "OFF"} · SilencOS:${if (diag.clientSilencedByOs) "SÍ" else "NO"}"
                            val line2 = "Señal:${diag.signalHealthLabel} · PCM:${diag.pcmFramesReceived} · RMS:${diag.lastRmsDb.toInt()}dB"
                            val line3 = "Err:${diag.audioReadErrors} · Rec:${diag.recoveryAttempts} · TTSw:${diag.ttsWatchdogRecoveries} · Pant:${diag.screenStateLabel}"
                            val line4 = "Foco:${diag.audioFocusLabel} · Mot:${diag.lastRestartReason}"
                            val signalColor = if (diag.digitalSilenceDetected || diag.clientSilencedByOs) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald
                            Text(line1, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = ChessVoiceColors.TextPrimary)
                            Text(line2, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = signalColor)
                            Text(line3, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = ChessVoiceColors.TextSecondary)
                            Text(line4, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = ChessVoiceColors.TextSecondary)
                            if (diag.lastErrorSummary.isNotBlank()) {
                                Text(diag.lastErrorSummary, fontSize = 10.sp, color = ChessVoiceColors.AccentGold)
                            }
                            Text(
                                text = "Local · 0 grabaciones guardadas · 0 datos enviados",
                                fontSize = 9.sp,
                                color = ChessVoiceColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
