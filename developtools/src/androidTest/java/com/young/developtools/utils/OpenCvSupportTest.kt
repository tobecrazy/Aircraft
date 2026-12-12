package com.young.developtools.utils

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

/**
 * Device-side check for the number-line variants.
 *
 * The Robolectric suite can only exercise the Kotlin fallback — the native
 * library never loads in a JVM test — so this asserts on real hardware that the
 * packaged OpenCV build initialises and that its filters separate an embossed
 * stroke from both a dark card face and a bright printed graphic. The test APK
 * bundles every ABI the OpenCV AAR ships, so the native build must load here.
 */
@RunWith(AndroidJUnit4::class)
class OpenCvSupportTest {

    @Test
    fun edgeDetectionFindsACardTheColourMaskMisses() {
        // Card face 10 grey levels off the table: only its outline separates it.
        val corners = floatArrayOf(190f, 160f, 610f, 140f, 630f, 420f, 170f, 440f)
        val photo = outlinedCardPhoto(corners)

        val quad = ImagePreprocessor.detectCardQuad(photo)

        if (!OpenCvSupport.isAvailable()) {
            // The colour mask alone cannot see this card.
            assertNull(quad)
            return
        }
        checkNotNull(quad)
        val found = quad.points()
        for (index in corners.indices) {
            assertEquals("corner coordinate $index", corners[index], found[index], EDGE_CORNER_TOLERANCE)
        }
        photo.recycle()
    }

    @Test
    fun edgeDetectionIgnoresARectangleAwayFromTheCentre() {
        val photo = outlinedCardPhoto(floatArrayOf(20f, 150f, 330f, 150f, 330f, 345f, 20f, 345f))

        assertNull(ImagePreprocessor.detectCardQuad(photo))
        photo.recycle()
    }

    @Test
    fun numberLineVariantsSeparateStrokesOnDevice() {
        val card = embossedBlueCard()
        val flattened = ImagePreprocessor.prepareBankCardNumberLineForOcr(card, maxLongSide = 2048)
        val binary = checkNotNull(
            ImagePreprocessor.prepareBankCardNumberLineAdaptiveForOcr(card, maxLongSide = 2048)
        )

        // The tight crop is enlarged up to the cap and never past it.
        assertEquals(2048, flattened.width)
        assertEquals(2048, binary.width)

        val scale = flattened.width.toFloat() / card.width
        val lineTop = (card.height * LINE_TOP_RATIO).roundToInt()
        val strokeRow = (((STROKE_TOP + STROKE_BOTTOM) / 2f - lineTop) * scale).toInt()
        val onCardFace = ((STROKE_ON_FACE + 1.5f) * scale).toInt()
        val onGraphic = ((STROKE_ON_GRAPHIC + 1.5f) * scale).toInt()

        // The stroke over the blue face is brighter than the flattened mid-grey, the
        // one over the printed graphic darker; both must clear it by a wide margin.
        assertTrue(luminance(flattened.getPixel(onCardFace, strokeRow)) >= 128 + 40)
        assertTrue(luminance(flattened.getPixel(onGraphic, strokeRow)) <= 128 - 20)
        assertEquals(Color.BLACK, binary.getPixel(onCardFace, strokeRow))
        assertEquals(Color.BLACK, binary.getPixel(onGraphic, strokeRow))
        assertEquals(Color.WHITE, binary.getPixel((20 * scale).toInt(), strokeRow))

        // The OpenCV AAR packages arm64-v8a, armeabi-v7a, x86 and x86_64 and the
        // test APK keeps all four, so the native filters load on every ABI this
        // suite runs on. The pure-Kotlin fallback is covered by the Robolectric
        // unit tests, which cannot load a native library at all.
        assertTrue(
            "packaged OpenCV library did not initialise",
            OpenCvSupport.isAvailable()
        )

        card.recycle()
        flattened.recycle()
        binary.recycle()
    }

    @Test
    fun shadowVariantsKeepReliefAndDropArtworkEdges() {
        // Blue face with white printed artwork on the right half: a step edge at
        // x = 400. A thin dark relief shadow sits on each side of the edge.
        val strip = Bitmap.createBitmap(800, 200, Bitmap.Config.ARGB_8888)
        strip.eraseColor(CARD_FACE)
        for (y in 0 until 200) for (x in 400 until 800) strip.setPixel(x, y, Color.WHITE)
        for (y in 40..160) for (x in listOf(200, 201, 202, 203, 600, 601, 602, 603)) {
            strip.setPixel(x, y, Color.rgb(20, 30, 40))
        }

        val variants = ImagePreprocessor.embossedShadowVariants(strip)
        if (!OpenCvSupport.isAvailable()) {
            assertTrue(variants.isEmpty())
            strip.recycle()
            return
        }
        val ink = ImagePreprocessor.glyphInkMap(variants[2])

        // Both shadows stay dark whatever is printed behind them; the step edge does not.
        assertTrue(ink.inkAt(201.5f, 2f) > 100f)
        assertTrue(ink.inkAt(601.5f, 2f) > 100f)
        assertTrue(ink.inkAt(400f, 6f) < 30f)
        strip.recycle()
        variants.forEach(Bitmap::recycle)
    }

