package com.young.developtools.utils

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.young.developtools.data.AiBankReading
import com.young.developtools.data.CardType
import com.young.developtools.data.isLuhnValid
import com.young.developtools.data.parseAiBankReply
import com.young.developtools.data.parseAiIdPortraitReply
import com.young.ondeviceai.utils.AiLog
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end check of the on-device model on synthetic cards. Skipped unless a
 * supported model is installed for the test package, e.g.:
 *
 * ```
 * adb shell cp /sdcard/Download/gemma-4-E4B-it.litertlm \
 *     /sdcard/Android/data/com.young.developtools.test/files/
 * ```
 *
 * The run also prints the redacted on-device AI trace (`adb logcat -s CardScanAi`).
 */
@RunWith(AndroidJUnit4::class)
class GemmaCardReaderTest {

    private lateinit var reader: GemmaCardReader
    private var logWasEnabled = false

    @Before
    fun setUp() {
        // Emits the redacted CardScanAi trace: `adb logcat -s CardScanAi`.
        logWasEnabled = AiLog.enabled
        AiLog.enabled = true
        reader = GemmaCardReader(InstrumentationRegistry.getInstrumentation().targetContext)
        assumeTrue("No on-device card model installed", reader.installedModel() != null)
    }

    @After
    fun tearDown() {
        if (::reader.isInitialized) reader.close()
        AiLog.enabled = logWasEnabled
    }

    @Test
    fun readsBankCardNumber() = runBlocking {
        val body = "62" + "1907".repeat(4)
        val expected = body + ('0'..'9').single { isLuhnValid(body + it) }
        val bitmap = Bitmap.createBitmap(1000, 630, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(38, 108, 151))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = 60f
            color = Color.WHITE
        }
        canvas.drawText(expected.chunked(4).joinToString(" "), 70f, 390f, paint)
        paint.textSize = 28f
        canvas.drawText("VALID THRU 12/30", 320f, 464f, paint)

        val reply = reader.read(bitmap, CardType.BANK_CARD).orEmpty()
        bitmap.recycle()

        val reading = parseAiBankReply(reply, ocrPartial = null)
        assertEquals(expected, (reading as? AiBankReading.Verified)?.card?.number)
    }

    @Test
    fun readsIdCardPortraitSide() = runBlocking {
        val bitmap = Bitmap.createBitmap(1000, 630, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(236, 238, 240))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 36f
        }
        listOf(
            "姓名  张三",
            "性别  女    民族  汉",
            "出生  1949 年 12 月 31 日",
            "住址  北京市朝阳区某某路1号",
        ).forEachIndexed { index, line -> canvas.drawText(line, 60f, 110f + index * 80f, paint) }
        paint.typeface = Typeface.MONOSPACE
        canvas.drawText("公民身份号码  11010519491231002X", 60f, 560f, paint)

        val reply = reader.read(bitmap, CardType.ID_CARD).orEmpty()
        bitmap.recycle()

        val portrait = parseAiIdPortraitReply(reply)
        assertEquals("11010519491231002X", portrait?.idNumber)
        assertEquals("张三", portrait?.name)
    }
}
