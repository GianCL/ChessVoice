package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Corpus reproducible de validación AUT-CHESSVOICE-12 (pruebas automatizadas/simuladas en JVM):
 * - Cobertura completa de las 64 casillas (a1..h8) en posiciones reales legales.
 * - Confusiones fonéticas en español latinoamericano (hache/ache/h, hache tres vs a ce tres,
 *   be/ve, ce/ese, ge/jota, efe/de/e).
 * - Capturas, captura al paso, promociones, enroques, jaques, ambigüedades.
 * - Regla anti-sustitución silenciosa y explicaciones de jugadas ilegales con número de jugada.
 * - Los 10 comandos naturales + confirmaciones sí/no.
 * - Confirmación hablada dual y protección anti-autoeco (Half-Duplex + texto).
 * - Aprendizaje local privado de pronunciación (offline).
 * - Medición reproducible de precisión, rechazos correctos, confirmaciones innecesarias,
 *   falsas activaciones y latencia p50/p95 (exporta CSV y JSON en research/aut12/).
 */
class VoiceBenchmarkCorpusTest {

    private data class CorpusEntry(
        val id: String,
        val category: String,
        val fen: String,
        val hypotheses: List<AsrHypothesis>,
        val expectedKind: String, // RESOLVED, NEEDS_CONFIRMATION, AMBIGUOUS, ILLEGAL, COMMAND, UNRECOGNIZED
        val expectedValue: String, // UCI move, command name, or ""
        val moveNumber: Int = 1
    )

    private data class CaseResult(
        val entry: CorpusEntry,
        val passed: Boolean,
        val actualKind: String,
        val actualValue: String,
        val latencyUs: Long
    )

    @Test
    fun `all 64 squares a1 through h8 parse accurately on real legal boards`() {
        val rankWords = arrayOf("uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho")
        val fileWords = arrayOf("a", "be", "ce", "de", "e", "efe", "ge", "hache")
        var verified = 0

        for (file in 0..7) {
            for (rank in 0..7) {
                val target = Square.of(file, rank)
                val board = buildBoardWithQueenLegalMoveTo(target)
                val phrase = "dama a ${fileWords[file]} ${rankWords[rank]}"
                val outcome = SpanishChessVoiceParser.parse(board, phrase, moveNumber = 7)
                assertTrue(
                    "Expected MoveAttempt for $phrase (${target.algebraic}), got $outcome",
                    outcome is VoiceUtteranceOutcome.MoveAttempt
                )
                val res = (outcome as VoiceUtteranceOutcome.MoveAttempt).resolution
                assertTrue(
                    "Expected Resolved for $phrase (${target.algebraic}), got $res",
                    res is MoveResolution.Resolved
                )
                assertEquals(target, (res as MoveResolution.Resolved).move.to)

                // Verificar que la gramática dinámica incluye la casilla legal
                val grammar = SpanishChessGrammar.buildVoskGrammarJson(board)
                assertTrue(
                    "Dynamic grammar missing '${fileWords[file]} ${rankWords[rank]}'",
                    grammar.contains("${fileWords[file]} ${rankWords[rank]}")
                )
                verified++
            }
        }
        assertEquals(64, verified)
    }

