package com.chessvoice.app.core.resources

import com.chessvoice.core.data.PerformanceMode

/**
 * Estados explícitos del ciclo de vida de cada subsistema gestionado por [AppResourceManager].
 */
enum class ResourceLifecycleState(val displayName: String) {
    OFF("Apagado"),
    LOADING("Cargando"),
    READY_IDLE("Preparado sin calcular"),
    COMPUTING("Calculando"),
    SUSPENDED("Suspendido"),
    RELEASING("Liberando recursos"),
    ERROR_RECOVERING("Error y recuperación")
}

/**
 * Subsistemas actuales y futuros coordinados por el gestor central de recursos.
 * Garantiza exclusión mutua entre cargas pesadas (`isHeavyCompute = true`), carga bajo demanda,
 * prioridades y preparación limpia para fases futuras sin integrar modelos pesados todavía.
 */
enum class ManagedSubsystemId(
    val displayName: String,
    val priority: Int,
    val isHeavyCompute: Boolean,
    val isDownloadableOptional: Boolean,
    val operationalNow: Boolean
) {
    STOCKFISH_19("Stockfish 19 NNUE", priority = 90, isHeavyCompute = true, isDownloadableOptional = false, operationalNow = true),
    RODENT_IV("Rodent IV 0.33", priority = 80, isHeavyCompute = true, isDownloadableOptional = false, operationalNow = true),
    VOSK_ASR("Chess Voice ASR (Vosk)", priority = 85, isHeavyCompute = false, isDownloadableOptional = false, operationalNow = true),
    ANDROID_TTS("Síntesis de voz local (TTS)", priority = 75, isHeavyCompute = false, isDownloadableOptional = false, operationalNow = true),
    OPENING_SQLITE("Repertorios SQLite", priority = 60, isHeavyCompute = false, isDownloadableOptional = false, operationalNow = true),

    // Subsistemas de fases futuras registrados arquitectónicamente (sin modelos pesados integrados en v1.2)
    MAIA_3_5M("Maia-3 5M (futuro)", priority = 72, isHeavyCompute = true, isDownloadableOptional = true, operationalNow = false),
    SUPERTONIC_3_REINA("Supertonic 3 · Reina (futuro)", priority = 78, isHeavyCompute = true, isDownloadableOptional = true, operationalNow = false),
    AI_COACH("Profesor inteligente (futuro)", priority = 65, isHeavyCompute = true, isDownloadableOptional = true, operationalNow = false),
    CAMERA_BOARD_RECOGNITION("Reconocimiento de tablero por cámara (futuro)", priority = 88, isHeavyCompute = true, isDownloadableOptional = true, operationalNow = false)
}

enum class ThermalLevel(val severity: Int, val displayName: String) {
    NONE(0, "Normal"),
    LIGHT(1, "Templado"),
    MODERATE(2, "Moderado"),
    SEVERE(3, "Alto (protección activa)"),
    CRITICAL(4, "Crítico (suspensión térmica)")
}

enum class MemoryPressureLevel(val severity: Int, val displayName: String) {
    NORMAL(0, "Normal"),
    MODERATE(1, "Moderada"),
    LOW(2, "Baja"),
    CRITICAL(3, "Crítica")
}

/**
 * Clasificación universal de capacidad de hardware (sin restricciones por marca ni fabricante).
 * Filosofía low-end first: optimizado primero para dispositivos de 3 GB RAM / 32-64 bits
 * (referencia: Samsung Galaxy A12 3 GB) escalando automáticamente hacia 4, 6 y 8+ GB.
 */
enum class DeviceHardwareTier(val displayName: String) {
    LOW_END("Gama económica / memoria ajustada (<= 3.5 GB o <= 4 núcleos)"),
    MID_RANGE("Gama media (4–6 GB RAM)"),
    HIGH_END("Gama alta (8+ GB RAM)")
}

