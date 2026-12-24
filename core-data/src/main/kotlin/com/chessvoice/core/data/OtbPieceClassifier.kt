package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Piece
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 13 estados posibles por casilla en el tablero físico (`AUT-20-PIECE-CLASSIFIER-LAB`):
 * casilla vacía + 6 piezas blancas + 6 piezas negras.
 */
enum class OtbSquareClass(
    val fenChar: Char,
    val color: Color?,
    val pieceType: PieceType?
) {
    EMPTY('.', null, null),
    WHITE_PAWN('P', Color.WHITE, PieceType.PAWN),
    WHITE_KNIGHT('N', Color.WHITE, PieceType.KNIGHT),
    WHITE_BISHOP('B', Color.WHITE, PieceType.BISHOP),
    WHITE_ROOK('R', Color.WHITE, PieceType.ROOK),
    WHITE_QUEEN('Q', Color.WHITE, PieceType.QUEEN),
    WHITE_KING('K', Color.WHITE, PieceType.KING),
    BLACK_PAWN('p', Color.BLACK, PieceType.PAWN),
    BLACK_KNIGHT('n', Color.BLACK, PieceType.KNIGHT),
    BLACK_BISHOP('b', Color.BLACK, PieceType.BISHOP),
    BLACK_ROOK('r', Color.BLACK, PieceType.ROOK),
    BLACK_QUEEN('q', Color.BLACK, PieceType.QUEEN),
    BLACK_KING('k', Color.BLACK, PieceType.KING);

    val isEmpty: Boolean get() = this == EMPTY
    val isOccupied: Boolean get() = this != EMPTY

    companion object {
        fun fromPiece(piece: Piece?): OtbSquareClass = when (piece) {
            null -> EMPTY
            else -> when (piece.color) {
                Color.WHITE -> when (piece.type) {
                    PieceType.PAWN -> WHITE_PAWN
                    PieceType.KNIGHT -> WHITE_KNIGHT
                    PieceType.BISHOP -> WHITE_BISHOP
                    PieceType.ROOK -> WHITE_ROOK
                    PieceType.QUEEN -> WHITE_QUEEN
                    PieceType.KING -> WHITE_KING
                }
                Color.BLACK -> when (piece.type) {
                    PieceType.PAWN -> BLACK_PAWN
                    PieceType.KNIGHT -> BLACK_KNIGHT
                    PieceType.BISHOP -> BLACK_BISHOP
                    PieceType.ROOK -> BLACK_ROOK
                    PieceType.QUEEN -> BLACK_QUEEN
                    PieceType.KING -> BLACK_KING
                }
            }
        }
    }
}

/**
 * Backend activo del clasificador de 13 estados mostrado en el HUD.
 */
enum class OtbClassifierBackendKind(val displayLabel: String) {
    STUB("STUB"),
    HEURISTIC("HEURISTIC"),
    MODEL("MODEL")
}

/**
 * Recorte en memoria de una casilla individual (plano Y normalizado `size × size`
 * y opcionalmente buffer `rgb` intercalado `size × size × 3` para el runner `LiteRT`).
 * Nunca se persiste a disco.
 */
class OtbSquareCrop(
    val file: Int,
    val rank: Int,
    val luma: FloatArray,
    val size: Int,
    val rgb: ByteArray? = null
) {
    val meanLuma: Float
    val stdDev: Float
    val centerMean: Float
    val borderMean: Float
    val centerBorderDelta: Float

    init {
        val n = luma.size.coerceAtLeast(1)
        var sum = 0f
        var cSum = 0f
        var cCount = 0
        var bSum = 0f
        var bCount = 0
        val lo = (size / 4).coerceAtLeast(1)
        val hi = (size - lo - 1).coerceAtLeast(lo)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val v = luma[y * size + x]
                sum += v
                if (x in lo..hi && y in lo..hi) {
                    cSum += v
                    cCount++
                } else {
                    bSum += v
                    bCount++
                }
            }
        }
        meanLuma = sum / n
        var sq = 0f
        for (v in luma) sq += (v - meanLuma) * (v - meanLuma)
        stdDev = sqrt(sq / n)
        centerMean = cSum / cCount.coerceAtLeast(1)
        borderMean = bSum / bCount.coerceAtLeast(1)
        centerBorderDelta = abs(centerMean - borderMean)
    }
}

