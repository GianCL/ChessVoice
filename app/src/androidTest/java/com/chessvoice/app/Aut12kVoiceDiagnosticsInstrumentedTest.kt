package com.chessvoice.app

import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chessvoice.app.core.voice.VoicePipelineDiagnosticsLog
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.voice.AsrEngineId
import com.chessvoice.core.voice.AsrHypothesis
import com.chessvoice.core.voice.CalibrationSampleObservation
import com.chessvoice.core.voice.FileVoiceCalibrationProfileStore
import com.chessvoice.core.voice.HalfDuplexVoiceCoordinator
import com.chessvoice.core.voice.SpanishChessGrammar
import com.chessvoice.core.voice.SpanishChessVoiceParser
import com.chessvoice.core.voice.VoiceCalibrationProfile
import com.chessvoice.core.voice.VoiceFailureEntry
import com.chessvoice.core.voice.VoiceFailureKind
import com.chessvoice.core.voice.VoiceFailureReportLog
import com.chessvoice.core.voice.VoiceUtteranceOutcome
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vosk.Model
import org.vosk.Recognizer

@RunWith(AndroidJUnit4::class)
class Aut12kVoiceDiagnosticsInstrumentedTest {

    @Test
    fun diagnosticsReportUsesAut12mHeaderAndVoskGrammarCompilesFast() {
        val log = VoicePipelineDiagnosticsLog()
        val txt = log.exportTxtReport(
            selectedEngine = AsrEngineId.VOSK_SMALL_ES,
            deviceSummary = "Xiaomi M2101K6G (Android 13)",
            permissionSummary = "mic=true notif=false batSinRestr=false",
            runtimeSummary = "salud=Audio real pcm=10",
            benchmarks = emptyList()
        )
        assertTrue("La cabecera debe decir AUT-13D: $txt", txt.contains("(AUT-13D)"))
        assertTrue("Debe incluir aviso cuando notif=false / batSinRestr=false", txt.contains("Aviso permisos:"))
        assertTrue(!txt.contains("(AUT-12R)"))

        // Consenso N-best de columna g intacto
        val hyps = listOf(
            AsrHypothesis("cuatro", 0.34f),
            AsrHypothesis("ge cuatro", 0.34f),
            AsrHypothesis("je cuatro", 0.32f)
        )
        val out = SpanishChessVoiceParser.parseWithAlternatives(ChessBoard.initial(), hyps, 1)
        assertTrue(out is VoiceUtteranceOutcome.MoveAttempt)
        assertEquals("g2g4", ((out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())

        // Tamaño y latencia real de compilación de la gramática compacta Vosk (AUT-12M)
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val app = ctx.applicationContext as ChessVoiceApplication
        val voskDir = app.controller.voiceBridge.ensureVoskModelExtractedForLab()
        val grammar = SpanishChessGrammar.buildCompactRuntimeChessGrammarJson()
        val sizeBytes = grammar.toByteArray(Charsets.UTF_8).size
        val model = Model(voskDir.absolutePath)
        try {
            val t0 = SystemClock.elapsedRealtime()
            val rec = Recognizer(model, 16000.0f, grammar)
            val compileMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
            val tReset = SystemClock.elapsedRealtime()
            rec.reset()
            val resetMs = SystemClock.elapsedRealtime() - tReset
            Log.i("AUT12M_GRAMMAR", "GRAMMAR_BYTES=$sizeBytes COMPILE_MS=$compileMs RESET_MS=$resetMs")
            rec.close()
            assertTrue("Gramática compacta debe ser < 10 KB (actual: $sizeBytes B)", sizeBytes < 10_240)
            assertTrue("Compilación de gramática debe ser rápida (actual: $compileMs ms)", compileMs < 250L)
            val calGrammar = SpanishChessGrammar.buildIsolatedCalibrationGrammarJson()
            val tCal = SystemClock.elapsedRealtime()
            val calRec = Recognizer(model, 16000.0f, calGrammar)
            val calCompileMs = (SystemClock.elapsedRealtime() - tCal).coerceAtLeast(1L)
            Log.i("AUT12Q_CAL_GRAMMAR", "CAL_BYTES=${calGrammar.toByteArray(Charsets.UTF_8).size} COMPILE_MS=$calCompileMs")
            calRec.close()
            assertTrue("Gramática de calibración debe incluir 'ge', 'je', 'torre'", calGrammar.contains("\"ge\"") && calGrammar.contains("\"je\"") && calGrammar.contains("\"torre\""))
            assertTrue("Gramática de calibración debe ser ultraligera (< 512 B)", calGrammar.toByteArray(Charsets.UTF_8).size < 512)
        } finally {
            model.close()
        }

        // Persistencia real de VoiceFailureReportLog por partida en filesDir + cabecera (AUT-12P) + VoiceCalibrationProfile
        val tempFile = File(app.filesDir, "voice_failures_inst_test.tsv")
        val seqFile = File(app.filesDir, "voice_failures_inst_test.tsv.seq")
        val calFile = File(app.filesDir, "voice_cal_inst_test.tsv")
        try {
            val failLog = VoiceFailureReportLog(storageFile = tempFile, maxSessions = 100, persistAsync = false)
            failLog.clear()
            failLog.startNewSession()
            failLog.recordInCurrentSession(
                kind = VoiceFailureKind.REPEAT,
                modality = "Tablero físico",
                screenState = "Encendida",
                fen = ChessBoard.initial().toFen(),
                rawText = "ge cuatro",
                normalizedText = "ge cuatro",
                nBestSummary = "\"ge cuatro\"=0.44 | \"efe cuatro\"=0.41",
                rejectionReason = "brecha insuficiente",
                vadMs = 240L,
                decMs = 3L,
                totMs = 243L
            )
            val reloaded = VoiceFailureReportLog(storageFile = tempFile, maxSessions = 100, persistAsync = false)
            assertEquals(1, reloaded.count.value)
            val failTxt = reloaded.exportTxtReport(
                deviceSummary = "Android 17 Emulator",
                permissionSummary = "mic=true notif=true batSinRestr=true",
                runtimeSummary = "salud=Audio real",
                onlyLastSession = true
            )
            assertTrue(failTxt.contains("REPORTE DE FALLOS DE VOZ (AUT-13D)"))
            assertTrue(failTxt.contains("PARTIDA 1 [AUT-13D]"))
            assertTrue(failTxt.contains("ge cuatro"))
            reloaded.clear()
            assertEquals(0, reloaded.count.value)

            val calStore = FileVoiceCalibrationProfileStore(calFile)
            val profile = VoiceCalibrationProfile.buildFromObservations(
                listOf(
                    CalibrationSampleObservation("de", listOf(AsrHypothesis("be", 0.65f)), -38f),
                    CalibrationSampleObservation("de", listOf(AsrHypothesis("be", 0.55f)), -40f)
                )
            )
            calStore.save(profile)
            val calReloaded = calStore.load()
            assertTrue(calReloaded.isCalibrated)

            // AUT-13B/14: verificar carga nativa real de sherpa-onnx (libsherpa-onnx-jni.so) sin UnsatisfiedLinkError
            val sherpaLoaded = com.chessvoice.app.core.voice.SherpaOnnxNeuralSynthesizerBackend.isNativeLibraryAvailable()
            Log.i("AUT13B_SHERPA", "NATIVE_LOADED=$sherpaLoaded")
            assertTrue("libsherpa-onnx-jni.so debe cargar sin UnsatisfiedLinkError", sherpaLoaded)

            // AUT-14: verificar guía offline real desde SQLite `repertoires_v1.db` rev 2
            val repo = com.chessvoice.app.core.personalities.AndroidSqliteOpeningRepository(app)
            val guides = repo.loadOpeningGuide()
            Log.i("AUT14_REPERTOIRES", "GUIDE_COUNT=${guides.size}")
            assertTrue("repertoires_v1.db debe exponer al menos 16 guías (actual: ${guides.size})", guides.size >= 16)
            assertTrue(guides.any { it.nameEs.contains("Italiana") })
            assertTrue(guides.any { it.nameEs.contains("Londres") })
            repo.close()
            assertEquals("de", calReloaded.resolveConfusableFileAlias("be"))
            calStore.reset()
            assertTrue(!calStore.load().isCalibrated)
        } finally {
            if (tempFile.exists()) tempFile.delete()
            if (seqFile.exists()) seqFile.delete()
            if (calFile.exists()) calFile.delete()
        }

        // Recurso corto sintetizado voice_repeat_cue.wav + carga REAL en SoundPool + guardia half-duplex (AUT-12N)
        val rawRes = app.resources.openRawResource(R.raw.voice_repeat_cue).use { it.readBytes() }
        assertTrue("voice_repeat_cue.wav debe ser ligero (> 0 B y < 10 KB), actual=${rawRes.size}", rawRes.size in 1..10_240)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(attrs).build()
        try {
            val latch = CountDownLatch(1)
            var loadedStatus = -1
            pool.setOnLoadCompleteListener { _, _, status ->
                loadedStatus = status
                latch.countDown()
            }
            val sampleId = pool.load(app, R.raw.voice_repeat_cue, 1)
            assertTrue("SoundPool.load debe devolver sampleId > 0", sampleId > 0)
            assertTrue("SoundPool debe cargar voice_repeat_cue.wav en < 3 s", latch.await(3, TimeUnit.SECONDS))
            assertEquals("SoundPool debe cargar voice_repeat_cue.wav sin error (status=0)", 0, loadedStatus)

            // AUT-12R: verificar también earcon ascendente de «listo para hablar» (120 ms, < 5 KB)
            val readyBytes = app.resources.openRawResource(R.raw.voice_listen_ready_cue).use { it.readBytes() }
            assertTrue("voice_listen_ready_cue.wav debe pesar < 5 KB (actual=${readyBytes.size})", readyBytes.size in 1..5_120)
            val readyLatch = CountDownLatch(1)
            var readyStatus = -1
            pool.setOnLoadCompleteListener { _, _, status ->
                readyStatus = status
                readyLatch.countDown()
            }
            val readyId = pool.load(app, R.raw.voice_listen_ready_cue, 1)
            assertTrue("SoundPool.load debe devolver readyId > 0", readyId > 0)
            assertTrue("SoundPool debe cargar voice_listen_ready_cue.wav en < 3 s", readyLatch.await(3, TimeUnit.SECONDS))
            assertEquals("SoundPool debe cargar voice_listen_ready_cue.wav sin error (status=0)", 0, readyStatus)
        } finally {
            pool.release()
        }

        var fakeNow = 10_000L
        val coord = HalfDuplexVoiceCoordinator(echoGuardMs = 280L, nowMsProvider = { fakeNow })
        coord.onSoundEffectPlayed(180L)
        assertTrue("Guardia half-duplex debe activarse durante el earcon de 180 ms", coord.isSoundEffectGuardActive())
        fakeNow += 249L
        assertTrue("Guardia debe cubrir duración + margen (250 ms)", coord.isSoundEffectGuardActive())
        fakeNow += 1L
        assertTrue("Guardia debe liberarse automáticamente tras 250 ms", !coord.isSoundEffectGuardActive())
    }
}
