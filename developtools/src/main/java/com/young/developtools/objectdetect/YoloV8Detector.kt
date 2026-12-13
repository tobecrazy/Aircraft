package com.young.developtools.objectdetect

import android.content.Context
import com.young.developtools.utils.DevLog
import com.young.developtools.utils.OpenCvSupport
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.dnn.Dnn
import org.opencv.dnn.Net
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.IOException

/** Why object detection could not start. */
enum class ObjectDetectionError { MODEL_MISSING, ENGINE_UNAVAILABLE, MODEL_INVALID }

class ObjectDetectionException(
    val reason: ObjectDetectionError,
    cause: Throwable? = null
) : Exception(reason.name, cause)

/**
 * YOLOv8n trained on Open Images V7 (601 classes) through OpenCV DNN on the CPU.
 *
 * The model is exported at a fixed 640x640 input, so every frame is letterboxed
 * to that size; the inverse transform maps boxes back to frame coordinates.
 * The net is not thread-safe and is only touched by the analyzer thread.
 */
class YoloV8Detector private constructor(
    private val net: Net,
    private val labels: List<String>,
    private val inputSize: Int,
    confidenceThreshold: Float,
    private val nmsThreshold: Float
) : ObjectDetector {

    /** Read from the analyzer thread every frame; written by the UI slider. */
    @Volatile
    private var confidenceThreshold: Float =
        confidenceThreshold.coerceIn(MIN_CONFIDENCE_THRESHOLD, MAX_CONFIDENCE_THRESHOLD)

    private var resized: Mat? = null
    private var padded: Mat? = null
    private var outputBuffer = FloatArray(0)

    override fun detect(rgb: Mat): List<Detection> {
        val frameWidth = rgb.cols()
        val frameHeight = rgb.rows()
        if (frameWidth <= 0 || frameHeight <= 0) return emptyList()

        val letterbox = letterboxFor(frameWidth, frameHeight, inputSize)
        val resizedMat = resized ?: Mat().also { resized = it }
        Imgproc.resize(
            rgb,
            resizedMat,
            Size(letterbox.contentWidth.toDouble(), letterbox.contentHeight.toDouble()),
            0.0,
            0.0,
            Imgproc.INTER_LINEAR
        )

        val paddedMat = padded ?: Mat(inputSize, inputSize, CvType.CV_8UC3).also { padded = it }
        paddedMat.setTo(PADDING)
        val roi = paddedMat.submat(
            letterbox.padY,
            letterbox.padY + letterbox.contentHeight,
            letterbox.padX,
            letterbox.padX + letterbox.contentWidth
        )
        resizedMat.copyTo(roi)
        roi.release()

        val blob = Dnn.blobFromImage(
            paddedMat,
            1.0 / 255.0,
            Size(inputSize.toDouble(), inputSize.toDouble()),
            Scalar(0.0, 0.0, 0.0),
            false,
            false,
            CvType.CV_32F
        )
        try {
            net.setInput(blob)
            val output = net.forward()
            try {
                val flat = output.reshape(1, 1)
                try {
                    val count = flat.cols()
                    if (outputBuffer.size != count) outputBuffer = FloatArray(count)
                    flat.get(0, 0, outputBuffer)
                } finally {
                    flat.release()
                }
            } finally {
                output.release()
            }
        } finally {
            blob.release()
        }

        val candidates = nonMaxSuppression(
            decodeYoloV8Output(outputBuffer, labels.size, confidenceThreshold),
            nmsThreshold
        )
        return candidates.mapNotNull { it.toDetection(letterbox, frameWidth, frameHeight, labels) }
    }

    override fun setConfidenceThreshold(value: Float) {
        confidenceThreshold = value.coerceIn(MIN_CONFIDENCE_THRESHOLD, MAX_CONFIDENCE_THRESHOLD)
    }

    override fun close() {
        resized?.release()
        padded?.release()
        resized = null
        padded = null
    }

    companion object {

        const val INPUT_SIZE = 640

        private const val MODEL_ASSET = "object_detection/yolov8n-oiv7.onnx"
        private const val LABELS_ASSET = "object_detection/labels_oiv7.txt"
        // Bumped when the bundled asset changes: installed copies are re-extracted.
        private const val MODEL_ASSET_VERSION = 2
        private const val PREFS_NAME = "object_detection"
        private val PADDING = Scalar(114.0, 114.0, 114.0)

        /**
         * Loads the bundled model, copying it out of assets once into the files
         * directory so OpenCV can mmap it instead of holding a 12 MB byte array.
         *
         * @throws ObjectDetectionException when OpenCV or the asset is missing.
         */
        fun load(
            context: Context,
            inputSize: Int = INPUT_SIZE,
            confidenceThreshold: Float = DEFAULT_CONFIDENCE_THRESHOLD,
            nmsThreshold: Float = 0.5f
        ): YoloV8Detector {
            if (!OpenCvSupport.isAvailable()) {
                throw ObjectDetectionException(ObjectDetectionError.ENGINE_UNAVAILABLE)
            }
            val modelFile = try {
                copyAsset(context, MODEL_ASSET)
            } catch (e: IOException) {
                throw ObjectDetectionException(ObjectDetectionError.MODEL_MISSING, e)
            }
            val labels = readLabels(context)
            if (labels.isEmpty()) {
                throw ObjectDetectionException(ObjectDetectionError.MODEL_INVALID)
            }
            val net = try {
                Dnn.readNetFromONNX(modelFile.absolutePath)
            } catch (e: Exception) {
                throw ObjectDetectionException(ObjectDetectionError.MODEL_INVALID, e)
            }
            if (net.empty()) {
                throw ObjectDetectionException(ObjectDetectionError.MODEL_INVALID)
            }
            DevLog.d(TAG) { "YOLOv8n loaded from ${modelFile.absolutePath}" }
            return YoloV8Detector(net, labels, inputSize, confidenceThreshold, nmsThreshold)
        }

        private fun readLabels(context: Context): List<String> = try {
            context.assets.open(LABELS_ASSET).bufferedReader().useLines { lines ->
                lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
            }
        } catch (e: IOException) {
            DevLog.w(TAG, "Missing Open Images labels asset: ${e.message}")
            emptyList()
        }

        private fun copyAsset(context: Context, assetPath: String): File {
            val fileName = assetPath.substringAfterLast('/')
            val directory = File(context.filesDir, "object_detection").apply { mkdirs() }
            val target = File(directory, fileName)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val versionKey = "asset_version_$fileName"
            if (target.length() > 0 && prefs.getInt(versionKey, 0) == MODEL_ASSET_VERSION) {
                return target
            }
            val temp = File(directory, "$fileName.tmp")
            context.assets.open(assetPath).use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            }
            if (!temp.renameTo(target)) {
                target.delete()
                if (!temp.renameTo(target)) {
                    throw IOException("Cannot move $fileName into place")
                }
            }
            prefs.edit().putInt(versionKey, MODEL_ASSET_VERSION).apply()
            return target
        }

        private const val TAG = "YoloV8Detector"
    }
}