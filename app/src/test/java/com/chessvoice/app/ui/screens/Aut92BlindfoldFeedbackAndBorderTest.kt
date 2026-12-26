package com.chessvoice.app.ui.screens

import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color
import com.chessvoice.core.data.BlindfoldLastMoveBorderSide
import com.chessvoice.core.data.ChallengeGameMode
import com.chessvoice.core.data.ChallengeSideOption
import com.chessvoice.core.data.LiveChallengePayload
import com.chessvoice.core.data.LiveChallengeStatus
import com.chessvoice.core.data.LiveSpectatorPolicy
import com.chessvoice.core.data.OnlineChallengePvpPolicy
import com.chessvoice.core.data.OutgoingChallengeUiPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut92BlindfoldFeedbackAndBorderTest {

    @Test
    fun outgoingChallengeUiTransitionsCoverWaitingAcceptedDeclinedBusyAndError() {
        val waiting = LiveSpectatorPolicy.startOutgoingChallengeUi(
            challengeId = "ch_aut92_01",
            targetName = "Sofía López Vega"
        )
        assertEquals(OutgoingChallengeUiPhase.WAITING, waiting.phase)
        assertTrue(waiting.isActiveWait)
        assertTrue(waiting.isVisible)
        assertEquals("Sofía L. V.", waiting.targetName)
        assertTrue(waiting.messageEs.contains("Desafío enviado a Sofía L. V."))
        assertTrue(waiting.messageEs.contains("Esperando que acepte"))

        val accepted = LiveSpectatorPolicy.resolveOutgoingChallengeUiFromStatus(
            waiting,
            LiveChallengeStatus.ACCEPTED
        )
        assertEquals(OutgoingChallengeUiPhase.ACCEPTED, accepted.phase)
        assertFalse(accepted.isActiveWait)
        assertTrue(accepted.messageEs.contains("aceptó"))

        val declined = LiveSpectatorPolicy.resolveOutgoingChallengeUiFromStatus(
            waiting,
            LiveChallengeStatus.DECLINED
        )
        assertEquals(OutgoingChallengeUiPhase.DECLINED, declined.phase)
        assertFalse(declined.isActiveWait)
        assertTrue(declined.messageEs.contains("rechazó"))

        val busy = LiveSpectatorPolicy.resolveOutgoingChallengeUiFromStatus(
            waiting,
            LiveChallengeStatus.BUSY
        )
        assertEquals(OutgoingChallengeUiPhase.BUSY, busy.phase)
        assertFalse(busy.isActiveWait)
        assertTrue(busy.messageEs.contains("ocupado"))

        val error = LiveSpectatorPolicy.resolveOutgoingChallengeSendError("Sofía López Vega")
        assertEquals(OutgoingChallengeUiPhase.ERROR, error.phase)
        assertFalse(error.isActiveWait)
        assertEquals("No se pudo enviar el desafío. Reintenta.", error.messageEs)

        val cancelled = LiveSpectatorPolicy.cancelOutgoingChallengeUi()
        assertEquals(OutgoingChallengeUiPhase.IDLE, cancelled.phase)
        assertFalse(cancelled.isVisible)
    }

    @Test
    fun opponentDisplayNameNeverDuplicatesColorAndUsesSenderToNameOrFallback() {
        val challenge = LiveChallengePayload(
            challengeId = "ch_aut92_name",
            fromPlayerId = "sender_1",
            fromName = "Mateo Gómez Rojas",
            toPlayerId = "recv_2",
            toName = "Ana Pérez Silva",
            gameMode = ChallengeGameMode.TWO_PLAYER_BLINDFOLD,
            timeControl = "3+2",
            suggestedSide = ChallengeSideOption.WHITE,
            status = LiveChallengeStatus.ACCEPTED,
            activeMatchId = "live_aut92_01"
        )

        val senderSides = OnlineChallengePvpPolicy.resolveSides(
            challenge = challenge,
            localPlayerId = "sender_1",
            localDisplayName = "Mateo Gómez Rojas"
        )
        assertEquals(Color.WHITE, senderSides.mySide)
        assertEquals("Ana P. S.", senderSides.opponentShortName)
        assertEquals("Ana P. S.", senderSides.blackName)

        val receiverSides = OnlineChallengePvpPolicy.resolveSides(
            challenge = challenge,
            localPlayerId = "recv_2",
            localDisplayName = "Ana Pérez Silva"
        )
        assertEquals(Color.BLACK, receiverSides.mySide)
        assertEquals("Mateo G. R.", receiverSides.opponentShortName)
        assertEquals("Mateo G. R.", receiverSides.whiteName)

        // Even when remote JSON omits toName and fallback is a color label, never duplicate "Negras"/"Blancas"
        val noToName = challenge.copy(toName = "")
        val senderMissing = OnlineChallengePvpPolicy.resolveSides(
            challenge = noToName,
            localPlayerId = "sender_1",
            localDisplayName = "Mateo Gómez Rojas",
            opponentNameFallback = "Negras"
        )
        assertEquals("Rival", senderMissing.opponentShortName)
        assertFalse(senderMissing.opponentShortName.equals("Negras", ignoreCase = true))
        assertFalse(senderMissing.opponentShortName.equals("Blancas", ignoreCase = true))

        // Remote fallback recovers real name if preferred is blank or a color label
        assertEquals(
            "Diego M. C.",
            OnlineChallengePvpPolicy.resolveSafeOpponentDisplayName(
                preferred = "Blancas",
                remoteFallback = "Diego Morales Castro"
            )
        )
        assertEquals(
            "Rival",
            OnlineChallengePvpPolicy.resolveSafeOpponentDisplayName(
                preferred = "Negras",
                remoteFallback = "Jugador"
            )
        )
    }

    @Test
    fun blindfoldLastMoveBorderIsGreenForOwnMoveAndRedForOpponentMove() {
        val start = ChessBoard.initial()
        assertNull(OnlineChallengePvpPolicy.resolveLastMoveByMe(start, Color.WHITE, hasLastMove = false))
        assertNull(OnlineChallengePvpPolicy.resolveLastMoveBorderSide(null))

        val afterE4 = start.copy().apply {
            val e4 = legalMoves().first { it.from.algebraic == "e2" && it.to.algebraic == "e4" }
            assertTrue(makeMove(e4))
        }
        // White just played e4 -> Black to move
        val whitePerspective = OnlineChallengePvpPolicy.resolveLastMoveByMe(afterE4, Color.WHITE, hasLastMove = true)
        assertEquals(true, whitePerspective)
        val whiteBorder = OnlineChallengePvpPolicy.resolveLastMoveBorderSide(whitePerspective)
        assertEquals(BlindfoldLastMoveBorderSide.MINE, whiteBorder)
        assertEquals(0xFF22C55EL, whiteBorder?.hexColor)

        val blackPerspective = OnlineChallengePvpPolicy.resolveLastMoveByMe(afterE4, Color.BLACK, hasLastMove = true)
        assertEquals(false, blackPerspective)
        val blackBorder = OnlineChallengePvpPolicy.resolveLastMoveBorderSide(blackPerspective)
        assertEquals(BlindfoldLastMoveBorderSide.OPPONENT, blackBorder)
        assertEquals(0xFFEF4444L, blackBorder?.hexColor)
    }
}
