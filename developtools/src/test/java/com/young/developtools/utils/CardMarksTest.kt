package com.young.developtools.utils

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardMarksTest {

    @Test
    fun `UnionPay logo and chip are found and say the card is upright`() {
        val card = markedCard()

        val marks = CardMarkDetector.find(card)

        assertTrue(marks.found)
        val logo = checkNotNull(marks.unionPay)
        assertTrue("logo on the right", logo.centerX() > 0.6f)
        assertEquals(true, marks.unionPayUpright)
        val chip = checkNotNull(marks.chip)
        assertTrue("chip on the left", chip.centerX() < 0.4f)
        assertEquals(0f, marks.uprightRotation)
        card.recycle()
    }

    @Test
    fun `an upside-down card is recognised from its marks`() {
        val card = markedCard()
        val flipped = Bitmap.createBitmap(
            card, 0, 0, card.width, card.height, Matrix().apply { postRotate(180f) }, true
        )

        val marks = CardMarkDetector.find(flipped)

        assertEquals(false, marks.unionPayUpright)
        assertNotNull(marks.chip)
        assertEquals(180f, marks.uprightRotation)
        card.recycle()
        flipped.recycle()
    }

    @Test
    fun `a plain card has no marks`() {
        val card = blankCard(FACE)

        val marks = CardMarkDetector.find(card)

        assertFalse(marks.found)
        assertNull(marks.uprightRotation)
        card.recycle()
    }

    @Test
    fun `a gold card face is not taken for a chip`() {
        val card = blankCard(GOLD)

        assertNull(CardMarkDetector.find(card).chip)
        card.recycle()
    }

    @Test
    fun `a blurred card measures less sharp than the same card in focus`() {
        val card = markedCard()
        Canvas(card).apply {
            val ink = Paint().apply { color = Color.rgb(40, 40, 40) }
            // Digit-like strokes along the number line.
            for (index in 0 until 16) drawRect(60f + index * 22f, 190f, 68f + index * 22f, 214f, ink)
        }
        val small = Bitmap.createScaledBitmap(card, card.width / 6, card.height / 6, true)
        val blurred = Bitmap.createScaledBitmap(small, card.width, card.height, true)

        assertTrue(CardMarkDetector.sharpness(card) > CardMarkDetector.sharpness(blurred) * 2)
        listOf(card, small, blurred).forEach(Bitmap::recycle)
    }

    /** A light card face with a gold chip on the left and a UnionPay-style logo bottom right. */
    private fun markedCard(): Bitmap {
        val card = blankCard(FACE)
        val canvas = Canvas(card)
        canvas.drawRect(60f, 110f, 128f, 166f, Paint().apply { color = GOLD })
        // Three slanted bands, red to teal, about 90 x 56 px.
        val left = 360f
        val top = 220f
        val bottom = 276f
        val bandWidth = 30f
        val slant = 8f
        listOf(RED, BLUE, TEAL).forEachIndexed { index, colour ->
            val x = left + index * bandWidth
            val band = Path().apply {
                moveTo(x + slant, top)
                lineTo(x + bandWidth + slant, top)
                lineTo(x + bandWidth - slant, bottom)
                lineTo(x - slant, bottom)
                close()
            }
            canvas.drawPath(band, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour })
        }
        // White lettering across the bands, as on the real logo.
        canvas.drawRect(left + 4f, 252f, left + 82f, 262f, Paint().apply { color = Color.WHITE })
        return card
    }

    private fun blankCard(colour: Int): Bitmap =
        Bitmap.createBitmap(480, 303, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }

    private companion object {
        val FACE = Color.rgb(232, 234, 236)
        val GOLD = Color.rgb(212, 175, 55)
        // UnionPay brand colours.
        val RED = Color.rgb(226, 24, 54)
        val BLUE = Color.rgb(0, 68, 124)
        val TEAL = Color.rgb(0, 123, 132)
    }
}
