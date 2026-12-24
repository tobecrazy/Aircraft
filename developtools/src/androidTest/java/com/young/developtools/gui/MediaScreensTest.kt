package com.young.developtools.gui

import com.young.foundation.R as FoundationR

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.young.developtools.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Connected screen tests for the media, sensor and document tool pages. None of
 * these request a runtime permission on entry, so each page renders its own
 * permission or empty state without a system dialog on top.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class MediaScreensTest {

    @Test
    fun cameraScanScreenRenders() {
        withScreen(CameraScanActivity::class.java) { screen ->
            assertTrue("live scan title", screen.waitForText(FoundationR.string.camera_scan_title))
        }
    }

    @Test
    fun cardScanScreenRenders() {
        withScreen(CardScanActivity::class.java) { screen ->
            assertTrue("card scan title", screen.waitForText(FoundationR.string.card_scan_title))
            assertTrue("card scan pick image", screen.waitForText(FoundationR.string.card_scan_pick_image))
        }
    }

    @Test
    fun qrCodeToolScreenRenders() {
        withScreen(QRCodeToolActivity::class.java) { screen ->
            assertTrue("qr tool title", screen.waitForText(FoundationR.string.qr_code_tool_title))
        }
    }

    @Test
    fun flashlightScreenRenders() {
        withScreen(FlashlightActivity::class.java) { screen ->
            assertTrue("flashlight title", screen.waitForText(FoundationR.string.flashlight_title))
        }
    }

    @Test
    fun pdfReaderScreenShowsEmptyState() {
        withScreen(PdfReaderActivity::class.java) { screen ->
            // No document is attached, so the reader must land on its picker hint.
            assertTrue("pdf empty hint", screen.waitForText(FoundationR.string.pdf_reader_empty_hint))
        }
    }

    @Test
    fun pdfReaderShowsOpenAction() {
        withScreen(PdfReaderActivity::class.java) { screen ->
            assertTrue("pdf empty hint", screen.waitForText(FoundationR.string.pdf_reader_empty_hint))
            // The empty state must still offer the picker instead of dead-ending.
            assertTrue("pdf picker action", screen.waitForText(FoundationR.string.pdf_reader_choose_file))
        }
    }

    @Test
    fun deviceInfoShowsCpuAndMemorySections() {
        withScreen(DeviceInfoActivity::class.java) { screen ->
            assertTrue("device info title", screen.waitForText(FoundationR.string.title_activity_device_info))
            assertTrue("cpu section", screen.waitForText(FoundationR.string.device_info_cpu))
            assertTrue("memory section", screen.waitForText(FoundationR.string.device_info_memory))
        }
    }

    @Test
    fun deviceInfoShowsSystemSection() {
        withScreen(DeviceInfoActivity::class.java) { screen ->
            assertTrue("system section", screen.waitForText(FoundationR.string.device_info_section_system))
            assertTrue("battery row", screen.waitForText(FoundationR.string.device_info_battery))
        }
    }

    @Test
    fun richTextEditorScreenRenders() {
        withScreen(RichTextEditorActivity::class.java) { screen ->
            assertTrue("rich text title", screen.waitForText(FoundationR.string.rich_text_editor_title))
        }
    }

    @Test
    fun richTextEditorLoadsExampleJson() {
        withScreen(RichTextEditorActivity::class.java) { screen ->
            assertTrue("example action must be clickable", screen.clickTag("btn_load_example_json"))
            // The confirmation is a Snackbar, i.e. plain View chrome rather than Compose.
            assertTrue("example load confirmation", screen.waitForViewText(FoundationR.string.rich_text_example_json_loaded))
        }
    }

    @Test
    fun deviceInfoScreenRenders() {
        withScreen(DeviceInfoActivity::class.java) { screen ->
            assertTrue("device info title", screen.waitForText(FoundationR.string.title_activity_device_info))
        }
    }
}
