package com.chessvoice.app.core.resources

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitor de salud del dispositivo Android (API 26–37) usando APIs públicas oficiales:
 * - Thermal Status (API 29+) y Thermal Headroom con muestreo espaciado >= 15 s (API 30+).
 * - Battery Saver (`PowerManager.isPowerSaveMode`) y nivel/estado de carga (`BatteryManager`).
 * - Presión de memoria (`ActivityManager.MemoryInfo` + `ComponentCallbacks2.onTrimMemory`).
 * - Ciclo de vida en primer/segundo plano y modo tablero físico.
 */
class AndroidDeviceHealthMonitor(
    context: Context
) {
    private val appContext = context.applicationContext
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

    @Volatile
    private var lastHeadroomQueryMs: Long = 0L

    @Volatile
    private var cachedHeadroom: Float? = null

    @Volatile
    private var cachedOemThresholds: Map<ThermalLevel, Float>? = null

    @Volatile
    private var latestTrimPressure: MemoryPressureLevel = MemoryPressureLevel.NORMAL

    @Volatile
    private var isInForeground: Boolean = true

    @Volatile
    private var isPhysicalBoardMode: Boolean = false

    @Volatile
    private var simulatedThermalOverride: ThermalLevel? = null

    @Volatile
    private var simulatedPowerSaveOverride: Boolean? = null

    @Volatile
    private var simulatedMemoryOverride: MemoryPressureLevel? = null

    private var thermalListener: Any? = null
    private var onHealthChangedCallback: ((DeviceHealthSnapshot) -> Unit)? = null

    private val isLowRamDeviceCached: Boolean by lazy {
        runCatching { activityManager?.isLowRamDevice == true }.getOrDefault(false)
    }

    private val is64BitAbiCached: Boolean by lazy {
        Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
    }

    private val _snapshot = MutableStateFlow(readFastStartupHealthInternal())
    val snapshot: StateFlow<DeviceHealthSnapshot> = _snapshot.asStateFlow()

    init {
        registerThermalListenerIfSupported()
    }

    fun setOnHealthChanged(callback: (DeviceHealthSnapshot) -> Unit) {
        onHealthChangedCallback = callback
    }

    fun refresh(): DeviceHealthSnapshot {
        val next = readCurrentHealthInternal()
        _snapshot.value = next
        onHealthChangedCallback?.invoke(next)
        return next
    }

    fun setForeground(foreground: Boolean): DeviceHealthSnapshot {
        isInForeground = foreground
        if (foreground && latestTrimPressure != MemoryPressureLevel.NORMAL) {
            // Al volver a primer plano, reevaluamos la presión de memoria real del sistema
            latestTrimPressure = MemoryPressureLevel.NORMAL
        }
        return refresh()
    }

    fun setPhysicalBoardMode(active: Boolean): DeviceHealthSnapshot {
        isPhysicalBoardMode = active
        return refresh()
    }

    @Suppress("DEPRECATION")
    fun onTrimMemory(level: Int): DeviceHealthSnapshot {
        latestTrimPressure = when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> MemoryPressureLevel.CRITICAL
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> MemoryPressureLevel.CRITICAL
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> MemoryPressureLevel.LOW
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> MemoryPressureLevel.LOW
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> MemoryPressureLevel.MODERATE
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> MemoryPressureLevel.MODERATE
            else -> MemoryPressureLevel.NORMAL
        }
        return refresh()
    }

    /** Solo para pruebas automatizadas de estrés térmico/batería/memoria. */
    fun setSimulationOverridesForTest(
        thermal: ThermalLevel? = null,
        powerSave: Boolean? = null,
        memoryPressure: MemoryPressureLevel? = null
    ): DeviceHealthSnapshot {
        simulatedThermalOverride = thermal
        simulatedPowerSaveOverride = powerSave
        simulatedMemoryOverride = memoryPressure
        return refresh()
    }

    fun close() {
        unregisterThermalListenerIfSupported()
        onHealthChangedCallback = null
    }

    private fun registerThermalListenerIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = powerManager ?: return
            val listener = PowerManager.OnThermalStatusChangedListener { _ ->
                refresh()
            }
            runCatching {
                pm.addThermalStatusListener(listener)
                thermalListener = listener
            }
        }
    }

    private fun unregisterThermalListenerIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = powerManager ?: return
            val listener = thermalListener as? PowerManager.OnThermalStatusChangedListener ?: return
            runCatching { pm.removeThermalStatusListener(listener) }
            thermalListener = null
        }
    }

    /**
     * Lectura ultraligera para el hilo principal en arranque en frío (< 1 ms):
     * evita Binder IPCs lentos (`getThermalHeadroom`, `registerReceiver(BATTERY_CHANGED)`) antes del 1.er frame.
     */
    private fun readFastStartupHealthInternal(): DeviceHealthSnapshot {
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { activityManager?.getMemoryInfo(memInfo) }
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).takeIf { it > 0L } ?: 4096L
        val availRamMb = (memInfo.availMem / (1024L * 1024L)).takeIf { it > 0L } ?: 2048L
        val systemMemPressure = when {
            memInfo.lowMemory || availRamMb < 220L -> MemoryPressureLevel.CRITICAL
            availRamMb < 450L -> MemoryPressureLevel.LOW
            availRamMb < 850L -> MemoryPressureLevel.MODERATE
            else -> MemoryPressureLevel.NORMAL
        }
        return DeviceHealthSnapshot(
            thermalLevel = ThermalLevel.NONE,
            thermalHeadroom = null,
            oemThermalThresholds = emptyMap(),
            isPowerSaveMode = false,
            batteryPercent = null,
            isCharging = false,
            memoryPressure = systemMemPressure,
            availableRamMb = availRamMb,
            totalRamMb = totalRamMb,
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            isLowRamDevice = isLowRamDeviceCached,
            is64BitAbi = is64BitAbiCached,
            isInForeground = isInForeground,
            isPhysicalBoardMode = isPhysicalBoardMode
        )
    }

    private fun readCurrentHealthInternal(): DeviceHealthSnapshot {
        val thermal = simulatedThermalOverride ?: readThermalLevel()
        val headroom = if (simulatedThermalOverride != null) null else readThermalHeadroomThrottled()
        val oemThresholds = readOemThermalThresholdsOnce()
        val powerSave = simulatedPowerSaveOverride ?: runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
        val (batteryPct, charging) = readBatteryInfo()
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { activityManager?.getMemoryInfo(memInfo) }
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).takeIf { it > 0L } ?: 4096L
        val availRamMb = (memInfo.availMem / (1024L * 1024L)).takeIf { it > 0L } ?: 2048L

        val systemMemPressure = when {
            memInfo.lowMemory || availRamMb < 220L -> MemoryPressureLevel.CRITICAL
            availRamMb < 450L -> MemoryPressureLevel.LOW
            availRamMb < 850L -> MemoryPressureLevel.MODERATE
            else -> MemoryPressureLevel.NORMAL
        }
        val effectiveMemPressure = simulatedMemoryOverride ?: if (latestTrimPressure.severity >= systemMemPressure.severity) {
            latestTrimPressure
        } else {
            systemMemPressure
        }

        return DeviceHealthSnapshot(
            thermalLevel = thermal,
            thermalHeadroom = headroom,
            oemThermalThresholds = oemThresholds,
            isPowerSaveMode = powerSave,
            batteryPercent = batteryPct,
            isCharging = charging,
            memoryPressure = effectiveMemPressure,
            availableRamMb = availRamMb,
            totalRamMb = totalRamMb,
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            isLowRamDevice = isLowRamDeviceCached,
            is64BitAbi = is64BitAbiCached,
            isInForeground = isInForeground,
            isPhysicalBoardMode = isPhysicalBoardMode
        )
    }

    private fun readThermalLevel(): ThermalLevel {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return ThermalLevel.NONE
        val status = runCatching { powerManager?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE }
            .getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        return when (status) {
            PowerManager.THERMAL_STATUS_NONE -> ThermalLevel.NONE
            PowerManager.THERMAL_STATUS_LIGHT -> ThermalLevel.LIGHT
            PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.MODERATE
            PowerManager.THERMAL_STATUS_SEVERE -> ThermalLevel.SEVERE
            else -> ThermalLevel.CRITICAL // CRITICAL / EMERGENCY / SHUTDOWN
        }
    }

    private fun readOemThermalThresholdsOnce(): Map<ThermalLevel, Float> {
        cachedOemThresholds?.let { return it }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            cachedOemThresholds = emptyMap()
            return emptyMap()
        }
        val mapped = runCatching {
            val raw = powerManager?.getThermalHeadroomThresholds().orEmpty()
            val out = LinkedHashMap<ThermalLevel, Float>()
            raw[PowerManager.THERMAL_STATUS_LIGHT]?.takeIf { !it.isNaN() }?.let { out[ThermalLevel.LIGHT] = it }
            raw[PowerManager.THERMAL_STATUS_MODERATE]?.takeIf { !it.isNaN() }?.let { out[ThermalLevel.MODERATE] = it }
            raw[PowerManager.THERMAL_STATUS_SEVERE]?.takeIf { !it.isNaN() }?.let { out[ThermalLevel.SEVERE] = it }
            raw[PowerManager.THERMAL_STATUS_CRITICAL]?.takeIf { !it.isNaN() }?.let { out[ThermalLevel.CRITICAL] = it }
            out.toMap()
        }.getOrDefault(emptyMap())
        cachedOemThresholds = mapped
        return mapped
    }

    private fun readThermalHeadroomThrottled(): Float? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val now = SystemClock.elapsedRealtime()
        if (lastHeadroomQueryMs > 0L && (now - lastHeadroomQueryMs) < 15_000L) {
            return cachedHeadroom
        }
        lastHeadroomQueryMs = now
        val value = runCatching { powerManager?.getThermalHeadroom(10) }.getOrNull()
        if (value != null && !value.isNaN() && value >= 0f) {
            cachedHeadroom = value
        }
        return cachedHeadroom
    }

    private fun readBatteryInfo(): Pair<Int?, Boolean> {
        val pct = runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { it in 1..100 }
        }.getOrNull()
        val charging = runCatching {
            val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        }.getOrDefault(false)
        return pct to charging
    }
}
