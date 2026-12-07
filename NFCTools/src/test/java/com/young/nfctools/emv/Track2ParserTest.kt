package com.young.nfctools.emv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Track2ParserTest {

    private val track = "4111111111111111D28122011234567890"

    @Test
    fun parsesBcdTrack2() {
        val parsed = Track2Parser.parse(track.hexToBytes())

        assertEquals("4111111111111111", parsed?.pan)
        assertEquals(Expiry(12, 2028), parsed?.expiry)
    }

    @Test
    fun parsesAsciiTrack2() {
        val parsed = Track2Parser.parse(track.toByteArray(Charsets.US_ASCII))

        assertEquals("4111111111111111", parsed?.pan)
        assertEquals(Expiry(12, 2028), parsed?.expiry)
    }

    @Test
    fun keepsPanWhenExpiryIsInvalid() {
        val parsed = Track2Parser.parse("4111111111111111D2813201".hexToBytes())

        assertEquals("4111111111111111", parsed?.pan)
        assertNull(parsed?.expiry)
    }

    @Test
    fun rejectsValueWithoutSeparator() {
        assertNull(Track2Parser.parse("4111111111111111".hexToBytes()))
    }
}
