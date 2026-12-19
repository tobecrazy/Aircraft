package com.young.ondeviceai.skill.flashlight

import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet
import com.young.ondeviceai.skill.SkillEventSink

/** The tool exposed by the flashlight skill. */
class FlashlightToolSet(private val sink: SkillEventSink) : ToolSet {

    @Tool(description = "Turn the device flashlight on or off as requested by the user.")
    fun setFlashlight(
        @ToolParam(description = "True to turn the flashlight on, false to turn it off.")
        enabled: Boolean,
    ): String = sink.onFlashlight(enabled)
}
