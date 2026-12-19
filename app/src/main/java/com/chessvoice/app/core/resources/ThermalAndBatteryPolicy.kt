package com.chessvoice.app.core.resources

import com.chessvoice.core.data.CustomPerformanceLimits
import com.chessvoice.core.data.PerformanceMode
import com.chessvoice.core.engine.EngineSearchConfig

/**
 * Política determinista de rendimiento, batería, temperatura y memoria.
 *
 * Garantías:
 * 1. Todos los modos (incluido Alto rendimiento y Personalizado) respetan los límites térmicos y de memoria.
 * 2. Nunca modifica silenciosamente el estilo ni la dificultad nominal de una personalidad
 *    (`targetElo`, `skillLevel`, `uciOptions`, `multiPv` permanecen intactos).
 * 3. Reduce la carga de forma progresiva ante presión térmica/batería y suspende análisis intensivos
 *    en condiciones severas o críticas.
 */
object ThermalAndBatteryPolicy {

    fun computeBudget(
        mode: PerformanceMode,
        custom: CustomPerformanceLimits,
        health: DeviceHealthSnapshot
    ): EffectiveEngineBudget {
        val safeCores = health.cpuCores.coerceAtLeast(1)
        val ramCapHashMb = when {
            health.totalRamMb <= 2048L || health.memoryPressure >= MemoryPressureLevel.LOW -> 8
            health.totalRamMb <= 3500L || health.memoryPressure == MemoryPressureLevel.MODERATE -> 16
            health.totalRamMb <= 5500L -> 32
            else -> 48
        }

        // 1) Presupuesto base según el modo seleccionado
        var threads: Int
        var hashMb: Int
        var moveTimeMs: Long
        var analysisTimeMs: Long
        var depthCap: Int? = null
        var sfIdleMs: Long
        var rodentIdleMs: Long

        when (mode) {
            PerformanceMode.BATTERY_SAVER -> {
                threads = 1
                hashMb = minOf(16, ramCapHashMb)
                moveTimeMs = 450L
                analysisTimeMs = 250L
                sfIdleMs = 25_000L
                rodentIdleMs = 20_000L
            }
            PerformanceMode.SMART_AUTO -> {
                threads = if (safeCores >= 6 && !health.isPowerSaveMode) 2 else 1
                hashMb = minOf(24, ramCapHashMb)
                moveTimeMs = 900L
                analysisTimeMs = 350L
                sfIdleMs = 90_000L
                rodentIdleMs = 45_000L
            }
            PerformanceMode.HIGH_PERFORMANCE -> {
                // Conservador: nunca satura todos los núcleos para proteger temperatura y UI
                threads = (safeCores / 2).coerceIn(1, 3)
                hashMb = minOf(48, ramCapHashMb)
                moveTimeMs = 2200L
                analysisTimeMs = 650L
                sfIdleMs = 150_000L
                rodentIdleMs = 75_000L
            }
            PerformanceMode.CUSTOM -> {
                threads = custom.maxThreads.coerceIn(1, minOf(4, safeCores))
                hashMb = custom.maxHashMb.coerceIn(8, minOf(64, ramCapHashMb))
                moveTimeMs = custom.maxThinkingTimeMs.coerceIn(200L, 3000L)
                analysisTimeMs = minOf(custom.maxThinkingTimeMs.coerceIn(200L, 1200L), 800L)
                depthCap = custom.maxDepthCap?.coerceIn(4, 20)
                sfIdleMs = custom.idleTimeoutSeconds.coerceIn(15, 300) * 1000L
                rodentIdleMs = (sfIdleMs / 2L).coerceIn(15_000L, 120_000L)
            }
        }

        val reasons = mutableListOf<String>()
        var throttleActive = false
        var allowAnalysis = true

        // 2) Batería en modo ahorro del sistema o batería baja sin cargar
        val lowBatteryUnplugged = !health.isCharging && (health.batteryPercent != null && health.batteryPercent <= 18)
        if (health.isPowerSaveMode || lowBatteryUnplugged) {
            threads = 1
            hashMb = minOf(hashMb, 16)
            moveTimeMs = minOf(moveTimeMs, 500L)
            analysisTimeMs = minOf(analysisTimeMs, 220L)
            sfIdleMs = minOf(sfIdleMs, 25_000L)
            rodentIdleMs = minOf(rodentIdleMs, 20_000L)
            throttleActive = true
            reasons += if (health.isPowerSaveMode) "Ahorro de batería del sistema" else "Batería baja (${health.batteryPercent}%)"
        }

        // 3) Protección térmica progresiva (OBLIGATORIA en todos los modos)
        val effThermal = health.effectiveThermalSeverity
        when {
            effThermal >= ThermalLevel.CRITICAL.severity -> {
                threads = 1
                hashMb = 8
                moveTimeMs = minOf(moveTimeMs, 180L)
                analysisTimeMs = 0L
                depthCap = minOfNullable(depthCap, 8)
                allowAnalysis = false
                sfIdleMs = 0L // Liberación inmediata tras jugada
                rodentIdleMs = 0L
                throttleActive = true
                reasons += "Temperatura crítica (análisis suspendido)"
            }
            effThermal >= ThermalLevel.SEVERE.severity -> {
                threads = 1
                hashMb = minOf(hashMb, 12)
                moveTimeMs = minOf(moveTimeMs, 280L)
                analysisTimeMs = 0L
                depthCap = minOfNullable(depthCap, 10)
                allowAnalysis = false
                sfIdleMs = 5_000L
                rodentIdleMs = 5_000L
                throttleActive = true
                reasons += "Temperatura alta (análisis intensivo suspendido)"
            }
            effThermal >= ThermalLevel.MODERATE.severity -> {
                threads = 1
                hashMb = minOf(hashMb, 16)
                moveTimeMs = minOf(moveTimeMs, 450L)
                analysisTimeMs = minOf(analysisTimeMs, 220L)
                sfIdleMs = minOf(sfIdleMs, 30_000L)
                rodentIdleMs = minOf(rodentIdleMs, 20_000L)
                throttleActive = true
                reasons += "Temperatura moderada (carga reducida)"
            }
            effThermal >= ThermalLevel.LIGHT.severity -> {
                threads = minOf(threads, 2)
                moveTimeMs = minOf(moveTimeMs, 1200L)
                sfIdleMs = (sfIdleMs * 3L) / 4L
            }
        }

        // 4) Presión de memoria
        when (health.memoryPressure) {
            MemoryPressureLevel.CRITICAL -> {
                threads = 1
                hashMb = 8
                allowAnalysis = false
                sfIdleMs = 0L
                rodentIdleMs = 0L
                throttleActive = true
                reasons += "Memoria crítica"
            }
            MemoryPressureLevel.LOW -> {
                hashMb = minOf(hashMb, 12)
                sfIdleMs = minOf(sfIdleMs, 10_000L)
                rodentIdleMs = minOf(rodentIdleMs, 10_000L)
                throttleActive = true
                reasons += "Memoria baja"
            }
            MemoryPressureLevel.MODERATE -> {
                hashMb = minOf(hashMb, 16)
                sfIdleMs = minOf(sfIdleMs, 35_000L)
                rodentIdleMs = minOf(rodentIdleMs, 25_000L)
            }
            MemoryPressureLevel.NORMAL -> Unit
        }

        // 5) Segundo plano: liberación inmediata
        if (!health.isInForeground) {
            sfIdleMs = 0L
            rodentIdleMs = 0L
            allowAnalysis = false
        }

        return EffectiveEngineBudget(
            maxThreads = threads.coerceAtLeast(1),
            maxHashMb = hashMb.coerceIn(8, 64),
            maxMoveTimeMs = moveTimeMs.coerceAtLeast(150L),
            maxAnalysisTimeMs = analysisTimeMs.coerceAtLeast(0L),
            maxDepthCap = depthCap,
            allowIntensiveAnalysis = allowAnalysis,
            stockfishIdleTimeoutMs = sfIdleMs.coerceAtLeast(0L),
            rodentIdleTimeoutMs = rodentIdleMs.coerceAtLeast(0L),
            thermalThrottleActive = throttleActive,
            throttleReason = reasons.takeIf { it.isNotEmpty() }?.joinToString(" · ")
        )
    }

