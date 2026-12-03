package com.young.developtools.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BankCardSlotDecoderTest {

    private val number = run {
        val body = "462000158193701"
        body + ('0'..'9').single { isLuhnValid(body + it) }
    }

    // 4-4-4-4 layout on a fixed pitch with one blank cell between groups.
    private val cells = number.indices.map { it + it / 4 }

    private fun center(index: Int) = LEFT + cells[index] * PITCH

    private fun inkMap(): GlyphInkMap {
        val ink = FloatArray(WIDTH * HEIGHT)
        for (index in number.indices) {
            val left = (center(index) - GLYPH_HALF).toInt()
            for (y in 20 until 80) for (x in left until left + 2 * GLYPH_HALF.toInt()) ink[y * WIDTH + x] = 60f
        }
        return GlyphInkMap(WIDTH, HEIGHT, ink, glyphTop = 20, glyphBottom = 80)
    }

    /** One OCR reading: [dropped] glyphs missing, the whole line shifted by [offset], small per-glyph jitter. */
    private fun reading(offset: Float, dropped: Set<Int>, spelling: (Int, Char) -> Char = { _, digit -> digit }) =
        number.indices.filterNot { it in dropped }.map { index ->
            SlotSymbol(spelling(index, number[index]), center(index) + offset + JITTER[index % JITTER.size])
        }

    @Test
    fun `slot vote restores glyphs each reading dropped`() {
        val readings = listOf(
            reading(0f, setOf(5)),
            reading(25f, setOf(9, 10)),
            reading(-22f, setOf(0, 13)),
            reading(12f, setOf(2)),
            reading(-15f, setOf(7)),
        )

        // Plain string voting cannot align readings after a dropped glyph.
        assertNull(voteCardReadings(readings.map { it.joinToString("") { symbol -> symbol.char.toString() } }))
        assertEquals(number, decodeEmbossedSlots(readings, inkMap()).number)
    }

    @Test
    fun `embossed letter forms count as their digits`() {
        val embossed = mapOf('0' to 'U', '1' to 'L', '6' to 'b')
        val readings = (0 until 5).map { index ->
            reading(index * 6f - 12f, setOf(index * 3)) { position, digit ->
                if (position % 2 == index % 2) embossed[digit] ?: digit else digit
            }
        }

        assertEquals(number, decodeEmbossedSlots(readings, inkMap()).number)
    }

    @Test
    fun `a glyph no reading saw is left for the user instead of shortening the number`() {
        val readings = listOf(
            reading(0f, setOf(6)),
            reading(18f, setOf(6, 11)),
            reading(-16f, setOf(6, 1)),
            reading(8f, setOf(6)),
        )

        val decode = decodeEmbossedSlots(readings, inkMap())

        // Luhn could fill the slot, but would then stop checking the other 15.
        assertNull(decode.number)
        val partial = checkNotNull(decode.partial)
        assertEquals(number.replaceRange(6, 7, "?"), partial.text)
        assertEquals(1, partial.unreadCount)
    }

    @Test
    fun `pitch is measured across jittered boxes and group separators`() {
        val readings = listOf(
            reading(0f, emptySet()),
            reading(25f, setOf(9, 10)),
            reading(-22f, setOf(0, 13)),
            reading(12f, setOf(6)),
        )

        // The median neighbour gap alone lands near 77 here: the per-glyph
        // jitter makes wide gaps more common than narrow ones.
        assertEquals(PITCH, checkNotNull(estimatePitch(readings)), PITCH * 0.02f)
    }

    @Test
    fun `an unread glyph next to a group separator keeps its slot`() {
        assertEquals(number.replaceRange(7, 8, "?"), unreadEverywhere(7).text)
    }

    @Test
    fun `an unread first or last glyph is left for the user instead of shortening the number`() {
        assertEquals(number.replaceRange(0, 1, "?"), unreadEverywhere(0).text)
        assertEquals(number.replaceRange(15, 16, "?"), unreadEverywhere(15).text)
    }

    @Test
    fun `bare strip past the number adds no slot`() {
        val decode = decodeEmbossedSlots((0 until 4).map { reading(it * 6f, emptySet()) }, inkMap())

        assertEquals(number, decode.number)
    }

    /** Decodes readings that all miss glyph [index] and each drop one other; asserts one unread slot. */
    private fun unreadEverywhere(index: Int): PartialCardNumber {
        val readings = listOf(
            reading(0f, setOf(index)),
            reading(18f, setOf(index, (index + 5) % number.length)),
            reading(-16f, setOf(index, (index + 9) % number.length)),
            reading(8f, setOf(index)),
        )
        val decode = decodeEmbossedSlots(readings, inkMap())
        assertNull(decode.number)
        val partial = checkNotNull(decode.partial)
        assertEquals(1, partial.unreadCount)
        return partial
    }

    @Test
    fun `more unread glyphs than a user should fill give no result`() {
        val readings = (0 until 4).map { reading(it * 6f, setOf(2, 6, 11)) }

        assertEquals(EmbossedSlotDecode(null, null), decodeEmbossedSlots(readings, inkMap()))
    }

    @Test
    fun `a split vote that fails the checksum is shown as doubtful`() {
        // Every reading misreads slot 3 and they disagree: Luhn rejects the
        // winner, and repairing slot 3 to a digit no reading saw is not clearly
        // more likely than keeping the winner and repairing another slot.
        val misreads = ('0'..'9').filter { it != number[3] }.take(3)
        val wrong = misreads.first()
        val readings = (0 until 4).map { index ->
            reading(index * 5f, emptySet()) { position, digit -> if (position == 3) misreads[index % misreads.size] else digit }
        }

        val decode = decodeEmbossedSlots(readings, inkMap())

        assertNull(decode.number)
        val partial = checkNotNull(decode.partial)
        assertEquals(number.replaceRange(3, 4, wrong.toString()), partial.text)
        assertEquals(setOf(3), partial.uncertain)
    }

    @Test
    fun `too few readings do not decode`() {
        val decode = decodeEmbossedSlots(listOf(reading(0f, emptySet()), reading(5f, emptySet())), inkMap())

        assertEquals(EmbossedSlotDecode(null, null), decode)
    }

    private companion object {
        const val PITCH = 70f
        const val LEFT = 100f
        const val GLYPH_HALF = 25f
        const val WIDTH = 1600
        const val HEIGHT = 100
        val JITTER = floatArrayOf(0f, 7f, -6f, 4f, -8f, 3f)
    }
}
