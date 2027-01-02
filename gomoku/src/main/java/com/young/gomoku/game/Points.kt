package com.young.gomoku.game

import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.Stone
import java.math.BigDecimal
import java.math.RoundingMode

data class PointsBase(val win: Int, val draw: Int, val loss: Int)

object PointsCalculator {
    fun base(difficulty: Difficulty): PointsBase = when (difficulty) {
        Difficulty.EASY -> PointsBase(win = 10, draw = 2, loss = -3)
        Difficulty.NORMAL -> PointsBase(win = 25, draw = 5, loss = -5)
        Difficulty.HARD -> PointsBase(win = 50, draw = 10, loss = -8)
    }

    fun roundHalfUp(value: BigDecimal): Int = value.setScale(0, RoundingMode.HALF_UP).toInt()

    fun delta(
        difficulty: Difficulty,
        result: GameResult,
        humanStone: Stone,
        undoCount: Int,
        completedTurnDurationsMs: List<Long>,
    ): Int {
        val base = base(difficulty)
        val humanWon = (result == GameResult.BLACK_WIN && humanStone == Stone.BLACK) ||
            (result == GameResult.WHITE_WIN && humanStone == Stone.WHITE)
        return when {
            result == GameResult.DRAW -> base.draw
            !humanWon -> base.loss
            else -> {
                val meanMs = if (completedTurnDurationsMs.isEmpty()) {
                    0.0
                } else {
                    completedTurnDurationsMs.sum().toDouble() / completedTurnDurationsMs.size
                }
                val fastBonus = if (meanMs < 10_000.0) 0.10 else 0.0
                val undoPenalty = BigDecimal("0.20").multiply(BigDecimal(minOf(undoCount, 3)))
                val multiplier = BigDecimal.ONE
                    .subtract(undoPenalty)
                    .multiply(BigDecimal.ONE.add(BigDecimal.valueOf(fastBonus)))
                roundHalfUp(BigDecimal(base.win).multiply(multiplier))
            }
        }
    }

    fun apply(currentTotal: Int, delta: Int): Int = maxOf(0, currentTotal + delta)
}
