package com.young.developtools.utils

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import kotlin.math.roundToInt

/**
 * Bank-card marks found on a rectified, landscape card: the UnionPay logo
 * (three slanted bands, red, blue and teal, carried by UnionPay cards across
 * mainland China, Hong Kong, Macao and Taiwan) and the gold EMV chip.
 * Rectangles are fractions of the card. Geometry only: no text is read.
 */
internal data class CardMarks(
    val unionPay: RectF?,
    /** Red band left of the teal one, as printed; null when no logo was found. */
    val unionPayUpright: Boolean?,
    val chip: RectF?,
) {
    val found: Boolean
        get() = unionPay != null || chip != null

    /**
     * 0 or 180 degrees to turn the card upright, read from its marks: the logo
     * bands run red to teal left to right, and the chip sits on the left of the
     * card's front. Null when no mark says.
     */
    val uprightRotation: Float?
        get() = when {
            unionPayUpright != null -> if (unionPayUpright) 0f else 180f
            chip != null -> if (chip.centerX() < 0.5f) 0f else 180f
            else -> null
        }

    /** Redacted trace form: positions only. */
    fun trace(): String {
        fun RectF.short() = "%.2f,%.2f".format(java.util.Locale.ROOT, centerX(), centerY())
        val logo = unionPay?.let { "up@${it.short()}${if (unionPayUpright == true) "" else "/flip"}" } ?: "up-"
        val chipText = chip?.let { "chip@${it.short()}" } ?: "chip-"
        return "$logo $chipText"
    }
}

/**
 * Finds [CardMarks] and measures sharpness on rectified card crops. Pure pixel
 * work on a small copy, cheap enough for every live frame.
 */
internal object CardMarkDetector {

    // Marks are searched on a card this wide; the logo is then ~40-60 px across.
    private const val MARK_WIDTH = 240
    // Sharpness is compared at one fixed card width so frames and stills agree.
    internal const val SHARPNESS_WIDTH = 480

    private const val NONE = 0
    private const val RED = 1
    private const val BLUE = 2
    private const val TEAL = 3
    private const val GOLD = 4

    // UnionPay logo: about 1.6:1, 16-26% of the card width.
    private val LOGO_WIDTHS = floatArrayOf(0.16f, 0.20f, 0.25f)
    private const val LOGO_ASPECT = 1.6f
    // Each band covers part of the window once the white lettering is removed.
    private const val MIN_BAND_SHARE = 0.07f
    private const val MIN_LOGO_COLOUR = 0.40f

    // ISO 7816 contact chip: ~11.8 x 10 mm on an 85.6 x 54 mm card.
    private val CHIP_SCALES = floatArrayOf(0.8f, 1f, 1.25f)
    private const val CHIP_WIDTH = 0.14f
    private const val CHIP_HEIGHT = 0.185f
    private const val MIN_CHIP_GOLD = 0.5f
    // The ring around a chip is card face, not gold: a gold card face is not a chip.
    private const val MAX_CHIP_RING_GOLD = 0.25f
    private const val CHIP_RING_SCALE = 1.8f

    private const val SEARCH_STEP = 3

    /** Marks on [card], a rectified landscape crop (any size). */
    fun find(card: Bitmap): CardMarks {
        val small = scaledToWidth(card, MARK_WIDTH)
        try {
            val width = small.width
            val height = small.height
            val pixels = IntArray(width * height)
            small.getPixels(pixels, 0, width, 0, 0, width, height)
            val classes = IntArray(pixels.size) { classify(pixels[it]) }
            val counts = Array(GOLD + 1) { colour -> integral(classes, width, height) { it == colour } }
            val xSums = Array(GOLD + 1) { colour ->
                integralWeighted(classes, width, height, colour)
            }
            val logo = findLogo(counts, xSums, width, height)
            val chip = findChip(counts[GOLD], width, height)
            return CardMarks(
                unionPay = logo?.first,
                unionPayUpright = logo?.second,
                chip = chip,
            )
        } finally {
            if (small !== card) small.recycle()
        }
    }

