package com.young.gomoku.game

import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.Stone
import org.junit.Assert.assertEquals
import org.junit.Test

class PointsTest {

    @Test
    fun baseValuesMatchPlan() {
        assertEquals(PointsBase(10, 2, -3), PointsCalculator.base(Difficulty.EASY))
        assertEquals(PointsBase(25, 5, -5), PointsCalculator.base(Difficulty.NORMAL))
        assertEquals(PointsBase(50, 10, -8), PointsCalculator.base(Difficulty.HARD))
    }

    @Test
    fun winAppliesFastBonusOnlyUnderTenSecondMean() {
        assertEquals(11, win(Difficulty.EASY, 9_999L))
        assertEquals(10, win(Difficulty.EASY, 10_000L))
        assertEquals(28, win(Difficulty.NORMAL, 1_000L))
        assertEquals(55, win(Difficulty.HARD, 1_000L))
    }

    @Test
    fun winPenalisesUndoCountCappedAtThree() {
        assertEquals(20, win(Difficulty.NORMAL, 10_000L, undoCount = 1))
        assertEquals(15, win(Difficulty.NORMAL, 10_000L, undoCount = 2))
        assertEquals(10, win(Difficulty.NORMAL, 10_000L, undoCount = 3))
        assertEquals(10, win(Difficulty.NORMAL, 10_000L, undoCount = 7))
    }

    @Test
    fun winRoundsHalfUpWithCombinedMultipliers() {
        // 25 * (1 - 0.40) * 1.10 = 16.5 -> 17 with HALF_UP.
        assertEquals(17, win(Difficulty.NORMAL, 1_000L, undoCount = 2))
        // 10 * (1 - 0.20) * 1.10 = 8.8 -> 9.
        assertEquals(9, win(Difficulty.EASY, 1_000L, undoCount = 1))
        // 50 * (1 - 0.60) * 1.10 = 22.0.
        assertEquals(22, win(Difficulty.HARD, 1_000L, undoCount = 3))
    }

    @Test
    fun drawAndLossUseBaseDeltaRegardlessOfUndoAndSpeed() {
        assertEquals(
            5,
            PointsCalculator.delta(
                Difficulty.NORMAL,
                GameResult.DRAW,
                Stone.BLACK,
                undoCount = 3,
                completedTurnDurationsMs = listOf(1_000L),
            ),
        )
        assertEquals(
            -5,
            PointsCalculator.delta(
                Difficulty.NORMAL,
                GameResult.WHITE_WIN,
                Stone.BLACK,
                undoCount = 0,
                completedTurnDurationsMs = listOf(1_000L),
            ),
        )
        assertEquals(
            -8,
            PointsCalculator.delta(
                Difficulty.HARD,
                GameResult.BLACK_WIN,
                Stone.WHITE,
                undoCount = 3,
                completedTurnDurationsMs = listOf(1_000L),
            ),
        )
        assertEquals(
            25,
            PointsCalculator.delta(
                Difficulty.NORMAL,
                GameResult.WHITE_WIN,
                Stone.WHITE,
                undoCount = 0,
                completedTurnDurationsMs = listOf(10_000L),
            ),
        )
    }

    @Test
    fun totalPointsNeverFallBelowZero() {
        assertEquals(0, PointsCalculator.apply(2, -3))
        assertEquals(7, PointsCalculator.apply(10, -3))
        assertEquals(15, PointsCalculator.apply(10, 5))
    }

    private fun win(
        difficulty: Difficulty,
        turnMs: Long,
        undoCount: Int = 0,
    ): Int = PointsCalculator.delta(
        difficulty = difficulty,
        result = GameResult.BLACK_WIN,
        humanStone = Stone.BLACK,
        undoCount = undoCount,
        completedTurnDurationsMs = listOf(turnMs),
    )
}
