package com.young.nfctools.emv

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import kotlin.random.Random

class PdolBuilderTest {

    private val now = LocalDateTime.of(2026, 12, 7, 10, 30, 0)

    @Test
    fun fillsCountryCurrencyAndUnknownTags() {
        val data = PdolBuilder.build(
            pdol = "9F1A025F2A029F5D04".hexToBytes(),
            profile = TerminalProfile.CN,
            now = now,
            random = Random(7)
        )

        assertEquals(8, data.size)
        assertArrayEquals("0156015600000000".hexToBytes(), data)
    }

    @Test
    fun writesCurrentDateAsBcd() {
        val data = PdolBuilder.build("9A03".hexToBytes(), TerminalProfile.HK, now, Random(1))

        assertArrayEquals(byteArrayOf(0x26, 0x12, 0x07), data)
    }

    @Test
    fun truncatesOverlongValuesToDeclaredLength() {
        val data = PdolBuilder.build("9F3302".hexToBytes(), TerminalProfile.TW, now, Random(1))

        assertArrayEquals("E0F8".hexToBytes(), data)
    }
}
