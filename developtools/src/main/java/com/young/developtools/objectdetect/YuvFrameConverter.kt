package com.young.developtools.objectdetect

import androidx.camera.core.ImageProxy
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

/**
 * Converts CameraX `YUV_420_888` frames into an upright RGB [Mat] without
 * allocating per frame: the I420 byte array and every Mat are reused.
 *
 * Not thread-safe. One instance belongs to the analyzer thread that owns the
 * frames; call [release] on that same thread.
 */
internal class YuvFrameConverter {

    private var i420 = ByteArray(0)
    private var yuvMat: Mat? = null
    private var rgbMat: Mat? = null
    private var rotatedMat: Mat? = null

    /**
     * Returns the upright RGB frame. The Mat is owned by this converter and is
     * overwritten by the next call; the detector must consume it synchronously.
     */
    fun convert(image: ImageProxy, mirrorHorizontally: Boolean): Mat {
        val width = image.width
        val height = image.height
        require(width > 0 && height > 0 && width % 2 == 0 && height % 2 == 0) {
            "Unsupported YUV frame ${width}x${height}"
        }

        val frameSize = width * height
        val required = frameSize * 3 / 2
        if (i420.size != required) i420 = ByteArray(required)

        val planes = image.planes
        copyPlane(planes[0], width, height, 0)
        copyPlane(planes[1], width / 2, height / 2, frameSize)
        copyPlane(planes[2], width / 2, height / 2, frameSize + frameSize / 4)

        val yuv = yuvMat ?: Mat(height * 3 / 2, width, CvType.CV_8UC1).also { yuvMat = it }
        yuv.put(0, 0, i420)
        val rgb = rgbMat ?: Mat(height, width, CvType.CV_8UC3).also { rgbMat = it }
        Imgproc.cvtColor(yuv, rgb, Imgproc.COLOR_YUV2RGB_I420)

        val upright = when (image.imageInfo.rotationDegrees) {
            90 -> rotate(rgb, Core.ROTATE_90_CLOCKWISE)
            180 -> rotate(rgb, Core.ROTATE_180)
            270 -> rotate(rgb, Core.ROTATE_90_COUNTERCLOCKWISE)
            else -> rgb
        }
        // The preview mirrors the front lens; mirror the detections' frame to match.
        if (mirrorHorizontally) Core.flip(upright, upright, 1)
        return upright
    }

    fun release() {
        yuvMat?.release()
        rgbMat?.release()
        rotatedMat?.release()
        yuvMat = null
        rgbMat = null
        rotatedMat = null
        i420 = ByteArray(0)
    }

    private fun rotate(source: Mat, code: Int): Mat {
        val destination = rotatedMat ?: Mat().also { rotatedMat = it }
        Core.rotate(source, destination, code)
        return destination
    }

    /**
     * Copies one plane into I420 order, honouring row and pixel strides. The
     * final row can be shorter than [ImageProxy.PlaneProxy.rowStride], so every
     * absolute read is bounded by the buffer limit.
     */
    private fun copyPlane(
        plane: ImageProxy.PlaneProxy,
        width: Int,
        height: Int,
        offset: Int
    ) {
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val limit = buffer.limit()
        for (row in 0 until height) {
            val rowStart = row * rowStride
            val outStart = offset + row * width
            for (column in 0 until width) {
                val index = rowStart + column * pixelStride
                i420[outStart + column] = if (index < limit) buffer.get(index) else 0
            }
        }
    }
}
