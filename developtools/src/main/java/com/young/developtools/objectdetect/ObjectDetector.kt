package com.young.developtools.objectdetect

import org.opencv.core.Mat

/**
 * Replaceable inference backend for live object detection.
 *
 * The OpenCV DNN YOLOv8 implementation is the only one today; keeping the
 * interface free of DNN types leaves room for a TFLite/GPU backend later.
 */
interface ObjectDetector {

    /**
     * Detects objects in an upright RGB frame. The caller keeps ownership of
     * [rgb]; implementations must not recycle it.
     */
    fun detect(rgb: Mat): List<Detection>

    /** Updates the score cutoff applied by the next [detect] call. */
    fun setConfidenceThreshold(value: Float)

    /** Releases native resources. Safe to call once, on the inference thread. */
    fun close()
}