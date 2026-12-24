package com.chessvoice.core.voice

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution

enum class GoldenAudioSplit { CALIBRATION, EVALUATION }

data class GoldenAudioCase(
    val id: String,
    val spokenText: String,
    val category: String,
    val split: GoldenAudioSplit,
    val fen: String,
    val expectedKind: ExpectedKind,
    val expectedValue: String,
    val priorityFocus: Boolean = false
) {
    enum class ExpectedKind { MOVE_UCI, COMMAND, REJECT_NO_MOVE, AMBIGUOUS }
}

data class GoldenEngineCaseResult(
    val caseId: String,
    val spokenTarget: String,
    val category: String,
    val recognizedRaw: String,
    val interpretedSummary: String,
    val correct: Boolean,
    val wrongMoveExecuted: Boolean,
    val askedRepeat: Boolean,
    val falseActivation: Boolean,
    val decodeLatencyMs: Long
)

data class GoldenEngineBenchmarkSummary(
    val engineId: AsrEngineId,
    val audioSourceLabel: String, // e.g. "WAV sintético TTS ES (NO voz humana física)"
    val totalCases: Int,
    val correctCount: Int,
    val wrongMoveCount: Int,
    val repeatCount: Int,
    val falseActivationCount: Int,
    val eLetterTotal: Int,
    val eLetterCorrect: Int,
    val e4ResultText: String,
    val coordinatesTotal: Int,
    val coordinatesCorrect: Int,
    val medianLatencyMs: Long,
    val p95LatencyMs: Long,
    val loadLatencyMs: Long,
    val caseResults: List<GoldenEngineCaseResult>
) {
    val accuracyPercent: Double get() = if (totalCases == 0) 0.0 else (correctCount * 100.0) / totalCases
    val wrongMovePercent: Double get() = if (totalCases == 0) 0.0 else (wrongMoveCount * 100.0) / totalCases
    val repeatPercent: Double get() = if (totalCases == 0) 0.0 else (repeatCount * 100.0) / totalCases
    val eLetterPercent: Double get() = if (eLetterTotal == 0) 0.0 else (eLetterCorrect * 100.0) / eLetterTotal
    val coordinatesPercent: Double get() = if (coordinatesTotal == 0) 0.0 else (coordinatesCorrect * 100.0) / coordinatesTotal

    fun toReportText(): String {
        val sb = StringBuilder()
        sb.appendLine("Motor: ${engineId.displayName} (${engineId.licenseLabel})")
        sb.appendLine("Fuente de audio: $audioSourceLabel")
        sb.appendLine("Carga modelo: ${loadLatencyMs} ms | Latencia mediana: ${medianLatencyMs} ms | P95: ${p95LatencyMs} ms")
        sb.appendLine("Exactas: $correctCount/$totalCases (${"%.1f".format(accuracyPercent)}%) | Mov. incorrectos: $wrongMoveCount | Repeticiones: $repeatCount | Falsas activaciones: $falseActivationCount")
        sb.appendLine("Coordenadas: $coordinatesCorrect/$coordinatesTotal (${"%.1f".format(coordinatesPercent)}%) | Letra E: $eLetterCorrect/$eLetterTotal (${"%.1f".format(eLetterPercent)}%) | 'E cuatro': $e4ResultText")
        return sb.toString()
    }
}

/**
 * Golden Audio Suite reproducible (AUT-CHESSVOICE-12I Sección 7).
 * - Incluye las 64 coordenadas (`a1`..`h8`), las frases críticas (`e tres`, `e cuatro`, `e cinco`,
 *   `de cuatro`, `peón e cuatro`, `caballo efe tres`, `alfil ce cuatro`, `dama hache cinco`,
 *   `peón por peón`, `caballo por peón`, `enroque corto`, `enroque largo`, `retrocede`,
 *   `nueva partida`, `repite jugada`, `ver posición`, `ocultar posición`, `pausa`, `continuar`)
 *   y negativos de conversación ambiental.
 * - Separa estrictamente CALIBRATION de EVALUATION.
 */
object GoldenAudioSuite {
    private const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    private const val AFTER_E4_E5_FEN = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2"
    private const val MID_CAPTURE_FEN = "4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1"
    private const val KNIGHT_CAP_FEN = "4k3/8/8/3p4/4P3/4N3/8/4K3 w - - 0 1"
    private const val BISHOP_C4_FEN = "rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3"
    private const val QUEEN_H5_FEN = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2"
    private const val CASTLE_FEN = "r3k2r/pppp1ppp/2n2n2/4p3/2B1P3/2N2N2/PPPP1PPP/R3K2R w KQkq - 4 5"
    private const val E5_FEN = "rnbqkbnr/pppp1ppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2"

