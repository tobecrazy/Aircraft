package com.young.aircraft

import com.young.foundation.AppLog

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.young.ondeviceai.data.ChatConfig
import com.young.ondeviceai.data.OnDeviceAiModelStore
import com.young.ondeviceai.skill.SkillEventSink
import com.young.ondeviceai.skill.qrcode.QrCodeSkill
import com.young.ondeviceai.utils.ChatToolset
import com.young.ondeviceai.utils.GemmaOnDeviceReader
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real-device acceptance for skill tool calling.
 *
 * It drives the same engine the chat screen uses, with the same prompt and tool
 * the QR skill builds, and asserts the model called the tool with the content
 * the user wrote. Runs only when a model whose metadata reports function calling
 * is installed — with a chat-only model the chip is disabled by design, so
 * skipping is the correct outcome, not a failure.
 *
 * Prepare the device by installing a tool-calling `.litertlm` (FunctionGemma-270m
 * or another model with `supportsFunctionCalling()`), then:
 *
 * ```
 * ./gradlew :app:connectedDebugAndroidTest \
 *   -Pandroid.testInstrumentationRunnerArguments.class=com.young.aircraft.QrToolCallAcceptanceTest
 * ```
 */
@RunWith(AndroidJUnit4::class)
class QrToolCallAcceptanceTest {

    private val prompt = "生成二维码 https://example.com/a?b=1"
    private val expected = "https://example.com/a?b=1"

    @Test
    fun theModelCallsTheQrToolWithTheExactContent() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = OnDeviceAiModelStore(context)
        // Metadata is not used as a gate: a model reporting no function calling can
        // still call the tool, so any installed chat model is a valid subject.
        val capable = store.chatModels().firstOrNull()
        assumeTrue("No chat model installed", capable != null)

        val reader = GemmaOnDeviceReader(context)
        val skill = QrCodeSkill.fromAsset(context)
        val generated = AtomicReference<String?>(null)
        val replyLength = AtomicInteger(0)
        val sink = SkillEventSink { content -> generated.compareAndSet(null, content) }
        try {
            reader.chat(
                prompt = prompt,
                image = null,
                // Same instruction and sampling the chat screen applies when a skill is on.
                config = ChatConfig(temperature = 0.3f, systemPrompt = skill.instruction),
                history = emptyList(),
                resetContext = true,
                tools = ChatToolset(skill.id, skill.buildTools(sink)),
            ) { chunk -> replyLength.addAndGet(chunk.length) }
            withTimeout(TOOL_WAIT_MS) {
                while (generated.get() == null) delay(POLL_MS)
            }
            // Release builds run with AppLog disabled, so the outcome is printed:
            // lengths and a match flag only, never the content.
            println(
                "ACCEPT tool-chars=" + (generated.get()?.length ?: 0) +
                    " matched=" + (generated.get() == expected) +
                    " reply-chars=" + replyLength.get()
            )
            assertEquals("The tool must receive the content verbatim", expected, generated.get())
        } finally {
            reader.close()
        }
    }

    private companion object {
        // A 2–4 B model on a phone can spend tens of seconds on prefill.
        const val TOOL_WAIT_MS = 120_000L
        const val POLL_MS = 250L
    }
}
