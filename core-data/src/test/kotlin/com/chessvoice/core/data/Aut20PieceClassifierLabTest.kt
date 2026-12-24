package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut20PieceClassifierLabTest {

    private fun unitQuad(): BoardQuad = BoardQuad(
        topLeft = Point2D(0.05f, 0.05f),
        topRight = Point2D(0.95f, 0.05f),
        bottomRight = Point2D(0.95f, 0.95f),
        bottomLeft = Point2D(0.05f, 0.95f)
    )

    private fun classificationsFromBoard(board: ChessBoard, confidence: Float = 0.94f): List<SquareClassification> {
        val out = ArrayList<SquareClassification>(64)
        for (rank in 0..7) {
            for (file in 0..7) {
                val piece = board.pieceAt(Square.of(file, rank))
                val cls = OtbSquareClass.fromPiece(piece)
                out.add(
                    SquareClassification(
                        file = file,
                        rank = rank,
                        predictedClass = cls,
                        confidence = confidence,
                        occupancyProb = if (cls.isOccupied) 0.92f else 0.08f
                    )
                )
            }
        }
        return out
    }

    @Test
    fun squareCropperExtracts64PatchesAndRespectsOrientation() {
        val w = 64
        val h = 64
        val luma = ByteArray(w * h) { i ->
            val x = i % w
            val y = i / w
            // Gradiente distinto para verificar inversión de orientación
            ((x * 2 + y) % 255).toByte()
        }
        val cropper = OtbSquareCropper(patchSize = 8)
        val normal = cropper.crop64Squares(luma, w, h, unitQuad(), flipped = false)
        val flipped = cropper.crop64Squares(luma, w, h, unitQuad(), flipped = true)

        assertEquals(64, normal.size)
        assertEquals(64, flipped.size)
        assertEquals(64, normal[0].luma.size)
        // La casilla a1 normal y a1 invertida deben muestrear esquinas opuestas
        assertTrue(kotlin.math.abs(normal[0].meanLuma - flipped[0].meanLuma) > 5f)
    }

    @Test
    fun detectsSimpleMoveCaptureAndCastlingAndRejectsIllegalChange() {
        val recorder = OtbPgnRecorder()
        val provider = OtbClassifierMoveProvider(recorder, StubOtbPieceClassifier())

        // 1. Movimiento simple: e2e4
        val bStart = recorder.currentBoard()
        val before1 = classificationsFromBoard(bStart, confidence = 0.93f)
        val bAfterE4 = ChessBoard.fromFen(bStart.toFen()).getOrThrow().apply {
            makeMove(legalMoves().first { it.toUci() == "e2e4" })
        }
        val propE4 = provider.evaluateSquareTransition(before1, classificationsFromBoard(bAfterE4, 0.93f), bStart)
        assertNotNull(propE4)
        assertEquals("e2e4", propE4!!.uci)
        assertTrue(propE4.confidence >= 0.85f)

        // 2. Captura: tras 1.e4 d5 -> exd5
        val bCapStart = ChessBoard.fromFen("rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 2").getOrThrow()
        val bCapAfter = ChessBoard.fromFen(bCapStart.toFen()).getOrThrow().apply {
            makeMove(legalMoves().first { it.toUci() == "e4d5" })
        }
        val propCap = provider.evaluateSquareTransition(
            classificationsFromBoard(bCapStart, 0.92f),
            classificationsFromBoard(bCapAfter, 0.92f),
            bCapStart
        )
        assertNotNull(propCap)
        assertEquals("e4d5", propCap!!.uci)

        // 3. Enroque corto: e1g1
        val bCastleStart = ChessBoard.fromFen("r3k2r/pppppppp/8/8/8/8/PPPPPPPP/R3K2R w KQkq - 0 1").getOrThrow()
        val bCastleAfter = ChessBoard.fromFen(bCastleStart.toFen()).getOrThrow().apply {
            makeMove(legalMoves().first { it.toUci() == "e1g1" })
        }
        val propCastle = provider.evaluateSquareTransition(
            classificationsFromBoard(bCastleStart, 0.94f),
            classificationsFromBoard(bCastleAfter, 0.94f),
            bCastleStart
        )
        assertNotNull(propCastle)
        assertEquals("e1g1", propCastle!!.uci)

        // 4. Cambio ilegal: teletransportar e2 -> e5 (no existe en legalMoves)
        val illegalAfter = before1.toMutableList()
        val e2 = Square.of(4, 1).index
        val e5 = Square.of(4, 4).index
        illegalAfter[e2] = illegalAfter[e2].copy(predictedClass = OtbSquareClass.EMPTY, occupancyProb = 0.05f)
        illegalAfter[e5] = illegalAfter[e5].copy(predictedClass = OtbSquareClass.WHITE_PAWN, occupancyProb = 0.95f)
        assertNull(provider.evaluateSquareTransition(before1, illegalAfter, bStart))
    }

    @Test
    fun lowConfidenceSquaresHoldMoveAsPendingManualAndFallbackWorks() {
        val recorder = OtbPgnRecorder()
        val broadcaster = OtbLichessBroadcaster()
        val voiceGate = OtbVoiceCooldownGate()

        // OptionalModel sin modelo cae limpiamente a HEURISTIC
        val opt = OptionalModelOtbPieceClassifier(modelAvailable = false)
        assertEquals(OtbClassifierBackendKind.HEURISTIC, opt.backendKind)
        val withModel = OptionalModelOtbPieceClassifier(
            modelAvailable = true,
            modelRunner = { crops -> crops.map { SquareClassification(it.file, it.rank, OtbSquareClass.EMPTY, 0.9f, 0.1f) } }
        )
        assertEquals(OtbClassifierBackendKind.MODEL, withModel.backendKind)

        // Baja confianza en la transición -> PENDING_MANUAL, no auto-confirma
        val bStart = recorder.currentBoard()
        val bAfterE4 = ChessBoard.fromFen(bStart.toFen()).getOrThrow().apply {
            makeMove(legalMoves().first { it.toUci() == "e2e4" })
        }
        val lowProvider = OtbClassifierMoveProvider(recorder, opt)
        val lowProposal = lowProvider.evaluateSquareTransition(
            classificationsFromBoard(bStart, confidence = 0.60f),
            classificationsFromBoard(bAfterE4, confidence = 0.60f),
            bStart
        )
        assertNotNull(lowProposal)
        assertTrue(lowProposal!!.confidence < 0.85f)

        val coordinator = OtbAutoMoveCoordinator(
            pgnRecorder = recorder,
            broadcaster = broadcaster,
            voiceCooldownGate = voiceGate,
            candidateSource = OtbBoardStateProvider { lowProposal },
            autoCommitConfidenceThreshold = 0.85f
        )
        val res = coordinator.onStabilizedFrame(
            frame = OtbStabilizedFrame(
                boardQuad = unitQuad(),
                calibrationState = OtbBoardCalibrationState.AUTO_LOCKED,
                previousSignature = recorder.currentFen(),
                currentSignature = "low_conf_e4",
                wasRecentlyOccluded = true,
                timestampMs = 5_000L
            ),
            voiceEnabled = true,
            recordPgnEnabled = true,
            broadcastEnabled = true
        )
        assertEquals(OtbAutoCommitOutcomeKind.PENDING_MANUAL, res.kind)
        assertEquals(0, recorder.moveCount())
        assertEquals(1L, coordinator.autoMovesPendingManual)
        assertEquals(1L, coordinator.autoMoveLowConfidenceSkips)

        val qa = OtbTelemetrySnapshot(
            classifierBackend = opt.backendKind,
            lastSquareConfidence = lowProvider.lastSquareConfidence
        ).toCompactQaReport(OtbScannerStatus.OBSERVING)
        assertTrue(qa.contains("clf=HEURISTIC"))
        assertTrue(qa.contains("sqConf=0.60"))
    }
}
