package com.young.developtools.data

import kotlin.math.sqrt

/**
 * Offline measurement for the bank-card bench. Local only: nothing here logs,
 * stores or uploads a card number, and the report it produces carries verdicts
 * and counts rather than digits.
 *
 * Ratios are reported with a Wilson score interval: a bare 108/120 says little
 * on its own, while the interval states how much the next batch may move it.
 */
internal data class BenchOutcome(
    /** Bench file the outcome belongs to. */
    val fileName: String,
    /** Expected number when the photo shows a card, or null when it shows none. */
    val expected: String?,
    /** Number the scanner settled on, or null when it found nothing. */
    val actual: String?,
    /** OCR passes the scan ran, for the pass-budget metric. */
    val passCount: Int,
    val elapsedMs: Long,
    /** Stage that ended the scan unsuccessfully: detection, roi, ocr, accept. */
    val failureStage: String? = null,
)

/** Result of one bench photo, from the scanner's point of view. */
internal enum class BenchVerdict {
    CORRECT,
    WRONG,
    NO_RESULT,
    /** A photo without a card produced a number. */
    NO_CARD_FALSE_POSITIVE,
}

internal data class RatioInterval(val ratio: Double, val low: Double, val high: Double)

internal data class BenchReport(
    val total: Int,
    val correct: Int,
    val wrong: Int,
    val noResult: Int,
    val noCardFalsePositives: Int,
    val successRate: RatioInterval,
    val falseAcceptRate: RatioInterval,
    val meanCer: Double,
    val medianPasses: Int,
    val p50Ms: Long,
    val p95Ms: Long,
    val failureStages: Map<String, Int>,
)

internal object ScanMetrics {

    private const val Z_95 = 1.96

    /** Wilson score interval; 0/0 yields 0.0 with a full-width interval. */
    fun wilson(successes: Int, total: Int, z: Double = Z_95): RatioInterval {
        if (total <= 0) return RatioInterval(0.0, 0.0, 1.0)
        val p = successes.toDouble() / total
        val z2 = z * z
        val denominator = 1 + z2 / total
        val centre = (p + z2 / (2 * total)) / denominator
        val margin = z * sqrt(p * (1 - p) / total + z2 / (4.0 * total * total)) / denominator
        return RatioInterval(p, (centre - margin).coerceIn(0.0, 1.0), (centre + margin).coerceIn(0.0, 1.0))
    }

    fun verdict(outcome: BenchOutcome): BenchVerdict = when {
        outcome.expected == null ->
            if (outcome.actual == null) BenchVerdict.NO_RESULT else BenchVerdict.NO_CARD_FALSE_POSITIVE
        outcome.actual == null -> BenchVerdict.NO_RESULT
        outcome.actual == outcome.expected -> BenchVerdict.CORRECT
        else -> BenchVerdict.WRONG
    }

    /**
     * Levenshtein distance between the expected and read digits, divided by the
     * expected length. A miss is a full 1.0: it costs the user the whole number.
     */
    fun characterErrorRate(expected: String, actual: String?): Double {
        if (expected.isEmpty()) return 0.0
        if (actual == null) return 1.0
        val previous = IntArray(actual.length + 1) { it }
        val current = IntArray(actual.length + 1)
        for (i in 1..expected.length) {
            current[0] = i
            for (j in 1..actual.length) {
                val substitution = previous[j - 1] + if (expected[i - 1] == actual[j - 1]) 0 else 1
                current[j] = minOf(current[j - 1] + 1, previous[j] + 1, substitution)
            }
            previous.indices.forEach { previous[it] = current[it] }
        }
        return (previous[actual.length].toDouble() / expected.length).coerceIn(0.0, 1.0)
    }

    fun summarize(outcomes: List<BenchOutcome>): BenchReport {
        val cards = outcomes.filter { it.expected != null }
        val noCard = outcomes.filter { it.expected == null }
        val correct = cards.count { verdict(it) == BenchVerdict.CORRECT }
        val wrong = cards.count { verdict(it) == BenchVerdict.WRONG }
        val noResult = cards.count { verdict(it) == BenchVerdict.NO_RESULT }
        val falsePositives = noCard.count { verdict(it) == BenchVerdict.NO_CARD_FALSE_POSITIVE }
        val cer = cards.map { characterErrorRate(it.expected!!, it.actual) }
        val passes = outcomes.map { it.passCount }.sorted()
        val timings = outcomes.map { it.elapsedMs }.sorted()
        return BenchReport(
            total = outcomes.size,
            correct = correct,
            wrong = wrong,
            noResult = noResult,
            noCardFalsePositives = falsePositives,
            successRate = wilson(correct, cards.size),
            falseAcceptRate = wilson(wrong + falsePositives, outcomes.size),
            meanCer = if (cer.isEmpty()) 0.0 else cer.average(),
            medianPasses = passes.getOrNull(passes.size / 2) ?: 0,
            p50Ms = percentile(timings, 0.50),
            p95Ms = percentile(timings, 0.95),
            failureStages = outcomes.mapNotNull { it.failureStage }
                .groupingBy { it }
                .eachCount(),
        )
    }

    /** Nearest-rank percentile: p95 of five samples is the largest, not the median. */
    private fun percentile(sorted: List<Long>, fraction: Double): Long {
        if (sorted.isEmpty()) return 0L
        val rank = kotlin.math.ceil(sorted.size * fraction).toInt()
        return sorted[(rank - 1).coerceIn(0, sorted.lastIndex)]
    }
}
