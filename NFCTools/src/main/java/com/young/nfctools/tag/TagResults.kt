package com.young.nfctools.tag

/** Outcome of one read attempt. A formatted but empty tag yields Ok with no records. */
sealed interface TagReadResult {
    data class Ok(
        val records: List<TagRecord>,
        val writable: Boolean,
        val usedSize: Int,
        val maxSize: Int
    ) : TagReadResult

    /** The tag answered but carries no NDEF data (bank cards, MIFARE Classic, ...). */
    data class NotNdef(val technologies: List<String>) : TagReadResult

    data object TagLost : TagReadResult
    data object IoError : TagReadResult
    data object BadFormat : TagReadResult
}

/** Outcome of one write attempt. */
sealed interface WriteResult {
    data object Success : WriteResult

    /** The tag already holds content and the user has not confirmed replacing it. */
    data class OverwriteRequired(val recordCount: Int, val usedSize: Int) : WriteResult

    data object ReadOnly : WriteResult
    data class TooLarge(val size: Int, val maxSize: Int) : WriteResult
    data object VerifyFailed : WriteResult
    data object Unsupported : WriteResult
    data object TagLost : WriteResult
    data object IoError : WriteResult
    data object BadFormat : WriteResult
}
