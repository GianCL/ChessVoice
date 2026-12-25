package com.chessvoice.app.ui.components

import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences
import com.chessvoice.core.data.BoardAnimationStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut69BoardAnimationsTest {

    @Test
    fun playfulEnablesKnightHopCaptureParticlesAndMateConfetti() {
        val flags = BoardAnimationPolicy.resolveFlags(BoardAnimationStyle.PLAYFUL, hidePieces = false)
        assertTrue(flags.enableSlide)
        assertTrue(flags.enableBouncySpring)
        assertTrue(flags.enableKnightHop)
        assertTrue(flags.enableCaptureParticles)
        assertTrue(flags.enableCastlingPair)
        assertTrue(flags.enablePromotionFlash)
        assertTrue(flags.enableCheckShake)
        assertTrue(flags.enableMateConfetti)
        assertTrue(flags.enableTacticFeedback)

        // Salto de caballo alcanza su pico en progress=0.5 (escala 1.15)
        assertEquals(0f, BoardAnimationPolicy.computeKnightArcOffsetRatio(0f), 0.001f)
        assertEquals(1f, BoardAnimationPolicy.computeKnightArcOffsetRatio(0.5f), 0.001f)
        assertEquals(0f, BoardAnimationPolicy.computeKnightArcOffsetRatio(1f), 0.001f)
        assertEquals(1.15f, BoardAnimationPolicy.computeKnightScale(0.5f), 0.001f)
    }

    @Test
    fun subtleAndOffReduceOrDisableEffects() {
        val subtle = BoardAnimationPolicy.resolveFlags(BoardAnimationStyle.SUBTLE, hidePieces = false)
        assertTrue(subtle.enableSlide)
        assertTrue(subtle.enableCastlingPair)
        assertTrue(subtle.enablePromotionFlash)
        assertFalse(subtle.enableBouncySpring)
        assertFalse(subtle.enableKnightHop)
        assertFalse(subtle.enableCaptureParticles)
        assertFalse(subtle.enableCheckShake)
        assertFalse(subtle.enableMateConfetti)
        assertFalse(subtle.enableTacticFeedback)

        val off = BoardAnimationPolicy.resolveFlags(BoardAnimationStyle.OFF, hidePieces = false)
        assertFalse(off.enableSlide)
        assertFalse(off.enableBouncySpring)
        assertFalse(off.enableKnightHop)
        assertFalse(off.enableCaptureParticles)
        assertFalse(off.enableCastlingPair)
        assertFalse(off.enablePromotionFlash)
        assertFalse(off.enableCheckShake)
        assertFalse(off.enableMateConfetti)
        assertFalse(off.enableTacticFeedback)
    }

    @Test
    fun hidePiecesStrictlyDisablesAllAnimationsInBlindfoldMode() {
        BoardAnimationStyle.entries.forEach { style ->
            val flags = BoardAnimationPolicy.resolveFlags(style, hidePieces = true)
            assertFalse("enableSlide debe ser false en A ciegas ($style)", flags.enableSlide)
            assertFalse("enableBouncySpring debe ser false en A ciegas ($style)", flags.enableBouncySpring)
            assertFalse("enableKnightHop debe ser false en A ciegas ($style)", flags.enableKnightHop)
            assertFalse("enableCaptureParticles debe ser false en A ciegas ($style)", flags.enableCaptureParticles)
            assertFalse("enableCastlingPair debe ser false en A ciegas ($style)", flags.enableCastlingPair)
            assertFalse("enablePromotionFlash debe ser false en A ciegas ($style)", flags.enablePromotionFlash)
            assertFalse("enableCheckShake debe ser false en A ciegas ($style)", flags.enableCheckShake)
            assertFalse("enableMateConfetti debe ser false en A ciegas ($style)", flags.enableMateConfetti)
            assertFalse("enableTacticFeedback debe ser false en A ciegas ($style)", flags.enableTacticFeedback)
        }
    }

    @Test
    fun castlingHelperMapsBothSidesAndNormalMoveReturnsNull() {
        val whiteShort = Move(Square.parse("e1")!!, Square.parse("g1")!!, isCastleKingSide = true)
        val rookShort = BoardAnimationPolicy.computeCastlingRookMove(whiteShort)
        assertNotNull(rookShort)
        assertEquals("h1", rookShort!!.first.algebraic)
        assertEquals("f1", rookShort.second.algebraic)

        val blackLong = Move(Square.parse("e8")!!, Square.parse("c8")!!, isCastleQueenSide = true)
        val rookLong = BoardAnimationPolicy.computeCastlingRookMove(blackLong)
        assertNotNull(rookLong)
        assertEquals("a8", rookLong!!.first.algebraic)
        assertEquals("d8", rookLong.second.algebraic)

        val normal = Move(Square.parse("e2")!!, Square.parse("e4")!!)
        assertNull(BoardAnimationPolicy.computeCastlingRookMove(normal))
    }

    @Test
    fun preferencesPersistAnimationStyleWithBackwardsCompatibleDefault() {
        val defaults = AppPreferences()
        assertEquals(BoardAnimationStyle.PLAYFUL, defaults.resolvedAnimationStyle())
        assertEquals(BoardAnimationStyle.SUBTLE, defaults.withAnimationStyle(BoardAnimationStyle.SUBTLE).resolvedAnimationStyle())
        assertEquals(BoardAnimationStyle.OFF, defaults.withAnimationStyle(BoardAnimationStyle.OFF).resolvedAnimationStyle())
        assertEquals(BoardAnimationStyle.PLAYFUL, defaults.copy(boardAnimationStyleName = "UNKNOWN_LEGACY").resolvedAnimationStyle())
    }
}
