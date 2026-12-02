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
    fun `more unread glyphs than a user should fill give no result`() {
        val readings = (0 until 4).map { reading(it * 6f, setOf(2, 6, 11)) }

        assertEquals(EmbossedSlotDecode(null, null), decodeEmbossedSlots(readings, inkMap()))
    }

    @Test
    fun `a split vote that fails the checksum is shown as doubtful`() {
        // Half the readings see the wrong digit at slot 3: Luhn rejects the
        // winner and no single repair is clearly more likely than the others.
        val wrong = if (number[3] == '9') '8' else number[3] + 1
        val readings = (0 until 4).map { index ->
            reading(index * 5f, emptySet()) { position, digit -> if (position == 3 && index != 1) wrong else digit }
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
