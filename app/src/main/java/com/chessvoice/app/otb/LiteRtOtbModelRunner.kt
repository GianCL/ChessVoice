package com.chessvoice.app.otb

import android.content.Context
import android.util.Log
import com.chessvoice.core.data.OtbModelDescriptor
import com.chessvoice.core.data.OtbModelPrediction
import com.chessvoice.core.data.OtbPieceModelRunner
import com.chessvoice.core.data.OtbSquareClass
import com.chessvoice.core.data.OtbSquareCrop
import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.exp

/**
 * Runner real sobre **Google AI Edge LiteRT (`com.google.ai.edge.litert:litert:1.4.0`, ELF 16 KiB)**
 * para el clasificador de 13 estados (`chess_13_states_dr_int8.tflite`, `[1, 96, 96, 3] -> [1, 13]`).
 *
 * - Sin pesos empaquetados en el APK ni en Git: busca en ruta explícita de laboratorio o en
 *   `filesDir/otb_models/` / `getExternalFilesDir(null)/otb_models/`.
 * - Si el archivo falta, falla SHA-256, tiene forma inesperada o `Interpreter` lanza error,
 *   devuelve `loadIfAvailable() = false` para activar el respaldo seguro `HEURISTIC`.
 * - Mantiene `persistFramesToDisk = false`: solo lee el modelo y procesa buffers en memoria.
 */