data class SquareClassification(
    val file: Int,
    val rank: Int,
    val predictedClass: OtbSquareClass,
    val confidence: Float,
    val occupancyProb: Float
) {
    val squareIndex: Int get() = rank * 8 + file
}

/**
 * Extractor de 64 casillas en memoria a partir del `BoardQuad` estabilizado.
 * Respeta orientación (`flipped = false` blancas abajo, `flipped = true` negras abajo).
 */
class OtbSquareCropper(val patchSize: Int = 8) {

    fun crop64Squares(
        luma: ByteArray,
        width: Int,
        height: Int,
        normQuad: BoardQuad,
        flipped: Boolean = false
    ): List<OtbSquareCrop> {
        require(width > 0 && height > 0) { "Dimensiones de imagen inválidas." }
        val out = ArrayList<OtbSquareCrop>(64)
        for (rank in 0..7) {
            for (file in 0..7) {
                val patch = FloatArray(patchSize * patchSize)
                val gridX = if (flipped) 7 - file else file
                val gridY = if (flipped) rank else 7 - rank
                for (py in 0 until patchSize) {
                    val v = (gridY + (py + 0.5f) / patchSize) / 8f
                    for (px in 0 until patchSize) {
                        val u = (gridX + (px + 0.5f) / patchSize) / 8f
                        val topX = normQuad.topLeft.x + (normQuad.topRight.x - normQuad.topLeft.x) * u
                        val topY = normQuad.topLeft.y + (normQuad.topRight.y - normQuad.topLeft.y) * u
                        val botX = normQuad.bottomLeft.x + (normQuad.bottomRight.x - normQuad.bottomLeft.x) * u
                        val botY = normQuad.bottomLeft.y + (normQuad.bottomRight.y - normQuad.bottomLeft.y) * u
                        val nx = (topX + (botX - topX) * v).coerceIn(0f, 1f)
                        val ny = (topY + (botY - topY) * v).coerceIn(0f, 1f)
                        val sx = (nx * (width - 1)).toInt().coerceIn(0, width - 1)
                        val sy = (ny * (height - 1)).toInt().coerceIn(0, height - 1)
                        val off = sy * width + sx
                        val raw = if (off in luma.indices) (luma[off].toInt() and 0xFF).toFloat() else 0f
                        patch[py * patchSize + px] = raw
                    }
                }
                out.add(OtbSquareCrop(file = file, rank = rank, luma = patch, size = patchSize))
            }
        }
        return out
    }
}

/**
 * Interfaz desacoplada del clasificador de 13 estados por casilla.
 */
interface OtbPieceClassifier {
    val backendKind: OtbClassifierBackendKind
    fun classifySquares(crops: List<OtbSquareCrop>): List<SquareClassification>
}

/**
 * Implementación mínima `STUB` para pruebas o desactivación explícita.
 */
class StubOtbPieceClassifier : OtbPieceClassifier {
    override val backendKind: OtbClassifierBackendKind = OtbClassifierBackendKind.STUB
    override fun classifySquares(crops: List<OtbSquareCrop>): List<SquareClassification> =
        crops.map {
            SquareClassification(
                file = it.file,
                rank = it.rank,
                predictedClass = OtbSquareClass.EMPTY,
                confidence = 0f,
                occupancyProb = 0f
            )
        }
}

/**
 * Backend heurístico ligero en memoria (sin `.onnx` ni `.tflite`).
 * Estima ocupación por contraste centro-vs-borde y desviación interna respecto al suelo mediano
 * de las casillas vacías; la confianza se mantiene prudente para evitar falsos auto-disparos.
 */
class HeuristicOtbPieceClassifier : OtbPieceClassifier {
    override val backendKind: OtbClassifierBackendKind = OtbClassifierBackendKind.HEURISTIC

