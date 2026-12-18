package com.chessvoice.app.core.resources

import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.CustomPerformanceLimits
import com.chessvoice.core.data.FileAppPreferencesStore
import com.chessvoice.core.data.PerformanceMode
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.RODENT_ID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ThermalAndBatteryPolicyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val coolHealthyDevice = DeviceHealthSnapshot(
        thermalLevel = ThermalLevel.NONE,
        thermalHeadroom = 0.25f,
        isPowerSaveMode = false,
        batteryPercent = 82,
        isCharging = false,
        memoryPressure = MemoryPressureLevel.NORMAL,
        availableRamMb = 3200L,
        totalRamMb = 6144L,
        cpuCores = 8,
        isInForeground = true
    )

    @Test
    fun allFourPerformanceModesRespectHierarchyAndConservativeLimits() {
        val custom = CustomPerformanceLimits(
            maxThreads = 3,
            maxHashMb = 40,
            maxThinkingTimeMs = 1500L,
            maxDepthCap = 14,
            idleTimeoutSeconds = 120
        )
        val saver = ThermalAndBatteryPolicy.computeBudget(PerformanceMode.BATTERY_SAVER, custom, coolHealthyDevice)
        val smart = ThermalAndBatteryPolicy.computeBudget(PerformanceMode.SMART_AUTO, custom, coolHealthyDevice)
        val high = ThermalAndBatteryPolicy.computeBudget(PerformanceMode.HIGH_PERFORMANCE, custom, coolHealthyDevice)
        val cust = ThermalAndBatteryPolicy.computeBudget(PerformanceMode.CUSTOM, custom, coolHealthyDevice)

        assertEquals(1, saver.maxThreads)
        assertTrue(saver.maxMoveTimeMs < smart.maxMoveTimeMs)
        assertTrue(smart.maxMoveTimeMs < high.maxMoveTimeMs)
        assertTrue(saver.stockfishIdleTimeoutMs < smart.stockfishIdleTimeoutMs)
        assertTrue(smart.stockfishIdleTimeoutMs < high.stockfishIdleTimeoutMs)
        // Alto rendimiento sigue siendo conservador: nunca satura los 8 núcleos
        assertTrue(high.maxThreads in 2..3)
        assertEquals(3, cust.maxThreads)
        assertEquals(40, cust.maxHashMb)
        assertEquals(14, cust.maxDepthCap)
        assertEquals(120_000L, cust.stockfishIdleTimeoutMs)
    }

    @Test
    fun thermalProtectionOverridesEvenHighPerformanceAndCustomModes() {
        val custom = CustomPerformanceLimits(maxThreads = 4, maxHashMb = 64, maxThinkingTimeMs = 3000L, idleTimeoutSeconds = 240)
        val severeDevice = coolHealthyDevice.copy(thermalLevel = ThermalLevel.SEVERE)
        val criticalDevice = coolHealthyDevice.copy(thermalLevel = ThermalLevel.CRITICAL)
        val headroomHighDevice = coolHealthyDevice.copy(thermalLevel = ThermalLevel.NONE, thermalHeadroom = 1.02f)

        for (mode in PerformanceMode.entries) {
            val bSevere = ThermalAndBatteryPolicy.computeBudget(mode, custom, severeDevice)
            assertEquals("Mode $mode must drop to 1 thread on SEVERE", 1, bSevere.maxThreads)
            assertTrue(bSevere.maxHashMb <= 12)
            assertFalse("Intensive analysis must suspend on SEVERE ($mode)", bSevere.allowIntensiveAnalysis)
            assertTrue(bSevere.thermalThrottleActive)
            assertNotNull(bSevere.throttleReason)

            val bCritical = ThermalAndBatteryPolicy.computeBudget(mode, custom, criticalDevice)
            assertEquals(1, bCritical.maxThreads)
            assertEquals(8, bCritical.maxHashMb)
            assertEquals(0L, bCritical.stockfishIdleTimeoutMs)
            assertFalse(bCritical.allowIntensiveAnalysis)

            val bHeadroom = ThermalAndBatteryPolicy.computeBudget(mode, custom, headroomHighDevice)
            assertEquals(1, bHeadroom.maxThreads)
            assertFalse("Headroom >= 0.90 must suspend intensive analysis", bHeadroom.allowIntensiveAnalysis)
        }
    }

    @Test
    fun batterySaverMemoryPressureAndBackgroundEnforceSafeLimits() {
        val custom = CustomPerformanceLimits()
        val powerSave = ThermalAndBatteryPolicy.computeBudget(
            PerformanceMode.HIGH_PERFORMANCE,
            custom,
            coolHealthyDevice.copy(isPowerSaveMode = true)
        )
        assertEquals(1, powerSave.maxThreads)
        assertTrue(powerSave.maxHashMb <= 16)
        assertTrue(powerSave.thermalThrottleActive)

        val criticalMem = ThermalAndBatteryPolicy.computeBudget(
            PerformanceMode.SMART_AUTO,
            custom,
            coolHealthyDevice.copy(memoryPressure = MemoryPressureLevel.CRITICAL)
        )
        assertEquals(0L, criticalMem.stockfishIdleTimeoutMs)
        assertEquals(0L, criticalMem.rodentIdleTimeoutMs)
        assertFalse(criticalMem.allowIntensiveAnalysis)

        val bg = ThermalAndBatteryPolicy.computeBudget(
            PerformanceMode.HIGH_PERFORMANCE,
            custom,
            coolHealthyDevice.copy(isInForeground = false)
        )
        assertEquals(0L, bg.stockfishIdleTimeoutMs)
        assertEquals(0L, bg.rodentIdleTimeoutMs)
        assertFalse(bg.allowIntensiveAnalysis)
    }

    @Test
    fun applyingBudgetNeverAltersPersonalityStyleOrDifficulty() {
        val originalConfig = EngineSearchConfig(
            moveTimeMs = 1500L,
            multiPv = 4,
            threads = 4,
            hashMb = 64,
            skillLevel = 12,
            targetElo = 1550,
            enginePreference = RODENT_ID,
            uciOptions = mapOf("OwnAttack" to "185", "OppAttack" to "70", "KeepQueen" to "40", "Contempt" to "35")
        )
        val saverBudget = ThermalAndBatteryPolicy.computeBudget(
            PerformanceMode.BATTERY_SAVER,
            CustomPerformanceLimits(),
            coolHealthyDevice.copy(thermalLevel = ThermalLevel.MODERATE)
        )

        val adjusted = ThermalAndBatteryPolicy.applyBudgetToConfig(originalConfig, saverBudget)

        // Recursos acotados
        assertEquals(1, adjusted.threads)
        assertTrue(adjusted.hashMb <= 16)
        assertTrue(adjusted.moveTimeMs!! <= 450L)

        // Estilo y dificultad 100% preservados
        assertEquals(originalConfig.targetElo, adjusted.targetElo)
        assertEquals(originalConfig.skillLevel, adjusted.skillLevel)
        assertEquals(originalConfig.multiPv, adjusted.multiPv)
        assertEquals(originalConfig.enginePreference, adjusted.enginePreference)
        assertEquals(originalConfig.uciOptions, adjusted.uciOptions)
    }

    @Test
    fun lifecycleStatesFutureSubsystemsAndLegacyPrefsCompatibilityAreComplete() {
        assertEquals(7, ResourceLifecycleState.entries.size)
        val heavySubsystems = ManagedSubsystemId.entries.filter { it.isHeavyCompute }
        assertTrue(ManagedSubsystemId.STOCKFISH_19 in heavySubsystems)
        assertTrue(ManagedSubsystemId.RODENT_IV in heavySubsystems)
        assertTrue(ManagedSubsystemId.MAIA_3_5M in heavySubsystems)
        assertTrue(ManagedSubsystemId.SUPERTONIC_3_REINA in heavySubsystems)
        assertTrue(ManagedSubsystemId.AI_COACH in heavySubsystems)
        assertTrue(ManagedSubsystemId.CAMERA_BOARD_RECOGNITION in heavySubsystems)

        // Retrocompatibilidad: un preferences.json antiguo (v1.0/v1.1 sin performanceMode) carga limpio
        val legacyFile = File(tempFolder.root, "legacy_prefs.json").apply {
            writeText("""{"schemaVersion":2,"themeMode":"DARK","defaultThinkingTimeMs":650}""")
        }
        val loaded: AppPreferences = FileAppPreferencesStore(legacyFile).load()
        assertEquals(PerformanceMode.SMART_AUTO, loaded.performanceMode)
        assertEquals(650L, loaded.defaultThinkingTimeMs)
    }
}
