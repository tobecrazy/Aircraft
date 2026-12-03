package com.young.developtools.data

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/** One recognized glyph and the horizontal centre of its box on the number line. */
internal data class SlotSymbol(val char: Char, val center: Float)

/**
 * Ink of a deskewed number-line strip, row-major, 0 = background and larger =
 * stronger relief. Glyphs span rows [glyphTop, glyphBottom).
 */
internal class GlyphInkMap(
    private val width: Int,
    private val height: Int,
    private val ink: FloatArray,
    private val glyphTop: Int,
    private val glyphBottom: Int,
) {
    init {
        require(ink.size == width * height) { "ink map size mismatch" }
    }

    /** Mean ink in a glyph-high box of half-width [halfWidth] around [center]. */
    fun inkAt(center: Float, halfWidth: Float): Float {
        val left = (center - halfWidth).roundToInt().coerceIn(0, width - 1)
        val right = (center + halfWidth).roundToInt().coerceIn(left + 1, width)
        var sum = 0.0
        for (y in glyphTop until glyphBottom) for (x in left until right) sum += ink[y * width + x]
        return (sum / ((right - left) * (glyphBottom - glyphTop)).coerceAtLeast(1)).toFloat()
    }

    /** Whether a box of half-width [halfWidth] around [center] lies inside the strip. */
    fun covers(center: Float, halfWidth: Float): Boolean = center - halfWidth >= 0f && center + halfWidth <= width
}

/**
 * A card number read except for the null [digits]. [uncertain] holds the
 * indices whose winning digit had weak or split support. Held only in memory
 * for the user to complete; never stored or logged.
 */
data class PartialCardNumber(val digits: List<Char?>, val uncertain: Set<Int>) {
    /** The number with `?` for each unread glyph. */
    val text: String get() = digits.joinToString("") { it?.toString() ?: "?" }

    val unreadCount: Int get() = digits.count { it == null }
}

/** Outcome of [decodeEmbossedSlots]: a verified [number], or else a [partial] for the user. */
internal data class EmbossedSlotDecode(val number: String?, val partial: PartialCardNumber?)

/**
 * Decodes an embossed card number from several OCR readings of the same,
 * deskewed number line.
 *
 * Embossers print on a fixed pitch, so a glyph keeps its slot in every reading
 * even when the recognizer drops a neighbour; string voting shifts every later
 * digit after such a drop, slot voting does not. Per-symbol boxes are too noisy
 * to place a glyph alone, so each run of adjacent symbols is registered as a
 * whole, by position and by agreement with the other readings. The embossed
 * font also has stable letter confusions (`b` for 6, `L` for 1, `U`/`W` for 0)
 * that are only folded inside this geometry-checked line.
 *
 * A slot inside the number that no reading covered is classified by [ink]: a
 * bare slot is a group separator, an inked one a glyph nobody read, which
 * blocks the automatic result. Slots just past either end are checked the same
 * way. Without that check a dropped glyph would silently shorten
 * the number, and a shortened number still passes Luhn one time in ten. The
 * unread glyph is never filled from Luhn either: the checksum would then pick
 * it to cover any misread elsewhere instead of catching that misread.
 *
 * The automatic result must beat every other Luhn-valid sequence by
 * [MIN_LIKELIHOOD_RATIO], overrule at most [MAX_REPAIRED_SLOTS] per-slot
 * winners, and have an issued scheme length. When the line geometry is sound
 * but that bar is not met, or at most [MAX_UNREAD_SLOTS] glyphs went unread,
 * the per-slot winners come back as a [PartialCardNumber] for the user.
 */
