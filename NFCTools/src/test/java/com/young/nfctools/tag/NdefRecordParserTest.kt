package com.young.nfctools.tag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Malformed tag payloads must degrade to an opaque record, never to an exception. */
class NdefRecordParserTest {

    private val uriType = "U".toByteArray()
    private val textType = "T".toByteArray()

    @Test
    fun knownUriPrefixIsExpanded() {
        val payload = byteArrayOf(0x04) + "example.com/p/123".toByteArray()

        val record = NdefRecordParser.parse(TagTnf.WELL_KNOWN, uriType, payload)

        assertEquals(TagRecord.Uri("https://example.com/p/123"), record)
    }

    @Test
    fun unknownUriPrefixStaysPartOfTheAddress() {
        val payload = byteArrayOf(0x30) + "custom://host/path".toByteArray()

        val record = NdefRecordParser.parse(TagTnf.WELL_KNOWN, uriType, payload)

        assertEquals(TagRecord.Uri("0custom://host/path"), record)
    }

    @Test
    fun emptyUriPayloadBecomesAnOpaqueRecord() {
        val record = NdefRecordParser.parse(TagTnf.WELL_KNOWN, uriType, ByteArray(0))

        assertTrue(record is TagRecord.Other)
        assertEquals(0, (record as TagRecord.Other).payloadSize)
    }

    @Test
    fun utf8TextRecordDecodesLanguageAndBody() {
        val payload = textPayload("zh", "备注文本", utf16 = false)

        val record = NdefRecordParser.parse(TagTnf.WELL_KNOWN, textType, payload)

        assertEquals(TagRecord.Text("zh", "备注文本"), record)
    }

    @Test
    fun utf16TextRecordDecodesTheBody() {
        val payload = textPayload("en", "Hello", utf16 = true)

        val record = NdefRecordParser.parse(TagTnf.WELL_KNOWN, textType, payload)

        assertEquals(TagRecord.Text("en", "Hello"), record)
    }

    @Test
    fun languageLengthPastThePayloadBecomesAnOpaqueRecord() {
        // Status says five language bytes, but only one follows.
        val payload = byteArrayOf(0x05, 'e'.code.toByte())

        val record = NdefRecordParser.parse(TagTnf.WELL_KNOWN, textType, payload)

        assertTrue(record is TagRecord.Other)
    }

    @Test
    fun textBodyIsCappedAtTheRecordLimit() {
        val payload = textPayload("zh", "x".repeat(MAX_RECORD_TEXT_CHARS + 500), utf16 = false)

        val record = NdefRecordParser.parse(TagTnf.WELL_KNOWN, textType, payload)

        assertEquals(MAX_RECORD_TEXT_CHARS, (record as TagRecord.Text).text.length)
    }

    @Test
    fun mimeRecordKeepsOnlyItsTypeAndSize() {
        val record = NdefRecordParser.parse(
            TagTnf.MIME_MEDIA,
            "application/pdf".toByteArray(),
            ByteArray(42)
        )

        assertEquals(
            TagRecord.Other(TagTnf.MIME_MEDIA, "application/pdf", 42),
            record
        )
    }

    @Test
    fun unrelatedWellKnownTypeIsOpaque() {
        val record = NdefRecordParser.parse(
            TagTnf.WELL_KNOWN,
            "Sp".toByteArray(),
            ByteArray(10)
        )

        assertEquals(TagRecord.Other(TagTnf.WELL_KNOWN, "Sp", 10), record)
    }

    @Test
    fun emptyRecordHasNoTypeName() {
        val record = NdefRecordParser.parse(TagTnf.EMPTY, ByteArray(0), ByteArray(0))

        assertEquals(TagRecord.Other(TagTnf.EMPTY, null, 0), record)
    }

    @Test
    fun displayTextDropsControlCharactersAndCutsLongValues() {
        val raw = "a\u0000b\u0007c" + "y".repeat(20)

        val shown = raw.asDisplayText(8)

        assertEquals("a b cyyy\u2026", shown)
    }

    private fun textPayload(language: String, body: String, utf16: Boolean): ByteArray {
        val languageBytes = language.toByteArray(Charsets.US_ASCII)
        val bodyBytes = body.toByteArray(if (utf16) Charsets.UTF_16 else Charsets.UTF_8)
        val status = (languageBytes.size or (if (utf16) 0x80 else 0)).toByte()
        return byteArrayOf(status) + languageBytes + bodyBytes
    }
}
