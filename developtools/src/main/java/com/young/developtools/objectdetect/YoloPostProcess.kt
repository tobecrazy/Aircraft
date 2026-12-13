package com.young.developtools.objectdetect

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Geometry of the letterbox transform applied before inference: the frame is
 * scaled uniformly into the square input and centered on a gray canvas.
 */
internal data class Letterbox(
    val contentWidth: Int,
    val contentHeight: Int,
    val padX: Int,
    val padY: Int,
    val scaleX: Float,
    val scaleY: Float
)

internal fun letterboxFor(frameWidth: Int, frameHeight: Int, inputSize: Int): Letterbox {
    require(frameWidth > 0 && frameHeight > 0 && inputSize > 0) {
        "Invalid letterbox input: ${frameWidth}x${frameHeight} -> $inputSize"
    }
    val scale = min(inputSize.toFloat() / frameWidth, inputSize.toFloat() / frameHeight)
    val contentWidth = (frameWidth * scale).roundToInt().coerceIn(1, inputSize)
    val contentHeight = (frameHeight * scale).roundToInt().coerceIn(1, inputSize)
    return Letterbox(
        contentWidth = contentWidth,
        contentHeight = contentHeight,
        padX = (inputSize - contentWidth) / 2,
        padY = (inputSize - contentHeight) / 2,
        scaleX = contentWidth.toFloat() / frameWidth,
        scaleY = contentHeight.toFloat() / frameHeight
    )
}

/**
 * Raw YOLOv8 candidate in input-image pixels. YOLOv8 has no objectness channel:
 * the best class score doubles as the box confidence.
 */
internal data class YoloCandidate(
    val cx: Float,
    val cy: Float,
    val width: Float,
    val height: Float,
    val score: Float,
    val classId: Int
)

/**
 * Decodes the channel-major `[1, 4 + classes, anchors]` output tensor.
 *
 * Values are laid out channel-first, so the value for channel `c` and anchor
 * `a` sits at `c * anchors + a` — not the row-major per-anchor layout a naive
 * reader would assume.
 */
internal fun decodeYoloV8Output(
    data: FloatArray,
    classCount: Int,
    confidenceThreshold: Float
): List<YoloCandidate> {
    if (classCount <= 0) return emptyList()
    val channels = classCount + 4
    if (data.size < channels || data.size % channels != 0) return emptyList()
    val anchors = data.size / channels
    val candidates = ArrayList<YoloCandidate>()
    for (anchor in 0 until anchors) {
        var bestScore = 0f
        var bestClass = -1
        for (classIndex in 0 until classCount) {
            val score = data[(4 + classIndex) * anchors + anchor]
            if (score > bestScore) {
                bestScore = score
                bestClass = classIndex
            }
        }
        if (bestClass >= 0 && bestScore >= confidenceThreshold) {
            candidates += YoloCandidate(
                cx = data[anchor],
                cy = data[anchors + anchor],
                width = data[2 * anchors + anchor],
                height = data[3 * anchors + anchor],
                score = bestScore,
                classId = bestClass
            )
        }
    }
    return candidates
}

internal fun intersectionOverUnion(a: YoloCandidate, b: YoloCandidate): Float {
    val left = max(a.cx - a.width / 2f, b.cx - b.width / 2f)
    val top = max(a.cy - a.height / 2f, b.cy - b.height / 2f)
    val right = min(a.cx + a.width / 2f, b.cx + b.width / 2f)
    val bottom = min(a.cy + a.height / 2f, b.cy + b.height / 2f)
    val intersection = max(0f, right - left) * max(0f, bottom - top)
    if (intersection <= 0f) return 0f
    val union = a.width * a.height + b.width * b.height - intersection
    return if (union <= 0f) 0f else intersection / union
}

