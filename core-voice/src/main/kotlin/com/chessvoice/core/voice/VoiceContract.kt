package com.chessvoice.core.voice

import com.chessvoice.core.chess.Move

/**
 * Contratos preparados para el pipeline de voz offline (modo automático en turno y manual por botón).
 */
enum class VoiceInputMode {
    AUTO_ON_USER_TURN,
    MANUAL_PUSH_TO_TALK
}

enum class VoicePipelineState {
    IDLE,
    SPEAKING_TTS,
    ECHO_GUARD_COOLDOWN,
    LISTENING_USER
}

sealed interface VoiceMoveParseResult {
    data class Matched(val move: Move) : VoiceMoveParseResult
    data class Ambiguous(val spokenInput: String, val candidates: List<Move>) : VoiceMoveParseResult
    data class Unrecognized(val spokenInput: String) : VoiceMoveParseResult
}

interface OfflineVoiceController {
    val inputMode: VoiceInputMode
    val pipelineState: VoicePipelineState
    fun setInputMode(mode: VoiceInputMode)
    fun onUserTurnStarted(legalMoves: List<Move>)
    fun onManualListenPressed(legalMoves: List<Move>)
    fun speakMoveAndSuspendAsr(spokenText: String)
}
