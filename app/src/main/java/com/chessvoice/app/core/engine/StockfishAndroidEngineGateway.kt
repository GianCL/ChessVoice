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
import com.chessvoice.core.engine.UciProtocolCodec
import com.chessvoice.core.engine.STOCKFISH_ID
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

data class EngineRuntimeDiagnostics(
    val isStockfishActive: Boolean,
    val verifiedByUciHandshake: Boolean,
    val engineIdName: String,
    val binaryFound: Boolean,
    val binaryPath: String?,
    val fallbackReason: String?,
    val nnueNetwork: String? = null,
    val isRodentActive: Boolean = false,
    val rodentIdName: String? = null
)

/**
 * Adaptador Android para Stockfish 19 NNUE local vía binario nativo UCI (`libstockfish.so`
 * compilado con `-DNNUE_EMBEDDING_OFF` y alineación ELF de 16 KiB en `arm64-v8a`, más
 * `armeabi-v7a` para compatibilidad 32-bit) y red NNUE compartida `assets/nnue/nn-1a298aa575a0.nnue`
 * extraída una sola vez en `filesDir/nnue/` (sin duplicar la red por ABI).
 * Incluye verificación real de handshake UCI (`uci`/`uciok`/`readyok`), watchdog anti-bloqueo
 * y respaldo automático al motor local Kotlin (`LocalAlphaBetaEngine`).
 */
