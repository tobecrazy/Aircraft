package com.young.developtools.gui

import com.young.foundation.R as FoundationR

import android.Manifest
import android.content.Context
import android.hardware.camera2.CameraManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.young.developtools.R
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Connected smoke test for the live camera screen: opens it, switches to object
 * mode, and waits for the bundled YOLOv8n model to load and produce a status.
 *
 * Read-only. The camera preview animates forever, so this follows the shared
 * direct-start + semantics polling helpers instead of a Compose rule.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class CameraScanActivityTest {

    @Before
    fun requireCameraAndPermission() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        // Object mode only leaves its loading card once a frame arrives, and the
        // screen swaps every card for a camera error when no lens can be bound.
        // Headless AVDs may boot with -camera-back none, so skip there instead of
        // failing on a device that cannot exercise this screen at all.
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraCount = runCatching { manager.cameraIdList.size }.getOrDefault(0)
        assumeTrue("no camera available on this device", cameraCount > 0)
        runCatching {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        }
    }

    @Test
    fun qrModeBindsThePreview() {
        withScreen(CameraScanActivity::class.java) { screen ->
            assertTrue("scan title", screen.waitForText(FoundationR.string.camera_scan_title))
            assertTrue("qr hint", screen.waitForText(FoundationR.string.qr_code_tool_scan_hint))
        }
    }

    @Test
    fun objectModeLoadsTheDetector() {
        withScreen(CameraScanActivity::class.java) { screen ->
            assertTrue("scan title", screen.waitForText(FoundationR.string.camera_scan_title))
            assertTrue("mode toggle", screen.clickTag("btn_mode_object"))

            // Loading a 12 MB ONNX model plus the first inference can be slow on
            // an emulator, so allow two minutes before calling it a failure.
            assertTrue(
                "object status card",
                screen.waitForText(FoundationR.string.camera_scan_object_hint, timeoutMs = 120_000)
            )
            assertTrue(
                "model asset present",
                screen.waitForNoText(FoundationR.string.camera_scan_object_model_missing, timeoutMs = 1_000)
            )
            assertTrue(
                "OpenCV available",
                screen.waitForNoText(FoundationR.string.camera_scan_object_engine_missing, timeoutMs = 1_000)
            )
            assertTrue(
                "inference healthy",
                screen.waitForNoText(FoundationR.string.camera_scan_object_error, timeoutMs = 1_000)
            )
        }
    }
    @Test
    fun objectModePauseTogglesTheButtonLabel() {
        withScreen(CameraScanActivity::class.java) { screen ->
            assertTrue("mode toggle", screen.clickTag("btn_mode_object"))
            assertTrue(
                "object status card",
                screen.waitForText(FoundationR.string.camera_scan_object_hint, timeoutMs = 120_000)
            )
            assertTrue(screen.clickTag("btn_object_pause"))
            assertTrue(
                "paused label",
                screen.waitForText(FoundationR.string.camera_scan_object_resume, timeoutMs = 10_000)
            )
            assertTrue(screen.clickTag("btn_object_pause"))
            assertTrue(
                "running label",
                screen.waitForText(FoundationR.string.camera_scan_object_pause, timeoutMs = 10_000)
            )
        }
    }

    @Test
    fun switchingBackToQrRestoresTheScanHint() {
        withScreen(CameraScanActivity::class.java) { screen ->
            assertTrue("mode toggle", screen.clickTag("btn_mode_object"))
            assertTrue(
                "object status card",
                screen.waitForText(FoundationR.string.camera_scan_object_hint, timeoutMs = 120_000)
            )
            assertTrue(screen.clickTag("btn_mode_qr"))
            assertTrue(
                "qr hint",
                screen.waitForText(FoundationR.string.qr_code_tool_scan_hint, timeoutMs = 30_000)
            )
        }
    }

}