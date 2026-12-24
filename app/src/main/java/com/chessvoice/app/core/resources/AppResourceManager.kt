package com.chessvoice.app.core.resources

import com.chessvoice.core.data.CustomPerformanceLimits
import com.chessvoice.core.data.PerformanceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Contrato uniforme de control para subsistemas actuales (Stockfish 19, Rodent IV, Vosk, TTS, SQLite)
 * y futuros (Maia-3 5M, Supertonic 3 · Reina, Profesor IA, Cámara).
 */
interface ManagedSubsystemController {
    val id: ManagedSubsystemId
    fun cancelActiveWork()
    fun releaseResources()
}

/**
 * Administrador central de recursos de Reyes del Ajedrez:
 * - Gestiona los 7 estados explícitos del ciclo de vida por subsistema.
 * - Impone exclusión mutua entre cargas pesadas (`isHeavyCompute = true`).
 * - Aplica política adaptativa de inactividad: mantiene el motor preparado (`READY_IDLE`)
 *   durante el turno humano para evitar recargas repetitivas de Stockfish 19 (94 MiB NNUE),
 *   y libera automáticamente al vencer la ventana, terminar partida, cambiar de pantalla,
 *   pasar a segundo plano o sufrir presión térmica/memoria.
 */
class AppResourceManager(
    val healthMonitor: AndroidDeviceHealthMonitor,
    initialMode: PerformanceMode = PerformanceMode.SMART_AUTO,
    initialCustomLimits: CustomPerformanceLimits = CustomPerformanceLimits()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val controllers = ConcurrentHashMap<ManagedSubsystemId, ManagedSubsystemController>()
    private val stateMap = ConcurrentHashMap<ManagedSubsystemId, ResourceLifecycleState>().apply {
        ManagedSubsystemId.entries.forEach { put(it, ResourceLifecycleState.OFF) }
    }

    @Volatile
    private var currentMode: PerformanceMode = initialMode

    @Volatile
    private var currentCustomLimits: CustomPerformanceLimits = initialCustomLimits

    @Volatile
    private var activeHeavy: ManagedSubsystemId? = null

    @Volatile
    private var lastHeavyUsed: ManagedSubsystemId? = null

    @Volatile
    private var backgroundVoiceContinuityActive: Boolean = false

    @Volatile
    private var telemetry = ResourceManagerTelemetry()

    private var idleReaperJob: Job? = null
    private var voskIdleReaperJob: Job? = null
    private val stateLock = Any()

    private val _snapshot = MutableStateFlow(buildSnapshot())
    val snapshot: StateFlow<ResourceManagerSnapshot> = _snapshot.asStateFlow()

    init {
        healthMonitor.setOnHealthChanged { health ->
            onDeviceHealthUpdated(health)
        }
        publishSnapshot()
    }

    fun registerSubsystem(controller: ManagedSubsystemController) {
        controllers[controller.id] = controller
    }

    fun currentBudget(): EffectiveEngineBudget = _snapshot.value.budget

    fun updatePerformanceSettings(mode: PerformanceMode, custom: CustomPerformanceLimits) {
        currentMode = mode
        currentCustomLimits = custom
        val snap = publishSnapshot()
        // Si el nuevo modo redujo la ventana de inactividad a 0, liberar inmediatamente si está en reposo
        val heavy = activeHeavy
        if (heavy != null && stateMap[heavy] == ResourceLifecycleState.READY_IDLE) {
            scheduleIdleRelease(heavy, overrideTimeoutMs = resolveIdleTimeoutMs(heavy, snap.budget))
        }
    }

    fun reportState(id: ManagedSubsystemId, state: ResourceLifecycleState) {
        synchronized(stateLock) {
            stateMap[id] = state
            if (id.isHeavyCompute) {
                when (state) {
                    ResourceLifecycleState.LOADING,
                    ResourceLifecycleState.READY_IDLE,
                    ResourceLifecycleState.COMPUTING -> {
                        if (lastHeavyUsed != null && lastHeavyUsed != id) {
                            telemetry = telemetry.copy(engineSwitchesCount = telemetry.engineSwitchesCount + 1)
                        }
                        activeHeavy = id
                        lastHeavyUsed = id
                    }
                    ResourceLifecycleState.OFF,
                    ResourceLifecycleState.SUSPENDED -> {
                        if (activeHeavy == id) activeHeavy = null
                    }
                    else -> Unit
                }
            }
        }
        if (state == ResourceLifecycleState.COMPUTING || state == ResourceLifecycleState.LOADING) {
            cancelIdleReaper()
        }
        publishSnapshot()
    }

    /**
     * Garantiza exclusión mutua antes de activar un subsistema pesado (`Stockfish 19`, `Rodent IV`,
     * o en el futuro `Maia-3 5M`, `Supertonic 3 · Reina`, `Cámara`).
     */
    fun prepareForHeavySubsystem(target: ManagedSubsystemId) {
        cancelIdleReaper()
        val toRelease = controllers.values.filter { it.id.isHeavyCompute && it.id != target }
        for (other in toRelease) {
            val st = stateMap[other.id] ?: ResourceLifecycleState.OFF
            if (st != ResourceLifecycleState.OFF) {
                reportState(other.id, ResourceLifecycleState.RELEASING)
                runCatching { other.cancelActiveWork() }
                runCatching { other.releaseResources() }
                reportState(other.id, ResourceLifecycleState.OFF)
            }
        }
    }

    /**
     * Llamado al finalizar una jugada de motor para pasar a `READY_IDLE` con política de inactividad adaptativa.
     */
    fun onHeavyComputeFinished(id: ManagedSubsystemId, gameIsOver: Boolean = false) {
        val snap = publishSnapshot()
        val timeoutMs = if (gameIsOver) {
            minOf(resolveIdleTimeoutMs(id, snap.budget), 10_000L)
        } else {
            resolveIdleTimeoutMs(id, snap.budget)
        }
        if (timeoutMs <= 0L) {
            releaseSubsystemNow(id, isIdleRelease = true)
        } else {
            reportState(id, ResourceLifecycleState.READY_IDLE)
            scheduleIdleRelease(id, overrideTimeoutMs = timeoutMs)
        }
    }

    fun onUserTurnStarted() {
        // Garantizar que ningún motor siga calculando durante el turno humano
        for (ctrl in controllers.values) {
            if (ctrl.id.isHeavyCompute && stateMap[ctrl.id] == ResourceLifecycleState.COMPUTING) {
                runCatching { ctrl.cancelActiveWork() }
                reportState(ctrl.id, ResourceLifecycleState.READY_IDLE)
            }
        }
        val heavy = activeHeavy
        if (heavy != null && stateMap[heavy] == ResourceLifecycleState.READY_IDLE) {
            scheduleIdleRelease(heavy, overrideTimeoutMs = resolveIdleTimeoutMs(heavy, currentBudget()))
        }
    }

    fun onGameEnded() {
        val heavy = activeHeavy ?: return
        if (stateMap[heavy] == ResourceLifecycleState.READY_IDLE) {
            scheduleIdleRelease(heavy, overrideTimeoutMs = 8_000L)
        }
    }

    fun onScreenChanged(
        engineScreenActive: Boolean,
        physicalBoardActive: Boolean,
        voiceScreenActive: Boolean = engineScreenActive || physicalBoardActive
    ) {
        healthMonitor.setPhysicalBoardMode(physicalBoardActive)
        if (!engineScreenActive) {
            // Al abandonar pantallas de partida/análisis, cancelar cálculos y liberar tras breve gracia (5 s)
            for (ctrl in controllers.values) {
                if (ctrl.id.isHeavyCompute) {
                    runCatching { ctrl.cancelActiveWork() }
                }
            }
            val heavy = activeHeavy
            if (heavy != null && stateMap[heavy] != ResourceLifecycleState.OFF) {
                scheduleIdleRelease(heavy, overrideTimeoutMs = 5_000L)
            }
        }
        if (voiceScreenActive) {
            cancelVoskIdleReaper()
        } else {
            val voskState = stateMap[ManagedSubsystemId.VOSK_ASR] ?: ResourceLifecycleState.OFF
            if (voskState != ResourceLifecycleState.OFF && voskState != ResourceLifecycleState.SUSPENDED) {
                scheduleVoskIdleRelease(currentBudget().voskIdleTimeoutMs)
            }
        }
    }

    fun setBackgroundVoiceContinuityActive(active: Boolean) {
        backgroundVoiceContinuityActive = active
        if (active) {
            cancelVoskIdleReaper()
        }
    }

    fun isBackgroundVoiceContinuityActive(): Boolean = backgroundVoiceContinuityActive

    fun onAppPaused() {
        if (backgroundVoiceContinuityActive) {
            // En Tablero físico / A ciegas con continuidad autorizada, permitir completar el turno rival
            // sin cancelar la búsqueda en curso ni cerrar Vosk; el motor se liberará en turno humano.
            return
        }
        for (ctrl in controllers.values) {
            if (ctrl.id.isHeavyCompute) {
                runCatching { ctrl.cancelActiveWork() }
                if (stateMap[ctrl.id] == ResourceLifecycleState.COMPUTING) {
                    reportState(ctrl.id, ResourceLifecycleState.SUSPENDED)
                }
            }
        }
    }

    fun onAppBackgrounded() {
        cancelIdleReaper()
        cancelVoskIdleReaper()
        healthMonitor.setForeground(false)
        if (backgroundVoiceContinuityActive) {
            // Mantener Vosk activo para comandos/jugadas por voz con pantalla apagada,
            // pero liberar inmediatamente cualquier motor pesado ocioso (NUNCA mantenerlo corriendo en turno humano).
            for (ctrl in controllers.values) {
                if (ctrl.id.isHeavyCompute && stateMap[ctrl.id] == ResourceLifecycleState.READY_IDLE) {
                    releaseSubsystemNow(ctrl.id, isIdleRelease = true)
                }
            }
            publishSnapshot()
            return
        }
        releaseAllHeavySubsystems(isBackground = true)
        controllers[ManagedSubsystemId.OPENING_SQLITE]?.let { sql ->
            runCatching { sql.releaseResources() }
            reportState(ManagedSubsystemId.OPENING_SQLITE, ResourceLifecycleState.SUSPENDED)
        }
        val voskTimeout = currentBudget().voskIdleTimeoutMs
        val voskState = stateMap[ManagedSubsystemId.VOSK_ASR] ?: ResourceLifecycleState.OFF
        if (voskState != ResourceLifecycleState.OFF && voskState != ResourceLifecycleState.SUSPENDED) {
            if (voskTimeout <= 0L) {
                controllers[ManagedSubsystemId.VOSK_ASR]?.let { vosk ->
                    runCatching { vosk.releaseResources() }
                    reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.SUSPENDED)
                }
            } else {
                scheduleVoskIdleRelease(voskTimeout)
            }
        }
    }

    fun onAppForegrounded() {
        cancelVoskIdleReaper()
        healthMonitor.setForeground(true)
        publishSnapshot()
    }

    fun onTrimMemory(level: Int) {
        synchronized(stateLock) {
            telemetry = telemetry.copy(memoryTrimEvents = telemetry.memoryTrimEvents + 1)
        }
        val health = healthMonitor.onTrimMemory(level)
        if (health.memoryPressure >= MemoryPressureLevel.LOW) {
            releaseAllHeavySubsystems(isBackground = !health.isInForeground)
            controllers[ManagedSubsystemId.OPENING_SQLITE]?.let { sql ->
                runCatching { sql.releaseResources() }
                reportState(ManagedSubsystemId.OPENING_SQLITE, ResourceLifecycleState.SUSPENDED)
            }
        }
        if (health.memoryPressure >= MemoryPressureLevel.CRITICAL && !health.isPhysicalBoardMode) {
            controllers[ManagedSubsystemId.VOSK_ASR]?.let { vosk ->
                runCatching { vosk.releaseResources() }
                reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.SUSPENDED)
            }
        }
        publishSnapshot()
    }

    fun recordNnueVerification(reextracted: Boolean) {
        synchronized(stateLock) {
            telemetry = telemetry.copy(
                nnueSha256Verifications = telemetry.nnueSha256Verifications + 1,
                nnueAutoRecoveries = telemetry.nnueAutoRecoveries + if (reextracted) 1 else 0
            )
        }
        publishSnapshot()
    }

    fun recordSearchInterruption(thermal: Boolean) {
        synchronized(stateLock) {
            telemetry = if (thermal) {
                telemetry.copy(
                    thermalInterruptedSearches = telemetry.thermalInterruptedSearches + 1,
                    timeInterruptedSearches = telemetry.timeInterruptedSearches + 1
                )
            } else {
                telemetry.copy(timeInterruptedSearches = telemetry.timeInterruptedSearches + 1)
            }
        }
        publishSnapshot()
    }

    fun releaseSubsystemNow(id: ManagedSubsystemId, isIdleRelease: Boolean = false) {
        val ctrl = controllers[id] ?: return
        val current = stateMap[id] ?: ResourceLifecycleState.OFF
        if (current == ResourceLifecycleState.OFF) return
        reportState(id, ResourceLifecycleState.RELEASING)
        runCatching { ctrl.cancelActiveWork() }
        runCatching { ctrl.releaseResources() }
        synchronized(stateLock) {
            if (isIdleRelease) {
                telemetry = telemetry.copy(idleReleasesCount = telemetry.idleReleasesCount + 1)
            }
        }
        reportState(id, ResourceLifecycleState.OFF)
    }

    fun releaseAllHeavySubsystems(isBackground: Boolean = false) {
        cancelIdleReaper()
        var releasedAny = false
        for (ctrl in controllers.values) {
            if (ctrl.id.isHeavyCompute) {
                val st = stateMap[ctrl.id] ?: ResourceLifecycleState.OFF
                if (st != ResourceLifecycleState.OFF) {
                    reportState(ctrl.id, ResourceLifecycleState.RELEASING)
                    runCatching { ctrl.cancelActiveWork() }
                    runCatching { ctrl.releaseResources() }
                    reportState(ctrl.id, ResourceLifecycleState.OFF)
                    releasedAny = true
                }
            }
        }
        if (releasedAny && isBackground) {
            synchronized(stateLock) {
                telemetry = telemetry.copy(backgroundReleasesCount = telemetry.backgroundReleasesCount + 1)
            }
            publishSnapshot()
        }
    }

    fun close() {
        cancelIdleReaper()
        cancelVoskIdleReaper()
        healthMonitor.close()
        scope.cancel()
    }

    private fun onDeviceHealthUpdated(health: DeviceHealthSnapshot) {
        val budget = ThermalAndBatteryPolicy.computeBudget(currentMode, currentCustomLimits, health)
        if (budget.thermalThrottleActive) {
            synchronized(stateLock) {
                telemetry = telemetry.copy(thermalThrottleEvents = telemetry.thermalThrottleEvents + 1)
            }
        }
        // Si la temperatura es crítica o la memoria es crítica, liberar motores ociosos inmediatamente
        if (health.effectiveThermalSeverity >= ThermalLevel.CRITICAL.severity ||
            health.memoryPressure >= MemoryPressureLevel.CRITICAL
        ) {
            val heavy = activeHeavy
            if (heavy != null && stateMap[heavy] == ResourceLifecycleState.READY_IDLE) {
                releaseSubsystemNow(heavy, isIdleRelease = true)
            }
        }
        publishSnapshot()
    }

    private fun resolveIdleTimeoutMs(id: ManagedSubsystemId, budget: EffectiveEngineBudget): Long = when (id) {
        ManagedSubsystemId.STOCKFISH_19 -> budget.stockfishIdleTimeoutMs
        ManagedSubsystemId.RODENT_IV -> budget.rodentIdleTimeoutMs
        else -> minOf(budget.rodentIdleTimeoutMs, 30_000L)
    }

    private fun scheduleIdleRelease(id: ManagedSubsystemId, overrideTimeoutMs: Long) {
        cancelIdleReaper()
        if (overrideTimeoutMs <= 0L) {
            releaseSubsystemNow(id, isIdleRelease = true)
            return
        }
        idleReaperJob = scope.launch {
            delay(overrideTimeoutMs)
            val st = stateMap[id] ?: ResourceLifecycleState.OFF
            if (st == ResourceLifecycleState.READY_IDLE || st == ResourceLifecycleState.SUSPENDED) {
                releaseSubsystemNow(id, isIdleRelease = true)
            }
        }
    }

    private fun cancelIdleReaper() {
        idleReaperJob?.cancel()
        idleReaperJob = null
    }

    private fun scheduleVoskIdleRelease(timeoutMs: Long) {
        cancelVoskIdleReaper()
        if (timeoutMs <= 0L) {
            controllers[ManagedSubsystemId.VOSK_ASR]?.let { vosk ->
                runCatching { vosk.releaseResources() }
                reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.SUSPENDED)
            }
            return
        }
        voskIdleReaperJob = scope.launch {
            delay(timeoutMs)
            val st = stateMap[ManagedSubsystemId.VOSK_ASR] ?: ResourceLifecycleState.OFF
            if (st == ResourceLifecycleState.READY_IDLE) {
                controllers[ManagedSubsystemId.VOSK_ASR]?.let { vosk ->
                    runCatching { vosk.releaseResources() }
                    reportState(ManagedSubsystemId.VOSK_ASR, ResourceLifecycleState.SUSPENDED)
                }
            }
        }
    }

    private fun cancelVoskIdleReaper() {
        voskIdleReaperJob?.cancel()
        voskIdleReaperJob = null
    }

    private fun buildSnapshot(): ResourceManagerSnapshot {
        val health = healthMonitor.snapshot.value
        val budget = ThermalAndBatteryPolicy.computeBudget(currentMode, currentCustomLimits, health)
        return ResourceManagerSnapshot(
            mode = currentMode,
            health = health,
            budget = budget,
            states = stateMap.toMap(),
            activeHeavySubsystem = activeHeavy,
            telemetry = telemetry
        )
    }

    private fun publishSnapshot(): ResourceManagerSnapshot {
        val next = buildSnapshot()
        _snapshot.value = next
        return next
    }
}
