package com.young.ondeviceai.skill.flashlight

import android.content.Context
import com.google.ai.edge.litertlm.ToolProvider
import com.google.ai.edge.litertlm.tool
import com.young.ondeviceai.skill.ChatSkill
import com.young.ondeviceai.skill.SkillDocument
import com.young.ondeviceai.skill.SkillEventSink
import com.young.ondeviceai.skill.SkillMarkdown

/** Flashlight control whose instruction is loaded from `assets/FlashlightSKILL.md`. */
class FlashlightSkill(private val document: SkillDocument) : ChatSkill {

    override val id: String = ID
    override val name: String = document.name.ifBlank { "Flashlight" }
    override val description: String = document.description
    override val instruction: String = document.instruction

    override fun buildTools(sink: SkillEventSink): List<ToolProvider> =
        listOf(tool(FlashlightToolSet(sink)))

    companion object {
        const val ID = "flashlight"
        const val ASSET = "FlashlightSKILL.md"

        fun fromAsset(context: Context): FlashlightSkill {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            return FlashlightSkill(SkillMarkdown.parse(text))
        }
    }
}
