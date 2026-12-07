package com.young.nfctools.emv

/**
 * BER-TLV parser and search helper. EMV responses are short and strictly
 * nested, so a flat top-level parse plus a recursive tag search is enough.
 */
object TlvParser {

    /** Parses a top-level TLV sequence. Throws [TlvException] on malformed input. */
    fun parse(data: ByteArray): List<Tlv> {
        val result = mutableListOf<Tlv>()
        var index = 0
        while (index < data.size) {
            // 00 bytes are padding between elements, never a valid tag prefix.
            if (data[index] == 0.toByte()) {
                index++
                continue
            }
            val (tag, afterTag) = readTag(data, index)
            val (length, afterLength) = readLength(data, afterTag)
            if (afterLength + length > data.size) {
                throw TlvException("TLV length " + length + " overruns " + data.size + " bytes")
            }
            result += Tlv(tag, data.copyOfRange(afterLength, afterLength + length))
            index = afterLength + length
        }
        return result
    }

    fun parseOrEmpty(data: ByteArray): List<Tlv> =
        try {
            parse(data)
        } catch (e: TlvException) {
            emptyList()
        }

    /** Every value whose tag matches, searching into constructed templates. */
    fun findAll(tlvs: List<Tlv>, tag: Int): List<ByteArray> {
        val values = mutableListOf<ByteArray>()
        walk(tlvs) { tlv ->
            if (tlv.tag == tag) values += tlv.value
        }
        return values
    }

    fun findFirst(tlvs: List<Tlv>, tag: Int): ByteArray? = findAll(tlvs, tag).firstOrNull()

    /** Calls [block] for the sequence and every nested constructed element. */
    fun walk(tlvs: List<Tlv>, block: (Tlv) -> Unit) {
        for (tlv in tlvs) {
            block(tlv)
            if (tlv.isConstructed) walk(parseOrEmpty(tlv.value), block)
        }
    }

    /** Reads one tag starting at [index]; returns the tag and the next index. */
    internal fun readTag(data: ByteArray, index: Int): Pair<Int, Int> {
        if (index >= data.size) throw TlvException("Missing tag")
        var cursor = index
        val first = data[cursor].toInt() and 0xFF
        cursor++
        if (first and 0x1F == 0x1F) {
            do {
                if (cursor >= data.size) throw TlvException("Truncated tag")
                val next = data[cursor].toInt() and 0xFF
                cursor++
                if (cursor - index > 3) throw TlvException("Tag longer than 3 bytes")
                if (next and 0x80 == 0) break
            } while (true)
        }
        var tag = 0
        for (byteIndex in index until cursor) {
            tag = (tag shl 8) or (data[byteIndex].toInt() and 0xFF)
        }
        return tag to cursor
    }

    /** Reads one BER length starting at [index]; returns the length and next index. */
    internal fun readLength(data: ByteArray, index: Int): Pair<Int, Int> {
        if (index >= data.size) throw TlvException("Missing length")
        val first = data[index].toInt() and 0xFF
        if (first < 0x80) return first to index + 1
        val byteCount = first and 0x7F
        if (byteCount == 0 || byteCount > 3) {
            throw TlvException("Unsupported length form 0x%02X".format(first))
        }
        if (index + 1 + byteCount > data.size) throw TlvException("Truncated length")
        var length = 0
        for (offset in 0 until byteCount) {
            length = (length shl 8) or (data[index + 1 + offset].toInt() and 0xFF)
        }
        return length to index + 1 + byteCount
    }
}
