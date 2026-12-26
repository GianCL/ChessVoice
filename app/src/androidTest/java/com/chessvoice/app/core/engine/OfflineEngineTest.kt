package com.chessvoice.app.core.engine

import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessGame
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.KOTLIN_ENGINE_ID
import com.chessvoice.core.engine.STOCKFISH_ID
import com.chessvoice.core.personalities.BuiltInPersonalities
import com.chessvoice.core.personalities.EngineBackedPersonalitySelector
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import kotlin.random.Random

class OfflineEngineTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun packagedBinarySearchAndRestart() = runBlocking {
        val engine = StockfishAndroidEngineGateway(context)
        try {
            val start = SystemClock.elapsedRealtime()
            val diag = engine.warmUpAndVerify()
            assertTrue(diag.toString(), diag.isStockfishActive && diag.verifiedByUciHandshake)
            assertTrue(diag.engineIdName.contains("Stockfish 19"))
            val startup = SystemClock.elapsedRealtime() - start
            val moves = listOf("e2e4", "e7e5", "g1f3")
            val game = ChessGame.restore(ChessBoard.INITIAL_FEN, moves).getOrThrow()
            val config = EngineSearchConfig(threads = 1, hashMb = 16, depthLimit = 4,
                moveTimeMs = 10000L, multiPv = 3, historyUci = moves)
            val lines = engine.evaluatePosition(game.toFen(), config)
            val after = engine.currentDiagnostics()
            Log.i("CV08", "startupMs=$startup network=${after.nnueNetwork} lines=${lines.size}")
            assertEquals(after.toString(), "nn-1a298aa575a0.nnue", after.nnueNetwork)
            assertEquals(3, lines.map { it.move }.distinct().size)
            for (line in lines) {
                assertEquals(STOCKFISH_ID, line.engineId)
                assertTrue(line.move in game.legalMoves())
                assertEquals(line.move.toUci(), line.principalVariationUci.first())
                assertNotNull(line.centipawns)
            }
            engine.releaseIdleProcess()
            assertFalse(engine.currentDiagnostics().isStockfishActive)
            val mate = engine.evaluatePosition("6k1/5ppp/8/8/8/8/5PPP/3Q2K1 w - - 0 1",
                config.copy(historyUci = emptyList(), multiPv = 1)).first()
            assertEquals(STOCKFISH_ID, mate.engineId)
            assertEquals("d1d8", mate.move.toUci())
            assertEquals(1, mate.mateIn)
        } finally {
            engine.close()
        }
    }

    // Same legal candidates for every style. No clock handicap, book or random noise.
    @Test fun matchedStylePanel() = runBlocking {
        val engine = StockfishAndroidEngineGateway(context)
        val selector = EngineBackedPersonalitySelector(engine)
        val base = BuiltInPersonalities.EQUILIBRADO
        fun pilot(id: String, attack: Int, defense: Int, sacrifice: Int, position: Int, tactics: Int) =
            base.copy(id = "lab08_$id", aggression = attack, defense = defense,
                sacrificeWillingness = sacrifice, positionalBias = position, tacticalBias = tactics)
        val profiles = BuiltInPersonalities.allPersonalities() + listOf(
            pilot("nora", 52, 53, 5, 26, 80), pilot("tomas", 86, 24, 67, 41, 73),
            pilot("elisa", 15, 93, 8, 70, 35), pilot("leo", 28, 96, 15, 42, 62),
            pilot("ines", 66, 76, 55, 20, 90), pilot("saul", 98, 10, 98, 18, 91),
            pilot("ada", 35, 79, 30, 96, 52), pilot("bruno", 41, 55, 33, 99, 10)
        )
        assertEquals(19, profiles.distinctBy { it.id }.size)
        val cases = InstrumentationRegistry.getInstrumentation().context.assets
            .open("positions08.csv").bufferedReader().use { it.readLines() }
        assertEquals(20, cases.size)
        try {
            for (row in cases) {
                val moves = row.substringAfter(',').split(' ').filter { it.isNotEmpty() }
                val game = ChessGame.restore(ChessBoard.INITIAL_FEN, moves).getOrThrow()
                val fen = game.toFen()
                val board = ChessBoard.fromFen(fen).getOrThrow()
                val config = EngineSearchConfig(threads = 1, hashMb = 16, depthLimit = 7,
                    moveTimeMs = 15000L, multiPv = 5, historyUci = moves)
                val start = SystemClock.elapsedRealtime()
                val lines = engine.evaluatePosition(fen, config)
                val ms = SystemClock.elapsedRealtime() - start
                assertTrue(lines.size > 1)
                assertTrue(lines.all { it.engineId == STOCKFISH_ID && it.move in game.legalMoves() })
                val choices = profiles.map { profile ->
                    val equal = profile.copy(uciEloLimit = null, skillLevel = 20,
                        humanNoiseCp = 0, targetElo = 1600, maxStyleEvalDropCp = 35)
                    val line = selector.selectStyledLine(board, lines, equal)
                    if (lines.first().mateIn == 1) assertEquals(1, line.mateIn)
                    profile.id + "=" + line.move.toUci()
                }
                Log.i("CV08", "panel " + row.substringBefore(',') + " $ms " +
                    lines.first().move.toUci() + " " + choices.joinToString(" "))
            }
        } finally {
            engine.close()
        }
    }

    @Test fun twoGamesWithReversedColors() = runBlocking {
        val profiles = listOf(BuiltInPersonalities.ATACANTE, BuiltInPersonalities.DEFENSIVO)
        for (white in 0..1) {
            val engine = StockfishAndroidEngineGateway(context)
            try {
                val selector = EngineBackedPersonalitySelector(engine, random = Random(808))
                val game = ChessGame.newGame().getOrThrow()
                val log = mutableListOf<String>()
                while (game.pgnResultToken() == "*" && log.size < 200) {
                    val profile = profiles[(white + log.size) % 2]
                    val move = selector.chooseMoveWithDetails(game.toFen(),
                        game.history.map { it.move.toUci() }, profile,
                        threads = 1, hashMb = 16, baseMoveTimeMs = 120,
                        remainingTimeMs = 1800L)
                    assertTrue(move.sourceId, move.sourceId == STOCKFISH_ID || move.fromOpeningBook)
                    assertNotNull(game.playMove(move.move))
                    log.add((if (move.fromOpeningBook) "B" else "S") + move.move.toUci())
                }
                assertTrue(log.any { it.startsWith("B") } && log.any { it.startsWith("S") })
                Log.i("CV08", "game " + profiles[white].id + " " + game.pgnResultToken() +
                    " " + log.joinToString(" "))
            } finally {
                engine.close()
            }
        }
    }

    @Test fun missingBinaryFallbackAndExplicitRetry() = runBlocking {
        var missing = true
        val engine = StockfishAndroidEngineGateway(context, binaryLocator = {
            if (missing) null else File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")
        })
        try {
            val selector = EngineBackedPersonalitySelector(engine, random = Random(807))
            val profile = BuiltInPersonalities.ATACANTE
            val opening = selector.chooseMoveWithDetails(ChessBoard.INITIAL_FEN, emptyList(), profile)
            assertTrue(opening.sourceId.startsWith("book:"))
            assertFalse(engine.warmUpAndVerify().isStockfishActive)
            val noBook = profile.copy(openingBookId = null, searchDepthCap = 2)
            val backup = selector.chooseMoveWithDetails(ChessBoard.INITIAL_FEN, emptyList(), noBook)
            assertEquals(KOTLIN_ENGINE_ID, backup.sourceId)
            assertTrue(backup.move in ChessBoard.initial().legalMoves())
            missing = false
            val retry = engine.warmUpAndVerify()
            assertTrue(retry.toString(), retry.isStockfishActive)
            val recovered = selector.chooseMoveWithDetails(ChessBoard.INITIAL_FEN, emptyList(), noBook)
            assertEquals(STOCKFISH_ID, recovered.sourceId)
            assertNull(engine.currentDiagnostics().fallbackReason)
        } finally {
            engine.close()
        }
    }

    @Test fun corruptedSameSizeNnueFileRecoversAutomatically() = runBlocking {
        val engine = StockfishAndroidEngineGateway(context)
        try {
            val initialDiag = engine.warmUpAndVerify()
            assertTrue(initialDiag.toString(), initialDiag.isStockfishActive && initialDiag.verifiedByUciHandshake)
            engine.releaseIdleProcess()

            val nnueFile = File(File(context.filesDir, "nnue"), StockfishAndroidEngineGateway.NNUE_FILE_NAME)
            assertTrue("Archivo NNUE debe existir tras inicialización", nnueFile.isFile)
            assertEquals(StockfishAndroidEngineGateway.NNUE_EXPECTED_SIZE_BYTES, nnueFile.length())

            // Corromper el archivo en disco conservando EXACTAMENTE el mismo tamaño en bytes
            RandomAccessFile(nnueFile, "rw").use { raf ->
                val head = ByteArray(4096) { 0x5A }
                raf.seek(0L)
                raf.write(head)
                raf.seek(StockfishAndroidEngineGateway.NNUE_EXPECTED_SIZE_BYTES / 2)
                raf.write(head)
            }
            assertEquals(StockfishAndroidEngineGateway.NNUE_EXPECTED_SIZE_BYTES, nnueFile.length())
            assertNotEquals(
                "El archivo dañado debe tener SHA-256 distinto antes de la recuperación",
                StockfishAndroidEngineGateway.NNUE_EXPECTED_SHA256,
                java.security.MessageDigest.getInstance("SHA-256").digest(nnueFile.readBytes()).joinToString("") { "%02x".format(it) }
            )

            // Al reanudar, StockfishAndroidEngineGateway debe detectar el SHA-256 dañado, re-extraer y arrancar limpio
            val recoveredDiag = engine.warmUpAndVerify()
            assertTrue(recoveredDiag.toString(), recoveredDiag.isStockfishActive && recoveredDiag.verifiedByUciHandshake)
            assertEquals(
                "El archivo NNUE recuperado debe restaurar exactamente el SHA-256 oficial",
                StockfishAndroidEngineGateway.NNUE_EXPECTED_SHA256,
                java.security.MessageDigest.getInstance("SHA-256").digest(nnueFile.readBytes()).joinToString("") { "%02x".format(it) }
            )

            val lines = engine.evaluatePosition(
                ChessBoard.INITIAL_FEN,
                EngineSearchConfig(threads = 1, hashMb = 16, depthLimit = 4, moveTimeMs = 10_000L, multiPv = 1)
            )
            assertTrue(lines.isNotEmpty())
            assertEquals(STOCKFISH_ID, lines.first().engineId)
            assertEquals(StockfishAndroidEngineGateway.NNUE_FILE_NAME, engine.currentDiagnostics().nnueNetwork)
        } finally {
            engine.close()
        }
    }
}
