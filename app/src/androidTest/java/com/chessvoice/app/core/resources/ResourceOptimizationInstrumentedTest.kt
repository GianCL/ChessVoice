package com.chessvoice.app.core.resources

import android.content.ComponentCallbacks2
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chessvoice.app.core.engine.HybridAndroidEngineGateway
import com.chessvoice.app.core.personalities.AndroidSqliteOpeningRepository
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessGame
import com.chessvoice.core.data.ActiveSessionSnapshot
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.CustomPerformanceLimits
import com.chessvoice.core.data.FileActiveSessionStore
import com.chessvoice.core.data.FileAppPreferencesStore
import com.chessvoice.core.data.PerformanceMode
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.RODENT_ID
import com.chessvoice.core.engine.STOCKFISH_ID
import com.chessvoice.core.personalities.BuiltInPersonalities
import com.chessvoice.core.personalities.EngineBackedPersonalitySelector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class ResourceOptimizationInstrumentedTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun nnueSha256RunsOnlyOnEngineStartAndBackgroundReleasesCleanly(): Unit = runBlocking {
        val monitor = AndroidDeviceHealthMonitor(context)
        val rm = AppResourceManager(monitor, PerformanceMode.SMART_AUTO)
        val hybrid = HybridAndroidEngineGateway(context, resourceManager = rm)
        try {
            val game = ChessGame.newGame().getOrThrow()
            val config = EngineSearchConfig(moveTimeMs = 120L, threads = 1, hashMb = 16, enginePreference = STOCKFISH_ID)

            // Ejecutar 5 jugadas consecutivas con Stockfish 19: SHA-256 solo debe ejecutarse 1 vez al arrancar
            repeat(5) {
                val lines = hybrid.evaluatePosition(game.toFen(), config.copy(historyUci = game.history.map { it.move.toUci() }))
                assertTrue(lines.isNotEmpty())
                assertEquals(STOCKFISH_ID, lines.first().engineId)
                assertNotNull(game.playMove(lines.first().move))
            }

            assertEquals(
                "SHA-256 de NNUE no debe repetirse en cada jugada mientras el proceso sigue preparado",
                1,
                hybrid.stockfish.nnueSha256CheckCount
            )
            assertEquals(
                ResourceLifecycleState.READY_IDLE,
                rm.snapshot.value.states[ManagedSubsystemId.STOCKFISH_19]
            )

            // Minimizar / pasar a segundo plano debe liberar Stockfish inmediatamente
            rm.onAppBackgrounded()
            assertEquals(ResourceLifecycleState.OFF, rm.snapshot.value.states[ManagedSubsystemId.STOCKFISH_19])
            assertFalse(hybrid.stockfish.isUsingStockfish)
            assertTrue(rm.snapshot.value.telemetry.backgroundReleasesCount >= 1)

            // Volver a primer plano y reanudar búsqueda: recuperación limpia
            rm.onAppForegrounded()
            val afterResume = hybrid.evaluatePosition(game.toFen(), config.copy(historyUci = game.history.map { it.move.toUci() }))
            assertTrue(afterResume.isNotEmpty())
            assertEquals(STOCKFISH_ID, afterResume.first().engineId)
            assertEquals(2, hybrid.stockfish.nnueSha256CheckCount)
        } finally {
            hybrid.close()
            rm.close()
        }
    }

    @Test
    fun repeatedEngineSwitchingThermalThrottlingAndMemoryTrimWorkSafely(): Unit = runBlocking {
        val monitor = AndroidDeviceHealthMonitor(context)
        val rm = AppResourceManager(monitor, PerformanceMode.HIGH_PERFORMANCE)
        val hybrid = HybridAndroidEngineGateway(context, resourceManager = rm)
        try {
            val fen = "r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 7"
            val legal = ChessBoard.fromFen(fen).getOrThrow().legalMoves().toSet()

            // Alternar 6 veces entre Rodent IV y Stockfish 19 verificando exclusión mutua estricta
            repeat(6) { idx ->
                val wantRodent = idx % 2 == 0
                val pref = if (wantRodent) RODENT_ID else STOCKFISH_ID
                val lines = hybrid.evaluatePosition(
                    fen,
                    EngineSearchConfig(moveTimeMs = 120L, enginePreference = pref)
                )
                assertTrue(lines.isNotEmpty())
                assertTrue(lines.first().move in legal)
                assertEquals(pref, lines.first().engineId)
                assertFalse(
                    "Nunca deben coexistir Stockfish 19 y Rodent IV activos a la vez",
                    hybrid.stockfish.isUsingStockfish && hybrid.rodent.isUsingRodent
                )
            }
            assertTrue(rm.snapshot.value.telemetry.engineSwitchesCount >= 5)

            // Simular temperatura SEVERE incluso en modo Alto Rendimiento
            monitor.setSimulationOverridesForTest(thermal = ThermalLevel.SEVERE)
            val severeBudget = rm.currentBudget()
            assertEquals(1, severeBudget.maxThreads)
            assertFalse(severeBudget.allowIntensiveAnalysis)
            assertTrue(severeBudget.thermalThrottleActive)

            val throttledLines = hybrid.evaluatePosition(
                fen,
                EngineSearchConfig(moveTimeMs = 2000L, threads = 3, hashMb = 48, enginePreference = STOCKFISH_ID)
            )
            assertTrue(throttledLines.isNotEmpty())
            assertTrue(throttledLines.first().move in legal)

            // Simular presión crítica de memoria -> liberación inmediata de procesos nativos
            rm.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
            assertEquals(ResourceLifecycleState.OFF, rm.snapshot.value.states[ManagedSubsystemId.STOCKFISH_19])
            assertEquals(ResourceLifecycleState.OFF, rm.snapshot.value.states[ManagedSubsystemId.RODENT_IV])
            assertFalse(hybrid.stockfish.isUsingStockfish)
            assertFalse(hybrid.rodent.isUsingRodent)
            assertTrue(rm.snapshot.value.telemetry.memoryTrimEvents >= 1)
        } finally {
            hybrid.close()
            rm.close()
        }
    }

    @Test
    fun rapidSearchCancellationNeverDesyncsUciPipeAndSustainedSessionHasNoLeak(): Unit = runBlocking {
        val monitor = AndroidDeviceHealthMonitor(context)
        val rm = AppResourceManager(
            monitor,
            PerformanceMode.CUSTOM,
            CustomPerformanceLimits(maxThreads = 1, maxHashMb = 16, maxThinkingTimeMs = 600L, idleTimeoutSeconds = 30)
        )
        val hybrid = HybridAndroidEngineGateway(context, resourceManager = rm)
        val openings = AndroidSqliteOpeningRepository(context, resourceManager = rm)
        val tempDir = File(context.cacheDir, "aut10c_test_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            // 1) Condición de carrera / cancelación rápida en mitad de búsqueda UCI
            val fen1 = "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3"
            val fen2 = "6k1/5ppp/8/8/8/8/5PPP/3Q2K1 w - - 0 1" // Mate en 1: d1d8

            val job1 = launch(Dispatchers.Default) {
                runCatching {
                    hybrid.evaluatePosition(fen1, EngineSearchConfig(moveTimeMs = 2500L, enginePreference = STOCKFISH_ID))
                }
            }
            delay(180L)
            hybrid.stopSearch()
            job1.cancel()
            job1.join()

            // Búsqueda inmediata sobre otra posición: debe devolver d1d8 limpio sin residuos del pipe cancelado
            val cleanResult = hybrid.evaluatePosition(
                fen2,
                EngineSearchConfig(moveTimeMs = 250L, enginePreference = STOCKFISH_ID)
            )
            assertTrue(cleanResult.isNotEmpty())
            assertEquals("d1d8", cleanResult.first().move.toUci())
            assertEquals(1, cleanResult.first().mateIn)

            // 2) Sesión sostenida de 24 plies con cambio de motores, pausas, relojes y persistencia intacta
            val selector = EngineBackedPersonalitySelector(
                engineGateway = hybrid,
                random = Random(1010),
                openingRepository = openings
            )
            val game = ChessGame.newGame().getOrThrow()
            var whiteClock = 600_000L
            var blackClock = 600_000L
            val sessionStore = FileActiveSessionStore(File(tempDir, "session.json"))
            val prefsStore = FileAppPreferencesStore(File(tempDir, "prefs.json"))
            val expectedPrefs = AppPreferences(performanceMode = PerformanceMode.BATTERY_SAVER, defaultThinkingTimeMs = 450L)
            prefsStore.save(expectedPrefs)

            var pssAtPly8 = 0
            val tStart = SystemClock.elapsedRealtime()
            repeat(24) { ply ->
                if (game.status().isGameOver) return@repeat
                val profile = when (ply % 3) {
                    0 -> BuiltInPersonalities.ATACANTE
                    1 -> BuiltInPersonalities.DEFENSIVO
                    else -> BuiltInPersonalities.MAESTRO
                }
                val tMove = SystemClock.elapsedRealtime()
                val dec = selector.chooseMoveWithDetails(
                    fen = game.toFen(),
                    uciHistory = game.history.map { it.move.toUci() },
                    profile = profile,
                    baseMoveTimeMs = 100L,
                    remainingTimeMs = if (ply % 2 == 0) whiteClock else blackClock
                )
                val dt = (SystemClock.elapsedRealtime() - tMove).coerceAtLeast(1L)
                if (ply % 2 == 0) whiteClock -= dt else blackClock -= dt
                assertNotNull(game.playMove(dec.move))

                // Simular minimizar/reabrir en la jugada 12
                if (ply == 12) {
                    sessionStore.save(
                        ActiveSessionSnapshot(
                            gameId = "endurance_10c",
                            title = "Endurance",
                            userColor = com.chessvoice.core.chess.Color.WHITE,
                            personalityId = profile.id,
                            timeControlEnabled = true,
                            whiteRemainingMs = whiteClock,
                            blackRemainingMs = blackClock,
                            initialFen = game.initialFen,
                            uciMoves = game.history.map { it.move.toUci() }
                        )
                    )
                    rm.onAppBackgrounded()
                    assertEquals(ResourceLifecycleState.OFF, rm.snapshot.value.activeNativeEngineState)
                    rm.onAppForegrounded()
                }
                if (ply == 8) {
                    val m = Debug.MemoryInfo()
                    Debug.getMemoryInfo(m)
                    pssAtPly8 = m.totalPss
                }
            }
            val totalDurationMs = SystemClock.elapsedRealtime() - tStart
            val mEnd = Debug.MemoryInfo()
            Debug.getMemoryInfo(mEnd)
            val pssEnd = mEnd.totalPss
            val pssDeltaMb = (pssEnd - pssAtPly8) / 1024.0

            val loadedSnap = sessionStore.load()
            assertNotNull(loadedSnap)
            assertEquals(13, loadedSnap!!.uciMoves.size)
            assertEquals(expectedPrefs, prefsStore.load())
            Log.i(
                "AUT10C_METRICS",
                "plies=${game.history.size} durationMs=$totalDurationMs pssPly8Kb=$pssAtPly8 pssEndKb=$pssEnd pssDeltaMb=${"%.2f".format(pssDeltaMb)} shaChecks=${hybrid.stockfish.nnueSha256CheckCount} switches=${rm.snapshot.value.telemetry.engineSwitchesCount}"
            )
            // Sin crecimiento descontrolado de memoria (< +45 MiB tras 24 plies y ciclos de motor)
            assertTrue("Posible fuga de memoria: delta PSS=${pssDeltaMb} MiB", pssDeltaMb < 45.0)
        } finally {
            tempDir.deleteRecursively()
            hybrid.close()
            openings.close()
            rm.close()
        }
    }
}
