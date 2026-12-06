package com.young.ondeviceai.skill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillMarkdownTest {

    @Test
    fun `frontmatter name description and body are split`() {
        val raw = """
            ---
            name: QR Code Generator
            description: Generate a QR code from text or a link
            tools: qrcode
            ---
            You have the "QR Code Generator" skill.
            1. Ask for the content first.
        """.trimIndent()

        val doc = SkillMarkdown.parse(raw)

        assertEquals("QR Code Generator", doc.name)
        assertEquals("Generate a QR code from text or a link", doc.description)
        assertTrue(doc.instruction.startsWith("You have the"))
        assertTrue(doc.instruction.endsWith("Ask for the content first."))
        assertTrue(!doc.instruction.contains("tools:"))
    }

    @Test
    fun `a file without frontmatter is all instruction`() {
        val doc = SkillMarkdown.parse("Just do the thing.")

        assertEquals("", doc.name)
        assertEquals("", doc.description)
        assertEquals("Just do the thing.", doc.instruction)
    }

    @Test
    fun `an unterminated header does not swallow the text`() {
        val raw = "---\nname: Broken\nbody line"

        val doc = SkillMarkdown.parse(raw)

        assertEquals("", doc.name)
        assertTrue(doc.instruction.contains("body line"))
    }

    @Test
    fun `carriage returns and unknown keys are tolerated`() {
        val raw = "---\r\nname: X\r\nunknown: y\r\n---\r\nBody"

        val doc = SkillMarkdown.parse(raw)

        assertEquals("X", doc.name)
        assertEquals("Body", doc.instruction)
    }
}
