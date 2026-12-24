package com.chessvoice.app.core.voice

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.chessvoice.core.voice.ChessVoiceSynthesizer
import com.chessvoice.core.voice.ReinaSpeechEngine
import com.chessvoice.core.voice.ReinaSpeechEngineMode
import com.chessvoice.core.voice.ReinaVoiceReadinessSpec
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Implementación activa de [ChessVoiceSynthesizer] sobre Android System TTS offline.
 * Prioriza español latinoamericano (`es-419`, `es-MX`, `es-US`, `es-CO`, `es-AR`) sin conexión
 * y mantiene `es-ES` como respaldo automático.
 *
 * Soporta cola encadenada (`QUEUE_ADD` cuando `flushQueue = false`) para anunciar primero la
 * jugada del usuario y luego la respuesta del rival sin cortes.
 */
class AndroidSystemTtsSynthesizer(
    context: Context,
    eagerInit: Boolean = false,
    private val onReadyStateChanged: (ready: Boolean, offlineAvailable: Boolean, voices: List<String>) -> Unit = { _, _, _ -> }
) : ReinaSpeechEngine {

    override val engineMode: ReinaSpeechEngineMode = ReinaSpeechEngineMode.ANDROID_SYSTEM_TTS
    override val backendId: String = "android-system-tts"
    override val displayName: String = "TTS local Android (respaldo activo)"
    override val supportsNeuralVoice: Boolean = false

    @Volatile
    override var isReady: Boolean = false
        private set

    @Volatile
    override var isOfflineAvailable: Boolean = false
        private set

    @Volatile
    override var availableSpanishVoices: List<String> = emptyList()
        private set

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    @Volatile
    private var initStarted = false

    private var speechRate: Float = 1.0f
    private var pitch: Float = 1.0f
    private var preferredVoiceName: String? = null
    private var preferredLocaleTag: String = ReinaVoiceReadinessSpec.PREFERRED_LOCALE_TAG
    private var isShutdown = false

    private val callbacks = ConcurrentHashMap<String, Pair<() -> Unit, () -> Unit>>()

    init {
        if (eagerInit) {
            ensureInitialized()
        }
    }

    @Synchronized
    fun ensureInitialized() {
        if (isShutdown || initStarted) return
        initStarted = true
        tts = TextToSpeech(appContext) { status ->
            if (isShutdown) return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                selectBestSpanishLocale(engine, preferredLocaleTag)
                engine.setSpeechRate(speechRate)
                engine.setPitch(pitch)

                val allSpanishVoices = runCatching {
                    engine.voices
                        ?.filter { it.locale?.language?.equals("es", ignoreCase = true) == true }
                        ?.sortedWith(
                            compareBy<android.speech.tts.Voice> { it.isNetworkConnectionRequired }
                                .thenByDescending { isLatAmSpanishLocale(it.locale) }
                                .thenBy { it.name }
                        )
                        .orEmpty()
                }.getOrDefault(emptyList())

                val offlineVoice = allSpanishVoices.firstOrNull { !it.isNetworkConnectionRequired }
                if (preferredVoiceName == null && offlineVoice != null) {
                    runCatching { engine.voice = offlineVoice }
                }
                val names = allSpanishVoices.map { it.name }
                applyPreferredVoice(engine)

                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val cb = utteranceId?.let { callbacks[it]?.first }
                        mainHandler.post { if (!isShutdown) cb?.invoke() }
                    }

                    override fun onDone(utteranceId: String?) {
                        val cb = utteranceId?.let { callbacks.remove(it)?.second }
                        mainHandler.post { if (!isShutdown) cb?.invoke() }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        val cb = utteranceId?.let { callbacks.remove(it)?.second }
                        mainHandler.post { if (!isShutdown) cb?.invoke() }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        val cb = utteranceId?.let { callbacks.remove(it)?.second }
                        mainHandler.post { if (!isShutdown) cb?.invoke() }
                    }
                })

                isReady = true
                isOfflineAvailable = offlineVoice != null
                availableSpanishVoices = names
                mainHandler.post {
                    if (!isShutdown) onReadyStateChanged(true, offlineVoice != null, names)
                }
            } else {
                isReady = false
                mainHandler.post {
                    if (!isShutdown) onReadyStateChanged(false, false, emptyList())
                }
            }
        }
    }

    override fun configure(
        speechRate: Float,
        pitch: Float,
        preferredVoiceName: String?,
        preferredLocaleTag: String
    ) {
        this.speechRate = speechRate.coerceIn(0.6f, 1.6f)
        this.pitch = pitch.coerceIn(0.75f, 1.3f)
        this.preferredVoiceName = preferredVoiceName
        this.preferredLocaleTag = preferredLocaleTag
        tts?.let { engine ->
            engine.setSpeechRate(this.speechRate)
            engine.setPitch(this.pitch)
            applyPreferredVoice(engine)
        }
    }

    override fun speak(
        text: String,
        flushQueue: Boolean,
        onUtteranceStarted: () -> Unit,
        onUtteranceFinished: () -> Unit
    ): Boolean {
        if (isShutdown || text.isBlank()) return false
        if (!initStarted) {
            ensureInitialized()
        }
        if (!isReady) return false
        val engine = tts ?: return false
        if (flushQueue) {
            callbacks.clear()
        }
        val utteranceId = "cv_${UUID.randomUUID()}"
        callbacks[utteranceId] = onUtteranceStarted to onUtteranceFinished
        val mode = if (flushQueue) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val res = engine.speak(text, mode, Bundle(), utteranceId)
        if (res != TextToSpeech.SUCCESS) {
            callbacks.remove(utteranceId)
            return false
        }
        return true
    }

    override fun stop() {
        callbacks.clear()
        runCatching { tts?.stop() }
    }

    override fun shutdown() {
        isShutdown = true
        callbacks.clear()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
    }

    private fun applyPreferredVoice(engine: TextToSpeech) {
        val target = preferredVoiceName ?: return
        runCatching {
            val match = engine.voices?.firstOrNull { it.name == target }
            if (match != null) engine.voice = match
        }
    }

    private fun selectBestSpanishLocale(engine: TextToSpeech, preferredTag: String) {
        val candidates = listOf(
            Locale.forLanguageTag(preferredTag),
            Locale.forLanguageTag("es-MX"),
            Locale.forLanguageTag("es-US"),
            Locale.forLanguageTag("es-ES"),
            Locale.forLanguageTag("es")
        )
        for (loc in candidates) {
            val res = runCatching { engine.setLanguage(loc) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                return
            }
        }
    }

    private fun isLatAmSpanishLocale(locale: Locale?): Boolean {
        val country = locale?.country?.uppercase(Locale.ROOT) ?: return false
        return country in setOf("419", "MX", "US", "CO", "AR", "CL", "PE", "EC", "VE", "UY", "CR", "PA")
    }
}

