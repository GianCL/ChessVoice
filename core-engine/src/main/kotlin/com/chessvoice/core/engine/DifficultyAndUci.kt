package com.chessvoice.core.engine

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Move
import kotlin.math.exp
import kotlin.random.Random

enum class DifficultyLevel(
    val id: String,
    val label: String,
    val approximateElo: Int,
    val description: String,
    val uciLimitStrengthElo: Int?,
    val skillLevel: Int,
    val searchDepth: Int?,
    val moveTimeMs: Long,
    val multiPv: Int,
    val softmaxTemperatureCp: Double
) {
    PRINCIPIANTE_600(
        id = "level_600",
        label = "Nivel 1 · Principiante",
        approximateElo = 600,
        description = "Respuestas accesibles con imprecisiones frecuentes (fuerza orientativa).",
        uciLimitStrengthElo = null,
        skillLevel = 0,
        searchDepth = 2,
        moveTimeMs = 150L,
        multiPv = 8,
        softmaxTemperatureCp = 240.0
    ),
    INICIADO_900(
        id = "level_900",
        label = "Nivel 2 · Iniciado",
        approximateElo = 900,
        description = "Desarrollo básico y errores tácticos ocasionales (fuerza orientativa).",
        uciLimitStrengthElo = null,
        skillLevel = 1,
        searchDepth = 3,
        moveTimeMs = 200L,
        multiPv = 6,
        softmaxTemperatureCp = 135.0
    ),
    AFICIONADO_1150(
        id = "level_1150",
        label = "Nivel 3 · Aficionado",
        approximateElo = 1150,
        description = "Capta tácticas directas con ligeras imprecisiones (fuerza orientativa).",
        uciLimitStrengthElo = null,
        skillLevel = 3,
        searchDepth = 4,
        moveTimeMs = 250L,
        multiPv = 5,
        softmaxTemperatureCp = 70.0
    ),
    CLUB_1350(
        id = "level_1350",
        label = "Nivel 4 · Jugador de club",
        approximateElo = 1350,
        description = "Juego sólido de club con límite UCI interno (sin calibración empírica).",
        uciLimitStrengthElo = 1350,
        skillLevel = 6,
        searchDepth = null,
        moveTimeMs = 300L,
        multiPv = 1,
        softmaxTemperatureCp = 0.0
    ),
    INTERMEDIO_1600(
        id = "level_1600",
        label = "Nivel 5 · Intermedio",
        approximateElo = 1600,
        description = "Juego intermedio consistente con límite UCI interno (sin calibración empírica).",
        uciLimitStrengthElo = 1600,
        skillLevel = 10,
        searchDepth = null,
        moveTimeMs = 400L,
        multiPv = 1,
        softmaxTemperatureCp = 0.0
    ),
    AVANZADO_1900(
        id = "level_1900",
        label = "Nivel 6 · Avanzado",
        approximateElo = 1900,
        description = "Juego avanzado exigente con límite UCI interno (sin calibración empírica).",
        uciLimitStrengthElo = 1900,
        skillLevel = 14,
        searchDepth = null,
        moveTimeMs = 550L,
        multiPv = 1,
        softmaxTemperatureCp = 0.0
    ),
    EXPERTO_2200(
        id = "level_2200",
        label = "Nivel 7 · Experto",
        approximateElo = 2200,
        description = "Alta exigencia táctica y posicional con límite UCI interno (sin calibración empírica).",
        uciLimitStrengthElo = 2200,
        skillLevel = 17,
        searchDepth = null,
        moveTimeMs = 750L,
        multiPv = 1,
        softmaxTemperatureCp = 0.0
    ),
    MAESTRO_MAX(
        id = "level_max",
        label = "Nivel 8 · Fuerza máxima",
        approximateElo = 3190,
        description = "Máxima precisión táctica y posicional disponible en el dispositivo.",
        uciLimitStrengthElo = null,
        skillLevel = 20,
        searchDepth = null,
        moveTimeMs = 950L,
        multiPv = 1,
        softmaxTemperatureCp = 0.0
    );

    fun toSearchConfig(threads: Int = 2, hashMb: Int = 32): EngineSearchConfig =
        EngineSearchConfig(
            depthLimit = searchDepth,
            moveTimeMs = moveTimeMs,
            multiPv = multiPv,
            threads = threads,
            hashMb = hashMb,
            skillLevel = skillLevel,
            targetElo = uciLimitStrengthElo
        )

    companion object {
        fun fromId(id: String?): DifficultyLevel =
            entries.firstOrNull { it.id == id } ?: AFICIONADO_1150
    }
}

