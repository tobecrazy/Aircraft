package com.young.nfctools.emv

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TlvParserTest {

    @Test
    fun parsesSimpleAndMultiByteTags() {
        val tlvs = TlvParser.parse("5A0841111111111111115F2403281231".hexToBytes())

        assertEquals(2, tlvs.size)
        assertEquals(0x5A, tlvs[0].tag)
        assertArrayEquals("4111111111111111".hexToBytes(), tlvs[0].value)
        assertEquals(0x5F24, tlvs[1].tag)
        assertArrayEquals("281231".hexToBytes(), tlvs[1].value)
    }

    @Test
    fun findsNestedTagsThroughTemplates() {
        val fci = TlvParser.parse(
            "6F1E8407A0000000031010A513500B56495341204352454449549F38039F1A02".hexToBytes()
        )

        assertArrayEquals("A0000000031010".hexToBytes(), TlvParser.findFirst(fci, 0x84))
        assertArrayEquals("9F1A02".hexToBytes(), TlvParser.findFirst(fci, 0x9F38))
        assertArrayEquals("5649534120435245444954".hexToBytes(), TlvParser.findFirst(fci, 0x50))
    }

    @Test
    fun skipsPaddingBytes() {
        val tlvs = TlvParser.parse("00005A024111".hexToBytes())
        assertEquals(1, tlvs.size)
        assertEquals(0x5A, tlvs[0].tag)
    }

    @Test
    fun malformedLengthThrows() {
        assertThrows(TlvException::class.java) {
            TlvParser.parse("5A054111".hexToBytes())
        }
    }
}
