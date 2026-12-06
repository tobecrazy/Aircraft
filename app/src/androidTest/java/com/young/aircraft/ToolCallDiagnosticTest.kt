package com.young.aircraft

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.young.ondeviceai.data.ChatConfig
import com.young.ondeviceai.data.OnDeviceAiModelStore
import com.young.ondeviceai.skill.qrcode.QrCodeSkill
import com.young.ondeviceai.utils.ChatToolset
import com.young.ondeviceai.utils.GemmaOnDeviceReader
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Diagnostic: sends the QR prompt with the tools DECLARED but automatic tool
 * calling OFF, so the engine's redacted trace shows whether the installed model
 * emits any tool calls at all (role/part types/lengths/tool names, never text).
 *
 * Read the result with:
 * `adb logcat -d -s CardScanAi` — look for `chat msg ... toolCalls=` and the
 * `chat OK ... toolCalls=N toolNames=...` summary.
 *
 * Not an assertion about model quality: it passes whatever the model answers.
 */
@RunWith(AndroidJUnit4::class)
class ToolCallDiagnosticTest {

    private val expected = "https://example.com/a?b=1"

    @Test
    fun probeToolCalls() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = OnDeviceAiModelStore(context)
        val model = store.chatModels().firstOrNull()
        assumeTrue("No chat model installed", model != null)
        val skill = QrCodeSkill.fromAsset(context)
        val reader = GemmaOnDeviceReader(context)
        val reply = StringBuilder()
        // Captures what the tool delivered; only lengths and a match flag are printed.
        val qrContent = AtomicReference<String?>(null)
        try {
            reader.chat(
                prompt = "生成二维码 https://example.com/a?b=1",
                image = null,
                config = ChatConfig(temperature = 0.3f, systemPrompt = skill.instruction),
                history = emptyList(),
                resetContext = true,
                tools = ChatToolset(skill.id, skill.buildTools { content ->
                    qrContent.compareAndSet(null, content)
                }),
            ) { chunk -> reply.append(chunk) }
        } finally {
            reader.close()
        }
        println(
            "DIAG model=" + model!!.name +
                " replyChars=" + reply.length +
                " qrChars=" + (qrContent.get()?.length ?: 0) +
                " qrMatched=" + (qrContent.get() == expected)
        )
        assertTrue(true)
    }
}
