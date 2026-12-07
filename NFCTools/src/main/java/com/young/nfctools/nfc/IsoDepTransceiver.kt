package com.young.nfctools.nfc

import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.IsoDep
import com.young.nfctools.emv.CardLostException
import com.young.nfctools.emv.Transceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException

/** The tag did not expose an ISO-DEP (ISO 14443-4) interface. */
class NotIsoDepException : Exception("Tag does not expose IsoDep")

/** IsoDep transport; every transceive runs on the IO dispatcher. */
class IsoDepTransceiver(tag: Tag) : Transceiver, Closeable {

    private val isoDep: IsoDep = IsoDep.get(tag) ?: throw NotIsoDepException()

    init {
        isoDep.timeout = TIMEOUT_MS
    }

    override suspend fun transceive(command: ByteArray): ByteArray = withContext(Dispatchers.IO) {
        if (!isoDep.isConnected) isoDep.connect()
        try {
            isoDep.transceive(command)
        } catch (lost: TagLostException) {
            throw CardLostException("Card left the field", lost)
        }
    }

    override fun close() {
        try {
            isoDep.close()
        } catch (ignored: IOException) {
            // Closing a card that already left the field is expected.
        }
    }

    private companion object {
        const val TIMEOUT_MS = 5_000
    }
}
