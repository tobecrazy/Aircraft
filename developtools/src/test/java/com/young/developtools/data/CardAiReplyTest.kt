package com.young.developtools.data

import com.young.developtools.utils.SUPPORTED_CARD_AI_MODELS
import com.young.developtools.utils.installedCardAiModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CardAiReplyTest {

    @get:Rule
    val folder = TemporaryFolder()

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
        assertTrue(short, short.contains("fieldChars=5 nonDigits=1 digits=4"))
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

    @Test
    fun `installed models are listed E4B first, ignoring partial or unknown files`() {
        val directory = folder.root
        assertTrue(installedCardAiModels(null).isEmpty())
        assertTrue(installedCardAiModels(directory).isEmpty())

        java.io.File(directory, "Qwen3-ASR-1.7B-15s.litertlm").writeText("x")
        java.io.File(directory, "gemma-4-E4B-it.litertlm.part").writeText("x")
        java.io.File(directory, "gemma-4-E4B-it.litertlm").createNewFile()
        assertTrue(installedCardAiModels(directory).isEmpty())

        java.io.File(directory, SUPPORTED_CARD_AI_MODELS[1]).writeText("x")
        assertEquals(listOf(SUPPORTED_CARD_AI_MODELS[1]), installedCardAiModels(directory).map { it.name })

        java.io.File(directory, SUPPORTED_CARD_AI_MODELS[0]).writeText("x")
        assertEquals(SUPPORTED_CARD_AI_MODELS, installedCardAiModels(directory).map { it.name })
    }
}
