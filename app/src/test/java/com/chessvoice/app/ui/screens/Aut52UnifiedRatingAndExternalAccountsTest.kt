package com.chessvoice.app.ui.screens

import com.chessvoice.app.core.auth.FideLookupClient
import com.chessvoice.core.data.ExternalChessStatsParser
import com.chessvoice.core.data.ExternalPlatform
import com.chessvoice.core.data.PlayerProfileState
import com.chessvoice.core.data.RatingSource
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut52UnifiedRatingAndExternalAccountsTest {

    @Test
    fun `unified rating cascade prioritizes classic then rapid then blitz`() {
        val c = PlayerProfileState.resolveUnifiedRating(classic = 1950, rapid = 1880, blitz = 1810, ratingMonth = "2026-12")
        assertEquals(1950, c.value)
        assertEquals(RatingSource.CLASSIC, c.source)
        assertEquals("2026-12", c.month)

        val r = PlayerProfileState.resolveUnifiedRating(classic = 0, rapid = 1880, blitz = 1810, ratingMonth = "2026-12")
        assertEquals(1880, r.value)
        assertEquals(RatingSource.RAPID, r.source)

        val b = PlayerProfileState.resolveUnifiedRating(classic = 0, rapid = 0, blitz = 1810, ratingMonth = "2026-12")
        assertEquals(1810, b.value)
        assertEquals(RatingSource.BLITZ, b.source)

        val n = PlayerProfileState.resolveUnifiedRating(classic = 0, rapid = 0, blitz = 0, ratingMonth = "")
        assertEquals(0, n.value)
        assertEquals(RatingSource.NONE, n.source)

        assertTrue(PlayerProfileState.needsMonthlyRefresh("2026-11", "2026-12"))
        assertFalse(PlayerProfileState.needsMonthlyRefresh("2026-12", "2026-12"))
    }

    @Test
    fun `profile json round-trip preserves monthly rating and external usernames`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val p = PlayerProfileState(
            playerId = "p-12345678",
            fideId = "3801234",
            fideRating = 0,
            fideRapidRating = 1840,
            fideBlitzRating = 1790,
            ratingMonth = "2026-12",
            lichessUsername = "mateo_chess",
            chessComUsername = "mateochess"
        )
        val decoded = json.decodeFromString<PlayerProfileState>(json.encodeToString(p))
        assertEquals(1840, decoded.resolvedRating.value)
        assertEquals(RatingSource.RAPID, decoded.resolvedRating.source)
        assertEquals("mateo_chess", decoded.lichessUsername)
        assertEquals("mateochess", decoded.chessComUsername)
        assertFalse(decoded.needsMonthlyRatingRefresh("2026-12"))
        assertTrue(decoded.needsMonthlyRatingRefresh("2027-01"))
    }

    @Test
    fun `fide parser extracts rapid blitz and month cleanly`() {
        val info = FideLookupClient.parseFideJsonResponse(
            """{"fideId":"3801234","firstName":"Ana","paternalSurname":"Ruiz","maternalSurname":"Díaz","countryCode":"PE","title":"WFM","rating":0,"rapidRating":1920,"blitzRating":1870,"ratingMonth":"2026-12"}"""
        )
        assertNotNull(info)
        assertEquals("WFM", info!!.title)
        assertEquals(1920, info.rapidRating)
        assertEquals(1870, info.blitzRating)
        assertEquals("2026-12", info.ratingMonth)
    }

    @Test
    fun `lichess and chesscom public parsers openings and streaks work offline`() {
        val lichessJson = """{"username":"MagnusTest","count":{"win":40,"draw":10,"loss":20},"perfs":{"classical":{"rating":2010},"rapid":{"rating":1950},"blitz":{"rating":1890}}}"""
        val lSummary = ExternalChessStatsParser.parseLichessUserJson(lichessJson, syncedAtEpochMs = 1L)
        assertNotNull(lSummary)
        assertEquals(ExternalPlatform.LICHESS, lSummary!!.platform)
        assertEquals(70, lSummary.totalGames)
        assertEquals(2010, lSummary.classicalRating)
        assertEquals(1950, lSummary.rapidRating)
        assertEquals(1890, lSummary.blitzRating)

        val chessComJson = """{"chess_rapid":{"last":{"rating":1720},"record":{"win":12,"draw":3,"loss":5}},"chess_blitz":{"last":{"rating":1650},"record":{"win":8,"draw":2,"loss":10}}}"""
        val cSummary = ExternalChessStatsParser.parseChessComStatsJson("gian_peru", chessComJson, syncedAtEpochMs = 1L)
        assertNotNull(cSummary)
        assertEquals(ExternalPlatform.CHESS_COM, cSummary!!.platform)
        assertEquals(20, cSummary.wins)
        assertEquals(5, cSummary.draws)
        assertEquals(15, cSummary.losses)
        assertEquals(1720, cSummary.rapidRating)
        assertEquals(1650, cSummary.blitzRating)

        val pgns = listOf(
            """[ECO "C50"]\n[Opening "Italian Game"]\n1. e4 e5""",
            """[ECO "C50"]\n[Opening "Italian Game"]\n1. e4 e5""",
            """[ECO "B20"]\n[Opening "Sicilian Defense"]\n1. e4 c5"""
        )
        val openings = ExternalChessStatsParser.extractOpeningStatsFromPgns(pgns)
        assertEquals("C50", openings.first().eco)
        assertEquals(2, openings.first().count)

        val (curStreak, bestStreak) = ExternalChessStatsParser.computeWinStreaks(listOf('W', 'W', 'L', 'W', 'W', 'W', 'D', 'W'))
        assertEquals(1, curStreak)
        assertEquals(3, bestStreak)
        assertEquals("user_ok-1", ExternalChessStatsParser.sanitizeUsername(" user_ok-1!@# "))
    }
}
