package com.young.developtools.utils

import android.graphics.Bitmap
import android.graphics.Color
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.roundToInt

/**
 * Preprocessing for a rectified ID card before Chinese OCR.
 *
 * The portrait side is printed on a light blue guilloche pattern. In
 * max(R, G, B) - the HSV value channel - that pattern and the red seal read as
 * bright card face while the black glyphs stay dark in every channel. Dividing
 * the channel by its local maximum envelope flattens the pattern and the room
 * lighting without touching the text, which is why the full-card pass reads the
 * name, address and number far more often than it does on the raw frame.
 *
 * Everything is sized for [CARD_WIDTH] x [CARD_HEIGHT]; the caller rectifies
 * the still to that size first. OpenCV does the heavy filters and a pure-Kotlin
 * path covers devices whose native library failed to load.
 */
internal object IdCardPreprocessor {

    /** ISO/IEC 7810 ID-1 card at 300 dpi: 85.6 x 54 mm. */
    const val CARD_WIDTH = 1011
    const val CARD_HEIGHT = 638

    // Closing kernel wide enough to swallow the stroke width (5-8 px at 300 dpi)
    // yet narrow enough to keep the card's printed pattern in the background.
    private const val CLOSE_KERNEL = 25
    private const val BACKGROUND_RADIUS = 26
    private const val SHARPEN_AMOUNT = 0.5
    private const val BINARY_WINDOW = 41
    private const val BINARY_BIAS = 12

    // The number is printed along the bottom of the portrait side, below the
    // address and above the lower card edge.
    private const val NUMBER_BAND_TOP = 0.70f
    private const val NUMBER_BAND_BOTTOM = 0.99f
    // Enlarged because the digits are the smallest field on the card (~27 px at
    // 300 dpi); a dedicated pass then reads them even when the full card fails.
    private const val NUMBER_BAND_MIN_WIDTH = 1400

    /**
     * Grayscale variants for the recognizer, most promising first: the
     * destriped card, then its binary copy. The caller owns and recycles every
     * result. The raw card is not included; it is already in the caller's hand.
     */
    fun variants(card: Bitmap): List<Bitmap> {
        val flat = destripe(card)
        // A failed binary copy must not cost the caller the destriped card.
        return listOfNotNull(flat, runCatching { binarize(flat) }.getOrNull())
    }

    /**
     * The band holding the ID number, enlarged and destriped, then its binary
     * copy. Caller owns both. Coordinates are relative to [card], so a card
     * that was read at 180 degrees must be rotated before calling this.
     */
    fun numberBand(card: Bitmap): List<Bitmap> {
        val top = (card.height * NUMBER_BAND_TOP).roundToInt().coerceIn(0, card.height - 2)
        val bottom = (card.height * NUMBER_BAND_BOTTOM).roundToInt().coerceIn(top + 1, card.height)
        val crop = Bitmap.createBitmap(card, 0, top, card.width, bottom - top)
        val band = if (crop.width < NUMBER_BAND_MIN_WIDTH) {
            val height = (crop.height * NUMBER_BAND_MIN_WIDTH.toFloat() / crop.width)
                .roundToInt()
                .coerceAtLeast(1)
            Bitmap.createScaledBitmap(crop, NUMBER_BAND_MIN_WIDTH, height, true)
                .also { if (it !== crop) crop.recycle() }
        } else {
            crop
        }
        try {
            return variants(band)
        } finally {
            if (!band.isRecycled) band.recycle()
        }
    }

    /** Value-channel card flattening: bright card face, dark strokes. */
    private fun destripe(source: Bitmap): Bitmap =
        if (OpenCvSupport.isAvailable()) {
            runCatching { openCvDestripe(source) }.getOrNull() ?: kotlinDestripe(source)
        } else {
            kotlinDestripe(source)
        }

    private fun binarize(source: Bitmap): Bitmap {
        if (OpenCvSupport.isAvailable()) {
            runCatching { openCvBinarize(source) }.getOrNull()?.let { return it }
        }
        return kotlinBinarize(source)
    }

