package com.young.gomoku.game

import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.ForbiddenReason
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Stone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GomokuSessionTest {

    private fun GomokuSession.start(
        difficulty: Difficulty = Difficulty.EASY,
        rule: RuleProfile = RuleProfile.FREESTYLE,
        human: Stone = Stone.BLACK,
        now: Long = 0L,
        points: Int = 0,
    ) = startGame(rule, difficulty, human, now, points)

    @Test
    fun humanWinAppliesPointsAndStopsFurtherMoves() {
        val session = GomokuSession()
        session.start(points = 0)
        var now = 0L
        for (col in 3..6) {
            now += 2_000L
            assertTrue(session.playHuman(7, col, now) is PlayOutcome.Placed)
            now += 2_000L
            assertTrue(session.playAi(0, col - 3, now) is PlayOutcome.Placed)
        }
        now += 2_000L
        val outcome = session.playHuman(7, 7, now)
        assertTrue(outcome is PlayOutcome.Placed)
        assertEquals(GameResult.BLACK_WIN, (outcome as PlayOutcome.Placed).result)
        assertEquals(GamePhase.FINISHED, session.phase)
        assertEquals(5, session.winningLine.size)
        assertEquals(11, session.lastPointsDelta)
        assertEquals(11, session.totalPoints)
        assertEquals(9, session.completedTurnDurationsMs.size)
        assertEquals(9 * 2_000L, session.activeDurationMs)
        assertEquals(PlayOutcome.Ignored, session.playHuman(0, 10, now + 1_000L))
    }

    @Test
    fun forbiddenRenjuMoveLosesTheGameWithoutPlacingStone() {
        val session = GomokuSession()
        session.start(rule = RuleProfile.RENJU, human = Stone.BLACK, points = 10)
        var now = 0L
        val blackMoves = listOf(7 to 4, 7 to 6, 7 to 8, 7 to 10)
        for ((index, point) in blackMoves.withIndex()) {
            now += 1_000L
            assertTrue(session.playHuman(point.first, point.second, now) is PlayOutcome.Placed)
            now += 1_000L
            assertTrue(session.playAi(0, index, now) is PlayOutcome.Placed)
        }
        now += 1_000L
        val outcome = session.playHuman(7, 7, now)
        assertEquals(PlayOutcome.Forbidden(ForbiddenReason.DOUBLE_FOUR), outcome)
        assertEquals(GamePhase.FINISHED, session.phase)
        assertEquals(GameResult.WHITE_WIN, session.result)
        assertTrue(session.board.isEmpty(7, 7))
        assertEquals(8, session.board.moveCount)
        assertEquals(-3, session.lastPointsDelta)
        assertEquals(7, session.totalPoints)
    }

    @Test
    fun aiNeverPlaysForbiddenRenjuPoint() {
        val session = GomokuSession()
        session.start(rule = RuleProfile.RENJU, human = Stone.WHITE)
        session.playAi(7, 4, 100L)
        session.playHuman(0, 0, 200L)
        session.playAi(7, 6, 300L)
        session.playHuman(0, 1, 400L)
        session.playAi(7, 8, 500L)
        session.playHuman(0, 2, 600L)
        session.playAi(7, 10, 700L)
        session.playHuman(0, 3, 800L)
        // Black to move would make a double-four at H8; the AI placement API rejects it.
        assertEquals(PlayOutcome.Invalid, session.playAi(7, 7, 900L))
        assertTrue(session.board.isEmpty(7, 7))
        assertEquals(GamePhase.PLAYING, session.phase)
    }

    @Test
    fun undoDuringAiThinkingRemovesOnlyPendingHumanMove() {
        val session = GomokuSession()
        session.start()
        session.playHuman(7, 7, 1_000L)
        assertEquals(Stone.WHITE, session.currentTurn)
        assertEquals(UndoOutcome.UndoneDuringAiThinking, session.undo(2_000L))
        assertEquals(0, session.board.moveCount)
        assertEquals(Stone.BLACK, session.currentTurn)
        assertEquals(1, session.undoCount)
        assertEquals(0L, session.currentTurnElapsedMs)
        assertFalse(session.canUndo())
    }

    @Test
    fun undoPairRemovesHumanAndAiMoves() {
        val session = GomokuSession()
        session.start(difficulty = Difficulty.NORMAL)
        session.playHuman(7, 7, 1_000L)
        session.playAi(7, 8, 2_000L)
        session.playHuman(8, 8, 3_000L)
        session.playAi(8, 9, 4_000L)
        assertEquals(4, session.board.moveCount)
        assertEquals(UndoOutcome.UndonePair, session.undo(5_000L))
        assertEquals(2, session.board.moveCount)
        assertEquals(Stone.BLACK, session.currentTurn)
        assertEquals(1, session.undoCount)
        assertNotNull(session.board.lastMove())
        assertEquals(7 to 8, session.board.lastMove()?.let { it.row to it.col })
    }

    @Test
    fun aiOpeningMoveWithoutHumanMoveCannotBeUndone() {
        val session = GomokuSession()
        session.start(human = Stone.WHITE)
        session.playAi(7, 7, 1_000L)
        assertEquals(1, session.board.moveCount)
        assertFalse(session.canUndo())
        assertEquals(UndoOutcome.NotAllowed, session.undo(2_000L))
        assertEquals(1, session.board.moveCount)

        session.playHuman(7, 8, 3_000L)
        assertEquals(UndoOutcome.UndoneDuringAiThinking, session.undo(4_000L))
        assertEquals(1, session.board.moveCount)
        assertEquals(Stone.BLACK, session.board.lastMove()?.stone)
        assertEquals(Stone.WHITE, session.currentTurn)
    }

    @Test
    fun undoIsUnlimitedAcrossDifficulties() {
        for (difficulty in Difficulty.entries) {
            val session = GomokuSession()
            session.start(difficulty = difficulty)
            repeat(5) { index ->
                session.playHuman(7, 7, (index * 3 + 1) * 1_000L)
                assertEquals(UndoOutcome.UndoneDuringAiThinking, session.undo((index * 3 + 2) * 1_000L))
            }
            assertEquals(5, session.undoCount)
            session.playHuman(7, 7, 20_000L)
            assertTrue(session.canUndo())
            assertEquals(UndoOutcome.UndoneDuringAiThinking, session.undo(21_000L))
        }
    }

    @Test
    fun timersExcludeUserPauseAndBackgroundTime() {
        val session = GomokuSession()
        session.start(now = 0L)
        session.tick(5_000L)
        assertEquals(5_000L, session.activeDurationMs)
        assertEquals(5_000L, session.currentTurnElapsedMs)

        session.setUserPaused(true, 5_000L)
        assertEquals(GamePhase.PAUSED, session.phase)
        session.tick(15_000L)
        assertEquals(5_000L, session.activeDurationMs)
        session.setUserPaused(false, 15_000L)
        assertEquals(GamePhase.PLAYING, session.phase)
        session.tick(17_000L)
        assertEquals(7_000L, session.activeDurationMs)

        session.setAppActive(false, 17_000L)
        session.tick(27_000L)
        assertEquals(7_000L, session.activeDurationMs)
        session.setAppActive(true, 27_000L)
        session.tick(29_000L)
        assertEquals(9_000L, session.activeDurationMs)

        session.playHuman(7, 7, 29_000L)
        assertEquals(9_000L, session.thinkingMsFor(Stone.BLACK))
        assertEquals(listOf(9_000L), session.completedTurnDurationsMs)
        assertEquals(0L, session.currentTurnElapsedMs)
    }

    @Test
    fun slowMoveAlertLevelsAtThirtySecondSteps() {
        val session = GomokuSession()
        session.start(now = 0L)
        session.tick(29_999L)
        assertEquals(0, session.slowMoveLevel())
        session.tick(30_000L)
        assertEquals(1, session.slowMoveLevel())
        session.tick(59_999L)
        assertEquals(1, session.slowMoveLevel())
        session.tick(60_000L)
        assertEquals(2, session.slowMoveLevel())
        session.tick(90_000L)
        assertEquals(3, session.slowMoveLevel())

        session.setUserPaused(true, 90_000L)
        assertEquals(0, session.slowMoveLevel())
        session.setUserPaused(false, 90_000L)
        session.setAppActive(false, 90_000L)
        assertEquals(0, session.slowMoveLevel())
        session.setAppActive(true, 90_000L)
        assertEquals(3, session.slowMoveLevel())
        session.playHuman(7, 7, 91_000L)
        assertEquals(0, session.slowMoveLevel())
    }

    @Test
    fun meanThinkingTimeKeepsUndoneTurnsAndExcludesCancelledSearch() {
        val session = GomokuSession()
        session.start(difficulty = Difficulty.EASY, human = Stone.BLACK, now = 0L)
        session.playHuman(7, 3, 1_000L)
        // Cancel the AI turn during search; that cancelled turn must not enter the mean.
        assertEquals(UndoOutcome.UndoneDuringAiThinking, session.undo(60_000L))
        var now = 61_000L
        for (col in 3..6) {
            session.playHuman(7, col, now)
            now += 1_000L
            session.playAi(0, col - 3, now)
            now += 1_000L
        }
        session.playHuman(7, 7, now)
        assertEquals(GameResult.BLACK_WIN, session.result)
        assertTrue(session.completedTurnDurationsMs.all { it == 1_000L })
        // Nine turns in the finished game plus the undone human turn (kept in the mean).
        assertEquals(10, session.completedTurnDurationsMs.size)
        // 10 * (1 - 0.20) * 1.10 = 8.8 -> 9, so the cancelled 59s wait was excluded.
        assertEquals(9, session.lastPointsDelta)
        assertEquals(1, session.undoCount)
    }

    @Test
    fun resignAppliesLossOnceAndClampsPoints() {
        val session = GomokuSession()
        session.start(difficulty = Difficulty.NORMAL, now = 0L, points = 2)
        session.tick(1_000L)
        session.resign(2_000L)
        assertEquals(GamePhase.FINISHED, session.phase)
        assertEquals(GameResult.WHITE_WIN, session.result)
        assertEquals(-5, session.lastPointsDelta)
        assertEquals(0, session.totalPoints)
        session.resign(3_000L)
        assertEquals(-5, session.lastPointsDelta)
        assertEquals(0, session.totalPoints)
    }

    @Test
    fun snapshotRestorePreservesBoardAndTimers() {
        val session = GomokuSession()
        session.start(
            difficulty = Difficulty.HARD,
            rule = RuleProfile.RENJU,
            human = Stone.BLACK,
            now = 0L,
            points = 42,
        )
        session.playHuman(7, 7, 1_500L)
        session.playAi(7, 8, 3_000L)
        session.tick(4_000L)
        val snapshot = session.snapshot()

        val restored = GomokuSession()
        assertTrue(restored.restore(snapshot, 10_000L))
        assertEquals(session.ruleProfile, restored.ruleProfile)
        assertEquals(session.difficulty, restored.difficulty)
        assertEquals(session.humanStone, restored.humanStone)
        assertEquals(session.phase, restored.phase)
        assertEquals(session.currentTurn, restored.currentTurn)
        assertEquals(session.board.hash, restored.board.hash)
        assertEquals(session.board.moveHistory(), restored.board.moveHistory())
        assertEquals(session.undoCount, restored.undoCount)
        assertEquals(session.thinkingMsFor(Stone.BLACK), restored.thinkingMsFor(Stone.BLACK))
        assertEquals(session.thinkingMsFor(Stone.WHITE), restored.thinkingMsFor(Stone.WHITE))
        assertEquals(session.activeDurationMs, restored.activeDurationMs)
        assertEquals(session.completedTurnDurationsMs, restored.completedTurnDurationsMs)
        assertEquals(session.totalPoints, restored.totalPoints)
        assertEquals(session.gameId, restored.gameId)
        // Restored clock starts at nowMs; time spent dead is not counted.
        restored.tick(11_000L)
        assertEquals(session.activeDurationMs + 1_000L, restored.activeDurationMs)
    }

    @Test
    fun corruptSnapshotFailsClosed() {
        val valid = GomokuSession().apply { start() }.snapshot()
        val session = GomokuSession()
        assertFalse(session.restore(valid.copy(ruleProfile = "UNKNOWN"), 0L))
        assertFalse(session.restore(valid.copy(humanStone = Stone.EMPTY.value), 0L))
        assertFalse(session.restore(valid.copy(moves = listOf(SavedMove(7, 7, 1), SavedMove(7, 7, 2))), 0L))
        assertNull(session.result)
    }

    @Test
    fun leaveGameReturnsToSetupAndClearsResult() {
        val session = GomokuSession()
        session.start(points = 5)
        session.playHuman(7, 7, 1_000L)
        session.leaveGame(2_000L)
        assertEquals(GamePhase.SETUP, session.phase)
        assertNull(session.result)
        assertNull(session.lastPointsDelta)
        assertTrue(session.winningLine.isEmpty())
    }
}
