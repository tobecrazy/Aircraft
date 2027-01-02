package com.young.gomoku.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {

    private fun Board.black(vararg points: Pair<Int, Int>) = apply {
        points.forEach { (r, c) -> check(place(r, c, Stone.BLACK)) }
    }

    private fun Board.white(vararg points: Pair<Int, Int>) = apply {
        points.forEach { (r, c) -> check(place(r, c, Stone.WHITE)) }
    }

    @Test
    fun freestyleFiveWinsInAllFourDirections() {
        val directions = listOf(
            listOf(7 to 3, 7 to 4, 7 to 5, 7 to 6, 7 to 7),
            listOf(3 to 7, 4 to 7, 5 to 7, 6 to 7, 7 to 7),
            listOf(3 to 3, 4 to 4, 5 to 5, 6 to 6, 7 to 7),
            listOf(3 to 11, 4 to 10, 5 to 9, 6 to 8, 7 to 7),
        )
        for (line in directions) {
            val board = Board(RuleProfile.FREESTYLE)
            line.forEach { (r, c) -> board.place(r, c, Stone.BLACK) }
            val last = line.last()
            assertNotNull(board.winningLineAt(last.first, last.second, Stone.BLACK))
        }
    }

    @Test
    fun freestyleWinsAtBoardEdges() {
        val board = Board(RuleProfile.FREESTYLE)
        board.place(0, 0, Stone.WHITE)
        board.place(0, 1, Stone.WHITE)
        board.place(0, 2, Stone.WHITE)
        board.place(0, 3, Stone.WHITE)
        board.place(0, 4, Stone.WHITE)
        val line = board.winningLineAt(0, 4, Stone.WHITE)
        assertNotNull(line)
        assertEquals(5, line?.size)
        assertEquals(Point(0, 0), line?.first())
    }

    @Test
    fun renjuBlackOverlineIsForbiddenAndNotAWin() {
        val board = Board(RuleProfile.RENJU).black(
            7 to 3, 7 to 4, 7 to 5, 7 to 6, 7 to 8,
        )
        assertNull(board.winningLineAt(7, 7, Stone.BLACK).also {
            // winningLineAt only inspects the stone already placed, so place it after checking legality below.
        })
        assertEquals(ForbiddenReason.OVERLINE, Rules.forbiddenReason(board, 7, 7))
        assertTrue(board.place(7, 7, Stone.BLACK))
        assertNull(board.winningLineAt(7, 7, Stone.BLACK))
    }

    @Test
    fun renjuWhiteOverlineWins() {
        val board = Board(RuleProfile.RENJU).white(
            7 to 3, 7 to 4, 7 to 5, 7 to 6, 7 to 8,
        )
        assertTrue(board.place(7, 7, Stone.WHITE))
        assertNotNull(board.winningLineAt(7, 7, Stone.WHITE))
    }

    @Test
    fun renjuExactFiveWins() {
        val board = Board(RuleProfile.RENJU).black(
            7 to 3, 7 to 4, 7 to 5, 7 to 6,
        )
        assertEquals(ForbiddenReason.NONE, Rules.forbiddenReason(board, 7, 7))
        assertTrue(Rules.isLegal(board, 7, 7, Stone.BLACK))
        assertTrue(board.place(7, 7, Stone.BLACK))
        assertNotNull(board.winningLineAt(7, 7, Stone.BLACK))
    }

    @Test
    fun renjuDoubleFourOnOneLineIsForbidden() {
        // Row: E8, G8, I8, K8 with H8 played yields B.BBB.B in that line:
        // filling F8 or J8 completes two different fours in the same direction.
        val board = Board(RuleProfile.RENJU).black(
            7 to 4, 7 to 6, 7 to 8, 7 to 10,
        )
        assertEquals(ForbiddenReason.DOUBLE_FOUR, Rules.forbiddenReason(board, 7, 7))
    }

    @Test
    fun renjuDoubleThreeIsForbidden() {
        val board = Board(RuleProfile.RENJU).black(
            7 to 5, 7 to 6,
            5 to 7, 6 to 7,
        )
        assertEquals(ForbiddenReason.DOUBLE_THREE, Rules.forbiddenReason(board, 7, 7))
    }

    @Test
    fun renjuFalseThreeExtensionForbiddenByOverlineIsNotCounted() {
        // H8 creates apparent threes on row 8 (gap J8) and column H (gap I8),
        // but both completion points are forbidden by an overline elsewhere.
        // A diagonal open three remains, so the move is still legal (not double-three).
        val board = Board(RuleProfile.RENJU).black(
            7 to 6, 7 to 9,
            6 to 7, 9 to 7,
            4 to 8, 5 to 8, 6 to 8, 8 to 8, 9 to 8,
            8 to 4, 8 to 5, 8 to 6, 8 to 9,
        )
        assertEquals(ForbiddenReason.OVERLINE, Rules.forbiddenReason(board, 7, 8))
        assertEquals(ForbiddenReason.OVERLINE, Rules.forbiddenReason(board, 8, 7))
        assertEquals(ForbiddenReason.NONE, Rules.forbiddenReason(board, 7, 7))
    }

    @Test
    fun renjuFalseThreeWithForbiddenExtensionIsNotCounted() {
        // H8 creates an apparent horizontal three G8-H8-_8-J8 whose only open-four
        // completion is I8. I8 is a double-four for Black, so that three is false;
        // the vertical H6-H7-H8 three is real, leaving H8 legal (not double-three).
        val board = Board(RuleProfile.RENJU).black(
            7 to 6, 7 to 9,
            5 to 7, 6 to 7,
            4 to 8, 5 to 8, 6 to 8,
        )
        val withH8 = board.copy()
        assertTrue(withH8.place(7, 7, Stone.BLACK))
        assertEquals(ForbiddenReason.DOUBLE_FOUR, Rules.forbiddenReason(withH8, 7, 8))
        assertEquals(ForbiddenReason.NONE, Rules.forbiddenReason(board, 7, 7))
        assertTrue(Rules.isLegal(board, 7, 7, Stone.BLACK))
    }

    @Test
    fun renjuRecursiveDoubleThreeExtensionIsNotCounted() {
        // H8's horizontal three needs I8 to become a straight four, but I8 itself
        // creates two diagonal threes (and the horizontal four), making I8 a
        // forbidden double-three. Recursive legality check drops the horizontal
        // three, so H8 is legal with only the vertical real three remaining.
        val board = Board(RuleProfile.RENJU).black(
            7 to 6, 7 to 9,
            5 to 7, 6 to 7,
            8 to 9, 8 to 7, 6 to 9,
        )
        assertEquals(ForbiddenReason.DOUBLE_THREE, Rules.forbiddenReason(board, 7, 8))
        assertEquals(ForbiddenReason.NONE, Rules.forbiddenReason(board, 7, 7))
        assertTrue(Rules.isLegal(board, 7, 7, Stone.BLACK))
    }

    @Test
    fun renjuFiveOverridesForbiddenShapes() {
        // Placing H8 makes an exact horizontal five while the vertical line
        // would be an overline. Exact five takes priority and is legal.
        val board = Board(RuleProfile.RENJU).black(
            7 to 3, 7 to 4, 7 to 5, 7 to 6,
            2 to 7, 3 to 7, 4 to 7, 5 to 7, 6 to 7,
        )
        assertEquals(ForbiddenReason.NONE, Rules.forbiddenReason(board, 7, 7))
        assertTrue(Rules.isLegal(board, 7, 7, Stone.BLACK))
    }

    @Test
    fun blackBlockingWhiteFiveAtForbiddenPointIsNotLegal() {
        val board = Board(RuleProfile.RENJU)
        board.place(7, 3, Stone.WHITE)
        board.place(7, 4, Stone.WHITE)
        board.place(7, 5, Stone.WHITE)
        board.place(7, 6, Stone.WHITE)
        // H8 (7,7) would complete White's five, but for Black it is an overline.
        board.place(2, 7, Stone.BLACK)
        board.place(3, 7, Stone.BLACK)
        board.place(4, 7, Stone.BLACK)
        board.place(5, 7, Stone.BLACK)
        board.place(6, 7, Stone.BLACK)
        assertTrue(Rules.wouldWinAt(board, 7, 7, Stone.WHITE))
        assertEquals(ForbiddenReason.OVERLINE, Rules.forbiddenReason(board, 7, 7))
        assertFalse(Rules.isLegal(board, 7, 7, Stone.BLACK))
    }

    @Test
    fun immediateWinDetectionUsesRuleProfile() {
        val board = Board(RuleProfile.RENJU).black(
            7 to 3, 7 to 4, 7 to 5, 7 to 6,
        )
        board.white(7 to 2)
        assertEquals(Point(7, 7), Rules.findImmediateWin(board, Stone.BLACK))

        val overline = Board(RuleProfile.RENJU).black(
            7 to 3, 7 to 4, 7 to 5, 7 to 6, 7 to 8,
        )
        overline.white(7 to 2)
        assertNull(Rules.findImmediateWin(overline, Stone.BLACK))
        assertEquals(ForbiddenReason.OVERLINE, Rules.forbiddenReason(overline, 7, 7))
    }
}
