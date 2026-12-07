package com.young.nfctools.ui

import android.app.Application
import android.content.Context
import android.nfc.Tag
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.young.nfctools.emv.CardInfo
import com.young.nfctools.emv.EmvCardReader
import com.young.nfctools.emv.ReadFailure
import com.young.nfctools.emv.ReadResult
import com.young.nfctools.nfc.IsoDepTransceiver
import com.young.nfctools.nfc.NfcAvailability
import com.young.nfctools.nfc.NfcAvailabilityChecker
import com.young.nfctools.nfc.NotIsoDepException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed interface NfcReadState {
    data object Unsupported : NfcReadState
    data object Disabled : NfcReadState
    data object Waiting : NfcReadState
    data object Reading : NfcReadState
    data class Success(val card: CardInfo) : NfcReadState
    data class Failure(val reason: ReadFailure, val failureCount: Int) : NfcReadState
}

/**
 * Holds the NFC read state. A tag arriving while another read is running is
 * ignored, and the same tag is not read twice within a short window because
 * reader mode keeps notifying while the card rests on the phone.
 */
class NfcCardViewModel(
    application: Application,
    private val checkAvailability: (Context) -> NfcAvailability
) : AndroidViewModel(application) {

    /** Used by ViewModelProvider; the checker is injectable for tests. */
    constructor(application: Application) : this(application, NfcAvailabilityChecker::check)

    private val _state = MutableStateFlow<NfcReadState>(NfcReadState.Waiting)
    val state: StateFlow<NfcReadState> = _state.asStateFlow()

    private var readJob: Job? = null
    private var lastTagKey: String? = null
    private var lastTagAt = 0L
    private var failureCount = 0

    /** Re-checks hardware and adapter state; called whenever the screen resumes. */
    fun refreshAvailability() {
        if (readJob?.isActive == true) return
        if (_state.value is NfcReadState.Success) return
        _state.value = when (checkAvailability(getApplication())) {
            NfcAvailability.UNSUPPORTED -> NfcReadState.Unsupported
            NfcAvailability.DISABLED -> NfcReadState.Disabled
            NfcAvailability.ENABLED -> NfcReadState.Waiting
        }
    }

    fun onTag(tag: Tag) {
        if (readJob?.isActive == true) return
        if (_state.value is NfcReadState.Success) return

        val key = tag.id.joinToString(separator = "") { "%02X".format(it) }
        val now = SystemClock.elapsedRealtime()
        if (key == lastTagKey && now - lastTagAt < RETRY_DEBOUNCE_MS) return
        lastTagKey = key
        lastTagAt = now

        readJob = viewModelScope.launch {
            _state.value = NfcReadState.Reading
            val transport = try {
                IsoDepTransceiver(tag)
            } catch (notIsoDep: NotIsoDepException) {
                publish(ReadResult.Failure(ReadFailure.NOT_SUPPORTED))
                return@launch
            }

            val result = try {
                withTimeoutOrNull(READ_TIMEOUT_MS) {
                    EmvCardReader(transport).read()
                } ?: ReadResult.Failure(ReadFailure.TIMEOUT)
            } finally {
                transport.close()
            }
            publish(result)
        }
    }

    /** Back to the waiting state; used by the retry button and the read-again action. */
    fun retry() {
        failureCount = 0
        lastTagKey = null
        // A shown result would make refreshAvailability() keep the old card,
        // so leave the Success state explicitly before re-checking.
        _state.value = NfcReadState.Waiting
        refreshAvailability()
    }

    /** Drops a displayed number when the screen leaves the foreground. */
    fun clearResult() {
        if (_state.value is NfcReadState.Success) {
            _state.value = NfcReadState.Waiting
        }
    }

    internal fun publish(result: ReadResult) {
        when (result) {
            is ReadResult.Success -> {
                failureCount = 0
                lastTagKey = null
                _state.value = NfcReadState.Success(result.card)
            }
            is ReadResult.Failure -> {
                failureCount++
                _state.value = NfcReadState.Failure(result.reason, failureCount)
            }
        }
    }

    private companion object {
        const val READ_TIMEOUT_MS = 15_000L
        const val RETRY_DEBOUNCE_MS = 3_000L
    }
}
