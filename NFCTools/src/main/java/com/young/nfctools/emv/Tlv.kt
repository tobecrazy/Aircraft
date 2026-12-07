package com.young.nfctools.emv

/**
 * One BER-TLV element as found on an EMV card. The tag is the big-endian tag
 * value (for example 0x9F6B), so two- and three-byte tags fit in an Int.
 */
data class Tlv(val tag: Int, val value: ByteArray) {

    /** Constructed templates (6F, A5, BF0C, 61, 70, 77) wrap further TLVs. */
    val isConstructed: Boolean
        get() {
            val firstByte = when {
                tag > 0xFFFF -> (tag ushr 16) and 0xFF
                tag > 0xFF -> (tag ushr 8) and 0xFF
                else -> tag and 0xFF
            }
            return firstByte and 0x20 != 0
        }
}

class TlvException(message: String) : Exception(message)
