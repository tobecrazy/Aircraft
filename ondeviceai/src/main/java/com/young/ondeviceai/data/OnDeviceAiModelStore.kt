package com.young.ondeviceai.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import androidx.annotation.VisibleForTesting
import com.google.ai.edge.litertlm.ModelInfo
import com.google.ai.edge.litertlm.ModelType
import com.young.ondeviceai.utils.AiLog
import com.young.ondeviceai.utils.AiPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Models the card prompts were written for, in preference order. Both are the
 * `litert-community` Gemma 4 builds with a vision encoder; E4B reads small
 * glyphs better, E2B loads faster. They are listed even when not installed, so
 * the settings screen can say what to import; any other valid model file in
 * the folder works too.
 */
internal val SUPPORTED_CARD_AI_MODELS = listOf("gemma-4-E4B-it.litertlm", "gemma-4-E2B-it.litertlm")

private const val MODEL_EXTENSION = ".litertlm"

/** Every non-empty `.litertlm` file in [directory], recommended models first, then by name (any case). */
internal fun installedCardAiModels(directory: File?): List<File> {
    if (directory == null) return emptyList()
    return directory.listFiles().orEmpty()
        .filter { it.isFile && it.length() > 0 && isModelFileName(it.name) }
        .sortedWith(compareBy({ recommendationRank(it.name) }, { it.name.lowercase() }))
}

/**
 * Load order for the scanner: the user's [selected] model first, then the
 * recommended order. The reader falls through the list when a model fails to
 * load, so a selection never leaves the scanner without a model.
 */
internal fun orderCardAiModels(names: List<String>, selected: String?): List<String> =
    names.sortedWith(compareBy({ it != selected }, { recommendationRank(it) }, { it.lowercase() }))

/** A picked or listed name the store accepts: a plain `.litertlm` file name, no path. */
internal fun isModelFileName(name: String): Boolean =
    name.endsWith(MODEL_EXTENSION, ignoreCase = true) &&
        name.length > MODEL_EXTENSION.length &&
        !name.startsWith('.') &&
        '/' !in name && '\\' !in name

private fun recommendationRank(name: String): Int =
    SUPPORTED_CARD_AI_MODELS.indexOf(name).takeIf { it >= 0 } ?: SUPPORTED_CARD_AI_MODELS.size

enum class ModelImportResult {
    SUCCESS,

    /** The same model is already installed and working; it was kept and nothing was copied. */
    ALREADY_INSTALLED,
    UNSUPPORTED_FILE,
    INVALID_MODEL,
    NO_SPACE,
    FAILED,
}

/** Why an installed model file cannot read card images. */
enum class ModelProblem { NOT_LLM, NO_VISION, UNREADABLE }

/** One model file as the settings screen shows it. */
data class OnDeviceAiModel(
    val fileName: String,
    /** 0 when not installed. */
    val sizeBytes: Long,
    val installed: Boolean,
    /** Null when the file is a language model that accepts images; otherwise why it is not. */
    val problem: ModelProblem? = null,
    /** Valid, but every backend failed to load this file version on this device. */
    val unusable: Boolean = false,
    /** The model the card scanner loads next. */
    val active: Boolean = false,
    /** The user switched to this model explicitly. */
    val selected: Boolean = false,
) {
    /** Any valid, loadable model the scanner is not already using. */
    val canSwitchTo: Boolean get() = installed && problem == null && !unusable && !active
}

/** Reads a model file's metadata (not its weights) to tell whether it can read card images. */
fun interface ModelInspector {
    /** Null when [model] is a language model with image input. */
    fun problemOf(model: File): ModelProblem?
}

/** [ModelInspector] over LiteRT-LM's `ModelInfo`: about 0.3 s per file, no weights loaded. */
internal object LiteRtModelInspector : ModelInspector {
    override fun problemOf(model: File): ModelProblem? = try {
        ModelInfo.from(model.absolutePath).use { info ->
            when {
                info.modelType != ModelType.LLM -> ModelProblem.NOT_LLM
                !info.inputModalities().vision -> ModelProblem.NO_VISION
                else -> null
            }
        }
    } catch (_: Exception) {
        ModelProblem.UNREADABLE
    } catch (_: LinkageError) {
        // Native runtime missing (non-arm64); the screen reports the device as unsupported anyway.
        ModelProblem.UNREADABLE
    }
}

/** Model files on disk; the seam the settings and scanner ViewModels are tested through. */
interface AiModelStore {
    /** False when this device cannot run the model at all (non-arm64 ABI). */
    val isSupported: Boolean

    /** Absolute path of the model folder, or null when shared storage is unavailable. */
    fun directoryPath(): String?

    /** The recommended models plus every model file in the folder, with their status. */
    fun models(): List<OnDeviceAiModel>

    /** Valid installed models the scanner may load, the one to load first at the head. */
    fun usableModels(): List<File>

