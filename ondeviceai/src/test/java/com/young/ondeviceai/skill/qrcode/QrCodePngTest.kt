package com.young.ondeviceai.skill.qrcode

import android.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The data-URI form handed to the host's image-details screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QrCodePngTest {

    @Test
    fun `encodes the code as a png data uri`() {
        val uri = ZxingQrCodeGenerator().pngDataUri("https://example.com")

        assertNotNull(uri)
        val value = requireNotNull(uri)
        assertTrue(value.startsWith("data:image/png;base64,"))
        val png = Base64.decode(value.substringAfter(','), Base64.DEFAULT)
        // PNG signature, so the other screen decodes it as an image and not as text.
        assertEquals(0x89, png[0].toInt() and 0xFF)
        assertEquals(0x50, png[1].toInt() and 0xFF)
        assertEquals(0x4E, png[2].toInt() and 0xFF)
        assertEquals(0x47, png[3].toInt() and 0xFF)
    }

    @Test
    fun `returns null when the content cannot be encoded`() {
        assertNull(ZxingQrCodeGenerator().pngDataUri(""))
    }
}
