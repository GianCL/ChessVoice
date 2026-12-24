package com.chessvoice.app.otb

import com.chessvoice.core.data.OtbClassifierBackendKind
import com.chessvoice.core.data.OtbModelDescriptor
import com.chessvoice.core.data.OtbSquareClass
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
}
