package com.chessvoice.app.otb

import com.chessvoice.core.data.OtbClassifierBackendKind
import com.chessvoice.core.data.OtbClassifierMoveProvider
import com.chessvoice.core.data.OtbModelDescriptor
import com.chessvoice.core.data.OtbModelPrediction
import com.chessvoice.core.data.OtbPgnRecorder
import com.chessvoice.core.data.OtbPieceModelRunner
import com.chessvoice.core.data.OtbScannerStatus
import com.chessvoice.core.data.OtbSquareClass
import com.chessvoice.core.data.OtbSquareCrop
import com.chessvoice.core.data.OtbTelemetrySnapshot
import com.chessvoice.core.data.OptionalModelOtbPieceClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class LiteRtOtbModelRunnerTest {

    @Test
    fun missingOrWrongShaModelFallsBackToHeuristic() {
        val missingRunner = LiteRtOtbModelRunner(
            LiteRtOtbModelRunner.defaultDescriptor("E:/no_existe/chess_13_states_dr_int8.tflite")
        )
        val clf = OptionalModelOtbPieceClassifier(batchRunner = missingRunner)
        assertFalse(missingRunner.lastIntegrityVerified)
        assertFalse(missingRunner.isLoaded)
        assertEquals(OtbClassifierBackendKind.HEURISTIC, clf.backendKind)
        clf.close()

        val drFile = File("E:/Datasets/ChessVoice-OTB-13/models/chess_13_states_dr_int8.tflite")
        if (drFile.exists()) {
            assertTrue(
                LiteRtOtbModelRunner.verifyFileSha256(
                    drFile.absolutePath,
                    LiteRtOtbModelRunner.DEFAULT_MODEL_SHA256
                )
            )
            val wrongShaRunner = LiteRtOtbModelRunner(
                OtbModelDescriptor(
                    modelName = LiteRtOtbModelRunner.DEFAULT_MODEL_NAME,
                    modelPath = drFile.absolutePath,
                    format = "tflite",
                    inputSize = 96,
                    expectedSha256 = "0000000000000000000000000000000000000000000000000000000000000000"
                )
            )
            assertFalse(wrongShaRunner.verifyModelFileIntegrity())
            assertFalse(wrongShaRunner.loadIfAvailable())
            wrongShaRunner.close()
        }
    }

    @Test
    fun classOrderAndImageNetNormalizationMatchPythonTraining() {
        assertEquals(13, LiteRtOtbModelRunner.CLASS_ORDER.size)
        assertEquals(OtbSquareClass.EMPTY, LiteRtOtbModelRunner.CLASS_ORDER[0])
        assertEquals(OtbSquareClass.WHITE_KING, LiteRtOtbModelRunner.CLASS_ORDER[6])
        assertEquals(OtbSquareClass.BLACK_KING, LiteRtOtbModelRunner.CLASS_ORDER[12])

        val buf = ByteBuffer.allocateDirect(3 * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
        LiteRtOtbModelRunner.writeNormalizedRgb(buf, byteArrayOf(0, 128.toByte(), 255.toByte()))
        buf.rewind()
        assertEquals(-0.485f / 0.229f, buf.getFloat(), 0.001f)
        assertEquals(((128f / 255f) - 0.456f) / 0.224f, buf.getFloat(), 0.001f)
        assertEquals((1f - 0.406f) / 0.225f, buf.getFloat(), 0.001f)
    }

    @Test
    fun softmaxIsNumericallyStableAndSumsToOne() {
        val probs = LiteRtOtbModelRunner.softmax(floatArrayOf(1000f, 1001f, 999f))
        val sum = probs.sum()
        assertEquals(1f, sum, 0.0001f)
        assertTrue(probs[1] > probs[0] && probs[0] > probs[2])
    }

    @Test
    fun predictMsTelemetryPropagatesFromRunnerToProviderAndCompactQaReport() {
        val fakeRunner = object : OtbPieceModelRunner {
            override val descriptor = LiteRtOtbModelRunner.defaultDescriptor("mem://fake")
            override var isLoaded: Boolean = false
            override var lastPredictDurationMs: Long = 0L
            override fun loadIfAvailable(): Boolean {
                isLoaded = true
                return true
            }
            override fun predictBatch(crops: List<OtbSquareCrop>): List<OtbModelPrediction> {
                lastPredictDurationMs = 42L
                return crops.map { OtbModelPrediction(OtbSquareClass.EMPTY, 0.96f) }
            }
        }
        val clf = OptionalModelOtbPieceClassifier(batchRunner = fakeRunner)
        val provider = OtbClassifierMoveProvider(OtbPgnRecorder(), clf)
        val crops = List(64) { i ->
            OtbSquareCrop(file = i % 8, rank = i / 8, luma = FloatArray(4), size = 2)
        }
        provider.ingestSquareCrops(crops)
        assertEquals(42L, clf.lastPredictDurationMs)
        assertEquals(42L, provider.lastPredictDurationMs)

        val qa = OtbTelemetrySnapshot(
            classifierBackend = clf.backendKind,
            lastPredictMs = provider.lastPredictDurationMs
        ).toCompactQaReport(OtbScannerStatus.OBSERVING)
        assertTrue(qa.contains("clf=MODEL"))
        assertTrue(qa.contains("predictMs=42"))

        provider.resetBaseline()
        assertEquals(0L, provider.lastPredictDurationMs)
        clf.close()
    }

    @Test
    fun fallbackRunnerKeepsPredictMsAtZero() {
        val missingRunner = LiteRtOtbModelRunner(
            LiteRtOtbModelRunner.defaultDescriptor("E:/no_existe/missing.tflite")
        )
        val clf = OptionalModelOtbPieceClassifier(batchRunner = missingRunner)
        assertEquals(0L, missingRunner.lastPredictDurationMs)
        assertEquals(0L, clf.lastPredictDurationMs)
        assertEquals(OtbClassifierBackendKind.HEURISTIC, clf.backendKind)
        clf.close()
    }
}
