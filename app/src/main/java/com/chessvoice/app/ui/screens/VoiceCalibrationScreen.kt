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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import com.chessvoice.app.ui.VoiceCalibrationMode
import com.chessvoice.app.ui.VoiceCalibrationUiState
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.voice.AudioPipelineDiagnostics
import com.chessvoice.core.voice.RecurringConfusionSummary
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * Pantalla de calibración inteligente y verificación separada de voz (AUT-CHESSVOICE-12D Sección 8):
 * - 4 modos claros: Rápida (10), Avanzada (24), Practicar errores y Verificación separada (10 held-out).
 * - Distingue estrictamente exactas al 1.er intento vs confirmadas vs falladas.
 * - Muestra recomendaciones dinámicas de captura y confusiones recurrentes reales.
 * - La telemetría acústica está aislada en su propio composable (0 impacto en partidas).
 */
@Composable
fun VoiceCalibrationScreen(
    calibrationState: VoiceCalibrationUiState,
    voiceState: VoiceBridgeState,
    audioDiagnosticsFlow: StateFlow<AudioPipelineDiagnostics>,
    recurringConfusions: List<RecurringConfusionSummary> = emptyList(),
    onBack: () -> Unit,
    onSelectMode: (VoiceCalibrationMode) -> Unit = {},
    onPracticeErrors: () -> Unit = {},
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
            .background(androidx.compose.ui.graphics.Color.Transparent)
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
                Text("Calibración inteligente de voz", style = MaterialTheme.typography.titleLarge, color = ChessVoiceColors.TextPrimary)
                Text("100 % offline · Micrófono físico · Sin grabaciones", style = MaterialTheme.typography.labelSmall, color = ChessVoiceColors.TextSecondary)
            }
            IconButton(onClick = onReset) {
                Icon(Icons.Default.Refresh, contentDescription = "Reiniciar", tint = ChessVoiceColors.TextSecondary)
            }
        }

        // Selector de modos de calibración y verificación separada
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (mode in VoiceCalibrationMode.entries) {
                FilterChip(
                    selected = calibrationState.mode == mode,
                    onClick = { onSelectMode(mode) },
                    label = { Text(mode.label, fontSize = 11.sp) }
                )
            }
        }

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            color = if (calibrationState.isVerificationMode) ChessVoiceColors.AccentBlue else ChessVoiceColors.AccentEmerald,
            trackColor = ChessVoiceColors.Surface
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Telemetría acústica real aislada + recomendaciones dinámicas de captura
            IsolatedAcousticDiagnosticsCard(audioDiagnosticsFlow = audioDiagnosticsFlow)

            if (calibrationState.isVerificationMode) {
                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Modo Verificación separada (held-out): mide tu tasa real al 1.er intento sin escribir en tu perfil aprendido.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ChessVoiceColors.AccentBlue,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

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
                            text = "${calibrationState.currentIndex + 1} / ${calibrationState.items.size} · ${current.focusArea.uppercase()}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.AccentGold
                        )
                        Text(
                            text = current.promptPhrase,
                            style = MaterialTheme.typography.headlineLarge,
                            color = ChessVoiceColors.TextPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        val prevResult = calibrationState.results.lastOrNull()
                        if (prevResult != null && prevResult.heardText.isNotBlank()) {
                            Text(
                                text = "Escuchado: \"${prevResult.heardText}\"",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelMedium,
                                color = ChessVoiceColors.AccentEmerald
                            )
                        }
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
                        if (!calibrationState.isVerificationMode &&
                            lastForCurrent != null &&
                            !lastForCurrent.matchedFirstTry &&
                            lastForCurrent.heardText.isNotBlank()
                        ) {
                            Button(
                                onClick = onSaveCorrection,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Guardar preferencia: «${lastForCurrent.heardText}» → «${current.promptPhrase}»", color = Color.White, fontSize = 12.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = onSkip,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Omitir / Siguiente", fontSize = 12.sp)
                        }
                    }
                }
            } else {
                // Resumen final con métricas estrictamente separadas
                val total = calibrationState.results.size
                val exactHits = calibrationState.firstTryHits
                val confirmHits = calibrationState.confirmedOrAmbiguousHits
                val fails = calibrationState.failedAttempts
                val pct = if (total > 0) (exactHits * 100) / total else 0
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
                        Text(
                            text = if (calibrationState.isVerificationMode) "Verificación separada completada" else "Sesión completada (${calibrationState.mode.label})",
                            style = MaterialTheme.typography.titleMedium,
                            color = ChessVoiceColors.TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Exactas 1.er intento: $exactHits/$total ($pct %) · Confirmación: $confirmHits · Fallos: $fails",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.AccentEmerald,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Latencia media de decodificación: ${calibrationState.avgLatencyMs} ms",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = ChessVoiceColors.TextSecondary
                        )
                        if (calibrationState.failedItemsHistory.isNotEmpty() && calibrationState.mode != VoiceCalibrationMode.PRACTICE_ERRORS) {
                            Button(
                                onClick = onPracticeErrors,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentBlue)
                            ) {
                                Text("Practicar solo los ${calibrationState.failedItemsHistory.size} errores", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        if (!calibrationState.isVerificationMode) {
                            OutlinedButton(
                                onClick = { onSelectMode(VoiceCalibrationMode.VERIFICATION_HELD_OUT) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Ejecutar verificación separada (10 frases)", fontSize = 12.sp)
                            }
                        }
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

            if (recurringConfusions.isNotEmpty()) {
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Confusiones recurrentes en tu perfil", style = MaterialTheme.typography.titleSmall, color = ChessVoiceColors.AccentGold)
                        for (c in recurringConfusions.take(5)) {
                            Text(
                                text = "• «${c.heardToken}» → «${c.intendedToken}» (${c.category}, ×${c.count})",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChessVoiceColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // Historial de muestras capturadas en esta sesión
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
                                r.matchedFirstTry -> "EXACTA"
                                r.savedToLearner -> "GUARDADA"
                                r.neededConfirmation -> "CONFIRMAR"
                                else -> "FALLÓ"
                            }
                            val badgeColor = when {
                                r.matchedFirstTry -> ChessVoiceColors.AccentEmerald
                                r.savedToLearner -> ChessVoiceColors.AccentBlue
                                r.neededConfirmation -> ChessVoiceColors.AccentGold
                                else -> ChessVoiceColors.ErrorCoral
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
    val recommendation = when {
        diag.clippingFrames > 2 -> "Recorte detectado: aleja el celular unos 15–20 cm y habla sin gritar."
        diag.noiseFloorDb > -40f -> "Ruido ambiente alto (${diag.noiseFloorDb.roundToInt()} dB): acércate al micrófono o busca un entorno más silencioso."
        diag.droppedReads > 0 -> "Se perdieron ${diag.droppedReads} lecturas de audio: cierra aplicaciones pesadas en segundo plano."
        diag.audioStartLatencyMs > 300L -> "Arranque de micrófono lento (${diag.audioStartLatencyMs} ms): espera el indicador VERDE antes de hablar."
        else -> "Captura estable y limpia. Habla de forma natural (p. ej. «Caballo efe tres»)."
    }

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
                text = "Arranque mic: ${diag.audioStartLatencyMs} ms · Decodificación: ${diag.lastDecodeLatencyMs} ms · Pérdidas: ${diag.droppedReads} · Clip: ${diag.clippingFrames}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = ChessVoiceColors.TextSecondary
            )
            Text(
                text = "Consejo: $recommendation",
                style = MaterialTheme.typography.labelSmall,
                color = ChessVoiceColors.AccentEmerald
            )
        }
    }
}
