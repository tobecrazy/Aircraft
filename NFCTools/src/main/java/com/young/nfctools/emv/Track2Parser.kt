package com.young.nfctools.emv

/** Track 2 equivalent data: PAN, separator, YYMM expiry, service code. */
data class Track2(val pan: String, val expiry: Expiry?)

object Track2Parser {

    fun parse(value: ByteArray): Track2? =
        listOfNotNull(decodeBcd(value), decodeAscii(value)).firstNotNullOfOrNull(::parseText)

    private fun parseText(text: String): Track2? {
        val separator = text.indexOfFirst { it == 'D' || it == '=' }
        if (separator <= 0) return null
        val pan = text.take(separator).filter(Char::isDigit)
        if (pan.length !in 12..19) return null
        val service = text.substring(separator + 1).takeWhile(Char::isDigit)
        val expiry = if (service.length >= 4) expiryFrom(service.substring(0, 4)) else null
        return Track2(pan, expiry)
    }

    private fun expiryFrom(yymm: String): Expiry? {
        val month = yymm.substring(2, 4).toIntOrNull() ?: return null
        val year = yymm.substring(0, 2).toIntOrNull() ?: return null
        if (month !in 1..12) return null
        return Expiry(month = month, year = 2000 + year)
    }

    /** Track 2 is BCD: two digits per byte, D as the separator, F as padding. */
    private fun decodeBcd(value: ByteArray): String? {
        if (value.isEmpty()) return null
        val text = StringBuilder()
        outer@ for (byte in value) {
            val nibbles = intArrayOf((byte.toInt() ushr 4) and 0x0F, byte.toInt() and 0x0F)
            for (nibble in nibbles) {
                when {
                    nibble <= 9 -> text.append('0' + nibble)
                    nibble == 0x0D -> text.append('D')
                    nibble == 0x0F -> break@outer
                    else -> break@outer
                }
            }
        }
        return text.toString().takeIf { it.contains('D') }
    }

    /** Some issuers return Track 2 as ASCII rather than BCD. */
    private fun decodeAscii(value: ByteArray): String? {
        val text = StringBuilder()
        for (byte in value) {
            when (val char = byte.toInt() and 0xFF) {
                in 0x30..0x39 -> text.append(char.toChar())
                0x44, 0x64, 0x3D -> text.append('D')
                0x46, 0x66 -> text.append('F')
                else -> return null
            }
        }
        return text.toString().trimEnd('F').takeIf { it.contains('D') }
    }
}
