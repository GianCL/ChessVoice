package com.chessvoice.core.voice

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Identificador del motor ASR offline de Reyes del Ajedrez (AUT-CHESSVOICE-12J).
 * Tras la comparativa física real de AUT-12I, **Vosk Small ES 0.42** queda como único motor
 * offline integrado (el más rápido y compacto para comandos cortos en español).
 * Cualquier valor histórico (`moonshine_*`, `android_on_device`) revierte limpiamente a `VOSK_SMALL_ES`.
 */
enum class AsrEngineId(
    val storageKey: String,
    val displayName: String,
    val shortName: String,
    val licenseLabel: String,
    val paramsLabel: String,
    val approxModelSizeLabel: String,
    val isBundledInApk: Boolean,
    val providesNativeConfidence: Boolean,
    val supportsKeyterms: Boolean,
    val supportsGrammar: Boolean,
    val experimental: Boolean,
    val description: String
) {
    VOSK_SMALL_ES(
        storageKey = "vosk_small_es",
        displayName = "Vosk Small ES 0.42",
        shortName = "Vosk ES",
        licenseLabel = "Apache 2.0",
        paramsLabel = "~39 MB ZIP (FST)",
        approxModelSizeLabel = "Incluido (39 MB)",
        isBundledInApk = true,
        providesNativeConfidence = true,
        supportsKeyterms = false,
        supportsGrammar = true,
        experimental = false,
        description = "Motor estable 100 % offline con gramática cerrada de ajedrez, N-best y reset instantáneo (0 ms). Compatible ARMv7/ARM64."
    );

    companion object {
        fun fromStorageKey(key: String?): AsrEngineId =
            entries.firstOrNull { it.storageKey == key } ?: VOSK_SMALL_ES
    }
}

enum class AsrModelInstallState {
    BUNDLED_READY,
    ERROR
}

enum class AsrPipelineOutcomeKind(val label: String) {
    EXECUTED("Ejecutada"),
    REPEAT("Pide repetir"),
    AMBIGUOUS("Ambigua"),
    ILLEGAL("Ilegal"),
    UNRECOGNIZED("No reconocida"),
    SELF_ECHO("Eco bloqueado"),
    LAB_PREVIEW("Prueba lab")
}

/**
 * Traza diagnóstica local de extremo a extremo (sin audio ni PII):
 * AudioRecord → PCM → VAD → Vosk → alternativas N-best → normalización → resolución contextual
 * → legalidad → confianza → ejecución / motivo exacto de rechazo.
 */
data class AsrPipelineTraceEntry(
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val engineId: AsrEngineId = AsrEngineId.VOSK_SMALL_ES,
    val rawText: String = "",
    val alternativesSummary: String = "",
    val hasNativeConfidence: Boolean = true,
    val scoreSummary: String = "No provista",
    val normalizedText: String = "",
    val chessCandidates: String = "",
    val outcomeKind: AsrPipelineOutcomeKind = AsrPipelineOutcomeKind.LAB_PREVIEW,
    val rejectionReason: String = "",
    val captureState: String = "",
    val screenState: String = "",
    val audioInterruptionNote: String = "",
    val vadLatencyMs: Long = 0L,
    val decodeLatencyMs: Long = 0L,
    val totalLatencyMs: Long = 0L
) {
    fun toLogLine(): String {
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT).format(Date(timestampEpochMs))
        val altPart = alternativesSummary.ifBlank { "—" }
        val rejPart = rejectionReason.ifBlank { "—" }
        val candPart = chessCandidates.ifBlank { "—" }
        val intPart = audioInterruptionNote.ifBlank { "—" }
        return "[$ts] motor=${engineId.shortName} | res=${outcomeKind.label} | crudo=\"$rawText\" | norm=\"$normalizedText\" | alts=[$altPart] | punt=$scoreSummary | cand=$candPart | rechazo=$rejPart | cap=$captureState | pant=$screenState | int=$intPart | vad=${vadLatencyMs}ms dec=${decodeLatencyMs}ms tot=${totalLatencyMs}ms"
    }
}

/**
 * Resultado unificado de decodificación ASR.
 */
data class AsrDecodeResult(
    val engineId: AsrEngineId,
    val rawText: String,
    val hypotheses: List<AsrHypothesis>,
    val hasNativeConfidence: Boolean,
    val decodeLatencyMs: Long,
    val errorMessage: String? = null
)
