package com.young.nfctools.tag

import android.nfc.FormatException
import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.Ndef
import android.nfc.tech.TagTechnology
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Reads NDEF records from a tag handed over by reader mode. Every failure maps to a result
 * instead of an exception, so the screen never has to guard a call.
 */
class TagReader {

    suspend fun read(tag: Tag): TagReadResult = withContext(Dispatchers.IO) {
        val ndef = Ndef.get(tag)
            ?: return@withContext TagReadResult.NotNdef(tag.techList.toList())
        try {
            ndef.connect()
            val message = ndef.ndefMessage
            TagReadResult.Ok(
                records = message?.records.orEmpty()
                    .take(MAX_RECORDS)
                    .map { NdefRecordParser.parse(it.tnf, it.type, it.payload) },
                writable = ndef.isWritable,
                usedSize = message?.toByteArray()?.size ?: 0,
                maxSize = ndef.maxSize
            )
        } catch (lost: TagLostException) {
            TagReadResult.TagLost
        } catch (format: FormatException) {
            TagReadResult.BadFormat
        } catch (io: IOException) {
            TagReadResult.IoError
        } finally {
            closeQuietly(ndef)
        }
    }

    private companion object {
        /** A crafted tag must not be able to build an unbounded record list. */
        const val MAX_RECORDS = 16
    }
}

/** Closing a tag that already left the field throws too; that must not hide the real result. */
private fun closeQuietly(technology: TagTechnology) {
    try {
        technology.close()
    } catch (ignored: IOException) {
    }
}
