package com.chessvoice.app.core.engine

import android.os.Debug
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chessvoice.app.core.personalities.AndroidSqliteOpeningRepository
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.ChessGame
import com.chessvoice.core.engine.EngineSearchConfig
import com.chessvoice.core.engine.HUMANIZED_BEGINNER_ID
import com.chessvoice.core.engine.KOTLIN_ENGINE_ID
import com.chessvoice.core.engine.RODENT_ID
import com.chessvoice.core.engine.STOCKFISH_ID
import com.chessvoice.core.personalities.BuiltInPersonalities
import com.chessvoice.core.personalities.EngineBackedPersonalitySelector
import com.chessvoice.core.personalities.OpeningPackLine
import com.chessvoice.core.personalities.OpeningPackPayload
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class HybridMultiEngineAndSqliteTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun bothNativeEnginesAndHybridRouterWorkOfflineOnAndroid(): Unit = runBlocking {
        val hybrid = HybridAndroidEngineGateway(context)
        val openingRepo = AndroidSqliteOpeningRepository(context)
        try {
            val diag = hybrid.warmUpAndVerify()
            Log.i("AUT09", "diag stockfish=${diag.isStockfishActive} rodent=${diag.isRodentActive} name=${diag.engineIdName} nnue=${diag.nnueNetwork}")
            assertTrue("Stockfish 19 debe activarse por UCI en Android", diag.isStockfishActive)
            assertTrue("Stockfish 19 debe reportarse en engineIdName", diag.engineIdName.contains("Stockfish 19"))
            assertTrue("Rodent IV 0.33 debe activarse por UCI en Android", diag.isRodentActive)

            val selector = EngineBackedPersonalitySelector(
                engineGateway = hybrid,
                random = Random(909),
                openingRepository = openingRepo
            )

            // 1) Verificar apertura desde SQLite con transposición y ECO
            val transposed = ChessBoard.initial().apply {
                listOf("g1f3", "b8c6", "e2e4", "e7e5").forEach { assertNotNull(makeUciMove(it)) }
            }
            val bookDecision = selector.chooseMoveWithDetails(
                fen = transposed.toFen(),
                uciHistory = listOf("g1f3", "b8c6", "e2e4", "e7e5"),
                profile = BuiltInPersonalities.ATACANTE,
                baseMoveTimeMs = 150L
            )
            assertTrue("Debe resolver transposición desde SQLite", bookDecision.fromOpeningBook)
            assertTrue(bookDecision.sourceId.startsWith("book:"))
            assertNotNull("Debe informar código ECO desde SQLite", bookDecision.openingEco)

            // 2) Verificar importación de paquete abierto en overlay SQLite
            val customKey = ChessBoard.fromFen("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1")
                .getOrThrow().computeRepetitionKey()
            val imported = openingRepo.importPack(
                OpeningPackPayload(
                    packId = "android_test_pack",
                    license = "CC0",
                    lines = listOf(
                        OpeningPackLine("book_attacking", "b", customKey, "c7c5", 100, "B20", "atacante")
                    )
                )
            )
            assertEquals(1, imported)

            // 3) Posición de medio juego fuera de libro: verificar enrutamiento real Rodent IV vs Stockfish 19
            val middlegameFen = "r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 7"
            val legal = ChessBoard.fromFen(middlegameFen).getOrThrow().legalMoves().toSet()

            val t0Rodent = SystemClock.elapsedRealtime()
            val attackMove = selector.chooseMoveWithDetails(
                fen = middlegameFen,
                uciHistory = emptyList(),
                profile = BuiltInPersonalities.ATACANTE.copy(openingBookId = null, whiteOpeningBookId = null),
                initialFen = middlegameFen,
                baseMoveTimeMs = 180L
            )
            val rodentMs = SystemClock.elapsedRealtime() - t0Rodent
            assertTrue(attackMove.move in legal)
            assertEquals("Atacante debe ejecutarse con Rodent IV", RODENT_ID, attackMove.sourceId)

            val t0Sub800 = SystemClock.elapsedRealtime()
            val noviceMove = selector.chooseMoveWithDetails(
                fen = middlegameFen,
                uciHistory = emptyList(),
                profile = BuiltInPersonalities.NORA_ALBA.copy(openingBookId = null, whiteOpeningBookId = null),
                initialFen = middlegameFen,
                baseMoveTimeMs = 150L
            )
            val sub800Ms = SystemClock.elapsedRealtime() - t0Sub800
            assertTrue(noviceMove.move in legal)
            assertEquals("Nora Alba (650) debe ejecutarse en Capa 1 Kotlin humanizado", HUMANIZED_BEGINNER_ID, noviceMove.sourceId)

            val childMove = selector.chooseMoveWithDetails(
                fen = middlegameFen,
                uciHistory = emptyList(),
                profile = BuiltInPersonalities.DANI_SOL.copy(openingBookId = null, whiteOpeningBookId = null),
                initialFen = middlegameFen,
                baseMoveTimeMs = 150L
            )
            assertTrue(childMove.move in legal)
            assertEquals("Dani Sol (300) debe ejecutarse en Capa 1 Kotlin humanizado", HUMANIZED_BEGINNER_ID, childMove.sourceId)

            val tier2Move = selector.chooseMoveWithDetails(
                fen = middlegameFen,
                uciHistory = emptyList(),
                profile = BuiltInPersonalities.TOMAS_LAGO.copy(openingBookId = null, whiteOpeningBookId = null),
                initialFen = middlegameFen,
                baseMoveTimeMs = 200L
            )
            assertTrue(tier2Move.move in legal)
            assertEquals("Tomás Lago (950) debe ejecutarse en Capa 2 Kotlin selectivo", KOTLIN_ENGINE_ID, tier2Move.sourceId)

            // Regresión Rodent IV Android: 1 jugada legal con MultiPV alto nunca debe bloquearse
            val oneMoveFen = "6k1/8/8/8/8/8/5PP1/r5K1 w - - 0 1"
            val rodentOneMove = hybrid.evaluatePosition(
                fen = oneMoveFen,
                config = EngineSearchConfig(moveTimeMs = 300L, multiPv = 8, targetElo = 1500, enginePreference = RODENT_ID)
            )
            assertEquals(1, rodentOneMove.size)
            assertEquals("g1h2", rodentOneMove.first().move.toUci())
            assertEquals(RODENT_ID, rodentOneMove.first().engineId)

            val t0Sf = SystemClock.elapsedRealtime()
            val masterMove = selector.chooseMoveWithDetails(
                fen = middlegameFen,
                uciHistory = emptyList(),
                profile = BuiltInPersonalities.MAESTRO.copy(openingBookId = null, whiteOpeningBookId = null),
                initialFen = middlegameFen,
                baseMoveTimeMs = 180L
            )
            val sfMs = SystemClock.elapsedRealtime() - t0Sf
            assertTrue(masterMove.move in legal)
            assertEquals("Maestro debe ejecutarse con Stockfish 19 NNUE", STOCKFISH_ID, masterMove.sourceId)

            // 4) Verificar evaluación objetiva/análisis con Stockfish NNUE
            val analysisLines = hybrid.evaluatePosition(
                fen = middlegameFen,
                config = EngineSearchConfig(moveTimeMs = 150L, enginePreference = STOCKFISH_ID)
            )
            assertTrue(analysisLines.isNotEmpty())
            assertEquals(STOCKFISH_ID, analysisLines.first().engineId)
            assertEquals("NNUE oficial de Stockfish 19 debe confirmarse", "nn-1a298aa575a0.nnue", hybrid.currentDiagnostics().nnueNetwork)

            // 5) Partida corta completa (12 plies) alternando personalidades Rodent IV y verificando legalidad
            val game = ChessGame.newGame().getOrThrow()
            repeat(12) { ply ->
                val prof = if (ply % 2 == 0) BuiltInPersonalities.ATACANTE else BuiltInPersonalities.DEFENSIVO
                val dec = selector.chooseMoveWithDetails(
                    fen = game.toFen(),
                    uciHistory = game.history.map { it.move.toUci() },
                    profile = prof,
                    baseMoveTimeMs = 120L
                )
                assertTrue(dec.sourceId.startsWith("book:") || dec.sourceId == RODENT_ID)
                assertNotNull(game.playMove(dec.move))
            }
            assertEquals(12, game.history.size)

            val mem = Debug.MemoryInfo()
            Debug.getMemoryInfo(mem)
            Log.i(
                "AUT09_METRICS",
                "rodentMs=$rodentMs sub800Ms=$sub800Ms sfMs=$sfMs totalPssKb=${mem.totalPss} nativePssKb=${mem.nativePss} dalvikPssKb=${mem.dalvikPss}"
            )
        } finally {
            hybrid.close()
            openingRepo.close()
        }
    }
}
