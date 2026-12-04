package com.young.ondeviceai.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import com.young.ondeviceai.R
import com.young.ondeviceai.data.ChatConfig
import com.young.ondeviceai.data.ChatMessageRecord
import com.young.ondeviceai.data.ChatSession
import com.young.ondeviceai.data.ChatStore
import com.young.ondeviceai.utils.OnDeviceAiChat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnDeviceAiChatViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val uri: Uri = Uri.parse("content://media/1")
    private val bitmap: Bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    private val store = FakeStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        chat: FakeChat = FakeChat(),
        imageLoader: ChatImageLoader = ChatImageLoader { ChatAttachment(bitmap, "card.png") },
        chatStore: ChatStore = store,
    ) = OnDeviceAiChatViewModel(chat, imageLoader, chatStore, dispatcher)

    @Test
    fun sendingAppendsTheUserTurnAndStreamsTheReplyIntoOneBubble() {
        val chat = FakeChat(chunks = listOf("Hel", "lo"))
        val model = viewModel(chat)

        model.onDraftChange("Hi")
        model.send()

        val state = model.uiState.value
        assertEquals(listOf("Hi"), chat.prompts)
        assertEquals(2, state.turns.size)
        assertTrue(state.turns[0].fromUser)
        assertEquals("Hi", state.turns[0].text)
        assertFalse(state.turns[1].fromUser)
        assertEquals("Hello", state.turns[1].text)
        assertFalse(state.turns[1].isStreaming)
        assertEquals("", state.draft)
        assertFalse(state.isGenerating)
    }

    @Test
    fun theModelConfigAccompaniesEveryRequest() {
        val chat = FakeChat()
        val config = ChatConfig(topK = 12, temperature = 0.3f)
        val model = viewModel(chat, chatStore = FakeStore(config))

        assertEquals(config, model.uiState.value.config)
        model.onDraftChange("Hi")
        model.send()

        assertEquals(config, chat.configs.single())
    }

    @Test
    fun applyingConfigPersistsItForTheNextRequest() {
        val chat = FakeChat()
        val model = viewModel(chat)
        val updated = ChatConfig(maxTokens = 512, topK = 20, systemPrompt = "Be brief.")

        model.applyConfig(updated)
        model.onDraftChange("Hi")
        model.send()

        assertEquals(updated, store.savedConfigs.last())
        assertEquals(updated, model.uiState.value.config)
        assertEquals(updated, chat.configs.single())
    }

    @Test
    fun aFinishedReplyIsSavedToHistory() {
        val chat = FakeChat(chunks = listOf("Hello"))
        val model = viewModel(chat)

        model.onDraftChange("Hi")
        model.send()

        val session = store.savedSessions.single()
        assertEquals("Hi", session.title)
        assertEquals(
            listOf(ChatMessageRecord(true, "Hi"), ChatMessageRecord(false, "Hello")),
            session.messages
        )
        assertEquals(listOf(session), model.uiState.value.sessions)
    }

    @Test
    fun anEmptyDraftIsNotSentAndAReplyInProgressBlocksASecondSend() {
        val gate = CompletableDeferred<Unit>()
        val chat = FakeChat(gate = gate)
        val model = viewModel(chat)

        model.onDraftChange("   ")
        model.send()
        assertEquals(0, chat.prompts.size)

        model.onDraftChange("Hello")
        model.send()
        assertEquals(1, chat.prompts.size)
        assertTrue(model.uiState.value.isGenerating)
        assertFalse(model.uiState.value.canSend)

        model.onDraftChange("Again")
        model.send()
        assertEquals(1, chat.prompts.size)

        gate.complete(Unit)
        assertFalse(model.uiState.value.isGenerating)
    }

    @Test
    fun stopKeepsThePartialReplyAndEndsTheGeneratingState() {
        val afterFirst = CompletableDeferred<Unit>()
        val chat = FakeChat(chunks = listOf("Par", "tial"), pauseAfterChunk = afterFirst)
        val model = viewModel(chat)

        model.onDraftChange("Hi")
        model.send()
        assertEquals("Par", model.uiState.value.turns.last().text)
        assertTrue(model.uiState.value.isGenerating)

        model.stop()

        val state = model.uiState.value
        assertFalse(state.isGenerating)
        assertFalse(state.turns.last().isStreaming)
        assertEquals("Par", state.turns.last().text)
    }

    @Test
    fun newChatClearsTheTurnsAndResetsTheModelContext() {
        val chat = FakeChat()
        val model = viewModel(chat)
        model.onDraftChange("Hi")
        model.send()

        model.newChat()
        assertEquals(emptyList<ChatTurn>(), model.uiState.value.turns)

        model.onDraftChange("Again")
        model.send()
        assertEquals(true, chat.resetContexts.last())
    }

    @Test
    fun openingASessionRestoresItsTurnsAndContinuesIt() {
        val existing = ChatSession(
            id = 42L,
            title = "Old chat",
            messages = listOf(
                ChatMessageRecord(true, "Earlier question"),
                ChatMessageRecord(false, "Earlier answer"),
            ),
            updatedAt = 1L,
        )
        store.savedSessions += existing
        val chat = FakeChat()
        val model = viewModel(chat)

        model.openSession(42L)

        assertEquals(listOf("Earlier question", "Earlier answer"), model.uiState.value.turns.map { it.text })

        model.onDraftChange("Follow up")
        model.send()

        assertEquals(true, chat.resetContexts.last())
        assertEquals(
            listOf(ChatMessageRecord(true, "Earlier question"), ChatMessageRecord(false, "Earlier answer")),
            chat.histories.last()
        )
    }

    @Test
    fun deletingTheOpenSessionClearsTheTranscriptAndTheList() {
        val chat = FakeChat()
        val model = viewModel(chat)
        model.onDraftChange("Hi")
        model.send()
        val id = model.uiState.value.sessions.single().id

        model.deleteSession(id)

        assertEquals(emptyList<ChatTurn>(), model.uiState.value.turns)
        assertEquals(emptyList<ChatSession>(), model.uiState.value.sessions)
    }

    @Test
    fun clearHistoryRemovesEverySavedSession() {
        val chat = FakeChat()
        val model = viewModel(chat)
        model.onDraftChange("Hi")
        model.send()

        model.clearHistory()

        assertEquals(emptyList<ChatSession>(), model.uiState.value.sessions)
        assertEquals(emptyList<ChatSession>(), store.savedSessions)
    }

    @Test
    fun withoutAUsableModelNothingIsSent() {
        val chat = FakeChat(model = null)
        val model = viewModel(chat)

        assertFalse(model.uiState.value.hasModel)
        model.onDraftChange("Hi")
        assertFalse(model.uiState.value.canSend)
        model.send()
        assertEquals(0, chat.prompts.size)
    }

    @Test
    fun aFailedChatShowsTheFailureText() {
        val chat = FakeChat(failure = IllegalStateException("boom"))
        val model = viewModel(chat)

        model.onDraftChange("Hi")
        model.send()

        val turn = model.uiState.value.turns.last()
        assertEquals(R.string.ai_chat_reply_failed, turn.errorRes)
        assertFalse(turn.isStreaming)
    }

    @Test
    fun aPickedImageIsSentWithThePromptAndClearedFromTheComposer() {
        val chat = FakeChat()
        val model = viewModel(chat)

        model.attachImage(uri)
        assertEquals("card.png", model.uiState.value.attachment?.label)
        model.onDraftChange("What is this?")

        model.send()

        assertEquals(bitmap, chat.images.single())
        assertNull(model.uiState.value.attachment)
        assertEquals("card.png", model.uiState.value.turns.first().attachment?.label)
    }

    @Test
    fun anUnreadableImageShowsAMessageAndStaysOutOfTheComposer() {
        val model = viewModel(imageLoader = ChatImageLoader { null })

        model.attachImage(uri)

        assertNull(model.uiState.value.attachment)
        assertEquals(R.string.ai_chat_image_failed, model.uiState.value.message?.res)
    }

    private class FakeStore(var config: ChatConfig = ChatConfig()) : ChatStore {
        val savedConfigs = mutableListOf<ChatConfig>()
        val savedSessions = mutableListOf<ChatSession>()

        override fun config(): ChatConfig = config

        override fun saveConfig(config: ChatConfig) {
            this.config = config
            savedConfigs += config
        }

        override fun sessions(): List<ChatSession> = savedSessions.sortedByDescending { it.updatedAt }

        override fun saveSession(session: ChatSession) {
            savedSessions.removeAll { it.id == session.id }
            savedSessions += session
        }

        override fun deleteSession(id: Long) {
            savedSessions.removeAll { it.id == id }
        }

        override fun clearSessions() {
            savedSessions.clear()
        }
    }

    private class FakeChat(
        override val isSupported: Boolean = true,
        private val model: String? = "gemma-4-E2B-it.litertlm",
        private val chunks: List<String> = listOf("Hi"),
        private val failure: Exception? = null,
        private val gate: CompletableDeferred<Unit>? = null,
        private val pauseAfterChunk: CompletableDeferred<Unit>? = null,
    ) : OnDeviceAiChat {
        val prompts = mutableListOf<String>()
        val images = mutableListOf<Bitmap?>()
        val configs = mutableListOf<ChatConfig>()
        val histories = mutableListOf<List<ChatMessageRecord>>()
        val resetContexts = mutableListOf<Boolean>()

        override fun installedModelName(): String? = model

        override suspend fun chat(
            prompt: String,
            image: Bitmap?,
            config: ChatConfig,
            history: List<ChatMessageRecord>,
            resetContext: Boolean,
            onDelta: (String) -> Unit,
        ): String? {
            prompts += prompt
            images += image
            configs += config
            histories += history
            resetContexts += resetContext
            failure?.let { throw it }
            gate?.await()
            val reply = StringBuilder()
            chunks.forEachIndexed { index, chunk ->
                onDelta(chunk)
                reply.append(chunk)
                if (index == 0) pauseAfterChunk?.await()
            }
            return reply.toString().ifEmpty { null }
        }

        override fun close() = Unit
    }
}
