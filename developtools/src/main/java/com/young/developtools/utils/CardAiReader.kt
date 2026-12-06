package com.young.developtools.utils

import android.content.Context
import android.graphics.Bitmap
import com.young.developtools.data.CardType
import com.young.ondeviceai.data.AiModelStore
import com.young.ondeviceai.data.OnDeviceAiModelStore
import com.young.ondeviceai.utils.GemmaOnDeviceReader
import com.young.ondeviceai.utils.OnDeviceAiReader
import java.io.File

/**
 * On-device multimodal reader the card scanner falls back to when ML Kit OCR
 * finds no valid card. Returns the model's raw reply; validation lives in
 * `data/CardAiReply.kt`. Nothing leaves the device, and replies must never be
 * logged or persisted.
 *
 * The LiteRT-LM engine and its model store live in `:ondeviceai`; this file
 * only adds the card prompts and the card-type mapping.
 */
interface CardAiReader {
    /** False when this device cannot run the model at all (non-arm64 ABI). */
    val isSupported: Boolean

    /** The model the next read loads, or null when none is installed and usable. */
    fun installedModel(): File?

    /** Reads [bitmap] as [cardType]; null when no model is installed. Blocks for seconds. */
    suspend fun read(bitmap: Bitmap, cardType: CardType): String?

    /** Releases the engine once any in-flight read has finished. */
    fun close()
}

/**
 * Prompts for the on-device reader, built from the project's card-OCR skill
 * (`Aircraft/SKILL.md`).
 *
 * The skill is a document for an agent: a few thousand words, with pipeline and
 * evaluation guidance. A 2–4 B vision model on a phone cannot take that as a
 * system prompt — prefill would dominate the read and the rules that matter
 * would be lost in the ones that do not. What is carried over is the part the
 * model can act on, as one short contract:
 *
 * - transcribe evidence, never infer or repair (the skill's principle 1);
 * - say which positions it could not see (principle 4, fail closed), so a
 *   self-declared blur can never be accepted as a verified number;
 * - one JSON object, no prose (constrained output, principle 8).
 *
 * Everything else in the skill — checksums, voting, recapture thresholds — is
 * enforced in Kotlin, where it is testable, not asked of the model.
 *
 * [VERSION] is stamped into the redacted AI trace so a device read can be told
 * apart when the wording changes.
 */
internal object CardReadPrompt {

    const val VERSION = 2

    /** Shared contract, identical for every card type. */
    private val SKILL = """
        You transcribe a document from the photo. You are not a validator and you never invent content.
        Rules:
        - Write only glyphs you can see clearly at full resolution.
        - If a digit is blurred, cropped, glared or covered, still write the digit it most looks like, and list its 1-based position in "unreadable".
        - Never infer a missing digit, never complete a number from its prefix, never apply a checksum, never repair another tool's answer.
        - A letter becomes a digit only when the glyph itself is that digit.
        - Reply with one JSON object and nothing else: no prose, no markdown.
    """.trimIndent()

    val BANK: String = """
        $SKILL

        The image shows a bank card. Read the printed or embossed card number, left to right.
        {"card_number": "<digits only, no spaces>", "unreadable": [<1-based positions>]}
        Reply {"card_number": "", "unreadable": []} when no number is visible.
    """.trimIndent()

    val ID: String = """
        $SKILL

        The image shows one side of a People's Republic of China resident identity card (居民身份证).
        Copy the printed text exactly; do not translate it.
        Portrait side (photo and 公民身份号码):
        {"side": "portrait", "name": "", "gender": "", "ethnicity": "", "address": "", "id_number": ""}
        National emblem side (签发机关 and 有效期限):
        {"side": "emblem", "issuer": "", "valid_from": "YYYY.MM.DD", "valid_to": "YYYY.MM.DD or 长期"}
        If neither side is readable, reply {"side": "none"}.
    """.trimIndent()
}

internal val BANK_CARD_AI_PROMPT = CardReadPrompt.BANK

internal val ID_CARD_AI_PROMPT = CardReadPrompt.ID

/**
 * [CardAiReader] backed by the `:ondeviceai` Gemma reader and its default
 * model store. Kept in `:developtools` because the prompts and card types are
 * scanner domain knowledge, not part of the reusable model engine.
 */
class GemmaCardReader internal constructor(
    private val reader: OnDeviceAiReader,
) : CardAiReader {

    constructor(
        context: Context,
        store: AiModelStore = OnDeviceAiModelStore(context),
    ) : this(GemmaOnDeviceReader(context, store))

    override val isSupported: Boolean get() = reader.isSupported

    override fun installedModel(): File? = reader.installedModel()

    override suspend fun read(bitmap: Bitmap, cardType: CardType): String? {
        val prompt = if (cardType == CardType.BANK_CARD) BANK_CARD_AI_PROMPT else ID_CARD_AI_PROMPT
        return reader.read(bitmap, prompt, cardType.name)
    }

    override fun close() {
        reader.close()
    }
}
