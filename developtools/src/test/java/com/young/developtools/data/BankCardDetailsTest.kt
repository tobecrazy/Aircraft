package com.young.developtools.data

import com.young.foundation.R as FoundationR

import com.young.developtools.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class BankCardDetailsTest {

    private val today = YearMonth.of(2026, 12)

    private fun expiry(text: String) = parseCardExpiry(text, today)

    @Test
    fun `labelled expiry is read in both year forms`() {
        assertEquals(CardExpiry(12, 2028), expiry("VALID THRU 12/28"))
        assertEquals(CardExpiry(3, 2030), expiry("GOOD THRU 03/2030"))
        // Full-width slash, as the Chinese recognizer emits it.
        assertEquals(CardExpiry(7, 2029), parseBankCardDetails("有效期 07／29", today).expiry)
    }

    @Test
    fun `year-first expiry from Chinese cards is read`() {
        assertEquals(CardExpiry(12, 2024), expiry("有效期 2024/12"))
        // Full-width slash, as the Chinese recognizer emits it.
        assertEquals(CardExpiry(12, 2024), parseBankCardDetails("有效期 2024／12", today).expiry)
        // Embossed digit confusions are mapped in the year too.
        assertEquals(CardExpiry(9, 2024), expiry("有效期 2O24/O9"))
        // Unlabelled, and never misread as month 20.
        assertEquals(CardExpiry(12, 2024), expiry("2024/12"))
        assertNull(expiry("有效期 2024/13"))
        assertNull(expiry("有效期 1999/12"))
        // An issue date stays an issue date in this form as well.
        assertNull(expiry("VALID FROM 2019/08"))
    }

    @Test
    fun `valid-from and member-since dates are not the expiry`() {
        assertEquals(CardExpiry(12, 2028), expiry("VALID FROM 01/20 VALID THRU 12/28"))
        assertEquals(CardExpiry(9, 2027), expiry("MEMBER SINCE 05/15\n4242 4242 4242 4242\n09/27"))
        assertNull(expiry("MEMBER SINCE 05/15"))
    }

    @Test
    fun `labelled date wins over a later unlabelled one`() {
        assertEquals(CardExpiry(6, 2027), expiry("VALID THRU 06/27\nREF 11/35"))
    }

    @Test
    fun `embossed digit confusions are mapped`() {
        assertEquals(CardExpiry(9, 2028), expiry("VALID THRU O9/2B"))
    }

    @Test
    fun `implausible or non-slash dates are rejected`() {
        assertNull(expiry("VALID THRU 13/28"))
        assertNull(expiry("VALID THRU 12/99"))
        assertNull(expiry("ISSUED 2019-08-15"))
        assertNull(expiry("4242 4242 4242 4242"))
    }

    @Test
    fun `expiry formats and expires after its printed month`() {
        assertEquals("09/28", CardExpiry(9, 2028).formatted)
        assertFalse(CardExpiry(12, 2026).isExpired(today))
        assertTrue(CardExpiry(11, 2026).isExpired(today))
    }

    @Test
    fun `logo text names the printed networks`() {
        assertEquals(setOf(CardNetwork.UNIONPAY), parsePrintedNetworks("UnionPay 银联"))
        assertEquals(setOf(CardNetwork.VISA, CardNetwork.MASTERCARD), parsePrintedNetworks("VISA\nmastercard"))
        assertEquals(setOf(CardNetwork.JCB), parsePrintedNetworks("JCB"))
        assertEquals(emptySet<CardNetwork>(), parsePrintedNetworks("ADVISABLE"))
    }

    @Test
    fun `issued network follows the real IIN ranges`() {
        assertEquals(CardNetwork.VISA, issuedNetwork("4242424242424242"))
        assertEquals(CardNetwork.UNIONPAY, issuedNetwork("6222021234567890"))
        assertEquals(CardNetwork.JCB, issuedNetwork("3530111333300000"))
        assertEquals(CardNetwork.DISCOVER, issuedNetwork("6011111111111117"))
        assertEquals(CardNetwork.MASTERCARD, issuedNetwork("2221000000000009"))
        // Domestic 60… debit and Maestro numbers are not Discover / Mastercard.
        assertNull(issuedNetwork("6013820000000000"))
        assertNull(issuedNetwork("5012000000000000"))
    }

    @Test
    fun `co-branded card lists its own network first`() {
        val details = BankCardDetails(printedNetworks = setOf(CardNetwork.VISA, CardNetwork.UNIONPAY))
        assertEquals(
            listOf(CardNetwork.VISA, CardNetwork.UNIONPAY),
            cardNetworks("4242424242424242", details)
        )
    }

    @Test
    fun `known banks resolve to localized resources, longest name first`() {
        assertEquals(IssuerBank.Known(FoundationR.string.card_scan_bank_abc), parseIssuerBank("AGRICULTURAL BANK OF CHINA"))
        assertEquals(
            IssuerBank.Known(FoundationR.string.card_scan_bank_icbc),
            parseIssuerBank("Industrial and Commercial\nBank of China")
        )
        assertEquals(IssuerBank.Known(FoundationR.string.card_scan_bank_boc), parseIssuerBank("BANK OF CHINA"))
        assertEquals(IssuerBank.Known(FoundationR.string.card_scan_bank_cib), parseIssuerBank("INDUSTRIAL BANK CO.,LTD"))
        assertEquals(IssuerBank.Known(FoundationR.string.card_scan_bank_icbc), parseIssuerBank("中国 工商 银行"))
        assertEquals(IssuerBank.Known(FoundationR.string.card_scan_bank_hsbc), parseIssuerBank("滙豐"))
    }

    @Test
    fun `unknown Chinese banks keep the printed name`() {
        assertEquals(IssuerBank.Printed("杭州银行"), parseIssuerBank("杭州银行\n信用卡"))
        assertNull(parseIssuerBank("ICBCX DEBIT"))
        assertNull(parseIssuerBank("中国银联"))
    }

    @Test
    fun `merge keeps values with enough agreeing readings`() {
        val withExpiry = BankCardDetails(expiry = CardExpiry(12, 2028))
        val printed = BankCardDetails(issuer = IssuerBank.Printed("某某银行"))
        val known = BankCardDetails(issuer = IssuerBank.Known(FoundationR.string.card_scan_bank_cmb))

        assertNull(mergeBankCardDetails(listOf(withExpiry, BankCardDetails()), minVotes = 2).expiry)
        assertEquals(CardExpiry(12, 2028), mergeBankCardDetails(listOf(withExpiry, withExpiry), minVotes = 2).expiry)
        assertEquals(known.issuer, mergeBankCardDetails(listOf(printed, known), minVotes = 1).issuer)
    }

    @Test
    fun `live lock pass adds bank and logos alone but never a lone expiry`() {
        val frame = BankCardDetails(expiry = CardExpiry(12, 2028))
        val lockPass = BankCardDetails(
            expiry = CardExpiry(1, 2030),
            printedNetworks = setOf(CardNetwork.UNIONPAY),
            issuer = IssuerBank.Known(FoundationR.string.card_scan_bank_ccb),
        )

        val alone = mergeLiveBankCardDetails(listOf(BankCardDetails()), lockPass)
        assertNull(alone.expiry)
        assertEquals(setOf(CardNetwork.UNIONPAY), alone.printedNetworks)
        assertEquals(lockPass.issuer, alone.issuer)

        val corroborated = mergeLiveBankCardDetails(listOf(frame), lockPass.copy(expiry = CardExpiry(12, 2028)))
        assertEquals(CardExpiry(12, 2028), corroborated.expiry)
    }
}
