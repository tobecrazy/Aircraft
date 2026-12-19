package com.young.ondeviceai.skill

import com.google.ai.edge.litertlm.ToolProvider
import com.young.ondeviceai.data.ModelCapabilities

/**
 * One capability the chat model may use, loaded from a SKILL.md asset.
 *
 * A skill contributes two things and nothing else: text for the system prompt
 * ([instruction]) and tools the model may call ([buildTools]). Everything the
 * model is not allowed to do (validating, retrying, inventing arguments) stays
 * in Kotlin — a 2–4 B model follows a short, imperative contract, not a policy
 * document.
 *
 * Adding a skill: drop a SKILL.md under `assets`, implement this interface, and
 * register the implementation in [SkillRegistry].
 */
interface ChatSkill {
    /** Stable id; part of the conversation key, so changing the set rebuilds the conversation. */
    val id: String

    /** Shown on the chip. */
    val name: String

    /** Shown under the chip, and useful when the model asks what it can do. */
    val description: String

    /** Injected into the system prompt while the skill is enabled. */
    val instruction: String

    /** Tools for one conversation. A new instance per conversation carries the event sink. */
    fun buildTools(sink: SkillEventSink): List<ToolProvider>

    /**
     * Whether the loaded model can use this skill at all. True by default: model
     * metadata proved unreliable here (Gemma 4 E2B reports no function calling and
     * still calls the QR tool), so a chip is offered whenever a model is loaded and
     * the skill's own fallback covers a model that answers in prose instead. A
     * future skill that truly needs a capability (say, image input) overrides this.
     */
    fun isSupported(model: ModelCapabilities): Boolean = true
}

/**
 * Results a tool produces for the UI. Called on the engine's thread, so an
 * implementation must be thread-safe and must not touch views.
 */
fun interface SkillEventSink {
    /** A QR code for [content]; the bubble renders it from the text, not from a Bitmap. */
    fun onQrCode(content: String)

    /** Requests a flashlight change through the host app, which owns the service. */
    fun onFlashlight(enabled: Boolean): String = "error: flashlight control unavailable"
}
