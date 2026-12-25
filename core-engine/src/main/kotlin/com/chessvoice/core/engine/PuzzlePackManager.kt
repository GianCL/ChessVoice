package com.chessvoice.core.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.GZIPInputStream

/**
 * Entrada del manifiesto remoto/local de paquetes modulares de ejercicios (`AUT-65-MODULAR-PUZZLE-PACKS`).
 */
data class PuzzlePackManifestEntry(
    val id: String,
    val titleEs: String,
    val descriptionEs: String,
    val puzzleCount: Int,
    val compressedBytes: Long,
    val sha256: String,
    val downloadUrl: String,
    val version: String
) {
    val approxCompressedMb: Double get() = compressedBytes / (1024.0 * 1024.0)
}

data class PuzzlePackManifest(
    val version: String,
    val packs: List<PuzzlePackManifestEntry>
)

sealed interface PuzzlePackState {
    data object NotDownloaded : PuzzlePackState
    data class Downloading(
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : PuzzlePackState
    data object Verifying : PuzzlePackState
    data class Ready(
        val packId: String,
        val sizeBytes: Long,
        val dbPath: String,
        val version: String
    ) : PuzzlePackState
    data class Error(val message: String) : PuzzlePackState
}

/**
 * Catálogo offline de respaldo con las 6 categorías oficiales (`CC0 Lichess` descargables bajo demanda).
 */
object PuzzlePackCatalog {
    const val DEFAULT_MANIFEST_URL =
        "https://github.com/GianCL/ChessVoice/releases/download/puzzle-packs-v1/puzzle_packs_manifest.json"
    private const val DEFAULT_BASE_URL =
        "https://github.com/GianCL/ChessVoice/releases/download/puzzle-packs-v1"

    val REQUIRED_IDS: List<String> = listOf(
        "storm_basic",
        "mates_patterns",
        "tactical_motifs",
        "endgames",
        "openings_tactics",
        "master_pack"
    )

    val fallbackEntries: List<PuzzlePackManifestEntry> = listOf(
        PuzzlePackManifestEntry(
            id = "storm_basic",
            titleEs = "Tormenta básica",
            descriptionEs = "Ejercicios rápidos de 2 a 4 semijugadas (700–1600 Elo) para Puzzle Storm.",
            puzzleCount = 0,
            compressedBytes = 0L,
            sha256 = "",
            downloadUrl = "$DEFAULT_BASE_URL/storm_basic.db.gz",
            version = "1.0.0"
        ),
        PuzzlePackManifestEntry(
            id = "mates_patterns",
            titleEs = "Patrones de mate",
            descriptionEs = "Mate en 1, 2 y 3, pasillo, coz, Anastasia, Boden, árabe y redes de mate.",
            puzzleCount = 0,
            compressedBytes = 0L,
            sha256 = "",
            downloadUrl = "$DEFAULT_BASE_URL/mates_patterns.db.gz",
            version = "1.0.0"
        ),
        PuzzlePackManifestEntry(
            id = "tactical_motifs",
            titleEs = "Motivos tácticos",
            descriptionEs = "Horquillas, clavadas, enfiladas, descubiertas, desviación y atracción.",
            puzzleCount = 0,
            compressedBytes = 0L,
            sha256 = "",
            downloadUrl = "$DEFAULT_BASE_URL/tactical_motifs.db.gz",
            version = "1.0.0"
        ),
        PuzzlePackManifestEntry(
            id = "endgames",
            titleEs = "Finales",
            descriptionEs = "Finales de peones, torres, caballos, alfiles, dama y coronaciones decisivas.",
            puzzleCount = 0,
            compressedBytes = 0L,
            sha256 = "",
            downloadUrl = "$DEFAULT_BASE_URL/endgames.db.gz",
            version = "1.0.0"
        ),
        PuzzlePackManifestEntry(
            id = "openings_tactics",
            titleEs = "Táctica en aperturas",
            descriptionEs = "Trampas de apertura, piezas atrapadas, piezas sueltas y ataques a f2/f7.",
            puzzleCount = 0,
            compressedBytes = 0L,
            sha256 = "",
            downloadUrl = "$DEFAULT_BASE_URL/openings_tactics.db.gz",
            version = "1.0.0"
        ),
        PuzzlePackManifestEntry(
            id = "master_pack",
            titleEs = "Nivel maestro (1800+)",
            descriptionEs = "Combinaciones exigentes y cálculo profundo para subir Elo por encima de 1800.",
            puzzleCount = 0,
            compressedBytes = 0L,
            sha256 = "",
            downloadUrl = "$DEFAULT_BASE_URL/master_pack.db.gz",
            version = "1.0.0"
        )
    )