internal fun decodeEmbossedSlots(readings: List<List<SlotSymbol>>, ink: GlyphInkMap): EmbossedSlotDecode {
    val none = EmbossedSlotDecode(null, null)
    val usable = readings
        .map { reading -> reading.filter { embossedDigitVotes(it.char).isNotEmpty() }.sortedBy { it.center } }
        .filter { it.size >= MIN_SYMBOLS_PER_READING }
    if (usable.size < MIN_SLOT_READINGS) return none
    val pitch = estimatePitch(usable) ?: return none

    val segments = usable.flatMapIndexed { readingIndex, reading -> splitSegments(readingIndex, reading, pitch) }
    val origin = segments.maxBy { it.symbols.size }.anchor
    val slots = registerSegments(segments, origin, pitch)

    val support = mutableMapOf<Int, MutableSet<Int>>()
    val positions = mutableMapOf<Int, MutableList<Float>>()
    segments.forEachIndexed { segmentIndex, segment ->
        segment.symbols.forEachIndexed { offset, _ ->
            val slot = slots[segmentIndex] + offset
            support.getOrPut(slot) { mutableSetOf() } += segment.reading
            positions.getOrPut(slot) { mutableListOf() } += segment.anchor + offset * pitch
        }
    }
    val accepted = support.filterValues { it.size >= MIN_SLOT_SUPPORT }.keys.sorted()
    if (accepted.size < 2) return none
    val center = { slot: Int -> positions.getValue(slot).average().toFloat() }

    // Every slot index between the first and last accepted glyph is a glyph,
    // a weakly read glyph, or a separator. Past either end, inked slots are
    // glyphs nobody read: dropping them would shorten the number just the same.
    val halfWidth = pitch * GLYPH_HALF_WIDTH
    val typicalInk = accepted.map { ink.inkAt(center(it), halfWidth) }.sorted()[accepted.size / 2]
    val inked = { slot: Int ->
        val estimated = positions[slot]?.average()?.toFloat() ?: estimateSlotCenter(slot, accepted, center, pitch)
        ink.covers(estimated, halfWidth) && ink.inkAt(estimated, halfWidth) >= typicalInk * MIN_GLYPH_INK_RATIO
    }
    val firstSlot = generateSequence(accepted.first() - 1) { it - 1 }
        .take(MAX_UNREAD_SLOTS + 1).takeWhile(inked).lastOrNull() ?: accepted.first()
    val lastSlot = generateSequence(accepted.last() + 1) { it + 1 }
        .take(MAX_UNREAD_SLOTS + 1).takeWhile(inked).lastOrNull() ?: accepted.last()
    val numberSlots = (firstSlot..lastSlot).filter { it in accepted || inked(it) }
    if (numberSlots.size !in 12..19) return none
    val unread = numberSlots.indices.filter { numberSlots[it] !in support }.toSet()
    if (unread.size > MAX_UNREAD_SLOTS) return none

    val weights = numberSlots.map { slot ->
        DoubleArray(10).also { votes ->
            segments.forEachIndexed { segmentIndex, segment ->
                segment.symbols.getOrNull(slot - slots[segmentIndex])?.let { symbol ->
                    embossedDigitVotes(symbol.char).forEach { (digit, weight) -> votes[digit] += weight }
                }
            }
        }
    }
    val winners = weights.map { votes -> votes.indices.maxBy { votes[it] } }
    val partial = PartialCardNumber(
        digits = numberSlots.indices.map { if (it in unread) null else '0' + winners[it] },
        uncertain = numberSlots.indices.filter {
            it !in unread && (weights[it][winners[it]] < weights[it].sum() * CERTAIN_SHARE ||
                (support[numberSlots[it]]?.size ?: 0) < MIN_SLOT_SUPPORT)
        }.toSet(),
    )
    if (unread.isNotEmpty()) return EmbossedSlotDecode(null, partial)

    val probabilities = weights.map { votes ->
        val total = votes.sum()
        DoubleArray(10) { (votes[it] + SMOOTHING) / (total + SMOOTHING * 10) }
    }
    val ranked = bestLuhnSequences(probabilities)
    val best = ranked.firstOrNull()
    val runnerUp = ranked.getOrNull(1)
    val confident = best != null &&
        (runnerUp == null || best.score - runnerUp.score >= ln(MIN_LIKELIHOOD_RATIO)) &&
        numberSlots.indices.count { best.digits[it] - '0' != winners[it] } <= MAX_REPAIRED_SLOTS &&
        parseBankCards(best.digits).any { it.number == best.digits }
    return if (confident) EmbossedSlotDecode(best?.digits, null) else EmbossedSlotDecode(null, partial)
}