    /**
     * Variance of the Laplacian of the card's grey levels at
     * [SHARPNESS_WIDTH]: high when glyph and logo edges are crisp, low when
     * defocus or motion smeared them. Only comparable between crops of the
     * same card, which is how it is used.
     */
    fun sharpness(card: Bitmap): Float {
        val scaled = scaledToWidth(card, SHARPNESS_WIDTH)
        try {
            val width = scaled.width
            val height = scaled.height
            if (width < 3 || height < 3) return 0f
            val pixels = IntArray(width * height)
            scaled.getPixels(pixels, 0, width, 0, 0, width, height)
            val grey = FloatArray(pixels.size) {
                val c = pixels[it]
                0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
            }
            var sum = 0.0
            var sumSq = 0.0
            var n = 0
            for (y in 1 until height - 1) {
                for (x in 1 until width - 1) {
                    val i = y * width + x
                    val laplacian = 4 * grey[i] - grey[i - 1] - grey[i + 1] - grey[i - width] - grey[i + width]
                    sum += laplacian
                    sumSq += laplacian * laplacian
                    n++
                }
            }
            val mean = sum / n
            return (sumSq / n - mean * mean).toFloat()
        } finally {
            if (scaled !== card) scaled.recycle()
        }
    }

    private fun classify(colour: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(colour, hsv)
        val (hue, saturation, value) = Triple(hsv[0], hsv[1], hsv[2])
        return when {
            saturation >= 0.5f && value >= 0.35f && (hue <= 15f || hue >= 340f) -> RED
            saturation >= 0.45f && value in 0.15f..0.8f && hue in 195f..235f -> BLUE
            saturation >= 0.4f && value in 0.2f..0.85f && hue in 165f..195f -> TEAL
            saturation in 0.2f..0.8f && value >= 0.45f && hue in 28f..55f -> GOLD
            else -> NONE
        }
    }

    /** Best window holding all three logo bands; the Boolean is "red left of teal". */
    private fun findLogo(
        counts: Array<IntArray>,
        xSums: Array<LongArray>,
        width: Int,
        height: Int,
    ): Pair<RectF, Boolean>? {
        var best: Pair<RectF, Boolean>? = null
        var bestScore = 0f
        for (fraction in LOGO_WIDTHS) {
            val windowWidth = (width * fraction).roundToInt()
            val windowHeight = (windowWidth / LOGO_ASPECT).roundToInt()
            if (windowWidth < 6 || windowHeight < 4 || windowWidth >= width || windowHeight >= height) continue
            val area = (windowWidth * windowHeight).toFloat()
            var y = 0
            while (y + windowHeight <= height) {
                var x = 0
                while (x + windowWidth <= width) {
                    val red = sum(counts[RED], width, x, y, windowWidth, windowHeight) / area
                    val blue = sum(counts[BLUE], width, x, y, windowWidth, windowHeight) / area
                    val teal = sum(counts[TEAL], width, x, y, windowWidth, windowHeight) / area
                    val score = minOf(red, blue, teal)
                    if (score >= MIN_BAND_SHARE && red + blue + teal >= MIN_LOGO_COLOUR && score > bestScore) {
                        val redX = sumLong(xSums[RED], width, x, y, windowWidth, windowHeight) / (red * area)
                        val tealX = sumLong(xSums[TEAL], width, x, y, windowWidth, windowHeight) / (teal * area)
                        bestScore = score
                        best = RectF(
                            x.toFloat() / width,
                            y.toFloat() / height,
                            (x + windowWidth).toFloat() / width,
                            (y + windowHeight).toFloat() / height,
                        ) to (redX < tealX)
                    }
                    x += SEARCH_STEP
                }
                y += SEARCH_STEP
            }
        }
        return best
    }

