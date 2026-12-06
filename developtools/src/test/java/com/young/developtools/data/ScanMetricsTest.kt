package com.young.developtools.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanMetricsTest {

    @Test
    fun `wilson interval brackets a 90 percent sample`() {
        val interval = ScanMetrics.wilson(108, 120)
        assertEquals(0.9, interval.ratio, 1e-9)
        assertEquals(0.833, interval.low, 0.005)
        assertEquals(0.942, interval.high, 0.005)
    }

    @Test
    fun `wilson stays inside zero and one for perfect and empty samples`() {
        val perfect = ScanMetrics.wilson(30, 30)
        assertEquals(1.0, perfect.ratio, 1e-9)
        assertTrue(perfect.high <= 1.0)
        assertTrue(perfect.low in 0.0..0.95)

        val empty = ScanMetrics.wilson(0, 0)
        assertEquals(0.0, empty.ratio, 1e-9)
        assertEquals(1.0, empty.high, 1e-9)
    }

    @Test
    fun `character error rate counts substituted and missing digits`() {
        assertEquals(0.0, ScanMetrics.characterErrorRate("6228123412341234", "6228123412341234"), 1e-9)
        assertEquals(1.0 / 16, ScanMetrics.characterErrorRate("6228123412341234", "6228123412341235"), 1e-9)
        assertEquals(1.0 / 16, ScanMetrics.characterErrorRate("6228123412341234", "622812341234123"), 1e-9)
        assertEquals(1.0, ScanMetrics.characterErrorRate("6228123412341234", null), 1e-9)
    }

    @Test
    fun `verdict separates wrong reads from a photo without a card`() {
        val expected = "6228123412341234"
        assertEquals(
            BenchVerdict.CORRECT,
            ScanMetrics.verdict(BenchOutcome("a.jpg", expected, expected, 4, 100)),
        )
        assertEquals(
            BenchVerdict.WRONG,
            ScanMetrics.verdict(BenchOutcome("b.jpg", expected, "6228123412341235", 4, 100)),
        )
        assertEquals(
            BenchVerdict.NO_RESULT,
            ScanMetrics.verdict(BenchOutcome("c.jpg", expected, null, 4, 100, "detection")),
        )
        assertEquals(
            BenchVerdict.NO_CARD_FALSE_POSITIVE,
            ScanMetrics.verdict(BenchOutcome("d.jpg", null, "6228123412341234", 4, 100)),
        )
    }

    @Test
    fun `summary counts outcomes and keeps failure stages`() {
        val number = "6228123412341234"
        val outcomes = listOf(
            BenchOutcome("a.jpg", number, number, 12, 3_000),
            BenchOutcome("b.jpg", number, number, 20, 5_000),
            BenchOutcome("c.jpg", number, "6228123412341235", 30, 9_000, "accept"),
            BenchOutcome("d.jpg", number, null, 8, 2_000, "roi"),
            BenchOutcome("e.jpg", null, "6228123412341234", 10, 4_000),
        )
        val report = ScanMetrics.summarize(outcomes)
        assertEquals(5, report.total)
        assertEquals(2, report.correct)
        assertEquals(1, report.wrong)
        assertEquals(1, report.noResult)
        assertEquals(1, report.noCardFalsePositives)
        assertEquals(2.0 / 4, report.successRate.ratio, 1e-9)
        assertEquals(2.0 / 5, report.falseAcceptRate.ratio, 1e-9)
        assertEquals(12, report.medianPasses)
        assertEquals(4_000, report.p50Ms)
        assertEquals(9_000, report.p95Ms)
        assertEquals(mapOf("accept" to 1, "roi" to 1), report.failureStages)
        // A miss counts as a full 1.0: (0 + 0 + 1/16 + 1) / 4.
        assertEquals(0.265625, report.meanCer, 1e-9)
    }
}
