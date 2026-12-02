package com.young.developtools.viewmodel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.mlkit.vision.common.InputImage
import com.young.developtools.data.isLuhnValid
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GalleryCardRecognitionTest {
    @Test
    fun recognizesSeparatedGroupsOnSyntheticCard() = runBlocking {
        val body = "62" + "1907".repeat(4)
        val expected = body + ('0'..'9').single { isLuhnValid(body + it) }
        val bitmap = Bitmap.createBitmap(1000, 630, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(38, 108, 151))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = 68f
        }
        val groups = expected.take(6) + " " + expected.drop(6)
        paint.color = Color.DKGRAY
        canvas.drawText(groups, 77f, 393f, paint)
        paint.color = Color.LTGRAY
        canvas.drawText(groups, 75f, 390f, paint)
        paint.textSize = 28f
        canvas.drawText("VALID 12/30", 320f, 464f, paint)

        val store = ViewModelStore()
        try {
            val model = ViewModelProvider.create(store, CardScanViewModel.Factory())[CardScanViewModel::class]
            model.recognizeImage(InputImage.fromBitmap(bitmap, 0), bitmap)
            val result = withTimeout(60_000) { model.uiState.first { !it.isImageRecognitionInProgress } }
            assertTrue("Gallery OCR did not recover the complete synthetic number", result.bankCard?.number == expected)
        } finally {
            store.clear()
        }
    }
}
