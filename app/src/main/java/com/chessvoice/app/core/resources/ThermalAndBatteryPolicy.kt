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
        val tier = health.hardwareTier
        val ramCapHashMb = when {
            health.isLowRamDevice || health.totalRamMb <= 2048L || health.memoryPressure >= MemoryPressureLevel.LOW -> 8
            health.totalRamMb <= 3584L || health.memoryPressure == MemoryPressureLevel.MODERATE -> 12
            health.totalRamMb <= 4608L -> 24
            health.totalRamMb <= 5500L -> 48
            else -> 64
        }

        // 1) Presupuesto base adaptativo low-end first (3 GB -> 4/6 GB -> 8+ GB, sin restricciones por marca)
        var threads: Int
        var hashMb: Int
        var moveTimeMs: Long
        var analysisTimeMs: Long
        var depthCap: Int? = null
        var sfIdleMs: Long
        var rodentIdleMs: Long
        var voskIdleMs: Long
        var reduceUiAnimations = tier == DeviceHardwareTier.LOW_END

        when (mode) {
            PerformanceMode.BATTERY_SAVER -> {
                threads = 1
                hashMb = minOf(16, ramCapHashMb)
                moveTimeMs = 450L
                analysisTimeMs = 220L
                sfIdleMs = 20_000L
                rodentIdleMs = 15_000L
                voskIdleMs = 30_000L
                reduceUiAnimations = true
            }
            PerformanceMode.SMART_AUTO -> {
                when (tier) {
                    DeviceHardwareTier.LOW_END -> {
                        // Referencia low-end first (3 GB RAM / 32-64 bit, p. ej. Galaxy A12): mínimo calor y RAM
                        threads = 1
                        hashMb = minOf(12, ramCapHashMb)
                        moveTimeMs = 700L
                        analysisTimeMs = 250L
                        sfIdleMs = 30_000L
                        rodentIdleMs = 20_000L
                        voskIdleMs = 45_000L
                    }
                    DeviceHardwareTier.MID_RANGE -> {
                        // Gama media (4–6 GB RAM, p. ej. Redmi Note 10 Pro): permite 2T / 64 MB / 1200 ms en niveles altos
                        threads = if (safeCores >= 6 && !health.isPowerSaveMode) 2 else 1
                        hashMb = minOf(64, ramCapHashMb)
                        moveTimeMs = 1200L
                        analysisTimeMs = 450L
                        sfIdleMs = 60_000L
                        rodentIdleMs = 35_000L
                        voskIdleMs = 90_000L
                    }
                    DeviceHardwareTier.HIGH_END -> {
                        // Gama alta (8+ GB RAM)
                        threads = if (safeCores >= 6 && !health.isPowerSaveMode) 2 else 1
                        hashMb = minOf(64, ramCapHashMb)
                        moveTimeMs = 1400L
                        analysisTimeMs = 550L
                        sfIdleMs = 90_000L
                        rodentIdleMs = 45_000L
                        voskIdleMs = 120_000L
                    }
                }
            }
            PerformanceMode.HIGH_PERFORMANCE -> {
                // Conservador: nunca satura todos los núcleos para proteger temperatura y UI
                threads = if (tier == DeviceHardwareTier.LOW_END) 1 else (safeCores / 2).coerceIn(1, 3)
                hashMb = minOf(if (tier == DeviceHardwareTier.LOW_END) 16 else 48, ramCapHashMb)
                moveTimeMs = if (tier == DeviceHardwareTier.LOW_END) 1200L else 2200L
                analysisTimeMs = if (tier == DeviceHardwareTier.LOW_END) 400L else 650L
                sfIdleMs = if (tier == DeviceHardwareTier.LOW_END) 60_000L else 150_000L
                rodentIdleMs = if (tier == DeviceHardwareTier.LOW_END) 35_000L else 75_000L
                voskIdleMs = if (tier == DeviceHardwareTier.LOW_END) 60_000L else 150_000L
            }
            PerformanceMode.CUSTOM -> {
                threads = custom.maxThreads.coerceIn(1, minOf(4, safeCores))
                hashMb = custom.maxHashMb.coerceIn(8, minOf(64, ramCapHashMb))
                moveTimeMs = custom.maxThinkingTimeMs.coerceIn(200L, 3000L)
                analysisTimeMs = minOf(custom.maxThinkingTimeMs.coerceIn(200L, 1200L), 800L)
                depthCap = custom.maxDepthCap?.coerceIn(4, 20)
                sfIdleMs = custom.idleTimeoutSeconds.coerceIn(15, 300) * 1000L
                rodentIdleMs = (sfIdleMs / 2L).coerceIn(15_000L, 120_000L)
                voskIdleMs = sfIdleMs.coerceIn(30_000L, 180_000L)
            }
        }

        val reasons = mutableListOf<String>()
        var throttleActive = false
        var allowAnalysis = true
        var advisory: String? = null

        // 2) Batería en modo ahorro del sistema o batería baja sin cargar
        val lowBatteryUnplugged = !health.isCharging && (health.batteryPercent != null && health.batteryPercent <= 18)
        if (health.isPowerSaveMode || lowBatteryUnplugged) {
            threads = 1
            hashMb = minOf(hashMb, 12)
            moveTimeMs = minOf(moveTimeMs, 500L)
            analysisTimeMs = minOf(analysisTimeMs, 220L)
            sfIdleMs = minOf(sfIdleMs, 20_000L)
            rodentIdleMs = minOf(rodentIdleMs, 15_000L)
            voskIdleMs = minOf(voskIdleMs, 30_000L)
            reduceUiAnimations = true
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
                voskIdleMs = 15_000L
                reduceUiAnimations = true
                throttleActive = true
                reasons += "Temperatura crítica (análisis suspendido)"
                advisory = "Dispositivo muy caliente: se pausó el análisis y se liberan motores tras cada jugada (dificultad intacta)."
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
                voskIdleMs = 20_000L
                reduceUiAnimations = true
                throttleActive = true
                reasons += "Temperatura alta (análisis intensivo suspendido)"
                advisory = "Temperatura elevada: análisis pausado temporalmente para enfriar el dispositivo."
            }
            effThermal >= ThermalLevel.MODERATE.severity -> {
                threads = 1
                hashMb = minOf(hashMb, 16)
                moveTimeMs = minOf(moveTimeMs, 450L)
                analysisTimeMs = minOf(analysisTimeMs, 220L)
                sfIdleMs = minOf(sfIdleMs, 25_000L)
                rodentIdleMs = minOf(rodentIdleMs, 20_000L)
                voskIdleMs = minOf(voskIdleMs, 45_000L)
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
                voskIdleMs = 0L
                reduceUiAnimations = true
                throttleActive = true
                reasons += "Memoria crítica"
                if (advisory == null) {
                    advisory = "Memoria disponible muy baja: usando modo ligero bajo demanda (sin cambiar dificultad)."
                }
            }
            MemoryPressureLevel.LOW -> {
                hashMb = minOf(hashMb, 12)
                sfIdleMs = minOf(sfIdleMs, 10_000L)
                rodentIdleMs = minOf(rodentIdleMs, 10_000L)
                voskIdleMs = minOf(voskIdleMs, 20_000L)
                reduceUiAnimations = true
                throttleActive = true
                reasons += "Memoria baja"
            }
            MemoryPressureLevel.MODERATE -> {
                hashMb = minOf(hashMb, 12)
                sfIdleMs = minOf(sfIdleMs, 30_000L)
                rodentIdleMs = minOf(rodentIdleMs, 20_000L)
                voskIdleMs = minOf(voskIdleMs, 45_000L)
            }
            MemoryPressureLevel.NORMAL -> Unit
        }

        // 5) Segundo plano: liberación inmediata
        if (!health.isInForeground) {
            sfIdleMs = 0L
            rodentIdleMs = 0L
            voskIdleMs = if (tier == DeviceHardwareTier.LOW_END) 0L else 15_000L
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
            throttleReason = reasons.takeIf { it.isNotEmpty() }?.joinToString(" · "),
            voskIdleTimeoutMs = voskIdleMs.coerceAtLeast(0L),
            useLightweightAudioPipeline = true,
            reduceUiAnimations = reduceUiAnimations,
            hardwareTier = tier,
            userAdvisoryBanner = advisory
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
        val capTimeMs = if (isAnalysis && budget.maxAnalysisTimeMs > 0L) {
            budget.maxAnalysisTimeMs
        } else if (isNodeBudgetedPersonality && !budget.thermalThrottleActive) {
            // Red de seguridad amplia para completar presupuestos deterministas de nodos
            // (especialmente Stockfish 19 en 2500–2700 y Rodent IV en 1450–2300) sin throttling falso.
            val desiredFloor = if ((config.nodesLimit ?: 0L) >= 250_000L) 2400L else 1500L
            maxOf(budget.maxMoveTimeMs, desiredFloor)
        } else {
            budget.maxMoveTimeMs
        }
        val effectiveMoveTime = config.moveTimeMs?.let {
            if (isNodeBudgetedPersonality && !budget.thermalThrottleActive) maxOf(it, capTimeMs)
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
