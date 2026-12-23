package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class Aut12mFailureReportAndGFileTest {

    private val initialBoard = ChessBoard.initial()

    @Test
    fun `failure report records Repeat Unrecognized Ambiguous persists circular 200 exports AUT12M and clears`() {
        val tempDir = createTempDirectory("aut12m_failure_log").toFile()
        try {
            val file = File(tempDir, "voice_failures_v1.tsv")
            val log = VoiceFailureReportLog(storageFile = file, maxSessions = 100, maxTotalEntries = 200, persistAsync = false)

            // Jugada exitosa NO contamina el reporte de fallos (solo fallos se registran)
            val good = SpanishChessVoiceParser.parse(initialBoard, "caballo efe tres")
            assertTrue(good is VoiceUtteranceOutcome.MoveAttempt)
            assertEquals(0, log.count.value)

            // Registrar 205 fallos para probar buffer circular estricto (máximo 200)
            repeat(202) { idx ->
                log.record(
                    VoiceFailureEntry(
                        kind = if (idx % 3 == 0) VoiceFailureKind.REPEAT else VoiceFailureKind.UNRECOGNIZED,
                        modality = "Tablero físico",
                        screenState = if (idx % 2 == 0) "Encendida" else "Apagada",
                        fen = initialBoard.toFen(),
                        rawText = "caso_$idx",
                        normalizedText = "caso_$idx",
                        nBestSummary = "\"caso_$idx\"=0.31",
                        rejectionReason = if (idx % 3 == 0) "baja confianza" else "sin coincidencia en gramática/parser",
                        vadMs = 240L + idx,
                        decMs = 5L,
                        totMs = 245L + idx
                    )
                )
            }
            log.record(
                VoiceFailureEntry(
                    kind = VoiceFailureKind.AMBIGUOUS,
                    modality = "A ciegas",
                    screenState = "Apagada",
                    fen = initialBoard.toFen(),
                    rawText = "de cuatro\tcon salto\nlinea",
                    normalizedText = "de cuatro con salto linea",
                    nBestSummary = "\"de cuatro\"=0.48 | \"e cuatro\"=0.45",
                    rejectionReason = "brecha insuficiente",
                    vadMs = 310L,
                    decMs = 7L,
                    totMs = 317L
                )
            )

            assertEquals("El buffer circular debe limitarse a 200", 200, log.count.value)
            assertTrue("El archivo local debe existir", file.exists())
            assertTrue("El archivo de 200 fallos debe ser ligero (< 80 KB), actual=${file.length()}", file.length() < 80_000L)

            // Recargar desde disco y comprobar que sobreviven los últimos 200 y el escape TSV
            val reloaded = VoiceFailureReportLog(storageFile = file, maxSessions = 100, maxTotalEntries = 200, persistAsync = false)
            assertEquals(200, reloaded.count.value)
            assertEquals("de cuatro\tcon salto\nlinea", reloaded.entries.value.first().rawText)
            assertFalse("caso_0 debió descartarse por buffer circular", reloaded.entries.value.any { it.rawText == "caso_0" })
            assertFalse("caso_2 debió descartarse por buffer circular", reloaded.entries.value.any { it.rawText == "caso_2" })

            val txt = reloaded.exportTxtReport(
                deviceSummary = "Xiaomi M2101K6G (Android 13)",
                permissionSummary = "mic=true notif=false batSinRestr=false",
                runtimeSummary = "salud=Audio real pcm=50"
            )
            assertTrue(txt.contains("=== REYES DEL AJEDREZ — REPORTE DE FALLOS DE VOZ (AUT-13D) ==="))
            assertTrue(txt.contains("total=200 | partidas="))
            assertTrue(txt.contains("Ambigua"))
            assertTrue(txt.contains("Repite"))
            assertTrue(txt.contains("No reconocida"))
            assertTrue(txt.contains("vad=310ms dec=7ms tot=317ms"))
            assertTrue(txt.contains("FEN: ${initialBoard.toFen()}"))
            assertTrue(txt.contains("SIN grabaciones de audio, SIN datos personales, SIN envíos automáticos."))
            assertTrue(txt.contains("Aviso permisos:"))

            // Limpiar borra memoria y archivo local
            reloaded.clear()
            assertEquals(0, reloaded.count.value)
            assertFalse("El archivo debe borrarse al limpiar", file.exists())
            val emptyTxt = reloaded.exportTxtReport("Test", "mic=true notif=true batSinRestr=true", "ok")
            assertTrue(emptyTxt.contains("(Sin fallos registrados aún.)"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `dispersed short pawns across all 8 files and g file suite resolve cleanly`() {
        val c5Board = ChessBoard.fromFen("4k3/8/8/8/2P5/8/8/4K3 w - - 0 1").getOrThrow()
        val pawnCases = listOf(
            Triple(initialBoard, listOf(AsrHypothesis("cuatro", 0.34f), AsrHypothesis("a cuatro", 0.34f), AsrHypothesis("ah cuatro", 0.32f)), "a2a4"),
            Triple(initialBoard, listOf(AsrHypothesis("tres", 0.35f), AsrHypothesis("be tres", 0.34f), AsrHypothesis("ve tres", 0.31f)), "b2b3"),
            Triple(c5Board, listOf(AsrHypothesis("cinco", 0.35f), AsrHypothesis("ce cinco", 0.34f), AsrHypothesis("se cinco", 0.31f)), "c4c5"),
            Triple(initialBoard, listOf(AsrHypothesis("cuatro", 0.34f), AsrHypothesis("de cuatro", 0.66f)), "d2d4"),
            Triple(initialBoard, listOf(AsrHypothesis("tres", 0.35f), AsrHypothesis("e tres", 0.34f), AsrHypothesis("eh tres", 0.31f)), "e2e3"),
            Triple(initialBoard, listOf(AsrHypothesis("cuatro", 0.39f), AsrHypothesis("e cuatro", 0.33f), AsrHypothesis("he cuatro", 0.28f)), "e2e4"),
            Triple(initialBoard, listOf(AsrHypothesis("cuatro", 0.34f), AsrHypothesis("efe cuatro", 0.66f)), "f2f4"),
            Triple(initialBoard, listOf(AsrHypothesis("cuatro", 0.34f), AsrHypothesis("ge cuatro", 0.34f), AsrHypothesis("je cuatro", 0.32f)), "g2g4"),
            Triple(initialBoard, listOf(AsrHypothesis("cuatro", 0.34f), AsrHypothesis("hache cuatro", 0.34f), AsrHypothesis("ache cuatro", 0.32f)), "h2h4")
        )
        for ((board, hyps, expected) in pawnCases) {
            val out = SpanishChessVoiceParser.parseWithAlternatives(board, hyps, 1)
            assertTrue("Falló $expected para $hyps: $out", out is VoiceUtteranceOutcome.MoveAttempt)
            assertEquals(expected, ((out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
            assertFalse(
                "DIRECT_MODE debe ejecutar $expected sin pedir Repite: $hyps",
                SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(VoiceConfirmationMode.DIRECT_MODE, out, hyps, board)
            )
        }

        // Capturas y piezas en columna g
        val gxf6Board = ChessBoard.fromFen("4k3/8/5p1p/6P1/8/8/8/4K3 w - - 0 1").getOrThrow()
        listOf("ge por efe seis", "ge equis efe seis", "je por efe seis", "gxf6", "peón ge por efe seis")
            .forEach { phrase ->
                val out = SpanishChessVoiceParser.parse(gxf6Board, phrase)
                assertEquals("g5f6", ((out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
            }
        val bishopG5Board = ChessBoard.fromFen("4k3/8/8/8/8/8/8/2B1K3 w - - 0 1").getOrThrow()
        val queenG4Board = ChessBoard.fromFen("4k3/8/8/8/8/8/8/3QK3 w - - 0 1").getOrThrow()
        val rookG1Board = ChessBoard.fromFen("4k3/8/8/8/8/8/8/4KR2 w - - 0 1").getOrThrow()
        assertEquals("c1g5", ((SpanishChessVoiceParser.parse(bishopG5Board, "alfil ge cinco") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        assertEquals("d1g4", ((SpanishChessVoiceParser.parse(queenG4Board, "dama ge cuatro") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        assertEquals("f1g1", ((SpanishChessVoiceParser.parse(rookG1Board, "torre ge uno") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
    }

    @Test
    fun `negative safety and regressions for AUT12L 12K 12J 12D remain green`() {
        // Seguridad negativa
        val deTie = listOf(AsrHypothesis("de cuatro", 0.48f), AsrHypothesis("e cuatro", 0.45f))
        val outDe = SpanishChessVoiceParser.parseWithAlternatives(initialBoard, deTie, 1)
        assertTrue(
            outDe is VoiceUtteranceOutcome.NeedsConfirmation ||
                SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(VoiceConfirmationMode.DIRECT_MODE, outDe, deTie, initialBoard)
        )
        val gfTie = listOf(AsrHypothesis("ge cuatro", 0.48f), AsrHypothesis("efe cuatro", 0.45f))
        val outGf = SpanishChessVoiceParser.parseWithAlternatives(initialBoard, gfTie, 1)
        assertTrue(
            outGf is VoiceUtteranceOutcome.NeedsConfirmation ||
                SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(VoiceConfirmationMode.DIRECT_MODE, outGf, gfTie, initialBoard)
        )
        assertTrue(SpanishChessVoiceParser.parse(initialBoard, "cuatro") is VoiceUtteranceOutcome.Unrecognized)

        // Regresión AUT-12L: dxc6, coronación y enroque cero cero
        val dxc6Board = ChessBoard.fromFen("4k3/8/2n5/3P4/8/8/8/4K3 w - - 0 1").getOrThrow()
        assertEquals("d5c6", ((SpanishChessVoiceParser.parse(dxc6Board, "de por ce seis") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        assertEquals("d5c6", ((SpanishChessVoiceParser.parse(dxc6Board, "dxc6") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val promoBoard = ChessBoard.fromFen("k7/4P3/8/8/8/8/8/4K3 w - - 0 1").getOrThrow()
        assertEquals("e7e8n", ((SpanishChessVoiceParser.parse(promoBoard, "peón corona caballo") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val castleBoard = ChessBoard.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1").getOrThrow()
        assertEquals("e1g1", ((SpanishChessVoiceParser.parse(castleBoard, "cero cero") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Regresión AUT-12K: "alfil tres" único legal + consenso e3 -> e2e3
        val b3Board = ChessBoard.fromFen("4k3/8/8/8/8/8/8/B3K3 w - - 0 1").getOrThrow()
        assertEquals("a1c3", ((SpanishChessVoiceParser.parse(b3Board, "alfil tres") as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val e3Out = SpanishChessVoiceParser.parseWithAlternatives(
            initialBoard,
            listOf(AsrHypothesis("tres", 0.35f), AsrHypothesis("e tres", 0.34f), AsrHypothesis("eh tres", 0.31f)),
            1
        )
        assertEquals("e2e3", ((e3Out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Regresión AUT-12J: "de cuatro"=1.00 y "repite jugada"
        val d4Out = SpanishChessVoiceParser.parseWithAlternatives(initialBoard, listOf(AsrHypothesis("de cuatro", 1.0f)), 1)
        assertEquals("d2d4", ((d4Out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
        val repCmd = SpanishChessVoiceParser.parse(initialBoard, "repite jugada")
        assertTrue(repCmd is VoiceUtteranceOutcome.Command && repCmd.command == VoiceCommand.REPEAT_LAST_MOVE)

        // Regresión AUT-12D: "ce tres"=0.90 directo
        val c3Out = SpanishChessVoiceParser.parseWithAlternatives(initialBoard, listOf(AsrHypothesis("ce tres", 0.90f)), 1)
        assertEquals("c2c3", ((c3Out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
    }
}
