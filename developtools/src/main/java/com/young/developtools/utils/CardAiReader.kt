package com.young.developtools.utils

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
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
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.SamplerConfig
import com.young.developtools.data.CardType
import com.young.developtools.utils.OnDeviceAiModelStore.Companion.loadKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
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
 * [CardAiReader] backed by LiteRT-LM and the Gemma 4 `.litertlm` files that
 * [store] manages (imported on the on-device AI model settings screen).
 *
 * The engine loads lazily on the first read (several seconds) and is reused
 * until [close]. Every native call runs under one [Mutex], so an engine is
 * never closed while it is decoding.
 */
class GemmaCardReader(
    context: Context,
    private val store: AiModelStore = OnDeviceAiModelStore(context),
) : CardAiReader {

    private val appContext = context.applicationContext
    private val lock = Mutex()
    private var engine: Engine? = null
    private var engineModel: File? = null
    // Path plus size and mtime: a re-imported file at the same path gets a new engine.
    private var engineKey: String? = null
    private var engineBackend: String? = null
    private var benchmarkEnabled = false
    private val closed = AtomicBoolean(false)

    override val isSupported: Boolean get() = store.isSupported

    override fun installedModel(): File? = store.usableModels().firstOrNull()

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
                trace.engineReused = engine != null && engineKey == store.usableModels().firstOrNull()?.loadKey()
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
     * every backend fails (an older file, or one this device's GPU driver or CPU
     * runtime cannot prepare) is recorded in [store], so neither this nor a later
     * launch pays for it again until the file changes or the app is updated.
     */
    private fun loadEngine(): Engine? {
        val models = store.usableModels()
        engine?.let { current ->
            if (engineKey == models.firstOrNull()?.loadKey()) return current
            closeEngineLocked()
        }
        DevLog.i(TAG, "load ${modelInventory()}")
        var lastError: Exception? = null
        for (model in models) {
            try {
                return createEngine(model).also {
                    engine = it
                    engineModel = model
                    engineKey = model.loadKey()
                }
            } catch (error: Exception) {
                DevLog.w(TAG, "load model=${model.name} unusable on every backend; skipped")
                store.markUnloadable(model)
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
        Engine.setNativeMinLogSeverity(LogSeverity.ERROR) // Hide log for TUI app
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
                //initialize engine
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
        engineKey = null
        engineBackend = null
        benchmarkEnabled = false
    }

    /** Installed / skipped model names and sizes for the trace; file names only. */
    private fun modelInventory(): String {
        val installed = store.models().filter { it.installed }
        return "abi64=${Build.SUPPORTED_64_BIT_ABIS.joinToString(",")} installed=" +
            installed.joinToString(",", "[", "]") { "${it.fileName}(${it.sizeBytes shr 20}MB)" } +
            " skipped=" + installed.filter { it.unusable }.joinToString(",", "[", "]") { it.fileName }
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

        val BACKEND_COMBINATIONS = listOf<() -> Pair<Backend, Backend>>(
            { Backend.GPU() to Backend.GPU() },
            { Backend.CPU() to Backend.GPU() },
            { Backend.CPU() to Backend.CPU() },
        )

        // Process-wide: a reader lives only as long as one scan screen.
        val workingBackends = ConcurrentHashMap<String, Int>()
    }
}
