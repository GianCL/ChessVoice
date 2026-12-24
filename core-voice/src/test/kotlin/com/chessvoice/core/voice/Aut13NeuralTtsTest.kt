package com.chessvoice.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
    fun `catalog keeps only supertonic-3-int8-es-f1 and redirects removed voices cleanly`() {
        val packs = NeuralVoiceCatalog.availablePacks
        assertEquals("El catálogo AUT-13E debe exponer únicamente Supertonic 3 F1", 1, packs.size)
        val spec = packs.single()
        assertEquals("supertonic-3-int8-es-f1", spec.id)
        assertEquals("supertonic-3-int8-es-f1", NeuralVoiceCatalog.defaultPack.id)
        assertEquals(NeuralTtsArchitecture.SUPERTONIC, spec.architecture)
        assertEquals(44_100, spec.sampleRateHz)
        assertEquals(0, spec.speakerId)
        assertEquals("es", spec.languageTagForBackend)
        assertTrue(spec.licenseLabel.contains("MIT", ignoreCase = true))
        assertTrue(spec.modelUrl.startsWith("https://"))
        assertTrue(spec.expectedModelBytes > 10_000_000L)
        assertEquals(64, spec.expectedModelSha256.length)
        assertEquals(6, spec.extraFiles.size)
        spec.extraFiles.forEach { extra ->
            assertTrue(extra.url.startsWith("https://"))
            assertTrue(extra.expectedBytes > 0L)
            assertEquals(64, extra.expectedSha256.length)
        }

        // Las 4 voces retiradas en AUT-13E + las 4 de AUT-13C deben redirigir a Supertonic 3 F1
        val removedIds = listOf(
            "es_MX-claude-high",
            "es_ES-sharvard-medium-f",
            "es_ES-carlfm-x_low",
            "kokoro-int8-multi-lang-v1_0-em_alex",
            "es_AR-daniela-high",
            "es_ES-davefx-medium",
            "es_MX-ald-medium",
            "kokoro-int8-multi-lang-v1_0-es"
        )
        for (removed in removedIds) {
            assertEquals("Preferencia persistida $removed debe redirigir a supertonic-3-int8-es-f1", "supertonic-3-int8-es-f1", NeuralVoiceCatalog.sanitizeVoiceId(removed))
            assertEquals("findById($removed) debe devolver supertonic-3-int8-es-f1", "supertonic-3-int8-es-f1", NeuralVoiceCatalog.findById(removed).id)
        }
    }

    @Test
    fun `neural engine falls back automatically and isolates cache and deletion per voiceId`() {
        val root = createTempDirectory("aut13c_multi").toFile()
        try {
            val payloadA = "modelo-piper-a".toByteArray(Charsets.UTF_8)
            val payloadB = "modelo-piper-b".toByteArray(Charsets.UTF_8)
            val specA = NeuralVoiceCatalog.SUPERTONIC_3_INT8_ES_F1.copy(
                id = "voice_a",
                expectedModelBytes = payloadA.size.toLong(),
                expectedModelSha256 = sha256Hex(payloadA),
                extraFiles = emptyList()
            )
            val specB = NeuralVoiceCatalog.SUPERTONIC_3_INT8_ES_F1.copy(
                id = "voice_b",
                expectedModelBytes = payloadB.size.toLong(),
                expectedModelSha256 = sha256Hex(payloadB),
                extraFiles = emptyList()
            )
            val mgrA = NeuralVoicePackManager(File(root, specA.id), specA)
            val mgrB = NeuralVoicePackManager(File(root, specB.id), specB)
            val fallback = FakeSynthesizer("android-tts")
            val neural = NeuralOfflineTtsEngine(mgrA, fallback)

            // 1) Sin paquete -> fallback inmediato
            assertTrue(mgrA.state.value is NeuralVoicePackState.NotDownloaded)
            assertTrue(neural.speak("e cuatro", true, {}, {}))
            assertEquals(1, fallback.speakCalls)

            // 2) Instalar ambos paquetes independientes en carpetas separadas
            for ((mgr, payload) in listOf(mgrA to payloadA, mgrB to payloadB)) {
                mgr.baseDir.mkdirs()
                mgr.configFile.writeText("{}", Charsets.UTF_8)
                mgr.tokensFile.writeText("a 0\n", Charsets.UTF_8)
                mgr.espeakDataDir.mkdirs()
                File(mgr.espeakDataDir, "phondata").writeBytes(ByteArray(16))
                mgr.modelFile.writeBytes(payload)
                assertTrue(mgr.verifyAndCommitLocalFiles())
                assertTrue(mgr.state.value is NeuralVoicePackState.Ready)
            }

            // 3) Verificar backend mock + aislamiento estricto de caché por voiceId
            var synthCalls = 0
            var cachedCalls = 0
            val seenVoiceIds = mutableListOf<String>()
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
                    dataDirPath: String,
                    voiceId: String,
                    architecture: NeuralTtsArchitecture,
                    speakerId: Int,
                    voicesPath: String,
                    lang: String
                ): Boolean {
                    synthCalls++
                    seenVoiceIds.add(voiceId)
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

            val phrase = "e cuatro"
            assertTrue(neural.speakWithPack(mgrA, phrase, true, {}, {}))
            assertEquals(1, synthCalls)
            assertEquals(0, cachedCalls)
            // Segunda llamada a la MISMA voz A -> caché hit
            assertTrue(neural.speakWithPack(mgrA, phrase, true, {}, {}))
            assertEquals(1, synthCalls)
            assertEquals(1, cachedCalls)
            // Llamada con voz B -> NO reutiliza caché de voz A, vuelve a sintetizar
            assertTrue(neural.speakWithPack(mgrB, phrase, true, {}, {}))
            assertEquals(2, synthCalls)
            assertEquals(1, cachedCalls)
            assertEquals(listOf("voice_a", "voice_b"), seenVoiceIds)

            // 4) Eliminar SOLO voz A -> voz B sigue intacta y Ready
            mgrA.deletePack()
            assertTrue(mgrA.state.value is NeuralVoicePackState.NotDownloaded)
            assertFalse(mgrA.baseDir.exists())
            assertTrue("Voz B debe seguir intacta tras borrar voz A", mgrB.refreshState() is NeuralVoicePackState.Ready)
            assertTrue(mgrB.modelFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `short chess phrase cache isolates keys by voiceId and enforces size cap`() {
        val dir = createTempDirectory("aut13c_cache").toFile()
        try {
            val cache = ShortChessPhraseCache(dir, maxBytes = 200L)
            assertTrue(cache.isFrequentChessPhrase("tu turno"))
            assertTrue(cache.isFrequentChessPhrase("jaque"))
            assertTrue(cache.isFrequentChessPhrase("jaque mate"))
            assertTrue(cache.isFrequentChessPhrase("enroque corto"))
            assertTrue(cache.isFrequentChessPhrase("enroque largo"))
            assertTrue(cache.isFrequentChessPhrase("captura"))
            val fa = cache.cacheFileFor("e cuatro", voiceId = "supertonic-3-int8-es-f1")
            val fb = cache.cacheFileFor("e cuatro", voiceId = "legacy-voice")
            assertNotEquals("Las claves de caché deben diferir por voiceId", fa.name, fb.name)

            fa.apply { parentFile?.mkdirs(); writeBytes(ByteArray(120)) }
            fa.setLastModified(1_000L)
            fb.writeBytes(ByteArray(120))
            fb.setLastModified(2_000L)
            cache.enforceSizeLimit()
            assertNull("La entrada más antigua debe ser desalojada al superar 200 B", cache.getIfPresent("e cuatro", "supertonic-3-int8-es-f1"))
            assertNotNull("La entrada más reciente debe conservarse", cache.getIfPresent("e cuatro", "legacy-voice"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
