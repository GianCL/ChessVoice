package com.chessvoice.app.core.voice

import com.chessvoice.core.voice.AsrEngineId
import com.chessvoice.core.voice.AsrPipelineTraceEntry
import com.chessvoice.core.voice.GoldenEngineBenchmarkSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * Registro circular local de trazas diagnósticas del pipeline de voz (AUT-CHESSVOICE-12I).
 * - Máximo 150 entradas en RAM.
 * - NO almacena grabaciones de audio ni datos personales (PII).
 * - Exportable en texto plano para depurar casos reales como «E cuatro».
 */
class VoicePipelineDiagnosticsLog(
    private val maxEntries: Int = 150
) {
    private val lock = Any()
    private val buffer = ArrayDeque<AsrPipelineTraceEntry>(maxEntries)
    private val _entries = MutableStateFlow<List<AsrPipelineTraceEntry>>(emptyList())
    val entries: StateFlow<List<AsrPipelineTraceEntry>> = _entries.asStateFlow()

    fun record(entry: AsrPipelineTraceEntry) {
        synchronized(lock) {
            if (buffer.size >= maxEntries) {
                buffer.removeFirst()
            }
            buffer.addLast(entry)
            // Más recientes primero para lectura rápida en pantalla.
            _entries.value = buffer.toList().asReversed()
        }
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
        }
    }

    fun exportTxtReport(
        selectedEngine: AsrEngineId,
        deviceSummary: String,
        permissionSummary: String,
        runtimeSummary: String,
        benchmarks: List<GoldenEngineBenchmarkSummary>
    ): String {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val sb = StringBuilder()
        sb.appendLine("=== REYES DEL AJEDREZ — DIAGNÓSTICO DE VOZ (AUT-12P) ===")
        sb.appendLine("Fecha local: $ts")
        sb.appendLine("Motor seleccionado: ${selectedEngine.displayName} (${selectedEngine.licenseLabel})")
        sb.appendLine("Dispositivo: $deviceSummary")
        sb.appendLine("Permisos: $permissionSummary")
        if (permissionSummary.contains("notif=false") || permissionSummary.contains("batSinRestr=false")) {
            sb.appendLine("Aviso permisos: para continuidad real con pantalla apagada, activa Notificaciones y selecciona «Sin restricciones» de batería para Reyes del Ajedrez.")
        }
        sb.appendLine("Estado captura: $runtimeSummary")
        sb.appendLine("Privacidad: SIN grabaciones de audio, SIN datos personales, SIN envíos automáticos.")
        sb.appendLine()
        if (benchmarks.isNotEmpty()) {
            sb.appendLine("--- RESULTADOS GOLDEN AUDIO SUITE ---")
            benchmarks.forEach { b ->
                sb.appendLine(b.toReportText().trimEnd())
                sb.appendLine()
            }
        }
        sb.appendLine("--- ÚLTIMAS TRAZAS (${_entries.value.size}) ---")
        val snapshot = synchronized(lock) { buffer.toList() }
        if (snapshot.isEmpty()) {
            sb.appendLine("(Sin trazas registradas aún.)")
        } else {
            snapshot.forEach { entry ->
                sb.appendLine(entry.toLogLine())
            }
        }
        return sb.toString()
    }
}
