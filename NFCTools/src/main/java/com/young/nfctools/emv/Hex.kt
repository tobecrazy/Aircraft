package com.young.nfctools.emv

/** Uppercase, unseparated hex. Card data is never logged; only AIDs use this. */
internal fun ByteArray.toHex(): String = buildString(size * 2) {
    for (byte in this@toHex) append("%02X".format(byte.toInt() and 0xFF))
}

internal fun String.hexToBytes(): ByteArray {
    val cleaned = filterNot(Char::isWhitespace)
    require(cleaned.length % 2 == 0) { "Hex string must have an even length" }
    return ByteArray(cleaned.length / 2) { index ->
        cleaned.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}
