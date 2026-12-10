package com.young.nfctools.tag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagWritePolicyTest {

    @Test
    fun lockedTagIsReportedBeforeItsCapacity() {
        assertEquals(
            WriteResult.ReadOnly,
            TagWritePolicy.checkCapacity(writable = false, messageSize = 500, maxSize = 100)
        )
    }

    @Test
    fun messageLargerThanTheTagIsRejectedWithBothSizes() {
        assertEquals(
            WriteResult.TooLarge(120, 100),
            TagWritePolicy.checkCapacity(writable = true, messageSize = 120, maxSize = 100)
        )
    }

    @Test
    fun messageThatFitsMayBeWritten() {
        assertNull(
            TagWritePolicy.checkCapacity(writable = true, messageSize = 100, maxSize = 100)
        )
    }

    @Test
    fun existingRecordsNeedConfirmationBeforeBeingReplaced() {
        assertEquals(
            WriteResult.OverwriteRequired(recordCount = 2, usedSize = 40),
            TagWritePolicy.checkOverwrite(
                overwriteExisting = false,
                existingRecordCount = 2,
                existingSize = 40
            )
        )
    }

    @Test
    fun emptyTagIsWrittenWithoutConfirmation() {
        assertNull(
            TagWritePolicy.checkOverwrite(
                overwriteExisting = false,
                existingRecordCount = 0,
                existingSize = 0
            )
        )
    }

    @Test
    fun confirmedOverwriteSkipsThePrompt() {
        assertNull(
            TagWritePolicy.checkOverwrite(
                overwriteExisting = true,
                existingRecordCount = 2,
                existingSize = 40
            )
        )
    }
}