/**
 * Adaptador compuesto preparado para la futura asistente neuronal «Reina» (Supertonic 3 · voz Sarah).
 *
 * En AUT-CHESSVOICE-12 no integra pesos neuronales pesados: delega al respaldo [fallbackSynthesizer]
 * (Android TTS offline) y expone el punto exacto de conexión `attachNeuralSynthesizer(...)` para
 * montar el paquete descargable opcional de Supertonic 3 en AUT-13 con conmutación segura.
 */
class ReinaReadyVoiceSynthesizer(
    private val fallbackSynthesizer: ChessVoiceSynthesizer,
    @Volatile private var neuralSynthesizer: ChessVoiceSynthesizer? = null
) : ChessVoiceSynthesizer {

    val isReinaPackActive: Boolean
        get() = neuralSynthesizer?.isReady == true

    override val backendId: String
        get() = if (isReinaPackActive) neuralSynthesizer!!.backendId else fallbackSynthesizer.backendId

    override val displayName: String
        get() = if (isReinaPackActive) {
            "${ReinaVoiceReadinessSpec.ASSISTANT_COMMERCIAL_NAME} (${neuralSynthesizer!!.displayName})"
        } else {
            "${fallbackSynthesizer.displayName} · Reina lista para paquete opcional"
        }

    override val isReady: Boolean
        get() = isReinaPackActive || fallbackSynthesizer.isReady

    override val isOfflineAvailable: Boolean
        get() = isReinaPackActive || fallbackSynthesizer.isOfflineAvailable

    override val supportsNeuralVoice: Boolean
        get() = isReinaPackActive

    override val availableSpanishVoices: List<String>
        get() = fallbackSynthesizer.availableSpanishVoices

    fun attachNeuralSynthesizer(neural: ChessVoiceSynthesizer?) {
        neuralSynthesizer = neural
    }

    override fun configure(
        speechRate: Float,
        pitch: Float,
        preferredVoiceName: String?,
        preferredLocaleTag: String
    ) {
        neuralSynthesizer?.configure(speechRate, pitch, preferredVoiceName, preferredLocaleTag)
        fallbackSynthesizer.configure(speechRate, pitch, preferredVoiceName, preferredLocaleTag)
    }

    override fun speak(
        text: String,
        flushQueue: Boolean,
        onUtteranceStarted: () -> Unit,
        onUtteranceFinished: () -> Unit
    ): Boolean {
        val neural = neuralSynthesizer
        if (neural != null && neural.isReady) {
            val ok = runCatching {
                neural.speak(text, flushQueue, onUtteranceStarted, onUtteranceFinished)
            }.getOrDefault(false)
            if (ok) return true
        }
        return fallbackSynthesizer.speak(text, flushQueue, onUtteranceStarted, onUtteranceFinished)
    }

    override fun stop() {
        neuralSynthesizer?.stop()
        fallbackSynthesizer.stop()
    }

    override fun shutdown() {
        neuralSynthesizer?.shutdown()
        fallbackSynthesizer.shutdown()
    }
}
