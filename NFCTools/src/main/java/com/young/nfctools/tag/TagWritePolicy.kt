package com.young.nfctools.tag

/**
 * The order of the write pre-checks, split out so it can be tested without a tag: a locked
 * tag is reported before its size, and an existing message is only replaced with consent.
 * A null result means the write may proceed.
 */
internal object TagWritePolicy {

    fun checkCapacity(writable: Boolean, messageSize: Int, maxSize: Int): WriteResult? = when {
        !writable -> WriteResult.ReadOnly
        messageSize > maxSize -> WriteResult.TooLarge(messageSize, maxSize)
        else -> null
    }

    fun checkOverwrite(
        overwriteExisting: Boolean,
        existingRecordCount: Int,
        existingSize: Int
    ): WriteResult? =
        if (!overwriteExisting && existingSize > 0) {
            WriteResult.OverwriteRequired(existingRecordCount, existingSize)
        } else {
            null
        }
}
