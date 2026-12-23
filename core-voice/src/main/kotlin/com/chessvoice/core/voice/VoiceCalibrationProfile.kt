package com.chessvoice.core.voice

import java.io.File
import java.util.Locale

/**
 * Ítem individual de la calibración guiada rápida (6 piezas + 8 columnas, 2 repeticiones cada una).
 */
data class CalibrationTokenItem(
    val token: String,
    val displayLabel: String,
    val category: String,
    val isFile: Boolean,
    val fileIndex: Int = -1
)

/**
 * Observación cruda recogida de Vosk durante la calibración guiada (SIN audio ni PII).
 */
data class CalibrationSampleObservation(
    val expectedToken: String,
    val hypotheses: List<AsrHypothesis>,
    val avgRmsDb: Float = -45f
)

/**
 * Perfil fonético local calibrado a partir de 2 repeticiones de las 6 piezas y 8 columnas
 * (AUT-CHESSVOICE-12P).
 * - 100 % local y offline ($0, 0 grabaciones de audio, 0 PII).
 * - Se usa exclusivamente como desempate determinista guiado por legalidad en grupos confusables
 *   o N-best disperso; jamás fuerza jugadas ilegales ni baja `0.55f / gap 0.15f` entre 2 legales.
 */
data class VoiceCalibrationProfile(
    val aliasMap: Map<String, String> = emptyMap(),
    val avgRmsDb: Float = -45f,
    val completedSamples: Int = 0,
    val isCalibrated: Boolean = false
) {
    fun resolveConfusableFileAlias(heardFileToken: String): String? =
        aliasMap[heardFileToken.lowercase(Locale.ROOT)]

    fun summaryLabel(): String = if (!isCalibrated) {
        "Sin calibrar (perfil estándar)"
    } else {
        val rmsInt = avgRmsDb.toInt()
        "Calibrado ($completedSamples tomas · ${aliasMap.size} alias · RMS ${rmsInt} dB)"
    }

    fun toTsv(): String {
        val sb = StringBuilder()
        sb.appendLine("META\t$isCalibrated\t$avgRmsDb\t$completedSamples")
        aliasMap.entries.sortedBy { it.key }.forEach { (heard, expected) ->
            sb.appendLine("ALIAS\t$heard\t$expected")
        }
        return sb.toString().trimEnd()
    }

    companion object {
        const val REPS_PER_ITEM = 2

        val REQUIRED_ITEMS: List<CalibrationTokenItem> = listOf(
            // 6 piezas
            CalibrationTokenItem("peon", "PEÓN", "Pieza", isFile = false),
            CalibrationTokenItem("caballo", "CABALLO", "Pieza", isFile = false),
            CalibrationTokenItem("alfil", "ALFIL", "Pieza", isFile = false),
            CalibrationTokenItem("torre", "TORRE", "Pieza", isFile = false),
            CalibrationTokenItem("dama", "DAMA", "Pieza", isFile = false),
            CalibrationTokenItem("rey", "REY", "Pieza", isFile = false),
            // 8 columnas
            CalibrationTokenItem("a", "A  (di \"a\")", "Letra", isFile = true, fileIndex = 0),
            CalibrationTokenItem("be", "B  (di \"be\")", "Letra", isFile = true, fileIndex = 1),
            CalibrationTokenItem("ce", "C  (di \"ce\")", "Letra", isFile = true, fileIndex = 2),
            CalibrationTokenItem("de", "D  (di \"de\")", "Letra", isFile = true, fileIndex = 3),
            CalibrationTokenItem("e", "E  (di \"e\")", "Letra", isFile = true, fileIndex = 4),
            CalibrationTokenItem("efe", "F  (di \"efe\")", "Letra", isFile = true, fileIndex = 5),
            CalibrationTokenItem("ge", "G  (di \"ge\")", "Letra", isFile = true, fileIndex = 6),
            CalibrationTokenItem("hache", "H  (di \"hache\")", "Letra", isFile = true, fileIndex = 7)
        )

        val FILE_TOKEN_TO_INDEX: Map<String, Int> = mapOf(
            "a" to 0, "ah" to 0, "ha" to 0,
            "b" to 1, "be" to 1, "ve" to 1, "uve" to 1,
            "c" to 2, "ce" to 2, "se" to 2, "ze" to 2,
            "d" to 3, "de" to 3,
            "e" to 4, "eh" to 4, "he" to 4,
            "f" to 5, "efe" to 5,
            "g" to 6, "ge" to 6, "je" to 6,
            "h" to 7, "hache" to 7, "ache" to 7, "che" to 7
        )

        private val CONFUSABLE_GROUPS: List<Set<Int>> = listOf(
            setOf(7, 2),
            setOf(5, 3, 4),
            setOf(1, 3),
            setOf(2, 4),
            setOf(6, 4),
            setOf(6, 5),
            setOf(6, 2)
        )

        /**
         * Construye `VoiceCalibrationProfile` a partir de las 28 observaciones (14 ítems × 2 repeticiones).
         * Solo crea alias dentro de grupos de columnas fonéticamente confusables con evidencia consistente.
         */
        fun buildFromObservations(observations: List<CalibrationSampleObservation>): VoiceCalibrationProfile {
            if (observations.isEmpty()) return VoiceCalibrationProfile()
            val rmsValues = observations.map { it.avgRmsDb }.filter { it.isFinite() && it > -100f && it < 5f }
            val meanRms = if (rmsValues.isEmpty()) -45f else rmsValues.average().toFloat()

            // expectedFileToken -> (heardToken -> Pair(totalMass, repCount))
            val evidence = LinkedHashMap<String, MutableMap<String, Pair<Float, Int>>>()
            for (obs in observations) {
                val expectedNorm = SpanishChessVoiceParser.normalizeText(obs.expectedToken)
                val expectedFile = FILE_TOKEN_TO_INDEX[expectedNorm] ?: continue
                val seenInThisObs = HashSet<String>()
                for (hyp in obs.hypotheses.take(5)) {
                    val words = SpanishChessVoiceParser.normalizeText(hyp.text)
                        .split(Regex("\\s+"))
                        .filter { it.isNotBlank() }
                    val candidateTok = words.firstOrNull() ?: continue
                    val heardFile = FILE_TOKEN_TO_INDEX[candidateTok] ?: continue
                    if (heardFile == expectedFile) continue
                    val isConfusable = CONFUSABLE_GROUPS.any { expectedFile in it && heardFile in it }
                    if (!isConfusable) continue
                    val map = evidence.getOrPut(expectedNorm) { LinkedHashMap() }
                    val (prevMass, prevCount) = map[candidateTok] ?: (0f to 0)
                    val addRep = if (seenInThisObs.add(candidateTok)) 1 else 0
                    map[candidateTok] = (prevMass + hyp.confidence) to (prevCount + addRep)
                }
            }

            // Elegir el alias más fuerte por cada token confusable escuchado (solo si tuvo >= 2 repeticiones o masa >= 0.70)
            val bestExpectedForHeard = LinkedHashMap<String, Pair<String, Float>>()
            for ((expectedTok, heardMap) in evidence) {
                for ((heardTok, stats) in heardMap) {
                    val (mass, reps) = stats
                    if (reps >= 2 || mass >= 0.70f) {
                        val existing = bestExpectedForHeard[heardTok]
                        if (existing == null || mass > existing.second) {
                            bestExpectedForHeard[heardTok] = expectedTok to mass
                        }
                    }
                }
            }

            return VoiceCalibrationProfile(
                aliasMap = bestExpectedForHeard.mapValues { it.value.first },
                avgRmsDb = meanRms,
                completedSamples = observations.size,
                isCalibrated = true
            )
        }

        fun fromTsv(raw: String): VoiceCalibrationProfile {
            if (raw.isBlank()) return VoiceCalibrationProfile()
            var calibrated = false
            var avgRms = -45f
            var samples = 0
            val aliases = LinkedHashMap<String, String>()
            for (line in raw.lineSequence()) {
                val parts = line.split('\t')
                when (parts.firstOrNull()) {
                    "META" -> if (parts.size >= 4) {
                        calibrated = parts[1].toBooleanStrictOrNull() ?: false
                        avgRms = parts[2].toFloatOrNull() ?: -45f
                        samples = parts[3].toIntOrNull() ?: 0
                    }
                    "ALIAS" -> if (parts.size >= 3 && parts[1].isNotBlank() && parts[2].isNotBlank()) {
                        aliases[parts[1]] = parts[2]
                    }
                }
            }
            return VoiceCalibrationProfile(
                aliasMap = aliases,
                avgRmsDb = avgRms,
                completedSamples = samples,
                isCalibrated = calibrated
            )
        }

        /**
         * Genera los 28 ítems guiados (6 piezas + 8 columnas, 2 repeticiones por ítem).
         */
        fun buildGuidedCalibrationItems(): List<VoiceCalibrationItem> = buildList {
            for (item in REQUIRED_ITEMS) {
                repeat(REPS_PER_ITEM) { repIdx ->
                    val repNum = repIdx + 1
                    add(
                        VoiceCalibrationItem(
                            id = "cal12p_${item.token}_$repNum",
                            promptPhrase = item.displayLabel,
                            canonicalTarget = item.displayLabel,
                            focusArea = "${item.category} ($repNum/$REPS_PER_ITEM)",
                            expectedUciOrCommand = item.token.uppercase(Locale.ROOT),
                            testFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
                        )
                    )
                }
            }
        }
    }
}

/**
 * Almacén persistente local del perfil calibrado (`filesDir`, 0 audio, 0 PII, $0).
 */
class FileVoiceCalibrationProfileStore(
    private val file: File
) {
    @Synchronized
    fun load(): VoiceCalibrationProfile {
        if (!file.exists() || !file.isFile) return VoiceCalibrationProfile()
        return runCatching {
            VoiceCalibrationProfile.fromTsv(file.readText(Charsets.UTF_8))
        }.getOrDefault(VoiceCalibrationProfile())
    }

    @Synchronized
    fun save(profile: VoiceCalibrationProfile) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(profile.toTsv(), Charsets.UTF_8)
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    @Synchronized
    fun reset(): VoiceCalibrationProfile {
        runCatching {
            if (file.exists()) file.delete()
        }
        return VoiceCalibrationProfile()
    }
}
