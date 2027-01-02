package com.young.developtools.utils

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import com.young.developtools.data.OcrLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImagePreprocessorTest {

    @Test
    fun `offset card is localized and rectified to landscape`() {
        val photo = framedCard()

        val quad = ImagePreprocessor.detectCardQuad(photo)
        assertNotNull(quad)
        val region = ImagePreprocessor.localizeCardForOcr(photo, maxLongSide = 2048)

        assertTrue(region.rectified)
        assertTrue(region.bitmap.width > region.bitmap.height)
        assertEquals(
            1.586f,
            region.bitmap.width.toFloat() / region.bitmap.height,
            0.02f,
        )
        region.bitmap.recycle()
        photo.recycle()
    }

    @Test
    fun `sideways card is normalized to landscape`() {
        val photo = framedCard(rotation = 90f)

        val region = ImagePreprocessor.localizeCardForOcr(photo, maxLongSide = 2048)

        assertTrue(region.rectified)
        assertTrue(region.bitmap.width > region.bitmap.height)
        assertEquals(
            1.586f,
            region.bitmap.width.toFloat() / region.bitmap.height,
            0.02f,
        )
        region.bitmap.recycle()
        photo.recycle()
    }

    @Test
    fun `mildly skewed card is rectified`() {
        val photo = framedCard(perspective = true)

        val region = ImagePreprocessor.localizeCardForOcr(photo, maxLongSide = 2048)

        assertTrue(region.rectified)
        assertEquals(
            1.586f,
            region.bitmap.width.toFloat() / region.bitmap.height,
            0.02f,
        )
        region.bitmap.recycle()
        photo.recycle()
    }

    @Test
    fun `photo without a card falls back to the bounded source`() {
        val photo = solidBitmap(Color.rgb(210, 210, 210), width = 300, height = 200)

        val region = ImagePreprocessor.localizeCardForOcr(photo, maxLongSide = 2048)

        assertFalse(region.rectified)
        assertSame(photo, region.bitmap)
        assertNull(region.quad)
        photo.recycle()
    }

    @Test
    fun `a camera still is rectified from full resolution, keeping more card pixels`() {
        val framed = framedCard()
        val still = Bitmap.createScaledBitmap(framed, 3200, 2400, true)
        framed.recycle()

        val fromStill = checkNotNull(ImagePreprocessor.rectifyStillCard(still, maxLongSide = 2048))
        val bounded = ImagePreprocessor.localizeCardForOcr(still, maxLongSide = 2048)

        assertTrue(fromStill.rectified)
        assertNotSame(still, fromStill.bitmap)
        assertEquals(1.586f, fromStill.bitmap.width.toFloat() / fromStill.bitmap.height, 0.02f)
        // Bounding the photo first leaves the card ~1100 px across; the still keeps ~1700.
        assertTrue(fromStill.bitmap.width > bounded.bitmap.width * 1.4f)
        assertTrue(fromStill.bitmap.width <= 2048)
        fromStill.bitmap.recycle()
        if (bounded.bitmap !== still) bounded.bitmap.recycle()
        still.recycle()
    }

    @Test
    fun `a still is cropped to the card and nothing around it`() {
        val photo = framedCard()

        val crop = checkNotNull(ImagePreprocessor.rectifyStillCard(photo, maxLongSide = 1600)).bitmap
        val withMargin = ImagePreprocessor.localizeCardForOcr(photo, maxLongSide = 1600).bitmap

        assertEquals(1.586f, crop.width.toFloat() / crop.height, 0.02f)
        // Edge pixels are card, not table: the face on the left, the graphic on the right.
        val middle = crop.height / 2
        assertTrue(Color.red(crop.getPixel(2, middle)) < 120)
        assertTrue(Color.red(crop.getPixel(crop.width - 3, middle)) < 215)
        // The gallery's OCR rectification keeps a margin of table around the card.
        assertTrue(Color.red(withMargin.getPixel(1, withMargin.height / 2)) > 215)
        crop.recycle()
        withMargin.recycle()
        photo.recycle()
    }

    @Test
    fun `a card running off the frame is not located as a whole card`() {
        val frame = solidBitmap(TABLE, width = 800, height = 600)
        Canvas(frame).drawRect(480f, 170f, 900f, 435f, Paint().apply { color = CARD_FACE })

        assertNull(ImagePreprocessor.detectCardQuad(frame))
        frame.recycle()
    }

    @Test
    fun `vignetting on an empty scene is not taken for a card`() {
        // Bright centre falling off to dark corners, stretched to the frame's
        // aspect: the colour mask sees a card-shaped blob, but it has no edge.
        val frame = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val shader = RadialGradient(
            0f, 0f, 300f,
            Color.rgb(200, 200, 200), Color.rgb(90, 90, 90),
            Shader.TileMode.CLAMP,
        ).apply {
            setLocalMatrix(Matrix().apply { setScale(1.333f, 1f); postTranslate(400f, 300f) })
        }
        Canvas(frame).drawRect(0f, 0f, 800f, 600f, Paint().apply { this.shader = shader })

        assertNull(ImagePreprocessor.detectCardQuad(frame))
        frame.recycle()
    }

    @Test
    fun `result preview is an independent, bounded, upright copy`() {
        val card = solidBitmap(CARD_FACE, width = 1600, height = 1009)
        card.setPixel(0, 0, Color.RED)

        val same = ImagePreprocessor.previewSnapshot(card, 0f, maxLongSide = 2048)
        val bounded = ImagePreprocessor.previewSnapshot(card, 0f)
        val turned = ImagePreprocessor.previewSnapshot(card, 180f, maxLongSide = 2048)
        card.recycle()

        // The scan pipeline recycles its bitmap; the preview must survive that.
        assertNotSame(card, same)
        assertFalse(same.isRecycled)
        assertEquals(Color.RED, same.getPixel(0, 0))
        assertEquals(1024, maxOf(bounded.width, bounded.height))
        assertEquals(1600, turned.width)
        assertEquals(Color.RED, turned.getPixel(turned.width - 1, turned.height - 1))
        listOf(same, bounded, turned).forEach(Bitmap::recycle)
    }

    @Test
    fun `a still without a card is not read as one`() {
        val still = solidBitmap(Color.rgb(210, 210, 210), width = 1600, height = 1200)

        assertNull(ImagePreprocessor.rectifyStillCard(still, maxLongSide = 2048))
        still.recycle()
    }

    @Test
    fun `a still falls back to the live analysis view when its wider edges mislead detection`() {
        // Bands outside the analysis view share the card's colour, so the whole
        // still's border median is the card and full-frame detection gives up.
        val still = solidBitmap(TABLE, width = 1600, height = 1200)
        val paint = Paint().apply { color = CARD_FACE }
        Canvas(still).apply {
            drawRect(0f, 0f, 1600f, 186f, paint)
            drawRect(0f, 1014f, 1600f, 1200f, paint)
            drawRect(420f, 360f, 1180f, 840f, paint)
        }
        assertNull(ImagePreprocessor.detectCardQuad(still))

        val region = checkNotNull(ImagePreprocessor.rectifyStillCard(still, maxLongSide = 2048))

        val quad = checkNotNull(region.quad)
        val expected = floatArrayOf(420f, 360f, 1180f, 360f, 1180f, 840f, 420f, 840f)
        quad.points().forEachIndexed { index, value -> assertEquals(expected[index], value, 20f) }
        assertEquals(1.586f, region.bitmap.width.toFloat() / region.bitmap.height, 0.02f)
        region.bitmap.recycle()
        still.recycle()
    }

    @Test
    fun `a card whose dark half matches the desk is cropped to the whole card`() {
        val photo = splitToneCard()

        // The mask stops at the card's own sky/ocean boundary, so the blob is a
        // clean rectangle over the upper part. The returned quad is rebuilt from
        // that localization: the card's width, plus ID-1's aspect.
        val quad = checkNotNull(ImagePreprocessor.detectCardQuad(photo))
        assertEquals(1.586f, quad.aspect(), 0.08f)
        assertEquals(412f, quad.bottomLeft.y, 14f)

        val region = checkNotNull(ImagePreprocessor.rectifyStillCard(photo, maxLongSide = 1600))
        val crop = region.bitmap
        // The number row sits in the dark half; a crop of the upper blob loses it.
        val row = (crop.height * 0.75f).toInt()
        assertTrue("row colour ${Integer.toHexString(crop.getPixel(crop.width / 2, row))}",
            luminance(crop.getPixel(crop.width / 2, row)) > 150)
        crop.recycle()
        photo.recycle()
    }

    @Test
    fun `number band binary pass isolates local embossed edges`() {
        val source = solidBitmap(Color.rgb(100, 100, 100), width = 96, height = 96)
        for (y in 30..70) for (x in 40..43) source.setPixel(x, y, Color.WHITE)

        val binary = ImagePreprocessor.prepareBankCardNumberBandBinaryForOcr(source, maxLongSide = 96)

        assertEquals(96, binary.width)
        // The default band is 0.34..0.76 of the card height.
        assertEquals(40, binary.height)
        assertEquals(Color.BLACK, binary.getPixel(41, 20))
        assertEquals(Color.WHITE, binary.getPixel(10, 20))
        source.recycle()
        binary.recycle()
    }

    @Test
    fun `binary band keeps a wide embossed stroke solid`() {
        // A 12 px stroke is far wider than one digit's ink at the enlarged size.
        // The local-mean window has to span several glyphs or it sits inside the
        // stroke, takes the stroke's own tone as the background, and leaves a
        // hollow outline that no recognizer can read.
        val source = solidBitmap(Color.rgb(100, 100, 100), width = 400, height = 260)
        for (y in 120..140) for (x in 80..91) source.setPixel(x, y, Color.WHITE)

        val binary = ImagePreprocessor.prepareBankCardNumberBandBinaryForOcr(source, maxLongSide = 2048)

        val scale = binary.width.toFloat() / source.width
        val bandTop = (source.height * 0.34f).roundToInt()
        val strokeRow = (((120 + 140) / 2f - bandTop) * scale).toInt()
        val strokeColumn = ((80 + 91) / 2f * scale).toInt()

        assertEquals(Color.BLACK, binary.getPixel(strokeColumn, strokeRow))
        assertEquals(Color.WHITE, binary.getPixel((20 * scale).toInt(), strokeRow))
        source.recycle()
        binary.recycle()
    }

    @Test
    fun `line guided crop keeps the located line and enlarges it`() {
        val source = solidBitmap(Color.rgb(90, 90, 90), width = 800, height = 600)
        for (y in 300..320) for (x in 200..500) source.setPixel(x, y, Color.WHITE)
        for (y in 300..320) for (x in 710..740) source.setPixel(x, y, Color.WHITE)

        val crop = ImagePreprocessor.cropLineForOcr(
            source = source,
            line = Rect(200, 300, 500, 321),
            maxLongSide = 1024,
            flatten = false,
        )

        // A second group outside the detected fragment must survive the crop.
        assertEquals(1024, crop.width)
        assertTrue("height ${crop.height}", crop.height < crop.width / 3)
        // The line's own pixels survive the crop and the enlargement.
        val strokeRow = (crop.height / 2f).toInt()
        assertTrue(luminance(crop.getPixel(crop.width / 2, strokeRow)) > 200)
        assertTrue(luminance(crop.getPixel(725 * crop.width / source.width, strokeRow)) > 200)
        assertTrue(luminance(crop.getPixel(2, 2)) < 140)
        source.recycle()
        crop.recycle()
    }

    @Test
    fun `number line flattening lifts strokes off a bright card graphic`() {
        val card = embossedBlueCard()

        val flattened = ImagePreprocessor.prepareBankCardNumberLineForOcr(card, maxLongSide = 2048)
        val binary = checkNotNull(
            ImagePreprocessor.prepareBankCardNumberLineAdaptiveForOcr(card, maxLongSide = 2048)
        )

        // The tight crop is enlarged up to the cap and never past it.
        assertEquals(2048, flattened.width)
        assertTrue(flattened.height in 1..2048)
        assertEquals(2048, binary.width)
        assertTrue(binary.height in 1..2048)

        val scale = flattened.width.toFloat() / card.width
        val lineTop = (card.height * LINE_TOP_RATIO).roundToInt()
        // Sample the row through the middle of the embossed strokes, not the crop centre.
        val strokeRow = (((STROKE_TOP + STROKE_BOTTOM) / 2f - lineTop) * scale).toInt()
        val onCardFace = ((STROKE_ON_FACE + 1.5f) * scale).toInt()
        val onGraphic = ((STROKE_ON_GRAPHIC + 1.5f) * scale).toInt()

        // Both polarities are lifted clear of the flattened mid-grey: the stroke over the
        // blue face is brighter, the one over the printed graphic is darker.
        val faceLevel = luminance(flattened.getPixel(onCardFace, strokeRow))
        val graphicLevel = luminance(flattened.getPixel(onGraphic, strokeRow))
        assertTrue("face stroke level $faceLevel", faceLevel >= 128 + 40)
        assertTrue("graphic stroke level $graphicLevel", graphicLevel <= 128 - 20)
        assertEquals(Color.BLACK, binary.getPixel(onCardFace, strokeRow))
        assertEquals(Color.BLACK, binary.getPixel(onGraphic, strokeRow))
        // The bare card face stays paper.
        assertEquals(Color.WHITE, binary.getPixel((20 * scale).toInt(), strokeRow))

        card.recycle()
        flattened.recycle()
        binary.recycle()
    }

    @Test
    fun `number row follows the OCR line box`() {
        val row = ImagePreprocessor.numberRowFromLines(
            listOf(OcrLine("4242 4242 4242 4242", top = 500, bottom = 560)),
            cardWidth = 1000,
            cardHeight = 1000,
        )

        assertNotNull(row)
        assertTrue(row!!.topRatio < 0.55f)
        assertTrue(row.bottomRatio > 0.55f)
    }

    @Test
    fun `a fragmented number line still defines the number row`() {
        // A long embossed number often comes back in fragments. Eight digits
        // still beat the expiry date, so the tight crop can follow the real line
        // instead of guessing from fixed ratios.
        val row = ImagePreprocessor.numberRowFromLines(
            listOf(
                OcrLine("VALID THRU 12/29", top = 780, bottom = 830),
                OcrLine("6222 0212", top = 500, bottom = 560),
            ),
            cardWidth = 1000,
            cardHeight = 1000,
        )

        assertNotNull(row)
        assertTrue(row!!.topRatio < 0.55f)
        assertTrue(row.bottomRatio > 0.55f)
    }

    @Test
    fun `line without enough digits does not define a number row`() {
        val row = ImagePreprocessor.numberRowFromLines(
            listOf(OcrLine("VALID THRU 12/29", top = 500, bottom = 560)),
            cardWidth = 1000,
            cardHeight = 1000,
        )

        assertNull(row)
    }

    @Test
    fun `uniform image has no visual content`() {
        val blank = solidBitmap(Color.BLACK, width = 640, height = 400)

        assertFalse(ImagePreprocessor.hasVisualContent(blank))
        blank.recycle()
    }

    @Test
    fun `card photo has visual content`() {
        val photo = framedCard()

        assertTrue(ImagePreprocessor.hasVisualContent(photo))
        photo.recycle()
    }

    @Test
    fun `rotating and bounding never exceeds the cap`() {
        val source = solidBitmap(Color.GRAY, width = 400, height = 260)

        val rotated = ImagePreprocessor.rotateForOcr(source, 90f, maxLongSide = 128)

        assertNotSame(source, rotated)
        assertEquals(128, maxOf(rotated.width, rotated.height))
        source.recycle()
        rotated.recycle()
    }

    /**
     * A card whose lower half is close to the desk colour: a light blue upper
     * part, a navy lower part within the mask distance of the dark desk, and the
     * number row inside that navy half.
     */
    private fun splitToneCard(): Bitmap {
        val photo = solidBitmap(Color.rgb(20, 20, 24), width = 800, height = 600)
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

    /** A card drawn onto a larger table-coloured photo, optionally rotated or skewed. */
    private fun framedCard(
        rotation: Float = 0f,
        perspective: Boolean = false,
    ): Bitmap {
        val photo = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        photo.eraseColor(TABLE)
        val card = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        card.eraseColor(CARD_FACE)
        for (y in 0 until CARD_HEIGHT) for (x in CARD_WIDTH * 2 / 3 until CARD_WIDTH) {
            card.setPixel(x, y, CARD_GRAPHIC)
        }
        val rowTop = (CARD_HEIGHT * 0.46f).toInt()
        val rowBottom = (CARD_HEIGHT * 0.60f).toInt()
        for (y in rowTop until rowBottom) for (x in CARD_WIDTH / 8 until CARD_WIDTH * 7 / 8) {
            card.setPixel(x, y, NUMBER_ROW)
        }

        val canvas = Canvas(photo)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        when {
            perspective -> {
                val matrix = Matrix()
                matrix.setPolyToPoly(
                    floatArrayOf(
                        0f, 0f,
                        CARD_WIDTH.toFloat(), 0f,
                        CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(),
                        0f, CARD_HEIGHT.toFloat(),
                    ),
                    0,
                    floatArrayOf(
                        CARD_LEFT.toFloat(), CARD_TOP.toFloat(),
                        (CARD_LEFT + CARD_WIDTH).toFloat(), CARD_TOP - 20f,
                        (CARD_LEFT + CARD_WIDTH + 20).toFloat(), CARD_TOP + CARD_HEIGHT - 20f,
                        CARD_LEFT - 20f, CARD_TOP + CARD_HEIGHT.toFloat(),
                    ),
                    0,
                    4,
                )
                canvas.drawBitmap(card, matrix, paint)
            }
            rotation != 0f -> {
                canvas.save()
                canvas.rotate(rotation, CARD_LEFT + CARD_WIDTH / 2f, CARD_TOP + CARD_HEIGHT / 2f)
                canvas.drawBitmap(card, CARD_LEFT.toFloat(), CARD_TOP.toFloat(), paint)
                canvas.restore()
            }
            else -> canvas.drawBitmap(card, CARD_LEFT.toFloat(), CARD_TOP.toFloat(), paint)
        }
        card.recycle()
        return photo
    }

    @Test
    fun `number line strip levels a tilted line and normalizes glyph height`() {
        val card = solidBitmap(Color.rgb(40, 110, 180), width = 1000, height = 630)
        // A 60 px tall white bar tilted by 4 degrees around (500, 380).
        Canvas(card).apply {
            rotate(4f, 500f, 380f)
            drawRect(200f, 350f, 800f, 410f, Paint().apply { color = Color.WHITE })
        }

        val strip = ImagePreprocessor.numberLineStrip(card, 500f, 380f, 4f, glyphHeight = 60)

        // Glyphs are scaled to 125 px; the strip is 1.6 glyphs tall.
        assertEquals(200, strip.height)
        assertEquals((1000 * 125f / 60).roundToInt().coerceAtMost(2400), strip.width)
        // Level after deskewing: the bar fills the middle row at both ends.
        val middle = strip.height / 2
        assertTrue(luminance(strip.getPixel((300 * 125f / 60).toInt(), middle)) > 200)
        assertTrue(luminance(strip.getPixel((700 * 125f / 60).toInt(), middle)) > 200)
        assertTrue(luminance(strip.getPixel((500 * 125f / 60).toInt(), 10)) < 140)
        card.recycle()
        strip.recycle()
    }

    @Test
    fun `shadow variants need OpenCV and the anchor stacks above the line`() {
        val line = solidBitmap(Color.rgb(90, 90, 90), width = 400, height = 100)

        // Robolectric never loads the native library; the slot pass is skipped.
        assertTrue(ImagePreprocessor.embossedShadowVariants(line).isEmpty())
        val anchored = ImagePreprocessor.withOrientationAnchor(line)
        assertEquals(200, anchored.height)
        assertEquals(line.getPixel(200, 50), anchored.getPixel(200, 150))
        line.recycle()
        anchored.recycle()
    }

    @Test
    fun `adaptive threshold keeps dark strokes and clears the light card face`() {
        val width = 64
        val height = 64
        // A dark horizontal band (a printed stroke) over a light card face.
        val gray = IntArray(width * height) { index ->
            val y = index / width
            if (y in 24..39) 30 else 235
        }

        val binary = ImagePreprocessor.adaptiveThresholdGray(
            gray = gray,
            width = width,
            height = height,
            radius = 10,
            bias = 12,
        )

        assertEquals(Color.BLACK, binary.getPixel(32, 32))
        assertEquals(Color.WHITE, binary.getPixel(4, 4))
        binary.recycle()
    }

    @Test
    fun `a pale card on a light desk is found only by the low-contrast profile`() {
        val photo = lowContrastFramedCard()

        // The bank-card defaults treat the ~21-level step as background noise.
        assertNull(ImagePreprocessor.detectCardQuad(photo))

        val quad = checkNotNull(ImagePreprocessor.detectCardQuad(photo, LOW_CONTRAST_CARD_DETECTION))
        assertEquals(1.586f, quad.aspect(), 0.05f)

        val region = checkNotNull(
            ImagePreprocessor.rectifyStillCard(photo, maxLongSide = 1011, LOW_CONTRAST_CARD_DETECTION)
        )
        assertTrue(region.bitmap.width > region.bitmap.height)
        assertEquals(1.586f, region.bitmap.width.toFloat() / region.bitmap.height, 0.02f)
        region.bitmap.recycle()
        photo.recycle()
    }

    /** Same layout as [framedCard] but only ~21 RGB levels above the desk colour. */
    private fun lowContrastFramedCard(): Bitmap {
        val photo = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        photo.eraseColor(Color.rgb(210, 210, 210))
        Canvas(photo).drawRect(
            CARD_LEFT.toFloat(),
            CARD_TOP.toFloat(),
            (CARD_LEFT + CARD_WIDTH).toFloat(),
            (CARD_TOP + CARD_HEIGHT).toFloat(),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(218, 222, 226) },
        )
        return photo
    }

    private fun luminance(pixel: Int): Int =
        (0.2126f * Color.red(pixel) + 0.7152f * Color.green(pixel) +
            0.0722f * Color.blue(pixel)).roundToInt()

    private fun solidBitmap(color: Int, width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private companion object {
        val CARD_FACE = Color.rgb(45, 125, 190)
        val CARD_GRAPHIC = Color.rgb(185, 215, 232)
        val STROKE_OVER_FACE = Color.rgb(150, 180, 200)
        val STROKE_OVER_GRAPHIC = Color.rgb(160, 190, 210)
        val TABLE = Color.rgb(235, 235, 235)
        val NUMBER_ROW = Color.rgb(200, 215, 225)
        const val STROKE_ON_FACE = 80
        const val STROKE_ON_GRAPHIC = 320
        const val STROKE_TOP = 120
        const val STROKE_BOTTOM = 140
        const val CARD_WIDTH = 420
        const val CARD_HEIGHT = 265
        const val CARD_LEFT = 170
        const val CARD_TOP = 150
        // Mirrors ImagePreprocessor.NUMBER_LINE_ROW's top edge.
        const val LINE_TOP_RATIO = 0.44f
    }
}
