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
 * dispatch UI, and NFC-F is deliberately left off so FeliCa cards (Octopus and
 * transit cards) never match.
 *
 * Collect this only while the activity is RESUMED; cancelling the collection
 * disables reader mode again.
 */
class NfcTagSource(private val activity: Activity) {

    fun tags(): Flow<Tag> = callbackFlow {
        val adapter = activity.getSystemService(NfcManager::class.java)?.defaultAdapter
        if (adapter == null || !adapter.isEnabled) {
            // Enabling reader mode on a disabled adapter is an error; the
            // activity re-enters RESUME after the user turns NFC on.
            close()
            return@callbackFlow
        }
        val callback = NfcAdapter.ReaderCallback { tag -> trySend(tag) }
        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
        adapter.enableReaderMode(activity, callback, flags, null)
        awaitClose { adapter.disableReaderMode(activity) }
    }
}
