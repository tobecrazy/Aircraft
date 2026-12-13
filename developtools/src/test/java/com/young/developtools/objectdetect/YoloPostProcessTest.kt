package com.young.developtools.objectdetect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YoloPostProcessTest {

    @Test
    fun `decode reads the channel-major yolov8 layout`() {
        val classCount = 2
        val anchors = 2
        val data = FloatArray((classCount + 4) * anchors)
        // Channel-major: channel c, anchor a -> c * anchors + a.
        fun set(channel: Int, anchor: Int, value: Float) {
            data[channel * anchors + anchor] = value
        }
        // Anchor 0: class 1 wins.
        set(0, 0, 100f)
        set(1, 0, 200f)
        set(2, 0, 50f)
        set(3, 0, 80f)
        set(4, 0, 0.10f)
        set(5, 0, 0.90f)
        // Anchor 1: below the threshold.
        set(0, 1, 10f)
        set(1, 1, 20f)
        set(2, 1, 5f)
        set(3, 1, 8f)
        set(4, 1, 0.20f)
        set(5, 1, 0.30f)

        val candidates = decodeYoloV8Output(data, classCount, confidenceThreshold = 0.5f)

        assertEquals(1, candidates.size)
        val candidate = candidates.first()
        assertEquals(1, candidate.classId)
        assertEquals(0.90f, candidate.score, 0.0001f)
        assertEquals(100f, candidate.cx, 0.0001f)
        assertEquals(200f, candidate.cy, 0.0001f)
        assertEquals(50f, candidate.width, 0.0001f)
        assertEquals(80f, candidate.height, 0.0001f)
    }

    @Test
    fun `decode rejects tensors that do not split into anchors`() {
        assertTrue(decodeYoloV8Output(FloatArray(7), classCount = 2, confidenceThreshold = 0.1f).isEmpty())
    }

    @Test
    fun `letterbox centers a landscape frame vertically`() {
        val box = letterboxFor(frameWidth = 640, frameHeight = 480, inputSize = 640)

        assertEquals(640, box.contentWidth)
        assertEquals(480, box.contentHeight)
        assertEquals(0, box.padX)
        assertEquals(80, box.padY)
        assertEquals(1f, box.scaleX, 0.0001f)
        assertEquals(1f, box.scaleY, 0.0001f)
    }

    @Test
    fun `letterbox centers a portrait frame horizontally`() {
        val box = letterboxFor(frameWidth = 480, frameHeight = 640, inputSize = 640)

        assertEquals(480, box.contentWidth)
        assertEquals(640, box.contentHeight)
        assertEquals(80, box.padX)
        assertEquals(0, box.padY)
    }

    @Test
    fun `candidate maps back through the letterbox into normalized frame edges`() {
        val box = letterboxFor(frameWidth = 640, frameHeight = 480, inputSize = 640)
        val candidate = YoloCandidate(
            cx = 320f,
            cy = 320f,
            width = 64f,
            height = 64f,
            score = 0.8f,
            classId = 41
        )

        val detection = candidate.toDetection(box, frameWidth = 640, frameHeight = 480, labels = List(80) { index -> if (index == 41) "cup" else "class$index" })

        assertNotNull(detection)
        detection ?: return
        assertEquals("cup", detection.label)
        assertEquals(0.45f, detection.left, 0.0001f)
        assertEquals(208f / 480f, detection.top, 0.0001f)
        assertEquals(0.55f, detection.right, 0.0001f)
        assertEquals(272f / 480f, detection.bottom, 0.0001f)
    }

    @Test
    fun `nms keeps one box per class and never suppresses another class`() {
        val first = YoloCandidate(cx = 100f, cy = 100f, width = 50f, height = 50f, score = 0.9f, classId = 0)
        val overlapping = first.copy(score = 0.8f)
        val otherClass = first.copy(score = 0.7f, classId = 1)

        val kept = nonMaxSuppression(listOf(first, overlapping, otherClass), iouThreshold = 0.5f)

        assertEquals(2, kept.size)
        assertEquals(setOf(0, 1), kept.map { it.classId }.toSet())
        assertEquals(0.9f, kept.first().score, 0.0001f)
    }

    @Test
    fun `smoother blends matched boxes and passes unmatched ones through`() {
        val smoother = DetectionSmoother(alpha = 0.5f, matchIou = 0.2f)
        val first = Detection("cup", 41, 0.9f, left = 0f, top = 0f, right = 0.4f, bottom = 1f)
        smoother.smooth(listOf(first))

        val moved = first.copy(left = 0.1f, right = 0.5f)
        val smoothed = smoother.smooth(listOf(moved))

        assertEquals(0.05f, smoothed.first().left, 0.0001f)
        assertEquals(0.45f, smoothed.first().right, 0.0001f)
        // The vertical edges did not move, so they stay put.
        assertEquals(0f, smoothed.first().top, 0.0001f)
    }

    @Test
    fun `smoother resets when the object disappears`() {
        val smoother = DetectionSmoother(alpha = 0.5f)
        smoother.smooth(listOf(Detection("cup", 41, 0.9f, 0f, 0f, 0.4f, 1f)))
        smoother.smooth(emptyList())

        val fresh = smoother.smooth(listOf(Detection("cup", 41, 0.9f, 0.5f, 0f, 0.9f, 1f)))

        assertEquals(0.5f, fresh.first().left, 0.0001f)
    }
    @Test
    fun `letterbox leaves a square frame unpadded`() {
        val box = letterboxFor(frameWidth = 480, frameHeight = 480, inputSize = 640)

        assertEquals(640, box.contentWidth)
        assertEquals(640, box.contentHeight)
        assertEquals(0, box.padX)
        assertEquals(0, box.padY)
    }

    @Test
    fun `toDetection clamps edges that fall outside the frame`() {
        val box = letterboxFor(frameWidth = 640, frameHeight = 480, inputSize = 640)
        val candidate = YoloCandidate(cx = 5f, cy = 240f, width = 100f, height = 100f, score = 0.9f, classId = 0)

        val detection = candidate.toDetection(box, frameWidth = 640, frameHeight = 480, labels = labels())

        assertNotNull(detection)
        detection ?: return
        assertEquals(0f, detection.left, 0.0001f)
        assertEquals(55f / 640f, detection.right, 0.0001f)
        assertEquals(110f / 480f, detection.top, 0.0001f)
        assertEquals(210f / 480f, detection.bottom, 0.0001f)
    }

    @Test
    fun `toDetection drops zero-size boxes`() {
        val box = letterboxFor(frameWidth = 640, frameHeight = 480, inputSize = 640)
        val candidate = YoloCandidate(cx = 320f, cy = 320f, width = 0f, height = 0f, score = 0.9f, classId = 0)

        assertNull(candidate.toDetection(box, frameWidth = 640, frameHeight = 480, labels = labels()))
    }

    @Test
    fun `nms keeps the highest scoring boxes up to the limit`() {
        val boxes = (0 until 30).map { index ->
            YoloCandidate(
                cx = index * 50f + 25f,
                cy = 25f,
                width = 10f,
                height = 10f,
                score = 0.9f - index * 0.01f,
                classId = 0
            )
        }

        val kept = nonMaxSuppression(boxes, iouThreshold = 0.5f, limit = 5)

        assertEquals(5, kept.size)
        assertEquals(0.9f, kept.first().score, 0.0001f)
        assertTrue(kept.zipWithNext().all { (first, second) -> first.score >= second.score })
    }

    private fun labels() = List(80) { index -> if (index == 41) "cup" else "class$index" }

}