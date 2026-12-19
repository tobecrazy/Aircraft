package com.young.ondeviceai.skill

import android.content.Context
import com.young.ondeviceai.skill.flashlight.FlashlightSkill
import com.young.ondeviceai.skill.qrcode.QrCodeSkill
import com.young.ondeviceai.utils.AiLog

/**
 * The skills this build ships. One entry per SKILL.md; the chat screen renders a
 * chip per skill and enables only the ones the loaded model can drive.
 */
class SkillRegistry(val all: List<ChatSkill>) {

    fun byId(id: String): ChatSkill? = all.firstOrNull { it.id == id }

    companion object {
        /** Built-ins; an asset that cannot be read is skipped instead of failing the screen. */
        fun builtIn(context: Context): SkillRegistry {
            val skills = listOfNotNull(
                load("qrcode") { QrCodeSkill.fromAsset(context) },
                load("flashlight") { FlashlightSkill.fromAsset(context) },
            )
            return SkillRegistry(skills)
        }

        private inline fun load(id: String, create: () -> ChatSkill): ChatSkill? =
            runCatching { create() }.onFailure { error ->
                // Class name only: the asset text is domain knowledge, not user data.
                AiLog.w("AiSkill", "skill=$id skipped " + error.javaClass.simpleName)
            }.getOrNull()
    }
}
