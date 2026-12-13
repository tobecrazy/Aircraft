package com.young.developtools.objectdetect

import android.graphics.ImageFormat
import android.graphics.Rect
import android.media.Image
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import androidx.camera.core.impl.TagBundle
import androidx.camera.core.impl.utils.ExifData
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.young.developtools.utils.OpenCvSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.core.Mat
import java.nio.ByteBuffer

/**
 * Device-side checks for the YUV_420_888 converter.
 *
 * The converter calls into OpenCV's native colour conversion, so these cannot
 * run as JVM tests; the fake [ImageProxy] below feeds deterministic planes so
 * channel order, rotation and mirroring are asserted without a camera.
 */
@RunWith(AndroidJUnit4::class)
class YuvFrameConverterTest {

    @Before
    fun requireOpenCv() {
        assumeTrue(OpenCvSupport.isAvailable())
    }

    @Test
    fun convertsRedWithoutSwappingChroma() {
        // BT.601 red: Y=81, U=90, V=240.
        val converter = YuvFrameConverter()
        val rgb = converter.convert(yuvImage(8, 8, u = 90, v = 240), mirrorHorizontally = false)

        val pixel = rgb.get(4, 4)
        assertTrue("red channel ${pixel[0]}", pixel[0] > 180.0)
        assertTrue("green channel ${pixel[1]}", pixel[1] < 90.0)
        assertTrue("blue channel ${pixel[2]}", pixel[2] < 90.0)
        converter.release()
    }

    @Test
    fun readsInterleavedChromaPlanes() {
        val converter = YuvFrameConverter()
        val rgb = converter.convert(
            yuvImage(8, 8, u = 90, v = 240, chromaPixelStride = 2),
            mirrorHorizontally = false
        )

        val pixel = rgb.get(4, 4)
        assertTrue("red channel ${pixel[0]}", pixel[0] > 180.0)
        assertTrue("blue channel ${pixel[2]}", pixel[2] < 90.0)
        converter.release()
    }

    @Test
    fun rotatesTheFrameUpright() {
        // 4x8 source with a white block only in its top-left corner. A 90 degree
        // clockwise rotation moves that block to the top-right of the 8x4 output.
        val converter = YuvFrameConverter()
        val rgb = converter.convert(
            yuvImage(4, 8, rotation = 90) { x, y -> if (x < 2 && y < 2) 255 else 0 },
            mirrorHorizontally = false
        )

        assertEquals(8, rgb.cols())
        assertEquals(4, rgb.rows())
        assertTrue("top-right is white", rgb.get(1, 6)[0] > 200.0)
        assertTrue("top-left is black", rgb.get(1, 0)[0] < 50.0)
        converter.release()
    }

    @Test
    fun mirrorsTheFrameForTheFrontLens() {
        val converter = YuvFrameConverter()
        val rgb = converter.convert(
            yuvImage(4, 4) { x, _ -> if (x < 2) 255 else 0 },
            mirrorHorizontally = true
        )

        assertTrue("mirrored left is black", rgb.get(2, 0)[0] < 50.0)
        assertTrue("mirrored right is white", rgb.get(2, 3)[0] > 200.0)
        converter.release()
    }

    @Test
    fun releaseAllowsTheNextFrameToBeConverted() {
        val converter = YuvFrameConverter()
        converter.convert(yuvImage(4, 4), mirrorHorizontally = false)
        converter.release()

        val rgb = converter.convert(yuvImage(4, 4), mirrorHorizontally = false)

        assertEquals(4, rgb.cols())
        assertEquals(4, rgb.rows())
        converter.release()
    }

    private fun yuvImage(
        width: Int,
        height: Int,
        rotation: Int = 0,
        u: Int = 128,
        v: Int = 128,
        chromaPixelStride: Int = 1,
        luma: (x: Int, y: Int) -> Int = { _, _ -> 128 }
    ): ImageProxy {
        val yBytes = ByteArray(width * height)
        for (row in 0 until height) {
            for (column in 0 until width) {
                yBytes[row * width + column] = luma(column, row).toByte()
            }
        }
        val chromaWidth = width / 2
        val chromaHeight = height / 2
        val chromaRowStride = chromaWidth * chromaPixelStride
        val uBytes = ByteArray(chromaRowStride * chromaHeight)
        val vBytes = ByteArray(chromaRowStride * chromaHeight)
        for (row in 0 until chromaHeight) {
            for (column in 0 until chromaWidth) {
                uBytes[row * chromaRowStride + column * chromaPixelStride] = u.toByte()
                vBytes[row * chromaRowStride + column * chromaPixelStride] = v.toByte()
            }
        }
        return FakeImageProxy(
            frameWidth = width,
            frameHeight = height,
            frameRotation = rotation,
            y = ByteBuffer.wrap(yBytes),
            u = ByteBuffer.wrap(uBytes),
            v = ByteBuffer.wrap(vBytes),
            chromaRowStride = chromaRowStride,
            chromaPixelStride = chromaPixelStride
        )
    }
}

private class FakeImageProxy(
    private val frameWidth: Int,
    private val frameHeight: Int,
    private val frameRotation: Int,
    private val y: ByteBuffer,
    private val u: ByteBuffer,
    private val v: ByteBuffer,
    private val chromaRowStride: Int,
    private val chromaPixelStride: Int
) : ImageProxy {

    override fun close() = Unit

    override val cropRect: Rect get() = Rect(0, 0, frameWidth, frameHeight)

    override fun setCropRect(rect: Rect?) = Unit

    override val format: Int get() = ImageFormat.YUV_420_888

    override val height: Int get() = frameHeight

    override val width: Int get() = frameWidth

    override fun getPlanes(): Array<ImageProxy.PlaneProxy> = arrayOf(
        FakePlane(y, frameWidth, 1),
        FakePlane(u, chromaRowStride, chromaPixelStride),
        FakePlane(v, chromaRowStride, chromaPixelStride)
    )

    override fun getImageInfo(): ImageInfo = object : ImageInfo {
        override fun getTagBundle(): TagBundle = TagBundle.emptyBundle()
        override fun getTimestamp(): Long = 0L
        override fun getRotationDegrees(): Int = frameRotation
        override fun populateExifData(builder: ExifData.Builder) = Unit
    }

    override fun getImage(): Image? = throw UnsupportedOperationException("Raw images are not used")
}

private class FakePlane(
    private val data: ByteBuffer,
    private val stride: Int,
    private val sampleStep: Int
) : ImageProxy.PlaneProxy {

    override val rowStride: Int get() = stride

    override val pixelStride: Int get() = sampleStep

    override val buffer: ByteBuffer get() = data
}