/** Centre of [slot]: interpolated between accepted glyphs, or extrapolated past either end. */
private fun estimateSlotCenter(slot: Int, accepted: List<Int>, center: (Int) -> Float, pitch: Float): Float {
    val left = accepted.lastOrNull { it < slot } ?: return center(accepted.first()) - (accepted.first() - slot) * pitch
    val right = accepted.firstOrNull { it > slot } ?: return center(left) + (slot - left) * pitch
    val fromLeft = center(left) + (slot - left) * pitch
    val fromRight = center(right) - (right - slot) * pitch
    val leftWeight = (right - slot).toFloat()
    val rightWeight = (slot - left).toFloat()
    return (fromLeft * leftWeight + fromRight * rightWeight) / (leftWeight + rightWeight)
}

/** A run of symbols one pitch apart from a single reading. */
private class Segment(val reading: Int, val symbols: List<SlotSymbol>, val anchor: Float)

private fun splitSegments(reading: Int, symbols: List<SlotSymbol>, pitch: Float): List<Segment> {
    val runs = mutableListOf(mutableListOf(symbols.first()))
    for ((previous, current) in symbols.zipWithNext()) {
        val gap = current.center - previous.center
        if (gap < pitch * MIN_GAP_RATIO) continue
        if (gap > pitch * MAX_GAP_RATIO) runs += mutableListOf(current) else runs.last() += current
    }
    return runs.map { run ->
        Segment(reading, run, run.mapIndexed { index, symbol -> symbol.center - index * pitch }.average().toFloat())
    }
}

/**
 * Integer slot of each segment's first symbol. Starts from position alone,
 * then lets each segment move by one slot when that agrees much better with
 * the digits the other readings put there.
 */
private fun registerSegments(segments: List<Segment>, origin: Float, pitch: Float): IntArray {
    val nominal = segments.map { (it.anchor - origin) / pitch }
    val slots = IntArray(segments.size) { nominal[it].roundToInt() }
    repeat(REGISTRATION_ROUNDS) {
        for (index in segments.indices.sortedByDescending { segments[it].symbols.size }) {
            val table = mutableMapOf<Int, DoubleArray>()
            segments.forEachIndexed { other, segment ->
                if (other == index) return@forEachIndexed
                segment.symbols.forEachIndexed { offset, symbol ->
                    val weights = table.getOrPut(slots[other] + offset) { DoubleArray(10) }
                    embossedDigitVotes(symbol.char).forEach { (digit, weight) -> weights[digit] += weight }
                }
            }
            val base = nominal[index].roundToInt()
            slots[index] = (base - 1..base + 1).maxBy { start ->
                val agreement = segments[index].symbols.withIndex().sumOf { (offset, symbol) ->
                    val weights = table[start + offset]
                    val total = weights?.sum() ?: 0.0
                    val votes = embossedDigitVotes(symbol.char)
                    ln(votes.sumOf { (digit, weight) -> weight * ((weights?.get(digit) ?: 0.0) + SMOOTHING) } /
                        (votes.sumOf { it.second } * (total + SMOOTHING * 10)))
                }
                agreement - abs(nominal[index] - start) * POSITION_PENALTY
            }
        }
    }
    return slots
}

/**
 * Glyph pitch. A median neighbour gap (dropped-glyph gaps excluded) seeds the
 * estimate, but per-glyph box jitter biases any single gap, so it is refined
 * as total span over total whole cells, counting separator and dropped-glyph
 * gaps as the several cells they cover; the jitter then cancels along the line.
 */
