package com.chessvoice.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chessvoice.app.core.voice.VoicePipelineDiagnosticsLog
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.MoveResolution
import com.chessvoice.core.voice.AsrEngineId
import com.chessvoice.core.voice.AsrHypothesis
import com.chessvoice.core.voice.SpanishChessVoiceParser
import com.chessvoice.core.voice.VoiceUtteranceOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Aut12kVoiceDiagnosticsInstrumentedTest {

    @Test
    fun diagnosticsReportUsesAut12kHeaderAndWarnsOnMissingPermissions() {
        val log = VoicePipelineDiagnosticsLog()
        val txt = log.exportTxtReport(
            selectedEngine = AsrEngineId.VOSK_SMALL_ES,
            deviceSummary = "Xiaomi M2101K6G (Android 13)",
            permissionSummary = "mic=true notif=false batSinRestr=false",
            runtimeSummary = "salud=Audio real pcm=10",
            benchmarks = emptyList()
        )
        assertTrue("La cabecera debe decir AUT-12K: $txt", txt.contains("(AUT-12K)"))
        assertTrue("Debe incluir aviso cuando notif=false / batSinRestr=false", txt.contains("Aviso permisos:"))
        assertTrue(!txt.contains("(AUT-12I)"))

        val hyps = listOf(
            AsrHypothesis("tres", 0.35f),
            AsrHypothesis("e tres", 0.34f),
            AsrHypothesis("eh tres", 0.31f)
        )
        val out = SpanishChessVoiceParser.parseWithAlternatives(ChessBoard.initial(), hyps, 1)
        assertTrue(out is VoiceUtteranceOutcome.MoveAttempt)
        assertEquals("e2e3", ((out as VoiceUtteranceOutcome.MoveAttempt).resolution as MoveResolution.Resolved).move.toUci())
    }
}
