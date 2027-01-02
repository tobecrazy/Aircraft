package com.young.gomoku.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelMoveSelectorTest {

    @Test
    fun emptyBoardYieldsCentreCandidate() {
        val candidates = ModelMoveSelector.topCandidates(Board(RuleProfile.FREESTYLE), Stone.BLACK)
        assertEquals(listOf(Point(CENTER, CENTER)), candidates)
    }

    @Test
    fun candidatesAreEmptyNeighboursWithinLimit() {
        val board = Board(RuleProfile.FREESTYLE)
        board.place(7, 7, Stone.BLACK)
        board.place(0, 0, Stone.WHITE)
        val candidates = ModelMoveSelector.topCandidates(board, Stone.BLACK)
        assertTrue(candidates.isNotEmpty())
        assertTrue(candidates.size <= ModelMoveSelector.DEFAULT_CANDIDATE_LIMIT)
        for (point in candidates) {
            assertTrue(board.stoneAt(point.row, point.col) == Stone.EMPTY)
            assertTrue(board.neighbors[point.index] > 0)
        }
    }

    @Test
    fun ownFourForcesImmediateWin() {
        val board = Board(RuleProfile.FREESTYLE)
        for (col in 7..10) board.place(7, col, Stone.BLACK)
        board.place(0, 0, Stone.WHITE)
        board.place(2, 2, Stone.WHITE)
        board.place(4, 4, Stone.WHITE)
        val forced = ModelMoveSelector.findForcedMove(board, Stone.BLACK)
        assertEquals(Point(7, 6), forced)
    }

    @Test
    fun opponentFourForcesBlock() {
        val board = Board(RuleProfile.FREESTYLE)
        for (col in 7..10) board.place(7, col, Stone.BLACK)
        board.place(0, 0, Stone.WHITE)
        board.place(2, 2, Stone.WHITE)
        board.place(4, 4, Stone.WHITE)
        val forced = ModelMoveSelector.findForcedMove(board, Stone.WHITE)
        assertTrue(forced == Point(7, 6) || forced == Point(7, 11))
    }

    @Test
    fun noForcedMoveWhenNoThreat() {
        val board = Board(RuleProfile.FREESTYLE)
        board.place(7, 7, Stone.BLACK)
        board.place(0, 0, Stone.WHITE)
        assertNull(ModelMoveSelector.findForcedMove(board, Stone.WHITE))
    }
}
