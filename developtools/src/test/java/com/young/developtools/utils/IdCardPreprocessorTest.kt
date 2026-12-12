package com.young.developtools.utils

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IdCardPreprocessorTest {

    /** Light blue card face with a wavy guilloche, plus a black line of "text". */
    private fun portraitCard(): Bitmap {
        val card = Bitmap.createBitmap(
            IdCardPreprocessor.CARD_WIDTH,
            IdCardPreprocessor.CARD_HEIGHT,
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(card)
        canvas.drawColor(Color.rgb(222, 238, 248))
        val pattern = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(216, 232, 244)
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }
        var x = -120f
        while (x < IdCardPreprocessor.CARD_WIDTH + 120) {
            canvas.drawLine(x, 0f, x + 240f, IdCardPreprocessor.CARD_HEIGHT.toFloat(), pattern)
            x += 26f
        }
        canvas.drawRect(90f, 300f, 940f, 318f, Paint().apply { color = Color.BLACK })
        return card
    }

    @Test
    fun `destriping keeps the card face bright and the glyphs dark`() {
        val card = portraitCard()
        val variants = IdCardPreprocessor.variants(card)

        assertEquals(2, variants.size)
        val flat = variants[0]
        assertEquals(IdCardPreprocessor.CARD_WIDTH, flat.width)
        assertEquals(IdCardPreprocessor.CARD_HEIGHT, flat.height)
        assertTrue("card face should flatten to a light tone", Color.red(flat.getPixel(40, 40)) > 200)
        assertTrue("glyphs must stay dark", Color.red(flat.getPixel(500, 309)) < 80)

        variants.forEach { it.recycle() }
        card.recycle()
    }

    @Test
    fun `binary variant is black text on a white face`() {
        val card = portraitCard()
        val variants = IdCardPreprocessor.variants(card)
        val binary = variants[1]

        assertEquals(Color.WHITE, binary.getPixel(40, 40))
        assertEquals(Color.BLACK, binary.getPixel(500, 309))

        variants.forEach { it.recycle() }
        card.recycle()
    }

    @Test
    fun `number band crops the bottom strip and enlarges it`() {
        val card = Bitmap.createBitmap(
            IdCardPreprocessor.CARD_WIDTH,
            IdCardPreprocessor.CARD_HEIGHT,
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(card)
        canvas.drawColor(Color.WHITE)
        // Address block above the band: must not survive the crop.
        canvas.drawRect(0f, 0f, IdCardPreprocessor.CARD_WIDTH.toFloat(), 400f, Paint().apply {
            color = Color.BLACK
        })

        val bands = IdCardPreprocessor.numberBand(card)

        assertEquals(2, bands.size)
        assertTrue("band should be enlarged for OCR", bands[0].width >= 1400)
        assertTrue(bands[0].height < IdCardPreprocessor.CARD_HEIGHT)
        assertEquals(Color.WHITE, bands[1].getPixel(bands[1].width / 2, 8))

        bands.forEach { it.recycle() }
        card.recycle()
    }

    @Test
    fun `preprocessing leaves the caller's card untouched`() {
        val card = portraitCard()
        val face = card.getPixel(40, 40)
        val glyph = card.getPixel(500, 309)

        IdCardPreprocessor.variants(card).forEach { it.recycle() }
        IdCardPreprocessor.numberBand(card).forEach { it.recycle() }

        assertFalse(card.isRecycled)
        assertEquals(face, card.getPixel(40, 40))
        assertEquals(glyph, card.getPixel(500, 309))
        card.recycle()
    }
}
