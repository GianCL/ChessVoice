package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.engine.ChessEngineGateway
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.EvaluatedLine
import com.chessvoice.core.engine.HUMANIZED_BEGINNER_ID
import com.chessvoice.core.engine.HumanizedBeginnerEngine
import com.chessvoice.core.engine.KOTLIN_ENGINE_ID
import com.chessvoice.core.engine.LocalAlphaBetaEngine
import com.chessvoice.core.engine.RODENT_ID
import com.chessvoice.core.engine.RodentUciOptions
import com.chessvoice.core.engine.STOCKFISH_ID
import com.chessvoice.core.engine.UciProtocolCodec
import com.chessvoice.core.engine.UciSearch
import com.chessvoice.core.engine.positionCommand
import kotlinx.coroutines.runBlocking
import org.junit.Assume
import org.junit.Test
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Arnés reproducible de recalibración AUT-CHESSVOICE-11B en JVM usando el CÓDIGO KOTLIN REAL
 * (`BuiltInPersonalities`, `HumanizedBeginnerEngine`, `LocalAlphaBetaEngine`, `EngineBackedPersonalitySelector`)
 * más los binarios de escritorio Stockfish 19 y Rodent IV 0.33.
 *
 * Se omite en `./gradlew test` normal y se ejecuta explícitamente con:
 *   - `-Dchessvoice.runCalibration=tune950`  (sonda rápida de ajuste para 950 Elo)
 *   - `-Dchessvoice.runCalibration=full19`   (recalibración completa >= 100 partidas/perfil en 50 aperturas held-out)
 */
class CalibrationHarnessTest {

    private val sf19Exe = File("""E:\Proyectos\ChessVoice-AUT11\build\pc-engines\stockfish19.exe""")
    private val rodentExe = File("""E:\Proyectos\ChessVoice-AUT08\build\aut08-lab\rodent\rodent.exe""")
    private val outDir = File("""E:\Proyectos\ChessVoice-AUT11B\research\aut11b\recalibration_19p""")

