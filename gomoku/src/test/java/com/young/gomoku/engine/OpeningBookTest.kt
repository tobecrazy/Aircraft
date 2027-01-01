package com.young.gomoku.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningBookTest {

    @Test
    fun allEightTransformsAreInvertibleAndStayOnBoard() {
        val sample = Point(2, 13)
        for (id in 0..7) {
            val transformed = OpeningBook.transformPoint(id, sample)
            assertTrue(transformed.isValid())
            assertEquals(sample, OpeningBook.inverseTransformPoint(id, transformed))
            assertEquals(id, OpeningBook.inverseTransformId(OpeningBook.inverseTransformId(id)))
        }
        val transformedSet = (0..7).map { OpeningBook.transformPoint(it, Point(2, 3)) }.toSet()
        assertEquals(8, transformedSet.size)
    }

    @Test
    fun normalizationMapsDirectAndIndirectNeighbours() {
        val center = Point(7, 7)
        val direct = OpeningBook.normalize(center, Point(7, 8), Point(8, 7))
        assertNotNull(direct)
        assertEquals(Point(8, 7), direct?.w2)
        assertTrue((direct?.b3?.col ?: -1) - 7 >= 0)
        val inverseB3 = OpeningBook.inverseTransformPoint(direct!!.transformId, direct.b3)
        assertEquals(Point(8, 7), inverseB3)

        val indirect = OpeningBook.normalize(center, Point(8, 8), Point(9, 8))
        assertNotNull(indirect)
        assertEquals(Point(8, 8), indirect?.w2)
        val dx = (indirect?.b3?.col ?: 0) - 7
        val dy = (indirect?.b3?.row ?: 0) - 7
        assertTrue(dx >= dy)
        val inverseIndirectB3 = OpeningBook.inverseTransformPoint(indirect!!.transformId, indirect.b3)
        assertEquals(Point(9, 8), inverseIndirectB3)

        assertNull(OpeningBook.normalize(Point(6, 7), Point(7, 8), Point(8, 8)))
        assertNull(OpeningBook.normalize(center, Point(9, 7), Point(8, 8)))
        assertNull(OpeningBook.normalize(center, Point(7, 8), Point(10, 10)))
    }

    @Test
    fun allArticleOpeningsHaveValidEmptyBookPoints() {
        assertEquals(26, Openings.all.size)
        val center = Point(7, 7)
        for (opening in Openings.all) {
            val w2 = if (opening.direct) Point(8, 7) else Point(8, 8)
            val basePoints = setOf(center, w2, opening.b3)
            assertTrue("${opening.id} B3 overlaps", basePoints.size == 3)
            assertTrue("${opening.id} B3 outside central 5x5", kotlin.math.abs(opening.b3.row - 7) <= 2 && kotlin.math.abs(opening.b3.col - 7) <= 2)
            for (row in opening.rows) {
                assertTrue("${opening.id} W4 overlaps", row.w4 !in basePoints)
                for (candidate in row.candidates) {
                    assertTrue("${opening.id} point outside board", candidate.point.isValid())
                    assertTrue("${opening.id} candidate overlaps", candidate.point !in basePoints && candidate.point != row.w4)
                    assertEquals(BookStatus.UNVERIFIED, candidate.statusByProfile[RuleProfile.RENJU])
                    assertEquals(BookStatus.UNVERIFIED, candidate.statusByProfile[RuleProfile.FREESTYLE])
                }
            }
        }
    }

    @Test
    fun unverifiedOpeningEntriesNeverReachMoveSelection() {
        val opening = Openings.all.first { it.id == "D01" }
        val w2 = if (opening.direct) Point(8, 7) else Point(8, 8)
        for (profile in RuleProfile.entries) {
            for (difficulty in listOf(Difficulty.NORMAL, Difficulty.HARD)) {
                val afterB1 = Board(profile)
                afterB1.place(Point(7, 7), Stone.BLACK)
                afterB1.place(w2, Stone.WHITE)
                assertTrue(OpeningBook.bookCandidates(afterB1, Stone.BLACK, difficulty).isEmpty())

                val afterB3 = Board(profile)
                afterB3.place(Point(7, 7), Stone.BLACK)
                afterB3.place(w2, Stone.WHITE)
                afterB3.place(opening.b3, Stone.BLACK)
                assertTrue(OpeningBook.bookCandidates(afterB3, Stone.WHITE, difficulty).isEmpty())

                val afterB4 = Board(profile)
                afterB4.place(Point(7, 7), Stone.BLACK)
                afterB4.place(w2, Stone.WHITE)
                afterB4.place(opening.b3, Stone.BLACK)
                afterB4.place(opening.rows.first().w4, Stone.WHITE)
                assertTrue(OpeningBook.bookCandidates(afterB4, Stone.BLACK, difficulty).isEmpty())
            }
        }
        assertFalse(OpeningBook.isSelectable(BookStatus.UNVERIFIED))
        assertFalse(OpeningBook.isSelectable(BookStatus.REFUTED))
        assertTrue(OpeningBook.isSelectable(BookStatus.PROVEN_WIN))
        assertTrue(OpeningBook.isSelectable(BookStatus.UNREFUTED))
    }

    @Test
    fun onlyProvenCandidatesAreSelectableWhenSolverDataExists() {
        val verified = BookCandidate(
            point = Point(8, 8),
            category = BookCategory.WIN,
            statusByProfile = mapOf(
                RuleProfile.RENJU to BookStatus.PROVEN_WIN,
                RuleProfile.FREESTYLE to BookStatus.UNVERIFIED,
            ),
        )
        val row = OpeningRow(w4 = Point(7, 8), candidates = listOf(verified))
        assertEquals(1, OpeningBook.selectableCandidates(row, RuleProfile.RENJU).size)
        assertTrue(OpeningBook.selectableCandidates(row, RuleProfile.FREESTYLE).isEmpty())
    }

    @Test
    fun safetyCheckRejectsOccupiedForbiddenAndMissedDefence() {
        val board = Board(RuleProfile.RENJU)
        board.place(7, 7, Stone.BLACK)
        assertFalse(OpeningBook.safetyCheck(board, Point(7, 7), Stone.WHITE))

        val winBoard = Board(RuleProfile.FREESTYLE)
        winBoard.place(7, 3, Stone.BLACK)
        winBoard.place(7, 4, Stone.BLACK)
        winBoard.place(7, 5, Stone.BLACK)
        winBoard.place(7, 6, Stone.BLACK)
        assertFalse(OpeningBook.safetyCheck(winBoard, Point(8, 8), Stone.BLACK))
        assertTrue(OpeningBook.safetyCheck(winBoard, Point(7, 7), Stone.BLACK))
    }
}