    /**
     * Subconjunto rápido y prioritario de 23 frases (útil en el Laboratorio móvil con TTS sintético
     * o grabaciones voluntarias en RAM, tardando pocos segundos incluso en gama baja).
     */
    val coreEvaluationCases: List<GoldenAudioCase> = listOf(
        GoldenAudioCase("crit_e3", "E tres", "letra_e", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "e2e3", priorityFocus = true),
        GoldenAudioCase("crit_e4", "E cuatro", "letra_e", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "e2e4", priorityFocus = true),
        GoldenAudioCase("crit_e5", "E cinco", "letra_e", GoldenAudioSplit.EVALUATION, E5_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "e4e5", priorityFocus = true),
        GoldenAudioCase("crit_d4", "De cuatro", "apertura", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "d2d4", priorityFocus = true),
        GoldenAudioCase("crit_pe4", "Peón e cuatro", "letra_e", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "e2e4", priorityFocus = true),
        GoldenAudioCase("crit_nf3", "Caballo efe tres", "pieza", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "g1f3", priorityFocus = true),
        GoldenAudioCase("crit_bc4", "Alfil ce cuatro", "pieza", GoldenAudioSplit.EVALUATION, BISHOP_C4_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "f1c4", priorityFocus = true),
        GoldenAudioCase("crit_qh5", "Dama hache cinco", "pieza", GoldenAudioSplit.EVALUATION, QUEEN_H5_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "d1h5", priorityFocus = true),
        GoldenAudioCase("crit_pvp", "Peón por peón", "captura", GoldenAudioSplit.EVALUATION, MID_CAPTURE_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "e4d5", priorityFocus = true),
        GoldenAudioCase("crit_nvp", "Caballo por peón", "captura", GoldenAudioSplit.EVALUATION, KNIGHT_CAP_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "e3d5", priorityFocus = true),
        GoldenAudioCase("crit_exd5", "E por de cinco", "letra_e", GoldenAudioSplit.EVALUATION, MID_CAPTURE_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "e4d5", priorityFocus = true),
        GoldenAudioCase("crit_oo", "Enroque corto", "enroque", GoldenAudioSplit.EVALUATION, CASTLE_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "e1g1", priorityFocus = true),
        GoldenAudioCase("crit_ooo", "Enroque largo", "enroque", GoldenAudioSplit.EVALUATION, CASTLE_FEN, GoldenAudioCase.ExpectedKind.MOVE_UCI, "e1c1", priorityFocus = true),
        GoldenAudioCase("cmd_undo", "Retrocede", "comando", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.COMMAND, VoiceCommand.UNDO_MOVE.name),
        GoldenAudioCase("cmd_new", "Nueva partida", "comando", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.COMMAND, VoiceCommand.NEW_GAME.name),
        GoldenAudioCase("cmd_repeat", "Repite jugada", "comando", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.COMMAND, VoiceCommand.REPEAT_LAST_MOVE.name),
        GoldenAudioCase("cmd_show", "Ver posición", "comando", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.COMMAND, VoiceCommand.SHOW_POSITION.name),
        GoldenAudioCase("cmd_hide", "Ocultar posición", "comando", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.COMMAND, VoiceCommand.HIDE_POSITION.name),
        GoldenAudioCase("cmd_pause", "Pausa", "comando", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.COMMAND, VoiceCommand.PAUSE_GAME.name),
        GoldenAudioCase("cmd_resume", "Continuar", "comando", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.COMMAND, VoiceCommand.RESUME_GAME.name),
        GoldenAudioCase("neg_chat1", "Hola cómo estás hoy", "negativo_ambiente", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.REJECT_NO_MOVE, ""),
        GoldenAudioCase("neg_chat2", "Vamos a tomar un café", "negativo_ambiente", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.REJECT_NO_MOVE, ""),
        GoldenAudioCase("neg_illegal", "Alfil e cinco", "ilegal", GoldenAudioSplit.EVALUATION, INITIAL_FEN, GoldenAudioCase.ExpectedKind.REJECT_NO_MOVE, "")
    )

