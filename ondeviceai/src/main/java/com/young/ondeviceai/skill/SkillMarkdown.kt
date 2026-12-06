package com.young.ondeviceai.skill

/** The parts of a SKILL.md the chat screen uses. */
data class SkillDocument(
    val name: String,
    val description: String,
    /** Body after the frontmatter; this is what goes into the system prompt. */
    val instruction: String,
)

/**
 * Parses the `---` frontmatter SKILL.md files start with:
 *
 * ```
 * ---
 * name: QR Code Generator
 * description: Generate a QR code from text or a link
 * tools: qrcode
 * ---
 * You have the "QR Code Generator" skill...
 * ```
 *
 * Tolerant on purpose: a file with no frontmatter, an unterminated header or
 * unknown keys still yields its body as the instruction, so a malformed asset
 * degrades to "a skill with no name" instead of an empty prompt.
 */
object SkillMarkdown {

    fun parse(raw: String): SkillDocument {
        val text = raw.replace("\r\n", "\n").trim()
        if (!text.startsWith(FRONTMATTER)) return SkillDocument("", "", text)
        val closing = text.indexOf("\n" + FRONTMATTER, startIndex = FRONTMATTER.length)
        if (closing < 0) return SkillDocument("", "", text)
        val header = text.substring(FRONTMATTER.length, closing)
        val body = text.substring(closing + FRONTMATTER.length + 1).trim()
        var name = ""
        var description = ""
        for (line in header.lineSequence()) {
            val separator = line.indexOf(':')
            if (separator <= 0) continue
            val key = line.substring(0, separator).trim().lowercase()
            val value = line.substring(separator + 1).trim()
            when (key) {
                "name" -> name = value
                "description" -> description = value
            }
        }
        return SkillDocument(name, description, body)
    }

    private const val FRONTMATTER = "---"
}
