package com.young.ondeviceai.data

import com.young.foundation.AppLog

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import androidx.annotation.VisibleForTesting
import com.google.ai.edge.litertlm.ModelInfo
import com.google.ai.edge.litertlm.ModelType
import com.young.ondeviceai.utils.AiPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private const val MODEL_EXTENSION = ".litertlm"
private const val PART_SUFFIX = ".part"

/** In-progress transfer of [fileName]; the dot prefix keeps it out of [installedCardAiModels]. */
internal fun partialFile(directory: File, fileName: String): File = File(directory, ".$fileName$PART_SUFFIX")

/** True for a kept, incomplete transfer, never for an installed model file. */
internal fun isPartialFileName(name: String): Boolean =
    name.startsWith('.') && name.endsWith(PART_SUFFIX) && name.length > 1 + PART_SUFFIX.length

/**
 * Every non-empty `.litertlm` file in [directory], models listed by [catalog]
 * first in its order, then by name (any case).
 */
internal fun installedCardAiModels(directory: File?, catalog: CardAiModelCatalog): List<File> {
    if (directory == null) return emptyList()
    return directory.listFiles().orEmpty()
        .filter { it.isFile && it.length() > 0 && isModelFileName(it.name) }
        .sortedWith(compareBy({ catalog.rank(it.name) }, { it.name.lowercase() }))
}

/**
 * Load order for the scanner: the user's [selected] model first, then the
 * catalog order. The reader falls through the list when a model fails to load,
 * so a selection never leaves the scanner without a model.
 */
internal fun orderCardAiModels(
    names: List<String>,
    selected: String?,
    catalog: CardAiModelCatalog,
): List<String> = names.sortedWith(
    compareBy({ it != selected }, { catalog.rank(it) }, { it.lowercase() }),
)

/** A picked or listed name the store accepts: a plain `.litertlm` file name, no path. */
internal fun isModelFileName(name: String): Boolean =
    name.endsWith(MODEL_EXTENSION, ignoreCase = true) &&
        name.length > MODEL_EXTENSION.length &&
        !name.startsWith('.') &&
        '/' !in name && '\\' !in name

enum class ModelImportResult {
    SUCCESS,

    /** The same model is already installed and working; it was kept and nothing was copied. */
    ALREADY_INSTALLED,
    UNSUPPORTED_FILE,
    INVALID_MODEL,
    NO_SPACE,
    FAILED,

    /** The file's SHA-256 differs from the published model, so it was discarded. */
    CHECKSUM_MISMATCH,
}

/** Why an installed model file cannot read card images. */
enum class ModelProblem { NOT_LLM, NO_VISION, UNREADABLE }

/**
 * What an installed model can do. Separate from [ModelProblem]: a text-only
 * model cannot read a card, but it can still hold a chat and call tools, so the
 * chat screen must be able to see it.
 */
data class ModelCapabilities(val vision: Boolean, val tools: Boolean) {
    companion object {
        /** Nothing known, and nothing that can break: the safe default for an unread file. */
        val TEXT_ONLY = ModelCapabilities(vision = false, tools = false)
    }
}

/** Reads a model's [ModelCapabilities]; separate from [ModelInspector] so fakes stay one-liners. */
fun interface ModelCapabilityReader {
    fun capabilitiesOf(model: File): ModelCapabilities
}

/** [ModelCapabilityReader] over LiteRT-LM's `ModelInfo`; ~0.3 s per file, no weights loaded. */
internal object LiteRtModelCapabilities : ModelCapabilityReader {
    override fun capabilitiesOf(model: File): ModelCapabilities = try {
        ModelInfo.from(model.absolutePath).use { info ->
            ModelCapabilities(
                vision = info.inputModalities().vision,
                // Tool calling is a property of the model graph, not a whitelist we keep.
                tools = (info as? ModelInfo.Llm)?.supportsFunctionCalling() == true,
            )
        }
    } catch (_: Exception) {
        ModelCapabilities.TEXT_ONLY
    } catch (_: LinkageError) {
        ModelCapabilities.TEXT_ONLY
    }
}

/** Whether an installed file still matches the build pinned in `modelconfig.json`. */
enum class ModelChecksumState {
    /** The catalog pins no SHA-256 for this model, so there is nothing to compare. */
    NOT_APPLICABLE,

    /** The catalog pins a hash but this file version has not been hashed yet. */
    UNKNOWN,

    VERIFIED,

