package com.young.gomoku.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SearchTest {

    private val engine = SearchEngine()

    @Test
    fun everyLevelOpensAtCenterOnEmptyBoard() {
        for (difficulty in Difficulty.entries) {
            val result = engine.search(
                Board(RuleProfile.FREESTYLE),
                Stone.BLACK,
                DifficultySettings.config(difficulty),
                random = Random(1),
            )
            assertEquals(Point(7, 7), result.move)
            assertFalse(result.provenWin)
        }
    }

    @Test
    fun everyLevelTakesAnImmediateFive() {        val board = Board(RuleProfile.FREESTYLE)
        for (col in 3..6) board.place(7, col, Stone.BLACK)
        board.place(7, 2, Stone.WHITE)
        board.place(0, 0, Stone.WHITE)
        for (difficulty in Difficulty.entries) {
            val result = engine.search(
                board,
                Stone.BLACK,
                DifficultySettings.config(difficulty),
                random = Random(1),
            )
            assertEquals(Point(7, 7), result.move)
            assertTrue(result.provenWin)
        }
    }

    @Test
    fun everyLevelBlocksAnImmediateFive() {
        val board = Board(RuleProfile.FREESTYLE)
        for (col in 3..6) board.place(7, col, Stone.WHITE)
        board.place(7, 2, Stone.BLACK)
        board.place(0, 0, Stone.BLACK)
        for (difficulty in Difficulty.entries) {
            val result = engine.search(
                board,
                Stone.BLACK,
                DifficultySettings.config(difficulty),
                random = Random(1),
            )
            assertEquals(Point(7, 7), result.move)
        }
    }

    @Test
    fun takingOwnFiveBeatsBlockingOpponentsFive() {
        val board = Board(RuleProfile.FREESTYLE)
        for (col in 3..6) board.place(7, col, Stone.BLACK)
        board.place(7, 2, Stone.WHITE)
        for (col in 3..6) board.place(10, col, Stone.WHITE)
        val result = engine.search(board, Stone.BLACK, DifficultySettings.config(Difficulty.NORMAL), random = Random(1))
        assertEquals(Point(7, 7), result.move)
        assertTrue(result.provenWin)
    }

    @Test
    fun engineCreatesOpenFourWhenAvailable() {
        val board = Board(RuleProfile.FREESTYLE)
        board.place(7, 5, Stone.BLACK)
        board.place(7, 6, Stone.BLACK)
        board.place(7, 7, Stone.BLACK)
        board.place(0, 0, Stone.WHITE)
        val result = engine.search(board, Stone.BLACK, DifficultySettings.config(Difficulty.NORMAL), random = Random(1))
        assertNotNull(result.move)
        assertTrue(result.provenWin)
        assertEquals("open-four", result.engine)
    }

    @Test
    fun shallowSearchIsNotReportedAsProof() {
        val board = Board(RuleProfile.FREESTYLE)
        board.place(7, 7, Stone.BLACK)
        board.place(7, 8, Stone.WHITE)
        val result = engine.search(board, Stone.BLACK, DifficultySettings.config(Difficulty.EASY), random = Random(1))
        assertNotNull(result.move)
        assertFalse(result.provenWin)
        assertTrue(result.depth <= DifficultySettings.config(Difficulty.EASY).maxDepth)
    }

    @Test
    fun renjuBlackSearchNeverPlaysForbiddenPoint() {
        val board = Board(RuleProfile.RENJU)
        board.place(7, 4, Stone.BLACK)
        board.place(7, 6, Stone.BLACK)
        board.place(7, 8, Stone.BLACK)
        board.place(7, 10, Stone.BLACK)
        board.place(0, 0, Stone.WHITE)
        assertEquals(ForbiddenReason.DOUBLE_FOUR, Rules.forbiddenReason(board, 7, 7))
        val result = engine.search(board, Stone.BLACK, DifficultySettings.config(Difficulty.NORMAL), random = Random(2))
        val move = result.move
        assertNotNull(move)
        if (move != null) {
            assertTrue(Rules.isLegal(board, move.row, move.col, Stone.BLACK))
        }
    }

    @Test
    fun cancelledSearchReturnsLegalMoveWithoutClaimingDepth() {
        val board = Board(RuleProfile.FREESTYLE)
        board.place(7, 7, Stone.BLACK)
        board.place(7, 8, Stone.WHITE)
        val result = engine.search(
            board,
            Stone.BLACK,
            DifficultySettings.config(Difficulty.NORMAL),
            random = Random(1),
            isCancelled = { true },
        )
        val move = result.move
        assertNotNull(move)
        if (move != null) {
            assertTrue(Rules.isLegal(board, move.row, move.col, Stone.BLACK))
        }
        assertEquals(0, result.depth)
    }

    @Test
    fun timeoutStopsSearchPromptly() {
        val board = Board(RuleProfile.FREESTYLE)
        val moves = listOf(
            7 to 7, 7 to 8, 6 to 7, 8 to 7, 6 to 8, 8 to 8, 5 to 7, 9 to 7,
            5 to 8, 9 to 8, 6 to 6, 8 to 9,
        )
        moves.forEachIndexed { i, (r, c) -> board.place(r, c, if (i % 2 == 0) Stone.BLACK else Stone.WHITE) }
        val config = DifficultySettings.config(Difficulty.HARD).copy(timeLimitMs = 80, vcfBudgetMs = 0, vctBudgetMs = 0)
        val start = System.nanoTime()
        val result = engine.search(board, Stone.BLACK, config, random = Random(3))
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertNotNull(result.move)
        assertTrue("Search overshot budget by too much: ${elapsedMs}ms", elapsedMs < 100)
    }

    @Test
    fun difficultySettingsMatchPlan() {
        val easy = DifficultySettings.config(Difficulty.EASY)
        val normal = DifficultySettings.config(Difficulty.NORMAL)
        val hard = DifficultySettings.config(Difficulty.HARD)
        assertEquals(2, easy.maxDepth)
        assertEquals(8, easy.maxCandidates)
        assertEquals(300L, easy.timeLimitMs)
        assertFalse(easy.useVcf)
        assertEquals(RandomnessMode.WEIGHTED_TOP3, easy.randomness)
        assertEquals(6, normal.maxDepth)
        assertEquals(14, normal.maxCandidates)
        assertEquals(1000L, normal.timeLimitMs)
        assertEquals(400L, normal.vcfBudgetMs)
        assertTrue(normal.useVcf)
        assertTrue(normal.useVct)
        assertEquals(4, normal.vctDepth)
        assertEquals(RandomnessMode.NEAR_EQUAL, normal.randomness)
        assertEquals(12, hard.maxDepth)
        assertEquals(20, hard.maxCandidates)
        assertEquals(3000L, hard.timeLimitMs)
        assertTrue(hard.useVcf && hard.useVct && hard.usePvs)
        assertEquals(RandomnessMode.NONE, hard.randomness)
    }

    @Test
    fun quiescenceResolvesDoubleFourAtDepthOne() {
        val board = Board(RuleProfile.FREESTYLE)
        for (col in 3..5) board.place(7, col, Stone.BLACK)
        for (row in 3..5) board.place(row, 7, Stone.BLACK)
        board.place(7, 2, Stone.WHITE)
        board.place(2, 7, Stone.WHITE)
        // H8 creates two separate fours; without quiescence a depth-1 leaf
        // cannot see that one of them is unstoppable.
        val config = DifficultySettings.config(Difficulty.EASY).copy(
            maxDepth = 1,
            randomness = RandomnessMode.NONE,
        )
        val result = engine.search(board, Stone.BLACK, config, random = Random(1))
        assertEquals(Point(7, 7), result.move)
        assertTrue("expected a mate score, got ${result.score}", result.score > 1_000_000)
    }
}