    // 50 aperturas balanceadas HELD-OUT (no utilizadas en los experimentos de ajuste AUT-11 `pareos.PREFIXES`)
    private val heldOutOpenings50: List<List<String>> = listOf(
        // Sicilian variations
        listOf("e2e4", "c7c5", "g1f3", "b8c6", "d2d4", "c5d4"),
        listOf("e2e4", "c7c5", "g1f3", "e7e6", "d2d4", "c5d4"),
        listOf("e2e4", "c7c5", "b1c3", "b8c6", "g2g3", "g7g6"),
        listOf("e2e4", "c7c5", "c2c3", "g8f6", "e4e5", "f6d5"),
        listOf("e2e4", "c7c5", "g1f3", "d7d6", "f1b5", "c8d7"),
        // Open games (1.e4 e5)
        listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5"),
        listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6"),
        listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6"),
        listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "g8f6"),
        listOf("e2e4", "e7e5", "g1f3", "b8c6", "d2d4", "e5d4"),
        listOf("e2e4", "e7e5", "g1f3", "g8f6", "f3e5", "d7d6"),
        listOf("e2e4", "e7e5", "b1c3", "g8f6", "f1c4", "f8c5"),
        listOf("e2e4", "e7e5", "g1f3", "b8c6", "b1c3", "g8f6"),
        // French & Caro-Kann
        listOf("e2e4", "e7e6", "d2d4", "d7d5", "b1c3", "g8f6"),
        listOf("e2e4", "e7e6", "d2d4", "d7d5", "b1d2", "c7c5"),
        listOf("e2e4", "e7e6", "d2d4", "d7d5", "e4e5", "c7c5"),
        listOf("e2e4", "e7e6", "d2d4", "d7d5", "e4d5", "e6d5"),
        listOf("e2e4", "c7c6", "d2d4", "d7d5", "b1c3", "d5e4"),
        listOf("e2e4", "c7c6", "d2d4", "d7d5", "e4e5", "c8f5"),
        listOf("e2e4", "c7c6", "d2d4", "d7d5", "e4d5", "c6d5"),
        // Scandinavian, Pirc, Modern, Alekhine
        listOf("e2e4", "d7d5", "e4d5", "d8d5", "b1c3", "d5a5"),
        listOf("e2e4", "d7d6", "d2d4", "g8f6", "b1c3", "g7g6"),
        listOf("e2e4", "g7g6", "d2d4", "f8g7", "g1f3", "d7d6"),
        listOf("e2e4", "g8f6", "e4e5", "f6d5", "d2d4", "d7d6"),
        // Queen's Gambit & Slav & London
        listOf("d2d4", "d7d5", "c2c4", "e7e6", "b1c3", "g8f6"),
        listOf("d2d4", "d7d5", "c2c4", "c7c6", "g1f3", "g8f6"),
        listOf("d2d4", "d7d5", "c2c4", "d5c4", "g1f3", "g8f6"),
        listOf("d2d4", "d7d5", "c1f4", "g8f6", "e2e3", "c7c5"),
        listOf("d2d4", "d7d5", "g1f3", "g8f6", "c1f4", "e7e6"),
        listOf("d2d4", "d7d5", "b1c3", "g8f6", "c1g5", "e7e6"),
        // Indian Defenses (Nimzo, QID, KID, Grunfeld, Benoni, Dutch)
        listOf("d2d4", "g8f6", "c2c4", "e7e6", "b1c3", "f8b4"),
        listOf("d2d4", "g8f6", "c2c4", "e7e6", "g1f3", "b7b6"),
        listOf("d2d4", "g8f6", "c2c4", "e7e6", "g2g3", "d7d5"),
        listOf("d2d4", "g8f6", "c2c4", "g7g6", "b1c3", "f8g7"),
        listOf("d2d4", "g8f6", "c2c4", "g7g6", "b1c3", "d7d5"),
        listOf("d2d4", "g8f6", "c2c4", "c7c5", "d4d5", "e7e6"),
        listOf("d2d4", "g8f6", "g1f3", "g7g6", "c1f4", "f8g7"),
        listOf("d2d4", "g8f6", "c1g5", "d7d5", "e2e3", "e7e6"),
        listOf("d2d4", "f7f5", "g2g3", "g8f6", "f1g2", "e7e6"),
        // English & Reti
        listOf("c2c4", "e7e5", "b1c3", "g8f6", "g1f3", "b8c6"),
        listOf("c2c4", "e7e5", "b1c3", "b8c6", "g2g3", "g7g6"),
        listOf("c2c4", "c7c5", "b1c3", "b8c6", "g1f3", "g8f6"),
        listOf("c2c4", "g8f6", "b1c3", "e7e6", "g1f3", "d7d5"),
        listOf("c2c4", "g8f6", "g1f3", "g7g6", "b1c3", "f8g7"),
        listOf("g1f3", "d7d5", "g2g3", "g8f6", "f1g2", "e7e6"),
        listOf("g1f3", "d7d5", "d2d4", "g8f6", "c2c4", "e7e6"),
        listOf("g1f3", "g8f6", "c2c4", "c7c5", "b1c3", "b8c6"),
        listOf("g1f3", "c7c5", "c2c4", "b8c6", "d2d4", "c5d4"),
        listOf("b2b3", "d7d5", "c1b2", "g8f6", "e2e3", "e7e6"),
        listOf("f2f4", "d7d5", "g1f3", "g8f6", "e2e3", "g7g6")
    )

    private class DesktopUciEngine(
        private val exe: File,
        private val workingDir: File,
        override val engineId: String,
        private val isRodent: Boolean
    ) : ChessEngineGateway {
        override val engineDisplayName: String = engineId
        private val process: Process
        private val writer: BufferedWriter
        private val reader: BufferedReader
        private var lastTargetElo: Int? = -999
        private var lastMultiPv: Int = -1
        private val appliedOpts = HashMap<String, String>()

        init {
            process = ProcessBuilder(exe.absolutePath).directory(workingDir).redirectErrorStream(true).start()
            writer = BufferedWriter(OutputStreamWriter(process.outputStream, Charsets.UTF_8))
            reader = BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8))
            send("uci")
            while (true) {
                val line = reader.readLine() ?: error("$engineId closed on uci")
                if (line.trim() == "uciok") break
            }
            send("setoption name Threads value 1")
            send("setoption name Hash value 16")
            if (isRodent) send("setoption name UseBook value false")
            ready()
        }

        private fun send(cmd: String) {
            writer.write(cmd)
            writer.newLine()
            writer.flush()
        }

        private fun ready() {
            send("isready")
            while (true) {
                val line = reader.readLine() ?: error("$engineId closed on isready")
                if (line.trim() == "readyok") return
            }
        }

        override suspend fun evaluatePosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine> {
            val board = ChessBoard.fromFen(fen).getOrThrow()
            val legal = board.legalMoves()
            if (legal.isEmpty()) return emptyList()

            val targetElo = if (isRodent) config.targetElo?.coerceIn(800, 2800) else config.targetElo?.coerceIn(1320, 3190)
            val mpv = if (isRodent && targetElo != null && targetElo <= 1050) {
                1
            } else {
                config.multiPv.coerceIn(1, minOf(if (isRodent) 12 else 8, legal.size))
            }

            if (targetElo != lastTargetElo) {
                if (targetElo != null) {
                    send("setoption name UCI_LimitStrength value true")
                    send("setoption name UCI_Elo value $targetElo")
                } else {
                    send("setoption name UCI_LimitStrength value false")
                }
                lastTargetElo = targetElo
            }
            if (mpv != lastMultiPv) {
                send("setoption name MultiPV value $mpv")
                lastMultiPv = mpv
            }
            if (isRodent) {
                val san = RodentUciOptions.sanitize(config.uciOptions)
                for ((k, v) in san) {
                    if (appliedOpts[k] != v) {
                        send("setoption name $k value $v")
                        appliedOpts[k] = v
                    }
                }
            }
            ready()
            send(config.positionCommand(fen))
            send(UciProtocolCodec.buildGoCommand(config))
            val search = UciSearch(board, requestedMultiPv = mpv, engineId = engineId)
            var best: String? = null
            while (true) {
                val line = reader.readLine() ?: error("$engineId closed during search")
                if (line.startsWith("info ")) search.accept(line)
                else if (line.startsWith("bestmove ")) {
                    best = UciProtocolCodec.parseBestMoveUci(line)
                    break
                }
            }
            return search.finish(requireNotNull(best) { "No bestmove from $engineId" })
        }

        override fun stopSearch() { runCatching { send("stop") } }
        override fun close() {
            runCatching { send("quit") }
            runCatching { writer.close() }
            runCatching { reader.close() }
            runCatching { process.destroyForcibly() }
        }
    }

    private data class Contestant(
        val id: String,
        val profile: PersonalityProfile?, // null for pure random or raw SF19 anchor
        val rawAnchorElo: Int? = null,
        val rawAnchorNodes: Long? = null,
        val isPureRandom: Boolean = false
    )

    private data class GameRecord(
        val whiteId: String,
        val blackId: String,
        val scoreWhite: Double,
        val plies: Int,
        val openingIdx: Int,
        val whiteCastled: Boolean,
        val blackCastled: Boolean,
        val qTradePly: Int,
        val whiteCaps: Int,
        val blackCaps: Int,
        val whiteChecks: Int,
        val blackChecks: Int,
        val uciMoves: List<String>
    )

    private fun playGame(
        white: Contestant,
        black: Contestant,
        opening: List<String>,
        opIdx: Int,
        seed: Long,
        sf: DesktopUciEngine,
        rod: DesktopUciEngine
    ): GameRecord = runBlocking {
        val rng = Random(seed)
        val board = ChessBoard.initial()
        val history = ArrayList<String>()
        for (u in opening) {
            requireNotNull(board.makeUciMove(u)) { "Illegal opening move $u in op#$opIdx" }
            history.add(u)
        }

        val begEngine = HumanizedBeginnerEngine(Random(seed + 17))
        val selEngine = LocalAlphaBetaEngine(Random(seed + 31))

        val router = object : ChessEngineGateway {
            override val engineId: String = "router"
            override val engineDisplayName: String = "router"
            override suspend fun evaluatePosition(fen: String, config: EngineSearchConfig): List<EvaluatedLine> =
                when (config.enginePreference) {
                    HUMANIZED_BEGINNER_ID -> begEngine.evaluatePosition(fen, config)
                    KOTLIN_ENGINE_ID -> selEngine.evaluatePosition(fen, config)
                    RODENT_ID -> rod.evaluatePosition(fen, config)
                    else -> sf.evaluatePosition(fen, config)
                }
            override fun stopSearch() = Unit
            override fun close() = Unit
        }
        val selector = EngineBackedPersonalitySelector(router, random = rng)

        var plies = 0
        var wCastled = false
        var bCastled = false
        var qTradePly: Int? = null
        var wCaps = 0
        var bCaps = 0
        var wChecks = 0
        var bChecks = 0
        val repCounts = HashMap<String, Int>()
        repCounts[board.computeRepetitionKey()] = 1
        var scoreWhite = 0.5

        while (plies < 160) {
            val legal = board.legalMoves()
            if (legal.isEmpty()) {
                scoreWhite = if (board.inCheck(board.sideToMove)) {
                    if (board.sideToMove == Color.WHITE) 0.0 else 1.0
                } else {
                    0.5
                }
                break
            }
            if (board.halfMoveClock >= 100 || (repCounts[board.computeRepetitionKey()] ?: 0) >= 3) {
                scoreWhite = 0.5
                break
            }
            val isWhiteTurn = board.sideToMove == Color.WHITE
            val cur = if (isWhiteTurn) white else black

            val chosenMove: Move = when {
                cur.isPureRandom -> legal[rng.nextInt(legal.size)]
                cur.rawAnchorElo != null -> {
                    val cfg = EngineSearchConfig(
                        nodesLimit = cur.rawAnchorNodes,
                        moveTimeMs = if (cur.rawAnchorNodes == null) 45L else 1200L,
                        multiPv = 1,
                        threads = 1,
                        hashMb = 16,
                        targetElo = cur.rawAnchorElo,
                        initialFen = ChessBoard.INITIAL_FEN,
                        historyUci = history.toList(),
                        enginePreference = STOCKFISH_ID
                    )
                    sf.evaluatePosition(board.toFen(), cfg).first().move
                }
                else -> {
                    val prof = cur.profile!!
                    // Disable opening book during held-out opening test so all 50 openings are respected cleanly
                    val noBookProf = prof.copy(openingBookId = null, whiteOpeningBookId = null, blackOpeningBookId = null)
                    selector.chooseMoveWithDetails(
                        fen = board.toFen(),
                        uciHistory = history,
                        profile = noBookProf,
                        baseMoveTimeMs = 1500L,
                        threads = 1,
                        hashMb = 16
                    ).move
                }
            }

            val isCap = board.pieceAt(chosenMove.to) != null || chosenMove.isEnPassant
            if (isWhiteTurn) {
                if (isCap) wCaps++
                if (chosenMove.isCastleKingSide || chosenMove.isCastleQueenSide) wCastled = true
            } else {
                if (isCap) bCaps++
                if (chosenMove.isCastleKingSide || chosenMove.isCastleQueenSide) bCastled = true
            }

            board.makeMove(chosenMove)
            history.add(chosenMove.toUci())
            val repKey = board.computeRepetitionKey()
            repCounts[repKey] = (repCounts[repKey] ?: 0) + 1
            plies++
            if (board.inCheck(board.sideToMove)) {
                if (isWhiteTurn) wChecks++ else bChecks++
            }
            if (qTradePly == null) {
                var wq = 0; var bq = 0
                for (i in 0..63) {
                    val p = board.pieceAt(i) ?: continue
                    if (p.type == PieceType.QUEEN) {
                        if (p.color == Color.WHITE) wq++ else bq++
                    }
                }
                if (wq == 0 && bq == 0) qTradePly = plies
            }
        }

        if (plies >= 160 && board.legalMoves().isEmpty() && board.inCheck(board.sideToMove)) {
            scoreWhite = if (board.sideToMove == Color.WHITE) 0.0 else 1.0
        }
        GameRecord(
            whiteId = white.id, blackId = black.id, scoreWhite = scoreWhite, plies = plies,
            openingIdx = opIdx, whiteCastled = wCastled, blackCastled = bCastled,
            qTradePly = qTradePly ?: plies, whiteCaps = wCaps, blackCaps = bCaps,
            whiteChecks = wChecks, blackChecks = bChecks, uciMoves = history
        )
    }

    private fun runMatchups(matchups: List<Triple<Contestant, Contestant, Int>>, openings: List<List<String>>, workers: Int = 8): List<GameRecord> {
        val jobs = ArrayList<Triple<Contestant, Contestant, Pair<Int, Long>>>()
        var seed = 511000L
        for ((a, b, pairs) in matchups) {
            for (p in 0 until pairs) {
                val opIdx = p % openings.size
                jobs.add(Triple(a, b, opIdx to (seed++)))
                jobs.add(Triple(b, a, opIdx to (seed++)))
            }
        }
        val chunks = jobs.chunked(max(1, jobs.size / (workers * 2)))
        val pool = Executors.newFixedThreadPool(workers)
        try {
            val futures = chunks.map { chunk ->
                pool.submit(Callable {
                    val sf = DesktopUciEngine(sf19Exe, sf19Exe.parentFile, STOCKFISH_ID, false)
                    val rod = DesktopUciEngine(rodentExe, rodentExe.parentFile, RODENT_ID, true)
                    try {
                        chunk.map { (w, b, pair) ->
                            playGame(w, b, openings[pair.first], pair.first, pair.second, sf, rod)
                        }
                    } finally {
                        sf.close()
                        rod.close()
                    }
                })
            }
            return futures.flatMap { it.get() }
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun tune950ProbeOnRealKotlinEngine() {
        Assume.assumeTrue(System.getenv("CHESSVOICE_RUN_CALIBRATION") == "tune950")
        outDir.mkdirs()
        val sf1320 = Contestant("SF19_1320", null, rawAnchorElo = 1320, rawAnchorNodes = null)
        val lucas = Contestant("principiante", BuiltInPersonalities.PRINCIPIANTE)
        val tomas = Contestant("lab08_tomas", BuiltInPersonalities.TOMAS_LAGO)
        val elisa = Contestant("lab08_elisa", BuiltInPersonalities.ELISA_ROBLES)
        val tomasD3 = Contestant("tomas_d3_q0", BuiltInPersonalities.TOMAS_LAGO.copy(searchDepthCap = 3, humanNoiseCp = 75, engineOptions = mapOf("QuiesceMaxPly" to "0")))
        val elisaD3 = Contestant("elisa_d3_q0", BuiltInPersonalities.ELISA_ROBLES.copy(searchDepthCap = 3, humanNoiseCp = 70, engineOptions = mapOf("QuiesceMaxPly" to "0")))

        val pairs = listOf(
            Triple(tomas, lucas, 20),
            Triple(tomas, sf1320, 20),
            Triple(elisa, lucas, 20),
            Triple(elisa, sf1320, 20),
            Triple(tomasD3, sf1320, 20),
            Triple(elisaD3, sf1320, 20)
        )
        val tuneOpenings = listOf(
            listOf("e2e4", "e7e5", "g1f3", "b8c6"),
            listOf("d2d4", "d7d5", "c2c4", "e7e6"),
            listOf("e2e4", "c7c5", "g1f3", "d7d6"),
            listOf("d2d4", "g8f6", "c2c4", "g7g6"),
            listOf("e2e4", "c7c6", "d2d4", "d7d5"),
            listOf("e2e4", "e7e6", "d2d4", "d7d5"),
            listOf("c2c4", "e7e5", "b1c3", "g8f6"),
            listOf("g1f3", "d7d5", "d2d4", "g8f6"),
            listOf("e2e4", "e7e5", "b1c3", "g8f6"),
            listOf("d2d4", "d7d5", "g1f3", "g8f6")
        )
        val t0 = System.currentTimeMillis()
        val recs = runMatchups(pairs, tuneOpenings, workers = 8)
        val lines = ArrayList<String>()
        lines.add("=== TUNE 950 PROBE (${recs.size} games in ${(System.currentTimeMillis() - t0) / 1000.0}s) ===")
        for ((a, b, _) in pairs) {
            val sub = recs.filter { (it.whiteId == a.id && it.blackId == b.id) || (it.whiteId == b.id && it.blackId == a.id) }
            var w = 0; var d = 0; var l = 0; var aCast = 0
            for (g in sub) {
                val sa = if (g.whiteId == a.id) g.scoreWhite else 1.0 - g.scoreWhite
                when { sa == 1.0 -> w++; sa == 0.5 -> d++; else -> l++ }
                if ((g.whiteId == a.id && g.whiteCastled) || (g.blackId == a.id && g.blackCastled)) aCast++
            }
            val pct = (w + 0.5 * d) / sub.size
            val dElo = when {
                pct <= 0.001 -> "<-400"
                pct >= 0.999 -> ">+400"
                else -> String.format(Locale.US, "%+.1f", -400.0 * log10(1.0 / pct - 1.0))
            }
            lines.add(String.format(Locale.US, "  %-14s vs %-14s %2dW-%2dD-%2dL (%5.1f%%) dElo=%7s | A_castle=%4.1f%% | avgQ=%.1f",
                a.id, b.id, w, d, l, pct * 100.0, dElo, aCast * 100.0 / sub.size, sub.map { it.qTradePly }.average()))
        }
        val report = lines.joinToString("\n")
        File(outDir, "tune950_results.txt").writeText(report)
        println(report)
    }

    @Test
    fun full19PersonalitiesHeldOutRecalibration() {
        Assume.assumeTrue(System.getenv("CHESSVOICE_RUN_CALIBRATION") == "full19")
        outDir.mkdirs()

        val pureRand = Contestant("anchor_random", null, isPureRandom = true)
        val bridge800 = Contestant(
            "bridge_k800",
            BuiltInPersonalities.TOMAS_LAGO.copy(
                id = "bridge_k800",
                aggression = 50,
                defense = 50,
                positionalBias = 50,
                tacticalBias = 50,
                drawContempt = 0,
                searchDepthCap = 2,
                humanNoiseCp = 115,
                maxStyleEvalDropCp = 220,
                multiPvBreadth = 6,
                engineOptions = mapOf("QuiesceMaxPly" to "0")
            )
        )
        val anchors = mapOf(
            1320 to Contestant("anchor_sf1320", null, rawAnchorElo = 1320, rawAnchorNodes = null),
            1450 to Contestant("anchor_sf1450", null, rawAnchorElo = 1450, rawAnchorNodes = null),
            1600 to Contestant("anchor_sf1600", null, rawAnchorElo = 1600, rawAnchorNodes = null),
            1800 to Contestant("anchor_sf1800", null, rawAnchorElo = 1800, rawAnchorNodes = null),
            2000 to Contestant("anchor_sf2000", null, rawAnchorElo = 2000, rawAnchorNodes = null),
            2200 to Contestant("anchor_sf2200", null, rawAnchorElo = 2200, rawAnchorNodes = null),
            2400 to Contestant("anchor_sf2400", null, rawAnchorElo = 2400, rawAnchorNodes = null),
            2550 to Contestant("anchor_sf2550", null, rawAnchorElo = 2550, rawAnchorNodes = 120_000L),
            2700 to Contestant("anchor_sf2700", null, rawAnchorElo = 2700, rawAnchorNodes = 150_000L),
            2850 to Contestant("anchor_sf2850", null, rawAnchorElo = 2850, rawAnchorNodes = 180_000L)
        )
        val byId = BuiltInPersonalities.allPersonalities().associate { it.id to Contestant(it.id, it) }

        // >= 100 games per profile on 50 completely held-out balanced openings!
        val matchups = listOf(
            // Child & Beginner ladder (non-saturated adjacent chain + 800 bridge to 950 & SF1320)
            Triple(byId["child_300"]!!,    pureRand,            30), // 60g
            Triple(byId["child_400"]!!,    byId["child_300"]!!, 30), // 60g
            Triple(byId["child_500"]!!,    byId["child_400"]!!, 30), // 60g
            Triple(byId["principiante"]!!, byId["child_500"]!!, 30), // 60g
            Triple(byId["lab08_nora"]!!,   byId["child_500"]!!, 25), // 50g
            Triple(byId["lab08_nora"]!!,   byId["principiante"]!!, 25), // 50g
            Triple(byId["child_500"]!!,    byId["child_300"]!!, 20), // 40g
            Triple(byId["principiante"]!!, byId["child_400"]!!, 20), // 40g
            Triple(bridge800,              byId["principiante"]!!, 25), // 50g
            Triple(bridge800,              byId["lab08_nora"]!!, 25), // 50g
            Triple(byId["lab08_tomas"]!!,  bridge800,           25), // 50g
            Triple(byId["lab08_tomas"]!!,  anchors[1320]!!,     25), // 50g
            Triple(byId["lab08_elisa"]!!,  bridge800,           25), // 50g
            Triple(byId["lab08_elisa"]!!,  anchors[1320]!!,     25), // 50g
            Triple(byId["lab08_tomas"]!!,  byId["lab08_elisa"]!!, 25), // 50g (direct style comparison!)

            // Tier 3 Rodent IV (100 games each against 2 adjacent SF19 anchors = 50 pairs = 100g)
            Triple(byId["equilibrado"]!!,  anchors[1320]!!,     25),
            Triple(byId["equilibrado"]!!,  anchors[1600]!!,     25),
            Triple(byId["atacante"]!!,     anchors[1450]!!,     25),
            Triple(byId["atacante"]!!,     anchors[1600]!!,     25),
            Triple(byId["lab08_leo"]!!,    anchors[1450]!!,     25),
            Triple(byId["lab08_leo"]!!,    anchors[1600]!!,     25),
            Triple(byId["defensivo"]!!,    anchors[1450]!!,     25),
            Triple(byId["defensivo"]!!,    anchors[1800]!!,     25),
            Triple(byId["lab08_ines"]!!,   anchors[1450]!!,     25),
            Triple(byId["lab08_ines"]!!,   anchors[1800]!!,     25),
            Triple(byId["tactico"]!!,      anchors[1600]!!,     25),
            Triple(byId["tactico"]!!,      anchors[2000]!!,     25),
            Triple(byId["posicional"]!!,   anchors[1600]!!,     25),
            Triple(byId["posicional"]!!,   anchors[2000]!!,     25),
            Triple(byId["avanzado"]!!,     anchors[2000]!!,     25),
            Triple(byId["avanzado"]!!,     anchors[2200]!!,     25),
            Triple(byId["lab08_saul"]!!,   anchors[2000]!!,     25),
            Triple(byId["lab08_saul"]!!,   anchors[2200]!!,     25),
            Triple(byId["lab08_ada"]!!,    anchors[2200]!!,     25),
            Triple(byId["lab08_ada"]!!,    anchors[2400]!!,     25),

            // Tier 4 Stockfish 19 (100 games each)
            Triple(byId["lab08_bruno"]!!,  anchors[2400]!!,     25),
            Triple(byId["lab08_bruno"]!!,  anchors[2550]!!,     25),
            Triple(byId["maestro"]!!,      anchors[2550]!!,     25),
            Triple(byId["maestro"]!!,      anchors[2850]!!,     25)
        )

        val t0 = System.currentTimeMillis()
        val games = runMatchups(matchups, heldOutOpenings50, workers = 8)
        val elapsedSec = (System.currentTimeMillis() - t0) / 1000.0
        println("=== AUT-11B FULL HELD-OUT RECALIBRATION: ${games.size} games in ${String.format(Locale.US, "%.1f", elapsedSec)}s ===")

        // Bradley-Terry MLE anchored on SF19 UCI_Elo ladder
        val fixedAnchors = anchors.entries.associate { "anchor_sf${it.key}" to it.key.toDouble() }
        val allPlayers = (games.map { it.whiteId } + games.map { it.blackId }).distinct()

        fun fitBt(sample: List<GameRecord>): Map<String, Double> {
            val ratings = HashMap<String, Double>()
            for (p in allPlayers) {
                ratings[p] = fixedAnchors[p] ?: (byId[p]?.profile?.targetElo?.toDouble() ?: 200.0)
            }
            val free = allPlayers.filter { it !in fixedAnchors }
            val scale = ln(10.0) / 400.0
            repeat(80) {
                for (p in free) {
                    var grad = 0.0
                    var hess = 0.0
                    // Weak ridge prior around 0 only to keep non-anchored random finite
                    for (g in sample) {
                        if (g.whiteId != p && g.blackId != p) continue
                        val opp = if (g.whiteId == p) g.blackId else g.whiteId
                        val actual = if (g.whiteId == p) g.scoreWhite else 1.0 - g.scoreWhite
                        val expected = 1.0 / (1.0 + exp(-scale * (ratings[p]!! - ratings[opp]!!)))
                        grad += (actual - expected) * scale
                        hess += expected * (1.0 - expected) * scale * scale
                    }
                    if (hess > 1e-9) {
                        val step = (grad / (hess + 1e-6)).coerceIn(-120.0, 120.0)
                        ratings[p] = (ratings[p]!! + step).coerceIn(-200.0, 3600.0)
                    }
                }
            }
            return ratings
        }

        val pointEst = fitBt(games)
        val bootRng = Random(1111)
        val bootSamples = HashMap<String, MutableList<Double>>().apply {
            allPlayers.forEach { put(it, ArrayList()) }
        }
        repeat(150) {
            val resamp = List(games.size) { games[bootRng.nextInt(games.size)] }
            val est = fitBt(resamp)
            for ((k, v) in est) bootSamples[k]!!.add(v)
        }

        // Write games CSV & PGN
        File(outDir, "games_19p.csv").bufferedWriter().use { w ->
            w.write("white,black,score_white,plies,opening_idx,white_castled,black_castled,q_trade_ply,white_caps,black_caps,white_checks,black_checks\n")
            for (g in games) {
                w.write("${g.whiteId},${g.blackId},${g.scoreWhite},${g.plies},${g.openingIdx},${g.whiteCastled},${g.blackCastled},${g.qTradePly},${g.whiteCaps},${g.blackCaps},${g.whiteChecks},${g.blackChecks}\n")
            }
        }
        File(outDir, "games_19p.pgn").bufferedWriter().use { w ->
            games.forEachIndexed { idx, g ->
                val res = when (g.scoreWhite) { 1.0 -> "1-0"; 0.0 -> "0-1"; else -> "1/2-1/2" }
                w.write("[Event \"AUT-CHESSVOICE-11B Held-Out Recalibration\"]\n")
                w.write("[Round \"${idx + 1}\"]\n[White \"${g.whiteId}\"]\n[Black \"${g.blackId}\"]\n[Result \"$res\"]\n\n")
                w.write(g.uciMoves.joinToString(" ") + " $res\n\n")
            }
        }

        val summaryLines = ArrayList<String>()
        summaryLines.add("profile_id,persona_name,engine,games,W,D,L,score_pct,nominal_elo,observed_elo,ci95_half,delta,avg_plies,castling_pct,queen_trade_ply,avg_caps,avg_checks")
        for (prof in BuiltInPersonalities.allPersonalities()) {
            val sub = games.filter { it.whiteId == prof.id || it.blackId == prof.id }
            var wins = 0; var draws = 0; var losses = 0
            var cast = 0; var capsSum = 0; var chkSum = 0
            for (g in sub) {
                val isW = g.whiteId == prof.id
                val sc = if (isW) g.scoreWhite else 1.0 - g.scoreWhite
                when { sc == 1.0 -> wins++; sc == 0.5 -> draws++; else -> losses++ }
                if (if (isW) g.whiteCastled else g.blackCastled) cast++
                capsSum += if (isW) g.whiteCaps else g.blackCaps
                chkSum += if (isW) g.whiteChecks else g.blackChecks
            }
            val n = sub.size
            val pct = (wins + 0.5 * draws) * 100.0 / max(1, n)
            val obs = pointEst[prof.id]!!
            val bs = bootSamples[prof.id]!!.sorted()
            val ciHalf = (bs[(bs.size * 0.975).toInt().coerceAtMost(bs.lastIndex)] - bs[(bs.size * 0.025).toInt()]) / 2.0
            val delta = obs - prof.targetElo
            val avgPlies = sub.map { it.plies }.average()
            val castPct = cast * 100.0 / max(1, n)
            val qPly = sub.map { it.qTradePly }.average()
            val avgCaps = capsSum.toDouble() / max(1, n)
            val avgChk = chkSum.toDouble() / max(1, n)

            val line = String.format(
                Locale.US,
                "%s,%s,%s,%d,%d,%d,%d,%.1f,%d,%.1f,%.1f,%+.1f,%.1f,%.1f,%.1f,%.1f,%.1f",
                prof.id, prof.personaName, prof.engineId, n, wins, draws, losses, pct,
                prof.targetElo, obs, ciHalf, delta, avgPlies, castPct, qPly, avgCaps, avgChk
            )
            summaryLines.add(line)
            println(String.format(
                Locale.US,
                "  %-14s (%-13s) %-25s %3dg %2dW-%2dD-%2dL (%5.1f%%) Nom=%4d Obs=%6.1f (±%4.1f) Δ=%+6.1f | plies=%5.1f cast=%4.1f%% qPly=%4.1f",
                prof.id, prof.personaName, prof.engineId, n, wins, draws, losses, pct,
                prof.targetElo, obs, ciHalf, delta, avgPlies, castPct, qPly
            ))
        }
        File(outDir, "calibration_summary_19p.csv").writeText(summaryLines.joinToString("\n"))
        println("Saved AUT-11B recalibration artifacts to ${outDir.absolutePath}")
    }

    @Test
    fun refineAdjustedProfilesHeldOut() {
        Assume.assumeTrue(System.getenv("CHESSVOICE_RUN_CALIBRATION") == "refine9")
        outDir.mkdirs()

        val anchors = mapOf(
            1320 to Contestant("anchor_sf1320", null, rawAnchorElo = 1320, rawAnchorNodes = 12_000L),
            1550 to Contestant("anchor_sf1550", null, rawAnchorElo = 1550, rawAnchorNodes = 25_000L),
            1800 to Contestant("anchor_sf1800", null, rawAnchorElo = 1800, rawAnchorNodes = 45_000L),
            2100 to Contestant("anchor_sf2100", null, rawAnchorElo = 2100, rawAnchorNodes = 70_000L),
            2300 to Contestant("anchor_sf2300", null, rawAnchorElo = 2300, rawAnchorNodes = 95_000L),
            2700 to Contestant("anchor_sf2700", null, rawAnchorElo = 2700, rawAnchorNodes = 150_000L)
        )
        val byId = BuiltInPersonalities.allPersonalities().associate {
            // Mirror production Android safety cap (550ms for Rodent low-nps)
            it.id to Contestant(it.id, it)
        }
        val bridge800 = Contestant(
            "bridge_k800",
            BuiltInPersonalities.TOMAS_LAGO.copy(
                id = "bridge_k800", aggression = 50, defense = 50, positionalBias = 50,
                tacticalBias = 50, drawContempt = 0, searchDepthCap = 2,
                humanNoiseCp = 115, maxStyleEvalDropCp = 220, multiPvBreadth = 6,
                engineOptions = mapOf("QuiesceMaxPly" to "0")
            )
        )

        val matchups = listOf(
            // 100 games each for the 9 refined profiles on the 50 held-out openings
            Triple(byId["lab08_tomas"]!!, bridge800,       25),
            Triple(byId["lab08_tomas"]!!, anchors[1320]!!, 25),
            Triple(byId["lab08_elisa"]!!, bridge800,       25),
            Triple(byId["lab08_elisa"]!!, anchors[1320]!!, 25),
            Triple(byId["atacante"]!!,    anchors[1550]!!, 50),
            Triple(byId["tactico"]!!,     anchors[1800]!!, 50),
            Triple(byId["posicional"]!!,  anchors[1800]!!, 50),
            Triple(byId["avanzado"]!!,    anchors[2100]!!, 50),
            Triple(byId["lab08_saul"]!!,  anchors[2100]!!, 50),
            Triple(byId["lab08_ada"]!!,   anchors[2300]!!, 50),
            Triple(byId["maestro"]!!,     anchors[2700]!!, 50)
        )

        val t0 = System.currentTimeMillis()
        // Override playGame baseMoveTimeMs via profile thinkingTimeMultiplier (all Rodent <= 1.0 * 550ms -> fast!)
        val games = runMatchupsFast(matchups, heldOutOpenings50, workers = 8)
        val elapsed = (System.currentTimeMillis() - t0) / 1000.0
        println("=== AUT-11B REFINED 9 PROFILES (${games.size} games in ${String.format(Locale.US, "%.1f", elapsed)}s) ===")

        val outLines = ArrayList<String>()
        outLines.add("profile_id,persona_name,engine,anchor,games,W,D,L,score_pct,nominal_elo,est_elo_vs_anchor,ci95_half,delta,avg_plies,castling_pct,q_trade_ply")
        val targetProfiles = listOf("lab08_tomas", "lab08_elisa", "atacante", "tactico", "posicional", "avanzado", "lab08_saul", "lab08_ada", "maestro")
        for (pid in targetProfiles) {
            val prof = BuiltInPersonalities.findById(pid)
            val sub = games.filter { it.whiteId == pid || it.blackId == pid }
            val sfOnly = sub.filter { it.whiteId.startsWith("anchor_sf") || it.blackId.startsWith("anchor_sf") }
            val evalSet = if (sfOnly.isNotEmpty()) sfOnly else sub
            var w = 0; var d = 0; var l = 0; var cast = 0
            for (g in evalSet) {
                val isW = g.whiteId == pid
                val sc = if (isW) g.scoreWhite else 1.0 - g.scoreWhite
                when { sc == 1.0 -> w++; sc == 0.5 -> d++; else -> l++ }
                if (if (isW) g.whiteCastled else g.blackCastled) cast++
            }
            val n = evalSet.size
            val pct = (w + 0.5 * d) / max(1, n)
            val anchorId = evalSet.first().let { if (it.whiteId == pid) it.blackId else it.whiteId }
            val anchorElo = anchorId.removePrefix("anchor_sf").toDoubleOrNull() ?: 1320.0
            val diff = when {
                pct <= 0.005 -> -400.0
                pct >= 0.995 -> 400.0
                else -> -400.0 * log10(1.0 / pct - 1.0)
            }
            val obs = anchorElo + diff
            val se = sqrt(max(1e-6, pct * (1.0 - pct) / n))
            val ci = if (pct in 0.02..0.98) 1.96 * se * (400.0 / ln(10.0)) / max(0.08, pct * (1.0 - pct)) else 140.0
            val line = String.format(
                Locale.US, "%s,%s,%s,%s,%d,%d,%d,%d,%.1f,%d,%.1f,%.1f,%+.1f,%.1f,%.1f,%.1f",
                pid, prof.personaName, prof.engineId, anchorId, n, w, d, l, pct * 100.0,
                prof.targetElo, obs, ci, obs - prof.targetElo,
                evalSet.map { it.plies }.average(), cast * 100.0 / max(1, n), evalSet.map { it.qTradePly }.average()
            )
            outLines.add(line)
            println("  $line")
        }
        File(outDir, "calibration_refined_9p.csv").writeText(outLines.joinToString("\n"))
        File(outDir, "games_refined_9p.pgn").bufferedWriter().use { w ->
            games.forEachIndexed { idx, g ->
                val res = when (g.scoreWhite) { 1.0 -> "1-0"; 0.0 -> "0-1"; else -> "1/2-1/2" }
                w.write("[Event \"AUT-CHESSVOICE-11B Refined Held-Out\"]\n[Round \"${idx + 1}\"]\n[White \"${g.whiteId}\"]\n[Black \"${g.blackId}\"]\n[Result \"$res\"]\n\n")
                w.write(g.uciMoves.joinToString(" ") + " $res\n\n")
            }
        }
    }

    private fun runMatchupsFast(matchups: List<Triple<Contestant, Contestant, Int>>, openings: List<List<String>>, workers: Int): List<GameRecord> {
        val jobs = ArrayList<Triple<Contestant, Contestant, Pair<Int, Long>>>()
        var seed = 711000L
        for ((a, b, pairs) in matchups) {
            for (p in 0 until pairs) {
                val opIdx = p % openings.size
                jobs.add(Triple(a, b, opIdx to (seed++)))
                jobs.add(Triple(b, a, opIdx to (seed++)))
            }
        }
        val chunks = jobs.chunked(max(1, jobs.size / (workers * 2)))
        val pool = Executors.newFixedThreadPool(workers)
        try {
            val futures = chunks.map { chunk ->
                pool.submit(Callable {
                    val sf = DesktopUciEngine(sf19Exe, sf19Exe.parentFile, STOCKFISH_ID, false)
                    val rod = DesktopUciEngine(rodentExe, rodentExe.parentFile, RODENT_ID, true)
                    try {
                        chunk.map { (w, b, pair) ->
                            // Cap Rodent low-nps moveTime to 550ms (mirroring ThermalAndBatteryPolicy)
                            val wFast = if (w.profile?.engineId == RODENT_ID && (w.profile.uciEloLimit ?: 2800) <= 1650) {
                                w.copy(profile = w.profile.copy(thinkingTimeMultiplier = 0.35f))
                            } else w
                            val bFast = if (b.profile?.engineId == RODENT_ID && (b.profile.uciEloLimit ?: 2800) <= 1650) {
                                b.copy(profile = b.profile.copy(thinkingTimeMultiplier = 0.35f))
                            } else b
                            playGame(wFast, bFast, openings[pair.first], pair.first, pair.second, sf, rod)
                        }
                    } finally {
                        sf.close()
                        rod.close()
                    }
                })
            }
            return futures.flatMap { it.get() }
        } finally {
            pool.shutdownNow()
        }
    }
}
