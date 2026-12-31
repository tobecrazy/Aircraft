package com.young.ondeviceai.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.young.ondeviceai.utils.AiPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store = PrefsChatStore(context)
    private val prefs = AiPrefs(context)

    @Before
    fun setUp() {
        store.clearSessions()
        prefs.setChatConfig(null)
    }

    @Test
    fun configDefaultsToTheEngineSettings() {
        assertEquals(ChatConfig(), store.config())
    }

    @Test
    fun configRoundTripsAndClampsOutOfRangeValues() {
        val saved = ChatConfig(
            maxTokens = 512,
            topK = 20,
            topP = 0.5f,
            temperature = 1.5f,
            accelerator = ChatAccelerator.GPU,
            systemPrompt = "Answer briefly.",
        )
        store.saveConfig(saved)
        assertEquals(saved, store.config())

        store.saveConfig(ChatConfig(maxTokens = 1, topK = 500, topP = 9f, temperature = -1f))
        val clamped = store.config()
        assertEquals(ChatConfig.MIN_TOKENS, clamped.maxTokens)
        assertEquals(ChatConfig.MAX_TOP_K, clamped.topK)
        assertEquals(ChatConfig.MAX_TOP_P, clamped.topP)
        assertEquals(ChatConfig.MIN_TEMPERATURE, clamped.temperature)
    }

    @Test
    fun sessionsAreListedNewestFirstAndCanBeDeleted() {
        store.saveSession(session(id = 1L, updatedAt = 10L))
        store.saveSession(session(id = 2L, updatedAt = 20L))

        assertEquals(listOf(2L, 1L), store.sessions().map { it.id })

        store.saveSession(session(id = 1L, updatedAt = 30L))
        assertEquals(listOf(1L, 2L), store.sessions().map { it.id })

        store.deleteSession(1L)
        assertEquals(listOf(2L), store.sessions().map { it.id })

        store.clearSessions()
        assertTrue(store.sessions().isEmpty())
    }

    @Test
    fun historyKeepsOnlyTheNewestSessions() {
        repeat(PrefsChatStore.MAX_SESSIONS + 5) { index ->
            store.saveSession(session(id = index.toLong(), updatedAt = index.toLong()))
        }

        val sessions = store.sessions()
        assertEquals(PrefsChatStore.MAX_SESSIONS, sessions.size)
        assertEquals((PrefsChatStore.MAX_SESSIONS + 4).toLong(), sessions.first().id)
    }

    @Test
    fun aQrPayloadRoundTripsAndOlderHistoryStaysReadable() {
        store.saveSession(
            ChatSession(
                id = 3L,
                title = "QR",
                updatedAt = 3L,
                messages = listOf(
                    ChatMessageRecord(true, "生成二维码 https://example.com"),
                    ChatMessageRecord(false, "Done.", qrContent = "https://example.com"),
                ),
            )
        )

        val restored = store.sessions().single()
        assertEquals("https://example.com", restored.messages.last().qrContent)
        assertNull(restored.messages.first().qrContent)
        assertNull(restored.messages.first().decodedQr)

        store.saveSession(
            ChatSession(
                id = 4L,
                title = "Decoded",
                updatedAt = 4L,
                messages = listOf(
                    ChatMessageRecord(true, "", decodedQr = "https://example.com/scan"),
                    ChatMessageRecord(false, "It is a link."),
                ),
            )
        )
        assertEquals("https://example.com/scan", store.sessions().first().messages.first().decodedQr)

        // A session written before the field existed has no "qr" key at all.
        prefs.setChatHistory(
            """[{"id":9,"title":"old","updatedAt":1,"messages":[""" +
                """{"fromUser":true,"text":"hi"},{"fromUser":false,"text":"hello"}]}]"""
        )
        val legacy = store.sessions().single()
        assertEquals("hello", legacy.messages.last().text)
        assertNull(legacy.messages.last().qrContent)
    }

    @Test
    fun aCorruptHistoryReadsAsEmpty() {
        prefs.setChatHistory("not json")
        assertTrue(store.sessions().isEmpty())

        prefs.setChatConfig("{broken")
        assertEquals(ChatConfig(), store.config())
    }

    private fun session(id: Long, updatedAt: Long) = ChatSession(
        id = id,
        title = "Chat " + id,
        messages = listOf(
            ChatMessageRecord(true, "Question"),
            ChatMessageRecord(false, "Answer"),
        ),
        updatedAt = updatedAt,
    )
}
