package com.young.nfctools.tag

/**
 * What the write editor currently holds. It travels to the writer as one message, so the
 * bytes the screen previews are the bytes the tag receives.
 */
data class TagDraft(
    val uri: String = "",
    val text: String = "",
    val language: String = DEFAULT_LANGUAGE
) {
    val hasUri: Boolean get() = uri.isNotBlank()
    val hasText: Boolean get() = text.isNotBlank()
    val canWrite: Boolean get() = (hasUri || hasText) && (!hasUri || TagMessage.isValidUri(uri))

    companion object {
        const val DEFAULT_LANGUAGE = "zh"
        const val MAX_TEXT_CHARS = 1000
        const val MAX_URI_CHARS = 2048
        const val MAX_LANGUAGE_CHARS = 8
    }
}
