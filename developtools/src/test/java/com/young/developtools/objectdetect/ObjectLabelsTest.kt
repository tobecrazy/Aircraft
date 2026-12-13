package com.young.developtools.objectdetect

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * Guards the localized label table against the model's class list: a key that
 * no longer exists would silently fall back to English, and a translation that
 * moved would put the wrong name on a box.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ObjectLabelsTest {

    @Test
    fun `every localized key exists in the model label asset`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val names = context.assets.open("object_detection/labels_oiv7.txt").bufferedReader().use { reader ->
            reader.readLines().map { it.trim() }.filter { it.isNotEmpty() }
        }
        val lowered = names.map { it.lowercase() }.toSet()

        assertEquals(601, names.size)
        for (key in OBJECT_LABEL_RES.keys) {
            assertTrue("label '$key' is missing from labels_oiv7.txt", key in lowered)
        }
    }

    @Test
    fun `lookup is case insensitive and unknown labels fall back to null`() {
        assertEquals(objectLabelRes("person"), objectLabelRes("Person"))
        assertNull(objectLabelRes("Not a class"))
    }

    @Test
    fun `chinese locale resolves tissue and mouse labels`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(Locale.SIMPLIFIED_CHINESE)
        }
        val localized = context.createConfigurationContext(configuration)

        assertEquals("纸巾盒", localized.getString(objectLabelRes("Facial tissue holder")!!))
        assertEquals("纸巾", localized.getString(objectLabelRes("Paper towel")!!))
        assertEquals("鼠标", localized.getString(objectLabelRes("Computer mouse")!!))
    }
}
