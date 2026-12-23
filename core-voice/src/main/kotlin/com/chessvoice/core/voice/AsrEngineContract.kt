package com.chessvoice.core.voice

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Identificadores de motores ASR intercambiables (AUT-CHESSVOICE-12I).
 * Ningún modelo pesado de Moonshine se embebe en el APK: se descargan opcionalmente
 * desde la fuente oficial MIT de Moonshine AI y funcionan 100 % offline tras su instalación.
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
        displayName = "Vosk Small ES 0.42 (Referencia)",
        shortName = "Vosk ES",
        licenseLabel = "Apache 2.0",
        paramsLabel = "~39 MB ZIP (FST)",
        approxModelSizeLabel = "Incluido (39 MB)",
        isBundledInApk = true,
        providesNativeConfidence = true,
        supportsKeyterms = false,
        supportsGrammar = true,
        experimental = false,
        description = "Motor estable integrado con gramática cerrada de ajedrez y reset instantáneo (0 ms). Compatible ARMv7/ARM64."
    ),
    MOONSHINE_TINY_STREAMING_ES(
        storageKey = "moonshine_tiny_streaming_es",
        displayName = "Moonshine Tiny Streaming ES (34M)",
        shortName = "Moonshine Tiny ES",
        licenseLabel = "MIT (código + pesos)",
        paramsLabel = "34M parámetros",
        approxModelSizeLabel = "30.8 MiB (opcional)",
        isBundledInApk = false,
        providesNativeConfidence = false,
        supportsKeyterms = true,
        supportsGrammar = false,
        experimental = true,
        description = "Modelo streaming neuronal ligero (WER ref. 6.2 %) con hotwords de ajedrez (`setKeyterms`). Descarga opcional, offline tras instalar."
    ),
    MOONSHINE_SMALL_STREAMING_ES(
        storageKey = "moonshine_small_streaming_es",
        displayName = "Moonshine Small Streaming ES (123M)",
        shortName = "Moonshine Small ES",
        licenseLabel = "MIT (código + pesos)",
        paramsLabel = "123M parámetros",
        approxModelSizeLabel = "116.2 MiB (opcional)",
        isBundledInApk = false,
        providesNativeConfidence = false,
        supportsKeyterms = true,
        supportsGrammar = false,
        experimental = true,
        description = "Modelo streaming neuronal de mayor precisión (WER ref. 4.9 %) para gama media/alta. Descarga opcional, offline tras instalar."
    ),
    ANDROID_ON_DEVICE(
        storageKey = "android_on_device",
        displayName = "Android SpeechRecognizer On-Device",
        shortName = "Android Local",
        licenseLabel = "Sistema (Google/OEM)",
        paramsLabel = "Paquete del OS",
        approxModelSizeLabel = "0 MB en APK",
        isBundledInApk = false,
        providesNativeConfidence = true,
        supportsKeyterms = false,
        supportsGrammar = false,
        experimental = true,
        description = "Reconocedor local estricto del sistema (API 31+, `EXTRA_PREFER_OFFLINE`). Depende de tener el paquete español descargado en Android."
    );

    companion object {
        fun fromStorageKey(key: String?): AsrEngineId =
            entries.firstOrNull { it.storageKey == key } ?: VOSK_SMALL_ES
    }
}

enum class AsrModelInstallState {
    BUNDLED_READY,
    NOT_DOWNLOADED,
    DOWNLOADING,
    DOWNLOADED_READY,
    SYSTEM_AVAILABLE,
    SYSTEM_UNAVAILABLE,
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
 * AudioRecord → PCM → VAD → ASR → alternativas → normalización → resolución contextual
 * → legalidad → confianza → ejecución / motivo exacto de rechazo.
 */
data class AsrPipelineTraceEntry(
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val engineId: AsrEngineId = AsrEngineId.VOSK_SMALL_ES,
    val rawText: String = "",
    val alternativesSummary: String = "",
    val hasNativeConfidence: Boolean = false,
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
 * Resultado unificado y calibrado independientemente por motor (AUT-12I Sección 8).
 */
data class AsrDecodeResult(
    val engineId: AsrEngineId,
    val rawText: String,
    val hypotheses: List<AsrHypothesis>,
    val hasNativeConfidence: Boolean,
    val decodeLatencyMs: Long,
    val errorMessage: String? = null
)

/**
 * Términos clave de ajedrez en español para contextualización (`setKeyterms`) en Moonshine Voice
 * y futuros motores neuronales con biasing léxico.
 */
object ChessKeytermsCatalog {
    val coreSpanishKeyterms: List<String> = listOf(
        // Expresiones críticas prioritarias
        "e tres", "e cuatro", "e cinco", "de cuatro", "de cinco", "peón e cuatro",
        "caballo efe tres", "caballo ce seis", "caballo ce tres", "caballo efe seis",
        "alfil ce cuatro", "alfil be cinco", "dama hache cinco", "torre e uno", "rey efe dos",
        // Capturas naturales y algebraica abreviada
        "peón por peón", "peón come peón", "caballo por peón", "alfil por caballo",
        "alfil captura caballo", "dama por torre", "come la torre con el alfil",
        "e por de cinco", "e equis de cinco", "be por ce cuatro", "hache por ge cinco",
        "por de cinco", "por torre", "por peón", "captura al paso",
        // Enroques y promociones
        "enroque corto", "enroque largo", "enroque", "corto", "largo",
        "corona dama", "corona torre", "corona alfil", "corona caballo",
        // Comandos de voz
        "retrocede", "atrás", "deshacer", "repite jugada", "repite",
        "nueva partida", "ver posición", "ocultar posición", "pausa", "continúa",
        "continuar", "pista", "abandonar partida",
        // Columnas y filas
        "a", "be", "ce", "de", "e", "efe", "ge", "hache",
        "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho",
        "peón", "caballo", "alfil", "torre", "dama", "reina", "rey"
    )
}
