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
import com.young.developtools.R
import com.young.developtools.data.isLuhnValid
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun restoresTheCameraWhenThePickedImageHasNoCard() = runBlocking {
        val bitmap = Bitmap.createBitmap(640, 400, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.BLACK)
        val store = ViewModelStore()
        try {
            val model = ViewModelProvider.create(store, CardScanViewModel.Factory())[CardScanViewModel::class]
            model.startImagePick()
            model.recognizeImage(InputImage.fromBitmap(bitmap, 0), bitmap)

            // A picked image with no card is read by the whole rotation sweep,
            // and each ML Kit pass costs about two seconds on the CI emulator;
            // the sweep takes 30 passes, so the fast-path limit above is too tight.
            val result = withTimeout(180_000) {
                model.uiState.first { !it.isImageRecognitionInProgress }
            }
            assertFalse("the preview must return to the camera", result.isGalleryScan)
            assertNull("the blocking error card must be cleared", result.errorRes)
            assertNotNull("the failure is still reported as a message", result.messageRes)
        } finally {
            store.clear()
        }
    }
}