    override fun classifySquares(crops: List<OtbSquareCrop>): List<SquareClassification> {
        if (crops.isEmpty()) return emptyList()
        val stds = crops.map { it.stdDev }.sorted()
        val quietFloor = stds[(stds.size / 4).coerceIn(0, stds.lastIndex)]
        val means = crops.map { it.meanLuma }.sorted()
        val midLuma = means[means.size / 2]

        return crops.map { c ->
            val textureExcess = (c.stdDev - quietFloor).coerceAtLeast(0f)
            val occScore = ((textureExcess / 32f) * 0.65f + (c.centerBorderDelta / 38f) * 0.35f)
                .coerceIn(0f, 1f)
            val occupied = occScore >= 0.45f
            val guessedClass = if (!occupied) {
                OtbSquareClass.EMPTY
            } else {
                // Heurística mínima blanco/negro solo como pista de color; identidad exacta exige modelo.
                if (c.centerMean >= midLuma) OtbSquareClass.WHITE_PAWN else OtbSquareClass.BLACK_PAWN
            }
            val conf = if (occupied) {
                (0.45f + occScore * 0.30f).coerceIn(0.45f, 0.78f)
            } else {
                (0.50f + (1f - occScore) * 0.25f).coerceIn(0.50f, 0.78f)
            }
            SquareClassification(
                file = c.file,
                rank = c.rank,
                predictedClass = guessedClass,
                confidence = conf,
                occupancyProb = occScore
            )
        }
    }
}

/**
 * Motivo del último rechazo o retención manual en el flujo de inferencia/auto-anotación.
 */
enum class OtbRejectionReason(val code: String) {
    NONE("-"),
    LOW_CONF("LOW_CONF"),
    ILLEGAL("ILLEGAL"),
    AMBIGUOUS("AMBIGUOUS"),
    COOLDOWN("COOLDOWN")
}

/**
 * Metadatos del modelo local de 13 estados (sin subir pesos ni fotos al repositorio).
 */
data class OtbModelDescriptor(
    val modelName: String = "chess_13_states_v2",
    val modelPath: String = "",
    val format: String = "onnx",
    val inputSize: Int = 96,
    val expectedSha256: String = ""
)

/**
 * Predicción individual de `OtbPieceModelRunner` para una casilla recortada.
 */
data class OtbModelPrediction(
    val squareClass: OtbSquareClass,
    val confidence: Float
)

/**
 * Interfaz desacoplada de inferencia por lote de 64 casillas (`AUT-20-MODEL-RUNNER-PREP`).
 */
interface OtbPieceModelRunner : AutoCloseable {
    val descriptor: OtbModelDescriptor
    val isLoaded: Boolean
    val lastPredictDurationMs: Long get() = 0L
    fun loadIfAvailable(): Boolean
    fun predictBatch(crops: List<OtbSquareCrop>): List<OtbModelPrediction>
    override fun close() {}
}

/**
 * Runner de verificación segura para modelos externos `.tflite`/`.onnx` en ruta local de laboratorio.
 * Verifica existencia, tamaño y SHA-256 opcional; sin enlace nativo `onnxruntime-android` (16 KiB)
 * aprobado en `app/build.gradle.kts`, mantiene `loadIfAvailable() = false` para activar el respaldo `HEURISTIC`.
 */