    /** The file's SHA-256 differs: an older or modified build; the row offers Update. */
    OUTDATED,
}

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
    /** Published size of the download; 0 when this model has no catalog entry. */
    val downloadSizeBytes: Long = 0,
    /** Bytes of an interrupted download kept on disk, ready to resume. */
    val keptBytes: Long = 0,
    /** Which localized note to show; [CardAiModelNote.OTHER] for models the catalog does not list. */
    val note: CardAiModelNote = CardAiModelNote.OTHER,
    /** How this file compares with the SHA-256 the catalog pins. */
    val checksum: ModelChecksumState = ModelChecksumState.NOT_APPLICABLE,
) {
    /** Any valid, loadable model the scanner is not already using. */
    val canSwitchTo: Boolean get() = installed && problem == null && !unusable && !active

    /** A catalog model that is missing and can be fetched from the model hub. */
    val canDownload: Boolean get() = !installed && downloadSizeBytes > 0

    /** An installed file whose SHA-256 differs from the published build. */
    val canUpdate: Boolean get() = installed && checksum == ModelChecksumState.OUTDATED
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

    /**
     * Models the chat screen may load: readable language models, image input
     * optional. A text-only model still chats and calls tools, so it belongs
     * here even when [usableModels] rejects it.
     */
    fun chatModels(): List<File> = usableModels()

    /** What [model] can do; the chat screen shows it and skills may consult it. */
    fun capabilitiesOf(model: File): ModelCapabilities = ModelCapabilities(vision = true, tools = false)

    /** The model the chat page loads right now, or null when none is installed. */
    fun chatModelName(): String? = chatModels().firstOrNull()?.name

    /** Makes [fileName] the chat page's model; false when it cannot chat. */
    fun setChatModel(fileName: String): Boolean = false

    /** Makes [fileName] the scanner's model; false when it is not a valid, loadable model. */
    suspend fun select(fileName: String): Boolean

    /** Records that no backend could load this version of [model] on this device. */
    fun markUnloadable(model: File)

    /** Copies a picked model file into the model folder, reporting 0–100 progress. */
    suspend fun import(source: Uri, onProgress: (Int) -> Unit): ModelImportResult

    /** Downloads a catalog model into the model folder, reporting 0–100 progress. */
    suspend fun download(fileName: String, onProgress: (Int) -> Unit): ModelImportResult

    /**
     * Hashes an installed file and caches the digest; returns its state against
     * the pinned SHA-256. Never hashes a model the catalog does not pin.
     */
    suspend fun verify(fileName: String): ModelChecksumState

    /** Bytes kept from incomplete downloads, ready to resume. */
    fun downloadCacheBytes(): Long

    /** Deletes only incomplete downloads; installed models are never touched. */
    suspend fun clearDownloadCache(): Boolean

    /** Deletes an installed model; false when it was not removed. */
    suspend fun delete(fileName: String): Boolean
}

