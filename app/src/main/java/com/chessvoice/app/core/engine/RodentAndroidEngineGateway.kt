package com.chessvoice.app.core.engine

import android.app.ActivityManager
import android.content.Context
import com.chessvoice.app.core.resources.AppResourceManager
import com.chessvoice.app.core.resources.ManagedSubsystemController
import com.chessvoice.app.core.resources.ManagedSubsystemId
import com.chessvoice.app.core.resources.ResourceLifecycleState
import com.chessvoice.app.core.resources.ThermalAndBatteryPolicy
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.engine.ChessEngineGateway
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.EvaluatedLine
import com.chessvoice.core.engine.LocalAlphaBetaEngine
import com.chessvoice.core.engine.RODENT_ID
import com.chessvoice.core.engine.RodentUciOptions
import com.chessvoice.core.engine.UciProtocolCodec
import com.chessvoice.core.engine.UciSearch
import com.chessvoice.core.engine.positionCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Adaptador Android para Rodent IV 0.33 (GPLv3) vía binario nativo UCI (`librodent.so`
 * en `nativeLibraryDir` para arm64-v8a / armeabi-v7a / x86_64).
 *
 * Especializado en personalidades originales mediante opciones UCI nativas (ataque, defensa,
 * movilidad, estructura de peones, conservación de damas, caballos en posiciones cerradas,
 * peones pasados, desprecio de tablas y limitación de Elo 800..2800).
 * Restaura explícitamente los parámetros por defecto al cambiar de perfil para evitar fugas.
 */
