package com.young.gomoku.ai

import android.graphics.Bitmap
import com.young.gomoku.engine.Board
import com.young.gomoku.engine.Point
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Stone
import com.young.ondeviceai.data.ChatConfig
import com.young.ondeviceai.data.ChatMessageRecord
import com.young.ondeviceai.utils.ChatToolset
import com.young.ondeviceai.utils.OnDeviceAiChat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnDeviceGomokuAdvisorTest {

    @Test
    fun supportedFlagAndModelNameDelegateToChat() {
        val chat = FakeChat(supported = true, modelName = "gemma.litertlm")
        val advisor = OnDeviceGomokuAdvisor(chat)
        assertTrue(advisor.isSupported)
        assertEquals("gemma.litertlm", advisor.installedModelName())

        val unsupported = OnDeviceGomokuAdvisor(FakeChat(supported = false, modelName = "gemma.litertlm"))
        assertFalse(unsupported.isSupported)
        assertNull(unsupported.installedModelName())
    }

    @Test
    fun suggestMoveSendsPromptWithCandidatesAndParsesReply() = runBlocking {
        val chat = FakeChat(reply = "G7 looks risky.\nH8")
        val advisor = OnDeviceGomokuAdvisor(chat)
        val board = Board(RuleProfile.FREESTYLE)
        board.place(0, 0, Stone.WHITE)
        val candidates = listOf(Point(7, 7), Point(6, 6))

        val move = advisor.suggestMove(board, Stone.BLACK, RuleProfile.FREESTYLE, "gemma.litertlm", candidates)

        assertEquals(Point(7, 7), move)
        val call = chat.calls.single()
        assertTrue(call.prompt.contains("Consider only these candidate points: H8, G7"))
        assertTrue(call.prompt.contains("Black (X)"))
        assertEquals(0f, call.config.temperature)
        assertEquals(1, call.config.topK)
        assertEquals(256, call.config.maxTokens)
        assertTrue(call.resetContext)
        assertTrue(call.history.isEmpty())
        assertNull(call.image)
    }

    @Test
    fun suggestMoveReturnsNullWhenModelHasNoAnswer() = runBlocking {
        val advisor = OnDeviceGomokuAdvisor(FakeChat(reply = null))
        val move = advisor.suggestMove(
            Board(RuleProfile.FREESTYLE),
            Stone.BLACK,
            RuleProfile.FREESTYLE,
            "gemma.litertlm",
            listOf(Point(7, 7)),
        )
        assertNull(move)
    }

    @Test
    fun suggestMoveRejectsCoordinateOutsideCandidates() = runBlocking {
        val advisor = OnDeviceGomokuAdvisor(FakeChat(reply = "I9"))
        val move = advisor.suggestMove(
            Board(RuleProfile.FREESTYLE),
            Stone.BLACK,
            RuleProfile.FREESTYLE,
            "gemma.litertlm",
            listOf(Point(7, 7), Point(6, 6)),
        )
        assertNull(move)
    }

    @Test
    fun closeDelegatesToChat() {
        val chat = FakeChat()
        OnDeviceGomokuAdvisor(chat).close()
        assertTrue(chat.closed)
    }

    private data class ChatCall(
        val prompt: String,
        val image: Bitmap?,
        val config: ChatConfig,
        val history: List<ChatMessageRecord>,
        val resetContext: Boolean,
    )

    private class FakeChat(
        private val supported: Boolean = true,
        private val modelName: String? = "gemma.litertlm",
        private val reply: String? = "H8",
    ) : OnDeviceAiChat {
        val calls = mutableListOf<ChatCall>()
        var closed = false
            private set

        override val isSupported: Boolean = supported

        override fun installedModelName(): String? = modelName

        override suspend fun chat(
            prompt: String,
            image: Bitmap?,
            config: ChatConfig,
            history: List<ChatMessageRecord>,
            resetContext: Boolean,
            tools: ChatToolset,
            onDelta: (String) -> Unit,
        ): String? {
            calls.add(ChatCall(prompt, image, config, history, resetContext))
            return reply
        }

        override fun close() {
            closed = true
        }
    }
}
