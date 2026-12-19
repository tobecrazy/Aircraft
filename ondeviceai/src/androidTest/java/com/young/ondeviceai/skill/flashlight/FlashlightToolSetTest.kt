package com.young.ondeviceai.skill.flashlight

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.young.ondeviceai.skill.SkillEventSink
import com.young.ondeviceai.skill.SkillRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlashlightToolSetTest {

    @Test
    fun toolForwardsOnAndOffRequestsAndReturnsHostResult() {
        val requests = mutableListOf<Boolean>()
        val sink = object : SkillEventSink {
            override fun onQrCode(content: String) = Unit
            override fun onFlashlight(enabled: Boolean): String {
                requests += enabled
                return "success"
            }
        }
        val tool = FlashlightToolSet(sink)

        assertEquals("success", tool.setFlashlight(true))
        assertEquals("success", tool.setFlashlight(false))
        assertEquals(listOf(true, false), requests)
    }

    @Test
    fun registryLoadsFlashlightSkillInstructionFromAsset() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

        val skill = SkillRegistry.builtIn(context).byId(FlashlightSkill.ID)

        assertNotNull(skill)
        assertTrue(requireNotNull(skill).instruction.contains("setFlashlight"))
    }
}