/** Class-aware greedy NMS: boxes of different classes never suppress each other. */
internal fun nonMaxSuppression(
    candidates: List<YoloCandidate>,
    iouThreshold: Float,
    limit: Int = 20
): List<YoloCandidate> {
    if (candidates.isEmpty()) return emptyList()
    val selected = ArrayList<YoloCandidate>()
    candidates.groupBy { it.classId }.values.forEach { group ->
        val pending = group.sortedByDescending { it.score }.toMutableList()
        while (pending.isNotEmpty()) {
            val best = pending.removeAt(0)
            selected += best
            pending.removeAll { intersectionOverUnion(best, it) > iouThreshold }
        }
    }
    return selected.sortedByDescending { it.score }.take(limit)
}

/** Maps an input-space candidate back through the letterbox into frame-normalized edges. */
internal fun YoloCandidate.toDetection(
    letterbox: Letterbox,
    frameWidth: Int,
    frameHeight: Int,
    labels: List<String>
): Detection? {
    if (frameWidth <= 0 || frameHeight <= 0) return null
    val leftPx = (cx - width / 2f - letterbox.padX) / letterbox.scaleX
    val topPx = (cy - height / 2f - letterbox.padY) / letterbox.scaleY
    val rightPx = (cx + width / 2f - letterbox.padX) / letterbox.scaleX
    val bottomPx = (cy + height / 2f - letterbox.padY) / letterbox.scaleY
    val left = (leftPx / frameWidth).coerceIn(0f, 1f)
    val top = (topPx / frameHeight).coerceIn(0f, 1f)
    val right = (rightPx / frameWidth).coerceIn(0f, 1f)
    val bottom = (bottomPx / frameHeight).coerceIn(0f, 1f)
    if (right - left < 0.005f || bottom - top < 0.005f) return null
    return Detection(
        label = labels.getOrElse(classId) { "#$classId" },
        classId = classId,
        confidence = score.coerceIn(0f, 1f),
        left = left,
        top = top,
        right = right,
        bottom = bottom
    )
}

/**
 * Exponential moving average over matched boxes, keyed by class and IoU, so a
 * live overlay does not jitter frame to frame. Unmatched boxes pass through.
 */
internal class DetectionSmoother(
    private val alpha: Float = 0.55f,
    private val matchIou: Float = 0.2f
) {

    private var previous: List<Detection> = emptyList()

    fun smooth(current: List<Detection>): List<Detection> {
        if (previous.isEmpty()) {
            previous = current
            return current
        }
        val used = BooleanArray(previous.size)
        val smoothed = current.map { detection ->
            var bestIndex = -1
            var bestIou = 0f
            previous.forEachIndexed { index, old ->
                if (!used[index] && old.classId == detection.classId) {
                    val iou = detectionIou(detection, old)
                    if (iou > bestIou) {
                        bestIou = iou
                        bestIndex = index
                    }
                }
            }
            if (bestIndex < 0 || bestIou < matchIou) {
                detection
            } else {
                used[bestIndex] = true
                blend(detection, previous[bestIndex])
            }
        }
        previous = smoothed
        return smoothed
    }

    fun reset() {
        previous = emptyList()
    }

    private fun blend(current: Detection, old: Detection) = Detection(
        label = current.label,
        classId = current.classId,
        confidence = current.confidence,
        left = lerp(old.left, current.left),
        top = lerp(old.top, current.top),
        right = lerp(old.right, current.right),
        bottom = lerp(old.bottom, current.bottom)
    )

    private fun lerp(from: Float, to: Float) = from + (to - from) * alpha

    private fun detectionIou(a: Detection, b: Detection): Float {
        val left = max(a.left, b.left)
        val top = max(a.top, b.top)
        val right = min(a.right, b.right)
        val bottom = min(a.bottom, b.bottom)
        val intersection = max(0f, right - left) * max(0f, bottom - top)
        if (intersection <= 0f) return 0f
        val union = a.width * a.height + b.width * b.height - intersection
        return if (union <= 0f) 0f else intersection / union
    }
}