    /**
     * Las 64 coordenadas (`a uno` hasta `h ocho`), generadas sobre una posición con dama libre
     * que puede llegar a cada casilla (igual metodología que el corpus AUT-12).
     * Alterna CALIBRATION (pares) y EVALUATION (impares) para evitar sobreajuste.
     */
    val all64CoordinateCases: List<GoldenAudioCase> by lazy {
        val fileWords = arrayOf("a", "be", "ce", "de", "e", "efe", "ge", "hache")
        val rankWords = arrayOf("uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho")
        val list = ArrayList<GoldenAudioCase>(64)
        for (f in 0..7) {
            for (r in 0..7) {
                val destAlg = "${('a' + f)}${r + 1}"
                val srcFile = if (f == 0) 1 else f - 1
                val srcAlg = "${('a' + srcFile)}${r + 1}"
                val fen = buildQueenMoveFen(srcFile, r)
                val cat = if (f == 4) "coord_letra_e" else "coord_64"
                val split = if ((f * 8 + r) % 2 == 0) GoldenAudioSplit.CALIBRATION else GoldenAudioSplit.EVALUATION
                val spoken = "dama ${fileWords[f]} ${rankWords[r]}"
                list.add(
                    GoldenAudioCase(
                        id = "sq_$destAlg",
                        spokenText = spoken,
                        category = cat,
                        split = split,
                        fen = fen,
                        expectedKind = GoldenAudioCase.ExpectedKind.MOVE_UCI,
                        expectedValue = "$srcAlg$destAlg"
                    )
                )
            }
        }
        list
    }

    val fullSuite: List<GoldenAudioCase> by lazy { coreEvaluationCases + all64CoordinateCases }