class LiteRtOtbModelRunner(
    override val descriptor: OtbModelDescriptor,
    private val numThreads: Int = 2
) : OtbPieceModelRunner {

    @Volatile
    override var isLoaded: Boolean = false
        private set

    @Volatile
    var lastIntegrityVerified: Boolean = false
        private set

    @Volatile
    var lastLoadError: String? = null
        private set

    @Volatile
    override var lastPredictDurationMs: Long = 0L
        private set

    @Volatile
    var maxPredictDurationMs: Long = 0L
        private set

    @Volatile
    var predictBatchCount: Long = 0L
        private set

    private var totalPredictMs: Long = 0L
    private var interpreter: Interpreter? = null
    private var inputBuffer: ByteBuffer? = null
    private val outputArray: Array<FloatArray> = Array(1) { FloatArray(NUM_CLASSES) }

    fun verifyModelFileIntegrity(): Boolean {
        val ok = verifyFileSha256(descriptor.modelPath, descriptor.expectedSha256)
        lastIntegrityVerified = ok
        return ok
    }

    override fun loadIfAvailable(): Boolean {
        close()
        lastLoadError = null
        val path = descriptor.modelPath.trim()
        if (path.isEmpty()) {
            lastIntegrityVerified = false
            lastLoadError = "empty_path"
            return false
        }
        if (!verifyModelFileIntegrity()) {
            lastLoadError = "integrity_failed"
            return false
        }
        return try {
            val file = File(path)
            val opts = Interpreter.Options().apply {
                setNumThreads(numThreads.coerceIn(1, 4))
            }
            val interp = Interpreter(file, opts)
            interp.allocateTensors()
            val inShape = interp.getInputTensor(0).shape()
            val outShape = interp.getOutputTensor(0).shape()
            val sz = descriptor.inputSize
            val expectedInOk = inShape.size == 4 &&
                inShape[0] == 1 &&
                inShape[1] == sz &&
                inShape[2] == sz &&
                inShape[3] == 3
            val expectedOutOk = outShape.size == 2 &&
                outShape[0] == 1 &&
                outShape[1] == NUM_CLASSES
            if (!expectedInOk || !expectedOutOk) {
                interp.close()
                lastLoadError = "shape_mismatch"
                false
            } else {
                val bufBytes = sz * sz * 3 * Float.SIZE_BYTES
                inputBuffer = ByteBuffer.allocateDirect(bufBytes).order(ByteOrder.nativeOrder())
                interpreter = interp
                isLoaded = true
                true
            }
        } catch (t: Throwable) {
            lastLoadError = t.javaClass.simpleName
            close()
            false
        }
    }

    override fun predictBatch(crops: List<OtbSquareCrop>): List<OtbModelPrediction> {
        val interp = interpreter ?: return emptyList()
        val inBuf = inputBuffer ?: return emptyList()
        if (!isLoaded || crops.isEmpty()) return emptyList()
        val expectedPixels = descriptor.inputSize * descriptor.inputSize
        val expectedRgbLen = expectedPixels * 3
        val t0Ns = System.nanoTime()

        val results = ArrayList<OtbModelPrediction>(crops.size)
        for (crop in crops) {
            inBuf.rewind()
            val rgb = crop.rgb
            if (rgb != null && rgb.size == expectedRgbLen) {
                writeNormalizedRgb(inBuf, rgb)
            } else if (crop.size == descriptor.inputSize && crop.luma.size == expectedPixels) {
                writeNormalizedLumaAsRgb(inBuf, crop.luma)
            } else {
                return emptyList()
            }
            inBuf.rewind()
            val outRow = outputArray[0]
            outRow.fill(0f)
            interp.run(inBuf, outputArray)
            val probs = softmax(outRow)
            var bestIdx = 0
            var bestProb = probs[0]
            for (i in 1 until probs.size) {
                if (probs[i] > bestProb) {
                    bestProb = probs[i]
                    bestIdx = i
                }
            }
            val sqClass = CLASS_ORDER.getOrElse(bestIdx) { OtbSquareClass.EMPTY }
            results.add(OtbModelPrediction(squareClass = sqClass, confidence = bestProb.coerceIn(0f, 1f)))
        }
        val elapsedMs = ((System.nanoTime() - t0Ns) / 1_000_000L).coerceAtLeast(0L)
        lastPredictDurationMs = elapsedMs
        predictBatchCount++
        totalPredictMs += elapsedMs
        if (elapsedMs > maxPredictDurationMs) maxPredictDurationMs = elapsedMs
        if (predictBatchCount == 1L || predictBatchCount % 10L == 0L) {
            val avgMs = totalPredictMs / predictBatchCount.coerceAtLeast(1L)
            runCatching {
                Log.d(
                    LOG_TAG,
                    "batch=$predictBatchCount squares=${crops.size} predictMs=$elapsedMs avgMs=$avgMs maxMs=$maxPredictDurationMs"
                )
            }
        }
        return results
    }

    override fun close() {
        isLoaded = false
        lastPredictDurationMs = 0L
        runCatching { interpreter?.close() }
        interpreter = null
        inputBuffer = null
    }

    companion object {
        const val LOG_TAG = "OtbLiteRT"
        const val DEFAULT_MODEL_NAME = "chess_13_states_dr_int8"
        const val DEFAULT_MODEL_FILENAME = "chess_13_states_dr_int8.tflite"
        const val DEFAULT_MODEL_SHA256 =
            "e56ffcbefd39513f5aec7470d6742e7ee2fa74fce9741692dc2b045b16c363fc"
        const val DEFAULT_INPUT_SIZE = 96
        const val NUM_CLASSES = 13
        const val MODEL_SUBDIR = "otb_models"

        val IMAGENET_MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        val IMAGENET_STD = floatArrayOf(0.229f, 0.224f, 0.225f)

        val CLASS_ORDER: Array<OtbSquareClass> = arrayOf(
            OtbSquareClass.EMPTY,
            OtbSquareClass.WHITE_PAWN,
            OtbSquareClass.WHITE_KNIGHT,
            OtbSquareClass.WHITE_BISHOP,
            OtbSquareClass.WHITE_ROOK,
            OtbSquareClass.WHITE_QUEEN,
            OtbSquareClass.WHITE_KING,
            OtbSquareClass.BLACK_PAWN,
            OtbSquareClass.BLACK_KNIGHT,
            OtbSquareClass.BLACK_BISHOP,
            OtbSquareClass.BLACK_ROOK,
            OtbSquareClass.BLACK_QUEEN,
            OtbSquareClass.BLACK_KING
        )

        fun defaultDescriptor(modelPath: String): OtbModelDescriptor = OtbModelDescriptor(
            modelName = DEFAULT_MODEL_NAME,
            modelPath = modelPath,
            format = "tflite",
            inputSize = DEFAULT_INPUT_SIZE,
            expectedSha256 = DEFAULT_MODEL_SHA256
        )

        /**
         * Busca localmente un modelo `.tflite` copiado manualmente por laboratorio, sin
         * empaquetar pesos dentro del APK ni escribir nada en disco.
         */
        fun defaultLabModelPath(context: Context): String {
            val candidates = listOfNotNull(
                File(File(context.filesDir, MODEL_SUBDIR), DEFAULT_MODEL_FILENAME),
                context.getExternalFilesDir(null)?.let {
                    File(File(it, MODEL_SUBDIR), DEFAULT_MODEL_FILENAME)
                }
            )
            return candidates.firstOrNull { it.exists() && it.isFile && it.length() > 0L }?.absolutePath
                ?: ""
        }

        internal fun verifyFileSha256(path: String, expectedSha256: String): Boolean {
            val trimmed = path.trim()
            if (trimmed.isEmpty()) return false
            return runCatching {
                val f = File(trimmed)
                if (!f.exists() || !f.isFile || f.length() <= 0L) return@runCatching false
                val expected = expectedSha256.trim().lowercase()
                if (expected.isEmpty()) return@runCatching true
                val md = MessageDigest.getInstance("SHA-256")
                f.inputStream().use { input ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        md.update(buf, 0, read)
                    }
                }
                val actual = md.digest().joinToString("") { "%02x".format(it) }
                actual == expected
            }.getOrDefault(false)
        }

        internal fun writeNormalizedRgb(dst: ByteBuffer, rgb: ByteArray) {
            var i = 0
            while (i < rgb.size) {
                val r = (rgb[i].toInt() and 0xFF) / 255f
                val g = (rgb[i + 1].toInt() and 0xFF) / 255f
                val b = (rgb[i + 2].toInt() and 0xFF) / 255f
                dst.putFloat((r - IMAGENET_MEAN[0]) / IMAGENET_STD[0])
                dst.putFloat((g - IMAGENET_MEAN[1]) / IMAGENET_STD[1])
                dst.putFloat((b - IMAGENET_MEAN[2]) / IMAGENET_STD[2])
                i += 3
            }
        }

        internal fun writeNormalizedLumaAsRgb(dst: ByteBuffer, luma: FloatArray) {
            for (v in luma) {
                val n = (v / 255f).coerceIn(0f, 1f)
                dst.putFloat((n - IMAGENET_MEAN[0]) / IMAGENET_STD[0])
                dst.putFloat((n - IMAGENET_MEAN[1]) / IMAGENET_STD[1])
                dst.putFloat((n - IMAGENET_MEAN[2]) / IMAGENET_STD[2])
            }
        }

        internal fun softmax(logits: FloatArray): FloatArray {
            if (logits.isEmpty()) return FloatArray(0)
            var maxVal = logits[0]
            for (i in 1 until logits.size) {
                if (logits[i] > maxVal) maxVal = logits[i]
            }
            val out = FloatArray(logits.size)
            var sum = 0.0
            for (i in logits.indices) {
                val e = exp((logits[i] - maxVal).toDouble())
                out[i] = e.toFloat()
                sum += e
            }
            val inv = if (sum > 0.0) (1.0 / sum).toFloat() else 0f
            for (i in out.indices) {
                out[i] *= inv
            }
            return out
        }
    }
}