object UciProtocolCodec {

    fun buildConfigureCommands(level: DifficultyLevel, threads: Int = 2, hashMb: Int = 32): List<String> {
        val commands = ArrayList<String>()
        commands.add("setoption name Threads value ${threads.coerceIn(1, 4)}")
        commands.add("setoption name Hash value ${hashMb.coerceIn(16, 256)}")
        commands.add("setoption name MultiPV value ${level.multiPv.coerceAtLeast(1)}")
        if (level.uciLimitStrengthElo != null) {
            commands.add("setoption name UCI_LimitStrength value true")
            commands.add("setoption name UCI_Elo value ${level.uciLimitStrengthElo.coerceIn(1320, 3190)}")
        } else {
            commands.add("setoption name UCI_LimitStrength value false")
            commands.add("setoption name Skill Level value ${level.skillLevel.coerceIn(0, 20)}")
        }
        return commands
    }

    fun buildGoCommand(level: DifficultyLevel, overrideMoveTimeMs: Long? = null): String {
        val depth = level.searchDepth
        return if (depth != null) {
            "go depth $depth"
        } else {
            val ms = (overrideMoveTimeMs ?: level.moveTimeMs).coerceAtLeast(50L)
            "go movetime $ms"
        }
    }

    fun buildGoCommand(config: EngineSearchConfig): String {
        val parts = ArrayList<String>()
        parts.add("go")
        config.depthLimit?.let { parts.add("depth ${it.coerceIn(1, 30)}") }
        config.nodesLimit?.let { parts.add("nodes ${it.coerceAtLeast(100L)}") }
        config.moveTimeMs?.let { parts.add("movetime ${it.coerceAtLeast(1L)}") }
        if (parts.size == 1) {
            parts.add("movetime 400")
        }
        return parts.joinToString(" ")
    }

    fun parseInfoLine(board: ChessBoard, line: String): EvaluatedLine? {
        if (!line.startsWith("info ") || " lowerbound " in line || " upperbound " in line) return null
        val tokens = line.trim().split(Regex("\\s+"))
        var depth: Int? = null
        var pvIndex = 1
        var cp: Int? = null
        var mate: Int? = null
        var winProb: Float? = null
        var drawProb: Float? = null
        var lossProb: Float? = null
        var pvMoves: List<String> = emptyList()

        var i = 1
        while (i < tokens.size) {
            when (tokens[i]) {
                "depth" -> {
                    depth = tokens.getOrNull(i + 1)?.toIntOrNull()
                    i += 2
                }
                "multipv" -> {
                    pvIndex = tokens.getOrNull(i + 1)?.toIntOrNull() ?: 1
                    i += 2
                }
                "score" -> {
                    val kind = tokens.getOrNull(i + 1)
                    val value = tokens.getOrNull(i + 2)?.toIntOrNull()
                    if (kind == "cp" && value != null) {
                        cp = value
                    } else if (kind == "mate" && value != null && value != 0) {
                        mate = value
                    }
                    i += 3
                }
                "wdl" -> {
                    val w = tokens.getOrNull(i + 1)?.toIntOrNull()
                    val d = tokens.getOrNull(i + 2)?.toIntOrNull()
                    val l = tokens.getOrNull(i + 3)?.toIntOrNull()
                    if (w != null && d != null && l != null) {
                        winProb = w / 1000f
                        drawProb = d / 1000f
                        lossProb = l / 1000f
                    }
                    i += 4
                }
                "pv" -> {
                    pvMoves = tokens.subList(i + 1, tokens.size)
                    break
                }
                else -> i++
            }
        }

        if (pvIndex < 1 || (cp == null) == (mate == null)) return null
        val firstUci = pvMoves.firstOrNull() ?: return null
        val legalMove = board.legalMoves().firstOrNull { it.toUci() == firstUci.lowercase() }
            ?: return null
        return EvaluatedLine(
            pvIndex = pvIndex,
            move = legalMove,
            centipawns = cp,
            mateIn = mate,
            winProbability = winProb,
            drawProbability = drawProb,
            lossProbability = lossProb,
            principalVariationUci = pvMoves,
            searchDepth = depth
        )
    }

    fun parseBestMoveUci(line: String): String? {
        if (!line.startsWith("bestmove ")) return null
        val candidate = line.removePrefix("bestmove ").trim().split(Regex("\\s+")).firstOrNull()
        if (candidate.isNullOrBlank() || candidate == "(none)") return null
        return candidate.lowercase()
    }
}

