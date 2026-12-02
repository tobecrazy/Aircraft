package com.young.developtools.utils

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import androidx.core.graphics.scale
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.ai.edge.litertlm.SamplerConfig
import com.young.developtools.data.CardType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * On-device multimodal reader the card scanner falls back to when ML Kit OCR
 * finds no valid card. Returns the model's raw reply; validation lives in
 * `data/CardAiReply.kt`. Nothing leaves the device, and replies must never be
 * logged or persisted.
 */
interface CardAiReader {
    /** False when this device cannot run the model at all (non-arm64 ABI). */
    val isSupported: Boolean

    /** The installed model file, or null when none has been imported yet. */
    fun installedModel(): File?

    /** Copies a picked model file into the model directory, reporting 0–100 progress. */
    suspend fun importModel(source: Uri, onProgress: (Int) -> Unit): ModelImportResult

    /** Reads [bitmap] as [cardType]; null when no model is installed. Blocks for seconds. */
    suspend fun read(bitmap: Bitmap, cardType: CardType): String?

    /** Releases the engine once any in-flight read has finished. */
    fun close()
}

enum class ModelImportResult { SUCCESS, UNSUPPORTED_FILE, NO_SPACE, FAILED }

/**
 * Model files the prompts were written for, in preference order. Both are the
 * `litert-community` Gemma 4 builds with a vision encoder; E4B reads small
 * glyphs better, E2B loads faster.
 */
internal val SUPPORTED_CARD_AI_MODELS = listOf("gemma-4-E4B-it.litertlm", "gemma-4-E2B-it.litertlm")

