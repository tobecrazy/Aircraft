package com.young.nfctools.emv

/**
 * Terminal country and currency sent in the GPO. Cards in greater China are
 * tried in this order; a card that rejects the first profile is asked again
 * with the next one, because some issuers validate the country code.
 */
data class TerminalProfile(
    val name: String,
    val countryCode: ByteArray,
    val currencyCode: ByteArray
) {
    companion object {
        val CN = TerminalProfile("CN", "0156".hexToBytes(), "0156".hexToBytes())
        val HK = TerminalProfile("HK", "0344".hexToBytes(), "0344".hexToBytes())
        val TW = TerminalProfile("TW", "0158".hexToBytes(), "0901".hexToBytes())
        val MO = TerminalProfile("MO", "0446".hexToBytes(), "0446".hexToBytes())

        val DEFAULT_PROFILES = listOf(CN, HK, TW, MO)
    }
}