internal fun estimatePitch(readings: List<List<SlotSymbol>>): Float? {
    val gaps = readings.flatMap { reading -> reading.zipWithNext { a, b -> b.center - a.center } }.filter { it > 0f }
    if (gaps.isEmpty()) return null
    val rough = gaps.sorted()[gaps.size / 2]
    val near = gaps.filter { it in rough * 0.6f..rough * 1.4f }.sorted()
    var pitch = near.getOrNull(near.size / 2)?.takeIf { it > 0f } ?: return null
    repeat(PITCH_REFINE_ROUNDS) {
        var span = 0.0
        var cells = 0
        for (gap in gaps) {
            val ratio = gap / pitch
            val whole = ratio.roundToInt()
            if (whole !in 1..MAX_PITCH_CELLS || abs(ratio - whole) > PITCH_CELL_TOLERANCE) continue
            span += gap
            cells += whole
        }
        if (cells > 0) pitch = (span / cells).toFloat()
    }
    return pitch
}

private data class ScoredSequence(val digits: String, val score: Double)

/**
 * Highest-likelihood sequences whose Luhn sum is 0, best first. A dynamic
 * program over the running checksum keeps the top few prefixes per residue.
 */
private fun bestLuhnSequences(probabilities: List<DoubleArray>): List<ScoredSequence> {
    var states = Array(10) { emptyList<ScoredSequence>() }
    states[0] = listOf(ScoredSequence("", 0.0))
    val length = probabilities.size
    probabilities.forEachIndexed { index, p ->
        val doubled = (length - 1 - index) % 2 == 1
        val next = Array(10) { mutableListOf<ScoredSequence>() }
        for (residue in 0..9) for (prefix in states[residue]) for (digit in 0..9) {
            val contribution = if (doubled) (digit * 2).let { if (it > 9) it - 9 else it } else digit
            next[(residue + contribution) % 10] += ScoredSequence(prefix.digits + digit, prefix.score + ln(p[digit]))
        }
        states = Array(10) { residue -> next[residue].sortedByDescending { it.score }.take(LUHN_BEAM) }
    }
    return states[0]
}

/** Digit votes for a glyph the recognizer emitted on an embossed number line. */
internal fun embossedDigitVotes(char: Char): List<Pair<Int, Double>> = when (char) {
    in '0'..'9' -> listOf(char - '0' to 1.0)
    'O', 'o', 'D', 'Q', 'U', 'u', 'C', 'c', 'W', 'Ü' -> listOf(0 to LETTER_WEIGHT)
    'L', 'l', 'i', 'I', '|', '!', 'J' -> listOf(1 to LETTER_WEIGHT)
    'Z', 'z', 'Ž' -> listOf(2 to LETTER_WEIGHT)
    'S', 's' -> listOf(5 to LETTER_WEIGHT)
    'b', 'G' -> listOf(6 to LETTER_WEIGHT)
    'B' -> listOf(8 to LETTER_WEIGHT)
    'q' -> listOf(9 to LETTER_WEIGHT)
    // The embossed 0 next to a flagged 1 and the embossed 9 both read as g.
    'g' -> listOf(0 to LETTER_WEIGHT / 2, 9 to LETTER_WEIGHT / 2)
    else -> emptyList()
}

private const val MIN_SLOT_READINGS = 3
private const val MIN_SYMBOLS_PER_READING = 4
private const val MIN_SLOT_SUPPORT = 2
private const val MIN_GAP_RATIO = 0.4f
private const val MAX_GAP_RATIO = 1.5f
private const val REGISTRATION_ROUNDS = 3
private const val PITCH_REFINE_ROUNDS = 2
private const val MAX_PITCH_CELLS = 4
private const val PITCH_CELL_TOLERANCE = 0.35f
private const val POSITION_PENALTY = 3.0
private const val GLYPH_HALF_WIDTH = 0.35f
private const val MIN_GLYPH_INK_RATIO = 0.5f
private const val LETTER_WEIGHT = 0.75
private const val SMOOTHING = 0.25
private const val LUHN_BEAM = 4
private const val MIN_LIKELIHOOD_RATIO = 3.0
private const val MAX_REPAIRED_SLOTS = 2
private const val MAX_UNREAD_SLOTS = 2
private const val CERTAIN_SHARE = 0.75
