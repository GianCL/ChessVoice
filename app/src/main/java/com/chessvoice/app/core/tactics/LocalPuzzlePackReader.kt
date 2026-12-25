package com.chessvoice.app.core.tactics

import android.database.sqlite.SQLiteDatabase
import com.chessvoice.core.data.BuiltInTacticsPack
import com.chessvoice.core.engine.PuzzlePackManager
import com.chessvoice.core.engine.PuzzleStormEngine
import com.chessvoice.core.engine.StormPuzzle

/**
 * Lector SQLite de solo lectura para paquetes modulares instalados en `filesDir/puzzle_packs/`.
 * Si el paquete no está descargado o la base local no contiene ejercicios UCI válidos,
 * devuelve de forma segura el pack offline integrado (`BuiltInTacticsPack`).
 */
object LocalPuzzlePackReader {

    fun loadPuzzlesOrFallback(
        packManager: PuzzlePackManager?,
        packId: String?,
        limit: Int = 120,
        targetElo: Int? = null
    ): Pair<List<StormPuzzle>, Boolean> {
        if (packManager != null && !packId.isNullOrBlank()) {
            val dbPath = packManager.resolveInstalledDbPath(packId)
            if (dbPath != null) {
                val loaded = readFromSqlite(dbPath = dbPath, limit = limit, targetElo = targetElo)
                if (loaded.isNotEmpty()) {
                    return loaded.shuffled() to true
                }
            }
        }
        return builtInFallbackPool() to false
    }

    fun readFromSqlite(
        dbPath: String,
        limit: Int = 120,
        targetElo: Int? = null
    ): List<StormPuzzle> {
        return runCatching {
            val db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)
            db.use { sqlite ->
                val sql: String
                val args: Array<String>
                if (targetElo != null) {
                    val minElo = (targetElo - 200).coerceAtLeast(400)
                    val maxElo = (targetElo + 200).coerceAtMost(3500)
                    sql = "SELECT puzzle_id, fen, moves, rating, themes, source FROM puzzles WHERE rating BETWEEN ? AND ? ORDER BY RANDOM() LIMIT ?"
                    args = arrayOf(minElo.toString(), maxElo.toString(), limit.coerceIn(10, 500).toString())
                } else {
                    sql = "SELECT puzzle_id, fen, moves, rating, themes, source FROM puzzles ORDER BY RANDOM() LIMIT ?"
                    args = arrayOf(limit.coerceIn(10, 500).toString())
                }
                val result = ArrayList<StormPuzzle>()
                sqlite.rawQuery(sql, args).use { cursor ->
                    while (cursor.moveToNext()) {
                        val pid = cursor.getString(0) ?: continue
                        val fen = cursor.getString(1) ?: continue
                        val movesRaw = cursor.getString(2) ?: continue
                        val rating = cursor.getInt(3)
                        val themes = cursor.getString(4) ?: ""
                        val source = cursor.getString(5) ?: ""
                        val parsed = PuzzleStormEngine.parseSqliteRowToStormPuzzle(
                            puzzleId = pid,
                            fen = fen,
                            movesRaw = movesRaw,
                            rating = rating,
                            themes = themes,
                            title = themes.split(' ').firstOrNull().orEmpty(),
                            hasOpponentSetupMove = source == "lichess_cc0"
                        )
                        if (parsed != null) result.add(parsed)
                    }
                }
                result
            }
        }.getOrDefault(emptyList())
    }

    fun builtInFallbackPool(): List<StormPuzzle> =
        BuiltInTacticsPack.puzzles
            .filter { it.solutionUci.isNotEmpty() }
            .map { p ->
                StormPuzzle(
                    id = p.id,
                    fen = p.fen,
                    movesUci = p.solutionUci,
                    rating = p.rating,
                    themes = p.theme,
                    title = p.title,
                    hasOpponentSetupMove = false
                )
            }
            .shuffled()
}
