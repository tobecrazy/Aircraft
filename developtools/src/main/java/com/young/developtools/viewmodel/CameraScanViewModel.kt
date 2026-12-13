package com.young.developtools.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.young.developtools.objectdetect.DEFAULT_CONFIDENCE_THRESHOLD
import com.young.developtools.objectdetect.Detection
import com.young.developtools.objectdetect.MAX_CONFIDENCE_THRESHOLD
import com.young.developtools.objectdetect.MIN_CONFIDENCE_THRESHOLD
import com.young.developtools.objectdetect.ObjectScanFrame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Lens the live scanner should bind to. Kept independent of CameraX types so the
 * state machine stays unit-testable.
 */
enum class ScanLens { BACK, FRONT }

/** What the live preview is looking for. */
enum class ScanMode { QR, OBJECT }

/** State of the OpenCV object-detection pass that runs beside the preview. */
data class ObjectScanUiState(
    val detections: List<Detection> = emptyList(),
    val inferenceMs: Int = 0,
    val fps: Float = 0f,
    /** Width / height of the upright analysis frame; the overlay stage matches it. */
    val frameAspect: Float = 3f / 4f,
    val loading: Boolean = false,
    val errorRes: Int? = null,
    val paused: Boolean = false,
    /** Score cutoff applied by the detector; the overlay slider drives it. */
    val confidenceThreshold: Float = DEFAULT_CONFIDENCE_THRESHOLD
)

/**
 * UI state for the CameraX live scan screen (debug-only developer tool).
 */
data class CameraScanUiState(
    val result: String? = null,
    val errorRes: Int? = null,
    val lens: ScanLens = ScanLens.BACK,
    val mode: ScanMode = ScanMode.QR,
    val objectScan: ObjectScanUiState = ObjectScanUiState()
)

class CameraScanViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(CameraScanUiState())
    val uiState: StateFlow<CameraScanUiState> = _uiState.asStateFlow()

    /** First hit wins; the analyzer keeps feeding until the reader explicitly resets. */
    fun onBarcodeDetected(raw: String) {
        if (raw.isBlank()) return
        if (_uiState.value.mode != ScanMode.QR || _uiState.value.result != null) return
        _uiState.update { it.copy(result = raw, errorRes = null) }
    }

    fun resetScan() {
        _uiState.update { it.copy(result = null, errorRes = null) }
    }

    fun setError(res: Int?) {
        _uiState.update { it.copy(errorRes = res) }
    }

    /** Switching modes drops results from the other pipeline. */
    fun setMode(mode: ScanMode) {
        _uiState.update {
            if (it.mode == mode) it
            else it.copy(
                mode = mode,
                result = null,
                // Start in the loading state: the analyzer reports frames shortly.
                // Keep the tuned threshold so the analyzer and the slider stay in sync.
                objectScan = ObjectScanUiState(
                    loading = mode == ScanMode.OBJECT,
                    confidenceThreshold = it.objectScan.confidenceThreshold
                )
            )
        }
    }

    fun onObjectLoading() {
        _uiState.update { it.copy(objectScan = it.objectScan.copy(loading = true, errorRes = null)) }
    }

    fun onObjectFrame(frame: ObjectScanFrame) {
        _uiState.update {
            it.copy(
                objectScan = it.objectScan.copy(
                    detections = frame.detections,
                    inferenceMs = frame.inferenceMs,
                    fps = frame.fps,
                    frameAspect = frame.frameAspect,
                    loading = false,
                    errorRes = null
                )
            )
        }
    }

    fun onObjectError(res: Int) {
        _uiState.update {
            it.copy(
                objectScan = it.objectScan.copy(
                    detections = emptyList(),
                    loading = false,
                    errorRes = res
                )
            )
        }
    }

    fun onObjectRetry() {
        _uiState.update {
            it.copy(objectScan = it.objectScan.copy(loading = true, errorRes = null, detections = emptyList()))
        }
    }

    fun toggleObjectPause() {
        _uiState.update { it.copy(objectScan = it.objectScan.copy(paused = !it.objectScan.paused)) }
    }

    fun setObjectConfidence(value: Float) {
        val clamped = value.coerceIn(MIN_CONFIDENCE_THRESHOLD, MAX_CONFIDENCE_THRESHOLD)
        _uiState.update { it.copy(objectScan = it.objectScan.copy(confidenceThreshold = clamped)) }
    }

    fun toggleLens() {
        _uiState.update {
            it.copy(
                lens = if (it.lens == ScanLens.FRONT) ScanLens.BACK else ScanLens.FRONT,
                // Detections are mirrored per lens, so stale boxes would land on the wrong side.
                objectScan = it.objectScan.copy(detections = emptyList())
            )
        }
    }

    /** Used when the front lens is absent or fails to bind, so the preview recovers. */
    fun useRearLens() {
        _uiState.update {
            it.copy(lens = ScanLens.BACK, objectScan = it.objectScan.copy(detections = emptyList()))
        }
    }

    class Factory : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CameraScanViewModel() as T
        }
    }
}