package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut20ModelRunnerPrepTest {

    private fun unitQuad(): BoardQuad = BoardQuad(
        topLeft = Point2D(0.05f, 0.05f),
        topRight = Point2D(0.95f, 0.05f),
        bottomRight = Point2D(0.95f, 0.95f),
        bottomLeft = Point2D(0.05f, 0.95f)
    )

    private fun boardPredictions(board: ChessBoard, confOverride: (Int) -> Float = { 0.94f }): List<OtbModelPrediction> {
        val out = ArrayList<OtbModelPrediction>(64)
        for (rank in 0..7) {
            for (file in 0..7) {
                val sq = Square.of(file, rank)
                out.add(
                    OtbModelPrediction(
                        squareClass = OtbSquareClass.fromPiece(board.pieceAt(sq)),
                        confidence = confOverride(sq.index)
                    )
                )
            }
        }
        return out
    }

    private class FakeBatchModelRunner(
        private val shouldLoad: Boolean,
        private val nextPredictions: () -> List<OtbModelPrediction>
    ) : OtbPieceModelRunner {
        override val descriptor = OtbModelDescriptor(modelName = "fake_13", modelPath = "mem://fake")
        override var isLoaded: Boolean = false
            private set

        override fun loadIfAvailable(): Boolean {
            isLoaded = shouldLoad
            return isLoaded
        }

        override fun predictBatch(crops: List<OtbSquareCrop>): List<OtbModelPrediction> = nextPredictions()
    }

    @Test
    fun missingOrUnavailableModelFallsBackAutomaticallyToHeuristic() {
        val localMissing = LocalFileOtbModelRunner(
            OtbModelDescriptor(modelPath = "E:/no_existe/modelo_13_estados.tflite")
        )
        val classifier = OptionalModelOtbPieceClassifier(batchRunner = localMissing)
        assertFalse(localMissing.isLoaded)
        assertEquals(OtbClassifierBackendKind.HEURISTIC, classifier.backendKind)
        classifier.close()
    }

    @Test
    fun loadedModelRunnerHighConfidenceAutoCommitsThroughCoordinator() {
        val recorder = OtbPgnRecorder()
        val bStart = recorder.currentBoard()
        val bAfterE4 = ChessBoard.fromFen(bStart.toFen()).getOrThrow().apply {
            makeMove(legalMoves().first { it.toUci() == "e2e4" })
        }

        var currentBoard = bStart
        val runner = FakeBatchModelRunner(shouldLoad = true) { boardPredictions(currentBoard) { 0.93f } }
        val classifier = OptionalModelOtbPieceClassifier(batchRunner = runner)
        assertEquals(OtbClassifierBackendKind.MODEL, classifier.backendKind)

        val provider = OtbClassifierMoveProvider(recorder, classifier)
        val broadcaster = OtbLichessBroadcaster().apply {
            updateConfig(OtbBroadcastConfig(mode = OtbBroadcastMode.DRY_RUN, minPushIntervalMs = 0L))
        }
        val voiceGate = OtbVoiceCooldownGate()
        val coordinator = OtbAutoMoveCoordinator(recorder, broadcaster, voiceGate, provider)

        val dummyLuma = ByteArray(64 * 64) { 128.toByte() }
        // Baseline inicial
        provider.ingestLumaFrame(dummyLuma, 64, 64, unitQuad())
        assertEquals(64, provider.highConfidenceSquaresCount)

        // Tras jugada e4 en tablero físico
        currentBoard = bAfterE4
        provider.ingestLumaFrame(dummyLuma, 64, 64, unitQuad())

        val res = coordinator.onStabilizedFrame(
            frame = OtbStabilizedFrame(
                boardQuad = unitQuad(),
                calibrationState = OtbBoardCalibrationState.AUTO_LOCKED,
                previousSignature = bStart.toFen(),
                currentSignature = "after_e4",
                wasRecentlyOccluded = true,
                timestampMs = 10_000L
            ),
            voiceEnabled = true,
            recordPgnEnabled = true,
            broadcastEnabled = true
        )

        assertEquals(OtbAutoCommitOutcomeKind.COMMITTED, res.kind)
        assertEquals("e4", res.recordedSan)
        assertEquals(1, recorder.moveCount())
        assertEquals(1L, broadcaster.pushCount)
        assertEquals(OtbRejectionReason.NONE, provider.lastRejectionReason)

        val qa = OtbTelemetrySnapshot(
            classifierBackend = classifier.backendKind,
            lastSquareConfidence = provider.lastSquareConfidence,
            highConfSquaresCount = provider.highConfidenceSquaresCount,
            lastRejectReason = provider.lastRejectionReason
        ).toCompactQaReport(OtbScannerStatus.OBSERVING)
        assertTrue(qa.contains("clf=MODEL"))
        assertTrue(qa.contains("hiConfSq=64"))
        assertTrue(qa.contains("reject=-"))
        classifier.close()
    }

    @Test
    fun singleLowConfidenceKeySquareBlocksAutoCommitAndReportsLowConf() {
        val recorder = OtbPgnRecorder()
        val bStart = recorder.currentBoard()
        val bAfterE4 = ChessBoard.fromFen(bStart.toFen()).getOrThrow().apply {
            makeMove(legalMoves().first { it.toUci() == "e2e4" })
        }
        val e4Index = Square.of(4, 3).index

        var currentBoard = bStart
        val runner = FakeBatchModelRunner(shouldLoad = true) {
            boardPredictions(currentBoard) { idx ->
                // Solo la casilla clave e4 cae debajo de 0.85 -> debe frenar auto-anotación
                if (currentBoard === bAfterE4 && idx == e4Index) 0.71f else 0.95f
            }
        }
        val classifier = OptionalModelOtbPieceClassifier(batchRunner = runner)
        val provider = OtbClassifierMoveProvider(recorder, classifier)
        val coordinator = OtbAutoMoveCoordinator(recorder, OtbLichessBroadcaster(), OtbVoiceCooldownGate(), provider)
        val dummyLuma = ByteArray(64 * 64) { 128.toByte() }

        provider.ingestLumaFrame(dummyLuma, 64, 64, unitQuad())
        currentBoard = bAfterE4
        provider.ingestLumaFrame(dummyLuma, 64, 64, unitQuad())
        assertEquals(63, provider.highConfidenceSquaresCount)

        val res = coordinator.onStabilizedFrame(
            frame = OtbStabilizedFrame(
                boardQuad = unitQuad(),
                calibrationState = OtbBoardCalibrationState.AUTO_LOCKED,
                previousSignature = bStart.toFen(),
                currentSignature = "after_e4_low_key",
                wasRecentlyOccluded = true,
                timestampMs = 12_000L
            ),
            voiceEnabled = true,
            recordPgnEnabled = true,
            broadcastEnabled = true
        )

        assertEquals(OtbAutoCommitOutcomeKind.PENDING_MANUAL, res.kind)
        assertEquals(0, recorder.moveCount())
        assertEquals(OtbRejectionReason.LOW_CONF, provider.lastRejectionReason)
        assertEquals(OtbRejectionReason.LOW_CONF, coordinator.lastRejectionReason)

        val qa = OtbTelemetrySnapshot(
            classifierBackend = classifier.backendKind,
            lastSquareConfidence = provider.lastSquareConfidence,
            highConfSquaresCount = provider.highConfidenceSquaresCount,
            lastRejectReason = coordinator.lastRejectionReason
        ).toCompactQaReport(OtbScannerStatus.OBSERVING)
        assertTrue(qa.contains("hiConfSq=63"))
        assertTrue(qa.contains("reject=LOW_CONF"))
        assertTrue(qa.contains("disk=false"))
        classifier.close()
    }
}
