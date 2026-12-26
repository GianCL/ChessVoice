package com.chessvoice.app.ui.components

import com.chessvoice.app.ui.screens.extractCategoryBadgeLabel
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.PlayerProfileState
import com.chessvoice.core.voice.VoicePipelineState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut71bOpenAndBubbleSoundTest {

    @Test
    fun categoryForAgeAndNormalizationUseOpenInsteadOfLibre() {
        assertEquals("Sub-8", PlayerProfileState.categoryForAge(8))
        assertEquals("Sub-10", PlayerProfileState.categoryForAge(10))
        assertEquals("Sub-12", PlayerProfileState.categoryForAge(12))
        assertEquals("Sub-18", PlayerProfileState.categoryForAge(18))
        assertEquals("Open", PlayerProfileState.categoryForAge(19))
        assertEquals("Open", PlayerProfileState.categoryForAge(35))
        assertEquals("Open", PlayerProfileState.categoryForAge(0))

        assertEquals("Open", PlayerProfileState.normalizeCategoryLabel("Libre"))
        assertEquals("Open", PlayerProfileState.normalizeCategoryLabel("libre"))
        assertEquals("Open", PlayerProfileState.normalizeCategoryLabel(""))
        assertEquals("Sub-14", PlayerProfileState.normalizeCategoryLabel("Sub-14"))

        assertEquals("Open", extractCategoryBadgeLabel("Libre"))
        assertEquals("Open", extractCategoryBadgeLabel("Open"))
        assertEquals("Sub-10", extractCategoryBadgeLabel("Sub-10"))
    }

    @Test
    fun menuBubbleSoundPolicyBlocksDuringVoiceOrMuteAndAllowsWhenIdle() {
        assertTrue(MenuBubbleSoundPolicy.shouldPlay(true, false, VoicePipelineState.IDLE))
        assertFalse(MenuBubbleSoundPolicy.shouldPlay(false, false, VoicePipelineState.IDLE))
        assertFalse(MenuBubbleSoundPolicy.shouldPlay(true, true, VoicePipelineState.IDLE))
        assertFalse(MenuBubbleSoundPolicy.shouldPlay(true, false, VoicePipelineState.LISTENING_USER))
        assertFalse(MenuBubbleSoundPolicy.shouldPlay(true, false, VoicePipelineState.PREPARING_MIC))
        assertFalse(MenuBubbleSoundPolicy.shouldPlay(true, false, VoicePipelineState.SPEAKING_TTS))
    }

    @Test
    fun menuSoundsEnabledDefaultsTrueAndRoundTripsRetrocompatibly() {
        val json = Json { ignoreUnknownKeys = true }
        val legacy = json.decodeFromString<AppPreferences>("""{"schemaVersion":5}""")
        assertTrue(legacy.menuSoundsEnabled)

        val disabled = legacy.copy(menuSoundsEnabled = false)
        val rt = json.decodeFromString<AppPreferences>(json.encodeToString(disabled))
        assertFalse(rt.menuSoundsEnabled)
    }
}
