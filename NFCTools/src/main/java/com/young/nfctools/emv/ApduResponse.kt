package com.young.nfctools.emv

/** Response APDU split into data and status word. */
data class ApduResponse(val data: ByteArray, val sw1: Int, val sw2: Int) {

    val isSuccess: Boolean get() = sw1 == 0x90 && sw2 == 0x00

    companion object {
        fun parse(raw: ByteArray): ApduResponse {
            require(raw.size >= 2) { "Response APDU shorter than its status word" }
            val sw1 = raw[raw.size - 2].toInt() and 0xFF
            val sw2 = raw[raw.size - 1].toInt() and 0xFF
            return ApduResponse(raw.copyOfRange(0, raw.size - 2), sw1, sw2)
        }
    }
}
