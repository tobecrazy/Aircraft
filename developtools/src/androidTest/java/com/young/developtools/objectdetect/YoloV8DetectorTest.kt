package com.young.developtools.objectdetect

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.young.developtools.utils.OpenCvSupport
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar

/**
 * Device-side check that the bundled YOLOv8n asset loads through OpenCV DNN and
 * survives a full preprocess/forward/decode pass.
 *
 * A flat frame has no objects, so the assertion is that the pipeline completes
 * and yields an empty result instead of throwing — the model file, the COCO
 * labels and the output parser all have to line up for that to happen.
 */
@RunWith(AndroidJUnit4::class)
class YoloV8DetectorTest {

    @Before
    fun requireOpenCv() {
        assumeTrue(OpenCvSupport.isAvailable())
    }

    @Test
    fun bundledModelRunsOnAFlatFrame() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val detector = YoloV8Detector.load(context)
        try {
            val frame = Mat(480, 640, CvType.CV_8UC3, Scalar(120.0, 130.0, 140.0))
            val detections = detector.detect(frame)
            frame.release()

            assertTrue("flat frame must not produce objects", detections.isEmpty())
        } finally {
            detector.close()
        }
    }

    @Test
    fun detectKeepsWorkingAcrossFrames() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val detector = YoloV8Detector.load(context)
        try {
            val frame = Mat(240, 320, CvType.CV_8UC3, Scalar(40.0, 60.0, 80.0))
            repeat(2) {
                assertTrue(detector.detect(frame).isEmpty())
            }
            frame.release()
        } finally {
            detector.close()
        }
    }

    @Test
    fun closeIsIdempotent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val detector = YoloV8Detector.load(context)
        detector.close()
        detector.close()
    }
}
