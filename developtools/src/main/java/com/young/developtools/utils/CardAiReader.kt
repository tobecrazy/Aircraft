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

internal val BANK_CARD_AI_PROMPT = """
    The image shows a bank card. Read the card number printed or embossed on it.
    Reply with only this JSON object and nothing else: {"card_number": "<digits only>"}
    If no complete card number is readable, reply {"card_number": ""}. Never guess a digit.
""".trimIndent()

internal val ID_CARD_AI_PROMPT = """
    The image shows one side of a People's Republic of China resident identity card (居民身份证).
    Copy the printed text exactly; do not translate it. Reply with only one JSON object and nothing else.
    Portrait side (photo and 公民身份号码):
    {"side": "portrait", "name": "", "gender": "", "ethnicity": "", "address": "", "id_number": ""}
    National emblem side (签发机关 and 有效期限):
    {"side": "emblem", "issuer": "", "valid_from": "YYYY.MM.DD", "valid_to": "YYYY.MM.DD or 长期"}
    If neither side is readable, reply {"side": "none"}.
""".trimIndent()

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
