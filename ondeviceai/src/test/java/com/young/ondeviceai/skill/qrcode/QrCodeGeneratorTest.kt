package com.young.ondeviceai.skill.qrcode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The encoder only. The tool set itself implements LiteRT-LM's `ToolSet`, whose
 * artifact is Java 25 bytecode that a JVM test JVM cannot load; its tests live in
 * `androidTest`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QrCodeGeneratorTest {

    @Test
    fun `renders a square bitmap for short text`() {
        val bitmap = ZxingQrCodeGenerator().encode("hello")

        assertNotNull(bitmap)
        assertEquals(512, bitmap!!.width)
        assertEquals(512, bitmap.height)
    }

    @Test
    fun `refuses empty and oversize payloads`() {
        val generator = ZxingQrCodeGenerator()

        assertNull(generator.encode(""))
        assertNull(generator.encode("a".repeat(ZxingQrCodeGenerator.MAX_BYTES + 1)))
    }

    @Test
    fun `accepts multibyte content at the byte limit`() {
        val generator = ZxingQrCodeGenerator()
        // 300 Chinese characters are ~900 UTF-8 bytes: the limit is bytes, not chars.
        val content = "二".repeat(299)

        assertNotNull(generator.encode(content))
    }
}
