package com.chessvoice.app.core.personalities

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.chessvoice.app.core.resources.AppResourceManager
import com.chessvoice.app.core.resources.ManagedSubsystemController
import com.chessvoice.app.core.resources.ManagedSubsystemId
import com.chessvoice.app.core.resources.ResourceLifecycleState
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.personalities.OpeningPackPayload
import com.chessvoice.core.personalities.OpeningRepertoireRepository
import com.chessvoice.core.personalities.PersonalityProfile
import com.chessvoice.core.personalities.WeightedOpeningMove
import java.io.File

/**
 * Entrada de guía offline de aperturas esenciales en español (AUT-CHESSVOICE-14).
 */
data class OpeningGuideEntry(
    val eco: String,
    val nameEs: String,
    val side: String,
    val movesUci: String,
    val movesSan: String,
    val summaryEs: String,
    val planEs: String
)

/**
 * Repositorio Android respaldado por SQLite para repertorios de aperturas offline:
 * - Extrae el paquete inmutable `assets/openings/repertoires_v1.db` al almacenamiento local.
 * - Soporta consultas por perfil, color, transposición (`cv-repetition-v1`), pesos y código ECO.
 * - Expone la guía offline `opening_guide` con nombres en español, explicaciones y planes.
 * - Permite importar líneas adicionales propias o de licencia abierta en una base local secundaria
 *   (`repertoires_custom.db`) sin modificar el paquete base.
 */
