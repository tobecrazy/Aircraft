package com.young.developtools.objectdetect

import android.content.Context
import android.content.res.Configuration
import java.util.Locale
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Guards the localized label table against the model's class order: a swap or a
 * missing translation would put the wrong name on every detection box.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CocoLabelsTest {

    @Test
    fun `label table matches the model label asset in order`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val asset = context.assets.open("object_detection/labels_coco.txt").bufferedReader().use { reader ->
            reader.readLines().map { it.trim() }.filter { it.isNotEmpty() }
        }

        assertEquals(COCO_CLASS_COUNT, asset.size)
        for (classId in 0 until COCO_CLASS_COUNT) {
            val nameRes = cocoLabelRes(classId)
            assertNotNull("class $classId has no string resource", nameRes)
            assertEquals("class $classId", asset[classId], context.getString(nameRes!!))
        }
        assertNull(cocoLabelRes(COCO_CLASS_COUNT))
    }
    @Test
    fun `chinese locale resolves translated class names`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(Locale.SIMPLIFIED_CHINESE)
        }
        val localized = context.createConfigurationContext(configuration)

        assertEquals("杯子", localized.getString(cocoLabelRes(41)!!))
        assertEquals("电视", localized.getString(cocoLabelRes(62)!!))
    }

}