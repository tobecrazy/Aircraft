package com.young.ondeviceai.skill.qrcode

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import androidx.core.graphics.createBitmap
import java.io.ByteArrayOutputStream

/**
 * Renders a QR code for arbitrary text. Pure and deterministic: the same string
 * always produces the same bitmap, so a chat bubble can rebuild its code from
 * the stored text instead of holding a Bitmap in memory.
 */
interface QrCodeGenerator {
    /** Longest UTF-8 payload accepted. Beyond it the tool returns an error to the model. */
    val maxBytes: Int

    /** Null when [content] is empty, too long, or ZXing cannot encode it. */
    fun encode(content: String): Bitmap?
}

/**
 * Base64 PNG `data:` URI for [content], so a generated code can cross an Intent
 * into another screen without a file. Null when the content cannot be encoded.
 */
fun QrCodeGenerator.pngDataUri(content: String): String? {
    val bitmap = encode(content) ?: return null
    val png = ByteArrayOutputStream().use { out ->
        if (bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) out.toByteArray() else null
    } ?: return null
    return "data:image/png;base64," + Base64.encodeToString(png, Base64.NO_WRAP)
}

/** ZXing with medium error correction; 512 px scans reliably from a phone screen. */
class ZxingQrCodeGenerator(private val sizePx: Int = DEFAULT_SIZE_PX) : QrCodeGenerator {

    override val maxBytes: Int = MAX_BYTES

    override fun encode(content: String): Bitmap? {
        if (content.isEmpty() || content.toByteArray(Charsets.UTF_8).size > maxBytes) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                // One module of quiet zone keeps the code readable inside a bubble.
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val row = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[row + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            createBitmap(sizePx, sizePx).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        }.getOrNull()
    }

    companion object {
        const val DEFAULT_SIZE_PX = 512

        /**
         * Well below the QR v40 / ECC-M ceiling (~2331 bytes). A dense code at
         * this size stops being scannable from a screen, and a chat link that
         * long is usually a mistake, so failing early is the better outcome.
         */
        const val MAX_BYTES = 900
    }
}
