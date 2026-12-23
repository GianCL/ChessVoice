package com.chessvoice.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import kotlin.io.path.createTempDirectory

class Aut13NeuralTtsTest {

    private class FakeSynthesizer(override val backendId: String) : ReinaSpeechEngine {
        override val engineMode: ReinaSpeechEngineMode = ReinaSpeechEngineMode.ANDROID_SYSTEM_TTS
        override val displayName: String = "Fake $backendId"
        override val isReady: Boolean = true
        override val isOfflineAvailable: Boolean = true
        override val supportsNeuralVoice: Boolean = false
        override val availableSpanishVoices: List<String> = listOf("es-MX-fake")
        var lastSpoken: String = ""
        var speakCalls: Int = 0
        override fun configure(speechRate: Float, pitch: Float, preferredVoiceName: String?, preferredLocaleTag: String) {}
        override fun speak(text: String, flushQueue: Boolean, onUtteranceStarted: () -> Unit, onUtteranceFinished: () -> Unit): Boolean {
            lastSpoken = text
            speakCalls++
            onUtteranceStarted()
            onUtteranceFinished()
            return true
        }
        override fun stop() {}
        override fun shutdown() {}
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun `catalog entries are free open-license Spanish voices with valid SHA-256`() {
        assertTrue(NeuralVoiceCatalog.availablePacks.isNotEmpty())
        NeuralVoiceCatalog.availablePacks.forEach { spec ->
            assertTrue(spec.modelUrl.startsWith("https://"))
            assertTrue(spec.configUrl.startsWith("https://"))
            assertTrue(spec.tokensUrl.startsWith("https://"))
            assertTrue(spec.espeakDataZipUrl.startsWith("https://"))
            assertTrue(spec.expectedModelBytes > 10_000_000L)
            assertTrue(spec.expectedEspeakDataZipBytes > 1_000_000L)
            assertEquals(64, spec.expectedModelSha256.length)
            assertEquals(64, spec.expectedEspeakDataZipSha256.length)
            assertTrue(spec.licenseLabel.contains("MIT", ignoreCase = true))
        }
        assertEquals("es_MX-claude-high", NeuralVoiceCatalog.defaultPack.id)
    }

