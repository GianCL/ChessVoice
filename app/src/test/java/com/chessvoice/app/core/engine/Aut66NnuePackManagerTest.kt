package com.chessvoice.app.core.engine

import com.chessvoice.core.engine.NnuePackManager
import com.chessvoice.core.engine.NnuePackState
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files

class Aut66NnuePackManagerTest {

    @Test
    fun missingNnueReturnsNullAndNotDownloaded() {
        val dir = Files.createTempDirectory("nnue_missing").toFile()
        try {
            val mgr = NnuePackManager(nnueDir = dir)
            assertNull(mgr.getInstalledFileOrNull())
            assertFalse(mgr.isInstalled())
            assertEquals(NnuePackState.NotDownloaded, mgr.state.value)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun defaultSpecMatchesPublishedReleaseConstants() {
        assertEquals("nn-1a298aa575a0.nnue", NnuePackManager.DEFAULT_FILE_NAME)
        assertEquals(98_511_183L, NnuePackManager.DEFAULT_SIZE_BYTES)
        assertEquals(
            "1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2",
            NnuePackManager.DEFAULT_SHA256_HEX
        )
        assertTrue(NnuePackManager.DEFAULT_DOWNLOAD_URL.contains("/engine-nnue-v1/nn-1a298aa575a0.nnue"))
    }

    @Test
    fun downloadSupportsRangeResumeVerifiesSha256AndDeletesCleanly() {
        val dir = Files.createTempDirectory("nnue_dl").toFile()
        val payload = ByteArray(4096) { (it * 31 and 0xFF).toByte() }
        val tmpHash = File(dir, "tmp.bin").apply { writeBytes(payload) }
        val expectedSha = NnuePackManager.sha256Hex(tmpHash)
        tmpHash.delete()

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/test.nnue") { ex ->
            val range = ex.requestHeaders.getFirst("Range")
            if (range != null && range.startsWith("bytes=")) {
                val start = range.removePrefix("bytes=").substringBefore("-").toIntOrNull() ?: 0
                val slice = payload.copyOfRange(start, payload.size)
                ex.responseHeaders.add("Content-Range", "bytes $start-${payload.size - 1}/${payload.size}")
                ex.sendResponseHeaders(206, slice.size.toLong())
                ex.responseBody.use { it.write(slice) }
            } else {
                ex.sendResponseHeaders(200, payload.size.toLong())
                ex.responseBody.use { it.write(payload) }
            }
        }
        server.start()
        try {
            val port = server.address.port
            var callbacks = 0
            val mgr = NnuePackManager(
                nnueDir = dir,
                fileName = "test.nnue",
                expectedSizeBytes = payload.size.toLong(),
                expectedSha256Hex = expectedSha,
                downloadUrl = "http://127.0.0.1:$port/test.nnue",
                allowLoopbackHttpForTests = true
            ).also { it.onPackChanged = { callbacks++ } }

            // Simular descarga parcial para probar Range
            mgr.partFile.parentFile?.mkdirs()
            mgr.partFile.writeBytes(payload.copyOfRange(0, payload.size / 2))

            val ready = mgr.downloadAndInstallSync()
            assertTrue("Esperado Ready, obtenido $ready", ready is NnuePackState.Ready)
            assertNotNull(mgr.getInstalledFileOrNull())
            assertTrue(mgr.isInstalled())
            assertEquals(payload.toList(), mgr.targetFile.readBytes().toList())
            assertEquals(1, callbacks)

            // Borrado limpio
            assertTrue(mgr.deletePack())
            assertNull(mgr.getInstalledFileOrNull())
            assertFalse(mgr.isInstalled())
            assertEquals(NnuePackState.NotDownloaded, mgr.state.value)
            assertEquals(2, callbacks)

            // SHA-256 inválido se rechaza y borra .part
            val badMgr = NnuePackManager(
                nnueDir = dir,
                fileName = "bad.nnue",
                expectedSizeBytes = payload.size.toLong(),
                expectedSha256Hex = "0000000000000000000000000000000000000000000000000000000000000000",
                downloadUrl = "http://127.0.0.1:$port/test.nnue",
                allowLoopbackHttpForTests = true
            )
            val err = badMgr.downloadAndInstallSync()
            assertTrue(err is NnuePackState.Error)
            assertFalse(badMgr.partFile.exists())
            assertNull(badMgr.getInstalledFileOrNull())
        } finally {
            server.stop(0)
            dir.deleteRecursively()
        }
    }

    @Test
    fun rejectsNonHttpsUrlOutsideLoopbackTests() {
        val dir = Files.createTempDirectory("nnue_http").toFile()
        try {
            val mgr = NnuePackManager(
                nnueDir = dir,
                downloadUrl = "http://example.com/nn-test.nnue",
                allowLoopbackHttpForTests = false
            )
            val res = mgr.downloadAndInstallSync()
            assertTrue(res is NnuePackState.Error)
            assertNull(mgr.getInstalledFileOrNull())
        } finally {
            dir.deleteRecursively()
        }
    }
}