    val fallbackManifest: PuzzlePackManifest = PuzzlePackManifest(
        version = "1.0.0",
        packs = fallbackEntries
    )
}

/**
 * Gestor offline-first de paquetes modulares de ejercicios (`filesDir/puzzle_packs/<packId>/`).
 * Reutiliza el patrón de `NeuralVoicePackManager` (AUT-13):
 * - Descarga HTTPS con reanudación `Range` y progreso `%`.
 * - Cancelación inmediata por paquete.
 * - Verificación streaming SHA-256 antes de descomprimir.
 * - Descompresión `.db.gz` -> `.db` con límite de tamaño contra gzip bombs.
 * - Borrado limpio aislado por paquete (`deletePack(packId)`).
 * - Fallback sin red al manifiesto en caché o al catálogo integrado.
 */
class PuzzlePackManager(
    val baseDir: File,
    val manifestUrl: String = PuzzlePackCatalog.DEFAULT_MANIFEST_URL,
    val fallbackManifest: PuzzlePackManifest = PuzzlePackCatalog.fallbackManifest,
    private val allowLoopbackHttpForTests: Boolean = false
) {
    private val _manifest = MutableStateFlow(fallbackManifest)
    val manifest: StateFlow<PuzzlePackManifest> = _manifest.asStateFlow()

    private val _states = MutableStateFlow<Map<String, PuzzlePackState>>(emptyMap())
    val states: StateFlow<Map<String, PuzzlePackState>> = _states.asStateFlow()

    private val cancelFlags = ConcurrentHashMap<String, AtomicBoolean>()
    private val activeDownloads = ConcurrentHashMap<String, AtomicBoolean>()
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "puzzle-pack-downloader").apply { isDaemon = true }
    }

    val cachedManifestFile: File get() = File(baseDir, "puzzle_packs_manifest.cache.json")

    init {
        loadCachedManifestIfPresent()
        refreshAllStates()
    }

    fun packDir(packId: String): File = File(baseDir, sanitizePackId(packId))
    fun dbFile(packId: String): File = File(packDir(packId), "${sanitizePackId(packId)}.db")
    fun partGzFile(packId: String): File = File(packDir(packId), "${sanitizePackId(packId)}.db.gz.part")
    fun verifiedMarkerFile(packId: String): File = File(packDir(packId), "${sanitizePackId(packId)}.sha256.ok")

    fun stateFor(packId: String): PuzzlePackState =
        _states.value[sanitizePackId(packId)] ?: PuzzlePackState.NotDownloaded

    fun resolveInstalledDbPath(packId: String): String? {
        val id = sanitizePackId(packId)
        val st = stateFor(id)
        if (st is PuzzlePackState.Ready && File(st.dbPath).exists()) return st.dbPath
        val db = dbFile(id)
        return if (db.exists() && db.length() > 0L && verifiedMarkerFile(id).exists()) db.absolutePath else null
    }

    fun isPackReady(packId: String): Boolean = resolveInstalledDbPath(packId) != null

    fun loadCachedManifestIfPresent() {
        val f = cachedManifestFile
        if (!f.exists() || !f.isFile) return
        val parsed = runCatching { f.readText(Charsets.UTF_8) }.getOrNull()?.let { parseManifestJson(it).getOrNull() }
        if (parsed != null && parsed.packs.isNotEmpty()) {
            _manifest.value = parsed
        }
    }

    fun fetchManifestOrFallback(connectTimeoutMs: Int = 6_000, readTimeoutMs: Int = 8_000): PuzzlePackManifest {
        if (!isAllowedUrl(manifestUrl)) {
            return _manifest.value
        }
        val remote = runCatching {
            val conn = (URI(manifestUrl).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val parsed = parseManifestJson(raw).getOrNull() ?: return@runCatching null
                if (parsed.packs.isEmpty()) return@runCatching null
                baseDir.mkdirs()
                val tmp = File(baseDir, "${cachedManifestFile.name}.tmp")
                tmp.writeText(raw, Charsets.UTF_8)
                if (!tmp.renameTo(cachedManifestFile)) {
                    tmp.copyTo(cachedManifestFile, overwrite = true)
                    tmp.delete()
                }
                parsed
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

        if (remote != null) {
            _manifest.value = remote
            refreshAllStates()
        }
        return _manifest.value
    }

    fun refreshAllStates() {
        val current = _states.value.toMutableMap()
        val entries = _manifest.value.packs
        entries.forEach { entry ->
            val id = sanitizePackId(entry.id)
            if (activeDownloads[id]?.get() == true) return@forEach
            val db = dbFile(id)
            val marker = verifiedMarkerFile(id)
            val markerText = runCatching {
                if (marker.exists()) marker.readText(Charsets.UTF_8).trim() else ""
            }.getOrDefault("")
            val shaMatches = entry.sha256.isBlank() || markerText.equals(entry.sha256, ignoreCase = true)
            current[id] = if (db.exists() && db.length() > 0L && marker.exists() && shaMatches) {
                PuzzlePackState.Ready(id, db.length(), db.absolutePath, entry.version)
            } else {
                PuzzlePackState.NotDownloaded
            }
        }
        _states.value = current
    }

    fun startDownloadAsync(packId: String) {
        val id = sanitizePackId(packId)
        val entry = _manifest.value.packs.firstOrNull { sanitizePackId(it.id) == id } ?: return
        val activeFlag = activeDownloads.getOrPut(id) { AtomicBoolean(false) }
        if (!activeFlag.compareAndSet(false, true)) return
        cancelFlags.getOrPut(id) { AtomicBoolean(false) }.set(false)
        worker.execute {
            try {
                downloadAndInstallSync(entry)
            } finally {
                activeFlag.set(false)
            }
        }
    }

    fun downloadAndInstallSync(
        entry: PuzzlePackManifestEntry,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 30_000
    ): PuzzlePackState {
        val id = sanitizePackId(entry.id)
        val cancelFlag = cancelFlags.getOrPut(id) { AtomicBoolean(false) }
        cancelFlag.set(false)
        val dir = packDir(id)
        val part = partGzFile(id)
        val targetDb = dbFile(id)
        val marker = verifiedMarkerFile(id)

        if (!isAllowedUrl(entry.downloadUrl)) {
            return setState(id, PuzzlePackState.Error("URL de descarga no permitida (se requiere HTTPS)."))
        }

        if (entry.sha256.isBlank() || entry.compressedBytes <= 0L) {
            return setState(
                id,
                PuzzlePackState.Error("Paquete aún no publicado en línea. Disponible en modo offline básico.")
            )
        }

        return try {
            dir.mkdirs()
            var existingBytes = if (part.exists()) part.length() else 0L
            if (existingBytes > entry.compressedBytes) {
                part.delete()
                existingBytes = 0L
            }

            if (existingBytes < entry.compressedBytes) {
                val conn = (URI(entry.downloadUrl).toURL().openConnection() as HttpURLConnection).apply {
                    connectTimeout = connectTimeoutMs
                    readTimeout = readTimeoutMs
                    instanceFollowRedirects = true
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                try {
                    val code = conn.responseCode
                    val resuming = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
                    if (code != HttpURLConnection.HTTP_OK && !resuming) {
                        return setState(
                            id,
                            PuzzlePackState.Error("No se pudo descargar el paquete (HTTP $code).")
                        )
                    }
                    val totalBytes = if (resuming) {
                        entry.compressedBytes
                    } else {
                        conn.contentLengthLong.takeIf { it > 0L } ?: entry.compressedBytes
                    }.coerceAtLeast(1L)

                    var downloaded = if (resuming) existingBytes else 0L
                    var lastPct = -1
                    setState(
                        id,
                        PuzzlePackState.Downloading(
                            progressPercent = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99),
                            downloadedBytes = downloaded,
                            totalBytes = totalBytes
                        )
                    )
                    conn.inputStream.use { input ->
                        FileOutputStream(part, resuming).use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (!cancelFlag.get()) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    setState(id, PuzzlePackState.Downloading(pct, downloaded, totalBytes))
                                }
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }

            if (cancelFlag.get()) {
                return setState(id, PuzzlePackState.NotDownloaded)
            }

            setState(id, PuzzlePackState.Verifying)
            if (!verifySha256(part, entry.sha256)) {
                part.delete()
                return setState(
                    id,
                    PuzzlePackState.Error("Falló la verificación SHA-256. Se eliminó el archivo dañado.")
                )
            }

            val tmpDb = File(dir, "$id.db.tmp")
            if (!gunzipSafely(part, tmpDb)) {
                tmpDb.delete()
                part.delete()
                return setState(id, PuzzlePackState.Error("El paquete comprimido está dañado o excede el límite seguro."))
            }

            if (targetDb.exists()) targetDb.delete()
            if (!tmpDb.renameTo(targetDb)) {
                tmpDb.copyTo(targetDb, overwrite = true)
                tmpDb.delete()
            }
            marker.writeText(entry.sha256.lowercase(Locale.ROOT), Charsets.UTF_8)
            part.delete()
            setState(id, PuzzlePackState.Ready(id, targetDb.length(), targetDb.absolutePath, entry.version))
        } catch (t: Throwable) {
            if (cancelFlag.get()) {
                setState(id, PuzzlePackState.NotDownloaded)
            } else {
                setState(id, PuzzlePackState.Error("Descarga interrumpida: ${t.message ?: "sin conexión"}"))
            }
        }
    }

    fun cancelDownload(packId: String) {
        val id = sanitizePackId(packId)
        cancelFlags.getOrPut(id) { AtomicBoolean(false) }.set(true)
        if (activeDownloads[id]?.get() != true) {
            refreshAllStates()
        }
    }

    /** Elimina únicamente los archivos locales de este paquete sin afectar a los demás. */
    fun deletePack(packId: String): Boolean {
        val id = sanitizePackId(packId)
        cancelFlags.getOrPut(id) { AtomicBoolean(false) }.set(true)
        val dir = packDir(id)
        val deleted = runCatching {
            if (dir.exists()) dir.deleteRecursively() else true
        }.getOrDefault(false)
        setState(id, PuzzlePackState.NotDownloaded)
        return deleted
    }

    private fun setState(packId: String, state: PuzzlePackState): PuzzlePackState {
        val next = _states.value.toMutableMap()
        next[packId] = state
        _states.value = next
        return state
    }

    private fun isAllowedUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.startsWith("https://", ignoreCase = true)) return true
        return allowLoopbackHttpForTests &&
            (trimmed.startsWith("http://127.0.0.1:", ignoreCase = true) ||
                trimmed.startsWith("http://localhost:", ignoreCase = true))
    }

    companion object {
        const val MAX_UNCOMPRESSED_DB_BYTES: Long = 250_000_000L

        fun sanitizePackId(id: String): String =
            id.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "pack" }

        fun sha256Hex(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        fun verifySha256(file: File, expectedSha256: String): Boolean {
            if (!file.exists() || !file.isFile || expectedSha256.isBlank()) return false
            return sha256Hex(file).equals(expectedSha256.trim(), ignoreCase = true)
        }

        fun gunzipSafely(
            gzFile: File,
            targetFile: File,
            maxUncompressedBytes: Long = MAX_UNCOMPRESSED_DB_BYTES
        ): Boolean {
            if (!gzFile.exists() || !gzFile.isFile) return false
            return runCatching {
                targetFile.parentFile?.mkdirs()
                GZIPInputStream(BufferedInputStream(FileInputStream(gzFile))).use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buf = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            total += read
                            if (total > maxUncompressedBytes) {
                                return@runCatching false
                            }
                            output.write(buf, 0, read)
                        }
                        total > 0L
                    }
                }
            }.getOrDefault(false)
        }

        /**
         * Parser JSON ligero sin dependencias externas para `puzzle_packs_manifest.json`.
         */
        @Suppress("UNCHECKED_CAST")
        fun parseManifestJson(rawJson: String): Result<PuzzlePackManifest> = runCatching {
            val root = MinimalJsonParser(rawJson).parseValue() as? Map<String, Any?>
                ?: error("Manifest JSON inválido: se esperaba un objeto raíz.")
            val version = root["version"]?.toString()?.ifBlank { "1.0.0" } ?: "1.0.0"
            val packsList = root["packs"] as? List<Any?>
                ?: error("Manifest JSON inválido: falta la lista 'packs'.")
            val entries = packsList.mapNotNull { item ->
                val obj = item as? Map<String, Any?> ?: return@mapNotNull null
                val id = obj["id"]?.toString()?.trim().orEmpty()
                val titleEs = obj["titleEs"]?.toString()?.trim().orEmpty()
                val descriptionEs = obj["descriptionEs"]?.toString()?.trim().orEmpty()
                val puzzleCount = (obj["puzzleCount"] as? Number)?.toInt() ?: 0
                val compressedBytes = (obj["compressedBytes"] as? Number)?.toLong() ?: 0L
                val sha256 = obj["sha256"]?.toString()?.trim().orEmpty()
                val downloadUrl = obj["downloadUrl"]?.toString()?.trim().orEmpty()
                val entryVersion = obj["version"]?.toString()?.trim()?.ifBlank { version } ?: version
                if (id.isEmpty() || downloadUrl.isEmpty()) return@mapNotNull null
                PuzzlePackManifestEntry(
                    id = id,
                    titleEs = titleEs.ifBlank { id },
                    descriptionEs = descriptionEs,
                    puzzleCount = puzzleCount.coerceAtLeast(0),
                    compressedBytes = compressedBytes.coerceAtLeast(0L),
                    sha256 = sha256,
                    downloadUrl = downloadUrl,
                    version = entryVersion
                )
            }
            PuzzlePackManifest(version = version, packs = entries)
        }
    }
}

