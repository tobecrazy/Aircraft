package com.young.ondeviceai.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.young.ondeviceai.R
import com.young.ondeviceai.data.ChatConfig
import com.young.ondeviceai.data.ChatMessageRecord
import com.young.ondeviceai.data.ChatSession
import com.young.ondeviceai.data.ChatStore
import com.young.ondeviceai.data.PrefsChatStore
import com.young.ondeviceai.utils.GemmaOnDeviceReader
import com.young.ondeviceai.utils.OnDeviceAiChat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max

/** One image the user picked to send with a prompt, plus the name to show. */
data class ChatAttachment(val bitmap: Bitmap, val label: String)

/** One message bubble; [isStreaming] marks the reply still being generated. */
data class ChatTurn(
    val id: Long,
    val fromUser: Boolean,
    val text: String = "",
    val attachment: ChatAttachment? = null,
    val isStreaming: Boolean = false,
    /** Shown instead of [text] when the reply failed or came back empty. */
    val errorRes: Int? = null,
)

data class OnDeviceAiChatUiState(
    val isSupported: Boolean = true,
    val hasModel: Boolean = false,
    /** False until the model folder has been read once, so no warning flashes. */
    val modelChecked: Boolean = false,
    val turns: List<ChatTurn> = emptyList(),
    val draft: String = "",
    val attachment: ChatAttachment? = null,
    val isGenerating: Boolean = false,
    /** True while a picked image is being decoded. */
    val isLoadingImage: Boolean = false,
    val config: ChatConfig = ChatConfig(),
    /** Saved conversations for the history panel, newest first. */
    val sessions: List<ChatSession> = emptyList(),
    val message: AiSettingsMessage? = null,
) {
    val canSend: Boolean
        get() = hasModel && !isGenerating && !isLoadingImage && (draft.isNotBlank() || attachment != null)
}

/** Decodes a picked image for the chat composer, scaled to what the model reads. */
fun interface ChatImageLoader {
    /** Null when the picked file cannot be decoded. */
    fun load(uri: Uri): ChatAttachment?
}

/** [ChatImageLoader] over the platform picker result. */
class AndroidChatImageLoader(context: Context) : ChatImageLoader {

    private val resolver = context.applicationContext.contentResolver

    override fun load(uri: Uri): ChatAttachment? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_ATTACHMENT_SIDE) sample *= 2
        val bitmap = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }.getOrNull() ?: return null
        return ChatAttachment(bitmap, displayName(uri))
    }

    private fun displayName(uri: Uri): String {
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return name?.takeIf { it.isNotBlank() } ?: DEFAULT_IMAGE_LABEL
    }

    private companion object {
        // The engine resizes to ~1008 px anyway; decoding larger only costs memory.
        const val MAX_ATTACHMENT_SIDE = 1024
        const val DEFAULT_IMAGE_LABEL = "image"
    }
}

/**
 * Drives the local AI chat page: keeps the visible turns, streams the model's
 * reply into the last bubble, stops a running decode, keeps the sampling
 * settings, and stores finished conversations (text only) in [store] for the
 * history panel. Nothing leaves the device.
 */