    /**
     * A card whose lower half is within the mask distance of the desk: on device
     * the colour mask is OpenCV's contour path, and it stops at the card's own
     * sky/ocean boundary. The crop must still cover the whole card, because it
     * is rebuilt from the localized width and ID-1's aspect.
     */
    @Test
    fun cropCoversTheWholeCardWhenTheMaskLosesItsDarkHalf() {
        val photo = splitToneCard()
        val quad = checkNotNull(ImagePreprocessor.detectCardQuad(photo)) { "no card localized" }
        val trace = ImagePreprocessor.lastDetectionTrace

        // The detected blob is the upper part only; the completed quad reaches
        // the card's bottom edge (150 + 265) and keeps ID-1's aspect.
        assertEquals("quad aspect ($trace)", 1.586f, quad.aspect(), 0.08f)
        assertEquals("quad bottom ($trace)", 412f, quad.bottomLeft.y, 14f)

        val region = checkNotNull(ImagePreprocessor.rectifyStillCard(photo, maxLongSide = 1600))
        val crop = region.bitmap
        val row = (crop.height * 0.75f).toInt()
        val level = luminance(crop.getPixel(crop.width / 2, row))
        assertTrue("number row lost, level=$level trace=$trace", level > 150)

        crop.recycle()
        photo.recycle()
    }

    /**
     * A light blue card whose navy lower half is within the mask distance of the
     * dark desk, with the number row inside that navy half.
     */
    private fun splitToneCard(): Bitmap {
        val photo = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        photo.eraseColor(Color.rgb(20, 20, 24))
        val card = Bitmap.createBitmap(420, 265, Bitmap.Config.ARGB_8888)
        Canvas(card).apply {
            drawRect(0f, 0f, 420f, 170f, Paint().apply { color = Color.rgb(121, 191, 220) })
            drawRect(0f, 170f, 420f, 265f, Paint().apply { color = Color.rgb(10, 25, 45) })
            drawRect(120f, 80f, 300f, 160f, Paint().apply { color = Color.rgb(214, 220, 224) })
            drawRect(40f, 185f, 380f, 210f, Paint().apply { color = Color.rgb(210, 210, 210) })
        }
        Canvas(photo).drawBitmap(card, 170f, 150f, Paint(Paint.FILTER_BITMAP_FLAG))
        card.recycle()
        return photo
    }

    /**
     * Blue card with a small gold chip, a printed light graphic over the right
     * third, and narrow embossed strokes crossing both.
     */
    private fun embossedBlueCard(): Bitmap {
        val card = Bitmap.createBitmap(400, 260, Bitmap.Config.ARGB_8888)
        card.eraseColor(CARD_FACE)
        for (y in 30..39) for (x in 340..354) card.setPixel(x, y, Color.rgb(220, 180, 80))
        for (y in 0 until 260) for (x in 260 until 400) card.setPixel(x, y, CARD_GRAPHIC)
        for (y in STROKE_TOP..STROKE_BOTTOM) for (x in STROKE_ON_FACE until STROKE_ON_FACE + 3) {
            card.setPixel(x, y, STROKE_OVER_FACE)
        }
        for (y in STROKE_TOP..STROKE_BOTTOM) for (x in STROKE_ON_GRAPHIC until STROKE_ON_GRAPHIC + 3) {
            card.setPixel(x, y, STROKE_OVER_GRAPHIC)
        }
        return card
    }

    /** An 800x600 table photo with a faint card whose 3 px dark outline joins [corners]. */
    private fun outlinedCardPhoto(corners: FloatArray): Bitmap {
        val photo = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        photo.eraseColor(Color.rgb(128, 128, 128))
        val outline = Path().apply {
            moveTo(corners[0], corners[1])
            lineTo(corners[2], corners[3])
            lineTo(corners[4], corners[5])
            lineTo(corners[6], corners[7])
            close()
        }
        val canvas = Canvas(photo)
        canvas.drawPath(outline, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(138, 138, 138) })
        canvas.drawPath(
            outline,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(40, 40, 40)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
        )
        return photo
    }

    private fun luminance(pixel: Int): Int =
        (0.2126f * Color.red(pixel) + 0.7152f * Color.green(pixel) +
            0.0722f * Color.blue(pixel)).roundToInt()

    private companion object {
        val CARD_FACE = Color.rgb(45, 125, 190)
        val CARD_GRAPHIC = Color.rgb(185, 215, 232)
        val STROKE_OVER_FACE = Color.rgb(150, 180, 200)
        val STROKE_OVER_GRAPHIC = Color.rgb(160, 190, 210)
        const val STROKE_ON_FACE = 80
        const val STROKE_ON_GRAPHIC = 320
        const val STROKE_TOP = 120
        const val STROKE_BOTTOM = 140
        // Mirrors ImagePreprocessor.NUMBER_LINE_ROW's top edge.
        const val LINE_TOP_RATIO = 0.44f
        // Detection runs at 480 px, so a corner lands within a few source pixels.
        const val EDGE_CORNER_TOLERANCE = 10f
    }
}
