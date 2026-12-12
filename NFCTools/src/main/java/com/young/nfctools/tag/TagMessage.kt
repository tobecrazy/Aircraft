package com.young.nfctools.tag

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import java.net.URI

/**
 * Builds the NDEF message for a [TagDraft] and answers the size questions the editor shows.
 * The bytes measured here are the exact bytes the writer sends, because both go through
 * [build].
 */
object TagMessage {

    /**
     * Only http and https links are written: the reader offers an "open link" action, and
     * anything else (javascript:, file:, content:) must never reach a browser.
     */
    fun isValidUri(value: String): Boolean {
        val parsed = runCatching { URI(value.trim()) }.getOrNull() ?: return false
        if (!parsed.isAbsolute) return false
        val scheme = parsed.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return false
        // java.net.URI reports no host for an internationalised domain, so fall back to the
        // authority it does keep.
        return !parsed.host.isNullOrBlank() || !parsed.rawAuthority.isNullOrBlank()
    }

    /** Builds the message; the caller must have checked [TagDraft.canWrite] first. */
    fun build(draft: TagDraft): NdefMessage {
        val records = buildList {
            if (draft.hasUri) add(NdefRecord.createUri(draft.uri.trim()))
            if (draft.hasText) {
                add(NdefRecord.createTextRecord(normalizeLanguage(draft.language), draft.text))
            }
        }
        require(records.isNotEmpty()) { "A tag message needs at least one record" }
        return NdefMessage(records.toTypedArray())
    }

    /** Total message size in bytes, or 0 while the draft is not writable yet. */
    fun sizeOf(draft: TagDraft): Int =
        if (!draft.canWrite) 0 else runCatching { build(draft).toByteArray().size }.getOrDefault(0)

    /** Only the offered codes are written; anything else falls back to the default language. */
    fun normalizeLanguage(value: String): String {
        val code = value.trim()
        return TAG_LANGUAGES.firstOrNull { it.code.equals(code, ignoreCase = true) }?.code
            ?: TagDraft.DEFAULT_LANGUAGE
    }
}
