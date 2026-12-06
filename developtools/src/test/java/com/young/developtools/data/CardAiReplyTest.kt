package com.young.developtools.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CardAiReplyTest {


    private val visa = "4242424242424242"
    private val validId = "11010519491231002X"

    private fun luhnComplete(body: String): String = body + ('0'..'9').single { isLuhnValid(body + it) }

    private fun bankReply(number: String) = """{"card_number": "$number"}"""

    @Test
    fun `known scheme Luhn-valid reply is verified`() {
        val reading = parseAiBankReply(bankReply(visa), ocrPartial = null)

        assertEquals(visa, (reading as AiBankReading.Verified).card.number)
    }

    @Test
    fun `reply wrapped in a markdown fence with grouped digits is parsed`() {
        val reply = "```json\n{\"card_number\": \"4242 4242 4242 4242\"}\n```"

        val reading = parseAiBankReply(reply, ocrPartial = null)

        assertEquals(visa, (reading as AiBankReading.Verified).card.number)
    }

    @Test
    fun `checksum failure is handed to the user with every digit flagged`() {
        val wrong = visa.dropLast(1) + '3'

        val reading = parseAiBankReply(bankReply(wrong), ocrPartial = null) as AiBankReading.NeedsReview

        assertEquals(wrong, reading.partial.text)
        assertEquals(wrong.indices.toSet(), reading.partial.uncertain)
    }

    @Test
    fun `unknown IIN needs an agreeing OCR reading`() {
        val unknown = luhnComplete("900000000000123")
        assertEquals(BankCardScheme.UNKNOWN, schemeFor(unknown))

        assertTrue(parseAiBankReply(bankReply(unknown), ocrPartial = null) is AiBankReading.NeedsReview)

        val ocr = PartialCardNumber(unknown.mapIndexed { index, digit -> digit.takeIf { index != 3 } }, emptySet())
        val corroborated = parseAiBankReply(bankReply(unknown), ocr)
        assertEquals(unknown, (corroborated as AiBankReading.Verified).card.number)
    }

    @Test
    fun `disagreement with OCR flags only the disputed and unread slots`() {
        val ocrDigits = visa.mapIndexed { index, digit ->
            when (index) {
                5 -> null
                9 -> '7'
                else -> digit
            }
        }
        val ocr = PartialCardNumber(ocrDigits, uncertain = setOf(12))

        val reading = parseAiBankReply(bankReply(visa), ocr) as AiBankReading.NeedsReview

        assertEquals(setOf(5, 9, 12), reading.partial.uncertain)
    }

    @Test
    fun `self-declared unreadable positions stop a checksum-valid reply from being verified`() {
        val reply = """{"card_number": "$visa", "unreadable": [5, 12]}"""

        val reading = parseAiBankReply(reply, ocrPartial = null) as AiBankReading.NeedsReview

        // No OCR reading to compare against, so every slot stays highlighted.
        assertEquals(visa, reading.partial.text)
        assertEquals(visa.indices.toSet(), reading.partial.uncertain)
    }

    @Test
    fun `unreadable positions outside the number are ignored`() {
        val reply = """{"card_number": "$visa", "unreadable": [0, 99]}"""

        val reading = parseAiBankReply(reply, ocrPartial = null)

        assertEquals(visa, (reading as AiBankReading.Verified).card.number)
    }

    @Test
    fun `unreadable positions join the slots OCR disagreed on`() {
        val ocr = PartialCardNumber(visa.map { it }, uncertain = setOf(9))
        val reply = """{"card_number": "$visa", "unreadable": [3]}"""

        val reading = parseAiBankReply(reply, ocr) as AiBankReading.NeedsReview

        assertEquals(setOf(2, 9), reading.partial.uncertain)
    }

    @Test
    fun `OCR reading with too few confident digits cannot corroborate`() {
        val unknown = luhnComplete("900000000000123")
        val ocr = PartialCardNumber(unknown.mapIndexed { index, digit -> digit.takeIf { index < 4 } }, emptySet())

        assertTrue(parseAiBankReply(bankReply(unknown), ocr) is AiBankReading.NeedsReview)
    }

    @Test
    fun `empty, short or malformed bank replies are ignored`() {
        assertNull(parseAiBankReply(bankReply(""), null))
        assertNull(parseAiBankReply(bankReply("12345"), null))
        assertNull(parseAiBankReply("I cannot read this card.", null))
        assertNull(parseAiBankReply("{\"card_number\": ", null))
        assertNull(parseAiBankReply("{\"card_number\": [\"4242\"]}", null))
    }

    @Test
    fun `portrait reply goes through the checksum and derives birth and gender`() {
        val reply = """
            {"side": "portrait", "name": "姓名：张三", "gender": "男", "ethnicity": "汉",
             "address": "北京市朝阳区某某路1号", "id_number": "1101 0519 4912 3100 2x"}
        """.trimIndent()

        val portrait = parseAiIdPortraitReply(reply)

        assertEquals("张三", portrait?.name)
        assertEquals("汉", portrait?.ethnicity)
        assertEquals("北京市朝阳区某某路1号", portrait?.address)
        assertEquals(validId, portrait?.idNumber)
        assertEquals("1949-12-31", portrait?.birth)
        // The 17th digit is even, so the number wins over the reply's gender.
        assertEquals("女", portrait?.gender)
    }

    @Test
    fun `portrait reply with an invalid number is rejected`() {
        val reply = """{"side": "portrait", "name": "张三", "id_number": "110105194912310021"}"""

        assertNull(parseAiIdPortraitReply(reply))
    }

    @Test
    fun `portrait reply with blank fields keeps them blank`() {
        val portrait = parseAiIdPortraitReply("""{"side": "portrait", "id_number": "$validId"}""")

        assertEquals("", portrait?.name)
        assertEquals("", portrait?.ethnicity)
        assertEquals("", portrait?.address)
        assertEquals(validId, portrait?.idNumber)
    }

    @Test
    fun `emblem reply is normalized through the OCR parser`() {
        val reply = """
            {"side": "emblem", "issuer": "北京市公安局朝阳分局", "valid_from": "2013.5.1", "valid_to": "长期"}
        """.trimIndent()

        val emblem = parseAiIdEmblemReply(reply)

        assertEquals("北京市公安局朝阳分局", emblem?.issuer)
        assertEquals("2013.05.01", emblem?.validFrom)
        assertEquals("长期", emblem?.validTo)
    }

    @Test
    fun `emblem reply without an issuer does not borrow the validity line`() {
        val reply = """{"side": "emblem", "valid_from": "2013.05.01", "valid_to": "2033.05.01"}"""

        val emblem = parseAiIdEmblemReply(reply)

        assertEquals("", emblem?.issuer)
        assertEquals("2013.05.01 - 2033.05.01", emblem?.validity)
    }

    @Test
    fun `emblem fields are ignored unless the reply names the emblem side`() {
        assertNull(parseAiIdEmblemReply("""{"side": "none"}"""))
        assertNull(parseAiIdEmblemReply("""{"side": "portrait", "issuer": "北京市公安局"}"""))
        assertNull(parseAiIdEmblemReply("""{"side": "emblem"}"""))
    }

    @Test
    fun `bank trace reports shape, checksum and verdict without any card digit`() {
        val trace = aiBankReplyTrace("```json\n${bankReply("4242 4242 4242 4242")}\n```", ocrPartial = null)

        assertTrue(trace, trace.contains("json=ok"))
        assertTrue(trace, trace.contains("wrapped=true"))
        assertTrue(trace, trace.contains("digits=16 luhn=true scheme=VISA"))
        assertTrue(trace, trace.contains("ocr=none verdict=VERIFIED"))
        assertFalse(trace, trace.contains("4242"))
    }

    @Test
    fun `bank trace counts OCR disagreement and review slots`() {
        val ocrDigits = visa.mapIndexed { index, digit ->
            when (index) {
                5 -> null
                9 -> '7'
                else -> digit
            }
        }
        val trace = aiBankReplyTrace(bankReply(visa), PartialCardNumber(ocrDigits, uncertain = setOf(12)))

        assertTrue(trace, trace.contains("ocr=unread1/doubt1/disagree1"))
        assertTrue(trace, trace.contains("verdict=REVIEW(uncertain=3)"))
        assertFalse(trace, trace.contains("4242"))
    }

    @Test
    fun `bank trace separates malformed, missing and short replies`() {
        assertTrue(aiBankReplyTrace("{\"card_number\": ", null).contains("json=bad"))
        assertTrue(aiBankReplyTrace("No card visible.", null).contains("json=none"))
        val short = aiBankReplyTrace(bankReply("12a45"), null)
        assertTrue(short, short.contains("fieldChars=5 unreadable=0 nonDigits=1 digits=4"))
        assertTrue(short, short.contains("verdict=REJECTED"))
    }

    @Test
    fun `id trace lists filled fields and the checksum without field values`() {
        val reply = """
            {"side": "portrait", "name": "张三", "gender": "女", "ethnicity": "汉",
             "address": "北京市朝阳区某某路1号", "id_number": "$validId"}
        """.trimIndent()

        val trace = aiIdReplyTrace(reply)

        assertTrue(trace, trace.contains("side=portrait"))
        assertTrue(trace, trace.contains("fields=name+gender+eth+addr+issuer-from-to-"))
        assertTrue(trace, trace.contains("idChars=18 idValid=true verdict=PORTRAIT"))
        listOf("张三", "北京", "1101", "1949").forEach { assertFalse(trace, trace.contains(it)) }
    }

    @Test
    fun `id trace never echoes an unexpected side value`() {
        val trace = aiIdReplyTrace("""{"side": "张三", "issuer": "北京市公安局"}""")

        assertTrue(trace, trace.contains("side=? "))
        assertTrue(trace, trace.contains("verdict=REJECTED"))
        assertFalse(trace, trace.contains("张三"))
        assertFalse(trace, trace.contains("北京"))
    }

    private val unionPay19 = luhnComplete("622262011003808330")

    private fun replaceAt(number: String, index: Int, digit: Char) =
        number.substring(0, index) + digit + number.substring(index + 1)

    private fun wrongAt(number: String, index: Int) = replaceAt(number, index, if (number[index] == '7') '1' else '7')

    @Test
    fun `combine keeps a reading that verifies on its own`() {
        val dropped = unionPay19.removeRange(2, 3)

        val reading = combineAiBankReadings(listOf(bankReply(dropped), bankReply(unionPay19)), null)

        assertEquals(unionPay19, (reading as AiBankReading.Verified).card.number)
    }

    @Test
    fun `combine settles two single-digit misreads with the checksum`() {
        val first = wrongAt(unionPay19, 9)
        val second = wrongAt(unionPay19, 14)
        assertFalse(isLuhnValid(first))
        assertFalse(isLuhnValid(second))
        // The double misread is the only other combination; it must fail too for the vote to be unique.
        assertFalse(isLuhnValid(wrongAt(wrongAt(unionPay19, 9), 14)))

        val reading = combineAiBankReadings(listOf(bankReply(first), bankReply(second)), null)

        assertEquals(unionPay19, (reading as AiBankReading.Verified).card.number)
    }

    @Test
    fun `combine votes within the most common length`() {
        val dropped = unionPay19.removeRange(4, 5)
        val first = wrongAt(unionPay19, 7)
        val second = wrongAt(unionPay19, 15)

        val reading = combineAiBankReadings(
            listOf(bankReply(dropped), bankReply(first), bankReply(second)),
            null,
        )

        assertEquals(unionPay19, (reading as AiBankReading.Verified).card.number)
    }

    @Test
    fun `combinations that both pass the checksum are not guessed between`() {
        // Misreads at 3 and 12 happen to cancel out in Luhn, so two candidates verify.
        assertTrue(isLuhnValid(wrongAt(wrongAt(unionPay19, 3), 12)))

        val reading = combineAiBankReadings(listOf(bankReply(wrongAt(unionPay19, 3)), bankReply(wrongAt(unionPay19, 12))), null)

        assertEquals(setOf(3, 12), (reading as AiBankReading.NeedsReview).partial.uncertain)
    }

    @Test
    fun `agreeing readings that fail the checksum go to review`() {
        val wrong = wrongAt(unionPay19, 5)

        val reading = combineAiBankReadings(listOf(bankReply(wrong), bankReply(wrong)), null)

        val review = reading as AiBankReading.NeedsReview
        assertEquals(wrong, review.partial.text)
        assertTrue(review.partial.uncertain.isEmpty())
    }

    @Test
    fun `wide disagreement is not searched and goes to review`() {
        var other = unionPay19
        listOf(1, 4, 8, 12).forEach { other = wrongAt(other, it) }

        val reading = combineAiBankReadings(listOf(bankReply(wrongAt(unionPay19, 16)), bankReply(other)), null)

        assertEquals(setOf(1, 4, 8, 12, 16), (reading as AiBankReading.NeedsReview).partial.uncertain)
    }

    @Test
    fun `confident OCR digits vote alongside the model`() {
        val wrong = wrongAt(unionPay19, 9)
        // Two model readings disagree at slot 9; OCR read slot 9 correctly.
        val ocr = PartialCardNumber(unionPay19.mapIndexed { index, digit -> digit.takeIf { index != 2 } }, emptySet())

        val reading = combineAiBankReadings(listOf(bankReply(wrong), bankReply(wrongAt(unionPay19, 14))), ocr)

        assertEquals(unionPay19, (reading as AiBankReading.Verified).card.number)
    }

    @Test
    fun `lone readings of different lengths fall back to the issued length`() {
        val reading = combineAiBankReadings(
            listOf(bankReply(unionPay19.removeRange(4, 5)), bankReply(wrongAt(unionPay19, 6))),
            null,
        )

        assertEquals(19, (reading as AiBankReading.NeedsReview).partial.digits.size)
        assertNull(combineAiBankReadings(listOf("{}", "no json"), null))
    }

    @Test
    fun `combine trace reports lengths and verdict without digits`() {
        val trace = aiBankCombineTrace(
            listOf(bankReply(unionPay19.removeRange(2, 3)), bankReply(unionPay19), "nothing"),
            null,
        )

        assertEquals("combine views=3 lengths=[18, 19, 0] ocr=none verdict=VERIFIED(len=19,scheme=UNIONPAY)", trace)
    }

}
