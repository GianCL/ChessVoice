package com.chessvoice.app.core.engine

import android.app.ActivityManager
import android.content.Context
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.engine.ChessEngineGateway
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.EvaluatedLine
import com.chessvoice.core.engine.LocalAlphaBetaEngine
import com.chessvoice.core.engine.UciProtocolCodec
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
    val fallbackReason: String?
)

/**
 * Adaptador Android para Stockfish NNUE local vía binario nativo UCI (`libstockfish.so`
 * extraído en `nativeLibraryDir` para arm64-v8a / armeabi-v7a), con verificación real de
 * handshake UCI (`uci`/`uciok`/`readyok`), watchdog anti-bloqueo y respaldo automático
 * al motor local Kotlin (`LocalAlphaBetaEngine`).
 */
class StockfishAndroidEngineGateway(
    context: Context,
    private val fallbackEngine: LocalAlphaBetaEngine = LocalAlphaBetaEngine(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val binaryLocator: (() -> File?)? = null
) : ChessEngineGateway {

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

    private var lastThreads = -1
    private var lastHashMb = -1
    private var lastSkill = -1
    private var lastTargetElo: Int? = -1
    private var lastMultiPv = -1

    override val engineId: String
        get() = if (!stockfishUnavailable && stockfishReady) "stockfish-nnue-uci" else fallbackEngine.engineId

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
        val hashMb = if (totalMb in 1..3200) 16 else 32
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
            engineIdName = detectedUciName ?: engineDisplayName,
            binaryFound = bin != null,
            binaryPath = bin?.absolutePath,
            fallbackReason = if (stockfishUnavailable) lastErrorMessage else null
        )
    }

    override suspend fun evaluatePosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine> =
        withContext(ioDispatcher) {
            val board = ChessBoard.fromFen(fen).getOrThrow()
            val legal = board.legalMoves()
            if (legal.isEmpty()) return@withContext emptyList()

            if (stockfishUnavailable) {
                return@withContext fallbackEngine.evaluatePosition(fen, config)
            }

            engineMutex.withLock {
                var watchdogTask: ScheduledFuture<*>? = null
                try {
                    ensureProcessLocked()
                    val (defaultThreads, defaultHash) = recommendedDefaults
                    val threads = config.threads.coerceIn(1, defaultThreads)
                    val hash = config.hashMb.coerceIn(8, defaultHash.coerceAtLeast(32))
                    val skill = (config.skillLevel ?: 20).coerceIn(0, 20)
                    val targetElo = config.targetElo?.coerceIn(1320, 3190)
                    val multiPv = config.multiPv.coerceIn(1, 8)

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
                    if (targetElo == null && skill != lastSkill) {
                        sendCommandLocked("setoption name Skill Level value $skill")
                        lastSkill = skill
                    }
                    if (multiPv != lastMultiPv) {
                        sendCommandLocked("setoption name MultiPV value $multiPv")
                        lastMultiPv = multiPv
                    }

                    waitForReadyLocked()
                    sendCommandLocked("position fen $fen")

                    val goCmd = UciProtocolCodec.buildGoCommand(config)
                    sendCommandLocked(goCmd)

                    // Watchdog real: evita bloqueos indefinidos en readLine() si el proceso se atasca
                    val maxWaitMs = ((config.moveTimeMs ?: 1500L) + 6_500L).coerceIn(4_000L, 18_000L)
                    val procRef = process
                    watchdogTask = watchdogExecutor.schedule({
                        runCatching { sendStopAsync() }
                        runCatching {
                            Thread.sleep(400L)
                            if (procRef?.isAlive == true && process === procRef) {
                                procRef.destroyForcibly()
                            }
                        }
                    }, maxWaitMs, TimeUnit.MILLISECONDS)

                    val latestPerPv = LinkedHashMap<Int, EvaluatedLine>()
                    var bestMoveUci: String? = null

                    while (true) {
                        val line = reader?.readLine()
                            ?: throw IllegalStateException("Proceso Stockfish finalizado inesperadamente")
                        if (line.startsWith("info ")) {
                            UciProtocolCodec.parseInfoLine(board, line)?.let { parsed ->
                                latestPerPv[parsed.pvIndex] = parsed
                            }
                        } else if (line.startsWith("bestmove ")) {
                            bestMoveUci = UciProtocolCodec.parseBestMoveUci(line)
                            break
                        }
                    }
                    watchdogTask.cancel(false)

                    if (bestMoveUci == null) {
                        runCatching { sendCommandLocked("stop") }
                        throw IllegalStateException("Stockfish no devolvió bestmove válido")
                    }

                    val bestMove = legal.firstOrNull { it.toUci() == bestMoveUci }
                        ?: return@withLock fallbackEngine.evaluatePosition(fen, config)

                    if (latestPerPv.isEmpty()) {
                        listOf(
                            EvaluatedLine(
                                pvIndex = 1,
                                move = bestMove,
                                centipawns = null,
                                mateIn = null,
                                principalVariationUci = listOf(bestMove.toUci())
                            )
                        )
                    } else {
                        val sorted = latestPerPv.values.sortedBy { it.pvIndex }
                        if (sorted.first().move == bestMove) {
                            sorted
                        } else {
                            val existingMatch = sorted.firstOrNull { it.move == bestMove }
                            if (existingMatch != null) {
                                listOf(existingMatch.copy(pvIndex = 1)) +
                                    sorted.filter { it.move != bestMove }.mapIndexed { i, l -> l.copy(pvIndex = i + 2) }
                            } else {
                                listOf(
                                    sorted.first().copy(
                                        pvIndex = 1,
                                        move = bestMove,
                                        principalVariationUci = listOf(bestMove.toUci())
                                    )
                                ) + sorted.mapIndexed { i, l -> l.copy(pvIndex = i + 2) }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    watchdogTask?.cancel(false)
                    runCatching { sendStopAsync() }
                    throw e
                } catch (t: Throwable) {
                    watchdogTask?.cancel(false)
                    lastErrorMessage = t.message ?: t.javaClass.simpleName
                    destroyProcessLocked()
                    if (locateBinary() == null || t is SecurityException || t is java.io.IOException) {
                        stockfishUnavailable = true
                    }
                    fallbackEngine.evaluatePosition(fen, config)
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
        if (!candidate.canExecute()) {
            runCatching { candidate.setExecutable(true) }
        }
        return if (candidate.canExecute()) candidate else null
    }

    private fun ensureProcessLocked() {
        val current = process
        if (current != null && current.isAlive && writer != null && reader != null && stockfishReady) {
            return
        }
        destroyProcessLocked()

        val binary = locateBinary()
            ?: throw IllegalStateException("Binario libstockfish.so no disponible en esta arquitectura")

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
                throw IllegalStateException("Stockfish no respondió uciok")
            }

            sendCommandLocked("setoption name UCI_ShowWDL value true")
            sendCommandLocked("setoption name Move Overhead value 30")
            waitForReadyLocked()
        } finally {
            initWatchdog.cancel(false)
        }

        stockfishReady = true
        lastThreads = -1
        lastHashMb = -1
        lastSkill = -1
        lastTargetElo = -1
        lastMultiPv = -1
        lastErrorMessage = null
    }

    private fun waitForReadyLocked() {
        sendCommandLocked("isready")
        val readyWatchdog = watchdogExecutor.schedule({
            runCatching { process?.destroyForcibly() }
        }, 4_000L, TimeUnit.MILLISECONDS)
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