class AndroidSqliteOpeningRepository(
    context: Context,
    private val assetPath: String = "openings/repertoires_v1.db",
    private val expectedRevision: Int = 2,
    private val resourceManager: AppResourceManager? = null
) : OpeningRepertoireRepository, ManagedSubsystemController {

    override val id: ManagedSubsystemId = ManagedSubsystemId.OPENING_SQLITE

    init {
        resourceManager?.registerSubsystem(this)
    }

    override fun cancelActiveWork() = Unit

    override fun releaseResources() {
        releaseIfIdle()
    }

    private val appContext = context.applicationContext
    private val openingsDir = File(appContext.filesDir, "openings")
    private val baseDbFile = File(openingsDir, "repertoires_v1.db")
    private val customDbFile = File(openingsDir, "repertoires_custom.db")

    @Volatile
    private var baseDb: SQLiteDatabase? = null

    @Volatile
    private var customDb: SQLiteDatabase? = null

    private fun ensureBaseDb(): SQLiteDatabase? {
        baseDb?.takeIf { it.isOpen }?.let { return it }
        synchronized(this) {
            baseDb?.takeIf { it.isOpen }?.let { return it }
            return runCatching {
                openingsDir.mkdirs()
                val needsExtract = !baseDbFile.exists() || readPackRevision(baseDbFile) < expectedRevision
                if (needsExtract) {
                    val tmp = File(openingsDir, "repertoires_v1.db.tmp")
                    if (tmp.exists()) runCatching { tmp.delete() }
                    appContext.assets.open(assetPath).use { input ->
                        tmp.outputStream().buffered(64 * 1024).use { output -> input.copyTo(output, 64 * 1024) }
                    }
                    if (baseDbFile.exists()) runCatching { baseDbFile.delete() }
                    if (!tmp.renameTo(baseDbFile)) {
                        tmp.copyTo(baseDbFile, overwrite = true)
                        runCatching { tmp.delete() }
                    }
                }
                SQLiteDatabase.openDatabase(
                    baseDbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY
                ).also {
                    baseDb = it
                    resourceManager?.reportState(id, ResourceLifecycleState.READY_IDLE)
                }
            }.getOrNull()
        }
    }

    private fun readPackRevision(file: File): Int = runCatching {
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT revision FROM pack WHERE singleton = 1", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
        }
    }.getOrDefault(0)

    private fun ensureCustomDb(createIfMissing: Boolean): SQLiteDatabase? {
        customDb?.takeIf { it.isOpen }?.let { return it }
        if (!createIfMissing && !customDbFile.exists()) return null
        synchronized(this) {
            customDb?.takeIf { it.isOpen }?.let { return it }
            if (!createIfMissing && !customDbFile.exists()) return null
            return runCatching {
                openingsDir.mkdirs()
                val db = SQLiteDatabase.openOrCreateDatabase(customDbFile, null)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_line (
                        book TEXT NOT NULL,
                        side TEXT NOT NULL CHECK(side IN ('w','b')),
                        pos TEXT NOT NULL,
                        move TEXT NOT NULL,
                        weight INTEGER NOT NULL CHECK(weight BETWEEN 0 AND 1000000),
                        eco TEXT,
                        profile TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(book, side, pos, move, profile)
                    ) WITHOUT ROWID
                    """.trimIndent()
                )
                customDb = db
                db
            }.getOrNull()
        }
    }

    override fun findCandidates(
        profile: PersonalityProfile,
        board: ChessBoard,
        uciHistory: List<String>
    ): List<WeightedOpeningMove> {
        if (uciHistory.size >= profile.maxOpeningBookPlies) return emptyList()
        val side = if (board.sideToMove == Color.WHITE) "w" else "b"
        val pos = board.computeRepetitionKey()
        val bookId = profile.openingBookIdFor(board.sideToMove)
        val merged = LinkedHashMap<String, WeightedOpeningMove>()

        // 1) Base SQLite inmutable (vista `candidates` con preferencias por perfil y ECO)
        ensureBaseDb()?.let { db ->
            runCatching {
                db.rawQuery(
                    """
                    SELECT l.book, c.move, c.weight, l.eco
                    FROM candidates AS c
                    JOIN assignment AS a ON a.profile = c.profile AND a.side = c.side
                    JOIN line AS l ON l.book = a.book AND l.side = c.side AND l.pos = c.pos AND l.move = c.move
                    WHERE c.profile = ? AND c.side = ? AND c.pos = ?
                    """.trimIndent(),
                    arrayOf(profile.id, side, pos)
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val book = cursor.getString(0)
                        val move = cursor.getString(1).lowercase()
                        val weight = cursor.getInt(2)
                        val eco = if (cursor.isNull(3)) null else cursor.getString(3)
                        if (weight > 0) {
                            merged[move] = WeightedOpeningMove(move, weight, eco, book)
                        }
                    }
                }
                // Si es una personalidad personalizada sin fila en `assignment`, consultar por bookId directamente
                if (merged.isEmpty() && bookId != null) {
                    db.rawQuery(
                        "SELECT book, move, weight, eco FROM line WHERE book = ? AND side = ? AND pos = ? AND weight > 0",
                        arrayOf(bookId, side, pos)
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            val book = cursor.getString(0)
                            val move = cursor.getString(1).lowercase()
                            val weight = cursor.getInt(2)
                            val eco = if (cursor.isNull(3)) null else cursor.getString(3)
                            merged[move] = WeightedOpeningMove(move, weight, eco, book)
                        }
                    }
                }
            }
        }

        // 2) Superposición de líneas importadas por el usuario / paquetes abiertos
        if (bookId != null) {
            ensureCustomDb(createIfMissing = false)?.let { db ->
                runCatching {
                    db.rawQuery(
                        """
                        SELECT book, move, weight, eco FROM custom_line
                        WHERE book = ? AND side = ? AND pos = ? AND (profile = '' OR profile = ?)
                        ORDER BY CASE WHEN profile = ? THEN 1 ELSE 0 END ASC
                        """.trimIndent(),
                        arrayOf(bookId, side, pos, profile.id, profile.id)
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            val book = cursor.getString(0)
                            val move = cursor.getString(1).lowercase()
                            val weight = cursor.getInt(2)
                            val eco = if (cursor.isNull(3)) null else cursor.getString(3)
                            if (weight <= 0) merged.remove(move)
                            else merged[move] = WeightedOpeningMove(move, weight, eco, book)
                        }
                    }
                }
            }
        }

        return merged.values.toList()
    }

    override fun importPack(payload: OpeningPackPayload): Int {
        val db = ensureCustomDb(createIfMissing = true) ?: return 0
        var imported = 0
        db.beginTransaction()
        try {
            val stmt = db.compileStatement(
                "INSERT OR REPLACE INTO custom_line(book, side, pos, move, weight, eco, profile) VALUES(?,?,?,?,?,?,?)"
            )
            for (line in payload.lines) {
                val side = when (line.side.lowercase()) {
                    "w", "white" -> "w"
                    "b", "black" -> "b"
                    else -> continue
                }
                val uci = line.moveUci.trim().lowercase()
                if (uci.length !in 4..5 || line.weight !in 0..1_000_000) continue
                stmt.clearBindings()
                stmt.bindString(1, line.bookId)
                stmt.bindString(2, side)
                stmt.bindString(3, line.positionKey)
                stmt.bindString(4, uci)
                stmt.bindLong(5, line.weight.toLong())
                if (line.eco != null) stmt.bindString(6, line.eco) else stmt.bindNull(6)
                stmt.bindString(7, line.profileId.orEmpty())
                stmt.executeInsert()
                imported++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return imported
    }

    /** Consulta la guía offline de aperturas esenciales con filtro opcional por texto y color ('w'/'b'). */
    fun loadOpeningGuide(query: String = "", sideFilter: String? = null): List<OpeningGuideEntry> {
        val db = ensureBaseDb() ?: return emptyList()
        val results = ArrayList<OpeningGuideEntry>()
        val trimmed = query.trim()
        runCatching {
            val whereParts = ArrayList<String>()
            val args = ArrayList<String>()
            if (sideFilter == "w" || sideFilter == "b") {
                whereParts.add("side = ?")
                args.add(sideFilter)
            }
            if (trimmed.isNotEmpty()) {
                val like = "%$trimmed%"
                whereParts.add("(name_es LIKE ? OR eco LIKE ? OR summary_es LIKE ? OR plan_es LIKE ?)")
                repeat(4) { args.add(like) }
            }
            val whereClause = if (whereParts.isEmpty()) "" else "WHERE ${whereParts.joinToString(" AND ")}"
            db.rawQuery(
                "SELECT eco, name_es, side, moves_uci, moves_san, summary_es, plan_es FROM opening_guide $whereClause ORDER BY eco ASC, name_es ASC",
                if (args.isEmpty()) null else args.toTypedArray()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    results.add(
                        OpeningGuideEntry(
                            eco = cursor.getString(0),
                            nameEs = cursor.getString(1),
                            side = cursor.getString(2),
                            movesUci = cursor.getString(3),
                            movesSan = cursor.getString(4),
                            summaryEs = cursor.getString(5),
                            planEs = cursor.getString(6)
                        )
                    )
                }
            }
        }
        return results
    }

    /** Libera los descriptores SQLite en reposo/segundo plano; se reabren bajo demanda al consultar. */
    fun releaseIfIdle() {
        synchronized(this) {
            runCatching { baseDb?.close() }
            runCatching { customDb?.close() }
            baseDb = null
            customDb = null
        }
        resourceManager?.reportState(id, ResourceLifecycleState.OFF)
    }

    fun close() {
        releaseIfIdle()
    }
}
