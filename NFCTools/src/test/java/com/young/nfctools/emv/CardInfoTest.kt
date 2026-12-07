package com.young.nfctools.emv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardInfoTest {

    @Test
    fun masksOnlyTheMiddleGroups() {
        val card = CardInfo("4111111111111111", Expiry(12, 2028))
        assertEquals("4111 **** **** 1111", card.maskedPan)
        assertEquals("4111111111111111", card.panDigits)
        assertEquals("12/28", card.expiryMmYy)
    }

    @Test
    fun keepsTheLastShortGroupWhole() {
        val card = CardInfo("6222021234567890123", Expiry(3, 2030))
        assertEquals("6222 **** **** **** 123", card.maskedPan)
    }

    @Test
    fun brandPrefersTheSelectedAid() {
        assertEquals(
            CardBrand.UNIONPAY,
            CardBrand.fromAid("A000000333010101") ?: CardBrand.fromPan("4111111111111111")
        )
        assertEquals(CardBrand.JCB, CardBrand.fromAid("A0000000651010"))
        assertEquals(CardBrand.MASTERCARD, CardBrand.fromPan("5555555555554444"))
        assertEquals(CardBrand.UNKNOWN, CardBrand.fromPan("9999999999999999"))
    }

    @Test
    fun expiryComparesAgainstTheEndOfItsMonth() {
        val expiry = Expiry(12, 2028)
        assertFalse(expiry.isExpired(java.time.YearMonth.of(2028, 12)))
        assertTrue(expiry.isExpired(java.time.YearMonth.of(2029, 1)))
    }
}
