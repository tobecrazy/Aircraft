package com.young.developtools.viewmodel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.SystemClock
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.mlkit.vision.common.InputImage
import com.young.developtools.data.BenchOutcome
import com.young.developtools.data.BenchStore
import com.young.developtools.data.ScanMetrics
import com.young.developtools.utils.ImagePreprocessor
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the bench folder through the same gallery path a picked photo takes and
 * writes `report.tsv` beside it. The folder and its truth file live under
 * [BenchStore], never in the repository and never in a backed-up directory.
 *
 * This measures, it does not assert: a low score is a result, not a failure.
 * Skipped when the folder has no photos, so it is safe to run on a clean device.
 */
@RunWith(AndroidJUnit4::class)
class BankCardBenchTest {

    @Test
    fun runsBenchFolder() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = BenchStore.forApp(context)
        store.ensureSkeleton()
        store.purge(System.currentTimeMillis())
        val truth = store.readTruth()
        val images = store.images()
        assumeTrue("Bench folder is empty: ${store.imagesDir}", images.isNotEmpty())

        val outcomes = mutableListOf<BenchOutcome>()
        for (file in images) {
            if (!truth.containsKey(file.name)) continue
            val expected = truth[file.name]
            val bitmap = decode(file.name)
            if (bitmap == null) {
                outcomes += BenchOutcome(file.name, expected, null, 0, 0, "decode")
                continue
            }
            val startedAt = SystemClock.elapsedRealtime()
            var passCount = 0
            var actual: String? = null
            var failureStage: String? = null
            val viewModelStore = ViewModelStore()
            try {
                val model = ViewModelProvider.create(
                    viewModelStore,
                    CardScanViewModel.Factory(),
                )[CardScanViewModel::class]
                model.recognizeImage(InputImage.fromBitmap(bitmap, 0), bitmap)
                val state = withTimeout(SCAN_TIMEOUT_MS) {
                    model.uiState.first { !it.isImageRecognitionInProgress }
                }
                actual = state.bankCard?.number
                val trace = model.scanTrace()
                passCount = trace.size
                if (actual == null) failureStage = classify(trace)
            } finally {
                viewModelStore.clear()
            }
            outcomes += BenchOutcome(
                fileName = file.name,
                expected = expected,
                actual = actual,
                passCount = passCount,
                elapsedMs = SystemClock.elapsedRealtime() - startedAt,
                failureStage = failureStage,
            )
        }
        store.writeReport(ScanMetrics.summarize(outcomes), outcomes)
    }

    /**
     * Where a failed scan stopped. Detection and ROI cannot be told apart from
     * the pass list alone, so "no pass saw a card-length run" is reported as
     * `roi`: either the card was never cropped or the crop missed the number.
     */
    private fun classify(trace: List<BankCardScanTraceEntry>): String = when {
        trace.isEmpty() -> "detection"
        trace.none { it.longestDigitRun >= MIN_CARD_LENGTH } -> "roi"
        else -> "accept"
    }

    /** Decodes one bench photo the way the gallery picker does. */
    private fun decode(name: String): Bitmap? = runCatching {
        val file = File(BenchStore.forApp(InstrumentationRegistry.getInstrumentation().targetContext).imagesDir, name)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_DECODE_LONG_SIDE)
        }
        val decoded = BitmapFactory.decodeFile(file.path, options) ?: return@runCatching null
        val degrees = runCatching {
            ExifInterface(file.path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL).let {
            when (it) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }
        val rotated = if (degrees == 0f) {
            decoded
        } else {
            Bitmap.createBitmap(
                decoded,
                0,
                0,
                decoded.width,
                decoded.height,
                Matrix().apply { postRotate(degrees) },
                true,
            ).also { if (it !== decoded) decoded.recycle() }
        }
        // Same 2048 px bound the picker applies before handing the bitmap over.
        ImagePreprocessor.enforceMaxLongSide(rotated, MAX_DECODE_LONG_SIDE)
    }.getOrNull()

    private fun sampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sample = 1
        var longSide = max(width, height)
        while (longSide > maxDimension * 2 && sample < 32) {
            longSide /= 2
            sample *= 2
        }
        return sample
    }

    private companion object {
        const val MAX_DECODE_LONG_SIDE = 2048
        const val SCAN_TIMEOUT_MS = 120_000L
        const val MIN_CARD_LENGTH = 12
    }
}
