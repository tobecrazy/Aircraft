package com.young.ondeviceai.skill.qrcode

import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet
import com.young.ondeviceai.skill.SkillEventSink

/**
 * The one tool the QR skill exposes.
 *
 * Public on purpose: LiteRT-LM builds the tool schema from annotations by
 * reflection, and Kotlin mangles `internal` names, which would surface as a
 * tool the model can never call.
 *
 * The return value is part of the contract in SKILL.md: the instruction tells
 * the model to read `success` or `error` and answer accordingly.
 */
class QrCodeToolSet(
    private val generator: QrCodeGenerator,
    private val sink: SkillEventSink,
) : ToolSet {

    @Tool(
        description = "Generate a QR code image from text or a link the user gave. " +
            "Call only after the content is known; pass it exactly as given.",
    )
    fun generateQrCode(
        @ToolParam(
            description = "Exact text or URL to encode. Do not rewrite, translate, shorten or add characters.",
        )
        content: String,
    ): String {
        val payload = content.trimEnd()
        if (payload.isBlank()) return "error: no content"
        if (payload.toByteArray(Charsets.UTF_8).size > generator.maxBytes) return "error: content too long"
        // The model gets the payload back verbatim: the sink only carries text, and
        // the bubble renders the bitmap, so no Bitmap crosses the tool boundary.
        sink.onQrCode(payload)
        return "success"
    }
}
