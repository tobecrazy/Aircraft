package com.young.ondeviceai.utils

import com.young.foundation.AppLog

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
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ToolProvider
import com.young.ondeviceai.data.AiModelStore
import com.young.ondeviceai.data.ChatAccelerator
import com.young.ondeviceai.data.ChatConfig
import com.young.ondeviceai.data.ChatMessageRecord
import com.young.ondeviceai.data.ModelCapabilities
import com.young.ondeviceai.data.OnDeviceAiModelStore
import com.young.ondeviceai.data.OnDeviceAiModelStore.Companion.loadKey
import com.young.ondeviceai.data.summary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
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
 * On-device multimodal reader backed by LiteRT-LM. Callers own the prompt and
 * the redacted trace label, so the engine stays card-neutral; the card scanner
 * adds its Gemma prompts in `:developtools`. Returns the model's raw reply;
 * nothing leaves the device, and replies must never be logged or persisted.
 */
interface OnDeviceAiReader {
    /** False when this device cannot run the model at all (non-arm64 ABI). */
    val isSupported: Boolean

    /** The model the next read loads, or null when none is installed and usable. */
    fun installedModel(): File?

    /**
     * Reads [bitmap] with [prompt]; [label] names the request in the redacted
     * trace only. Null when no model is installed. Blocks for seconds.
     */
    suspend fun read(bitmap: Bitmap, prompt: String, label: String): String?

    /** Releases the engine once any in-flight read has finished. */
    fun close()
}

/**
 * Tools one chat turn may call, plus the key that identifies them: a different
 * key rebuilds the native conversation, because tools are fixed at creation.
 */
data class ChatToolset(val key: String, val providers: List<ToolProvider>) {
    companion object {
        /** Plain chat: no tool calling, and the model's own tool syntax stays off. */
        val NONE = ChatToolset("", emptyList())
    }
}

/**
 * Multi-turn text chat over the installed models, used by the local AI chat
 * screen. One instance keeps one conversation (so follow-up questions see the
 * earlier turns) until [resetConversation]. Replies are streamed as text
 * deltas; prompts and replies must never be logged or persisted.
 */
interface OnDeviceAiChat {
    /** False when this device cannot run the model at all (non-arm64 ABI). */
    val isSupported: Boolean

    /** File name of the model the next message loads, or null when none is usable. */
    fun installedModelName(): String?

    /** Chat-usable model file names, the one that loads first at the head. */
    fun chatModelNames(): List<String> = emptyList()

    /** Switches the chat model; false when that file cannot chat. */
    fun selectChatModel(name: String): Boolean = false

    /**
     * What the chat model can do. A text-only model can chat; one without tool
     * calling can never trigger a skill, so the screen disables the chip instead
     * of promising a feature that will not fire.
     */
    fun installedModelCapabilities(): ModelCapabilities = ModelCapabilities(vision = true, tools = false)

    /**
     * Sends [prompt] with an optional [image] in the current conversation,
     * calling [onDelta] with each generated text chunk. [history] seeds a new
     * conversation when [config] changed or the chat was reset, so earlier
     * turns stay in context. Returns the full reply, or null when no model is
     * installed. Blocks until the model finishes.
     */
    suspend fun chat(
        prompt: String,
        image: Bitmap?,
        config: ChatConfig,
        history: List<ChatMessageRecord>,
        resetContext: Boolean = false,
        tools: ChatToolset = ChatToolset.NONE,
        onDelta: (String) -> Unit,
    ): String?

    /** Releases the engine once any in-flight chat has finished. */
    fun close()
}

/**
 * [OnDeviceAiReader] backed by the Gemma `.litertlm` files that [store]
 * manages (imported on the on-device AI model settings screen).
 *
 * The engine loads lazily on the first read (several seconds) and is reused
 * until [close]. Every native call runs under one [Mutex], so an engine is
 * never closed while it is decoding.
 */
