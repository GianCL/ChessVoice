package com.chessvoice.core.data

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.SanCodec
import com.chessvoice.core.chess.Square
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.text.Normalizer

/**
 * Entrada oficial de la base CC0 `lichess-org/chess-openings` (`AUT-87`).
 */
data class LichessOpeningEntry(
    val eco: String,
    val name: String,
    val pgn: String,
    val sanTokens: List<String>
) {
    val searchKey: String = LichessOpeningCatalog.normalizeSearch("$eco $name $pgn")
}

/**
 * Coincidencia más larga encontrada para una secuencia de jugadas en vivo.
 */
data class LichessOpeningMatch(
    val eco: String,
    val name: String,
    val pgn: String,
    val matchedPly: Int
)

/**
 * Índice en memoria O(1) por prefijo de semijugadas para detección y búsqueda 100 % offline.
 */
class LichessOpeningDatabase(
    val entries: List<LichessOpeningEntry>,
    val parseErrors: Int = 0
) {
    private val bySanKey: Map<String, LichessOpeningEntry>
    private val maxPlies: Int

    init {
        val map = LinkedHashMap<String, LichessOpeningEntry>(entries.size)
        var maxLen = 0
        for (entry in entries) {
            if (entry.sanTokens.isEmpty()) continue
            val key = entry.sanTokens.joinToString(" ")
            if (key !in map) {
                map[key] = entry
            }
            if (entry.sanTokens.size > maxLen) {
                maxLen = entry.sanTokens.size
            }
        }
        bySanKey = map
        maxPlies = maxLen
    }

    val size: Int get() = entries.size

    fun detectBySan(sanMoves: List<String>): LichessOpeningMatch? {
        if (sanMoves.isEmpty() || maxPlies == 0) return null
        val normalized = sanMoves
            .asSequence()
            .take(maxPlies)
            .map(LichessOpeningCatalog::normalizeSanToken)
            .filter { it.isNotEmpty() }
            .toList()
        if (normalized.isEmpty()) return null

        for (len in normalized.size downTo 1) {
            val key = normalized.subList(0, len).joinToString(" ")
            val hit = bySanKey[key]
            if (hit != null) {
                return LichessOpeningMatch(
                    eco = hit.eco,
                    name = hit.name,
                    pgn = hit.pgn,
                    matchedPly = len
                )
            }
        }
        return null
    }

    fun detectByUci(uciMoves: List<String>): LichessOpeningMatch? {
        if (uciMoves.isEmpty() || maxPlies == 0) return null
        val board = ChessBoard.initial()
        val sans = ArrayList<String>(minOf(uciMoves.size, maxPlies))
        for (raw in uciMoves.take(maxPlies)) {
            val clean = raw.trim().lowercase()
            if (clean.length < 4) break
            val from = Square.parse(clean.substring(0, 2)) ?: break
            val to = Square.parse(clean.substring(2, 4)) ?: break
            val promo = when (clean.getOrNull(4)) {
                'q' -> PieceType.QUEEN
                'r' -> PieceType.ROOK
                'b' -> PieceType.BISHOP
                'n' -> PieceType.KNIGHT
                else -> null
            }
            val move = Move(from = from, to = to, promotion = promo)
            val san = runCatching { SanCodec.toSan(board, move) }.getOrNull() ?: break
            if (!board.makeMove(move)) break
            sans.add(san)
        }
        return detectBySan(sans)
    }

    fun search(query: String, ecoPrefix: String? = null, limit: Int = 60): List<LichessOpeningEntry> {
        val q = LichessOpeningCatalog.normalizeSearch(query)
        val prefix = ecoPrefix?.trim()?.uppercase().orEmpty()
        val out = ArrayList<LichessOpeningEntry>(minOf(limit, 60))
        for (e in entries) {
            if (prefix.isNotEmpty() && !e.eco.startsWith(prefix)) continue
            if (q.isNotEmpty() && !e.searchKey.contains(q)) continue
            out.add(e)
            if (out.size >= limit) break
        }
        return out
    }
}

object LichessOpeningCatalog {

    private val MOVE_NUM_REGEX = Regex("""^\d+\.+$""")
    private val LEADING_MOVE_NUM_REGEX = Regex("""^\d+\.+""")
    private val TRAILING_MARKS_REGEX = Regex("""[+#!?]+$""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun normalizeSearch(raw: String): String {
        val norm = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
        return norm.lowercase().replace(MULTI_SPACE_REGEX, " ").trim()
    }

    fun normalizeSanToken(raw: String): String {
        var t = raw.trim()
        if (t.isEmpty() || MOVE_NUM_REGEX.matches(t)) return ""
        t = t.replace(LEADING_MOVE_NUM_REGEX, "")
        if (t.isEmpty() || t == "*" || t == "1-0" || t == "0-1" || t == "1/2-1/2") return ""
        t = t.replace(TRAILING_MARKS_REGEX, "")
        t = when (t) {
            "0-0" -> "O-O"
            "0-0-0" -> "O-O-O"
            else -> t
        }
        return t
    }

    fun parsePgnMoves(pgn: String): List<String> =
        pgn.split(MULTI_SPACE_REGEX)
            .mapNotNull { tok -> normalizeSanToken(tok).takeIf { it.isNotEmpty() } }

    fun parseTsv(raw: String): LichessOpeningDatabase =
        parseTsvLines(raw.lineSequence())

    fun parseTsvStream(stream: InputStream): LichessOpeningDatabase =
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            parseTsvLines(reader.lineSequence())
        }

    fun parseTsvLines(lines: Sequence<String>): LichessOpeningDatabase {
        val entries = ArrayList<LichessOpeningEntry>(4000)
        var errors = 0
        for (line in lines) {
            val trimmed = line.trimEnd('\r', '\n')
            if (trimmed.isBlank()) continue
            if (trimmed.startsWith("eco\t", ignoreCase = true)) continue
            val parts = trimmed.split('\t')
            if (parts.size < 3) {
                errors++
                continue
            }
            val eco = parts[0].trim().uppercase()
            val name = parts[1].trim()
            val pgn = parts[2].trim()
            val tokens = parsePgnMoves(pgn)
            if (eco.length != 3 || name.isEmpty() || tokens.isEmpty()) {
                errors++
                continue
            }
            entries.add(LichessOpeningEntry(eco = eco, name = name, pgn = pgn, sanTokens = tokens))
        }
        return LichessOpeningDatabase(entries = entries, parseErrors = errors)
    }

    fun formatCompactChipLabel(match: LichessOpeningMatch): String =
        "${match.eco} · ${match.name}"
}
