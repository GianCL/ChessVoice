package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.chess.SanCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Entrada del índice ligero `assets/tactics/tactics_index.json` (1 tarea por archivo PGN).
 */
@Serializable
data class DinoTaskIndexEntry(
    val id: String,
    val title: String,
    val category: String,
    val group: String,
    val assetPath: String,
    val exerciseCount: Int
)

@Serializable
data class DinoTasksIndex(
    val schemaVersion: Int = 1,
    val totalTasks: Int = 0,
    val totalExercises: Int = 0,
    val tasks: List<DinoTaskIndexEntry> = emptyList()
)

/**
 * Ejercicio táctico individual parseado y validado legalmente desde un PGN real.
 */
data class DinoExercise(
    val index: Int,
    val title: String,
    val fen: String,
    val sideToMove: Color,
    val solutionUci: List<String>,
    val solutionSan: List<String>,
    val commentEs: String
)

/**
 * Lector puro de índices y archivos PGN de Lichess Study (AUT-CHESSVOICE-20).
 * Soporta comentarios `{...}`, anotaciones gráficas `[%csl]/[ %cal]`, variantes `(...)`,
 * NAGs (`$1`, `!`, `?`, `!!`), etiquetas `[FEN]` duplicadas y jugadas negras (`1...`).
 */
object DinoTacticsParser {

    private val indexJson = Json { ignoreUnknownKeys = true }
    private val headerRegex = Regex("""^\[([A-Za-z0-9_]+)\s+"(.*)"\]\s*$""")
    private val graphicTagRegex = Regex("""\[%[a-zA-Z]+\s+[^\]]*]""")
    private val trailingNagRegex = Regex("""[!?]+$""")

    fun parseIndexJson(raw: String): DinoTasksIndex =
        indexJson.decodeFromString<DinoTasksIndex>(raw)

    /**
     * Parsea todos los ejercicios válidos de un archivo PGN multi-partida.
     */
    fun parsePgnExercises(rawPgn: String): List<DinoExercise> {
        val text = rawPgn.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (text.isBlank()) return emptyList()

        val blocks = splitGameBlocks(text)
        val result = ArrayList<DinoExercise>(blocks.size)
        for (block in blocks) {
            val ex = parseSingleGameBlock(block, result.size)
            if (ex != null) result.add(ex)
        }
        return result
    }

    private fun splitGameBlocks(text: String): List<String> {
        val lines = text.split('\n')
        val blocks = ArrayList<String>()
        val current = StringBuilder()
        var seenMoveTextInBlock = false

        for (line in lines) {
            val trimmed = line.trim()
            val isHeader = headerRegex.matches(trimmed)
            if (isHeader && seenMoveTextInBlock && current.isNotBlank()) {
                blocks.add(current.toString().trim())
                current.clear()
                seenMoveTextInBlock = false
            } else if (trimmed.startsWith("[Event ") && current.isNotBlank() && current.contains("[FEN ")) {
                blocks.add(current.toString().trim())
                current.clear()
                seenMoveTextInBlock = false
            }
            if (trimmed.isNotEmpty() && !isHeader) {
                seenMoveTextInBlock = true
            }
            current.appendLine(line)
        }
        if (current.isNotBlank()) blocks.add(current.toString().trim())
        return blocks
    }

    private fun parseSingleGameBlock(block: String, index: Int): DinoExercise? {
        val headers = HashMap<String, String>()
        val moveTextSb = StringBuilder()
        var inHeaders = true

        for (line in block.split('\n')) {
            val t = line.trim()
            if (t.isEmpty()) {
                if (headers.isNotEmpty()) inHeaders = false
                continue
            }
            val match = if (inHeaders || (moveTextSb.isEmpty() && t.startsWith("["))) headerRegex.matchEntire(t) else null
            if (match != null) {
                headers[match.groupValues[1]] = match.groupValues[2]
            } else {
                inHeaders = false
                moveTextSb.append(line).append(' ')
            }
        }

        val fen = headers["FEN"]?.trim() ?: return null
        val board = ChessBoard.fromFen(fen).getOrNull() ?: return null
        val sideToMove = board.sideToMove

        val (sanTokens, cleanComment) = extractMainLineSanTokensAndComment(moveTextSb.toString())
        if (sanTokens.isEmpty()) return null

        val uciList = ArrayList<String>(sanTokens.size)
        val normalizedSanList = ArrayList<String>(sanTokens.size)
        val replay = board.copy()
        for (rawSan in sanTokens) {
            val clean = rawSan
                .replace(trailingNagRegex, "")
                .replace("0-0-0", "O-O-O")
                .replace("0-0", "O-O")
            if (clean.isBlank()) continue
            val move = (SanCodec.parseSan(replay, clean) as? MoveResolution.Resolved)?.move ?: break
            normalizedSanList.add(SanCodec.toSan(replay, move))
            uciList.add(move.toUci())
            if (!replay.makeMove(move)) break
        }
        if (uciList.isEmpty()) return null

        val title = headers["ChapterName"]
            ?.takeIf { it.isNotBlank() && it != "?" }
            ?: headers["Event"]?.takeIf { it.isNotBlank() && it != "?" }
            ?: "Ejercicio ${index + 1}"

        return DinoExercise(
            index = index,
            title = title,
            fen = fen,
            sideToMove = sideToMove,
            solutionUci = uciList,
            solutionSan = normalizedSanList,
            commentEs = cleanComment
        )
    }

    private fun extractMainLineSanTokensAndComment(moveText: String): Pair<List<String>, String> {
        val tokens = ArrayList<String>()
        val commentParts = ArrayList<String>()
        var i = 0
        val n = moveText.length
        var parenDepth = 0
        val tokenSb = StringBuilder()

        fun flushToken() {
            if (tokenSb.isEmpty()) return
            val t = tokenSb.toString().trim()
            tokenSb.clear()
            if (parenDepth > 0 || t.isEmpty()) return
            if (t == "*" || t == "1-0" || t == "0-1" || t == "1/2-1/2") return
            if (t.startsWith("$")) return
            if (t.all { it.isDigit() || it == '.' }) return
            // Casos pegados tipo "1...Rxh2+" o "12.Qh5"
            val stripped = t.replace(Regex("""^\d+\.+"""), "")
            if (stripped.isNotBlank()) tokens.add(stripped)
        }

        while (i < n) {
            val ch = moveText[i]
            when {
                ch == '{' -> {
                    flushToken()
                    val end = moveText.indexOf('}', i + 1)
                    if (end == -1) break
                    if (parenDepth == 0) {
                        val rawC = moveText.substring(i + 1, end)
                            .replace(graphicTagRegex, "")
                            .replace(Regex("""\s+"""), " ")
                            .trim()
                        if (rawC.isNotBlank() && !rawC.contains("wins by checkmate", ignoreCase = true)) {
                            commentParts.add(rawC)
                        }
                    }
                    i = end + 1
                }
                ch == '(' -> {
                    flushToken()
                    parenDepth++
                    i++
                }
                ch == ')' -> {
                    flushToken()
                    if (parenDepth > 0) parenDepth--
                    i++
                }
                ch == ';' -> {
                    flushToken()
                    val nl = moveText.indexOf('\n', i + 1)
                    i = if (nl == -1) n else nl + 1
                }
                ch.isWhitespace() -> {
                    flushToken()
                    i++
                }
                else -> {
                    tokenSb.append(ch)
                    i++
                }
            }
        }
        flushToken()
        return tokens to commentParts.joinToString(" · ")
    }
}
