package com.young.ondeviceai.skill.qrcode

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QrCodeDecoderTest {

    @Test
    fun `decodes a rendered qr code back to its payload`() {
        val bitmap = ZxingQrCodeGenerator().encode("https://example.com/hello")

        assertEquals("https://example.com/hello", ZxingQrImageDecoder().decode(bitmap!!))
    }

    @Test
    fun `returns null for an image without a qr code`() {
        val blank = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)

        assertNull(ZxingQrImageDecoder().decode(blank))
    }

    @Test
    fun `sanitizer strips control characters and caps the length`() {
        assertEquals("a b c", sanitizeDecodedQr("a\u0000b\tc\n"))
        assertNull(sanitizeDecodedQr("   "))
        assertNull(sanitizeDecodedQr(null))
        assertEquals(
            MAX_DECODED_QR_CHARS,
            sanitizeDecodedQr("x".repeat(MAX_DECODED_QR_CHARS + 50))?.length,
        )
    }
}
