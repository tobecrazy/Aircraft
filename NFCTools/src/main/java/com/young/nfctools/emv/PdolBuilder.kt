package com.young.nfctools.emv

import java.time.LocalDateTime
import kotlin.random.Random

/**
 * Fills the PDOL declared by the card with read-only terminal data: country,
 * currency, date, unpredictable number and zeroed amounts. Unknown tags are
 * zero-padded to their declared length, which is what a read-only enquiry
 * expects.
 */
object PdolBuilder {

    fun build(
        pdol: ByteArray,
        profile: TerminalProfile,
        now: LocalDateTime = LocalDateTime.now(),
        random: Random = Random.Default
    ): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        var index = 0
        while (index < pdol.size) {
            val (tag, afterTag) = TlvParser.readTag(pdol, index)
            val (length, afterLength) = TlvParser.readLength(pdol, afterTag)
            output.write(fit(valueFor(tag, length, profile, now, random), length))
            index = afterLength
        }
        return output.toByteArray()
    }

    private fun valueFor(
        tag: Int,
        length: Int,
        profile: TerminalProfile,
        now: LocalDateTime,
        random: Random
    ): ByteArray = when (tag) {
        0x9F66 -> byteArrayOf(0x27, 0x00, 0x00, 0x00)
        0x9F1A -> profile.countryCode
        0x5F2A -> profile.currencyCode
        0x9F37 -> ByteArray(4).also { random.nextBytes(it) }
        0x9A -> bcd(now.year % 100, now.monthValue, now.dayOfMonth)
        0x9F21 -> bcd(now.hour, now.minute, now.second)
        0x5F2D -> byteArrayOf(0x7A, 0x68) // "zh"
        0x9F35 -> byteArrayOf(0x22)
        0x9F33 -> byteArrayOf(0xE0.toByte(), 0xF8.toByte(), 0xC8.toByte())
        0x9F40 -> byteArrayOf(0xF0.toByte(), 0x00, 0xF0.toByte(), 0xA0.toByte(), 0x01)
        else -> ByteArray(length)
    }

    private fun bcd(first: Int, second: Int, third: Int): ByteArray = byteArrayOf(
        (((first / 10) shl 4) or (first % 10)).toByte(),
        (((second / 10) shl 4) or (second % 10)).toByte(),
        (((third / 10) shl 4) or (third % 10)).toByte()
    )

    private fun fit(value: ByteArray, length: Int): ByteArray = when {
        value.size == length -> value
        value.size > length -> value.copyOf(length)
        else -> value + ByteArray(length - value.size)
    }
}
