package com.young.nfctools.tag

import android.app.Application
import android.content.Context
import android.nfc.Tag
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.young.nfctools.nfc.NfcAvailability
import com.young.nfctools.nfc.NfcAvailabilityChecker
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * What the tag screen shows. A write never starts on its own: [Armed] is only reachable after
 * the user presses "start writing", so resting a tag on the phone cannot overwrite it.
 */
sealed interface TagScreenState {
    data object Unsupported : TagScreenState
    data object Disabled : TagScreenState

    /** Read mode: waiting for a tag. Write mode: editing the draft. */
    data object Waiting : TagScreenState

    /** Write mode: the draft is ready and the next tag is overwritten once confirmed. */
    data object Armed : TagScreenState

    data object Reading : TagScreenState
    data object Writing : TagScreenState
    data class ReadDone(val result: TagReadResult) : TagScreenState
    data class WriteDone(val result: WriteResult) : TagScreenState
    data class OverwriteRequired(val recordCount: Int, val usedSize: Int) : TagScreenState
}

/**
 * Holds the reader/writer state for the tag screen. Tags arriving while a job runs are
 * ignored, and the same tag is not handled twice within a short window because reader mode
 * keeps notifying while the tag rests on the phone.
 */
class TagViewModel(
    application: Application,
    private val checkAvailability: (Context) -> NfcAvailability
) : AndroidViewModel(application) {

    /** Used by ViewModelProvider; the checker is injectable for tests. */
    constructor(application: Application) : this(application, NfcAvailabilityChecker::check)

    private val reader = TagReader()
    private val writer = TagWriter()

    private val _state = MutableStateFlow<TagScreenState>(TagScreenState.Waiting)
    val state: StateFlow<TagScreenState> = _state.asStateFlow()

    private val _mode = MutableStateFlow(TagMode.READ)
    val mode: StateFlow<TagMode> = _mode.asStateFlow()

    private val _draft = MutableStateFlow(TagDraft(language = currentTagLanguage()))
    val draft: StateFlow<TagDraft> = _draft.asStateFlow()

    private var job: Job? = null
    private var pendingTag: Tag? = null
    private var lastTagKey: String? = null
    private var lastTagAt = 0L

    /** Re-checks hardware and adapter state; called whenever the screen resumes. */
    fun refreshAvailability() {
        if (job?.isActive == true) return
        if (_state.value.isOutcome()) return
        _state.value = when (checkAvailability(getApplication())) {
            NfcAvailability.UNSUPPORTED -> TagScreenState.Unsupported
            NfcAvailability.DISABLED -> TagScreenState.Disabled
            NfcAvailability.ENABLED -> if (_state.value == TagScreenState.Armed) {
                TagScreenState.Armed
            } else {
                TagScreenState.Waiting
            }
        }
    }

    /** Switching modes drops any displayed result; never interrupts a running read or write. */
    fun setMode(mode: TagMode) {
        if (_mode.value == mode) return
        if (job?.isActive == true) return
        cancelWork()
        _mode.value = mode
        _state.value = TagScreenState.Waiting
        refreshAvailability()
    }

    fun updateDraft(draft: TagDraft) {
        _draft.value = draft
    }

    /** Arms the writer; the actual write happens when a tag arrives. */
    fun startWrite() {
        if (_mode.value != TagMode.WRITE) return
        if (_state.value == TagScreenState.Disabled || _state.value == TagScreenState.Unsupported) return
        if (!_draft.value.canWrite) return
        cancelWork()
        _state.value = TagScreenState.Armed
    }

    fun onTag(tag: Tag) {
        if (job?.isActive == true) return

        val key = tag.id.joinToString(separator = "") { "%02X".format(it) }
        val now = SystemClock.elapsedRealtime()
        // A tag resting on the phone keeps firing; never re-read or re-write it while its
        // result is on screen.
        if (key == lastTagKey && (now - lastTagAt < RETRY_DEBOUNCE_MS || _state.value.isOutcome())) return
        lastTagKey = key
        lastTagAt = now

        when (_mode.value) {
            TagMode.READ -> startRead(tag)
            TagMode.WRITE -> if (_state.value == TagScreenState.Armed) {
                launchWrite(tag, overwrite = false)
            }
        }
    }

    /** The user accepted replacing the tag's current records. */
    fun confirmOverwrite() {
        val tag = pendingTag ?: return
        pendingTag = null
        launchWrite(tag, overwrite = true)
    }

    fun cancelOverwrite() {
        pendingTag = null
        _state.value = TagScreenState.Waiting
    }

    /** Read mode: back to waiting for a tag. */
    fun retry() {
        cancelWork()
        _state.value = TagScreenState.Waiting
        refreshAvailability()
    }

    /**
     * The screen lost the foreground: disarm, but let a running IO finish and keep a shown
     * result, so a rotation does not throw away what was just read or written.
     */
    fun onPause() {
        if (job?.isActive == true) return
        pendingTag = null
        lastTagKey = null
        when (_state.value) {
            TagScreenState.Armed, is TagScreenState.OverwriteRequired ->
                _state.value = TagScreenState.Waiting
            else -> Unit
        }
    }

    private fun startRead(tag: Tag) {
        job = viewModelScope.launch {
            _state.value = TagScreenState.Reading
            _state.value = TagScreenState.ReadDone(reader.read(tag))
        }
    }

    private fun launchWrite(tag: Tag, overwrite: Boolean) {
        val message = runCatching { TagMessage.build(_draft.value) }.getOrNull() ?: return
        job = viewModelScope.launch {
            _state.value = TagScreenState.Writing
            when (val result = writer.write(tag, message, overwrite)) {
                is WriteResult.OverwriteRequired -> {
                    pendingTag = tag
                    _state.value = TagScreenState.OverwriteRequired(
                        recordCount = result.recordCount,
                        usedSize = result.usedSize
                    )
                }
                else -> {
                    pendingTag = null
                    _state.value = TagScreenState.WriteDone(result)
                }
            }
        }
    }

    /** Any explicit user action means the next tag event is handled at once. */
    private fun cancelWork() {
        job?.cancel()
        job = null
        pendingTag = null
        lastTagKey = null
        lastTagAt = 0L
    }

    private fun TagScreenState.isOutcome(): Boolean =
        this is TagScreenState.ReadDone ||
            this is TagScreenState.WriteDone ||
            this is TagScreenState.OverwriteRequired

    private companion object {
        const val RETRY_DEBOUNCE_MS = 3_000L
    }
}
