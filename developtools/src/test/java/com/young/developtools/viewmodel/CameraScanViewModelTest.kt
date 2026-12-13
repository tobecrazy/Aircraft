package com.young.developtools.viewmodel

import com.young.developtools.objectdetect.Detection
import com.young.developtools.objectdetect.ObjectScanFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraScanViewModelTest {

    @Test
    fun `lens starts on the rear camera and toggles both ways`() {
        val viewModel = CameraScanViewModel()

        assertEquals(ScanLens.BACK, viewModel.uiState.value.lens)

        viewModel.toggleLens()
        assertEquals(ScanLens.FRONT, viewModel.uiState.value.lens)

        viewModel.toggleLens()
        assertEquals(ScanLens.BACK, viewModel.uiState.value.lens)
    }

    @Test
    fun `useRearLens recovers after the front lens fails to bind`() {
        val viewModel = CameraScanViewModel()
        viewModel.toggleLens()

        viewModel.useRearLens()

        assertEquals(ScanLens.BACK, viewModel.uiState.value.lens)
    }

    @Test
    fun `first barcode wins until the scan is reset`() {
        val viewModel = CameraScanViewModel()

        viewModel.onBarcodeDetected("first")
        viewModel.onBarcodeDetected("second")
        assertEquals("first", viewModel.uiState.value.result)

        viewModel.resetScan()
        assertNull(viewModel.uiState.value.result)

        viewModel.onBarcodeDetected("third")
        assertEquals("third", viewModel.uiState.value.result)
    }

    @Test
    fun `blank payloads are ignored`() {
        val viewModel = CameraScanViewModel()

        viewModel.onBarcodeDetected("   ")

        assertNull(viewModel.uiState.value.result)
    }

    @Test
    fun `barcodes are ignored while object mode is active`() {
        val viewModel = CameraScanViewModel()
        viewModel.setMode(ScanMode.OBJECT)

        viewModel.onBarcodeDetected("https://example.com")

        assertNull(viewModel.uiState.value.result)
    }

    @Test
    fun `switching modes drops the previous result and detection state`() {
        val viewModel = CameraScanViewModel()
        viewModel.onBarcodeDetected("first")
        viewModel.onObjectFrame(frame())

        viewModel.setMode(ScanMode.OBJECT)

        assertNull(viewModel.uiState.value.result)
        assertEquals(ScanMode.OBJECT, viewModel.uiState.value.mode)
        assertTrue(viewModel.uiState.value.objectScan.detections.isEmpty())
    }

    @Test
    fun `object frames clear the loading state and publish stats`() {
        val viewModel = CameraScanViewModel()
        viewModel.onObjectLoading()
        assertTrue(viewModel.uiState.value.objectScan.loading)

        viewModel.onObjectFrame(frame())

        val state = viewModel.uiState.value.objectScan
        assertFalse(state.loading)
        assertEquals(1, state.detections.size)
        assertEquals(120, state.inferenceMs)
        assertEquals(7.5f, state.fps, 0.0001f)
        assertEquals(0.75f, state.frameAspect, 0.0001f)
    }

    @Test
    fun `object errors stop the loading state and clear stale boxes`() {
        val viewModel = CameraScanViewModel()
        viewModel.onObjectFrame(frame())

        viewModel.onObjectError(1234)

        val state = viewModel.uiState.value.objectScan
        assertFalse(state.loading)
        assertEquals(1234, state.errorRes)
        assertTrue(state.detections.isEmpty())
    }

    @Test
    fun `pause toggles both ways`() {
        val viewModel = CameraScanViewModel()

        viewModel.toggleObjectPause()
        assertTrue(viewModel.uiState.value.objectScan.paused)

        viewModel.toggleObjectPause()
        assertFalse(viewModel.uiState.value.objectScan.paused)
    }

    private fun frame() = ObjectScanFrame(
        detections = listOf(Detection("cup", 41, 0.9f, 0.1f, 0.2f, 0.4f, 0.6f)),
        inferenceMs = 120,
        fps = 7.5f,
        frameAspect = 0.75f
    )
    @Test
    fun `object retry clears the error and shows loading again`() {
        val viewModel = CameraScanViewModel()
        viewModel.onObjectError(1234)

        viewModel.onObjectRetry()

        val state = viewModel.uiState.value.objectScan
        assertTrue(state.loading)
        assertNull(state.errorRes)
        assertTrue(state.detections.isEmpty())
    }

    @Test
    fun `switching lenses clears stale detections but keeps the mode`() {
        val viewModel = CameraScanViewModel()
        viewModel.setMode(ScanMode.OBJECT)
        viewModel.onObjectFrame(frame())

        viewModel.toggleLens()

        assertEquals(ScanMode.OBJECT, viewModel.uiState.value.mode)
        assertTrue(viewModel.uiState.value.objectScan.detections.isEmpty())
    }

    @Test
    fun `selecting the active mode keeps detection state`() {
        val viewModel = CameraScanViewModel()
        viewModel.setMode(ScanMode.OBJECT)
        viewModel.onObjectFrame(frame())

        viewModel.setMode(ScanMode.OBJECT)

        assertEquals(1, viewModel.uiState.value.objectScan.detections.size)
    }

    @Test
    fun `a new object frame clears a previous error`() {
        val viewModel = CameraScanViewModel()
        viewModel.onObjectError(1234)

        viewModel.onObjectFrame(frame())

        val state = viewModel.uiState.value.objectScan
        assertNull(state.errorRes)
        assertEquals(1, state.detections.size)
    }

    @Test
    fun `barcodes are accepted again after switching back to qr mode`() {
        val viewModel = CameraScanViewModel()
        viewModel.setMode(ScanMode.OBJECT)
        viewModel.setMode(ScanMode.QR)

        viewModel.onBarcodeDetected("https://example.com")

        assertEquals("https://example.com", viewModel.uiState.value.result)
    }

    @Test
    fun `confidence threshold updates and clamps to the supported range`() {
        val viewModel = CameraScanViewModel()
        assertEquals(0.45f, viewModel.uiState.value.objectScan.confidenceThreshold, 0.0001f)

        viewModel.setObjectConfidence(0.60f)
        assertEquals(0.60f, viewModel.uiState.value.objectScan.confidenceThreshold, 0.0001f)

        viewModel.setObjectConfidence(1.5f)
        assertEquals(0.80f, viewModel.uiState.value.objectScan.confidenceThreshold, 0.0001f)

        viewModel.setObjectConfidence(0f)
        assertEquals(0.20f, viewModel.uiState.value.objectScan.confidenceThreshold, 0.0001f)
    }

}