    /**
     * Aplica límites de recursos (`threads`, `hashMb`, `moveTimeMs` y tope de profundidad
     * de emergencia/personalizado) sin alterar NUNCA `targetElo`, `skillLevel`, `uciOptions` ni `multiPv`.
     *
     * Consistencia entre dispositivos (AUT-11B):
     * - En partidas calibradas contra personalidades (`!isAnalysis && config.nodesLimit != null`),
     *   fija `threads = 1` y `hashMb = minOf(16, budget.maxHashMb)` preservando `nodesLimit` para que
     *   Ahorro de batería, Inteligente y Alto rendimiento evalúen exactamente el mismo árbol de nodos
     *   sin deriva de fuerza; `moveTimeMs` actúa únicamente como red de seguridad térmica/de reloj.
     */
    fun applyBudgetToConfig(
        config: EngineSearchConfig,
        budget: EffectiveEngineBudget,
        isAnalysis: Boolean = false
    ): EngineSearchConfig {
        val isNodeBudgetedPersonality = !isAnalysis && config.nodesLimit != null
        val isRodentLowNps = config.enginePreference == com.chessvoice.core.engine.RODENT_ID &&
            (config.targetElo ?: 2800) <= 1650
        val capTimeMs = if (isAnalysis && budget.maxAnalysisTimeMs > 0L) {
            budget.maxAnalysisTimeMs
        } else if (isNodeBudgetedPersonality && !budget.thermalThrottleActive) {
            if (isRodentLowNps) minOf(maxOf(budget.maxMoveTimeMs, 550L), 650L)
            else maxOf(budget.maxMoveTimeMs, 1500L)
        } else {
            budget.maxMoveTimeMs
        }
        val effectiveMoveTime = config.moveTimeMs?.let {
            if (isRodentLowNps) minOf(it, capTimeMs)
            else if (isNodeBudgetedPersonality && !budget.thermalThrottleActive) maxOf(it, capTimeMs)
            else minOf(it, capTimeMs)
        } ?: capTimeMs
        val effectiveDepth = when {
            budget.maxDepthCap == null -> config.depthLimit
            config.depthLimit == null -> budget.maxDepthCap
            else -> minOf(config.depthLimit!!, budget.maxDepthCap)
        }
        val effectiveThreads = if (isNodeBudgetedPersonality) {
            1
        } else {
            config.threads.coerceIn(1, budget.maxThreads)
        }
        val effectiveHash = if (isNodeBudgetedPersonality) {
            minOf(16, budget.maxHashMb).coerceAtLeast(8)
        } else {
            config.hashMb.coerceIn(8, budget.maxHashMb)
        }
        return config.copy(
            threads = effectiveThreads,
            hashMb = effectiveHash,
            moveTimeMs = effectiveMoveTime.coerceAtLeast(120L),
            depthLimit = effectiveDepth
            // targetElo, skillLevel, multiPv, nodesLimit, enginePreference y uciOptions se preservan íntegros
        )
    }

    private fun minOfNullable(a: Int?, b: Int): Int = if (a == null) b else minOf(a, b)
}