class StockfishAndroidEngineGateway(
    context: Context,
    private val fallbackEngine: LocalAlphaBetaEngine = LocalAlphaBetaEngine(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val binaryLocator: (() -> File?)? = null,
    private val resourceManager: AppResourceManager? = null
) : ChessEngineGateway, ManagedSubsystemController {

    override val id: ManagedSubsystemId = ManagedSubsystemId.STOCKFISH_19

    @Volatile
    var nnueSha256CheckCount: Int = 0
        private set

    @Volatile
    var nnueRecoveryCount: Int = 0
        private set

    companion object {
        const val NNUE_ASSET_PATH = "nnue/nn-1a298aa575a0.nnue"
        const val NNUE_FILE_NAME = "nn-1a298aa575a0.nnue"
        const val NNUE_EXPECTED_SIZE_BYTES = 98_511_183L
        const val NNUE_EXPECTED_SHA256 = "1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2"
        private const val INIT_WATCHDOG_MS = 20_000L
        private const val READY_INIT_TIMEOUT_MS = 15_000L
        private const val READY_SEARCH_TIMEOUT_MS = 5_000L
    }

    private val nnueAssetManager = NnueAssetManager(
        nnueDir = File(context.applicationContext.filesDir, "nnue"),
        fileName = NNUE_FILE_NAME,
        expectedSizeBytes = NNUE_EXPECTED_SIZE_BYTES,
        expectedSha256Hex = NNUE_EXPECTED_SHA256,
        assetStreamProvider = { context.applicationContext.assets.open(NNUE_ASSET_PATH) }
    )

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
        Thread(r, "StockfishWatchdog").apply { isDaemon = true }
    }

    @Volatile
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null

    @Volatile
    private var stockfishUnavailable = false

    @Volatile
    private var stockfishReady = false

    @Volatile
    private var detectedUciName: String? = null

    @Volatile
    var lastErrorMessage: String? = null
        private set

    @Volatile
    private var verifiedNetwork: String? = null

    private var lastThreads = -1
    private var lastHashMb = -1
    private var lastSkill = -1
    private var lastTargetElo: Int? = -1
    private var lastMultiPv = -1

    override val engineId: String
        get() = if (!stockfishUnavailable && stockfishReady) STOCKFISH_ID else fallbackEngine.engineId

    override val engineDisplayName: String
        get() = when {
            !stockfishUnavailable && stockfishReady -> detectedUciName ?: "Stockfish NNUE local"
            !stockfishUnavailable && locateBinary() != null -> "Stockfish NNUE (verificando…)"
            else -> "Motor local Kotlin (respaldo)"
        }

    val isUsingStockfish: Boolean
        get() = !stockfishUnavailable && stockfishReady

    val recommendedDefaults: Pair<Int, Int> by lazy {
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 2)
        val memInfo = ActivityManager.MemoryInfo()
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.getMemoryInfo(memInfo)
        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val hashMb = when {
            totalMb in 1..3200 -> 16
            totalMb in 3201..5200 -> 32
            else -> 64
        }
        cores to hashMb
    }

    /**
     * Verifica de forma real que Stockfish arranca y responde `uciok` + `readyok`.
     * Evita falsos positivos donde el binario existe pero el sistema impide ejecutarlo.
     */
    suspend fun warmUpAndVerify(): EngineRuntimeDiagnostics = withContext(ioDispatcher) {
        val bin = locateBinary()
        if (bin == null) {
            stockfishUnavailable = true
            lastErrorMessage = "Binario libstockfish.so no presente para esta arquitectura."
            return@withContext currentDiagnostics()
        }
        engineMutex.withLock {
            try {
                ensureProcessLocked()
            } catch (t: Throwable) {
                lastErrorMessage = t.message ?: t.javaClass.simpleName
                destroyProcessLocked()
                stockfishUnavailable = true
            }
        }
        currentDiagnostics()
    }

    fun currentDiagnostics(): EngineRuntimeDiagnostics {
        val bin = locateBinary()
        return EngineRuntimeDiagnostics(
            isStockfishActive = !stockfishUnavailable && stockfishReady,
            verifiedByUciHandshake = stockfishReady,
            engineIdName = if (isUsingStockfish) detectedUciName ?: engineDisplayName else engineDisplayName,
            binaryFound = bin != null,
            binaryPath = bin?.absolutePath,
            fallbackReason = lastErrorMessage,
            nnueNetwork = verifiedNetwork
        )
    }

    override suspend fun evaluatePosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine> =
        evaluatePositionInternal(fen, config, isAnalysis = false)

    suspend fun evaluateAnalysisPosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine> =
        evaluatePositionInternal(fen, config, isAnalysis = true)

    private suspend fun evaluatePositionInternal(
        fen: String,
        config: EngineSearchConfig,
        isAnalysis: Boolean
    ): List<EvaluatedLine> =
        withContext(ioDispatcher) {
            val board = ChessBoard.fromFen(fen).getOrThrow()
            val legal = board.legalMoves()
            if (legal.isEmpty()) return@withContext emptyList()

            val effectiveConfig = resourceManager?.currentBudget()?.let { budget ->
                ThermalAndBatteryPolicy.applyBudgetToConfig(config, budget, isAnalysis = isAnalysis)
            } ?: config

            val position = effectiveConfig.positionCommand(fen)
            if (stockfishUnavailable) {
                return@withContext fallbackEngine.evaluatePosition(fen, effectiveConfig)
            }

            engineMutex.withLock {
                var watchdogTask: ScheduledFuture<*>? = null
                val watchdogTriggered = java.util.concurrent.atomic.AtomicBoolean(false)
                val searchStartMs = System.currentTimeMillis()
                try {
                    ensureProcessLocked()
                    resourceManager?.reportState(id, ResourceLifecycleState.COMPUTING)
                    val (defaultThreads, defaultHash) = recommendedDefaults
                    val budget = resourceManager?.currentBudget()
                    val maxAllowedThreads = budget?.maxThreads ?: defaultThreads
                    val maxAllowedHash = budget?.maxHashMb ?: defaultHash
                    val threads = effectiveConfig.threads.coerceIn(1, maxAllowedThreads)
                    val hash = effectiveConfig.hashMb.coerceIn(8, maxAllowedHash)
                    val skill = (effectiveConfig.skillLevel ?: 20).coerceIn(0, 20)
                    val targetElo = effectiveConfig.targetElo?.coerceIn(1320, 3190)
                    val multiPv = effectiveConfig.multiPv.coerceIn(1, minOf(8, legal.size))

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
                            // Garantizar que Skill Level quede sincronizado justo después de desactivar UCI_LimitStrength
                            sendCommandLocked("setoption name Skill Level value $skill")
                            lastSkill = skill
                        }
                        lastTargetElo = targetElo
                    }
                    if (targetElo == null && skill != lastSkill) {
                        sendCommandLocked("setoption name Skill Level value $skill")
                        lastSkill = skill
                    }
                    if (multiPv != lastMultiPv) {
                        sendCommandLocked("setoption name MultiPV value $multiPv")
                        lastMultiPv = multiPv
                    }

                    waitForReadyLocked()
                    sendCommandLocked(position)

                    val goCmd = UciProtocolCodec.buildGoCommand(effectiveConfig)
                    sendCommandLocked(goCmd)

                    // Watchdog real: evita bloqueos indefinidos en readLine() si el proceso se atasca
                    val maxWaitMs = ((effectiveConfig.moveTimeMs ?: 1500L) + 6_500L).coerceIn(4_000L, 18_000L)
                    val procRef = process
                    watchdogTask = watchdogExecutor.schedule({
                        watchdogTriggered.set(true)
                        runCatching { sendStopAsync() }
                        runCatching {
                            Thread.sleep(400L)
                            if (procRef?.isAlive == true && process === procRef) {
                                procRef.destroyForcibly()
                            }
                        }
                    }, maxWaitMs, TimeUnit.MILLISECONDS)

                    val search = UciSearch(board, requestedMultiPv = multiPv)
                    var bestMoveUci: String? = null

                    while (true) {
                        val line = reader?.readLine()
                            ?: throw IllegalStateException("Proceso Stockfish finalizado inesperadamente")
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
                        runCatching { sendCommandLocked("stop") }
                        throw IllegalStateException("Stockfish no devolvió bestmove válido")
                    }

                    val result = search.finish(bestMoveUci)
                    search.nnueNetwork?.let { verifiedNetwork = it }
                    resourceManager?.reportState(id, ResourceLifecycleState.READY_IDLE)
                    result
                } catch (e: CancellationException) {
                    watchdogTask?.cancel(false)
                    // Detener y limpiar el canal UCI para evitar desincronización de `bestmove` en búsquedas futuras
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
                    if (locateBinary() == null || t is SecurityException) {
                        stockfishUnavailable = true
                    }
                    fallbackEngine.evaluatePosition(fen, effectiveConfig)
                }
            }
        }

    override fun stopSearch() {
        sendStopAsync()
        fallbackEngine.stopSearch()
    }

    /**
     * Libera el proceso inactivo en segundo plano para ahorrar batería y memoria.
     * Se reiniciará automáticamente de forma transparente en la próxima búsqueda.
     */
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
        val candidate = File(nativeDir, "libstockfish.so")
        if (!candidate.exists() || !candidate.isFile) return null
        return if (candidate.canExecute()) candidate else null
    }

    private fun ensureNnueAssetExtracted(forceReextract: Boolean = false): File {
        val result = nnueAssetManager.ensureVerifiedFile(forceReextract = forceReextract)
        nnueSha256CheckCount++
        if (result.reextracted) nnueRecoveryCount++
        resourceManager?.recordNnueVerification(reextracted = result.reextracted)
        return result.file
    }

    private fun ensureProcessLocked() {
        val current = process
        if (current != null && current.isAlive && writer != null && reader != null && stockfishReady) {
            return
        }
        destroyProcessLocked()
        resourceManager?.reportState(id, ResourceLifecycleState.LOADING)

        val binary = locateBinary()
            ?: throw IllegalStateException("Binario libstockfish.so no disponible en esta arquitectura")

        var lastStartupError: Throwable? = null
        for (attempt in 0..1) {
            val forceReextract = attempt > 0
            try {
                if (attempt > 0) {
                    resourceManager?.reportState(id, ResourceLifecycleState.ERROR_RECOVERING)
                }
                val nnueFile = ensureNnueAssetExtracted(forceReextract = forceReextract)
                startAndInitializeProcessLocked(binary, nnueFile)
                resourceManager?.reportState(id, ResourceLifecycleState.READY_IDLE)
                return
            } catch (t: Throwable) {
                lastStartupError = t
                destroyProcessLocked()
                if (attempt == 0) {
                    // Si falló la carga de EvalFile / arranque inicial, invalidar copia local y re-extraer una vez
                    nnueAssetManager.invalidateExtractedFile()
                }
            }
        }
        resourceManager?.reportState(id, ResourceLifecycleState.OFF)
        throw lastStartupError ?: IllegalStateException("No se pudo inicializar Stockfish 19 NNUE")
    }

    private fun startAndInitializeProcessLocked(binary: File, nnueFile: File) {
        val started = ProcessBuilder(binary.absolutePath)
            .redirectErrorStream(true)
            .start()

        process = started
        writer = BufferedWriter(OutputStreamWriter(started.outputStream, Charsets.UTF_8))
        reader = BufferedReader(InputStreamReader(started.inputStream, Charsets.UTF_8))

        val initWatchdog = watchdogExecutor.schedule({
            runCatching { started.destroyForcibly() }
        }, INIT_WATCHDOG_MS, TimeUnit.MILLISECONDS)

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
                throw IllegalStateException("Stockfish no respondió uciok")
            }

            sendCommandLocked("setoption name EvalFile value ${nnueFile.absolutePath}")
            sendCommandLocked("setoption name UCI_ShowWDL value true")
            sendCommandLocked("setoption name Move Overhead value 30")
            waitForReadyLocked(timeoutMs = READY_INIT_TIMEOUT_MS)
        } finally {
            initWatchdog.cancel(false)
        }

        stockfishUnavailable = false
        stockfishReady = true
        lastThreads = -1
        lastHashMb = -1
        lastSkill = -1
        lastTargetElo = -1
        lastMultiPv = -1
        lastErrorMessage = null
    }

    private fun waitForReadyLocked(timeoutMs: Long = READY_SEARCH_TIMEOUT_MS) {
        sendCommandLocked("isready")
        val readyWatchdog = watchdogExecutor.schedule({
            runCatching { process?.destroyForcibly() }
        }, timeoutMs, TimeUnit.MILLISECONDS)
        try {
            while (true) {
                val line = reader?.readLine()
                    ?: throw IllegalStateException("Stockfish cerrado esperando readyok")
                if (line.trim() == "readyok") return
            }
        } finally {
            readyWatchdog.cancel(false)
        }
    }

    private fun sendCommandLocked(command: String) {
        val w = writer ?: throw IllegalStateException("Canal UCI de Stockfish cerrado")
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
        stockfishReady = false
        verifiedNetwork = null
        detectedUciName = null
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
    }
}