class OnDeviceAiChatViewModel(
    private val chat: OnDeviceAiChat,
    private val imageLoader: ChatImageLoader,
    private val store: ChatStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        OnDeviceAiChatUiState(
            isSupported = chat.isSupported,
            config = store.config(),
            sessions = store.sessions(),
        )
    )
    val uiState: StateFlow<OnDeviceAiChatUiState> = _uiState.asStateFlow()

    private var replyJob: Job? = null
    private var nextTurnId = 0L
    private var sessionId: Long? = null
    // The engine must drop its native conversation before the next message.
    private var pendingContextReset = true

    init {
        refreshModel()
    }

    /** Re-reads the model folder; a model may have been imported while away. */
    fun refreshModel() {
        // Inspecting model metadata touches the disk, so keep it off the main thread.
        viewModelScope.launch(ioDispatcher) {
            val name = chat.installedModelName()
            _uiState.update { it.copy(hasModel = name != null, modelChecked = true) }
        }
    }

    fun onDraftChange(text: String) {
        _uiState.update { it.copy(draft = text.take(MAX_PROMPT_CHARS)) }
    }

    fun attachImage(uri: Uri) {
        if (_uiState.value.isGenerating || _uiState.value.isLoadingImage) return
        _uiState.update { it.copy(isLoadingImage = true) }
        viewModelScope.launch(ioDispatcher) {
            val attachment = imageLoader.load(uri)
            _uiState.update {
                it.copy(
                    isLoadingImage = false,
                    attachment = attachment ?: it.attachment,
                    message = if (attachment == null) AiSettingsMessage(R.string.ai_chat_image_failed) else it.message,
                )
            }
        }
    }

    fun removeAttachment() {
        _uiState.update { it.copy(attachment = null) }
    }

    fun send() {
        val state = _uiState.value
        if (!state.canSend) return
        val prompt = state.draft.trim()
        val attachment = state.attachment
        // Everything on screen before this message becomes context for a
        // conversation that has to be rebuilt (history opened, settings changed).
        val history = state.turns
            .filter { it.text.isNotBlank() }
            .map { ChatMessageRecord(it.fromUser, it.text) }
        val resetContext = pendingContextReset
        pendingContextReset = false
        val userTurn = ChatTurn(id = nextTurnId++, fromUser = true, text = prompt, attachment = attachment)
        val replyTurnId = nextTurnId++
        _uiState.update {
            it.copy(
                turns = it.turns + userTurn + ChatTurn(id = replyTurnId, fromUser = false, isStreaming = true),
                draft = "",
                attachment = null,
                isGenerating = true,
            )
        }
        replyJob = viewModelScope.launch(ioDispatcher) {
            var errorRes: Int? = null
            try {
                val reply = chat.chat(prompt, attachment?.bitmap, state.config, history, resetContext) { delta ->
                    appendDelta(replyTurnId, delta)
                }
                if (reply.isNullOrBlank() && turnText(replyTurnId).isBlank()) {
                    errorRes = R.string.ai_chat_no_reply
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                errorRes = if (turnText(replyTurnId).isBlank()) R.string.ai_chat_reply_failed else null
            } finally {
                // Keeps a stopped reply's partial text; only marks it finished.
                _uiState.update { current ->
                    current.copy(
                        isGenerating = false,
                        turns = current.turns.map {
                            if (it.id == replyTurnId) it.copy(isStreaming = false, errorRes = errorRes) else it
                        },
                    )
                }
                persistSession()
            }
        }
    }

    /** Stops the running decode; the partial reply stays on screen. */
    fun stop() {
        replyJob?.cancel()
    }

    /** Starts an empty conversation; the visible turns are already in history. */
    fun newChat() {
        replyJob?.cancel()
        replyJob = null
        pendingContextReset = true
        sessionId = null
        _uiState.update { it.copy(turns = emptyList(), draft = "", attachment = null, isGenerating = false) }
    }

    /** Applies the dialog's settings; the next message rebuilds the conversation with them. */
    fun applyConfig(config: ChatConfig) {
        val sanitized = config.sanitized()
        store.saveConfig(sanitized)
        _uiState.update { it.copy(config = sanitized) }
    }

    /** Loads a saved conversation into the transcript; the next send continues it. */
    fun openSession(id: Long) {
        val session = _uiState.value.sessions.firstOrNull { it.id == id } ?: return
        replyJob?.cancel()
        replyJob = null
        pendingContextReset = true
        sessionId = id
        _uiState.update {
            it.copy(
                turns = session.messages
                    .filter { message -> message.text.isNotBlank() }
                    .map { message -> ChatTurn(id = nextTurnId++, fromUser = message.fromUser, text = message.text) },
                draft = "",
                attachment = null,
                isGenerating = false,
            )
        }
    }

    fun deleteSession(id: Long) {
        store.deleteSession(id)
        if (id == sessionId) {
            replyJob?.cancel()
            replyJob = null
            // The open conversation was just deleted: start over so it is not
            // saved straight back on the next reply.
            sessionId = null
            pendingContextReset = true
            _uiState.update { it.copy(turns = emptyList(), draft = "", attachment = null, isGenerating = false) }
        }
        _uiState.update { it.copy(sessions = store.sessions()) }
    }

    fun clearHistory() {
        store.clearSessions()
        sessionId = null
        _uiState.update { it.copy(sessions = emptyList()) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun persistSession() {
        val turns = _uiState.value.turns
            .filter { it.text.isNotBlank() }
            .map { ChatMessageRecord(it.fromUser, it.text) }
        if (turns.none { it.fromUser }) return
        val id = sessionId ?: System.currentTimeMillis()
        sessionId = id
        val title = _uiState.value.turns.firstOrNull { it.fromUser }?.text.orEmpty().trim().take(TITLE_CHARS)
        store.saveSession(ChatSession(id = id, title = title, messages = turns, updatedAt = System.currentTimeMillis()))
        _uiState.update { it.copy(sessions = store.sessions()) }
    }

    private fun appendDelta(turnId: Long, delta: String) {
        _uiState.update { state ->
            state.copy(turns = state.turns.map { if (it.id == turnId) it.copy(text = it.text + delta) else it })
        }
    }

    private fun turnText(turnId: Long): String =
        _uiState.value.turns.firstOrNull { it.id == turnId }?.text.orEmpty()

    override fun onCleared() {
        replyJob?.cancel()
        chat.close()
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OnDeviceAiChatViewModel(
                chat = GemmaOnDeviceReader(context.applicationContext),
                imageLoader = AndroidChatImageLoader(context.applicationContext),
                store = PrefsChatStore(context.applicationContext),
            ) as T
        }
    }

    private companion object {
        // Long enough for a real question, short enough to keep the context sane.
        const val MAX_PROMPT_CHARS = 2000
        // History rows show a single line; the full text stays in the transcript.
        const val TITLE_CHARS = 60
    }
}
