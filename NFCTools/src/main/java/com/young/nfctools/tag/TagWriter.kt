package com.young.nfctools.tag

import android.nfc.FormatException
import android.nfc.NdefMessage
import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.nfc.tech.TagTechnology
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Writes one message to a tag, either an already formatted NDEF tag or a blank one that has
 * to be formatted first. The written bytes are read back and compared; a tag that leaves too
 * early reports [WriteResult.TagLost] and never success.
 */
class TagWriter {

    /**
     * @param overwriteExisting when false, a tag that already holds records returns
     * [WriteResult.OverwriteRequired] without writing, so the user can confirm first.
     */
    suspend fun write(
        tag: Tag,
        message: NdefMessage,
        overwriteExisting: Boolean
    ): WriteResult = withContext(Dispatchers.IO) {
        val bytes = message.toByteArray()
        val ndef = Ndef.get(tag)
            ?: return@withContext format(tag, message)
        try {
            ndef.connect()
            try {
                TagWritePolicy.checkCapacity(ndef.isWritable, bytes.size, ndef.maxSize)
                    ?.let { return@withContext it }
                // A tag whose existing records cannot be read must not be overwritten
                // silently; only a genuinely empty tag skips the confirmation.
                val existing = try {
                    ndef.ndefMessage
                } catch (lost: TagLostException) {
                    return@withContext WriteResult.TagLost
                } catch (format: FormatException) {
                    return@withContext WriteResult.BadFormat
                } catch (io: IOException) {
                    return@withContext WriteResult.IoError
                }
                val existingSize = existing?.toByteArray()?.size ?: 0
                TagWritePolicy.checkOverwrite(
                    overwriteExisting = overwriteExisting,
                    existingRecordCount = existing?.records?.size ?: 0,
                    existingSize = existingSize
                )?.let { return@withContext it }
                ndef.writeNdefMessage(message)
                val readBack = try {
                    ndef.ndefMessage?.toByteArray()
                } catch (lost: TagLostException) {
                    return@withContext WriteResult.TagLost
                } catch (format: FormatException) {
                    return@withContext WriteResult.VerifyFailed
                } catch (io: IOException) {
                    return@withContext WriteResult.VerifyFailed
                }
                if (readBack == null || !readBack.contentEquals(bytes)) {
                    WriteResult.VerifyFailed
                } else {
                    WriteResult.Success
                }
            } finally {
                closeQuietly(ndef)
            }
        } catch (lost: TagLostException) {
            WriteResult.TagLost
        } catch (format: FormatException) {
            WriteResult.BadFormat
        } catch (io: IOException) {
            WriteResult.IoError
        }
    }

    /**
     * A blank tag is formatted and written in one step. There is no read-back here: most
     * phones only expose the fresh tag as NDEF after the user taps it a second time.
     */
    private fun format(tag: Tag, message: NdefMessage): WriteResult {
        val formatable = NdefFormatable.get(tag) ?: return WriteResult.Unsupported
        return try {
            formatable.connect()
            try {
                formatable.format(message)
                WriteResult.Success
            } finally {
                closeQuietly(formatable)
            }
        } catch (lost: TagLostException) {
            WriteResult.TagLost
        } catch (format: FormatException) {
            WriteResult.BadFormat
        } catch (io: IOException) {
            WriteResult.IoError
        }
    }
}

/** Closing a tag that already left the field throws too; that must not hide the real result. */
private fun closeQuietly(technology: TagTechnology) {
    try {
        technology.close()
    } catch (ignored: IOException) {
    }
}