    @Test
    fun `resolves latin american phonetic confusions without silent substitution`() {
        val initial = ChessBoard.initial()

        // 1) "hache tres", "ache tres", "h 3", "a che tres" -> h2h3
        for (phrase in listOf("hache tres", "ache tres", "h 3", "peón a hache tres", "a che tres")) {
            val res = SpanishChessVoiceParser.parse(initial, phrase)
            assertTrue("Expected MoveAttempt for '$phrase', got $res", res is VoiceUtteranceOutcome.MoveAttempt)
            val resolved = (res as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved
            assertEquals("h2h3", resolved.move.toUci())
        }

        // 2) "a ce tres" vs "hache tres" -> DEBE pedir confirmación, NUNCA ejecutar silenciosamente c3 ni h3!
        val ace3 = SpanishChessVoiceParser.parse(initial, "a ce tres")
        assertTrue("Expected NeedsConfirmation for 'a ce tres', got $ace3", ace3 is VoiceUtteranceOutcome.NeedsConfirmation)
        val ace3Confirm = ace3 as VoiceUtteranceOutcome.NeedsConfirmation
        val ucis = ace3Confirm.candidates.map { it.toUci() }.toSet()
        assertTrue("Expected h2h3 in candidates: $ucis", "h2h3" in ucis)
        assertTrue("Expected c2c3 in candidates: $ucis", "c2c3" in ucis)
        assertTrue(ace3Confirm.confirmationPrompt.contains("hache", ignoreCase = true))

        // 3) "be" y "ve" ("ve tres", "be larga tres", "ve corta tres") -> b2b3
        for (phrase in listOf("be tres", "ve tres", "be larga tres", "ve corta tres")) {
            val res = SpanishChessVoiceParser.parse(initial, phrase) as VoiceUtteranceOutcome.MoveAttempt
            assertEquals("b2b3", (res.resolution as MoveResolution.Resolved).move.toUci())
        }

        // 4) "ce" vs "ese" -> "ce cuatro" directo; "ese cuatro" solicita confirmación antes de mover c4!
        val c4Direct = SpanishChessVoiceParser.parse(initial, "ce cuatro") as VoiceUtteranceOutcome.MoveAttempt
        assertEquals("c2c4", (c4Direct.resolution as MoveResolution.Resolved).move.toUci())

        val ese4 = SpanishChessVoiceParser.parse(initial, "ese cuatro")
        assertTrue("Expected NeedsConfirmation for 'ese cuatro', got $ese4", ese4 is VoiceUtteranceOutcome.NeedsConfirmation)
        assertEquals("c2c4", (ese4 as VoiceUtteranceOutcome.NeedsConfirmation).candidates.first().toUci())

        // 5) "ge" vs "jota" -> "ge tres" directo; "jota tres" solicita confirmación antes de mover g3!
        val g3Direct = SpanishChessVoiceParser.parse(initial, "ge tres") as VoiceUtteranceOutcome.MoveAttempt
        assertEquals("g2g3", (g3Direct.resolution as MoveResolution.Resolved).move.toUci())

        val jota3 = SpanishChessVoiceParser.parse(initial, "jota tres")
        assertTrue("Expected NeedsConfirmation for 'jota tres', got $jota3", jota3 is VoiceUtteranceOutcome.NeedsConfirmation)
        assertEquals("g2g3", (jota3 as VoiceUtteranceOutcome.NeedsConfirmation).candidates.first().toUci())

        // 6) "efe", "de", "e" en empate N-best -> solicita confirmación en vez de elegir al azar
        val closeTie = SpanishChessVoiceParser.parseWithAlternatives(
            board = initial,
            hypotheses = listOf(
                AsrHypothesis("efe tres", 0.72f),
                AsrHypothesis("de tres", 0.69f)
            ),
            moveNumber = 1
        )
        assertTrue("Expected NeedsConfirmation on close f3/d3 tie, got $closeTie", closeTie is VoiceUtteranceOutcome.NeedsConfirmation)
        val tieUcis = (closeTie as VoiceUtteranceOutcome.NeedsConfirmation).candidates.map { it.toUci() }.toSet()
        assertEquals(setOf("f2f3", "d2d3"), tieUcis)

        // 7) Anti-sustitución silenciosa: si la hipótesis #1 es ILEGAL ("e cinco" en jugada 1)
        // y la hipótesis #2 es legal en otra columna no confusable ("a cuatro"), rechaza como ilegal!
        val antiSub = SpanishChessVoiceParser.parseWithAlternatives(
            board = initial,
            hypotheses = listOf(
                AsrHypothesis("peón a e cinco", 0.90f),
                AsrHypothesis("a cuatro", 0.85f)
            ),
            moveNumber = 1
        )
        assertTrue("Expected illegal MoveAttempt, got $antiSub", antiSub is VoiceUtteranceOutcome.MoveAttempt)
        val illegalAttempt = antiSub as VoiceUtteranceOutcome.MoveAttempt
        assertEquals(MoveResolution.Invalid, illegalAttempt.resolution)
        assertNotNull(illegalAttempt.illegalExplanation)
        assertTrue(illegalAttempt.illegalExplanation!!.contains("Jugada 1"))
    }

    @Test
    fun `parses all 10 required natural voice commands and confirmations`() {
        val initial = ChessBoard.initial()
        val expectedCommands = listOf(
            "nueva partida" to VoiceCommand.NEW_GAME,
            "empezar otra partida" to VoiceCommand.NEW_GAME,
            "retrocede la jugada" to VoiceCommand.UNDO_MOVE,
            "deshacer jugada" to VoiceCommand.UNDO_MOVE,
            "corrige" to VoiceCommand.CORRECT_MOVE,
            "corregir la jugada" to VoiceCommand.CORRECT_MOVE,
            "repite la última jugada" to VoiceCommand.REPEAT_LAST_MOVE,
            "pausa" to VoiceCommand.PAUSE_GAME,
            "pausar partida" to VoiceCommand.PAUSE_GAME,
            "continúa" to VoiceCommand.RESUME_GAME,
            "continuar partida" to VoiceCommand.RESUME_GAME,
            "de quién es el turno" to VoiceCommand.QUERY_TURN,
            "a quién le toca" to VoiceCommand.QUERY_TURN,
            "en qué jugada estamos" to VoiceCommand.QUERY_MOVE_NUMBER,
            "qué jugada es" to VoiceCommand.QUERY_MOVE_NUMBER,
            "cuánto tiempo me queda" to VoiceCommand.QUERY_REMAINING_TIME,
            "tiempo restante" to VoiceCommand.QUERY_REMAINING_TIME,
            "abandonar partida" to VoiceCommand.RESIGN_REQUEST,
            "me rindo" to VoiceCommand.RESIGN_REQUEST,
            "sí confirmo" to VoiceCommand.CONFIRM_YES,
            "no cancelar" to VoiceCommand.CONFIRM_NO
        )
        for ((phrase, expected) in expectedCommands) {
            val outcome = SpanishChessVoiceParser.parse(initial, phrase)
            assertEquals("Mismatch for phrase '$phrase'", VoiceUtteranceOutcome.Command(expected), outcome)
        }
    }

    @Test
    fun `dual spoken confirmation and anti self echo guard work together`() {
        val board1 = ChessBoard.initial()
        val nf3 = board1.legalMoves().first { it.toUci() == "g1f3" }
        val userConfirm = ChessMoveSpeechFormatter.formatUserMoveConfirmation(board1, nf3, GameStatus.Ongoing(false))
        assertEquals("Has jugado caballo a efe tres.", userConfirm)

        val board2 = ChessBoard.fromFen("rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 1 1").getOrThrow()
        val nc6 = board2.legalMoves().first { it.toUci() == "b8c6" }
        val rivalReply = ChessMoveSpeechFormatter.formatOpponentReplyAnnouncement(board2, nc6, GameStatus.Ongoing(false))
        assertEquals("Mi respuesta es caballo a ce seis.", rivalReply)

        // Half-duplex con dos locuciones encadenadas (QUEUE_ADD) + detección de eco acústico
        var now = 10_000L
        val coord = HalfDuplexVoiceCoordinator(echoGuardMs = 450L, nowMsProvider = { now })
        coord.updateTurnState(userTurn = true)
        coord.onTtsSpeechStarted(userConfirm, queuedAdditional = false)
        coord.onTtsSpeechStarted(rivalReply, queuedAdditional = true)
        assertFalse(coord.shouldAcceptAsrHypothesis())

        // Termina la primera locución: todavía está sonando la segunda -> sigue bloqueado!
        now = 11_000L
        coord.onTtsSpeechFinished()
        assertEquals(VoicePipelineState.SPEAKING_TTS, coord.state)
        assertFalse(coord.shouldAcceptAsrHypothesis())

        // Termina la segunda locución -> ventana anti-eco de 450 ms
        now = 12_000L
        coord.onTtsSpeechFinished()
        assertEquals(VoicePipelineState.ECHO_GUARD_COOLDOWN, coord.state)
        assertFalse(coord.shouldAcceptAsrHypothesis())

        // Expira el cooldown, pero si un eco tardío repite exactamente lo que dijo la app, se descarta!
        now = 12_500L
        coord.onEchoGuardTimerElapsed()
        assertTrue(coord.shouldAcceptAsrHypothesis())
        assertTrue(coord.isAcousticSelfEcho("mi respuesta es caballo a ce seis"))
        assertFalse(coord.isAcousticSelfEcho("peón a de cuatro"))
        assertEquals(1, coord.selfEchoBlockedCount)
    }

    @Test
    fun `local pronunciation learner persists offline and resolves learned phrases safely`() {
        val tempFile = File.createTempFile("chessvoice_learner_test", ".tsv")
        tempFile.deleteOnExit()
        try {
            val learner1 = LocalPronunciationLearner(tempFile)
            learner1.recordConfirmedCorrection("a ce tres", "peón a hache tres")
            assertEquals("peon a hache tres", learner1.applyLearnedCorrection("a ce tres"))

            // Recargar desde disco para confirmar persistencia offline privada
            val learner2 = LocalPronunciationLearner(tempFile)
            val board = ChessBoard.initial()
            val outcome = SpanishChessVoiceParser.parseWithAlternatives(
                board = board,
                hypotheses = listOf(AsrHypothesis("a ce tres", 0.85f)),
                moveNumber = 1,
                learner = learner2
            )
            assertTrue("Expected resolved MoveAttempt after local learning, got $outcome", outcome is VoiceUtteranceOutcome.MoveAttempt)
            assertEquals("h2h3", ((outcome as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

            learner2.clear()
            assertEquals(0, learner2.allEntries().size)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `reproducible voice benchmark corpus generates metrics json and csv`() {
        val corpus = buildFullBenchmarkCorpus()
        val results = mutableListOf<CaseResult>()
        val grammarLatenciesUs = mutableListOf<Long>()

        // Warmup JIT
        repeat(5) {
            SpanishChessGrammar.buildVoskGrammarJson(ChessBoard.initial())
            SpanishChessVoiceParser.parse(ChessBoard.initial(), "caballo efe tres")
        }

        val seenFens = LinkedHashSet<String>()
        for (entry in corpus) {
            val board = ChessBoard.fromFen(entry.fen).getOrThrow()
            if (seenFens.add(entry.fen)) {
                val g0 = System.nanoTime()
                SpanishChessGrammar.buildVoskGrammarJson(board)
                grammarLatenciesUs.add((System.nanoTime() - g0) / 1_000L)
            }

            val t0 = System.nanoTime()
            val outcome = SpanishChessVoiceParser.parseWithAlternatives(
                board = board,
                hypotheses = entry.hypotheses,
                moveNumber = entry.moveNumber
            )
            val elapsedUs = (System.nanoTime() - t0) / 1_000L

            val (actualKind, actualValue) = classifyOutcome(outcome)
            val passed = actualKind == entry.expectedKind &&
                (entry.expectedValue.isEmpty() || actualValue == entry.expectedValue)

            results.add(CaseResult(entry, passed, actualKind, actualValue, elapsedUs))
        }

        val total = results.size
        val passedCount = results.count { it.passed }
        val validCases = results.filter { it.entry.expectedKind in setOf("RESOLVED", "COMMAND", "AMBIGUOUS") }
        val validPassed = validCases.count { it.passed }
        val illegalCases = results.filter { it.entry.expectedKind == "ILLEGAL" }
        val illegalRejected = illegalCases.count { it.passed }
        val confirmCases = results.filter { it.entry.expectedKind == "NEEDS_CONFIRMATION" }
        val confirmCorrect = confirmCases.count { it.passed }
        val unnecessaryConfirmations = validCases.count { it.actualKind == "NEEDS_CONFIRMATION" }
        val noiseCases = results.filter { it.entry.expectedKind == "UNRECOGNIZED" }
        val falseActivations = noiseCases.count { it.actualKind != "UNRECOGNIZED" }
        val silentSubstitutionsOnIllegal = illegalCases.count { it.actualKind == "RESOLVED" }

        val parseLatencies = results.map { it.latencyUs }.sorted()
        val grammarSorted = grammarLatenciesUs.sorted()
        val parseP50Ms = parseLatencies[parseLatencies.size / 2] / 1000.0
        val parseP95Ms = parseLatencies[(parseLatencies.size * 95) / 100] / 1000.0
        val grammarP50Ms = grammarSorted[grammarSorted.size / 2] / 1000.0
        val grammarP95Ms = grammarSorted[(grammarSorted.size * 95) / 100] / 1000.0

        // Exportar métricas reproducibles en research/aut12/ (ruta estable desde el root del repo)
        val repoRoot = resolveRepoRoot()
        val outDir = File(repoRoot, "research/aut12")
        outDir.mkdirs()

        val csvFile = File(outDir, "voice_corpus_results.csv")
        csvFile.writeText(
            buildString {
                appendLine("id,category,spoken_top1,expected_kind,expected_value,actual_kind,actual_value,passed,latency_us")
                for (r in results) {
                    val spoken = r.entry.hypotheses.firstOrNull()?.text.orEmpty().replace(",", ";")
                    appendLine("${r.entry.id},${r.entry.category},\"$spoken\",${r.entry.expectedKind},${r.entry.expectedValue},${r.actualKind},${r.actualValue},${r.passed},${r.latencyUs}")
                }
            }
        )

        val jsonFile = File(outDir, "voice_corpus_metrics.json")
        jsonFile.writeText(
            """
            {
              "suite": "AUT-CHESSVOICE-12 Reproducible Simulated Spanish Chess Voice Corpus",
              "test_type": "AUTOMATED_SIMULATED_TEXT_AND_NBEST_NOT_PHYSICAL_MICROPHONE",
              "total_cases": $total,
              "passed_cases": $passedCount,
              "overall_accuracy_pct": ${String.format(Locale.US, "%.2f", passedCount * 100.0 / total)},
              "valid_moves_and_commands_total": ${validCases.size},
              "valid_moves_and_commands_passed": $validPassed,
              "valid_accuracy_pct": ${String.format(Locale.US, "%.2f", validPassed * 100.0 / validCases.size)},
              "illegal_moves_total": ${illegalCases.size},
              "illegal_moves_correctly_rejected": $illegalRejected,
              "silent_substitutions_on_illegal": $silentSubstitutionsOnIllegal,
              "phonetic_confusions_total": ${confirmCases.size},
              "phonetic_confusions_asked_confirmation": $confirmCorrect,
              "unnecessary_confirmations_on_clear_orders": $unnecessaryConfirmations,
              "noise_cases_total": ${noiseCases.size},
              "false_activations_on_noise": $falseActivations,
              "parse_latency_p50_ms": ${String.format(Locale.US, "%.3f", parseP50Ms)},
              "parse_latency_p95_ms": ${String.format(Locale.US, "%.3f", parseP95Ms)},
              "grammar_build_unique_positions": ${grammarSorted.size},
              "grammar_build_p50_ms": ${String.format(Locale.US, "%.3f", grammarP50Ms)},
              "grammar_build_p95_ms": ${String.format(Locale.US, "%.3f", grammarP95Ms)}
            }
            """.trimIndent()
        )

        val failures = results.filterNot { it.passed }
        assertTrue(
            "Corpus failures (${failures.size}/$total): " +
                failures.take(8).joinToString { "${it.entry.id}(exp=${it.entry.expectedKind}:${it.entry.expectedValue}, got=${it.actualKind}:${it.actualValue})" },
            failures.isEmpty()
        )
        assertEquals(0, unnecessaryConfirmations)
        assertEquals(0, falseActivations)
        assertEquals(0, silentSubstitutionsOnIllegal)
        assertTrue("Corpus must exceed 120 reproducible cases, got $total", total >= 120)
    }

    private fun buildFullBenchmarkCorpus(): List<CorpusEntry> {
        val list = mutableListOf<CorpusEntry>()
        val rankWords = arrayOf("uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho")
        val fileWords = arrayOf("a", "be", "ce", "de", "e", "efe", "ge", "hache")

        // A) Las 64 casillas legales completas (64 casos)
        for (file in 0..7) {
            for (rank in 0..7) {
                val target = Square.of(file, rank)
                val board = buildBoardWithQueenLegalMoveTo(target)
                val queenMove = board.legalMoves().first {
                    it.to == target && board.pieceAt(it.from)?.type == PieceType.QUEEN
                }
                list.add(
                    CorpusEntry(
                        id = "sq_${target.algebraic}",
                        category = "64_squares",
                        fen = board.toFen(),
                        hypotheses = listOf(AsrHypothesis("dama a ${fileWords[file]} ${rankWords[rank]}", 0.94f)),
                        expectedKind = "RESOLVED",
                        expectedValue = queenMove.toUci(),
                        moveNumber = 12
                    )
                )
            }
        }

        val startFen = ChessBoard.initial().toFen()

        // B) Expresiones naturales y variantes fonéticas limpias (14 casos)
        val naturalMoves = listOf(
            "nat_peon_e4" to ("peón a e cuatro" to "e2e4"),
            "nat_caballo_f3" to ("caballo efe tres" to "g1f3"),
            "nat_mueve_caballo" to ("mueve el caballo a efe tres" to "g1f3"),
            "nat_hache_3" to ("hache tres" to "h2h3"),
            "nat_ache_3" to ("ache tres" to "h2h3"),
            "nat_h_3" to ("h 3" to "h2h3"),
            "nat_a_che_3" to ("a che tres" to "h2h3"),
            "nat_be_3" to ("be tres" to "b2b3"),
            "nat_ve_3" to ("ve tres" to "b2b3"),
            "nat_ve_corta_3" to ("ve corta tres" to "b2b3"),
            "nat_ce_4" to ("ce cuatro" to "c2c4"),
            "nat_ge_3" to ("ge tres" to "g2g3"),
            "nat_de_4" to ("de cuatro" to "d2d4"),
            "nat_efe_3" to ("efe tres" to "f2f3")
        )
        for ((id, pair) in naturalMoves) {
            list.add(CorpusEntry(id, "natural_variants", startFen, listOf(AsrHypothesis(pair.first, 0.92f)), "RESOLVED", pair.second))
        }

        // C) Capturas, captura al paso, promociones, enroques, jaques y ambigüedad (12 casos)
        val capFen = "rnbqk1nr/pp1ppppp/8/8/2n1P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 3"
        val epFen = "rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3"
        val castleFen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        val promoFen = "7k/4P3/8/8/8/8/8/4K3 w - - 0 1"
        val ambigRookFen = "3k4/8/8/8/8/8/4K3/R6R w - - 0 1"
        val checkFen = "6k1/5ppp/8/8/8/8/5Q2/4K2R w - - 0 1"

        list.add(CorpusEntry("tac_cap_c4", "captures_special", capFen, listOf(AsrHypothesis("alfil captura en ce cuatro", 0.93f)), "RESOLVED", "f1c4", 3))
        list.add(CorpusEntry("tac_cap_victim", "captures_special", capFen, listOf(AsrHypothesis("alfil come caballo en ce cuatro", 0.91f)), "RESOLVED", "f1c4", 3))
        list.add(CorpusEntry("tac_en_passant", "captures_special", epFen, listOf(AsrHypothesis("captura al paso", 0.91f)), "RESOLVED", "e5d6", 3))
        list.add(CorpusEntry("tac_castle_short", "captures_special", castleFen, listOf(AsrHypothesis("enroque corto", 0.95f)), "RESOLVED", "e1g1", 8))
        list.add(CorpusEntry("tac_castle_long", "captures_special", castleFen, listOf(AsrHypothesis("enroque largo", 0.95f)), "RESOLVED", "e1c1", 8))
        list.add(CorpusEntry("tac_promo_q", "captures_special", promoFen, listOf(AsrHypothesis("e ocho coronar dama", 0.93f)), "RESOLVED", "e7e8q", 40))
        list.add(CorpusEntry("tac_promo_n", "captures_special", promoFen, listOf(AsrHypothesis("peón a e ocho caballo", 0.93f)), "RESOLVED", "e7e8n", 40))
        list.add(CorpusEntry("tac_promo_r", "captures_special", promoFen, listOf(AsrHypothesis("e ocho torre", 0.93f)), "RESOLVED", "e7e8r", 40))
        list.add(CorpusEntry("tac_promo_ambig", "ambiguity", promoFen, listOf(AsrHypothesis("e siete a e ocho", 0.93f)), "AMBIGUOUS", "", 40))
        list.add(CorpusEntry("tac_ambig_rook", "ambiguity", ambigRookFen, listOf(AsrHypothesis("torre de uno", 0.92f)), "AMBIGUOUS", "", 22))
        list.add(CorpusEntry("tac_disambig_rook", "ambiguity", ambigRookFen, listOf(AsrHypothesis("torre a de uno", 0.92f)), "RESOLVED", "a1d1", 22))
        list.add(CorpusEntry("tac_checkmate", "captures_special", checkFen, listOf(AsrHypothesis("dama por efe siete jaque mate", 0.94f)), "RESOLVED", "f2f7", 35))

        // D) Confusiones fonéticas y empates N-best -> MUST ask confirmation (7 casos)
        list.add(CorpusEntry("conf_ace3", "phonetic_confusion", startFen, listOf(AsrHypothesis("a ce tres", 0.85f)), "NEEDS_CONFIRMATION", ""))
        list.add(CorpusEntry("conf_ese4", "phonetic_confusion", startFen, listOf(AsrHypothesis("ese cuatro", 0.85f)), "NEEDS_CONFIRMATION", ""))
        list.add(CorpusEntry("conf_jota3", "phonetic_confusion", startFen, listOf(AsrHypothesis("jota tres", 0.85f)), "NEEDS_CONFIRMATION", ""))
        list.add(
            CorpusEntry(
                "conf_nbest_f3_d3", "phonetic_confusion", startFen,
                listOf(AsrHypothesis("efe tres", 0.72f), AsrHypothesis("de tres", 0.69f)),
                "NEEDS_CONFIRMATION", ""
            )
        )
        list.add(
            CorpusEntry(
                "conf_nbest_e4_d4", "phonetic_confusion", startFen,
                listOf(AsrHypothesis("e cuatro", 0.70f), AsrHypothesis("de cuatro", 0.68f)),
                "NEEDS_CONFIRMATION", ""
            )
        )
        list.add(
            CorpusEntry(
                "conf_nbest_h3_c3", "phonetic_confusion", startFen,
                listOf(AsrHypothesis("hache tres", 0.71f), AsrHypothesis("ce tres", 0.69f)),
                "NEEDS_CONFIRMATION", ""
            )
        )
        val afterD4Fen = "rnbqkbnr/pppppppp/8/8/3P4/8/PPP1PPPP/RNBQKBNR w KQkq - 0 2"
        list.add(
            CorpusEntry(
                "conf_nbest_illegal_vs_confusable", "phonetic_confusion", afterD4Fen,
                listOf(AsrHypothesis("peón a efe cinco", 0.76f), AsrHypothesis("peón a de cinco", 0.73f)),
                "NEEDS_CONFIRMATION", ""
            )
        )

        // E) Jugadas ilegales que DEBEN rechazarse sin sustitución silenciosa (8 casos)
        list.add(CorpusEntry("ill_e5_move1", "illegal_moves", startFen, listOf(AsrHypothesis("peón a e cinco", 0.95f)), "ILLEGAL", "", 1))
        list.add(CorpusEntry("ill_king_e5", "illegal_moves", startFen, listOf(AsrHypothesis("rey a e cinco", 0.95f)), "ILLEGAL", "", 1))
        list.add(CorpusEntry("ill_castle_blocked", "illegal_moves", startFen, listOf(AsrHypothesis("enroque corto", 0.95f)), "ILLEGAL", "", 1))
        list.add(CorpusEntry("ill_false_capture", "illegal_moves", startFen, listOf(AsrHypothesis("peón captura en e cuatro", 0.95f)), "ILLEGAL", "", 1))
        list.add(CorpusEntry("ill_bishop_jump", "illegal_moves", startFen, listOf(AsrHypothesis("alfil a ce cuatro", 0.95f)), "ILLEGAL", "", 1))
        list.add(CorpusEntry("ill_rook_blocked", "illegal_moves", startFen, listOf(AsrHypothesis("torre a hache tres", 0.95f)), "ILLEGAL", "", 1))
        list.add(
            CorpusEntry(
                "ill_nbest_no_silent_sub", "illegal_moves", startFen,
                listOf(AsrHypothesis("alfil a hache seis", 0.91f), AsrHypothesis("e cuatro", 0.85f)),
                "ILLEGAL", "", 1
            )
        )
        list.add(CorpusEntry("ill_no_en_passant", "illegal_moves", startFen, listOf(AsrHypothesis("captura al paso", 0.92f)), "ILLEGAL", "", 1))

        // F) Los 10 comandos naturales + confirmaciones (12 casos)
        val cmdCases = listOf(
            "cmd_new" to ("nueva partida" to "NEW_GAME"),
            "cmd_undo" to ("retrocede la jugada" to "UNDO_MOVE"),
            "cmd_correct" to ("corrige" to "CORRECT_MOVE"),
            "cmd_repeat" to ("repite la última jugada" to "REPEAT_LAST_MOVE"),
            "cmd_pause" to ("pausa" to "PAUSE_GAME"),
            "cmd_resume" to ("continúa" to "RESUME_GAME"),
            "cmd_turn" to ("de quién es el turno" to "QUERY_TURN"),
            "cmd_movenum" to ("en qué jugada estamos" to "QUERY_MOVE_NUMBER"),
            "cmd_time" to ("cuánto tiempo me queda" to "QUERY_REMAINING_TIME"),
            "cmd_resign" to ("abandonar partida" to "RESIGN_REQUEST"),
            "cmd_yes" to ("sí confirmo" to "CONFIRM_YES"),
            "cmd_no" to ("no cancelar" to "CONFIRM_NO")
        )
        for ((id, pair) in cmdCases) {
            list.add(CorpusEntry(id, "commands", startFen, listOf(AsrHypothesis(pair.first, 0.95f)), "COMMAND", pair.second))
        }

        // G) Ruido ambiente, frases fuera de dominio y [unk] -> ZERO falsas activaciones (8 casos)
        val noiseCases = listOf(
            "noise_unk" to "[unk]",
            "noise_greeting" to "hola buenos días cómo estás",
            "noise_tv" to "el partido de fútbol empieza mañana",
            "noise_partial_piece" to "caballo",
            "noise_partial_file" to "hache",
            "noise_empty" to "   ",
            "noise_cough" to "eh mmm bueno",
            "noise_random_numbers" to "veinticinco cuarenta"
        )
        for ((id, text) in noiseCases) {
            list.add(CorpusEntry(id, "noise_rejection", startFen, listOf(AsrHypothesis(text, 0.40f)), "UNRECOGNIZED", ""))
        }

        return list
    }

    private fun classifyOutcome(outcome: VoiceUtteranceOutcome): Pair<String, String> = when (outcome) {
        is VoiceUtteranceOutcome.MoveAttempt -> when (val r = outcome.resolution) {
            is MoveResolution.Resolved -> "RESOLVED" to r.move.toUci()
            is MoveResolution.Ambiguous -> "AMBIGUOUS" to ""
            MoveResolution.Invalid -> "ILLEGAL" to ""
        }
        is VoiceUtteranceOutcome.NeedsConfirmation -> "NEEDS_CONFIRMATION" to ""
        is VoiceUtteranceOutcome.Command -> "COMMAND" to outcome.command.name
        VoiceUtteranceOutcome.Unrecognized -> "UNRECOGNIZED" to ""
    }

    /**
     * Construye un tablero 100 % legal (reyes no adyacentes y rey negro NO atacado en turno blanco)
     * donde una Dama blanca puede moverse legalmente a cualquier casilla objetivo `target` (a1..h8).
     */
    private fun buildBoardWithQueenLegalMoveTo(target: Square): ChessBoard {
        val qFile = if (target.file == 0) 1 else target.file - 1
        val qSq = Square.of(qFile, target.rank)

        fun attacks(from: Square, to: Square): Boolean {
            val df = kotlin.math.abs(from.file - to.file)
            val dr = kotlin.math.abs(from.rank - to.rank)
            return df == 0 || dr == 0 || df == dr
        }
        fun kingsAdjacent(a: Square, b: Square): Boolean =
            kotlin.math.abs(a.file - b.file) <= 1 && kotlin.math.abs(a.rank - b.rank) <= 1

        var bkSq: Square? = null
        var wkSq: Square? = null
        outer@ for (bf in 0..7) {
            for (br in 0..7) {
                val candB = Square.of(bf, br)
                if (candB == target || candB == qSq) continue
                if (attacks(qSq, candB)) continue
                for (wf in 0..7) {
                    for (wr in 0..7) {
                        val candW = Square.of(wf, wr)
                        if (candW == target || candW == qSq || candW == candB) continue
                        if (kingsAdjacent(candW, candB)) continue
                        bkSq = candB
                        wkSq = candW
                        break@outer
                    }
                }
            }
        }
        requireNotNull(bkSq) { "No legal king placement found for target ${target.algebraic}" }
        requireNotNull(wkSq) { "No legal king placement found for target ${target.algebraic}" }

        val grid = Array(8) { CharArray(8) { ' ' } }
        grid[qSq.rank][qSq.file] = 'Q'
        grid[wkSq.rank][wkSq.file] = 'K'
        grid[bkSq.rank][bkSq.file] = 'k'

        val fenRows = (7 downTo 0).joinToString("/") { r ->
            buildString {
                var empty = 0
                for (f in 0..7) {
                    val ch = grid[r][f]
                    if (ch == ' ') {
                        empty++
                    } else {
                        if (empty > 0) {
                            append(empty)
                            empty = 0
                        }
                        append(ch)
                    }
                }
                if (empty > 0) append(empty)
            }
        }
        return ChessBoard.fromFen("$fenRows w - - 0 1").getOrThrow()
    }

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir")).absoluteFile
        repeat(4) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile ?: return dir
        }
        return File(System.getProperty("user.dir")).absoluteFile
    }
}