    private fun openCvDestripe(source: Bitmap): Bitmap {
        val rgba = Mat()
        val rgb = Mat()
        val channels = ArrayList<Mat>(3)
        val value = Mat()
        val background = Mat()
        val flat = Mat()
        val blurred = Mat()
        val sharpened = Mat()
        val kernel = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size(CLOSE_KERNEL.toDouble(), CLOSE_KERNEL.toDouble()),
        )
        try {
            Utils.bitmapToMat(source, rgba)
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            Core.split(rgb, channels)
            Core.max(channels[0], channels[1], value)
            Core.max(value, channels[2], value)
            Imgproc.morphologyEx(value, background, Imgproc.MORPH_CLOSE, kernel)
            // Never divide by zero on a fully black frame.
            Core.add(background, Scalar(1.0), background)
            Core.divide(value, background, flat, 255.0)
            Core.normalize(flat, flat, 0.0, 255.0, Core.NORM_MINMAX)
            Imgproc.GaussianBlur(flat, blurred, Size(0.0, 0.0), 2.0)
            Core.addWeighted(
                flat,
                1.0 + SHARPEN_AMOUNT,
                blurred,
                -SHARPEN_AMOUNT,
                0.0,
                sharpened,
            )
            return sharpened.toBitmap()
        } finally {
            rgba.release()
            rgb.release()
            channels.forEach { it.release() }
            value.release()
            background.release()
            flat.release()
            blurred.release()
            sharpened.release()
            kernel.release()
        }
    }

    private fun openCvBinarize(source: Bitmap): Bitmap {
        val rgba = Mat()
        val gray = Mat()
        val binary = Mat()
        try {
            Utils.bitmapToMat(source, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.adaptiveThreshold(
                gray,
                binary,
                255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY,
                BINARY_WINDOW,
                BINARY_BIAS.toDouble(),
            )
            return binary.toBitmap()
        } finally {
            rgba.release()
            gray.release()
            binary.release()
        }
    }

    /**
     * Pure-Kotlin counterpart of [openCvDestripe]. The background is a box blur
     * of the value channel rather than a morphological close: the strokes are a
     * small share of a 53 px window, so the residual darkening they leave only
     * softens the division slightly.
     */
    private fun kotlinDestripe(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val value = IntArray(pixels.size) { index ->
            val color = pixels[index]
            maxOf(Color.red(color), Color.green(color), Color.blue(color))
        }
        val background = boxBlur(value, width, height, BACKGROUND_RADIUS)
        val output = IntArray(value.size)
        for (index in output.indices) {
            val level = (value[index] * 255L / background[index].coerceAtLeast(1))
                .toInt()
                .coerceIn(0, 255)
            output[index] = Color.rgb(level, level, level)
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(output, 0, width, 0, 0, width, height)
        }
    }

    private fun kotlinBinarize(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val gray = IntArray(pixels.size) { Color.red(pixels[it]) }
        return ImagePreprocessor.adaptiveThresholdGray(
            gray = gray,
            width = width,
            height = height,
            radius = BINARY_WINDOW / 2,
            bias = BINARY_BIAS,
        )
    }

    /** Clamped box blur over a grayscale buffer, as an integral-image sum. */
    private fun boxBlur(gray: IntArray, width: Int, height: Int, radius: Int): IntArray {
        val stride = width + 1
        val integral = LongArray((width + 1) * (height + 1))
        for (y in 0 until height) {
            var rowSum = 0L
            for (x in 0 until width) {
                rowSum += gray[y * width + x]
                integral[(y + 1) * stride + x + 1] = integral[y * stride + x + 1] + rowSum
            }
        }
        val output = IntArray(gray.size)
        for (y in 0 until height) {
            val top = (y - radius).coerceAtLeast(0)
            val bottom = (y + radius + 1).coerceAtMost(height)
            for (x in 0 until width) {
                val left = (x - radius).coerceAtLeast(0)
                val right = (x + radius + 1).coerceAtMost(width)
                val sum = integral[bottom * stride + right] - integral[top * stride + right] -
                    integral[bottom * stride + left] + integral[top * stride + left]
                output[y * width + x] = (sum / ((right - left) * (bottom - top))).toInt()
            }
        }
        return output
    }

    private fun Mat.toBitmap(): Bitmap {
        val bitmap = Bitmap.createBitmap(cols(), rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(this, bitmap)
        return bitmap
    }
}
