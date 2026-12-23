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
    fun `catalog keeps claude-high removes discarded voices and adds new free Spanish voices`() {
        val packs = NeuralVoiceCatalog.availablePacks
        assertEquals("El catálogo AUT-13D debe exponer 5 voces (claude-high + 4 nuevas)", 5, packs.size)
        val ids = packs.map { it.id }.toSet()
        // Voz base conservada
        assertTrue(ids.contains("es_MX-claude-high"))
        // 4 voces nuevas gratuitas y distintas
        assertTrue(ids.contains("es_ES-sharvard-medium-f"))
        assertTrue(ids.contains("es_ES-carlfm-x_low"))
        assertTrue(ids.contains("kokoro-int8-multi-lang-v1_0-em_alex"))
        assertTrue(ids.contains("supertonic-3-int8-es-f1"))

        // 4 voces descartadas de AUT-13C retiradas por completo
        val removedIds = listOf(
            "es_AR-daniela-high",
            "es_ES-davefx-medium",
            "es_MX-ald-medium",
            "kokoro-int8-multi-lang-v1_0-es"
        )
        for (removed in removedIds) {
            assertFalse("La voz descartada $removed no debe estar en el catálogo", ids.contains(removed))
            assertEquals("Preferencia persistida $removed debe caer a es_MX-claude-high", "es_MX-claude-high", NeuralVoiceCatalog.sanitizeVoiceId(removed))
            assertEquals("findById($removed) debe devolver es_MX-claude-high", "es_MX-claude-high", NeuralVoiceCatalog.findById(removed).id)
        }

        // Verificar que es_MX-claude-high conserva hash y configuración intactos
        assertEquals("f5eceb904655a60141037d957f21e6257efa93b8c8b7b818c0c57396217bcb1c", NeuralVoiceCatalog.ES_MX_CLAUDE_HIGH.expectedModelSha256)
        assertEquals(63_122_441L, NeuralVoiceCatalog.ES_MX_CLAUDE_HIGH.expectedModelBytes)

        packs.forEach { spec ->
            assertTrue(spec.modelUrl.startsWith("https://"))
            assertTrue(spec.expectedModelBytes > 10_000_000L)
            assertEquals(64, spec.expectedModelSha256.length)
            assertTrue(spec.styleAccentLabel.isNotBlank())
            when (spec.architecture) {
                NeuralTtsArchitecture.PIPER_VITS -> {
                    assertTrue(spec.tokensUrl.startsWith("https://"))
                    assertTrue(spec.espeakDataZipUrl.startsWith("https://"))
                    assertEquals(64, spec.expectedEspeakDataZipSha256.length)
                    assertTrue(spec.configUrl.startsWith("https://"))
                    assertTrue(spec.licenseLabel.contains("MIT", ignoreCase = true))
                }
                NeuralTtsArchitecture.KOKORO -> {
                    assertTrue(spec.tokensUrl.startsWith("https://"))
                    assertTrue(spec.espeakDataZipUrl.startsWith("https://"))
                    assertTrue(spec.voicesUrl.startsWith("https://"))
                    assertEquals(64, spec.expectedVoicesSha256.length)
                    assertEquals(29, spec.speakerId)
                    assertEquals("es", spec.languageTagForBackend)
                    assertTrue(spec.licenseLabel.contains("Apache-2.0", ignoreCase = true))
                }
                NeuralTtsArchitecture.SUPERTONIC -> {
                    assertEquals(6, spec.extraFiles.size)
                    spec.extraFiles.forEach { extra ->
                        assertTrue(extra.url.startsWith("https://"))
                        assertTrue(extra.expectedBytes > 0L)
                        assertEquals(64, extra.expectedSha256.length)
                    }
                    assertEquals(0, spec.speakerId)
                    assertEquals("es", spec.languageTagForBackend)
                    assertTrue(spec.licenseLabel.contains("MIT", ignoreCase = true))
                }
            }
        }
        assertEquals("es_MX-claude-high", NeuralVoiceCatalog.defaultPack.id)
    }

    @Test
    fun `neural engine falls back automatically and isolates cache and deletion per voiceId`() {
        val root = createTempDirectory("aut13c_multi").toFile()
        try {
            val payloadA = "modelo-piper-a".toByteArray(Charsets.UTF_8)
            val payloadB = "modelo-piper-b".toByteArray(Charsets.UTF_8)
            val specA = NeuralVoiceCatalog.ES_MX_CLAUDE_HIGH.copy(
                id = "voice_a",
                expectedModelBytes = payloadA.size.toLong(),
                expectedModelSha256 = sha256Hex(payloadA)
            )
            val specB = NeuralVoiceCatalog.ES_ES_SHARVARD_MEDIUM_F.copy(
                id = "voice_b",
                expectedModelBytes = payloadB.size.toLong(),
                expectedModelSha256 = sha256Hex(payloadB)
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
            val fa = cache.cacheFileFor("e cuatro", voiceId = "es_MX-claude-high")
            val fb = cache.cacheFileFor("e cuatro", voiceId = "es_ES-sharvard-medium-f")
            assertNotEquals("Las claves de caché deben diferir por voiceId", fa.name, fb.name)

            fa.apply { parentFile?.mkdirs(); writeBytes(ByteArray(120)) }
            fa.setLastModified(1_000L)
            fb.writeBytes(ByteArray(120))
            fb.setLastModified(2_000L)
            cache.enforceSizeLimit()
            assertNull("La entrada más antigua debe ser desalojada al superar 200 B", cache.getIfPresent("e cuatro", "es_MX-claude-high"))
            assertNotNull("La entrada más reciente debe conservarse", cache.getIfPresent("e cuatro", "es_ES-sharvard-medium-f"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
