package com.young.nfctools.emv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LuhnTest {

    @Test
    fun acceptsValidCardNumbers() {
        assertTrue(Luhn.isValid("4111111111111111"))
        assertTrue(Luhn.isValid("4222222222222"))
    }

    @Test
    fun rejectsInvalidOrUnexpectedInput() {
        assertFalse(Luhn.isValid("4111111111111112"))
        assertFalse(Luhn.isValid("411111111111"))
        assertFalse(Luhn.isValid("4111 1111 1111 1111"))
    }
}