object DifficultyMoveSelector {

    /**
     * Selecciona una jugada humanizada a partir de las líneas MultiPV del motor.
     * En AUT-CHESSVOICE-14B se añade protección contra errores absurdos (`maxBlunderDropCp`):
     * - Nunca ignora una captura/respuesta única claramente ganadora (brecha >= +250 cp en niveles >= 700).
     * - Evita cuelgues catastróficos de pieza mayor cuando existen jugadas razonables.
     */
    fun selectMove(
        level: DifficultyLevel,
        lines: List<EvaluatedLine>,
        fallbackMove: Move?,
        random: Random = Random.Default
    ): Move? = selectMoveWithHumanGuard(
        softmaxTemperatureCp = level.softmaxTemperatureCp,
        maxBlunderDropCp = humanBlunderCapForTemp(level.softmaxTemperatureCp),
        obviousTacticGuardCp = if (level.approximateElo >= 750) 260.0 else 0.0,
        lines = lines,
        fallbackMove = fallbackMove,
        random = random
    )

    fun selectMove(
        tier: DifficultyTier30,
        lines: List<EvaluatedLine>,
        fallbackMove: Move?,
        random: Random = Random.Default
    ): Move? = selectMoveWithHumanGuard(
        softmaxTemperatureCp = tier.softmaxTemperatureCp,
        maxBlunderDropCp = humanBlunderCapForLevel(tier.level),
        obviousTacticGuardCp = if (tier.level in 6..12) 280.0 else 0.0,
        lines = lines,
        fallbackMove = fallbackMove,
        random = random
    )

    fun humanBlunderCapForLevel(level: Int): Double = when {
        level <= 2 -> 650.0
        level <= 4 -> 500.0
        level <= 7 -> 400.0
        level <= 10 -> 300.0
        level <= 12 -> 220.0
        else -> 120.0
    }

    private fun humanBlunderCapForTemp(tempCp: Double): Double = when {
        tempCp >= 220.0 -> 650.0
        tempCp >= 130.0 -> 450.0
        tempCp >= 60.0 -> 320.0
        else -> 220.0
    }

    fun selectMoveWithHumanGuard(
        softmaxTemperatureCp: Double,
        maxBlunderDropCp: Double,
        obviousTacticGuardCp: Double = 0.0,
        lines: List<EvaluatedLine>,
        fallbackMove: Move?,
        random: Random = Random.Default
    ): Move? {
        val sorted = lines
            .distinctBy { it.move }
            .sortedBy { it.pvIndex }
        if (sorted.isEmpty()) return fallbackMove
        if (softmaxTemperatureCp <= 0.0 || sorted.size == 1) {
            return sorted.first().move
        }

        // Convert scores (relative to side to move) to effective centipawns for softmax sampling
        val scored = sorted.map { line ->
            val score = when {
                line.mateIn != null -> if (line.mateIn > 0) 3000.0 - line.mateIn * 10.0 else -3000.0 - line.mateIn * 10.0
                line.centipawns != null -> line.centipawns.toDouble()
                else -> 0.0
            }
            line to score
        }.sortedByDescending { it.second }

        val bestScore = scored.first().second
        val secondScore = scored.getOrNull(1)?.second

        // Si existe mate forzado a favor o una recaptura/táctica obvia (p. ej. pieza mayor suelta), no fallarla en niveles > 2
        if (scored.first().first.mateIn?.let { it in 1..2 } == true && obviousTacticGuardCp > 0.0) {
            return scored.first().first.move
        }
        if (obviousTacticGuardCp > 0.0 && secondScore != null && (bestScore - secondScore) >= obviousTacticGuardCp && bestScore >= 150.0) {
            return scored.first().first.move
        }

        // Filtrar cuelgues extremos fuera del rango humano permitido
        val filtered = scored.filter { (bestScore - it.second) <= maxBlunderDropCp }
            .ifEmpty { listOf(scored.first()) }
        if (filtered.size == 1) return filtered.first().first.move

        val weights = filtered.map { (_, score) ->
            val delta = (score - bestScore).coerceAtMost(0.0)
            exp(delta / softmaxTemperatureCp)
        }
        val sum = weights.sum()
        if (sum <= 0.0 || sum.isNaN()) return filtered.first().first.move

        var roll = random.nextDouble() * sum
        for (idx in filtered.indices) {
            roll -= weights[idx]
            if (roll <= 0.0) return filtered[idx].first.move
        }
        return filtered.first().first.move
    }
}
