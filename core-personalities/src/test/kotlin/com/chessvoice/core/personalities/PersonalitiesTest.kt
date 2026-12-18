package com.chessvoice.core.personalities

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.engine.EvaluatedLine
import com.chessvoice.core.engine.LocalAlphaBetaEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PersonalitiesTest {

    @Test
    fun `catalog contains all 8 required personalities with differentiated parameters`() {
        val all = BuiltInPersonalities.allPersonalities()
        val names = all.map { it.displayName }.toSet()
        val expected = setOf(
            "Principiante",
            "Atacante",
            "Defensivo",
            "Táctico",
            "Posicional",
            "Equilibrado",
            "Avanzado",
            "Maestro"
        )
        assertEquals(expected, names)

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
}
