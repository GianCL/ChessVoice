package com.chessvoice.app.core.audio

import com.chessvoice.app.ui.components.BoardAnimationPolicy
import com.chessvoice.core.data.BoardAnimationStyle
import com.chessvoice.core.voice.VoicePipelineState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut82TacticsFlashShakeAndErrorSoundTest {

    @Test
    fun solveFlashTriggersOnCompletedOrAdvanceAndStaysOffInBlindfold() {
        assertTrue(DinoTacticsFlashPolicy.shouldTriggerSolveFlash(prevCompleted = 3, newCompleted = 4, prevIndex = 3, newIndex = 4, hidePieces = false))
        assertTrue(DinoTacticsFlashPolicy.shouldTriggerSolveFlash(prevCompleted = 3, newCompleted = 3, prevIndex = 3, newIndex = 4, hidePieces = false))
        assertFalse(DinoTacticsFlashPolicy.shouldTriggerSolveFlash(prevCompleted = 3, newCompleted = 3, prevIndex = 3, newIndex = 3, hidePieces = false))
        assertFalse(DinoTacticsFlashPolicy.shouldTriggerSolveFlash(prevCompleted = 3, newCompleted = 4, prevIndex = 3, newIndex = 4, hidePieces = true))
    }

    @Test
    fun errorShakeRespectsBlindfoldReducedMotionAndOffModes() {
        assertTrue(BoardAnimationPolicy.TACTIC_SHAKE_MS in 220..260)
        assertTrue(BoardAnimationPolicy.shouldTriggerErrorShake(BoardAnimationStyle.PLAYFUL, hidePieces = false, reducedMotion = false))
        assertTrue(BoardAnimationPolicy.shouldTriggerErrorShake(BoardAnimationStyle.SUBTLE, hidePieces = false, reducedMotion = false))
        assertFalse(BoardAnimationPolicy.shouldTriggerErrorShake(BoardAnimationStyle.PLAYFUL, hidePieces = true, reducedMotion = false))
        assertFalse(BoardAnimationPolicy.shouldTriggerErrorShake(BoardAnimationStyle.PLAYFUL, hidePieces = false, reducedMotion = true))
        assertFalse(BoardAnimationPolicy.shouldTriggerErrorShake(BoardAnimationStyle.OFF, hidePieces = false, reducedMotion = false))
    }

    @Test
    fun errorFeedbackAndErrorSoundRespectLivesTimeoutAndVoiceGuards() {
        assertTrue(DinoTacticsFlashPolicy.shouldTriggerErrorFeedback(prevLives = 3, newLives = 2, feedbackText = "", hidePieces = false))
        assertTrue(DinoTacticsFlashPolicy.shouldTriggerErrorFeedback(prevLives = 3, newLives = 3, feedbackText = "Jugada incorrecta, vuelve a intentar.", hidePieces = false))
        assertTrue(DinoTacticsFlashPolicy.shouldTriggerErrorFeedback(prevLives = 3, newLives = 3, feedbackText = "Tiempo agotado", hidePieces = false))
        assertFalse(DinoTacticsFlashPolicy.shouldTriggerErrorFeedback(prevLives = 3, newLives = 3, feedbackText = "¡Excelente!", hidePieces = false))
        assertFalse(DinoTacticsFlashPolicy.shouldTriggerErrorFeedback(prevLives = 3, newLives = 2, feedbackText = "Tiempo agotado", hidePieces = true))

        assertTrue(MoveErrorSoundPolicy.shouldPlay(boardSoundsEnabled = true, isSystemMutedOrSilent = false, voicePipelineState = VoicePipelineState.IDLE))
        assertFalse(MoveErrorSoundPolicy.shouldPlay(boardSoundsEnabled = false, isSystemMutedOrSilent = false, voicePipelineState = VoicePipelineState.IDLE))
        assertFalse(MoveErrorSoundPolicy.shouldPlay(boardSoundsEnabled = true, isSystemMutedOrSilent = true, voicePipelineState = VoicePipelineState.IDLE))
        assertFalse(MoveErrorSoundPolicy.shouldPlay(boardSoundsEnabled = true, isSystemMutedOrSilent = false, voicePipelineState = VoicePipelineState.LISTENING_USER))
        assertFalse(MoveErrorSoundPolicy.shouldPlay(boardSoundsEnabled = true, isSystemMutedOrSilent = false, voicePipelineState = VoicePipelineState.PREPARING_MIC))
        assertFalse(MoveErrorSoundPolicy.shouldPlay(boardSoundsEnabled = true, isSystemMutedOrSilent = false, voicePipelineState = VoicePipelineState.SPEAKING_TTS))
    }
}
