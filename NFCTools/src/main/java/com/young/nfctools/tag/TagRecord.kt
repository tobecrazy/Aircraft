package com.young.nfctools.tag

/** NDEF type name format values the reader distinguishes. */
object TagTnf {
    const val EMPTY: Short = 0
    const val WELL_KNOWN: Short = 1
    const val MIME_MEDIA: Short = 2
    const val EXTERNAL_TYPE: Short = 4
}

/**
 * One parsed NDEF record. Only link and text payloads are interpreted; anything else keeps
 * just its type and size so the screen can describe it without guessing.
 */
sealed interface TagRecord {
    data class Uri(val uri: String) : TagRecord

    data class Text(val language: String, val text: String) : TagRecord

    /**
     * A record this version does not interpret (MIME, external, unknown, empty or malformed).
     * [typeName] is the ASCII type field when the record carries one.
     */
    data class Other(
        val tnf: Short,
        val typeName: String?,
        val payloadSize: Int
    ) : TagRecord
}

/** Longest text kept from a single record; a malicious tag must not be able to blow up memory. */
internal const val MAX_RECORD_TEXT_CHARS = 2048

/** Longest type name kept for an uninterpreted record. */
internal const val MAX_TYPE_NAME_CHARS = 64

/**
 * Turns untrusted record content into one line of printable text: control characters become
 * spaces and anything past [maxChars] is dropped with an ellipsis.
 */
internal fun String.asDisplayText(maxChars: Int): String {
    val cleaned = buildString {
        for (char in this@asDisplayText) {
            append(if (char < ' ' && char != '\n' || char == '\u007F') ' ' else char)
        }
    }.trim()
    if (cleaned.length <= maxChars) return cleaned
    // Never cut a surrogate pair in half, or the ellipsis would follow a broken glyph.
    val cut = if (cleaned[maxChars - 1].isHighSurrogate()) maxChars - 1 else maxChars
    return cleaned.take(cut).trimEnd() + "\u2026"
}
