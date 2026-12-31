package com.young.ondeviceai.data

import android.content.Context
import com.young.ondeviceai.utils.AiPrefs
import org.json.JSONArray
import org.json.JSONObject

/** Which LiteRT-LM backends the chat prefers; GPU still falls back to CPU on failure. */
enum class ChatAccelerator { CPU, GPU }

/**
 * Sampling and prompting settings for the local chat page. Values are stored in
 * AiPrefs and applied when the model conversation is (re)created, so changing
 * them never alters an in-flight reply.
 */
data class ChatConfig(
    val maxTokens: Int = DEFAULT_MAX_TOKENS,
    val topK: Int = DEFAULT_TOP_K,
    val topP: Float = DEFAULT_TOP_P,
    val temperature: Float = DEFAULT_TEMPERATURE,
    val accelerator: ChatAccelerator = ChatAccelerator.CPU,
    val systemPrompt: String = "",
) {
    fun sanitized(): ChatConfig = copy(
        maxTokens = maxTokens.coerceIn(MIN_TOKENS, MAX_TOKENS),
        topK = topK.coerceIn(MIN_TOP_K, MAX_TOP_K),
        topP = topP.coerceIn(MIN_TOP_P, MAX_TOP_P),
        temperature = temperature.coerceIn(MIN_TEMPERATURE, MAX_TEMPERATURE),
        systemPrompt = systemPrompt.take(MAX_SYSTEM_PROMPT_CHARS),
    )

    /** Identity of the settings that need a fresh native conversation. */
    fun conversationKey(): String =
        "$maxTokens|$topK|$topP|$temperature|" + accelerator.name + "|" + systemPrompt.hashCode()

    fun toJson(): JSONObject = JSONObject().apply {
        put("maxTokens", maxTokens)
        put("topK", topK)
        put("topP", topP.toDouble())
        put("temperature", temperature.toDouble())
        put("accelerator", accelerator.name)
        put("systemPrompt", systemPrompt)
    }

    companion object {
        const val MIN_TOKENS = 64
        const val MAX_TOKENS = 4096
        const val DEFAULT_MAX_TOKENS = 1024
        const val MIN_TOP_K = 1
        const val MAX_TOP_K = 100
        const val DEFAULT_TOP_K = 64
        const val MIN_TOP_P = 0f
        const val MAX_TOP_P = 1f
        const val DEFAULT_TOP_P = 0.95f
        const val MIN_TEMPERATURE = 0f
        const val MAX_TEMPERATURE = 2f
        const val DEFAULT_TEMPERATURE = 1f
        const val MAX_SYSTEM_PROMPT_CHARS = 2000

        fun fromJson(json: JSONObject): ChatConfig = ChatConfig(
            maxTokens = json.optInt("maxTokens", DEFAULT_MAX_TOKENS),
            topK = json.optInt("topK", DEFAULT_TOP_K),
            topP = json.optDouble("topP", DEFAULT_TOP_P.toDouble()).toFloat(),
            temperature = json.optDouble("temperature", DEFAULT_TEMPERATURE.toDouble()).toFloat(),
            accelerator = runCatching {
                ChatAccelerator.valueOf(json.optString("accelerator", ChatAccelerator.CPU.name))
            }.getOrDefault(ChatAccelerator.CPU),
            systemPrompt = json.optString("systemPrompt", ""),
        ).sanitized()
    }
}

/**
 * One stored message. Images the user attached are not persisted; a skill's QR
 * code is, as the text it encodes, so the bubble can rebuild the bitmap.
 * [decodedQr] is the text decoded locally from an attached QR image, kept so a
 * reopened conversation still shows it and replays it to the model.
 */
data class ChatMessageRecord(
    val fromUser: Boolean,
    val text: String,
    /** Payload of a QR code a skill tool produced for this turn; null for plain text. */
    val qrContent: String? = null,
    /** Text decoded from a QR image the user attached; untrusted data, never an action. */
    val decodedQr: String? = null,
)

/** A saved conversation as the history panel lists it. */
data class ChatSession(
    val id: Long,
    val title: String,
    val messages: List<ChatMessageRecord>,
    val updatedAt: Long,
)

/** Storage seam for the chat page's settings and history. */
interface ChatStore {
    fun config(): ChatConfig

    fun saveConfig(config: ChatConfig)

    /** Saved conversations, newest first. */
    fun sessions(): List<ChatSession>

    fun saveSession(session: ChatSession)

    fun deleteSession(id: Long)

    fun clearSessions()
}

/**
 * [ChatStore] over the app's existing aircraft_prefs file. History is JSON in
 * private storage, capped to [MAX_SESSIONS] conversations and text only: chat
 * content never leaves the device.
 */
class PrefsChatStore(context: Context) : ChatStore {

    private val prefs = AiPrefs(context.applicationContext)

    override fun config(): ChatConfig {
        val raw = prefs.getChatConfig() ?: return ChatConfig()
        return runCatching { ChatConfig.fromJson(JSONObject(raw)) }.getOrDefault(ChatConfig())
    }

    override fun saveConfig(config: ChatConfig) {
        prefs.setChatConfig(config.sanitized().toJson().toString())
    }

    override fun sessions(): List<ChatSession> {
        val raw = prefs.getChatHistory() ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(item.toSession())
                }
            }.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
    }

    override fun saveSession(session: ChatSession) {
        val kept = (sessions().filterNot { it.id == session.id } + session)
            .sortedByDescending { it.updatedAt }
            .take(MAX_SESSIONS)
        prefs.setChatHistory(JSONArray(kept.map { it.toJson() }).toString())
    }

    override fun deleteSession(id: Long) {
        prefs.setChatHistory(JSONArray(sessions().filterNot { it.id == id }.map { it.toJson() }).toString())
    }

    override fun clearSessions() {
        prefs.setChatHistory(null)
    }

    private fun ChatSession.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("updatedAt", updatedAt)
        put("messages", JSONArray(messages.map { message ->
            JSONObject().apply {
                put("fromUser", message.fromUser)
                put("text", message.text.take(MAX_MESSAGE_CHARS))
                // Absent for older sessions and plain turns, which reads back as null.
                message.qrContent?.takeIf { it.isNotBlank() }
                    ?.let { put("qr", it.take(MAX_QR_CHARS)) }
                message.decodedQr?.takeIf { it.isNotBlank() }
                    ?.let { put("qrDecoded", it.take(MAX_DECODED_QR_CHARS)) }
            }
        }))
    }

    private fun JSONObject.toSession(): ChatSession {
        val array = optJSONArray("messages") ?: JSONArray()
        val messages = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    ChatMessageRecord(
                        fromUser = item.optBoolean("fromUser", false),
                        text = item.optString("text", ""),
                        qrContent = item.optString("qr", "").takeIf { it.isNotEmpty() },
                        decodedQr = item.optString("qrDecoded", "").takeIf { it.isNotEmpty() },
                    )
                )
            }
        }
        return ChatSession(
            id = optLong("id", 0L),
            title = optString("title", ""),
            messages = messages,
            updatedAt = optLong("updatedAt", 0L),
        )
    }

    internal companion object {
        // Enough to keep a useful trail without letting the prefs file grow.
        const val MAX_SESSIONS = 20
        const val MAX_MESSAGE_CHARS = 4000
        /** Matches the generator's byte ceiling; a longer value is a hand-edited file. */
        const val MAX_QR_CHARS = 900
        /** Matches the decoder's character cap for attached QR images. */
        const val MAX_DECODED_QR_CHARS = 1000
    }
}