    /** Best gold window whose surroundings are not gold too. */
    private fun findChip(gold: IntArray, width: Int, height: Int): RectF? {
        var best: RectF? = null
        var bestShare = 0f
        for (scale in CHIP_SCALES) {
            val windowWidth = (width * CHIP_WIDTH * scale).roundToInt()
            val windowHeight = (height * CHIP_HEIGHT * scale).roundToInt()
            if (windowWidth < 4 || windowHeight < 4) continue
            val ringWidth = (windowWidth * CHIP_RING_SCALE).roundToInt()
            val ringHeight = (windowHeight * CHIP_RING_SCALE).roundToInt()
            var y = 0
            while (y + windowHeight <= height) {
                var x = 0
                while (x + windowWidth <= width) {
                    val inner = sum(gold, width, x, y, windowWidth, windowHeight)
                    val share = inner / (windowWidth * windowHeight).toFloat()
                    if (share >= MIN_CHIP_GOLD && share > bestShare) {
                        val ringX = (x - (ringWidth - windowWidth) / 2).coerceIn(0, width - ringWidth.coerceAtMost(width))
                        val ringY = (y - (ringHeight - windowHeight) / 2).coerceIn(0, height - ringHeight.coerceAtMost(height))
                        val outerWidth = ringWidth.coerceAtMost(width)
                        val outerHeight = ringHeight.coerceAtMost(height)
                        val outer = sum(gold, width, ringX, ringY, outerWidth, outerHeight)
                        val ringArea = (outerWidth * outerHeight - windowWidth * windowHeight).coerceAtLeast(1)
                        val ringShare = (outer - inner).coerceAtLeast(0f) / ringArea
                        if (ringShare <= MAX_CHIP_RING_GOLD) {
                            bestShare = share
                            best = RectF(
                                x.toFloat() / width,
                                y.toFloat() / height,
                                (x + windowWidth).toFloat() / width,
                                (y + windowHeight).toFloat() / height,
                            )
                        }
                    }
                    x += SEARCH_STEP
                }
                y += SEARCH_STEP
            }
        }
        return best
    }

    /** Summed-area table, one row and column larger than the image. */
    private inline fun integral(classes: IntArray, width: Int, height: Int, test: (Int) -> Boolean): IntArray {
        val table = IntArray((width + 1) * (height + 1))
        for (y in 0 until height) {
            var row = 0
            for (x in 0 until width) {
                if (test(classes[y * width + x])) row++
                table[(y + 1) * (width + 1) + x + 1] = table[y * (width + 1) + x + 1] + row
            }
        }
        return table
    }

    /** Summed-area table of x for pixels of [colour], for band centroids. */
    private fun integralWeighted(classes: IntArray, width: Int, height: Int, colour: Int): LongArray {
        val table = LongArray((width + 1) * (height + 1))
        for (y in 0 until height) {
            var row = 0L
            for (x in 0 until width) {
                if (classes[y * width + x] == colour) row += x
                table[(y + 1) * (width + 1) + x + 1] = table[y * (width + 1) + x + 1] + row
            }
        }
        return table
    }

    private fun sum(table: IntArray, width: Int, x: Int, y: Int, w: Int, h: Int): Float {
        val stride = width + 1
        return (table[(y + h) * stride + x + w] - table[y * stride + x + w] -
            table[(y + h) * stride + x] + table[y * stride + x]).toFloat()
    }

    private fun sumLong(table: LongArray, width: Int, x: Int, y: Int, w: Int, h: Int): Float {
        val stride = width + 1
        return (table[(y + h) * stride + x + w] - table[y * stride + x + w] -
            table[(y + h) * stride + x] + table[y * stride + x]).toFloat()
    }

    private fun scaledToWidth(card: Bitmap, targetWidth: Int): Bitmap {
        if (card.width == targetWidth) return card
        val height = (card.height * targetWidth.toFloat() / card.width).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(card, targetWidth, height, true)
    }
}