class RodentAndroidEngineGateway(
    context: Context,
    private val fallbackEngine: LocalAlphaBetaEngine = LocalAlphaBetaEngine(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val binaryLocator: (() -> File?)? = null,
    private val resourceManager: AppResourceManager? = null
) : ChessEngineGateway, ManagedSubsystemController {

    override val id: ManagedSubsystemId = ManagedSubsystemId.RODENT_IV

    init {
        resourceManager?.registerSubsystem(this)
    }

    override fun cancelActiveWork() {
        stopSearch()
    }

    override fun releaseResources() {
        releaseIdleProcess()
    }

    private val appContext = context.applicationContext
    private val engineMutex = Mutex()
    private val watchdogExecutor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "RodentWatchdog").apply { isDaemon = true }
    }

    @Volatile
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null

    @Volatile
    private var rodentUnavailable = false

    @Volatile
    private var rodentReady = false

    @Volatile
    private var detectedUciName: String? = null

    @Volatile
    private var needsUciResync = false

    @Volatile
    var lastErrorMessage: String? = null
        private set

    private var lastThreads = -1
    private var lastHashMb = -1
    private var lastTargetElo: Int? = -1
    private var lastMultiPv = -1
    private val appliedStyleOptions = LinkedHashMap<String, String>()

    override val engineId: String
        get() = if (!rodentUnavailable && rodentReady) RODENT_ID else fallbackEngine.engineId

    override val engineDisplayName: String
        get() = when {
            !rodentUnavailable && rodentReady -> detectedUciName ?: "Rodent IV 0.33"
            !rodentUnavailable && locateBinary() != null -> "Rodent IV 0.33 (disponible)"
            else -> "Motor local Kotlin (respaldo)"
        }

    val isUsingRodent: Boolean
        get() = !rodentUnavailable && rodentReady

    val isBinaryAvailable: Boolean
        get() = locateBinary() != null

    private val recommendedDefaults: Pair<Int, Int> by lazy {
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 2)
        val memInfo = ActivityManager.MemoryInfo()
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.getMemoryInfo(memInfo)
        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val hashMb = if (totalMb in 1..3200) 16 else 24
        cores to hashMb
    }

    suspend fun warmUpAndVerify(): Boolean = withContext(ioDispatcher) {
        val bin = locateBinary()
        if (bin == null) {
            rodentUnavailable = true
            lastErrorMessage = "Binario librodent.so no presente para esta arquitectura."
            return@withContext false
        }
        engineMutex.withLock {
            try {
                ensureProcessLocked()
                true
            } catch (t: Throwable) {
                lastErrorMessage = t.message ?: t.javaClass.simpleName
                destroyProcessLocked()
                rodentUnavailable = true
                false
            }
        }
    }

    fun detectedName(): String? = detectedUciName

    override suspend fun evaluatePosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine> =
        withContext(ioDispatcher) {
            val board = ChessBoard.fromFen(fen).getOrThrow()
            val legal = board.legalMoves()
            if (legal.isEmpty()) return@withContext emptyList()

            val effectiveConfig = resourceManager?.currentBudget()?.let { budget ->
                ThermalAndBatteryPolicy.applyBudgetToConfig(config, budget, isAnalysis = false)
            } ?: config

            val position = effectiveConfig.positionCommand(fen)
            if (rodentUnavailable) {
                return@withContext fallbackEngine.evaluatePosition(fen, effectiveConfig)
            }

            engineMutex.withLock {
                var watchdogTask: ScheduledFuture<*>? = null
                val watchdogTriggered = java.util.concurrent.atomic.AtomicBoolean(false)
                val searchStartMs = System.currentTimeMillis()
                try {
                    if (needsUciResync) {
                        runCatching { waitForReadyLocked() }.onFailure { destroyProcessLocked() }
                        needsUciResync = false
                    }
                    ensureProcessLocked()
                    resourceManager?.reportState(id, ResourceLifecycleState.COMPUTING)
                    val (defaultThreads, defaultHash) = recommendedDefaults
                    val budget = resourceManager?.currentBudget()
                    val threads = effectiveConfig.threads.coerceIn(1, budget?.maxThreads ?: defaultThreads)
                    val hash = effectiveConfig.hashMb.coerceIn(8, budget?.maxHashMb ?: defaultHash)
                    val targetElo = effectiveConfig.targetElo?.coerceIn(800, 2800)
                    // Protección obligatoria contra deadlock de Rodent IV 0.33:
                    // 1) Nunca pedir MultiPV superior al número real de jugadas legales.
                    // 2) Forzar MultiPV=1 con UCI_Elo <= 1050 para evitar bucles Sleep(10ms) en npsLimit.
                    val multiPv = if (targetElo != null && targetElo <= 1050) {
                        1
                    } else {
                        effectiveConfig.multiPv.coerceIn(1, minOf(12, legal.size))
                    }

                    if (threads != lastThreads) {
                        sendCommandLocked("setoption name Threads value $threads")
                        lastThreads = threads
                    }
                    if (hash != lastHashMb) {
                        sendCommandLocked("setoption name Hash value $hash")
                        lastHashMb = hash
                    }
                    if (targetElo != lastTargetElo) {
                        if (targetElo != null) {
                            sendCommandLocked("setoption name UCI_LimitStrength value true")
                            sendCommandLocked("setoption name UCI_Elo value $targetElo")
                        } else {
                            sendCommandLocked("setoption name UCI_LimitStrength value false")
                        }
                        lastTargetElo = targetElo
                    }
                    if (multiPv != lastMultiPv) {
                        sendCommandLocked("setoption name MultiPV value $multiPv")
                        lastMultiPv = multiPv
                    }

                    // Aplicar opciones sanitizadas de estilo (restaurando defaults si cambia el perfil)
                    val desiredStyle = RodentUciOptions.sanitize(effectiveConfig.uciOptions)
                    for ((optName, optValue) in desiredStyle) {
                        if (appliedStyleOptions[optName] != optValue) {
                            sendCommandLocked("setoption name $optName value $optValue")
                            appliedStyleOptions[optName] = optValue
                        }
                    }

                    waitForReadyLocked()
                    sendCommandLocked(position)

                    val goCmd = UciProtocolCodec.buildGoCommand(effectiveConfig)
                    sendCommandLocked(goCmd)

                    val maxWaitMs = ((effectiveConfig.moveTimeMs ?: 1500L) + 6_500L).coerceIn(4_000L, 18_000L)
                    val procRef = process
                    watchdogTask = watchdogExecutor.schedule({
                        watchdogTriggered.set(true)
                        needsUciResync = true
                        runCatching { sendStopAsync() }
                        runCatching {
                            Thread.sleep(400L)
                            if (procRef?.isAlive == true && process === procRef) {
                                procRef.destroyForcibly()
                            }
                        }
                    }, maxWaitMs, TimeUnit.MILLISECONDS)

                    val search = UciSearch(board, requestedMultiPv = multiPv, engineId = RODENT_ID)
                    var bestMoveUci: String? = null

                    while (true) {
                        val line = reader?.readLine()
                            ?: throw IllegalStateException("Proceso Rodent IV finalizado inesperadamente")
                        if (line.startsWith("info ")) {
                            search.accept(line)
                        } else if (line.startsWith("bestmove ")) {
                            bestMoveUci = UciProtocolCodec.parseBestMoveUci(line)
                            break
                        }
                    }
                    watchdogTask.cancel(false)

                    val elapsedMs = System.currentTimeMillis() - searchStartMs
                    val safetyLimitMs = effectiveConfig.moveTimeMs
                    if (watchdogTriggered.get() ||
                        (effectiveConfig.nodesLimit != null && safetyLimitMs != null && elapsedMs >= safetyLimitMs - 25L && budget?.thermalThrottleActive == true)
                    ) {
                        resourceManager?.recordSearchInterruption(thermal = budget?.thermalThrottleActive == true)
                    }

                    if (bestMoveUci == null) {
                        needsUciResync = true
                        runCatching { sendCommandLocked("stop") }
                        throw IllegalStateException("Rodent IV no devolvió bestmove válido")
                    }

                    val result = search.finish(bestMoveUci)
                    resourceManager?.reportState(id, ResourceLifecycleState.READY_IDLE)
                    result
                } catch (e: CancellationException) {
                    watchdogTask?.cancel(false)
                    needsUciResync = true
                    runCatching { sendStopAsync() }
                    destroyProcessLocked()
                    resourceManager?.reportState(id, ResourceLifecycleState.OFF)
                    throw e
                } catch (t: Throwable) {
                    watchdogTask?.cancel(false)
                    if (watchdogTriggered.get()) {
                        resourceManager?.recordSearchInterruption(thermal = resourceManager?.currentBudget()?.thermalThrottleActive == true)
                    }
                    lastErrorMessage = t.message ?: t.javaClass.simpleName
                    resourceManager?.reportState(id, ResourceLifecycleState.ERROR_RECOVERING)
                    destroyProcessLocked()
                    resourceManager?.reportState(id, ResourceLifecycleState.OFF)
                    // No inhabilitar permanentemente Rodent IV ante un timeout transitorio; solo si falta binario o permiso.
                    if (locateBinary() == null || t is SecurityException) {
                        rodentUnavailable = true
                    }
                    fallbackEngine.evaluatePosition(fen, effectiveConfig)
                }
            }
        }

    override fun stopSearch() {
        needsUciResync = true
        sendStopAsync()
        fallbackEngine.stopSearch()
    }

    fun releaseIdleProcess() {
        runCatching { sendStopAsync() }
        runCatching { destroyProcessLocked() }
    }

    override fun close() {
        runCatching { sendStopAsync() }
        runCatching { destroyProcessLocked() }
        runCatching { watchdogExecutor.shutdownNow() }
        fallbackEngine.close()
    }

    private fun locateBinary(): File? {
        binaryLocator?.let { return it() }
        val nativeDir = appContext.applicationInfo.nativeLibraryDir ?: return null
        val candidate = File(nativeDir, "librodent.so")
        if (!candidate.exists() || !candidate.isFile) return null
        return if (candidate.canExecute()) candidate else null
    }

    private fun ensureProcessLocked() {
        val current = process
        if (current != null && current.isAlive && writer != null && reader != null && rodentReady) {
            return
        }
        destroyProcessLocked()
        resourceManager?.reportState(id, ResourceLifecycleState.LOADING)

        val binary = locateBinary()
            ?: throw IllegalStateException("Binario librodent.so no disponible en esta arquitectura")

        val started = ProcessBuilder(binary.absolutePath)
            .redirectErrorStream(true)
            .start()

        process = started
        writer = BufferedWriter(OutputStreamWriter(started.outputStream, Charsets.UTF_8))
        reader = BufferedReader(InputStreamReader(started.inputStream, Charsets.UTF_8))

        val initWatchdog = watchdogExecutor.schedule({
            runCatching { started.destroyForcibly() }
        }, 5_000L, TimeUnit.MILLISECONDS)

        try {
            sendCommandLocked("uci")
            var uciOk = false
            while (true) {
                val line = reader?.readLine() ?: break
                val trimmed = line.trim()
                if (trimmed.startsWith("id name ")) {
                    detectedUciName = trimmed.removePrefix("id name ").trim()
                }
                if (trimmed == "uciok") {
                    uciOk = true
                    break
                }
            }
            if (!uciOk) {
                throw IllegalStateException("Rodent IV no respondió uciok")
            }
            sendCommandLocked("setoption name UseBook value false")
            waitForReadyLocked()
        } finally {
            initWatchdog.cancel(false)
        }

        rodentUnavailable = false
        rodentReady = true
        lastThreads = -1
        lastHashMb = -1
        lastTargetElo = -1
        lastMultiPv = -1
        appliedStyleOptions.clear()
        lastErrorMessage = null
        resourceManager?.reportState(id, ResourceLifecycleState.READY_IDLE)
    }

    private fun waitForReadyLocked() {
        sendCommandLocked("isready")
        val readyWatchdog = watchdogExecutor.schedule({
            runCatching { process?.destroyForcibly() }
        }, 4_000L, TimeUnit.MILLISECONDS)
        try {
            while (true) {
                val line = reader?.readLine()
                    ?: throw IllegalStateException("Rodent IV cerrado esperando readyok")
                if (line.trim() == "readyok") return
            }
        } finally {
            readyWatchdog.cancel(false)
        }
    }

    private fun sendCommandLocked(command: String) {
        val w = writer ?: throw IllegalStateException("Canal UCI de Rodent IV cerrado")
        w.write(command)
        w.newLine()
        w.flush()
    }

    private fun sendStopAsync() {
        runCatching {
            writer?.let {
                it.write("stop")
                it.newLine()
                it.flush()
            }
        }
    }

    private fun destroyProcessLocked() {
        rodentReady = false
        runCatching {
            writer?.write("quit\n")
            writer?.flush()
        }
        runCatching { writer?.close() }
        runCatching { reader?.close() }
        process?.let { p ->
            runCatching {
                if (!p.waitFor(250, TimeUnit.MILLISECONDS)) {
                    p.destroyForcibly()
                }
            }
        }
        writer = null
        reader = null
        process = null
        appliedStyleOptions.clear()
    }
}
