package com.chessvoice.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.core.voice.VoicePermissionStatus
import com.chessvoice.app.ui.VoiceLabUiState
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.voice.AsrEngineId
import com.chessvoice.core.voice.AsrPipelineOutcomeKind
import com.chessvoice.core.voice.AsrPipelineTraceEntry
import com.chessvoice.core.voice.GoldenEngineBenchmarkSummary
import com.chessvoice.core.voice.VoiceCalibrationProfile
import com.chessvoice.core.voice.VoiceFailureSessionSummary

@Composable
fun VoiceLabScreen(
    labState: VoiceLabUiState,
    traces: List<AsrPipelineTraceEntry>,
    permissionStatus: VoicePermissionStatus = VoicePermissionStatus(
        micPermissionGranted = true,
        notificationsRequired = false,
        notificationsGranted = true,
        batteryUnrestricted = true,
        systemMicMuted = false,
        oemGuidance = ""
    ),
    onBack: () -> Unit,
    onTestMicStart: () -> Unit,
    onTestMicStop: () -> Unit,
    onTestPhraseText: (String) -> Unit,
    onRunBenchmark: (includeAll64: Boolean) -> Unit,
    onExportDiagnostics: () -> Unit,
    onClearTraces: () -> Unit,
    voiceFailureCount: Int = 0,
    voiceFailureSummary: VoiceFailureSessionSummary = VoiceFailureSessionSummary(),
    calibrationProfile: VoiceCalibrationProfile = VoiceCalibrationProfile(),
    onExportFailureReport: () -> Unit = {},
    onExportLastSessionReport: () -> Unit = {},
    onClearFailureReport: () -> Unit = {},
    onOpenGuidedCalibration: () -> Unit = {},
    onResetGuidedCalibration: () -> Unit = {}
) {
    var manualPhrase by remember { mutableStateOf("E cuatro") }
    var expandedBenchmarkId by remember { mutableStateOf<AsrEngineId?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Barra superior
        Surface(color = ChessVoiceColors.Surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
                }
                Icon(Icons.Filled.Science, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Diagnóstico de voz",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ChessVoiceColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Vosk Small ES 0.42 · Trazas N-best · Sin alterar partidas",
                        fontSize = 11.sp,
                        color = ChessVoiceColors.AccentEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onExportDiagnostics) {
                    Icon(Icons.Filled.Share, contentDescription = "Exportar TXT", tint = ChessVoiceColors.AccentEmerald)
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            // AUT-CHESSVOICE-12K: Aviso claro si Notificaciones o Batería en segundo plano están restringidas
            if ((permissionStatus.notificationsRequired && !permissionStatus.notificationsGranted) ||
                !permissionStatus.batteryUnrestricted
            ) {
                item {
                    val missing = buildList {
                        if (permissionStatus.notificationsRequired && !permissionStatus.notificationsGranted) {
                            add("Notificaciones desactivadas")
                        }
                        if (!permissionStatus.batteryUnrestricted) {
                            add("Batería restringida en segundo plano")
                        }
                    }.joinToString(" · ")
                    Surface(
                        color = ChessVoiceColors.AccentGold.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ChessVoiceColors.AccentGold.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Aviso para pantalla apagada: $missing",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ChessVoiceColors.AccentGold
                            )
                            Text(
                                text = "Configúralo desde Ajustes → Diagnóstico de voz y permisos para evitar cortes del micrófono.",
                                fontSize = 10.sp,
                                color = ChessVoiceColors.TextPrimary
                            )
                        }
                    }
                }
            }

            // Tarjeta única de motor activo (Vosk Small ES 0.42 — motores pesados retirados en AUT-12J)
            item {
                val id = AsrEngineId.VOSK_SMALL_ES
                Surface(
                    color = ChessVoiceColors.SurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, ChessVoiceColors.AccentEmerald),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = id.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ChessVoiceColors.TextPrimary
                                )
                                Text(
                                    text = "${id.licenseLabel} · ${id.paramsLabel} · ${id.approxModelSizeLabel}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = ChessVoiceColors.AccentGold
                                )
                            }
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = "Motor activo",
                                tint = ChessVoiceColors.AccentEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = labState.statusBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Text(
                            text = id.description,
                            fontSize = 11.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                        Text(
                            text = "Estado: Incluido en APK · Confianza nativa: Sí · Sin Moonshine/ONNX (APK ligero)",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = ChessVoiceColors.AccentEmerald
                        )
                    }
                }
            }

            // Reporte automático persistente de fallos por partida (FIFO 100) + Calibración guiada (AUT-12P)
            item {
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ChessVoiceColors.Divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = voiceFailureSummary.toUiLabel(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (voiceFailureCount > 0) ChessVoiceColors.AccentGold else ChessVoiceColors.AccentEmerald
                        )
                        Text(
                            text = "Separa automáticamente cada partida (FIFO máx. 100, sin audio ni datos personales).",
                            fontSize = 10.sp,
                            color = ChessVoiceColors.TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = onExportLastSessionReport,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).height(36.dp)
                            ) {
                                Text("Exportar última partida (.txt)", fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onExportFailureReport,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).height(36.dp)
                            ) {
                                Text("Exportar historial (.txt)", fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedButton(
                            onClick = onClearFailureReport,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().height(34.dp)
                        ) {
                            Text("Limpiar fallos", fontSize = 11.sp, maxLines = 1)
                        }
                        Text(
                            text = calibrationProfile.summaryLabel(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = if (calibrationProfile.isCalibrated) ChessVoiceColors.AccentEmerald else ChessVoiceColors.TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenGuidedCalibration,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f).height(36.dp)
                            ) {
                                Text("Calibrar mi voz (30 s)", fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onResetGuidedCalibration,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Restablecer calibración", fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Prueba rápida de comando aislado (NO modifica partidas)
            item {
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ChessVoiceColors.Divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Prueba de un solo comando (no modifica partidas)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Button(
                            onClick = { if (labState.testingMic) onTestMicStop() else onTestMicStart() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (labState.testingMic) ChessVoiceColors.ErrorCoral else ChessVoiceColors.AccentEmerald
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Icon(
                                if (labState.testingMic) Icons.Filled.Stop else Icons.Filled.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (labState.testingMic) "Detener escucha" else "Probar con micrófono", fontSize = 12.sp)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("E cuatro", "E tres", "De cuatro", "Caballo efe tres", "Enroque corto", "Repite jugada", "Retrocede", "Nueva partida")
                                .forEach { sample ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            manualPhrase = sample
                                            onTestPhraseText(sample)
                                        },
                                        label = { Text(sample, fontSize = 11.sp) }
                                    )
                                }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = manualPhrase,
                                onValueChange = { manualPhrase = it },
                                label = { Text("Frase de prueba (parser)", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onTestPhraseText(manualPhrase) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(50.dp)
                            ) {
                                Text("Probar", fontSize = 12.sp)
                            }
                        }

                        if (labState.lastTestRaw.isNotBlank() || labState.lastTestInterpretation.isNotBlank()) {
                            Surface(
                                color = ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "Crudo: \"${labState.lastTestRaw}\"",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = ChessVoiceColors.TextPrimary
                                    )
                                    Text(
                                        text = labState.lastTestMeta,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = ChessVoiceColors.TextSecondary
                                    )
                                    Text(
                                        text = "Interpretación: ${labState.lastTestInterpretation}",
                                        fontSize = 11.sp,
                                        color = ChessVoiceColors.AccentEmerald
                                    )
                                    if (labState.lastTestError.isNotBlank()) {
                                        Text(
                                            text = "Motivo rechazo: ${labState.lastTestError}",
                                            fontSize = 10.sp,
                                            color = ChessVoiceColors.AccentGold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Golden Audio Suite reproducible (Vosk)
            item {
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ChessVoiceColors.Divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Batería reproducible (Golden Audio Suite)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Surface(
                            color = ChessVoiceColors.AccentGold.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Usa WAV sintéticos TTS español generados al vuelo (borrados al terminar). Permite detectar regresiones de Vosk/parser, pero NO sustituye voz humana física.",
                                fontSize = 10.sp,
                                color = ChessVoiceColors.AccentGold,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onRunBenchmark(false) },
                                enabled = !labState.benchmarkRunning,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(42.dp)
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Probar (23)", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onRunBenchmark(true) },
                                enabled = !labState.benchmarkRunning,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(42.dp)
                            ) {
                                Text("Con 64 casillas", fontSize = 12.sp)
                            }
                        }
                        if (labState.benchmarkRunning) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        if (labState.benchmarkProgressText.isNotBlank()) {
                            Text(
                                text = labState.benchmarkProgressText,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = ChessVoiceColors.TextSecondary
                            )
                        }
                        labState.benchmarks.forEach { summary ->
                            BenchmarkResultCard(
                                summary = summary,
                                expanded = expandedBenchmarkId == summary.engineId,
                                onToggleExpand = {
                                    expandedBenchmarkId = if (expandedBenchmarkId == summary.engineId) null else summary.engineId
                                }
                            )
                        }
                    }
                }
            }

            // Trazas diagnósticas recientes
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Trazas diagnósticas (${traces.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ChessVoiceColors.TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onExportDiagnostics,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("Exportar TXT", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = onClearTraces,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("Limpiar", fontSize = 11.sp)
                        }
                    }
                }
                Text(
                    text = "Sin grabaciones de audio ni datos personales.",
                    fontSize = 10.sp,
                    color = ChessVoiceColors.TextSecondary
                )
            }

            if (traces.isEmpty()) {
                item {
                    Surface(
                        color = ChessVoiceColors.Surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Sin trazas aún. Usa «Probar con micrófono», «Probar (23)» o habla en una partida.",
                            fontSize = 11.sp,
                            color = ChessVoiceColors.TextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            } else {
                items(traces.take(40)) { entry ->
                    VoiceTraceRowCard(entry = entry)
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun VoiceTraceRowCard(entry: AsrPipelineTraceEntry) {
    val badgeColor = when (entry.outcomeKind) {
        AsrPipelineOutcomeKind.EXECUTED, AsrPipelineOutcomeKind.LAB_PREVIEW -> ChessVoiceColors.AccentEmerald
        AsrPipelineOutcomeKind.AMBIGUOUS, AsrPipelineOutcomeKind.REPEAT -> ChessVoiceColors.AccentGold
        AsrPipelineOutcomeKind.ILLEGAL, AsrPipelineOutcomeKind.UNRECOGNIZED -> ChessVoiceColors.ErrorCoral
        AsrPipelineOutcomeKind.SELF_ECHO -> ChessVoiceColors.TextSecondary
    }
    Surface(
        color = ChessVoiceColors.Surface,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // AUT-CHESSVOICE-12J: espaciado explícito + weight(1f) + ellipsis para evitar solapamiento ("Ambigua9 ms")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entry.engineId.shortName} · ${entry.outcomeKind.label}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${entry.decodeLatencyMs} ms",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (entry.scoreSummary.isNotBlank() && entry.scoreSummary != "No provista") {
                Text(
                    text = "N-best: ${entry.scoreSummary}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    color = ChessVoiceColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Crudo: \"${entry.rawText}\" → ${entry.chessCandidates.ifBlank { entry.normalizedText }}",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = ChessVoiceColors.TextPrimary
            )
            if (entry.rejectionReason.isNotBlank()) {
                Text(
                    text = "Rechazo: ${entry.rejectionReason}",
                    fontSize = 9.sp,
                    color = ChessVoiceColors.AccentGold
                )
            }
        }
    }
}

@Composable
private fun BenchmarkResultCard(
    summary: GoldenEngineBenchmarkSummary,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    Surface(
        color = ChessVoiceColors.SurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ChessVoiceColors.Divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summary.engineId.shortName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${"%.1f".format(summary.accuracyPercent)} % exactas",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = ChessVoiceColors.AccentEmerald,
                    maxLines = 1
                )
            }
            Text(
                text = "Exactas: ${summary.correctCount}/${summary.totalCases} · Mov. err.: ${summary.wrongMoveCount} · Repite: ${summary.repeatCount} · Falsa act.: ${summary.falseActivationCount}",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = ChessVoiceColors.TextPrimary
            )
            Text(
                text = "Letra E: ${summary.eLetterCorrect}/${summary.eLetterTotal} (${"%.1f".format(summary.eLetterPercent)} %) · Carga: ${summary.loadLatencyMs} ms · Med: ${summary.medianLatencyMs} ms · P95: ${summary.p95LatencyMs} ms",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = ChessVoiceColors.TextSecondary
            )
            Text(
                text = "«E cuatro»: ${summary.e4ResultText}",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = if (summary.e4ResultText.startsWith("OK")) ChessVoiceColors.AccentEmerald else ChessVoiceColors.AccentGold
            )
            OutlinedButton(
                onClick = onToggleExpand,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text(if (expanded) "Ocultar detalle" else "Ver detalle (${summary.caseResults.size})", fontSize = 10.sp)
            }
            if (expanded) {
                summary.caseResults.forEach { r ->
                    Text(
                        text = "${if (r.correct) "✓" else "✗"} [${r.spokenTarget}] → \"${r.recognizedRaw}\" (${r.interpretedSummary}, ${r.decodeLatencyMs}ms)",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        color = if (r.correct) ChessVoiceColors.AccentEmerald else ChessVoiceColors.ErrorCoral
                    )
                }
            }
        }
    }
}
