package com.young.nfctools.tag

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Parses raw NDEF record fields into [TagRecord]s. Deliberately pure Kotlin: tag payloads are
 * untrusted input, and every branch (empty payload, a language length past the payload, an
 * unknown URI prefix) has to be covered by plain JVM tests without a tag or a phone.
 */
internal object NdefRecordParser {

    private val URI_TYPE = byteArrayOf('U'.code.toByte())
    private val TEXT_TYPE = byteArrayOf('T'.code.toByte())

    /**
     * The 36 URI prefixes NDEF assigns to the first payload byte of a link record, so the
     * common scheme and host never cost a full string.
     */
    internal val URI_PREFIXES: List<String> = listOf(
        "",
        "http://www.",
        "https://www.",
        "http://",
        "https://",
        "tel:",
        "mailto:",
        "ftp://anonymous:anonymous@",
        "ftp://ftp.",
        "ftps://",
        "sftp://",
        "smb://",
        "nfs://",
        "ftp://",
        "dav://",
        "news:",
        "telnet://",
        "imap:",
        "rtsp://",
        "urn:",
        "pop:",
        "sip:",
        "sips:",
        "tftp:",
        "btspp://",
        "btl2cap://",
        "btgoep://",
        "tcpobex://",
        "irdaobex://",
        "file://",
        "urn:epc:id:",
        "urn:epc:tag:",
        "urn:epc:pat:",
        "urn:epc:raw:",
        "urn:epc:",
        "urn:nfc:"
    )

    fun parse(tnf: Short, type: ByteArray, payload: ByteArray): TagRecord = when {
        tnf == TagTnf.WELL_KNOWN && type.contentEquals(URI_TYPE) ->
            decodeUri(payload)?.let(TagRecord::Uri) ?: other(tnf, type, payload)

        tnf == TagTnf.WELL_KNOWN && type.contentEquals(TEXT_TYPE) ->
            decodeText(payload) ?: other(tnf, type, payload)

        else -> other(tnf, type, payload)
    }

    /** A link record is one prefix byte followed by the remaining bytes of the address. */
    internal fun decodeUri(payload: ByteArray): String? {
        if (payload.isEmpty()) return null
        val prefixCode = payload[0].toInt() and 0xFF
        val text = if (prefixCode < URI_PREFIXES.size) {
            URI_PREFIXES[prefixCode] + String(payload, 1, payload.size - 1, StandardCharsets.UTF_8)
        } else {
            // An unknown prefix byte is part of the address itself.
            String(payload, StandardCharsets.UTF_8)
        }
        return text.takeIf { it.isNotBlank() }
    }

    /**
     * Text payload: status byte (bit 7 selects UTF-16, bits 0-5 hold the language length),
     * then the language code and the body.
     */
    internal fun decodeText(payload: ByteArray): TagRecord.Text? {
        if (payload.isEmpty()) return null
        val status = payload[0].toInt() and 0xFF
        val languageLength = status and 0x3F
        if (1 + languageLength > payload.size) return null
        val charset: Charset = if (status and 0x80 != 0) StandardCharsets.UTF_16 else StandardCharsets.UTF_8
        val language = String(payload, 1, languageLength, StandardCharsets.US_ASCII)
        val body = String(
            payload,
            1 + languageLength,
            payload.size - 1 - languageLength,
            charset
        )
        return TagRecord.Text(language, body.take(MAX_RECORD_TEXT_CHARS))
    }

    private fun other(tnf: Short, type: ByteArray, payload: ByteArray): TagRecord.Other =
        TagRecord.Other(
            tnf = tnf,
            typeName = type.takeIf { it.isNotEmpty() }
                ?.let { String(it, StandardCharsets.UTF_8) }
                ?.asDisplayText(MAX_TYPE_NAME_CHARS),
            payloadSize = payload.size
        )
}
