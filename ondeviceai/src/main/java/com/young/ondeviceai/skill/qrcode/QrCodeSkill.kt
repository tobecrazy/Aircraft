package com.young.ondeviceai.skill.qrcode

import android.content.Context
import com.google.ai.edge.litertlm.ToolProvider
import com.google.ai.edge.litertlm.tool
import com.young.ondeviceai.skill.ChatSkill
import com.young.ondeviceai.skill.SkillDocument
import com.young.ondeviceai.skill.SkillEventSink
import com.young.ondeviceai.skill.SkillMarkdown

/** The QR skill: its prompt text comes from `assets/QRCodeSKILL.md`, not from Kotlin. */
class QrCodeSkill(
    private val document: SkillDocument,
    private val generator: QrCodeGenerator = ZxingQrCodeGenerator(),
) : ChatSkill {

    override val id: String = ID
    override val name: String = document.name.ifBlank { "QR Code" }
    override val description: String = document.description
    override val instruction: String = document.instruction.ifBlank { FALLBACK_INSTRUCTION }

    override fun buildTools(sink: SkillEventSink): List<ToolProvider> =
        listOf(tool(QrCodeToolSet(generator, sink)))

    companion object {
        const val ID = "qrcode"
        const val ASSET = "QRCodeSKILL.md"

        /** Reads the shipped skill file; throws only if the asset is missing or unreadable. */
        fun fromAsset(context: Context, generator: QrCodeGenerator = ZxingQrCodeGenerator()): QrCodeSkill {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            return QrCodeSkill(SkillMarkdown.parse(text), generator)
        }

        /** Used only when the asset carries no body; keeps the tool usable instead of promptless. */
        private val FALLBACK_INSTRUCTION = """
            You have a QR code tool. If the user wants a QR code but has not given the
            content, ask for it and do not call the tool. Once the content is known, call
            generateQrCode with exactly what the user wrote. On "success" say the code was
            generated; on "error" explain the reason.
        """.trimIndent()
    }
}
