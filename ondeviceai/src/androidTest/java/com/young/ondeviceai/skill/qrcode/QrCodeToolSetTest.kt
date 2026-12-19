package com.young.ondeviceai.skill.qrcode

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.young.ondeviceai.skill.SkillEventSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device only: LiteRT-LM ships Java 25 bytecode, so a JVM test JVM cannot
 * even load `ToolSet`. These run the tool the way the engine calls it — the
 * public method, a real ZXing encode, and the sink.
 */
@RunWith(AndroidJUnit4::class)
class QrCodeToolSetTest {

    private val generated = mutableListOf<String>()
    private val sink = SkillEventSink { generated += it }

    @Test
    fun payloadIsPassedThroughUnchanged() {
        val tool = QrCodeToolSet(ZxingQrCodeGenerator(), sink)
        val content = "  https://example.com/a?b=1 \n"

        assertEquals("success", tool.generateQrCode(content))
        assertEquals(listOf(content), generated)
    }

    @Test
    fun oversizeContentIsAnErrorAndNeverReachesTheUi() {
        val tool = QrCodeToolSet(ZxingQrCodeGenerator(), sink)

        val result = tool.generateQrCode("a".repeat(ZxingQrCodeGenerator.MAX_BYTES + 1))

        assertTrue(result.startsWith("error"))
        assertTrue(generated.isEmpty())
    }

    @Test
    fun blankContentIsRejected() {
        val tool = QrCodeToolSet(ZxingQrCodeGenerator(), sink)

        assertTrue(tool.generateQrCode("   ").startsWith("error"))
        assertTrue(generated.isEmpty())
    }
}