class LocalFileOtbModelRunner(
    override val descriptor: OtbModelDescriptor
) : OtbPieceModelRunner {
    @Volatile
    override var isLoaded: Boolean = false
        private set

    @Volatile
    var lastIntegrityVerified: Boolean = false
        private set

    fun verifyModelFileIntegrity(): Boolean {
        val path = descriptor.modelPath.trim()
        if (path.isEmpty()) {
            lastIntegrityVerified = false
            return false
        }
        val ok = runCatching {
            val f = java.io.File(path)
            if (!f.exists() || !f.isFile || f.length() <= 0L) return@runCatching false
            val expected = descriptor.expectedSha256.trim().lowercase()
            if (expected.isEmpty()) return@runCatching true
            val md = java.security.MessageDigest.getInstance("SHA-256")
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
        lastIntegrityVerified = ok
        return ok
    }

    override fun loadIfAvailable(): Boolean {
        val integrityOk = verifyModelFileIntegrity()
        // Bloqueo documentado (AUT-20-ANDROID-RUNTIME-CANDIDATE):
        // sherpa-onnx-static-link-onnxruntime-1.13.8.aar es solo TTS y no expone OrtSession para visión.
        // Requiere aprobar com.microsoft.onnxruntime:onnxruntime-android:1.22.0 (16 KiB) o LiteRT INT8.
        isLoaded = false && integrityOk
        return isLoaded
    }

    override fun predictBatch(crops: List<OtbSquareCrop>): List<OtbModelPrediction> = emptyList()

    override fun close() {
        isLoaded = false
    }
}

/**
 * Cargador condicional seguro: si existe un `OtbPieceModelRunner` cargado se expone `MODEL`,
 * de lo contrario cae automáticamente a `HeuristicOtbPieceClassifier` sin romper builds sin modelo.
 */
class OptionalModelOtbPieceClassifier(
    modelAvailable: Boolean,
    private val modelRunner: ((List<OtbSquareCrop>) -> List<SquareClassification>)? = null,
    private val batchRunner: OtbPieceModelRunner? = null,
    private val fallback: OtbPieceClassifier = HeuristicOtbPieceClassifier()
) : OtbPieceClassifier, AutoCloseable {

    constructor(
        batchRunner: OtbPieceModelRunner?,
        fallback: OtbPieceClassifier = HeuristicOtbPieceClassifier()
    ) : this(
        modelAvailable = tryLoadRunner(batchRunner),
        modelRunner = null,
        batchRunner = batchRunner,
        fallback = fallback
    )

    companion object {
        private fun tryLoadRunner(runner: OtbPieceModelRunner?): Boolean =
            runner != null && runCatching { runner.loadIfAvailable() }.getOrDefault(false)
    }

    private val activeLambdaModel = modelAvailable && modelRunner != null
    private val activeBatchModel = batchRunner != null && batchRunner.isLoaded

    @Volatile
    var lastPredictDurationMs: Long = 0L
        private set

    override val backendKind: OtbClassifierBackendKind
        get() = if (activeBatchModel || activeLambdaModel) OtbClassifierBackendKind.MODEL else fallback.backendKind

    override fun classifySquares(crops: List<OtbSquareCrop>): List<SquareClassification> {
        val batch = batchRunner
        if (activeBatchModel && batch != null) {
            val preds = runCatching { batch.predictBatch(crops) }.getOrNull()
            lastPredictDurationMs = batch.lastPredictDurationMs
            if (preds != null && preds.size == crops.size) {
                return crops.zip(preds) { crop, pred ->
                    val conf = pred.confidence.coerceIn(0f, 1f)
                    SquareClassification(
                        file = crop.file,
                        rank = crop.rank,
                        predictedClass = pred.squareClass,
                        confidence = conf,
                        occupancyProb = if (pred.squareClass.isOccupied) conf else (1f - conf)
                    )
                }
            }
            return fallback.classifySquares(crops)
        }
        val runner = modelRunner
        if (activeLambdaModel && runner != null) {
            val t0 = System.nanoTime()
            val out = runCatching { runner.invoke(crops) }.getOrElse { fallback.classifySquares(crops) }
            lastPredictDurationMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
            return out
        }
        lastPredictDurationMs = 0L
        return fallback.classifySquares(crops)
    }

    override fun close() {
        runCatching { batchRunner?.close() }
    }
}

/**
 * Puente entre `OtbPieceClassifier` (64 casillas) y `OtbBoardStateProvider` / `OtbAutoMoveCoordinator`.
 * Compara la matriz previa vs. actual, valida contra `:core-chess` (`legalMoves()`) y emite
 * `OtbMoveCandidateProposal` con confianza y bandera de ambigüedad.
 */
class OtbClassifierMoveProvider(
    private val pgnRecorder: OtbPgnRecorder,
    private val classifier: OtbPieceClassifier,
    private val cropper: OtbSquareCropper = OtbSquareCropper(),
    private val occupancyChangeThreshold: Float = 0.28f
) : OtbBoardStateProvider {

    val backendKind: OtbClassifierBackendKind get() = classifier.backendKind

    @Volatile
    var lastSquareConfidence: Float = 0f
        private set

    @Volatile
    var highConfidenceSquaresCount: Int = 0
        private set

    @Volatile
    var lastRejectionReason: OtbRejectionReason = OtbRejectionReason.NONE
        private set

    @Volatile
    var lastPredictDurationMs: Long = 0L
        private set

    private var baselineClassifications: List<SquareClassification>? = null
    private var latestClassifications: List<SquareClassification>? = null
    private var baselinePly: Int = -1

    fun resetBaseline() {
        baselineClassifications = null
        latestClassifications = null
        baselinePly = -1
        lastSquareConfidence = 0f
        highConfidenceSquaresCount = 0
        lastRejectionReason = OtbRejectionReason.NONE
        lastPredictDurationMs = 0L
    }

    /**
     * Actualiza la clasificación de 64 casillas en memoria a partir del plano Y erguido.
     * Solo mantiene los vectores numéricos en RAM (cero fotos en disco).
     */
    fun ingestLumaFrame(
        luma: ByteArray,
        width: Int,
        height: Int,
        normQuad: BoardQuad,
        flipped: Boolean = false
    ): List<SquareClassification> {
        val crops = cropper.crop64Squares(luma, width, height, normQuad, flipped)
        return ingestSquareCrops(crops)
    }

    /**
     * Clasifica directamente 64 recortes en memoria (p. ej. `96×96` RGB para `LiteRT`).
     * Mantiene la misma línea base y telemetría de confianza sin tocar disco.
     */
    fun ingestSquareCrops(crops: List<OtbSquareCrop>): List<SquareClassification> {
        val classified = classifier.classifySquares(crops)
        lastPredictDurationMs = (classifier as? OptionalModelOtbPieceClassifier)?.lastPredictDurationMs ?: 0L
        if (classified.size == 64) {
            lastSquareConfidence = classified.map { it.confidence }.average().toFloat()
            highConfidenceSquaresCount = classified.count { it.confidence >= AUTO_COMMIT_THRESHOLD }
            val currentPly = pgnRecorder.moveCount()
            if (baselineClassifications == null || baselinePly != currentPly) {
                baselineClassifications = classified
                baselinePly = currentPly
            }
            latestClassifications = classified
        }
        return classified
    }

    override fun proposeMoveCandidate(frame: OtbStabilizedFrame): OtbMoveCandidateProposal? {
        val before = baselineClassifications ?: return null
        val after = latestClassifications ?: return null
        if (before.size != 64 || after.size != 64) return null
        return evaluateSquareTransition(before, after, pgnRecorder.currentBoard())
    }

    /**
     * Evalúa una transición de 64 casillas frente a todas las jugadas legales de `boardBefore`
     * (movimientos simples, capturas, captura al paso y enroques). Descarta cualquier cambio ilegal.
     */
    fun evaluateSquareTransition(
        before: List<SquareClassification>,
        after: List<SquareClassification>,
        boardBefore: ChessBoard = pgnRecorder.currentBoard()
    ): OtbMoveCandidateProposal? {
        if (before.size != 64 || after.size != 64) return null

        val avgConf = after.map { it.confidence }.average().toFloat()
        lastSquareConfidence = avgConf
        highConfidenceSquaresCount = after.count { it.confidence >= AUTO_COMMIT_THRESHOLD }

        val changedIndices = HashSet<Int>()
        for (i in 0 until 64) {
            val b = before[i]
            val a = after[i]
            val occChanged = abs(a.occupancyProb - b.occupancyProb) >= occupancyChangeThreshold
            val classChanged = a.predictedClass != b.predictedClass
            if (occChanged || classChanged) {
                changedIndices.add(i)
            }
        }
        if (changedIndices.size < 2 || changedIndices.size > 6) {
            if (changedIndices.size > 6) lastRejectionReason = OtbRejectionReason.ILLEGAL
            return null
        }

        val legalMoves = boardBefore.legalMoves()
        if (legalMoves.isEmpty()) return null

        data class ScoredMove(val move: Move, val score: Float, val conf: Float)
        val scored = ArrayList<ScoredMove>()

        for (mv in legalMoves) {
            val expected = expectedChangedSquares(boardBefore, mv)
            val matched = expected.count { it in changedIndices }
            if (matched < expected.size) continue

            val extras = (changedIndices - expected).size
            if (extras > 1) continue

            var semanticMatches = 0
            var confSum = 0f
            var minKeyConf = 1f
            for (idx in expected) {
                val b = before[idx]
                val a = after[idx]
                confSum += a.confidence
                if (a.confidence < minKeyConf) minKeyConf = a.confidence
                when {
                    idx == mv.from.index -> {
                        if (a.predictedClass.isEmpty || a.occupancyProb < b.occupancyProb) semanticMatches++
                    }
                    mv.isCastleKingSide && idx == (mv.from.rank * 8 + 7) -> {
                        if (a.predictedClass.isEmpty || a.occupancyProb < b.occupancyProb) semanticMatches++
                    }
                    mv.isCastleQueenSide && idx == (mv.from.rank * 8 + 0) -> {
                        if (a.predictedClass.isEmpty || a.occupancyProb < b.occupancyProb) semanticMatches++
                    }
                    mv.isEnPassant && idx == (mv.from.rank * 8 + mv.to.file) -> {
                        if (a.predictedClass.isEmpty || a.occupancyProb < b.occupancyProb) semanticMatches++
                    }
                    else -> {
                        // Casilla de destino (simple, captura, torre en enroque o coronación)
                        val isCapture = boardBefore.pieceAt(mv.to) != null && idx == mv.to.index
                        if (isCapture) {
                            if (a.predictedClass.isOccupied && a.predictedClass != b.predictedClass) semanticMatches++
                        } else {
                            if (a.predictedClass.isOccupied || a.occupancyProb > b.occupancyProb) semanticMatches++
                        }
                    }
                }
            }

            if (semanticMatches < expected.size) continue

            val meanInvolvedConf = (confSum / expected.size.coerceAtLeast(1)).coerceIn(0f, 1f)
            val purity = 1f - extras * 0.28f
            // Si alguna casilla clave baja de 0.85, limitar la confianza final para impedir auto-anotación dudosa.
            val effectiveConf = minOf(meanInvolvedConf * purity, minKeyConf).coerceIn(0f, 0.99f)
            scored.add(ScoredMove(move = mv, score = effectiveConf, conf = effectiveConf))
        }

        if (scored.isEmpty()) {
            lastRejectionReason = OtbRejectionReason.ILLEGAL
            return null
        }
        scored.sortByDescending { it.score }
        val best = scored[0]
        val second = scored.getOrNull(1)
        val ambiguous = second != null && (best.score - second.score) < 0.08f
        val emittedConf = if (ambiguous) minOf(best.conf, 0.72f) else best.conf
        lastRejectionReason = when {
            ambiguous -> OtbRejectionReason.AMBIGUOUS
            emittedConf < AUTO_COMMIT_THRESHOLD -> OtbRejectionReason.LOW_CONF
            else -> OtbRejectionReason.NONE
        }
        return OtbMoveCandidateProposal(
            uci = best.move.toUci(),
            confidence = emittedConf,
            ambiguous = ambiguous
        )
    }

    companion object {
        const val AUTO_COMMIT_THRESHOLD: Float = 0.85f
    }

    private fun expectedChangedSquares(boardBefore: ChessBoard, move: Move): Set<Int> {
        val out = LinkedHashSet<Int>(4)
        out.add(move.from.index)
        out.add(move.to.index)
        if (move.isEnPassant) {
            out.add(Square.of(move.to.file, move.from.rank).index)
        } else if (move.isCastleKingSide) {
            val rank = move.from.rank
            out.add(Square.of(7, rank).index)
            out.add(Square.of(5, rank).index)
        } else if (move.isCastleQueenSide) {
            val rank = move.from.rank
            out.add(Square.of(0, rank).index)
            out.add(Square.of(3, rank).index)
        }
        return out
    }
}

data class OtbDatasetManifestReport(
    val valid: Boolean,
    val totalRows: Int,
    val splitCounts: Map<String, Int>,
    val classCounts: Map<String, Int>,
    val leakedSessions: Set<String>,
    val invalidClasses: Set<String>,
    val issues: List<String>
)

/**
 * Validador puro en memoria del `manifest.csv` local del dataset de 13 estados
 * (`AUT-20-MODEL-RUNNER-NEXT`). Garantiza splits `train`/`val`/`test` por `session_id`
 * sin fuga de datos entre conjuntos y nombres canónicos de las 13 clases.
 */
object OtbDatasetManifestValidator {
    val CANONICAL_CLASSES: Set<String> = linkedSetOf(
        "empty",
        "wP", "wN", "wB", "wR", "wQ", "wK",
        "bP", "bN", "bB", "bR", "bQ", "bK"
    )
    private val VALID_SPLITS: Set<String> = setOf("train", "val", "test")

    fun validateCsv(csvContent: String): OtbDatasetManifestReport {
        val lines = csvContent.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.size < 2) {
            return OtbDatasetManifestReport(
                valid = false,
                totalRows = 0,
                splitCounts = emptyMap(),
                classCounts = emptyMap(),
                leakedSessions = emptySet(),
                invalidClasses = emptySet(),
                issues = listOf("manifest.csv vacío o sin filas de datos.")
            )
        }

        val header = lines.first().split(',').map { it.trim().lowercase() }
        val splitIdx = header.indexOf("split")
        val sessionIdx = header.indexOf("session_id")
        val classIdx = header.indexOfFirst { it == "label" || it == "class" || it == "square_class" }
        val issues = mutableListOf<String>()
        if (splitIdx < 0 || sessionIdx < 0 || classIdx < 0) {
            issues.add("Cabecera requerida: split,session_id,label (o class).")
            return OtbDatasetManifestReport(
                valid = false,
                totalRows = 0,
                splitCounts = emptyMap(),
                classCounts = emptyMap(),
                leakedSessions = emptySet(),
                invalidClasses = emptySet(),
                issues = issues
            )
        }

        val splitCounts = linkedMapOf<String, Int>()
        val classCounts = linkedMapOf<String, Int>()
        val sessionsBySplit = mutableMapOf<String, MutableSet<String>>()
        val invalidClasses = linkedSetOf<String>()
        var totalRows = 0

        for (raw in lines.drop(1)) {
            val cols = raw.split(',').map { it.trim() }
            if (cols.size <= maxOf(splitIdx, sessionIdx, classIdx)) {
                issues.add("Fila malformada: $raw")
                continue
            }
            val split = cols[splitIdx].lowercase()
            val session = cols[sessionIdx]
            val label = cols[classIdx]
            totalRows++

            if (split !in VALID_SPLITS) {
                issues.add("Split inválido '$split'.")
                continue
            }
            if (session.isEmpty()) {
                issues.add("session_id vacío en fila $totalRows.")
                continue
            }
            if (label !in CANONICAL_CLASSES) {
                invalidClasses.add(label)
            }
            splitCounts[split] = (splitCounts[split] ?: 0) + 1
            classCounts[label] = (classCounts[label] ?: 0) + 1
            sessionsBySplit.getOrPut(split) { mutableSetOf() }.add(session)
        }

        val leaked = linkedSetOf<String>()
        val splitKeys = sessionsBySplit.keys.toList()
        for (i in splitKeys.indices) {
            for (j in i + 1 until splitKeys.size) {
                val a = sessionsBySplit[splitKeys[i]].orEmpty()
                val b = sessionsBySplit[splitKeys[j]].orEmpty()
                leaked.addAll(a.intersect(b))
            }
        }
        if (leaked.isNotEmpty()) {
            issues.add("Fuga de sesión entre splits: ${leaked.joinToString()}.")
        }
        if (invalidClasses.isNotEmpty()) {
            issues.add("Clases no canónicas: ${invalidClasses.joinToString()}.")
        }
        for (req in VALID_SPLITS) {
            if ((splitCounts[req] ?: 0) == 0) {
                issues.add("Falta el split '$req'.")
            }
        }
        return OtbDatasetManifestReport(
            valid = issues.isEmpty() && totalRows > 0,
            totalRows = totalRows,
            splitCounts = splitCounts,
            classCounts = classCounts,
            leakedSessions = leaked,
            invalidClasses = invalidClasses,
            issues = issues
        )
    }
}
