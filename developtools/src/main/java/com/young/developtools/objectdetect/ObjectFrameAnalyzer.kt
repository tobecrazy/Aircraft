package com.young.developtools.objectdetect

import com.young.foundation.AppLog

import com.young.foundation.R as FoundationR

import android.content.Context
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.young.developtools.R
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** One analyzed frame, ready for the overlay. Coordinates are frame-normalized. */
data class ObjectScanFrame(
    val detections: List<Detection>,
    val inferenceMs: Int,
    val fps: Float,
    val frameAspect: Float
)

/**
 * CameraX analyzer that runs YOLOv8n on a single background thread.
 *
 * The camera controller uses `STRATEGY_KEEP_ONLY_LATEST`, so frames that arrive
 * while inference is busy are dropped by CameraX instead of queueing up.
 * Native Mats live on this analyzer's thread; [shutdown] queues their release
 * behind any in-flight frame.
 */
internal class ObjectFrameAnalyzer(
    private val context: Context,
    private val onFrame: (ObjectScanFrame) -> Unit,
    private val onLoading: () -> Unit,
    private val onError: (Int) -> Unit,
    private val isPaused: () -> Boolean,
    private val mirrorHorizontally: () -> Boolean
) : ImageAnalysis.Analyzer {

    val executor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "object-detection")
    }

    private val converter = YuvFrameConverter()
    private val smoother = DetectionSmoother()
    private var detector: ObjectDetector? = null
    private var loadAttempted = false

    @Volatile
    private var closed = false

    @Volatile
    private var retryRequested = false

    private var fpsWindowStart = 0L
    private var fpsFrames = 0
    private var fps = 0f
    private var lastMirror = false

    @Volatile
    private var confidenceThreshold = DEFAULT_CONFIDENCE_THRESHOLD

    override fun analyze(image: ImageProxy) {
        try {
            if (closed || isPaused()) return
            if (retryRequested) {
                retryRequested = false
                loadAttempted = false
                releaseDetector()
            }
            val active = detector ?: loadDetector() ?: return

            val mirror = mirrorHorizontally()
            if (mirror != lastMirror) {
                // The front lens mirrors the frame; stale boxes would blend across lenses.
                lastMirror = mirror
                smoother.reset()
            }
            val started = SystemClock.elapsedRealtime()
            val rgb = converter.convert(image, mirror)
            val detections = smoother.smooth(active.detect(rgb))
            val finished = SystemClock.elapsedRealtime()
            updateFps(finished)
            onFrame(
                ObjectScanFrame(
                    detections = detections,
                    inferenceMs = (finished - started).toInt(),
                    fps = fps,
                    frameAspect = rgb.cols().toFloat() / rgb.rows()
                )
            )
        } catch (t: Throwable) {
            AppLog.e(TAG, "Object detection failed", t)
            loadAttempted = true
            releaseDetector()
            onError(FoundationR.string.camera_scan_object_error)
        } finally {
            image.close()
        }
    }

    /** Applies the slider value immediately, or on the next load if none is loaded. */
    fun setConfidenceThreshold(value: Float) {
        confidenceThreshold = value
        detector?.setConfidenceThreshold(value)
    }

    /** Clears a failed load so the next bound frame retries. */
    fun retry() {
        retryRequested = true
    }

    /** Queues native cleanup behind any in-flight frame, then stops the worker. */
    fun shutdown() {
        closed = true
        runCatching { executor.execute { releaseDetector() } }
        executor.shutdown()
    }

    private fun updateFps(now: Long) {
        fpsFrames++
        if (fpsWindowStart == 0L) fpsWindowStart = now
        val window = now - fpsWindowStart
        if (window >= FPS_WINDOW_MS) {
            fps = fpsFrames * 1000f / window
            fpsFrames = 0
            fpsWindowStart = now
        }
    }

    private fun loadDetector(): ObjectDetector? {
        if (loadAttempted) return null
        loadAttempted = true
        onLoading()
        return try {
            YoloV8Detector.load(context, confidenceThreshold = confidenceThreshold).also { detector = it }
        } catch (e: ObjectDetectionException) {
            AppLog.e(TAG, "Cannot start object detection: ${e.reason}", e)
            onError(
                when (e.reason) {
                    ObjectDetectionError.MODEL_MISSING -> FoundationR.string.camera_scan_object_model_missing
                    ObjectDetectionError.ENGINE_UNAVAILABLE -> FoundationR.string.camera_scan_object_engine_missing
                    ObjectDetectionError.MODEL_INVALID -> FoundationR.string.camera_scan_object_error
                }
            )
            null
        }
    }

    private fun releaseDetector() {
        detector?.close()
        detector = null
        smoother.reset()
        converter.release()
        fpsWindowStart = 0L
        fpsFrames = 0
    }

    private companion object {
        const val TAG = "ObjectFrameAnalyzer"
        const val FPS_WINDOW_MS = 1000L
    }
}