/** Supported models present in [directory], most preferred first. */
internal fun installedCardAiModels(directory: File?): List<File> {
    if (directory == null) return emptyList()
    return SUPPORTED_CARD_AI_MODELS
        .map { File(directory, it) }
        .filter { it.isFile && it.length() > 0 }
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
 * [CardAiReader] backed by LiteRT-LM and a side-loaded Gemma 4 `.litertlm`
 * file in the app-specific external files directory
 * (`Android/data/<package>/files/`), which needs no storage permission and
 * can be filled either through [importModel] or `adb shell cp`.
 *
 * The engine loads lazily on the first read (several seconds) and is reused
 * until [close]. Every native call runs under one [Mutex], so an engine is
 * never closed while it is decoding.
 */
class GemmaCardReader(context: Context) : CardAiReader {

    private val appContext = context.applicationContext
    private val lock = Mutex()
    private var engine: Engine? = null
    private var engineModel: File? = null
    private var engineBackend: String? = null
    private var benchmarkEnabled = false
    private val closed = AtomicBoolean(false)

    override val isSupported: Boolean = "arm64-v8a" in Build.SUPPORTED_64_BIT_ABIS

    private fun modelDirectory(): File? = appContext.getExternalFilesDir(null)

    override fun installedModel(): File? = usableModels().firstOrNull()

    /** Installed models in preference order, minus any this process could not load. */
    private fun usableModels(): List<File> {
        if (!isSupported) return emptyList()
        return installedCardAiModels(modelDirectory()).filter { it.loadKey() !in unloadableModels }
    }

    override suspend fun importModel(source: Uri, onProgress: (Int) -> Unit): ModelImportResult {
        val startedAt = SystemClock.elapsedRealtime()
        var picked: String? = null
        var copiedBytes = -1L
        val result = try {
            copyModel(source, onProgress, onPicked = { name, size -> picked = "$name(${size shr 20}MB)" }) {
                copiedBytes = it
            }
        } catch (error: Exception) {
            DevLog.w(TAG, "import FAILED picked=${picked ?: "-"} ${error.summary()}")
            throw error
        }
        DevLog.i(
            TAG,
            "import $result picked=${picked ?: "-"} copiedMB=${if (copiedBytes < 0) "-" else copiedBytes shr 20} " +
                "ms=${SystemClock.elapsedRealtime() - startedAt}",
        )
        return result
    }

    private suspend fun copyModel(
        source: Uri,
        onProgress: (Int) -> Unit,
        onPicked: (String?, Long) -> Unit,
        onCopied: (Long) -> Unit,
    ): ModelImportResult =
        withContext(Dispatchers.IO) {
            val resolver = appContext.contentResolver
            var name: String? = null
            var size = -1L
            resolver.query(
                source,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    name = cursor.getString(0)
                    if (!cursor.isNull(1)) size = cursor.getLong(1)
                }
            }
            onPicked(name, size)
            val fileName = name?.takeIf { it in SUPPORTED_CARD_AI_MODELS }
                ?: return@withContext ModelImportResult.UNSUPPORTED_FILE
            val directory = modelDirectory() ?: return@withContext ModelImportResult.FAILED
            if (size > 0 && allocatableBytes(directory) < size + IMPORT_SPACE_MARGIN_BYTES) {
                return@withContext ModelImportResult.NO_SPACE
            }
            val partial = File(directory, "$fileName.part")
            val target = File(directory, fileName)
            try {
                val input = resolver.openInputStream(source) ?: return@withContext ModelImportResult.FAILED
                input.use { stream ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(IMPORT_BUFFER_BYTES)
                        var copied = 0L
                        var reported = -1
                        while (true) {
                            ensureActive()
                            val read = stream.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            onCopied(copied)
                            if (size > 0) {
                                val percent = (copied * 100 / size).toInt().coerceIn(0, 100)
                                if (percent != reported) {
                                    reported = percent
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                }
                // Swap under the lock so a loaded engine never keeps mapping a replaced file.
                lock.withLock {
                    if (engineModel == target) closeEngineLocked()
                    target.delete()
                    if (!partial.renameTo(target)) return@withContext ModelImportResult.FAILED
                    // A fresh copy gets a fresh chance even if the old file failed to load.
                    unloadableModels.remove(target.loadKey())
                }
                ModelImportResult.SUCCESS
            } finally {
                partial.delete()
            }
        }

    override suspend fun read(bitmap: Bitmap, cardType: CardType): String? {
        if (installedModel() == null) {
            DevLog.i(TAG, "read ${cardType.name} skipped: no usable model ${modelInventory()}")
            return null
        }
        // Encoded before the call returns: the bitmap belongs to the caller and may
        // be recycled right after.
        val encodeStart = SystemClock.elapsedRealtime()
        val image = withContext(Dispatchers.Default) { encodeForModel(bitmap) }
        val encodeMs = SystemClock.elapsedRealtime() - encodeStart
        val prompt = if (cardType == CardType.BANK_CARD) BANK_CARD_AI_PROMPT else ID_CARD_AI_PROMPT
        return withContext(Dispatchers.IO) {
            lock.withLock {
                if (closed.get()) {
                    DevLog.i(TAG, "read ${cardType.name} skipped: reader closed")
                    return@withLock null
                }
                val trace = AiReadTrace(cardType, bitmap.width, bitmap.height, image, encodeMs, prompt.length)
                val loadStart = SystemClock.elapsedRealtime()
                trace.engineReused = engine != null && engineModel == usableModels().firstOrNull()
                val loaded = try {
                    loadEngine()
                } catch (error: Exception) {
                    trace.loadMs = SystemClock.elapsedRealtime() - loadStart
                    trace.log(outcome = "LOAD_FAILED", error = error)
                    throw error
                } ?: return@withLock null
                trace.loadMs = SystemClock.elapsedRealtime() - loadStart
                trace.model = engineModel?.name
                trace.backend = engineBackend
                val inferStart = SystemClock.elapsedRealtime()
                try {
                    val reply = loaded.createConversation(
                        ConversationConfig(
                            // Greedy decoding: transcription has one right answer.
                            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0),
                            maxOutputToken = MAX_OUTPUT_TOKENS,
                        )
                    ).use { conversation ->
                        val finished = AtomicBoolean(false)
                        val text = coroutineScope {
                            // sendMessage is a blocking native call that ignores coroutine
                            // cancellation; this watchdog stops the decode instead.
                            val watchdog = launch(start = CoroutineStart.UNDISPATCHED) {
                                try {
                                    awaitCancellation()
                                } finally {
                                    if (!finished.get()) {
                                        trace.cancelled = true
                                        runCatching { conversation.cancelProcess() }
                                    }
                                }
                            }
                            try {
                                conversation.sendMessage(
                                    Contents.of(Content.ImageBytes(image.bytes), Content.Text(prompt)),
                                    extraContext = mapOf("enable_thinking" to false),
                                ).toString()
                            } finally {
                                finished.set(true)
                                watchdog.cancel()
                            }
                        }
                        trace.collectStats(conversation, benchmarkEnabled)
                        text
                    }
                    trace.inferMs = SystemClock.elapsedRealtime() - inferStart
                    trace.replyChars = reply.length
                    trace.log(outcome = "OK")
                    reply
                } catch (error: Exception) {
                    trace.inferMs = SystemClock.elapsedRealtime() - inferStart
                    trace.log(outcome = if (trace.cancelled) "CANCELLED" else "INFER_FAILED", error = error)
                    throw error
                }
            }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        // A read holds the lock for seconds; closing from onCleared must not block
        // the main thread, and the native engine must outlive the decode.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            lock.withLock {
                DevLog.d(TAG) { "close engine=${engineModel?.name ?: "none"}" }
                closeEngineLocked()
            }
        }
    }

    /**
     * The loaded engine, or the first installed model that loads. A model whose
     * every backend fails (e.g. a file from an older LiteRT-LM release) is
     * skipped for the rest of the process so later reads do not pay for it again.
     */
    private fun loadEngine(): Engine? {
        val models = usableModels()
        engine?.let { current ->
            if (engineModel == models.firstOrNull()) return current
            closeEngineLocked()
        }
        DevLog.i(TAG, "load ${modelInventory()}")
        var lastError: Exception? = null
        for (model in models) {
            try {
                return createEngine(model).also {
                    engine = it
                    engineModel = model
                }
            } catch (error: Exception) {
                DevLog.w(TAG, "load model=${model.name} unusable on every backend; skipped for this process")
                unloadableModels += model.loadKey()
                lastError = error
            }
        }
        lastError?.let { throw it }
        return null
    }

    /**
     * Backends in speed order. The GPU LLM needs every op supported by the
     * device's OpenCL driver (Gemma 4 E4B is not on an Adreno 730), the vision
     * encoder runs on the GPU almost everywhere, and all-CPU always remains.
     * The combination that worked is remembered for the process.
     */
    private fun createEngine(model: File): Engine {
        val key = model.loadKey()
        val remembered = workingBackends[key]
        val order = BACKEND_COMBINATIONS.indices.sortedByDescending { it == remembered }
        var lastError: Exception? = null
        for (index in order) {
            val (main, vision) = BACKEND_COMBINATIONS[index]()
            val candidate = Engine(
                EngineConfig(
                    modelPath = model.absolutePath,
                    backend = main,
                    visionBackend = vision,
                    maxNumTokens = MAX_NUM_TOKENS,
                    cacheDir = appContext.cacheDir.path,
                )
            )
            val combo = "${main.name}/${vision.name}"
            val startedAt = SystemClock.elapsedRealtime()
            // Benchmark counters (prefill/decode token rates) cost little and only
            // feed the debug trace, so they follow the log switch.
            val benchmark = DevLog.enabled
            try {
                @OptIn(ExperimentalApi::class)
                ExperimentalFlags.enableBenchmark = benchmark
                candidate.initialize()
                workingBackends[key] = index
                engineBackend = combo
                benchmarkEnabled = benchmark
                DevLog.i(
                    TAG,
                    "engine model=${model.name} backend=$combo ready " +
                        "ms=${SystemClock.elapsedRealtime() - startedAt} " +
                        "rememberedBackend=${remembered == index}",
                )
                return candidate
            } catch (error: Exception) {
                DevLog.w(
                    TAG,
                    "engine model=${model.name} backend=$combo failed " +
                        "ms=${SystemClock.elapsedRealtime() - startedAt} ${error.summary()}",
                )
                lastError = error
            } finally {
                @OptIn(ExperimentalApi::class)
                ExperimentalFlags.enableBenchmark = false
            }
        }
        throw checkNotNull(lastError)
    }

    private fun closeEngineLocked() {
        engine?.let { runCatching { it.close() } }
        engine = null
        engineModel = null
        engineBackend = null
        benchmarkEnabled = false
    }

    /** Free space including cache the system would clear for us. */
    private fun allocatableBytes(directory: File): Long {
        val storage = appContext.getSystemService(StorageManager::class.java) ?: return directory.usableSpace
        return runCatching { storage.getAllocatableBytes(storage.getUuidForPath(directory)) }
            .getOrDefault(directory.usableSpace)
    }

    /** Installed / skipped model names and sizes for the trace; file names only. */
    private fun modelInventory(): String {
        val installed = installedCardAiModels(modelDirectory())
        return "abi64=${Build.SUPPORTED_64_BIT_ABIS.joinToString(",")} installed=" +
            installed.joinToString(",", "[", "]") { "${it.name}(${it.length() shr 20}MB)" } +
            " skipped=" + installed.filter { it.loadKey() in unloadableModels }
                .joinToString(",", "[", "]") { it.name }
    }

    /**
     * Redacted per-read diagnostics. Sizes, timings, token counts and the
     * outcome only: never the prompt reply, which holds card data.
     */
    private class AiReadTrace(
        val cardType: CardType,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val image: EncodedImage,
        val encodeMs: Long,
        val promptChars: Int,
    ) {
        var model: String? = null
        var backend: String? = null
        var engineReused = false
        var loadMs = 0L
        var inferMs = 0L
        var replyChars = 0
        @Volatile
        var cancelled = false
        private var stats = ""

        fun collectStats(conversation: Conversation, benchmark: Boolean) {
            stats = buildString {
                runCatching { conversation.getTokenCount() }.getOrNull()?.let { append(" kvTokens=").append(it) }
                if (benchmark) {
                    @OptIn(ExperimentalApi::class)
                    runCatching { conversation.getBenchmarkInfo() }.getOrNull()?.let { info ->
                        append(" prefillTokens=").append(info.lastPrefillTokenCount)
                        append(" prefillTps=").append(info.lastPrefillTokensPerSecond.roundToInt())
                        append(" decodeTokens=").append(info.lastDecodeTokenCount)
                        append(" decodeTps=").append(info.lastDecodeTokensPerSecond.roundToInt())
                        append(" ttftMs=").append((info.timeToFirstTokenInSecond * 1000).roundToInt())
                    }
                }
            }
        }

        fun log(outcome: String, error: Exception? = null) {
            val line = buildString {
                append("read ").append(cardType.name).append(' ').append(outcome)
                append(" model=").append(model ?: "-")
                append(" backend=").append(backend ?: "-")
                append(" src=").append(sourceWidth).append('x').append(sourceHeight)
                append(" sent=").append(image.width).append('x').append(image.height)
                append(" png=").append(image.bytes.size shr 10).append("KB")
                append(" promptChars=").append(promptChars)
                append(" encodeMs=").append(encodeMs)
                append(" loadMs=").append(loadMs).append(if (engineReused) "(reused)" else "")
                append(" inferMs=").append(inferMs)
                append(" replyChars=").append(replyChars)
                append(stats)
                error?.let { append(' ').append(it.summary()) }
            }
            if (error == null) DevLog.i(TAG, line) else DevLog.w(TAG, line)
        }
    }

    private class EncodedImage(val bytes: ByteArray, val width: Int, val height: Int)

    private fun encodeForModel(bitmap: Bitmap): EncodedImage {
        val longSide = max(bitmap.width, bitmap.height)
        val scaled = if (longSide > MAX_IMAGE_LONG_SIDE) {
            val ratio = MAX_IMAGE_LONG_SIDE.toFloat() / longSide
            bitmap.scale((bitmap.width * ratio).toInt().coerceAtLeast(1), (bitmap.height * ratio).toInt().coerceAtLeast(1))
        } else {
            bitmap
        }
        return try {
            ByteArrayOutputStream().use { output ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, output)
                EncodedImage(output.toByteArray(), scaled.width, scaled.height)
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private companion object {
        const val TAG = "CardScanAi"
        // Matches the Gallery app's Gemma 4 setting; an image costs ~280 tokens.
        const val MAX_NUM_TOKENS = 4000
        const val MAX_OUTPUT_TOKENS = 256
        // The engine resizes to its own ~1008 px patch grid; larger input only costs encoding time.
        const val MAX_IMAGE_LONG_SIDE = 1024
        const val IMPORT_BUFFER_BYTES = 1 shl 20
        const val IMPORT_SPACE_MARGIN_BYTES = 256L shl 20

        val BACKEND_COMBINATIONS = listOf<() -> Pair<Backend, Backend>>(
            { Backend.GPU() to Backend.GPU() },
            { Backend.CPU() to Backend.GPU() },
            { Backend.CPU() to Backend.CPU() },
        )

        // Process-wide: a reader lives only as long as one scan screen.
        val workingBackends = ConcurrentHashMap<String, Int>()
        val unloadableModels: MutableSet<String> = ConcurrentHashMap.newKeySet()

        /** Identifies one file version, so a replaced model is tried again. */
        fun File.loadKey(): String = "$absolutePath:${length()}:${lastModified()}"
    }
}

/**
 * Exception class plus the first lines of its message. LiteRT-LM messages carry
 * native status chains and file paths, never model output.
 */
private fun Throwable.summary(): String =
    "${javaClass.simpleName}: " +
        message.orEmpty().lineSequence().map(String::trim).filter(String::isNotEmpty).take(4).joinToString(" | ")