    /** Makes [fileName] the scanner's model; false when it is not a valid, loadable model. */
    suspend fun select(fileName: String): Boolean

    /** Records that no backend could load this version of [model] on this device. */
    fun markUnloadable(model: File)

    /** Copies a picked model file into the model folder, reporting 0–100 progress. */
    suspend fun import(source: Uri, onProgress: (Int) -> Unit): ModelImportResult

    /** Deletes an installed model; false when it was not removed. */
    suspend fun delete(fileName: String): Boolean
}

/**
 * Side-loaded `.litertlm` files in the app-specific external files folder
 * (`Android/data/<package>/files/`), which needs no storage permission. Files
 * come from [import] or from `adb shell cp` after the app has created the
 * folder (a folder created by the shell is unreadable for the app).
 *
 * A model is valid when its metadata says it is a language model that accepts
 * images; the result is cached per file version ([loadKey]). A valid model can
 * still fail to load on a given device (an op its GPU driver lacks, a graph the
 * CPU runtime cannot prepare); [markUnloadable] keeps that verdict in [AiPrefs]
 * until the file changes or the app is updated, so later launches neither offer
 * it nor spend seconds retrying it. The user's choice ([select]) is kept in
 * [AiPrefs] and only reorders [usableModels]: when the chosen model is deleted
 * or fails to load, the scanner falls back to the next.
 *
 * Replacing or deleting a file a loaded engine still maps is safe: the old
 * inode lives until the engine closes, and the reader compares [loadKey]s, so
 * it reloads instead of reusing an engine built from a replaced file.
 */
