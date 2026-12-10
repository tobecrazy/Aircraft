package com.young.nfctools.nfc

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.NfcManager
import android.nfc.Tag
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Reader-mode tag stream. Enabling reader mode suppresses the system tag
 * dispatch UI.
 *
 * Collect this only while the activity is RESUMED; cancelling the collection
 * disables reader mode again.
 */
class NfcTagSource(private val activity: Activity) {

    /**
     * @param flags reader-mode flags; pass [CARD_FLAGS] for the bank-card screen and
     * [TAG_FLAGS] for NDEF tags, which must keep the platform NDEF probe enabled.
     */
    fun tags(flags: Int = CARD_FLAGS): Flow<Tag> = callbackFlow {
        val adapter = activity.getSystemService(NfcManager::class.java)?.defaultAdapter
        if (adapter == null || !adapter.isEnabled) {
            // Enabling reader mode on a disabled adapter is an error; the
            // activity re-enters RESUME after the user turns NFC on.
            close()
            return@callbackFlow
        }
        val callback = NfcAdapter.ReaderCallback { tag -> trySend(tag) }
        adapter.enableReaderMode(activity, callback, flags, null)
        awaitClose { adapter.disableReaderMode(activity) }
    }

    companion object {
        /**
         * Bank cards: ISO-DEP only, and NFC-F stays off so FeliCa cards (Octopus and
         * transit cards) never match. The platform NDEF probe is skipped because the EMV
         * reader talks raw APDUs.
         */
        const val CARD_FLAGS: Int = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK

        /**
         * NDEF tags: every tag technology a phone supports. The NDEF check must stay
         * enabled, otherwise the framework never populates the tag's NDEF data and
         * Ndef.get(tag) returns null.
         */
        const val TAG_FLAGS: Int = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V
    }
}
