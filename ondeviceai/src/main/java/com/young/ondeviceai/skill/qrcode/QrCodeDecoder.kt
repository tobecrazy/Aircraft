package com.young.ondeviceai.skill.qrcode

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

/**
 * Decodes a QR code from an image entirely on device. The result is plain text
 * only: nothing here opens links, launches intents, or acts on the payload.
 */
fun interface QrImageDecoder {
    /** Raw payload, or null when the image holds no readable QR code. */
    fun decode(bitmap: Bitmap): String?
}

/** ZXing QR-only decoder with inverted and histogram fallbacks for hard images. */
class ZxingQrImageDecoder : QrImageDecoder {

    override fun decode(bitmap: Bitmap): String? {
        if (bitmap.width <= 0 || bitmap.height <= 0) return null
        val hints = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.CHARACTER_SET to "UTF-8",
            DecodeHintType.TRY_HARDER to true,
        )
        // Two candidates and two binarizers at most: every attachment pays this
        // cost, so a non-QR photo must stay quick instead of trying many crops.
        val scaled = scaleDown(bitmap, MAX_DECODE_SIDE)
        return tryDecode(bitmap, hints) ?: if (scaled !== bitmap) tryDecode(scaled, hints) else null
    }

    private fun tryDecode(bitmap: Bitmap, hints: Map<DecodeHintType, Any>): String? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val candidates = listOf(
            HybridBinarizer(source),
            HybridBinarizer(source.invert()),
        )
        for (binarizer in candidates) {
            val text = runCatching {
                MultiFormatReader().decode(BinaryBitmap(binarizer), hints).text
            }.getOrNull()
            if (!text.isNullOrEmpty()) return text
        }
        return null
    }

    private fun scaleDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / maxOf(width, height)
        return Bitmap.createScaledBitmap(
            bitmap,
            (width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(1),
            true,
        )
    }

    private companion object {
        // The chat attachment is capped at 1024 px; larger inputs only cost time.
        const val MAX_DECODE_SIDE = 800
    }
}

/**
 * Normalizes decoded payload text before it is shown or handed to the model:
 * control characters become spaces and the length is capped. Returns null for
 * blank content.
 */
internal fun sanitizeDecodedQr(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val cleaned = buildString(raw.length) {
        for (ch in raw) {
            when {
                ch == '\n' || ch == '\t' -> append(' ')
                ch.code < 0x20 || ch.code == 0x7F -> append(' ')
                else -> append(ch)
            }
        }
    }.trim()
    if (cleaned.isEmpty()) return null
    return cleaned.take(MAX_DECODED_QR_CHARS)
}

/** Cap keeps the prompt small even for a dense payload. */
internal const val MAX_DECODED_QR_CHARS = 1000