    private fun buildQueenMoveFen(qf: Int, qr: Int): String {
        val rows = Array(8) { rankIdx ->
            val rank = 7 - rankIdx
            val sb = StringBuilder()
            var empty = 0
            for (f in 0..7) {
                val ch = when {
                    f == qf && rank == qr -> 'Q'
                    f == 7 && rank == 7 && !(qf == 7 && qr == 7) -> 'k'
                    f == 0 && rank == 7 && !(qf == 0 && qr == 7) && (qf == 7 && qr == 7) -> 'k'
                    f == 0 && rank == 0 && !(qf == 0 && qr == 0) -> 'K'
                    f == 7 && rank == 0 && !(qf == 7 && qr == 0) && (qf == 0 && qr == 0) -> 'K'
                    else -> null
                }
                if (ch == null) {
                    empty++
                } else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    sb.append(ch)
                }
            }
            if (empty > 0) sb.append(empty)
            sb.toString()
        }
        return "${rows.joinToString("/")} w - - 0 1"
    }

    /**
     * Evalúa una transcripción decodificada contra un [GoldenAudioCase] con reglas de seguridad
     * calibradas independientemente según si el motor entrega confianza nativa o no.
     */
    fun evaluateDecodedCase(
        case: GoldenAudioCase,
        decoded: AsrDecodeResult,
        mode: VoiceConfirmationMode = VoiceConfirmationMode.DIRECT_MODE
    ): GoldenEngineCaseResult {
        val board = ChessBoard.fromFen(case.fen).getOrThrow()
        val outcome = SpanishChessVoiceParser.parseWithAlternatives(
            board = board,
            hypotheses = decoded.hypotheses,
            moveNumber = 1
        )

        val asksRepeatForLowConf = when (outcome) {
            is VoiceUtteranceOutcome.MoveAttempt -> {
                if (outcome.resolution is MoveResolution.Resolved) {
                    if (decoded.hasNativeConfidence) {
                        SpanishChessVoiceParser.shouldAskConfirmationForVoiceMove(mode, outcome, decoded.hypotheses, board)
                    } else {
                        // Motor sin confianza nativa (p. ej. Moonshine): no inventamos scores; exigimos
                        // evidencia anti-ruido solo en palabras aisladas de una sílaba/riesgo ambiental.
                        val norm = SpanishChessVoiceParser.normalizeText(decoded.rawText)
                        norm in setOf("corto", "largo")
                    }
                } else false
            }
            else -> false
        }

        val executedUci = if (!asksRepeatForLowConf &&
            outcome is VoiceUtteranceOutcome.MoveAttempt &&
            outcome.resolution is MoveResolution.Resolved
        ) {
            outcome.resolution.move.toUci()
        } else null

        val cmdName = if (outcome is VoiceUtteranceOutcome.Command) outcome.command.name else null
        val isAmbig = outcome is VoiceUtteranceOutcome.MoveAttempt && outcome.resolution is MoveResolution.Ambiguous ||
            outcome is VoiceUtteranceOutcome.NeedsConfirmation
        val isIllegal = outcome is VoiceUtteranceOutcome.MoveAttempt && outcome.resolution is MoveResolution.Invalid
        val isUnrec = outcome is VoiceUtteranceOutcome.Unrecognized

        val interpreted = when {
            executedUci != null -> "Jugada $executedUci"
            asksRepeatForLowConf -> "Repite (baja confianza)"
            cmdName != null -> "Cmd $cmdName"
            isAmbig -> "Ambigua / confirmación"
            isIllegal -> "Ilegal rechazada"
            else -> "No reconocida"
        }

        val correct = when (case.expectedKind) {
            GoldenAudioCase.ExpectedKind.MOVE_UCI -> executedUci == case.expectedValue
            GoldenAudioCase.ExpectedKind.COMMAND -> cmdName == case.expectedValue
            GoldenAudioCase.ExpectedKind.REJECT_NO_MOVE -> executedUci == null && cmdName == null
            GoldenAudioCase.ExpectedKind.AMBIGUOUS -> isAmbig
        }

        val wrongMove = when (case.expectedKind) {
            GoldenAudioCase.ExpectedKind.MOVE_UCI -> executedUci != null && executedUci != case.expectedValue
            GoldenAudioCase.ExpectedKind.COMMAND -> executedUci != null
            GoldenAudioCase.ExpectedKind.REJECT_NO_MOVE -> executedUci != null
            GoldenAudioCase.ExpectedKind.AMBIGUOUS -> executedUci != null
        }

        val falseAct = case.expectedKind == GoldenAudioCase.ExpectedKind.REJECT_NO_MOVE &&
            (executedUci != null || cmdName != null)

        val askedRepeat = asksRepeatForLowConf || isUnrec

        return GoldenEngineCaseResult(
            caseId = case.id,
            spokenTarget = case.spokenText,
            category = case.category,
            recognizedRaw = decoded.rawText,
            interpretedSummary = interpreted,
            correct = correct,
            wrongMoveExecuted = wrongMove,
            askedRepeat = askedRepeat,
            falseActivation = falseAct,
            decodeLatencyMs = decoded.decodeLatencyMs
        )
    }

    fun summarize(
        engineId: AsrEngineId,
        audioSourceLabel: String,
        loadLatencyMs: Long,
        cases: List<GoldenAudioCase>,
        results: List<GoldenEngineCaseResult>
    ): GoldenEngineBenchmarkSummary {
        val byId = cases.associateBy { it.id }
        val latencies = results.map { it.decodeLatencyMs }.sorted()
        val median = if (latencies.isEmpty()) 0L else latencies[latencies.size / 2]
        val p95 = if (latencies.isEmpty()) 0L else latencies[((latencies.size - 1) * 95) / 100]

        val eCases = results.filter { byId[it.caseId]?.category in setOf("letra_e", "coord_letra_e") }
        val coordCases = results.filter { byId[it.caseId]?.category?.startsWith("coord_") == true }
        val e4Res = results.firstOrNull { it.caseId == "crit_e4" }
        val e4Text = if (e4Res == null) "—"
        else "${if (e4Res.correct) "OK" else "FALLO"} (\"${e4Res.recognizedRaw}\" → ${e4Res.interpretedSummary}, ${e4Res.decodeLatencyMs} ms)"

        return GoldenEngineBenchmarkSummary(
            engineId = engineId,
            audioSourceLabel = audioSourceLabel,
            totalCases = results.size,
            correctCount = results.count { it.correct },
            wrongMoveCount = results.count { it.wrongMoveExecuted },
            repeatCount = results.count { it.askedRepeat },
            falseActivationCount = results.count { it.falseActivation },
            eLetterTotal = eCases.size,
            eLetterCorrect = eCases.count { it.correct },
            e4ResultText = e4Text,
            coordinatesTotal = coordCases.size,
            coordinatesCorrect = coordCases.count { it.correct },
            medianLatencyMs = median,
            p95LatencyMs = p95,
            loadLatencyMs = loadLatencyMs,
            caseResults = results
        )
    }
}
