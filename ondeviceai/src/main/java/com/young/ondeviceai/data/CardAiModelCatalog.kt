package com.young.ondeviceai.data

import com.young.foundation.AppLog

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** Official mirror of the Hugging Face model hub, reachable from mainland networks. */
internal const val HF_MIRROR_BASE_URL = "https://hf-mirror.com"

/**
 * What the screen says about a catalog model. Translations stay in string
 * resources, so the config only names the note; an unknown name falls back to
 * the generic "other vision model" note.
 */
enum class CardAiModelNote(val key: String) {
    E4B("e4b"),
    E2B("e2b"),
    LFM3("lfm3"),
    MINICPM_V4("minicpm-v4"),
    QWEN35_VL("qwen3.5-vl"),
    GEMMA4_12B("gemma4-12b"),
    OTHER("other");

    companion object {
        fun fromKey(key: String?): CardAiModelNote = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

/**
 * A `.litertlm` build published under the hub's `litert-community` org, as
 * listed in `assets/modelconfig.json`.
 */
data class CardAiModelSource(
    val fileName: String,
    val repoId: String,
    /** Download size as published by the repo listing; 0 when unknown. */
    val sizeBytes: Long,
    /** Lowercase hex SHA-256 of the file, or null when the config does not pin one. */
    val sha256: String? = null,
    val note: CardAiModelNote = CardAiModelNote.OTHER,
) {
    /**
     * The `resolve` path serves the file itself; the `blob` page linked in a
     * browser is HTML and would only produce an unreadable model.
     */
    val downloadUrl: String get() = "$HF_MIRROR_BASE_URL/$repoId/resolve/main/$fileName"
}

/**
 * The models `assets/modelconfig.json` lists, in preference order: the two
 * Gemma 4 vision builds the card prompts were tuned for, then the alternatives.
 * Adding a model is a config edit; a new note kind still needs translations.
 *
 * Loading is fail-open: a malformed entry is skipped, an unreadable asset
 * leaves only the models already on disk listed, and a bad file never stops
 * the scanner from starting.
 */
data class CardAiModelCatalog(val models: List<CardAiModelSource>) {

    val fileNames: List<String> get() = models.map { it.fileName }

    fun source(fileName: String): CardAiModelSource? = models.firstOrNull { it.fileName == fileName }

    /** Position in the catalog; a model it does not list ranks last. */
    fun rank(fileName: String): Int =
        models.indexOfFirst { it.fileName == fileName }.takeIf { it >= 0 } ?: models.size

    companion object {
        const val ASSET_NAME = "modelconfig.json"
        private const val TAG = "CardScanAi"

        /** Reads the shipped config; an empty catalog when the asset cannot be read. */
        fun load(context: Context): CardAiModelCatalog {
            val json = try {
                context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
            } catch (error: Exception) {
                AppLog.w(TAG, "model config unreadable: ${error.javaClass.simpleName}")
                return CardAiModelCatalog(emptyList())
            }
            return parse(json)
        }

        fun parse(json: String): CardAiModelCatalog {
            val array = try {
                JSONObject(json).optJSONArray("models")
            } catch (_: JSONException) {
                null
            } ?: return CardAiModelCatalog(emptyList())
            val models = mutableListOf<CardAiModelSource>()
            for (index in 0 until array.length()) {
                val source = array.optJSONObject(index)?.toSource()
                if (source == null) {
                    AppLog.w(TAG, "model config entry $index skipped")
                    continue
                }
                if (models.any { it.fileName == source.fileName }) {
                    AppLog.w(TAG, "model config duplicate ${source.fileName} skipped")
                    continue
                }
                models += source
            }
            return CardAiModelCatalog(models)
        }

        private fun JSONObject.toSource(): CardAiModelSource? {
            val fileName = optString("fileName").trim()
            val repoId = optString("repo").trim()
            val sizeBytes = optLong("sizeBytes", 0L)
            val repoValid = repoId.count { it == '/' } == 1 &&
                !repoId.startsWith('/') &&
                !repoId.endsWith('/')
            if (!isModelFileName(fileName) || !repoValid || sizeBytes <= 0) return null
            return CardAiModelSource(
                fileName = fileName,
                repoId = repoId,
                sizeBytes = sizeBytes,
                sha256 = optString("sha256").trim().lowercase().takeIf(::isSha256),
                note = CardAiModelNote.fromKey(optString("note")),
            )
        }

        /** 64 hex characters; a typo drops the check instead of hiding the model. */
        private fun isSha256(value: String): Boolean =
            value.length == 64 && value.all { it in '0'..'9' || it in 'a'..'f' }
    }
}

/** Streaming SHA-256, so a multi-GB model never has to fit in memory. */
internal object ModelChecksum {
    private const val BUFFER_BYTES = 1 shl 20
    private const val HEX = "0123456789abcdef"

    suspend fun sha256(file: File): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = buildString(size * 2) {
        for (byte in this@toHex) {
            val value = byte.toInt() and 0xff
            append(HEX[value ushr 4])
            append(HEX[value and 0x0f])
        }
    }
}
