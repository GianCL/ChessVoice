package com.chessvoice.core.voice

import java.text.Normalizer
import java.util.Locale

/**
 * Comandos universales de control de partida por voz (`AUT-31`), compartidos entre
 * IA/motor, tablero físico, a ciegas, local y 2 jugadores.
 */
enum class VoiceGameCommand {
    NONE,
    RESIGN,
    REMATCH,
    CONFIRM_RESIGN,
    CANCEL_RESIGN
}

/**
 * Parser estricto de `Abandonar` y `Revancha` con guardas anti-falso positivo frente a
 * notación o frases de jugadas de ajedrez.
 */
object VoiceGameControlParser {
    private val RESIGN_PHRASES = setOf(
        "abandono",
        "me rindo",
        "me rindo ya",
        "abandonar",
        "abandonar partida",
        "abandonar la partida",
        "rendirse",
        "quiero abandonar",
        "quiero rendirme",
        "me doy por vencido",
        "me doy por vencida",
        "doy por perdida",
        "doy por perdida la partida"
    )

    private val REMATCH_PHRASES = setOf(
        "revancha",
        "jugar revancha",
        "quiero revancha",
        "pedir revancha",
        "otra revancha",
        "aceptar revancha",
        "acepto revancha",
        "acepto la revancha",
        "otra partida",
        "volver a jugar"
    )

    private val CONFIRM_RESIGN_PHRASES = setOf(
        "si",
        "si abandono",
        "si abandonar",
        "confirmar",
        "confirmo",
        "confirmar abandono",
        "acepto",
        "seguro",
        "adelante"
    )

    private val CANCEL_RESIGN_PHRASES = setOf(
        "no",
        "cancelar",
        "continuar",
        "seguir jugando",
        "seguir",
        "mejor no",
        "volver"
    )

    private val CHESS_MOVE_TOKEN_REGEX = Regex("""^[a-h][1-8]$""")
    private val PIECE_WORDS = setOf(
        "peon", "caballo", "alfil", "torre", "dama", "reina", "rey", "enroque",
        "corto", "largo", "jaque", "mate", "captura", "corona"
    )

    fun normalizePhrase(raw: String): String {
        val noAccents = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return noAccents
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun looksLikeChessMovePhrase(normalized: String): Boolean {
        if (normalized.isEmpty()) return false
        val tokens = normalized.split(' ')
        return tokens.any { it in PIECE_WORDS || CHESS_MOVE_TOKEN_REGEX.matches(it) }
    }

    /**
     * Evalúa una transcripción de voz.
     * - `CONFIRM_RESIGN` / `CANCEL_RESIGN` solo se emiten si `pendingResignConfirmation == true`.
     * - Nunca interpreta una jugada de ajedrez (ej. `caballo f3`, `e4`, `enroque corto`) como comando.
     */
    fun parse(rawText: String, pendingResignConfirmation: Boolean = false): VoiceGameCommand {
        val norm = normalizePhrase(rawText)
        if (norm.isEmpty()) return VoiceGameCommand.NONE

        if (pendingResignConfirmation) {
            if (norm in CONFIRM_RESIGN_PHRASES) return VoiceGameCommand.CONFIRM_RESIGN
            if (norm in CANCEL_RESIGN_PHRASES) return VoiceGameCommand.CANCEL_RESIGN
        }

        if (looksLikeChessMovePhrase(norm)) return VoiceGameCommand.NONE

        return when {
            norm in RESIGN_PHRASES -> VoiceGameCommand.RESIGN
            norm in REMATCH_PHRASES -> VoiceGameCommand.REMATCH
            else -> VoiceGameCommand.NONE
        }
    }
}

/**
 * Política pura para auto-encendido de micrófono por turno (`AUT-31`).
 */
object AutoTurnMicPolicy {
    fun shouldAutoStartListening(
        isVoiceMode: Boolean,
        autoMicOnTurn: Boolean,
        isMyTurn: Boolean,
        isGameActive: Boolean,
        isTtsSpeakingOrEchoBlocked: Boolean,
        isModalOpen: Boolean,
        isAppPaused: Boolean,
        isAlreadyListening: Boolean,
        hasPendingDisambiguationOrPromotion: Boolean = false
    ): Boolean =
        isVoiceMode &&
            autoMicOnTurn &&
            isMyTurn &&
            isGameActive &&
            !isTtsSpeakingOrEchoBlocked &&
            !isModalOpen &&
            !isAppPaused &&
            !isAlreadyListening &&
            !hasPendingDisambiguationOrPromotion
}

/**
 * Controlador de época/turno para descartar transcripciones ASR tardías tras perder el turno,
 * recibir `MOVE`/`RESIGN`/`RESET`/`UNLINK`, abrir modales o pasar a `onPause`.
 */
class AutoTurnMicTurnTracker {
    @Volatile
    var currentEpoch: Long = 1L
        private set

    fun invalidateAndAdvance(): Long {
        currentEpoch += 1L
        return currentEpoch
    }

    fun isTranscriptFresh(capturedEpoch: Long): Boolean = capturedEpoch == currentEpoch
}