class OnDeviceAiModelStore(
    context: Context,
    private val inspector: ModelInspector = LiteRtModelInspector,
    override val isSupported: Boolean = "arm64-v8a" in Build.SUPPORTED_64_BIT_ABIS,
) : AiModelStore {

    private val appContext = context.applicationContext
    private val prefs = AiPrefs(appContext)

    private fun directory(): File? = appContext.getExternalFilesDir(null)

    override fun directoryPath(): String? = directory()?.absolutePath

    override fun models(): List<OnDeviceAiModel> {
        val installed = installedCardAiModels(directory()).associateBy { it.name }
        val selected = prefs.getSelectedCardAiModel()
        val active = usableModels().firstOrNull()?.name
        val names = (SUPPORTED_CARD_AI_MODELS + installed.keys).distinct()
            .sortedWith(compareBy({ recommendationRank(it) }, { it.lowercase() }))
        return names.map { name ->
            val file = installed[name]
            if (file == null) {
                OnDeviceAiModel(fileName = name, sizeBytes = 0L, installed = false)
            } else {
                OnDeviceAiModel(
                    fileName = name,
                    sizeBytes = file.length(),
                    installed = true,
                    problem = problemOf(file),
                    unusable = isUnloadable(file),
                    active = name == active,
                    selected = name == selected,
                )
            }
        }
    }

    override fun usableModels(): List<File> {
        if (!isSupported) return emptyList()
        val candidates = installedCardAiModels(directory())
            .filter { problemOf(it) == null && !isUnloadable(it) }
            .associateBy { it.name }
        return orderCardAiModels(candidates.keys.toList(), prefs.getSelectedCardAiModel())
            .mapNotNull(candidates::get)
    }

    override suspend fun select(fileName: String): Boolean = withContext(Dispatchers.IO) {
        val model = models().firstOrNull { it.fileName == fileName }
        val accepted = model != null && model.installed && model.problem == null && !model.unusable
        if (accepted) prefs.setSelectedCardAiModel(fileName)
        AiLog.i(TAG, "select model=$fileName accepted=$accepted")
        accepted
    }

    override fun markUnloadable(model: File) {
        val entry = model.unloadableEntry()
        updateUnloadable { it += entry }
        AiLog.i(TAG, "model=${model.name} marked unloadable until the file changes or the app is updated")
    }

    override suspend fun import(source: Uri, onProgress: (Int) -> Unit): ModelImportResult {
        val startedAt = SystemClock.elapsedRealtime()
        var picked: String? = null
        var copiedBytes = -1L
        val result = try {
            copy(source, onProgress, onPicked = { name, size -> picked = "$name(${size shr 20}MB)" }) {
                copiedBytes = it
            }
        } catch (error: Exception) {
            AiLog.w(TAG, "import FAILED picked=${picked ?: "-"} ${error.summary()}")
            throw error
        }
        AiLog.i(
            TAG,
            "import $result picked=${picked ?: "-"} copiedMB=${if (copiedBytes < 0) "-" else copiedBytes shr 20} " +
                "ms=${SystemClock.elapsedRealtime() - startedAt}",
        )
        return result
    }

    override suspend fun delete(fileName: String): Boolean = withContext(Dispatchers.IO) {
        if (!isModelFileName(fileName)) return@withContext false
        val file = directory()?.let { File(it, fileName) }?.takeIf(File::isFile) ?: return@withContext false
        val entry = file.unloadableEntry()
        val key = file.loadKey()
        val deleted = file.delete()
        if (deleted) {
            updateUnloadable { it -= entry }
            problems.remove(key)
            if (prefs.getSelectedCardAiModel() == fileName) prefs.setSelectedCardAiModel(null)
        }
        AiLog.i(TAG, "delete model=$fileName deleted=$deleted")
        deleted
    }

    private fun problemOf(file: File): ModelProblem? =
        problems.getOrPut(file.loadKey()) { ProblemCheck(inspector.problemOf(file)) }.problem

    /**
     * Install time of this app build: a load failure is recorded against it, so an
     * update (which may bring a LiteRT-LM release that loads the model) retries.
     */
    private val installStamp: Long by lazy {
        runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).lastUpdateTime }
            .getOrDefault(0L)
    }

    private fun File.unloadableEntry(): String = "${loadKey()}|$installStamp"

    private fun isUnloadable(file: File): Boolean = file.unloadableEntry() in prefs.getUnloadableCardAiModels()

    /** Edits the recorded failures, dropping any from an earlier install of the app. */
    private fun updateUnloadable(edit: (MutableSet<String>) -> Unit) = synchronized(unloadableLock) {
        val entries = prefs.getUnloadableCardAiModels().filterTo(mutableSetOf()) { it.endsWith("|$installStamp") }
        edit(entries)
        prefs.setUnloadableCardAiModels(entries)
    }

    private suspend fun copy(
        source: Uri,
        onProgress: (Int) -> Unit,
        onPicked: (String?, Long) -> Unit,
        onCopied: (Long) -> Unit,
    ): ModelImportResult = withContext(Dispatchers.IO) {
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
        val fileName = name?.takeIf(::isModelFileName)
            ?: return@withContext ModelImportResult.UNSUPPORTED_FILE
        val directory = directory() ?: return@withContext ModelImportResult.FAILED
        val existing = File(directory, fileName)
        // An imported model is kept across launches and updates, so picking it again
        // must not copy gigabytes for nothing. Size is the only cheap identity, and a
        // stale build can share it with a current one, so a copy that is invalid or
        // failed to load is still replaced.
        if (size > 0 && existing.isFile && existing.length() == size &&
            problemOf(existing) == null && !isUnloadable(existing)
        ) {
            return@withContext ModelImportResult.ALREADY_INSTALLED
        }
        if (size > 0 && allocatableBytes(directory) < size + IMPORT_SPACE_MARGIN_BYTES) {
            return@withContext ModelImportResult.NO_SPACE
        }
        val partial = File(directory, ".$fileName.part")
        val target = existing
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
            // Validated before it replaces anything: a wrong pick must not cost the
            // user the model already installed under the same name.
            if (inspector.problemOf(partial) != null) return@withContext ModelImportResult.INVALID_MODEL
            target.delete()
            if (!partial.renameTo(target)) return@withContext ModelImportResult.FAILED
            // A fresh copy gets a fresh chance even if the old file failed to load.
            val entry = target.unloadableEntry()
            updateUnloadable { it -= entry }
            ModelImportResult.SUCCESS
        } finally {
            partial.delete()
        }
    }

    /** Free space including cache the system would clear for us. */
    private fun allocatableBytes(directory: File): Long {
        val storage = appContext.getSystemService(StorageManager::class.java) ?: return directory.usableSpace
        return runCatching { storage.getAllocatableBytes(storage.getUuidForPath(directory)) }
            .getOrDefault(directory.usableSpace)
    }

    /** Wraps a nullable result so it can live in a [ConcurrentHashMap]. */
    private class ProblemCheck(val problem: ModelProblem?)

    internal companion object {
        private const val TAG = "CardScanAi"
        private const val IMPORT_BUFFER_BYTES = 1 shl 20
        private const val IMPORT_SPACE_MARGIN_BYTES = 256L shl 20

        private val unloadableLock = Any()

        // Metadata checks per file version; a file is only inspected once per process.
        private val problems = ConcurrentHashMap<String, ProblemCheck>()

        @VisibleForTesting
        fun clearProcessState() {
            problems.clear()
        }

        /** Identifies one file version, so a replaced model is tried again. */
        fun File.loadKey(): String = "$absolutePath:${length()}:${lastModified()}"
    }
}

/**
 * Exception class plus the first lines of its message. LiteRT-LM messages carry
 * native status chains and file paths, never model output.
 */
internal fun Throwable.summary(): String =
    "${javaClass.simpleName}: " +
        message.orEmpty().lineSequence().map(String::trim).filter(String::isNotEmpty).take(4).joinToString(" | ")
