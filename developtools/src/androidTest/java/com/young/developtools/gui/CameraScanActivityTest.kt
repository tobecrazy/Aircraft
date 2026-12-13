package com.young.developtools.gui

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.young.developtools.R
import org.junit.Assert.assertTrue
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
    fun grantCameraPermission() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val packageName = instrumentation.targetContext.packageName
        runCatching {
            instrumentation.uiAutomation.grantRuntimePermission(packageName, Manifest.permission.CAMERA)
        }
    }

    @Test
    fun qrModeBindsThePreview() {
        withScreen(CameraScanActivity::class.java) { screen ->
            assertTrue("scan title", screen.waitForText(R.string.camera_scan_title))
            assertTrue("qr hint", screen.waitForText(R.string.qr_code_tool_scan_hint))
        }
    }

    @Test
    fun objectModeLoadsTheDetector() {
        withScreen(CameraScanActivity::class.java) { screen ->
            assertTrue("scan title", screen.waitForText(R.string.camera_scan_title))
            assertTrue("mode toggle", screen.clickTag("btn_mode_object"))

            // Loading a 12 MB ONNX model plus the first inference can be slow on
            // an emulator, so allow two minutes before calling it a failure.
            assertTrue(
                "object status card",
                screen.waitForText(R.string.camera_scan_object_hint, timeoutMs = 120_000)
            )
            assertTrue(
                "model asset present",
                screen.waitForNoText(R.string.camera_scan_object_model_missing, timeoutMs = 1_000)
            )
            assertTrue(
                "OpenCV available",
                screen.waitForNoText(R.string.camera_scan_object_engine_missing, timeoutMs = 1_000)
            )
            assertTrue(
                "inference healthy",
                screen.waitForNoText(R.string.camera_scan_object_error, timeoutMs = 1_000)
            )
        }
    }
    @Test
    fun objectModePauseTogglesTheButtonLabel() {
        withScreen(CameraScanActivity::class.java) { screen ->
            assertTrue("mode toggle", screen.clickTag("btn_mode_object"))
            assertTrue(
                "object status card",
                screen.waitForText(R.string.camera_scan_object_hint, timeoutMs = 120_000)
            )
            assertTrue(screen.clickTag("btn_object_pause"))
            assertTrue(
                "paused label",
                screen.waitForText(R.string.camera_scan_object_resume, timeoutMs = 10_000)
            )
            assertTrue(screen.clickTag("btn_object_pause"))
            assertTrue(
                "running label",
                screen.waitForText(R.string.camera_scan_object_pause, timeoutMs = 10_000)
            )
        }
    }

    @Test
    fun switchingBackToQrRestoresTheScanHint() {
        withScreen(CameraScanActivity::class.java) { screen ->
            assertTrue("mode toggle", screen.clickTag("btn_mode_object"))
            assertTrue(
                "object status card",
                screen.waitForText(R.string.camera_scan_object_hint, timeoutMs = 120_000)
            )
            assertTrue(screen.clickTag("btn_mode_qr"))
            assertTrue(
                "qr hint",
                screen.waitForText(R.string.qr_code_tool_scan_hint, timeoutMs = 30_000)
            )
        }
    }

}