class GemmaOnDeviceReader(
    context: Context,
    private val store: AiModelStore = OnDeviceAiModelStore(context),
) : OnDeviceAiReader, OnDeviceAiChat {

    private val appContext = context.applicationContext
    private val lock = Mutex()
    private var engine: Engine? = null
    private var engineModel: File? = null
    // Path plus size and mtime: a re-imported file at the same path gets a new engine.
    private var engineKey: String? = null
    private var engineAccelerator: ChatAccelerator = ChatAccelerator.GPU
    private var engineBackend: String? = null
    private var benchmarkEnabled = false
    private val closed = AtomicBoolean(false)

    // The chat screen's conversation, kept for follow-up turns. Native, so it is
    // only touched under [lock] and only while its engine is the loaded one.
    @Volatile
    private var conversation: Conversation? = null
    private var conversationEngineKey: String? = null

    override val isSupported: Boolean get() = store.isSupported

    override fun installedModel(): File? = store.usableModels().firstOrNull()

    override suspend fun read(bitmap: Bitmap, prompt: String, label: String): String? {
        if (installedModel() == null) {
            AppLog.i(TAG, "read $label skipped: no usable model ${modelInventory()}")
            return null
        }
        // Encoded before the call returns: the bitmap belongs to the caller and may
        // be recycled right after.
        val encodeStart = SystemClock.elapsedRealtime()
        val image = withContext(Dispatchers.Default) { encodeForModel(bitmap) }
        val encodeMs = SystemClock.elapsedRealtime() - encodeStart
        return withContext(Dispatchers.IO) {
            lock.withLock {
                if (closed.get()) {
                    AppLog.i(TAG, "read $label skipped: reader closed")
                    return@withLock null
                }
                val trace = AiReadTrace(label, bitmap.width, bitmap.height, image, encodeMs, prompt.length)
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

    override fun installedModelName(): String? = store.chatModelName()

    override fun chatModelNames(): List<String> = store.chatModels().map { it.name }

    // The engine key compares the model file, so the next chat reloads it; no
    // native conversation is closed while a decode may be running.
    override fun selectChatModel(name: String): Boolean = store.setChatModel(name)

    override fun installedModelCapabilities(): ModelCapabilities =
        store.chatModels().firstOrNull()?.let(store::capabilitiesOf) ?: ModelCapabilities.TEXT_ONLY

    override suspend fun chat(
        prompt: String,
        image: Bitmap?,
        config: ChatConfig,
        history: List<ChatMessageRecord>,
        resetContext: Boolean,
        tools: ChatToolset,
        onDelta: (String) -> Unit,
    ): String? {
        // Chat accepts text-only models; the scanner's own list still requires vision.
        val chatModels = store.chatModels()
        if (chatModels.isEmpty()) {
            AppLog.i(TAG, "chat skipped: no chat model " + modelInventory())
            return null
        }
        // Encoded before the call suspends: the bitmap belongs to the caller.
        val encoded = image?.let { withContext(Dispatchers.Default) { encodeForModel(it) } }
        return withContext(Dispatchers.IO) {
            lock.withLock {
                if (closed.get()) {
                    AppLog.i(TAG, "chat skipped: reader closed")
                    return@withLock null
                }
                val loadStart = SystemClock.elapsedRealtime()
                val loaded = try {
                    loadEngine(config.accelerator, chatModels)
                } catch (error: Exception) {
                    AppLog.w(TAG, "chat LOAD_FAILED ms=" + (SystemClock.elapsedRealtime() - loadStart) + " " + error.summary())
                    throw error
                } ?: return@withLock null
                val loadMs = SystemClock.elapsedRealtime() - loadStart
                // The screen opened another chat or cleared this one: drop the
                // native conversation so it is rebuilt from the sent history.
                if (resetContext) closeConversationLocked()
                val active = openConversation(loaded, config, history, tools)
                val contents = if (encoded == null) {
                    Contents.of(Content.Text(prompt))
                } else {
                    Contents.of(Content.ImageBytes(encoded.bytes), Content.Text(prompt))
                }
                val startedAt = SystemClock.elapsedRealtime()
                val reply = StringBuilder()
                var toolCallCount = 0
                val toolCallNames = mutableSetOf<String>()
                try {
                    active.sendMessageAsync(
                        contents,
                        extraContext = mapOf("enable_thinking" to false),
                    ).collect { message ->
                        val chunk = message.contents.contents.joinToString("") { content ->
                            (content as? Content.Text)?.text.orEmpty()
                        }
                        // Redacted shape of every streamed message: roles, part types,
                        // lengths and tool NAMES. Arguments and text never reach a log.
                        val names = message.toolCalls.map { it.name }
                        if (names.isNotEmpty()) {
                            toolCallCount += names.size
                            toolCallNames += names
                        }
                        AppLog.d(TAG) {
                            "chat msg role=" + message.role.name +
                                " parts=" + message.contents.contents.joinToString(",") { it.javaClass.simpleName } +
                                " textChars=" + chunk.length +
                                " toolCalls=" + names.size +
                                if (names.isEmpty()) "" else " names=" + names.joinToString(",")
                        }
                        if (chunk.isEmpty()) return@collect
                        reply.append(chunk)
                        onDelta(chunk)
                    }
                } catch (cancellation: CancellationException) {
                    // The coroutine was stopped: end the native decode as well.
                    runCatching { active.cancelProcess() }
                    AppLog.i(
                        TAG,
                        "chat CANCELLED model=" + activeModelName() +
                            " inferMs=" + (SystemClock.elapsedRealtime() - startedAt) +
                            " replyChars=" + reply.length,
                    )
                    throw cancellation
                } catch (error: Exception) {
                    AppLog.w(
                        TAG,
                        "chat INFER_FAILED model=" + activeModelName() +
                            " inferMs=" + (SystemClock.elapsedRealtime() - startedAt) +
                            " replyChars=" + reply.length + " " + error.summary(),
                    )
                    throw error
                }
                // Counts and timings only: the prompt and reply hold user data.
                AppLog.i(
                    TAG,
                    "chat OK model=" + activeModelName() + " loadMs=" + loadMs +
                        " inferMs=" + (SystemClock.elapsedRealtime() - startedAt) +
                        " promptChars=" + prompt.length + " image=" + (encoded != null) +
                        " replyChars=" + reply.length +
                        " autoTools=" + AUTOMATIC_TOOL_CALLING +
                        " toolCalls=" + toolCallCount +
                        if (toolCallNames.isEmpty()) "" else " toolNames=" + toolCallNames.joinToString(","),
                )
                reply.toString()
            }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        // A read holds the lock for seconds; closing from onCleared must not block
        // the main thread, and the native engine must outlive the decode.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            lock.withLock {
                AppLog.d(TAG) { "close engine=${engineModel?.name ?: "none"}" }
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
    private fun loadEngine(
        accelerator: ChatAccelerator = ChatAccelerator.GPU,
        models: List<File> = store.usableModels(),
    ): Engine? {
        engine?.let { current ->
            if (engineKey == models.firstOrNull()?.loadKey() && engineAccelerator == accelerator) return current
            closeEngineLocked()
        }
        AppLog.i(TAG, "load " + modelInventory() + " accelerator=" + accelerator.name)
        var lastError: Exception? = null
        for (model in models) {
            try {
                return createEngine(model, accelerator).also {
                    engine = it
                    engineModel = model
                    engineKey = model.loadKey()
                    engineAccelerator = accelerator
                }
            } catch (error: Exception) {
                AppLog.w(TAG, "load model=" + model.name + " unusable on every backend; skipped")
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
    private fun createEngine(model: File, accelerator: ChatAccelerator): Engine {
        // Remembering the working combination is per model and preferred accelerator.
        val key = model.loadKey() + "#" + accelerator.name
        val remembered = workingBackends[key]
        val combinations = BACKEND_COMBINATIONS.map { it() }
        // CPU pins the all-CPU graph; GPU keeps the speed-ordered list, which
        // still falls back to CPU when the device's OpenCL driver rejects it.
        val order = combinations.indices
            .filter { index ->
                accelerator == ChatAccelerator.GPU ||
                    (combinations[index].first.name == "CPU" && combinations[index].second.name == "CPU")
            }
            .sortedByDescending { it == remembered }
        var lastError: Exception? = null
        Engine.setNativeMinLogSeverity(LogSeverity.ERROR) // Hide log for TUI app
        for (index in order) {
            val [main, vision] = combinations[index]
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
            val benchmark = AppLog.enabled
            try {
                @OptIn(ExperimentalApi::class)
                ExperimentalFlags.enableBenchmark = benchmark
                //initialize engine
                candidate.initialize()
                workingBackends[key] = index
                engineBackend = combo
                benchmarkEnabled = benchmark
                AppLog.i(
                    TAG,
                    "engine model=${model.name} backend=$combo ready " +
                        "ms=${SystemClock.elapsedRealtime() - startedAt} " +
                        "rememberedBackend=${remembered == index}",
                )
                return candidate
            } catch (error: Exception) {
                AppLog.w(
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

    /**
     * The one conversation follow-up turns continue in. A model switch, a
     * settings change or a failed load starts a fresh one; [history] is replayed
     * into it so earlier turns stay in context.
     */
    private fun openConversation(
        engine: Engine,
        config: ChatConfig,
        history: List<ChatMessageRecord>,
        tools: ChatToolset,
    ): Conversation {
        // Tools are fixed at creation, so the key has to cover them too.
        val key = (engineKey ?: "") + "|" + config.conversationKey() + "|tools=" + tools.key
        conversation?.let { current ->
            if (current.isAlive && conversationEngineKey == key) return current
            closeConversationLocked()
        }
        val system = config.systemPrompt.takeIf { it.isNotBlank() }
            ?.let { Contents.of(Content.Text(it)) }
        return engine.createConversation(
            ConversationConfig(
                systemInstruction = system,
                initialMessages = history.map { record ->
                    if (record.fromUser) {
                        Message.user(record.text)
                    } else {
                        Message.model(Contents.of(Content.Text(record.text)))
                    }
                },
                samplerConfig = SamplerConfig(
                    topK = config.topK,
                    topP = config.topP.toDouble(),
                    temperature = config.temperature.toDouble(),
                ),
                maxOutputToken = config.maxTokens,
                tools = tools.providers,
                // The library runs the tool and feeds its result back on the same
                // turn. [AUTOMATIC_TOOL_CALLING] stays true in production; false is a
                // diagnostic that declares the tools without executing them, so a read
                // can show whether a model emits tool calls at all.
                automaticToolCalling = AUTOMATIC_TOOL_CALLING && tools.providers.isNotEmpty(),
            )
        ).also {
            conversation = it
            conversationEngineKey = key
        }
    }

    private fun activeModelName(): String = engineModel?.name ?: "-"

    private fun closeConversationLocked() {
        conversation?.let { runCatching { it.close() } }
        conversation = null
        conversationEngineKey = null
    }

    private fun closeEngineLocked() {
        closeConversationLocked()
        engine?.let { runCatching { it.close() } }
        engine = null
        engineModel = null
        engineKey = null
        engineBackend = null
        engineAccelerator = ChatAccelerator.GPU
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
        val label: String,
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
                append("read ").append(label).append(' ').append(outcome)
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
            if (error == null) AppLog.i(TAG, line) else AppLog.w(TAG, line)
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
        /**
         * True: the library executes the tool and feeds the result back. False is a
         * diagnostic that keeps the tools declared but only reports the model's tool
         * calls in the trace, which is how `ToolCallDiagnosticTest` inspects a model.
         */
        const val AUTOMATIC_TOOL_CALLING = true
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
