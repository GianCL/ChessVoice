package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut20ModelRunnerNextTest {

    @Test
    fun manifestValidatorAcceptsCleanSessionSplitsAndRejectsLeakage() {
        val validCsv = """
            split,session_id,label,path
            train,s1,empty,train/empty/01.png
            train,s1,wP,train/wP/01.png
            val,s2,bK,val/bK/01.png
            test,s3,wQ,test/wQ/01.png
        """.trimIndent()
        val ok = OtbDatasetManifestValidator.validateCsv(validCsv)
        assertTrue(ok.valid)
        assertEquals(4, ok.totalRows)
        assertTrue(ok.leakedSessions.isEmpty())
        assertTrue(ok.invalidClasses.isEmpty())

        val leakedCsv = """
            split,session_id,label,path
            train,s1,empty,train/empty/01.png
            val,s1,wP,val/wP/01.png
            test,s3,invalidPiece,test/bad/01.png
        """.trimIndent()
        val bad = OtbDatasetManifestValidator.validateCsv(leakedCsv)
        assertFalse(bad.valid)
        assertTrue(bad.leakedSessions.contains("s1"))
        assertTrue(bad.invalidClasses.contains("invalidPiece"))
    }

    @Test
    fun missingDatasetModelPathKeepsHeuristicFallbackAndConservativeThreshold() {
        val runner = LocalFileOtbModelRunner(
            OtbModelDescriptor(
                modelName = "chess_13_states_v2",
                modelPath = "E:/Datasets/ChessVoice-OTB-13/missing_model.onnx",
                format = "onnx",
                inputSize = 96,
                expectedSha256 = "be9d0af58861b0d618b658173b46b4a28c524ab70d21e64e8bf3fdec686d22ee"
            )
        )
        val classifier = OptionalModelOtbPieceClassifier(batchRunner = runner)
        assertEquals(false, runner.lastIntegrityVerified)
        assertEquals(OtbClassifierBackendKind.HEURISTIC, classifier.backendKind)
        assertEquals(0.85f, OtbClassifierMoveProvider.AUTO_COMMIT_THRESHOLD, 0.0001f)
        classifier.close()
    }

    @Test
    fun integrityCheckRejectsWrongShaAndValidatesV2ModelWhenPresent() {
        val badRunner = LocalFileOtbModelRunner(
            OtbModelDescriptor(
                modelName = "chess_13_states_v2",
                modelPath = "E:/Datasets/ChessVoice-OTB-13/models/chess_13_states.onnx",
                format = "onnx",
                inputSize = 96,
                expectedSha256 = "0000000000000000000000000000000000000000000000000000000000000000"
            )
        )
        assertFalse(badRunner.verifyModelFileIntegrity())
        assertFalse(badRunner.loadIfAvailable())

        val v2File = java.io.File("E:/Datasets/ChessVoice-OTB-13/models/chess_13_states.onnx")
        if (v2File.exists()) {
            val goodRunner = LocalFileOtbModelRunner(
                OtbModelDescriptor(
                    modelName = "chess_13_states_v2",
                    modelPath = v2File.absolutePath,
                    format = "onnx",
                    inputSize = 96,
                    expectedSha256 = "be9d0af58861b0d618b658173b46b4a28c524ab70d21e64e8bf3fdec686d22ee"
                )
            )
            assertTrue(goodRunner.verifyModelFileIntegrity())
            // Sin runtime nativo onnxruntime-android aún vinculado, mantiene fallback seguro a HEURISTIC
            val classifier = OptionalModelOtbPieceClassifier(batchRunner = goodRunner)
            assertEquals(OtbClassifierBackendKind.HEURISTIC, classifier.backendKind)
            classifier.close()
        }
    }
}