private class MinimalJsonParser(private val src: String) {
    private var pos = 0

    fun parseValue(): Any? {
        skipWs()
        if (pos >= src.length) error("JSON inesperado: fin de texto")
        return when (src[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> consumeLiteral("true", true)
            'f' -> consumeLiteral("false", false)
            'n' -> consumeLiteral("null", null)
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        pos++ // '{'
        val map = LinkedHashMap<String, Any?>()
        skipWs()
        if (pos < src.length && src[pos] == '}') {
            pos++
            return map
        }
        while (true) {
            skipWs()
            if (pos >= src.length || src[pos] != '"') error("Se esperaba clave JSON en $pos")
            val key = parseString()
            skipWs()
            if (pos >= src.length || src[pos] != ':') error("Se esperaba ':' en $pos")
            pos++
            map[key] = parseValue()
            skipWs()
            if (pos >= src.length) error("Objeto JSON sin cerrar")
            when (src[pos]) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return map
                }
                else -> error("Carácter inesperado '${src[pos]}' en $pos")
            }
        }
    }

    private fun parseArray(): List<Any?> {
        pos++ // '['
        val list = ArrayList<Any?>()
        skipWs()
        if (pos < src.length && src[pos] == ']') {
            pos++
            return list
        }
        while (true) {
            list.add(parseValue())
            skipWs()
            if (pos >= src.length) error("Arreglo JSON sin cerrar")
            when (src[pos]) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return list
                }
                else -> error("Carácter inesperado '${src[pos]}' en $pos")
            }
        }
    }

    private fun parseString(): String {
        pos++ // '"'
        val sb = StringBuilder()
        while (pos < src.length) {
            val ch = src[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= src.length) error("Escape JSON incompleto")
                    val esc = src[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = src.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> error("Escape JSON inválido '\\$esc'")
                    }
                }
                else -> sb.append(ch)
            }
        }
        error("Cadena JSON sin cerrar")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (src[pos] == '-') pos++
        while (pos < src.length && src[pos] in '0'..'9') pos++
        var isDouble = false
        if (pos < src.length && src[pos] == '.') {
            isDouble = true
            pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
        }
        if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
            isDouble = true
            pos++
            if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
        }
        val token = src.substring(start, pos)
        return if (isDouble) token.toDouble() else token.toLong()
    }

    private fun consumeLiteral(lit: String, value: Any?): Any? {
        if (!src.startsWith(lit, pos)) error("Token JSON inválido en $pos")
        pos += lit.length
        return value
    }

    private fun skipWs() {
        while (pos < src.length && (src[pos] == ' ' || src[pos] == '\n' || src[pos] == '\r' || src[pos] == '\t')) {
            pos++
        }
    }
}
