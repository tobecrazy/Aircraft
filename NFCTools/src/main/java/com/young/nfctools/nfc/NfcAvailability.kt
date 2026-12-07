package com.young.nfctools.nfc

import android.content.Context
import android.nfc.NfcManager

enum class NfcAvailability { UNSUPPORTED, DISABLED, ENABLED }

/** Reads the adapter state; a device without an NFC radio reports UNSUPPORTED. */
object NfcAvailabilityChecker {

    fun check(context: Context): NfcAvailability {
        val adapter = context.getSystemService(NfcManager::class.java)?.defaultAdapter
            ?: return NfcAvailability.UNSUPPORTED
        return if (adapter.isEnabled) NfcAvailability.ENABLED else NfcAvailability.DISABLED
    }
}