    @Test
    fun `neural engine falls back automatically to Android TTS when pack missing or hash fails`() {
        val dir = createTempDirectory("aut13_pack").toFile()
        try {
            val payload = "modelo-piper-prueba".toByteArray(Charsets.UTF_8)
            val validHash = sha256Hex(payload)
            val spec = NeuralVoiceCatalog.ES_MX_CLAUDE_HIGH.copy(
                id = "test-voice",
                expectedModelBytes = payload.size.toLong(),
                expectedModelSha256 = validHash
            )
            val manager = NeuralVoicePackManager(dir, spec)
            val fallback = FakeSynthesizer("android-tts")
            val neural = NeuralOfflineTtsEngine(manager, fallback)

            // 1) Sin paquete descargado -> fallback inmediato a Android TTS
            assertTrue(manager.state.value is NeuralVoicePackState.NotDownloaded)
            assertFalse(neural.isNeuralRuntimeActive)
            assertTrue(neural.speak("e cuatro", true, {}, {}))
            assertEquals(1, fallback.speakCalls)
            assertEquals("e cuatro", fallback.lastSpoken)

            // 2) Archivo corrupto -> verifyAndCommitLocalFiles() rechaza SHA-256, limpia y mantiene fallback
            dir.mkdirs()
            manager.configFile.writeText("{}", Charsets.UTF_8)
            manager.modelFile.writeBytes("corrupto".toByteArray(Charsets.UTF_8))
            assertFalse(manager.verifyAndCommitLocalFiles())
            assertTrue(manager.state.value is NeuralVoicePackState.Error)
            assertFalse("Debe borrar el archivo corrupto", manager.modelFile.exists())
            assertTrue(neural.speak("jaque", true, {}, {}))
            assertEquals(2, fallback.speakCalls)

            // 3) Archivo válido con SHA-256 correcto + tokens + espeak-ng-data -> estado Ready;
            //    sin runtime nativo sigue respaldando sin error
            manager.configFile.writeText("{}", Charsets.UTF_8)
            manager.tokensFile.writeText("a 0\n", Charsets.UTF_8)
            manager.espeakDataDir.mkdirs()
            File(manager.espeakDataDir, "phondata").writeBytes(ByteArray(16))
            manager.modelFile.writeBytes(payload)
            assertTrue(manager.verifyAndCommitLocalFiles())
            assertTrue(manager.state.value is NeuralVoicePackState.Ready)
            assertTrue(neural.speak("enroque corto", true, {}, {}))
            assertEquals(3, fallback.speakCalls)

            // 3b) Con backend nativo conectado -> sintetiza, guarda caché y en 2da llamada reproduce caché
            var synthCalls = 0
            var cachedCalls = 0
            var lastTokensPath = ""
            var lastDataDir = ""
            val mockBackend = object : NeuralAudioSynthesizerBackend {
                override val backendId: String = "mock-sherpa"
                override val isReady: Boolean = true
                override fun synthesizeAndPlay(
                    text: String,
                    modelPath: String,
                    configPath: String,
                    speechRate: Float,
                    cachedWavTarget: File?,
                    onUtteranceStarted: () -> Unit,
                    onUtteranceFinished: () -> Unit,
                    tokensPath: String,
                    dataDirPath: String
                ): Boolean {
                    synthCalls++
                    lastTokensPath = tokensPath
                    lastDataDir = dataDirPath
                    cachedWavTarget?.apply {
                        parentFile?.mkdirs()
                        writeBytes(ByteArray(128))
                    }
                    onUtteranceStarted()
                    onUtteranceFinished()
                    return true
                }
                override fun playCachedWav(wavFile: File, onUtteranceStarted: () -> Unit, onUtteranceFinished: () -> Unit): Boolean {
                    cachedCalls++
                    onUtteranceStarted()
                    onUtteranceFinished()
                    return true
                }
                override fun stop() {}
                override fun shutdown() {}
            }
            neural.attachBackend(mockBackend)
            assertTrue(neural.isNeuralRuntimeActive)
            assertTrue(neural.speak("e cuatro", true, {}, {}))
            assertEquals(1, synthCalls)
            assertEquals(0, cachedCalls)
            assertEquals(3, fallback.speakCalls)
            assertEquals(manager.tokensFile.absolutePath, lastTokensPath)
            assertEquals(manager.espeakDataDir.absolutePath, lastDataDir)
            assertTrue(neural.speak("e cuatro", true, {}, {}))
            assertEquals(1, synthCalls)
            assertEquals(1, cachedCalls)

            // 4) Eliminar paquete -> borra archivos, tokens, espeak-ng-data y caché limpiamente -> NotDownloaded
            val cache = ShortChessPhraseCache(manager.cacheDir)
            cache.cacheFileFor("tu turno").apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(128))
            }
            assertNotNull(cache.getIfPresent("tu turno"))
            manager.deletePack()
            assertTrue(manager.state.value is NeuralVoicePackState.NotDownloaded)
            assertFalse(manager.modelFile.exists())
            assertFalse(manager.tokensFile.exists())
            assertFalse(manager.espeakDataDir.exists())
            assertNull(cache.getIfPresent("tu turno"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `short chess phrase cache detects frequent phrases and enforces size cap`() {
        val dir = createTempDirectory("aut13_cache").toFile()
        try {
            val cache = ShortChessPhraseCache(dir, maxBytes = 200L)
            assertTrue(cache.isFrequentChessPhrase("e cuatro"))
            assertTrue(cache.isFrequentChessPhrase("jaque"))
            assertTrue(cache.isFrequentChessPhrase("enroque corto"))
            assertTrue(cache.isFrequentChessPhrase("tu turno"))

            val f1 = cache.cacheFileFor("e cuatro").apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(120))
                setLastModified(1_000L)
            }
            val f2 = cache.cacheFileFor("jaque").apply {
                writeBytes(ByteArray(120))
                setLastModified(2_000L)
            }
            cache.enforceSizeLimit()
            assertFalse("La entrada más antigua debió eliminarse por tope", f1.exists())
            assertTrue("La entrada reciente debe conservarse", f2.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
