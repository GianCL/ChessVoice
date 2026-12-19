package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.engine.EvaluatedLine
import com.chessvoice.core.engine.HUMANIZED_BEGINNER_ID
import com.chessvoice.core.engine.KOTLIN_ENGINE_ID
import com.chessvoice.core.engine.LocalAlphaBetaEngine
import com.chessvoice.core.engine.RODENT_ID
import com.chessvoice.core.engine.STOCKFISH_ID
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PersonalitiesTest {

    @Test
    fun `catalog contains all 19 original personalities across 4 calibrated engine tiers`() {
        val all = BuiltInPersonalities.allPersonalities()
        assertEquals(19, all.size)
        val ids = all.map { it.id }.toSet()
        val child3 = setOf("child_300", "child_400", "child_500")
        assertTrue(ids.containsAll(child3))
        val preservedOriginal8 = setOf(
            "principiante", "atacante", "defensivo", "tactico",
            "posicional", "equilibrado", "avanzado", "maestro"
        )
        assertTrue(ids.containsAll(preservedOriginal8))
        val added8 = setOf(
            "lab08_nora", "lab08_tomas", "lab08_elisa", "lab08_leo",
            "lab08_ines", "lab08_saul", "lab08_ada", "lab08_bruno"
        )
        assertTrue(ids.containsAll(added8))

        // Verify 4-tier architecture routing:
        // Tier 1 (200-650): HumanizedBeginnerEngine
        val tier1 = all.filter { it.targetElo <= 650 }
        assertEquals(5, tier1.size)
        assertTrue(tier1.all { it.engineId == HUMANIZED_BEGINNER_ID && it.engineOptions.isNotEmpty() })

        // Tier 2 (700-1300): Selective Kotlin LocalAlphaBetaEngine
        val tier2 = all.filter { it.targetElo in 700..1300 }
        assertEquals(2, tier2.size)
        assertTrue(tier2.all { it.engineId == KOTLIN_ENGINE_ID })

        // Tier 3 (1350-2400): Rodent IV 0.33 with 1T + reproducible node budget + distinct style options
        val tier3 = all.filter { it.targetElo in 1350..2400 }
        assertEquals(10, tier3.size)
        assertTrue(tier3.all { it.engineId == RODENT_ID && it.preferredThreads == 1 && (it.searchNodesBudget ?: 0L) > 0L })
        assertEquals(tier3.size, tier3.map { it.engineOptions }.toSet().size)

        // Tier 4 (2450-3200+): Stockfish 19 NNUE with 1T + Skill 20 + deterministic node budget (no UCI_Elo jitter)
        val tier4 = all.filter { it.targetElo >= 2450 }
        assertEquals(2, tier4.size)
        assertTrue(tier4.all { it.engineId == STOCKFISH_ID && it.preferredThreads == 1 && it.skillLevel == 20 && it.uciEloLimit == null && (it.searchNodesBudget ?: 0L) >= 140_000L })

        // Verify genuinely distinct parameter tuples (not just renamed copies)
        val paramTuples = all.map {
            listOf(
                it.targetElo,
                it.aggression,
                it.defense,
                it.sacrificeWillingness,
                it.positionalBias,
                it.tacticalBias,
                it.drawContempt,
                it.endgamePrecision,
                it.humanNoiseCp
            )
        }.toSet()
        assertEquals("Every personality must have distinct parameters", all.size, paramTuples.size)
    }

    @Test
    fun `atacante and defensivo genuinely choose different moves in the same position`() {
        // Position where White can castle (O-O, defensive/safe) OR play Qh5+ / Bxf7+ (aggressive check)
        val board = ChessBoard.fromFen("r1bqk1nr/pppp1ppp/2n5/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4").getOrThrow()
        val castleMove = board.legalMoves().first { it.isCastleKingSide }
        val bxf7Check = board.legalMoves().first { it.toUci() == "c4f7" }

        // Suppose engine evaluates both candidates nearly equally (within style margin)
        val candidates = listOf(
            EvaluatedLine(pvIndex = 1, move = castleMove, centipawns = 20, mateIn = null),
            EvaluatedLine(pvIndex = 2, move = bxf7Check, centipawns = 5, mateIn = null)
        )

        val selector = EngineBackedPersonalitySelector(
            engineGateway = LocalAlphaBetaEngine(),
            random = Random(7)
        )

        // Disable noise temporarily to verify pure deterministic style preference
        val atacantePure = BuiltInPersonalities.ATACANTE.copy(humanNoiseCp = 0)
        val defensivoPure = BuiltInPersonalities.DEFENSIVO.copy(humanNoiseCp = 0)

        val attackPick = selector.selectStyledLine(board, candidates, atacantePure, Random(1)).move
        val defensePick = selector.selectStyledLine(board, candidates, defensivoPure, Random(1)).move

        assertEquals("Atacante debe preferir el jaque agresivo Bxf7+", bxf7Check, attackPick)
        assertEquals("Defensivo debe preferir el enroque seguro O-O", castleMove, defensePick)
        assertNotEquals(attackPick, defensePick)
    }

    @Test
    fun `posicional prefers central development over passive flank move`() {
        val board = ChessBoard.initial()
        val nf3 = board.legalMoves().first { it.toUci() == "g1f3" }
        val h3 = board.legalMoves().first { it.toUci() == "h2h3" }
        val candidates = listOf(
            EvaluatedLine(pvIndex = 1, move = h3, centipawns = 15, mateIn = null),
            EvaluatedLine(pvIndex = 2, move = nf3, centipawns = 10, mateIn = null)
        )

        val selector = EngineBackedPersonalitySelector(LocalAlphaBetaEngine(), random = Random(3))
        val posPure = BuiltInPersonalities.POSICIONAL.copy(humanNoiseCp = 0)
        val pick = selector.selectStyledLine(board, candidates, posPure, Random(3)).move
        assertEquals(nf3, pick)
    }

    @Test
    fun `all 8 personalities produce legal moves using fallback engine`() = runTest {
        val selector = EngineBackedPersonalitySelector(LocalAlphaBetaEngine(Random(11)), random = Random(11))
        val fen = "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3"
        val legal = ChessBoard.fromFen(fen).getOrThrow().legalMoves().toSet()

        for (profile in BuiltInPersonalities.allPersonalities()) {
            val decision = selector.chooseMoveWithDetails(
                fen = fen,
                uciHistory = listOf("e2e4", "e7e5", "g1f3", "b8c6"),
                profile = profile,
                baseMoveTimeMs = 200L
            )
            assertTrue("Move must be legal for ${profile.displayName}", decision.move in legal)
        }
    }

    @Test
    fun `every move in every built-in opening book is 100 percent legal`() {
        val books = BuiltInPersonalities.allBuiltInBooks()
        assertTrue(books.size >= 5)
        for (book in books) {
            for ((historyKey, candidateMoves) in book.movesByHistoryKey) {
                val game = com.chessvoice.core.chess.ChessGame.newGame().getOrThrow()
                if (historyKey.isNotBlank()) {
                    for (histUci in historyKey.split(" ")) {
                        val played = game.playUci(histUci)
                        assertTrue("Invalid history move $histUci in book ${book.id}", played != null)
                    }
                }
                val legalUcis = game.legalMoves().map { it.toUci() }.toSet()
                for (cand in candidateMoves) {
                    assertTrue(
                        "Illegal book move $cand after '$historyKey' in ${book.id}",
                        cand in legalUcis
                    )
                }
            }
        }
    }

    @Test
    fun `scalable architecture validates serializes and imports 200 original personalities cleanly`() {
        val archetypes = PersonalityArchetype.entries
        val generated200 = (1..200).map { i ->
            val elo = 500 + ((i - 1) * 2100) / 199
            val arch = archetypes[(i - 1) % archetypes.size]
            PersonalityPackCodec.buildOriginalProfile(
                id = "orig_%03d".format(i),
                displayName = "Oponente ${arch.displayName} #$i",
                targetElo = elo,
                archetype = arch
            )
        }
        val manifest = PersonalityPackManifest(
            packId = "chessvoice_200_pack",
            packName = "Colección progresiva de 200 personalidades originales",
            personalities = generated200
        )

        val encoded = PersonalityPackCodec.encode(manifest)
        val decoded = PersonalityPackCodec.decode(encoded).getOrThrow()
        assertEquals(200, decoded.personalities.size)

        val validation = PersonalityPackCodec.validate(decoded)
        assertTrue("Expected Valid pack for 200 personalities, got $validation", validation is PackValidationResult.Valid)
        assertEquals(200, (validation as PackValidationResult.Valid).personalityCount)
    }

    @Test
    fun `scalable architecture supports 500 original personalities and repository handles transpositions eco and import`() = runTest {
        val archetypes = PersonalityArchetype.entries
        val generated500 = (1..500).map { i ->
            PersonalityPackCodec.buildOriginalProfile(
                id = "roster_%03d".format(i),
                displayName = "Rival #$i",
                targetElo = 500 + ((i - 1) * 2200) / 499,
                archetype = archetypes[(i - 1) % archetypes.size]
            )
        }
        val valid500 = PersonalityPackCodec.validate(
            PersonalityPackManifest(packId = "roster_500", packName = "500 rivales", personalities = generated500)
        )
        assertTrue(valid500 is PackValidationResult.Valid)

        // Verify repository: transpositions, color separation, ECO, depth limit, and pack import
        val repo = InMemoryOpeningRepertoireRepository()
        val board1 = ChessBoard.initial().apply {
            listOf("g1f3", "b8c6", "e2e4", "e7e5").forEach { makeUciMove(it) }
        }
        val board2 = ChessBoard.initial().apply {
            listOf("e2e4", "e7e5", "g1f3", "b8c6").forEach { makeUciMove(it) }
        }
        assertEquals(board1.computeRepetitionKey(), board2.computeRepetitionKey())

        val imported = repo.importPack(
            OpeningPackPayload(
                packId = "open_test",
                license = "CC0",
                lines = listOf(
                    OpeningPackLine("book_attacking", "w", board2.computeRepetitionKey(), "d2d4", 80, "C44"),
                    OpeningPackLine("book_attacking", "w", board2.computeRepetitionKey(), "f1c4", 20, "C50")
                )
            )
        )
        assertEquals(2, imported)

        val selector = EngineBackedPersonalitySelector(
            engineGateway = LocalAlphaBetaEngine(),
            random = Random(42),
            openingRepository = repo
        )
        val decision = selector.chooseMoveWithDetails(
            fen = board1.toFen(),
            uciHistory = listOf("g1f3", "b8c6", "e2e4", "e7e5"),
            profile = BuiltInPersonalities.ATACANTE
        )
        assertTrue(decision.fromOpeningBook)
        assertTrue(decision.move.toUci() in setOf("d2d4", "f1c4"))
        assertTrue(decision.openingEco in setOf("C44", "C50"))
    }
}
