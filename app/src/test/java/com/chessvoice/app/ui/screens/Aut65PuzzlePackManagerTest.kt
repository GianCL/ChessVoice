package com.chessvoice.app.ui.screens

import com.chessvoice.core.engine.PuzzlePackCatalog
import com.chessvoice.core.engine.PuzzlePackManager
import com.chessvoice.core.engine.PuzzlePackManifestEntry
import com.chessvoice.core.engine.PuzzlePackState
import com.chessvoice.core.engine.PuzzleStormEngine
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.zip.GZIPOutputStream

class Aut65PuzzlePackManagerTest {

    private fun gzipBytes(data: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(data) }
        return baos.toByteArray()
    }

    @Test
    fun catalogDefinesAllSixRequiredCategories() {
        val ids = PuzzlePackCatalog.fallbackManifest.packs.map { it.id }
        assertEquals(
            listOf(
                "storm_basic",
                "mates_patterns",
                "tactical_motifs",
                "endgames",
                "openings_tactics",
                "master_pack"
            ),
            ids
        )
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun parseManifestJsonHandlesValidAndMalformedPayloads() {
        val validJson = """
            {
              "version": "1.2.0",
              "packs": [
                {
                  "id": "storm_basic",
                  "titleEs": "Tormenta básica",
                  "descriptionEs": "Ejercicios rápidos de 2 a 4 jugadas.",
                  "puzzleCount": 25000,
                  "compressedBytes": 2048000,
                  "sha256": "abc123",
                  "downloadUrl": "https://example.com/storm_basic.db.gz",
                  "version": "1.2.0"
                }
              ]
            }
        """.trimIndent()
        val parsed = PuzzlePackManager.parseManifestJson(validJson)
        assertTrue(parsed.isSuccess)
        val manifest = parsed.getOrThrow()
        assertEquals("1.2.0", manifest.version)
        assertEquals(1, manifest.packs.size)
        assertEquals("storm_basic", manifest.packs.first().id)
        assertEquals(25000, manifest.packs.first().puzzleCount)
        assertEquals(2048000L, manifest.packs.first().compressedBytes)
        assertEquals("abc123", manifest.packs.first().sha256)

        assertTrue(PuzzlePackManager.parseManifestJson("{not-json").isFailure)
        assertTrue(PuzzlePackManager.parseManifestJson("""{"version":"1.0"}""").isFailure)
    }

    @Test
    fun offlineFallbackReturnsBuiltInManifestWithoutCrashing() {
        val tempDir = Files.createTempDirectory("puzzle_pack_offline").toFile()
        try {
            val mgr = PuzzlePackManager(
                baseDir = tempDir,
                manifestUrl = "http://127.0.0.1:1/unreachable-manifest.json",
                allowLoopbackHttpForTests = true
            )
            val result = mgr.fetchManifestOrFallback(connectTimeoutMs = 500, readTimeoutMs = 500)
            assertEquals(6, result.packs.size)
            assertEquals(PuzzlePackState.NotDownloaded, mgr.stateFor("storm_basic"))
            assertNull(mgr.resolveInstalledDbPath("storm_basic"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun downloadVerifiesSha256SupportsRangeResumeAndDeletesCleanly() {
        val tempDir = Files.createTempDirectory("puzzle_pack_dl").toFile()
        val fakeDbPayload = "SQLite format 3\u0000demo-pack-content-for-aut65".toByteArray(Charsets.UTF_8)
        val gzPayload = gzipBytes(fakeDbPayload)
        val expectedSha = File(tempDir, "tmp.gz").let { f ->
            f.writeBytes(gzPayload)
            val h = PuzzlePackManager.sha256Hex(f)
            f.delete()
            h
        }

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/storm_basic.db.gz") { ex ->
            val range = ex.requestHeaders.getFirst("Range")
            if (range != null && range.startsWith("bytes=")) {
                val start = range.removePrefix("bytes=").substringBefore("-").toIntOrNull() ?: 0
                val slice = gzPayload.copyOfRange(start, gzPayload.size)
                ex.responseHeaders.add("Content-Range", "bytes $start-${gzPayload.size - 1}/${gzPayload.size}")
                ex.sendResponseHeaders(206, slice.size.toLong())
                ex.responseBody.use { it.write(slice) }
            } else {
                ex.sendResponseHeaders(200, gzPayload.size.toLong())
                ex.responseBody.use { it.write(gzPayload) }
            }
        }
        server.start()
        try {
            val port = server.address.port
            val mgr = PuzzlePackManager(
                baseDir = tempDir,
                manifestUrl = "http://127.0.0.1:$port/manifest.json",
                allowLoopbackHttpForTests = true
            )

            // Sembrar descarga parcial para ejercitar reanudación Range
            val part = mgr.partGzFile("storm_basic")
            part.parentFile?.mkdirs()
            part.writeBytes(gzPayload.copyOfRange(0, gzPayload.size / 2))

            val entry = PuzzlePackManifestEntry(
                id = "storm_basic",
                titleEs = "Tormenta básica",
                descriptionEs = "Pack de prueba",
                puzzleCount = 10,
                compressedBytes = gzPayload.size.toLong(),
                sha256 = expectedSha,
                downloadUrl = "http://127.0.0.1:$port/storm_basic.db.gz",
                version = "1.0.0"
            )
            val state = mgr.downloadAndInstallSync(entry)
            assertTrue("Esperado Ready, obtenido $state", state is PuzzlePackState.Ready)
            assertTrue(mgr.isPackReady("storm_basic"))
            assertEquals(fakeDbPayload.toList(), File(mgr.resolveInstalledDbPath("storm_basic")!!).readBytes().toList())

            // Crear pack hermano para validar borrado aislado
            val siblingDb = mgr.dbFile("endgames")
            siblingDb.parentFile?.mkdirs()
            siblingDb.writeText("keep-me")
            mgr.verifiedMarkerFile("endgames").writeText("ok")
            mgr.refreshAllStates()

            // Borrar solo storm_basic
            assertTrue(mgr.deletePack("storm_basic"))
            assertEquals(PuzzlePackState.NotDownloaded, mgr.stateFor("storm_basic"))
            assertFalse(mgr.isPackReady("storm_basic"))
            assertTrue("El pack hermano endgames no debe eliminarse", siblingDb.exists())

            // Rechazar SHA-256 inválido
            val badEntry = entry.copy(sha256 = "0000000000000000000000000000000000000000000000000000000000000000")
            val badState = mgr.downloadAndInstallSync(badEntry)
            assertTrue(badState is PuzzlePackState.Error)
            assertFalse(mgr.isPackReady("storm_basic"))
        } finally {
            server.stop(0)
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun sqliteRowParserAcceptsLegalUciAndRejectsSanFallback() {
        val uciPuzzle = PuzzleStormEngine.parseSqliteRowToStormPuzzle(
            puzzleId = "lich_1",
            fen = "6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1",
            movesRaw = "e1e8",
            rating = 1050,
            themes = "mateIn1 backRankMate"
        )
        assertNotNull(uciPuzzle)
        assertEquals("e1e8", uciPuzzle!!.movesUci.first())

        val sanRejected = PuzzleStormEngine.parseSqliteRowToStormPuzzle(
            puzzleId = "local_san",
            fen = "6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1",
            movesRaw = "Re8#",
            rating = 1050,
            themes = "local_assets_pgn"
        )
        assertNull(sanRejected)
    }

    @Test
    fun gunzipRejectsCorruptedOrOversizedPayload() {
        val tempDir = Files.createTempDirectory("puzzle_pack_gz").toFile()
        try {
            val badGz = File(tempDir, "bad.db.gz").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
            val out = File(tempDir, "out.db")
            assertFalse(PuzzlePackManager.gunzipSafely(badGz, out))

            val bigGz = File(tempDir, "big.db.gz").apply { writeBytes(gzipBytes(ByteArray(4096) { 0x41 })) }
            assertFalse(PuzzlePackManager.gunzipSafely(bigGz, out, maxUncompressedBytes = 512L))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
