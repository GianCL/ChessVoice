package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.data.BlindfoldIllegalLossPolicy
import com.chessvoice.core.data.ChallengeGameMode
import com.chessvoice.core.data.ChallengeSideOption
import com.chessvoice.core.data.LiveChallengePayload
import com.chessvoice.core.data.LiveChallengeStatus
import com.chessvoice.core.data.LiveMatchSnapshot
import com.chessvoice.core.data.LiveSpectatorPolicy
import com.chessvoice.core.data.OnlineChallengePvpPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut85OnlineChallengePvpTest {

    @Test
    fun assignsOppositeSidesDeterministicallyForWhiteBlackAndRandom() {
        val base = LiveChallengePayload(
            challengeId = "ch_aut85_sides",
            fromPlayerId = "player_a",
            fromName = "Mateo Gómez Rojas",
            toPlayerId = "player_b",
            gameMode = ChallengeGameMode.TWO_PLAYER_STANDARD,
            timeControl = "2+1",
            suggestedSide = ChallengeSideOption.WHITE,
            status = LiveChallengeStatus.ACCEPTED,
            activeMatchId = "live_aut85_01"
        )
        val senderW = OnlineChallengePvpPolicy.resolveSides(base, "player_a", "Mateo Gómez Rojas")
        val recvW = OnlineChallengePvpPolicy.resolveSides(base, "player_b", "Ana Pérez Silva")
        assertEquals(Color.WHITE, senderW.mySide)
        assertEquals(Color.BLACK, recvW.mySide)
        assertEquals("Mateo G. R.", recvW.opponentShortName)

        val blackBase = base.copy(suggestedSide = ChallengeSideOption.BLACK)
        assertEquals(Color.BLACK, OnlineChallengePvpPolicy.resolveSides(blackBase, "player_a", "Mateo").mySide)
        assertEquals(Color.WHITE, OnlineChallengePvpPolicy.resolveSides(blackBase, "player_b", "Ana").mySide)

        val rndBase = base.copy(suggestedSide = ChallengeSideOption.RANDOM)
        val sRnd = OnlineChallengePvpPolicy.resolveSides(rndBase, "player_a", "Mateo").mySide
        val rRnd = OnlineChallengePvpPolicy.resolveSides(rndBase, "player_b", "Ana").mySide
        assertEquals(sRnd.opposite, rRnd)
    }

    @Test
    fun blocksMovesWhenNotMyTurnAndReconcilesRemoteFenWithoutDuplicates() {
        val start = ChessBoard.initial()
        assertTrue(OnlineChallengePvpPolicy.isMyTurn(start, Color.WHITE, isFinished = false))
        assertFalse(OnlineChallengePvpPolicy.isMyTurn(start, Color.BLACK, isFinished = false))
        assertFalse(OnlineChallengePvpPolicy.isMyTurn(start, Color.WHITE, isFinished = true))

        val sameSnap = LiveMatchSnapshot(
            matchId = "live_aut85_01",
            whiteName = "Mateo G. R.",
            blackName = "Ana P. S.",
            mode = "STANDARD",
            fen = start.toFen(),
            lastMoveUci = "",
            status = "active"
        )
        val unchanged = OnlineChallengePvpPolicy.reconcileRemoteSnapshot(
            localBoard = start,
            localFen = start.toFen(),
            localLastMoveUci = "",
            localFinished = false,
            snapshot = sameSnap
        )
        assertFalse(unchanged.applied)
        assertFalse(unchanged.isNewMove)

        val afterE4 = start.copy().apply {
            val e4 = legalMoves().first { it.from.algebraic == "e2" && it.to.algebraic == "e4" }
            assertTrue(makeMove(e4))
        }
        val moveSnap = sameSnap.copy(fen = afterE4.toFen(), lastMoveUci = "e2e4")
        val applied = OnlineChallengePvpPolicy.reconcileRemoteSnapshot(
            localBoard = start,
            localFen = start.toFen(),
            localLastMoveUci = "",
            localFinished = false,
            snapshot = moveSnap
        )
        assertTrue(applied.applied)
        assertTrue(applied.isNewMove)
        assertEquals(Color.BLACK, applied.board.sideToMove)
        assertEquals("e2e4", applied.lastMoveUci)

        // Polling the same snapshot a second time must NOT duplicate the move event
        val duplicate = OnlineChallengePvpPolicy.reconcileRemoteSnapshot(
            localBoard = applied.board,
            localFen = applied.board.toFen(),
            localLastMoveUci = applied.lastMoveUci,
            localFinished = false,
            snapshot = moveSnap
        )
        assertFalse(duplicate.applied)
        assertFalse(duplicate.isNewMove)
    }

    @Test
    fun blindfoldWireModeKeepsSpectatorVisibleAndEnforcesTwoIllegalsLoss() {
        val wireDrawOffer = OnlineChallengePvpPolicy.encodeWireMode(
            ChallengeGameMode.TWO_PLAYER_BLINDFOLD,
            drawOfferBy = Color.WHITE
        )
        assertTrue(LiveSpectatorPolicy.isBlindfoldMode(wireDrawOffer))
        assertFalse(LiveSpectatorPolicy.resolveHidePiecesForSpectator(wireDrawOffer))
        val parsedDraw = OnlineChallengePvpPolicy.parseWireModeEvent(wireDrawOffer)
        assertTrue(parsedDraw.isBlindfold)
        assertEquals(Color.WHITE, parsedDraw.drawOfferBy)

        val wireIllegal = OnlineChallengePvpPolicy.encodeWireMode(
            ChallengeGameMode.TWO_PLAYER_BLINDFOLD,
            illegalsLossBy = Color.BLACK
        )
        val parsedIll = OnlineChallengePvpPolicy.parseWireModeEvent(wireIllegal)
        assertEquals(Color.BLACK, parsedIll.illegalsLossBy)
        assertEquals(2, OnlineChallengePvpPolicy.MAX_BLINDFOLD_ILLEGALS)
        assertTrue(BlindfoldIllegalLossPolicy.evaluate(1, 2).isDefeat)
        assertTrue(
            OnlineChallengePvpPolicy.formatResultBanner(ChessBoard.initial(), Color.BLACK, parsedIll)
                !!.contains("2 jugadas ilegales")
        )
        assertTrue(
            OnlineChallengePvpPolicy.formatResultBanner(ChessBoard.initial(), Color.WHITE, parsedIll)
                !!.contains("Victoria")
        )
    }
}