data class DeviceHealthSnapshot(
    val thermalLevel: ThermalLevel = ThermalLevel.NONE,
    val thermalHeadroom: Float? = null,
    val oemThermalThresholds: Map<ThermalLevel, Float> = emptyMap(),
    val isPowerSaveMode: Boolean = false,
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val memoryPressure: MemoryPressureLevel = MemoryPressureLevel.NORMAL,
    val availableRamMb: Long = 2048L,
    val totalRamMb: Long = 4096L,
    val cpuCores: Int = 4,
    val isLowRamDevice: Boolean = false,
    val is64BitAbi: Boolean = true,
    val isInForeground: Boolean = true,
    val isPhysicalBoardMode: Boolean = false
) {
    val hardwareTier: DeviceHardwareTier
        get() = when {
            isLowRamDevice || totalRamMb <= 3584L || cpuCores <= 4 || !is64BitAbi -> DeviceHardwareTier.LOW_END
            totalRamMb <= 6656L -> DeviceHardwareTier.MID_RANGE
            else -> DeviceHardwareTier.HIGH_END
        }

    val effectiveThermalSeverity: Int
        get() {
            // Según la documentación oficial Android ADPF (API 35+ PowerManager.getThermalHeadroomThresholds()):
            // solo 1.0f == SEVERE es invariante entre fabricantes; LIGHT/MODERATE/CRITICAL varían por OEM.
            // Si el dispositivo expone umbrales OEM reales los usamos; en API 29–34 usamos respaldo conservador.
            val criticalThreshold = oemThermalThresholds[ThermalLevel.CRITICAL]?.takeIf { !it.isNaN() && it > 1.0f } ?: 1.04f
            val severeThreshold = oemThermalThresholds[ThermalLevel.SEVERE]?.takeIf { !it.isNaN() && it > 0.5f } ?: 1.00f
            val moderateThreshold = oemThermalThresholds[ThermalLevel.MODERATE]?.takeIf { !it.isNaN() && it > 0.4f } ?: 0.92f
            val lightThreshold = oemThermalThresholds[ThermalLevel.LIGHT]?.takeIf { !it.isNaN() && it > 0.3f }

            val headroomSeverity = when {
                thermalHeadroom == null || thermalHeadroom.isNaN() -> 0
                thermalHeadroom >= criticalThreshold -> ThermalLevel.CRITICAL.severity
                thermalHeadroom >= severeThreshold -> ThermalLevel.SEVERE.severity
                thermalHeadroom >= moderateThreshold -> ThermalLevel.MODERATE.severity
                lightThreshold != null && thermalHeadroom >= lightThreshold -> ThermalLevel.LIGHT.severity
                else -> 0
            }
            return maxOf(thermalLevel.severity, headroomSeverity)
        }

    val effectiveThermalLevel: ThermalLevel
        get() = ThermalLevel.entries.firstOrNull { it.severity == effectiveThermalSeverity } ?: thermalLevel
}

data class EffectiveEngineBudget(
    val maxThreads: Int,
    val maxHashMb: Int,
    val maxMoveTimeMs: Long,
    val maxAnalysisTimeMs: Long,
    val maxDepthCap: Int?,
    val allowIntensiveAnalysis: Boolean,
    val stockfishIdleTimeoutMs: Long,
    val rodentIdleTimeoutMs: Long,
    val thermalThrottleActive: Boolean,
    val throttleReason: String? = null,
    val voskIdleTimeoutMs: Long = 60_000L,
    val useLightweightAudioPipeline: Boolean = true,
    val reduceUiAnimations: Boolean = false,
    val hardwareTier: DeviceHardwareTier = DeviceHardwareTier.MID_RANGE,
    val userAdvisoryBanner: String? = null
)

data class ResourceManagerTelemetry(
    val nnueSha256Verifications: Int = 0,
    val nnueAutoRecoveries: Int = 0,
    val idleReleasesCount: Int = 0,
    val backgroundReleasesCount: Int = 0,
    val thermalThrottleEvents: Int = 0,
    val engineSwitchesCount: Int = 0,
    val memoryTrimEvents: Int = 0,
    val timeInterruptedSearches: Int = 0,
    val thermalInterruptedSearches: Int = 0
)

data class ResourceManagerSnapshot(
    val mode: PerformanceMode = PerformanceMode.SMART_AUTO,
    val health: DeviceHealthSnapshot = DeviceHealthSnapshot(),
    val budget: EffectiveEngineBudget = ThermalAndBatteryPolicy.computeBudget(
        mode = PerformanceMode.SMART_AUTO,
        custom = com.chessvoice.core.data.CustomPerformanceLimits(),
        health = DeviceHealthSnapshot()
    ),
    val states: Map<ManagedSubsystemId, ResourceLifecycleState> = ManagedSubsystemId.entries.associateWith {
        ResourceLifecycleState.OFF
    },
    val activeHeavySubsystem: ManagedSubsystemId? = null,
    val telemetry: ResourceManagerTelemetry = ResourceManagerTelemetry()
) {
    val activeNativeEngineState: ResourceLifecycleState
        get() = activeHeavySubsystem?.let { states[it] }
            ?: states[ManagedSubsystemId.STOCKFISH_19]?.takeIf { it != ResourceLifecycleState.OFF }
            ?: states[ManagedSubsystemId.RODENT_IV]
            ?: ResourceLifecycleState.OFF
}