/**
 * Side-loaded `.litertlm` files in the app-specific external files folder
 * (`Android/data/<package>/files/`), which needs no storage permission. Files
 * come from [import], [download] of a catalog model, or `adb shell cp` after
 * the app has created the folder (a shell-created folder is unreadable for the
 * app). A failed download keeps its bytes in a dot-prefixed `.part` file and
 * the next attempt resumes it, as long as it was started for the build the
 * catalog pins now; [clearDownloadCache] is the only way to drop that cache,
 * and it never matches an installed model.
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
    private val capabilityReader: ModelCapabilityReader = LiteRtModelCapabilities,
    override val isSupported: Boolean = "arm64-v8a" in Build.SUPPORTED_64_BIT_ABIS,
    private val downloader: ModelDownloader = HttpModelDownloader(),
    /** The shipped `modelconfig.json`; an empty catalog leaves only installed files usable. */
    private val catalog: CardAiModelCatalog = CardAiModelCatalog.load(context.applicationContext),
) : AiModelStore {

    private val appContext = context.applicationContext
    private val prefs = AiPrefs(appContext)

    private fun directory(): File? = appContext.getExternalFilesDir(null)

    override fun directoryPath(): String? = directory()?.absolutePath

    override fun models(): List<OnDeviceAiModel> {
        val folder = directory()
        val installed = installedCardAiModels(folder, catalog).associateBy { it.name }
        val selected = prefs.getSelectedCardAiModel()
        val active = usableModels().firstOrNull()?.name
        val names = (catalog.fileNames + installed.keys).distinct()
            .sortedWith(compareBy({ catalog.rank(it) }, { it.lowercase() }))
        return names.map { name ->
            val file = installed[name]
            val source = catalog.source(name)
            if (file == null) {
                OnDeviceAiModel(
                    fileName = name,
                    sizeBytes = 0L,
                    installed = false,
                    downloadSizeBytes = source?.sizeBytes ?: 0L,
                    keptBytes = folder?.let { partialFile(it, name).length() } ?: 0L,
                    note = source?.note ?: CardAiModelNote.OTHER,
                )
            } else {
                OnDeviceAiModel(
                    fileName = name,
                    sizeBytes = file.length(),
                    installed = true,
                    problem = problemOf(file),
                    unusable = isUnloadable(file),
                    active = name == active,
                    selected = name == selected,
                    note = source?.note ?: CardAiModelNote.OTHER,
                    checksum = checksumState(file, source?.sha256),
                )
            }
        }
    }

    override fun usableModels(): List<File> {
        if (!isSupported) return emptyList()
        val candidates = installedCardAiModels(directory(), catalog)
            .filter { problemOf(it) == null && !isUnloadable(it) }
            .associateBy { it.name }
        return orderCardAiModels(candidates.keys.toList(), prefs.getSelectedCardAiModel(), catalog)
            .mapNotNull(candidates::get)
    }

    /**
     * Same list plus text-only models: the chat screen does not need image input,
     * and the tool-calling models that work well there are often text-only. The
     * scanner keeps [usableModels], so a text-only model never reaches a card read.
     */
    override fun chatModels(): List<File> {
        if (!isSupported) return emptyList()
        val candidates = installedCardAiModels(directory(), catalog)
            .filter { file ->
                val problem = problemOf(file)
                (problem == null || problem == ModelProblem.NO_VISION) && !isUnloadable(file)
            }
            .associateBy { it.name }
        val chatSelected = prefs.getSelectedChatAiModel()
        val scannerSelected = prefs.getSelectedCardAiModel()
        // The chat page's own choice wins; the scanner's choice is a sensible
        // fallback before the user ever picks one for chat.
        return candidates.keys
            .sortedWith(
                compareBy(
                    { it != chatSelected },
                    { it != scannerSelected },
                    { catalog.rank(it) },
                    { it.lowercase() },
                )
            )
            .mapNotNull(candidates::get)
    }

    override fun chatModelName(): String? = chatModels().firstOrNull()?.name

    override fun setChatModel(fileName: String): Boolean {
        val accepted = chatModels().any { it.name == fileName }
        if (accepted) prefs.setSelectedChatAiModel(fileName)
        AppLog.i(TAG, "chat model=$fileName accepted=$accepted")
        return accepted
    }

    override fun capabilitiesOf(model: File): ModelCapabilities =
        capabilities.getOrPut(model.loadKey()) { capabilityReader.capabilitiesOf(model) }

    override suspend fun select(fileName: String): Boolean = withContext(Dispatchers.IO) {
        val model = models().firstOrNull { it.fileName == fileName }
        val accepted = model != null && model.installed && model.problem == null && !model.unusable
        if (accepted) prefs.setSelectedCardAiModel(fileName)
        AppLog.i(TAG, "select model=$fileName accepted=$accepted")
        accepted
    }

    override fun markUnloadable(model: File) {
        val entry = model.unloadableEntry()
        updateUnloadable { it += entry }
        AppLog.i(TAG, "model=${model.name} marked unloadable until the file changes or the app is updated")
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
            AppLog.w(TAG, "import FAILED picked=${picked ?: "-"} ${error.summary()}")
            throw error
        }
        AppLog.i(
            TAG,
            "import $result picked=${picked ?: "-"} copiedMB=${if (copiedBytes < 0) "-" else copiedBytes shr 20} " +
                "ms=${SystemClock.elapsedRealtime() - startedAt}",
        )
        return result
    }

    override suspend fun download(fileName: String, onProgress: (Int) -> Unit): ModelImportResult {
        val source = catalog.source(fileName) ?: return ModelImportResult.UNSUPPORTED_FILE
        val startedAt = SystemClock.elapsedRealtime()
        var copiedBytes = -1L
        val result = try {
            downloadInto(source) { copied, total ->
                copiedBytes = copied
                // The server's own length wins when it sends one: a published size
                // can change upstream, and progress must still end at 100%.
                val expected = if (total > 0) total else source.sizeBytes
                if (expected > 0) {
                    onProgress((copied * 100 / expected).toInt().coerceIn(0, 100))
                }
            }
        } catch (error: Exception) {
            AppLog.w(TAG, "download FAILED model=${source.fileName} ${error.summary()}")
            throw error
        }
        AppLog.i(
            TAG,
            "download $result model=${source.fileName} MB=${if (copiedBytes < 0) "-" else copiedBytes shr 20} " +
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
            forgetDigests(file)
            problems.remove(key)
            capabilities.remove(key)
            if (prefs.getSelectedCardAiModel() == fileName) prefs.setSelectedCardAiModel(null)
            if (prefs.getSelectedChatAiModel() == fileName) prefs.setSelectedChatAiModel(null)
        }
        AppLog.i(TAG, "delete model=$fileName deleted=$deleted")
        deleted
    }

    private fun problemOf(file: File): ModelProblem? =
        problems.getOrPut(file.loadKey()) { ProblemCheck(inspector.problemOf(file)) }.problem

    /** Compares a file with the pinned hash using the digest already on record, never hashing here. */
    private fun checksumState(file: File, expected: String?): ModelChecksumState {
        if (expected == null) return ModelChecksumState.NOT_APPLICABLE
        val actual = digestOf(file) ?: return ModelChecksumState.UNKNOWN
        return if (actual == expected) ModelChecksumState.VERIFIED else ModelChecksumState.OUTDATED
    }

    private fun digestOf(file: File): String? =
        prefs.getCardAiModelDigests()
            .firstOrNull { it.startsWith("${file.loadKey()}|") }
            ?.substringAfterLast('|')

    /** Drops every recorded digest for this path, whatever file version it was. */
    private fun forgetDigests(file: File) = synchronized(digestLock) {
        prefs.setCardAiModelDigests(
            prefs.getCardAiModelDigests().filterNot { it.startsWith("${file.absolutePath}:") }.toSet()
        )
    }

    private fun rememberDigest(file: File, digest: String) = synchronized(digestLock) {
        // One digest per path: an older version's entry can never match again.
        val entries = prefs.getCardAiModelDigests()
            .filterNot { it.startsWith("${file.absolutePath}:") }
            .toMutableSet() + "${file.loadKey()}|$digest"
        prefs.setCardAiModelDigests(entries)
    }

    /** The pinned build [fileName]'s partial download was started for, or null when none is on record. */
    private fun partialBuild(fileName: String): String? =
        prefs.getCardAiPartialBuilds()
            .firstOrNull { it.startsWith("$fileName|") }
            ?.substringAfterLast('|')

    /** Records the build [fileName]'s partial download belongs to; one entry per model. */
    private fun rememberPartialBuild(fileName: String, sha256: String) = synchronized(partialLock) {
        prefs.setCardAiPartialBuilds(
            prefs.getCardAiPartialBuilds().filterNot { it.startsWith("$fileName|") }.toSet() + "$fileName|$sha256"
        )
    }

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

    /**
     * Streams a catalog model into a partial file, then validates and renames it.
     * The published [CardAiModelSource.sizeBytes] is used for the free-space
     * check and progress only: a short transfer already fails inside the
     * downloader, and metadata validation catches anything the network guesses
     * wrong, so a truncated file never replaces a working model.
     */
    private suspend fun downloadInto(
        source: CardAiModelSource,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit,
    ): ModelImportResult = withContext(Dispatchers.IO) {
        val directory = directory() ?: return@withContext ModelImportResult.FAILED
        val target = File(directory, source.fileName)
        // The download button is hidden once installed; this keeps a repeated
        // request from spending gigabytes again. A file known to be an older
        // build is replaced instead.
        if (target.isFile && problemOf(target) == null && !isUnloadable(target) &&
            checksumState(target, source.sha256) != ModelChecksumState.OUTDATED
        ) {
            return@withContext ModelImportResult.ALREADY_INSTALLED
        }
        val partial = partialFile(directory, source.fileName)
        // Bytes kept from another build cannot lead into this one: the model
        // changed upstream, and a ranged request would append the new file
        // behind the old prefix. The build a part was started for is on
        // record; an unrecorded one may predate the record, so it is dropped.
        val pinned = source.sha256
        if (pinned != null && partialBuild(source.fileName) != pinned) partial.delete()
        if (pinned != null) rememberPartialBuild(source.fileName, pinned)
        // A kept part longer than the published file belongs to a different
        // build of the model and cannot be completed by appending.
        if (source.sizeBytes > 0 && partial.length() > source.sizeBytes) partial.delete()
        // The installed file is only deleted after the download finishes, so
        // its space is not available yet; only the bytes already kept from
        // this build are.
        val needed = (source.sizeBytes - partial.length()).coerceAtLeast(0)
        if (needed > 0 && allocatableBytes(directory) < needed + IMPORT_SPACE_MARGIN_BYTES) {
            return@withContext ModelImportResult.NO_SPACE
        }
        val kept = partial.length()
        if (kept > 0 && source.sizeBytes > 0) {
            // Show the resumed position before the first byte arrives.
            onProgress(kept, source.sizeBytes)
        }
        // A part that reached the published size was interrupted between its
        // last byte and the rename: validate it in place instead of requesting
        // a range that starts past the end.
        if (source.sizeBytes <= 0 || kept < source.sizeBytes) {
            // A failure keeps [partial] so the next attempt resumes; only
            // [clearDownloadCache] drops it.
            downloader.download(source.downloadUrl, partial, onProgress)
        }
        // Validated before it replaces anything, like a picked file. A rejected
        // download is not useful as cache, so it is dropped.
        if (inspector.problemOf(partial) != null) {
            partial.delete()
            return@withContext ModelImportResult.INVALID_MODEL
        }
        // The catalog hash pins the published build: a mismatch means the file
        // changed upstream or the transfer is damaged, never a usable model.
        val digest = source.sha256?.let { expected ->
            val actual = ModelChecksum.sha256(partial)
            if (actual != expected) {
                partial.delete()
                return@withContext ModelImportResult.CHECKSUM_MISMATCH
            }
            actual
        }
        target.delete()
        if (!partial.renameTo(target)) return@withContext ModelImportResult.FAILED
        digest?.let { rememberDigest(target, it) }
        // A fresh copy gets a fresh chance even if the old file failed to load.
        updateUnloadable { entries -> entries.removeAll { it.startsWith("${target.absolutePath}:") } }
        ModelImportResult.SUCCESS
    }

    override suspend fun verify(fileName: String): ModelChecksumState = withContext(Dispatchers.IO) {
        val expected = catalog.source(fileName)?.sha256
            ?: return@withContext ModelChecksumState.NOT_APPLICABLE
        val file = directory()?.let { File(it, fileName) }?.takeIf(File::isFile)
            ?: return@withContext ModelChecksumState.UNKNOWN
        val digest = try {
            ModelChecksum.sha256(file)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            AppLog.w(TAG, "verify model=$fileName unreadable ${error.summary()}")
            return@withContext ModelChecksumState.UNKNOWN
        }
        rememberDigest(file, digest)
        val match = digest == expected
        AppLog.i(TAG, "verify model=$fileName match=$match")
        if (match) ModelChecksumState.VERIFIED else ModelChecksumState.OUTDATED
    }

    override fun downloadCacheBytes(): Long = incompleteDownloads(directory()).sumOf(File::length)

    override suspend fun clearDownloadCache(): Boolean = withContext(Dispatchers.IO) {
        var cleared = true
        incompleteDownloads(directory()).forEach { file ->
            if (!file.delete()) cleared = false
        }
        AppLog.i(TAG, "clear download cache cleared=$cleared")
        cleared
    }

    /** Dot-prefixed `.part` files: an installed model never has that shape. */
    private fun incompleteDownloads(directory: File?): List<File> =
        directory?.listFiles().orEmpty().filter { it.isFile && isPartialFileName(it.name) }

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
            // A picked file that reuses a catalog name must be that published build.
            val digest = catalog.source(fileName)?.sha256?.let { expected ->
                val actual = ModelChecksum.sha256(partial)
                if (actual != expected) return@withContext ModelImportResult.CHECKSUM_MISMATCH
                actual
            }
            target.delete()
            if (!partial.renameTo(target)) return@withContext ModelImportResult.FAILED
            digest?.let { rememberDigest(target, it) }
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
        private val digestLock = Any()
        private val partialLock = Any()

        // Metadata checks per file version; a file is only inspected once per process.
        private val problems = ConcurrentHashMap<String, ProblemCheck>()
        // Capability reads cost a metadata parse too; keyed like [problems].
        private val capabilities = ConcurrentHashMap<String, ModelCapabilities>()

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
