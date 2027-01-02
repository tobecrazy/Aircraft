package com.young.gomoku.ai

import com.young.gomoku.engine.Board
import com.young.gomoku.engine.Point
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Stone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GomokuModelAdvisorTest {

    @Test
    fun promptDescribesBoardSideAndRules() {
        val board = Board(RuleProfile.RENJU)
        board.place(7, 7, Stone.BLACK)
        board.place(7, 8, Stone.WHITE)

        val prompt = buildGomokuPrompt(board, Stone.BLACK, RuleProfile.RENJU)

        assertTrue(prompt.contains("Black (X)"))
        assertTrue(prompt.contains("Renju"))
        assertTrue(prompt.contains("double-four"))
        assertTrue(prompt.contains("A B C"))
        assertTrue(prompt.contains("15 "))
        assertTrue(prompt.contains("for example"))
        assertTrue(prompt.contains("last line"))
        // H8 row (index 7) carries both stones.
        val rowLine = prompt.lineSequence().first { it.trimStart().startsWith("8 ") }
        assertTrue(rowLine.contains("X"))
        assertTrue(rowLine.contains("O"))
    }

    @Test
    fun promptUsesFreestyleWordingAndWhiteSide() {
        val prompt = buildGomokuPrompt(Board(RuleProfile.FREESTYLE), Stone.WHITE, RuleProfile.FREESTYLE)
        assertTrue(prompt.contains("White (O)"))
        assertTrue(prompt.contains("Free-style"))
    }

    @Test
    fun parsesPlainCoordinate() {
        assertEquals(Point(7, 7), parseModelMove("H8", Board(RuleProfile.FREESTYLE), Stone.BLACK))
    }

    @Test
    fun parsesCoordinateInsideSentenceAndWhitespace() {
        val board = Board(RuleProfile.FREESTYLE)
        assertEquals(Point(7, 7), parseModelMove("Best move: h 8.", board, Stone.BLACK))
        assertEquals(Point(8, 8), parseModelMove("I play I9 now", board, Stone.BLACK))
    }

    @Test
    fun skipsOccupiedAndIllegalPointsAndUsesLaterCoordinate() {
        val board = Board(RuleProfile.FREESTYLE)
        board.place(7, 7, Stone.BLACK)
        assertEquals(Point(8, 8), parseModelMove("H8 is taken, play I9", board, Stone.BLACK))
    }

    @Test
    fun ignoresOutOfRangeAndMalformedCoordinates() {
        val board = Board(RuleProfile.FREESTYLE)
        assertNull(parseModelMove("P1", board, Stone.BLACK))
        assertNull(parseModelMove("H16", board, Stone.BLACK))
        assertNull(parseModelMove("no coordinate here", board, Stone.BLACK))
        assertNull(parseModelMove(null, board, Stone.BLACK))
        assertNull(parseModelMove("", board, Stone.BLACK))
    }

    @Test
    fun renjuForbiddenPointIsRejected() {
        val board = Board(RuleProfile.RENJU)
        val blackMoves = listOf(7 to 4, 7 to 6, 7 to 8, 7 to 10)
        for ((index, point) in blackMoves.withIndex()) {
            board.place(point.first, point.second, Stone.BLACK)
            board.place(0, index, Stone.WHITE)
        }
        // H8 would be a double-four for Black.
        assertNull(parseModelMove("H8", board, Stone.BLACK))
        assertEquals(Point(5, 7), parseModelMove("H6", board, Stone.BLACK))
    }

    @Test
    fun promptListsCandidatePoints() {
        val board = Board(RuleProfile.FREESTYLE)
        val prompt = buildGomokuPrompt(
            board,
            Stone.WHITE,
            RuleProfile.FREESTYLE,
            listOf(Point(7, 7), Point(6, 6)),
        )
        assertTrue(prompt.contains("Consider only these candidate points: H8, G7"))
        assertTrue(prompt.contains("last line"))
    }

    @Test
    fun promptWithoutCandidatesOmitsCandidateLine() {
        val prompt = buildGomokuPrompt(Board(RuleProfile.FREESTYLE), Stone.BLACK, RuleProfile.FREESTYLE)
        assertTrue(!prompt.contains("candidate points"))
    }

    @Test
    fun parsesLastCoordinateAndRestrictsToCandidates() {
        val board = Board(RuleProfile.FREESTYLE)
        val candidates = listOf(Point(7, 7), Point(8, 8))
        // The model analyses G7 but finally picks I9: the last coordinate wins.
        assertEquals(
            Point(8, 8),
            parseModelMove("G7 looks fine.\nI choose I9", board, Stone.BLACK, candidates)
        )
        // A coordinate outside the candidate list is rejected.
        assertNull(parseModelMove("H8", board, Stone.BLACK, listOf(Point(8, 8))))
    }
}
