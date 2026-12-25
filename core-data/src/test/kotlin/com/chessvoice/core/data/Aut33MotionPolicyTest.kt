package com.chessvoice.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut33MotionPolicyTest {

    @Test
    fun motionTokens_scaleAndRespectReducedMotion() {
        assertEquals(140, MotionTokens.scaledDurationMs(MotionTokens.FAST_MS, 1.0f))
        assertEquals(180, MotionTokens.scaledDurationMs(MotionTokens.BASE_MS, 1.0f))
        assertEquals(220, MotionTokens.scaledDurationMs(MotionTokens.SLOW_MS, 1.0f))
        assertEquals(90, MotionTokens.scaledDurationMs(MotionTokens.BASE_MS, 0.5f))
        assertEquals(360, MotionTokens.scaledDurationMs(MotionTokens.BASE_MS, 2.5f))

        assertTrue(MotionTokens.isReducedMotion(0f))
        assertTrue(MotionTokens.isReducedMotion(-1f))
        assertTrue(MotionTokens.isReducedMotion(Float.NaN))
        assertFalse(MotionTokens.isReducedMotion(1.0f))

        assertEquals(0, MotionTokens.scaledDurationMs(MotionTokens.BASE_MS, 0f))
        assertEquals(0, MotionTokens.staggerDelayMs(5, 0f))
        assertEquals(
            MotionTokens.staggerDelayMs(MotionTokens.MAX_STAGGER_ITEMS, 1.0f),
            MotionTokens.staggerDelayMs(40, 1.0f)
        )
    }

    @Test
    fun voiceMotionPolicy_stopsOnPauseReplayAndReducedMotion() {
        assertEquals(
            VoiceMotionMode.LISTENING_PULSE,
            VoiceMotionPolicy.resolve("LISTENING_USER", isAppPaused = false, isReviewingReplay = false, systemScale = 1.0f)
        )
        assertEquals(
            VoiceMotionMode.LISTENING_PULSE,
            VoiceMotionPolicy.resolve("PREPARING_MIC", isAppPaused = false, isReviewingReplay = false, systemScale = 1.0f)
        )
        assertEquals(
            VoiceMotionMode.SPEAKING_WAVE,
            VoiceMotionPolicy.resolve("SPEAKING_TTS", isAppPaused = false, isReviewingReplay = false, systemScale = 1.0f)
        )
        assertEquals(
            VoiceMotionMode.IDLE,
            VoiceMotionPolicy.resolve("IDLE", isAppPaused = false, isReviewingReplay = false, systemScale = 1.0f)
        )
        assertEquals(
            VoiceMotionMode.PAUSED,
            VoiceMotionPolicy.resolve("LISTENING_USER", isAppPaused = true, isReviewingReplay = false, systemScale = 1.0f)
        )
        assertEquals(
            VoiceMotionMode.PAUSED,
            VoiceMotionPolicy.resolve("SPEAKING_TTS", isAppPaused = false, isReviewingReplay = true, systemScale = 1.0f)
        )
        assertEquals(
            VoiceMotionMode.PAUSED,
            VoiceMotionPolicy.resolve("LISTENING_USER", isAppPaused = false, isReviewingReplay = false, systemScale = 0f)
        )
    }
}
