package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.voice.VoiceBridgeState
import com.chessvoice.app.ui.VoiceCalibrationUiState
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.voice.AudioPipelineDiagnostics
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * Pantalla voluntaria de calibración y diagnóstico con micrófono físico real (AUT-CHESSVOICE-12C):
 * - Permite evaluar 10 frases cortas de ajedrez en español latinoamericano (hache vs ce, efe vs de, etc.).
 * - Telemetría acústica aislada en su propio composable (sin recomponer el resto de la pantalla ni las partidas).
 * - Guarda correcciones de pronunciación localmente (100 % privado y sin internet).
 */
@Composable
fun VoiceCalibrationScreen(
    calibrationState: VoiceCalibrationUiState,
    voiceState: VoiceBridgeState,
    audioDiagnosticsFlow: StateFlow<AudioPipelineDiagnostics>,
    onBack: () -> Unit,
    onStartCapture: () -> Unit,
    onStopCapture: () -> Unit,
    onSaveCorrection: () -> Unit,
    onSkip: () -> Unit,
    onReset: () -> Unit
) {
    val progress = (calibrationState.currentIndex.toFloat() / calibrationState.items.size.coerceAtLeast(1)).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChessVoiceColors.Background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Calibración y diagnóstico de voz", style = MaterialTheme.typography.titleLarge, color = ChessVoiceColors.TextPrimary)
                Text("Voluntaria · 100 % offline · Micrófono físico", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
            }
            IconButton(onClick = onReset) {
                Icon(Icons.Default.Refresh, contentDescription = "Reiniciar", tint = ChessVoiceColors.TextSecondary)
            }
        }

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = ChessVoiceColors.AccentEmerald,
            trackColor = ChessVoiceColors.Surface
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Telemetría acústica real aislada (solo recompone esta tarjeta cuando está abierta la calibración)
            IsolatedAcousticDiagnosticsCard(audioDiagnosticsFlow = audioDiagnosticsFlow)

            val current = calibrationState.currentItem
            if (current != null) {
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Muestra ${calibrationState.currentIndex + 1} de ${calibrationState.items.size} · ${current.focusArea}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ChessVoiceColors.AccentGold
                        )
                        Text(
                            text = "«${current.promptPhrase}»",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ChessVoiceColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (voiceState.partialTranscript.isNotBlank()) {
                            Text(
                                text = "Parcial: «${voiceState.partialTranscript}»",
                                style = MaterialTheme.typography.labelMedium,
                                color = ChessVoiceColors.AccentCyan
                            )
                        }
                        Text(
                            text = calibrationState.lastFeedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )

                        Button(
                            onClick = { if (calibrationState.listening) onStopCapture() else onStartCapture() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (calibrationState.listening) ChessVoiceColors.ErrorCoral else ChessVoiceColors.AccentEmerald
                            )
                        ) {
                            Icon(
                                imageVector = if (calibrationState.listening) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (calibrationState.listening) "Detener escucha" else "Grabar muestra",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        val lastForCurrent = calibrationState.results.lastOrNull { it.item.id == current.id }
                        if (lastForCurrent != null && !lastForCurrent.matchedFirstTry && lastForCurrent.heardText.isNotBlank()) {
                            Button(
                                onClick = onSaveCorrection,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Aprender «${lastForCurrent.heardText}» → «${current.promptPhrase}»", color = Color.White, fontSize = 12.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = onSkip,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Omitir esta muestra", fontSize = 12.sp)
                        }
                    }
                }
            } else {
                // Resumen final con métricas reales del micrófono físico
                val total = calibrationState.results.size
                val hits = calibrationState.firstTryHits
                val pct = if (total > 0) (hits * 100) / total else 0
                Surface(
                    color = ChessVoiceColors.AccentEmeraldSoft,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(40.dp))
                        Text("Diagnóstico con micrófono completado", style = MaterialTheme.typography.titleMedium, color = ChessVoiceColors.TextPrimary, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Aciertos al 1.er intento: $hits / $total ($pct %) · Latencia media: ${calibrationState.avgLatencyMs} ms",
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.AccentEmerald,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                        ) {
                            Text("Volver a Ajustes", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Historial de muestras capturadas
            if (calibrationState.results.isNotEmpty()) {
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Resultados reales de esta sesión", style = MaterialTheme.typography.titleSmall, color = ChessVoiceColors.TextPrimary)
                        for (r in calibrationState.results) {
                            val badge = when {
                                r.matchedFirstTry -> "OK"
                                r.savedToLearner -> "APRENDIDO"
                                else -> "REVISAR"
                            }
                            val badgeColor = when {
                                r.matchedFirstTry -> ChessVoiceColors.AccentEmerald
                                r.savedToLearner -> ChessVoiceColors.AccentBlue
                                else -> ChessVoiceColors.AccentGold
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${r.item.promptPhrase} → «${r.heardText}» (${r.latencyMs} ms)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ChessVoiceColors.TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IsolatedAcousticDiagnosticsCard(
    audioDiagnosticsFlow: StateFlow<AudioPipelineDiagnostics>
) {
    val diag by audioDiagnosticsFlow.collectAsState()
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ChessVoiceColors.Divider, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Diagnóstico acústico en vivo (16 kHz · Perfil ${diag.profileLabel})",
                style = MaterialTheme.typography.labelMedium,
                color = ChessVoiceColors.AccentBlue
            )
            Text(
                text = "Nivel: ${diag.rmsDb.roundToInt()} dB · Ruido base: ${diag.noiseFloorDb.roundToInt()} dB · Voz: ${if (diag.speechActive) "ACTIVA" else "silencio"}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = ChessVoiceColors.TextPrimary
            )
            Text(
                text = "Arranque mic: ${diag.audioStartLatencyMs} ms · Decodificación: ${diag.lastDecodeLatencyMs} ms · Pérdidas: ${diag.droppedReads}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = ChessVoiceColors.TextSecondary
            )
            Text(
                text = "Efectos: AEC=${yn(diag.aecActive)} · NS=${yn(diag.nsActive)} · AGC=${yn(diag.agcActive)}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = ChessVoiceColors.TextSecondary
            )
        }
    }
}

private fun yn(flag: Boolean): String = if (flag) "SÍ" else "no"
