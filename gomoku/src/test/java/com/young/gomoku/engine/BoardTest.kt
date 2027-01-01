package com.young.gomoku.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardTest {

    @Test
    fun placeUndoRestoresHashScoresAndNeighbors() {
        val board = Board(RuleProfile.RENJU)
        val emptyHash = board.hash
        val emptyScores = listOf(board.scoreFor(Stone.BLACK), board.scoreFor(Stone.WHITE))
        board.place(7, 7, Stone.BLACK)
        board.place(7, 8, Stone.WHITE)
        board.place(8, 8, Stone.BLACK)
        val hashAfterThree = board.hash
        val copy = board.copy()
        assertEquals(hashAfterThree, copy.hash)
        assertEquals(board.scoreFor(Stone.BLACK), copy.scoreFor(Stone.BLACK))

        val undone = board.undo()
        assertEquals(Move(8, 8, Stone.BLACK), undone)
        board.undo()
        board.undo()
        assertEquals(emptyHash, board.hash)
        assertEquals(emptyScores, listOf(board.scoreFor(Stone.BLACK), board.scoreFor(Stone.WHITE)))
        assertEquals(0, board.moveCount)
        assertTrue(board.neighbors.all { it == 0 })

        board.place(7, 7, Stone.BLACK)
        board.place(7, 8, Stone.WHITE)
        board.place(8, 8, Stone.BLACK)
        assertEquals(hashAfterThree, board.hash)
        assertEquals(copy.scoreFor(Stone.BLACK), board.scoreFor(Stone.BLACK))
        assertEquals(copy.scoreFor(Stone.WHITE), board.scoreFor(Stone.WHITE))
    }

    @Test
    fun zobristHashIsOrderIndependentForSameStones() {
        val a = Board()
        a.place(7, 7, Stone.BLACK)
        a.place(7, 8, Stone.WHITE)
        val b = Board()
        b.place(7, 8, Stone.WHITE)
        b.place(7, 7, Stone.BLACK)
        assertEquals(a.hash, b.hash)
    }

    @Test
    fun patternTableRecognisesEdgeAndOpenShapes() {
        // Encode a 9-cell window around a centre stone: four own stones with
        // blockers on one side is a simple four; empties on both sides is open four.
        fun encode(vararg digits: Int): Int {
            var code = 0
            for (i in 0..7) code += digits[i] * PatternTable.POW3[i]
            return code
        }
        // offsets: -4 -3 -2 -1 | +1 +2 +3 +4 ; blockers are 2
        val closedFour = encode(2, 2, 2, 1, 1, 1, 0, 2)
        val openFour = encode(2, 2, 0, 1, 1, 1, 0, 2)
        val openThree = encode(2, 0, 0, 1, 1, 0, 0, 2)
        assertEquals(PatternCategory.FOUR, PatternTable.category(closedFour))
        assertEquals(PatternCategory.OPEN_FOUR, PatternTable.category(openFour))
        assertEquals(PatternCategory.OPEN_THREE, PatternTable.category(openThree))
        assertTrue(PatternTable.score(openFour) > PatternTable.score(closedFour))
        assertTrue(PatternTable.score(closedFour) > PatternTable.score(openThree))
    }

    @Test
    fun evaluationPrefersStrongerShape() {
        val openFourBoard = Board()
        openFourBoard.place(7, 5, Stone.BLACK)
        openFourBoard.place(7, 6, Stone.BLACK)
        openFourBoard.place(7, 7, Stone.BLACK)
        openFourBoard.place(7, 8, Stone.BLACK)
        val threeBoard = Board()
        threeBoard.place(7, 5, Stone.BLACK)
        threeBoard.place(7, 6, Stone.BLACK)
        threeBoard.place(7, 7, Stone.BLACK)
        assertTrue(openFourBoard.evaluate(Stone.BLACK) > threeBoard.evaluate(Stone.BLACK))
    }

    @Test
    fun winningLineAtOnlyReportsRunsThroughTheMove() {
        val board = Board(RuleProfile.FREESTYLE)
        board.place(0, 0, Stone.BLACK)
        board.place(0, 1, Stone.BLACK)
        board.place(0, 2, Stone.BLACK)
        board.place(0, 3, Stone.BLACK)
        board.place(0, 4, Stone.BLACK)
        val line = board.winningLineAt(0, 4, Stone.BLACK)
        assertNotNull(line)
        assertEquals(5, line?.size)
        assertEquals(Point(0, 0), line?.first())
    }
}
