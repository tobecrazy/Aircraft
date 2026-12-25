package com.young.ondeviceai.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import com.young.ondeviceai.utils.AiPrefs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnDeviceAiModelStoreTest {

    private lateinit var context: Context
    private lateinit var folder: File
    private val noVision = mutableSetOf<String>()
    private var inspections = 0
    private val inspector = ModelInspector { file ->
        inspections++
        // The import validates the temporary copy, named after the picked file.
        if (noVision.any { file.name.contains(it) }) ModelProblem.NO_VISION else null
    }

    private lateinit var catalog: CardAiModelCatalog

    private fun store(
        downloader: ModelDownloader = FakeDownloader(),
        catalog: CardAiModelCatalog = this.catalog,
    ) = OnDeviceAiModelStore(
        context,
        inspector,
        isSupported = true,
        downloader = downloader,
        catalog = catalog,
    )

    private fun install(name: String, bytes: Int = 16): File =
        File(folder, name).apply { writeBytes(ByteArray(bytes) { 1 }) }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // The shipped file itself: a typo in modelconfig.json fails these tests.
        catalog = CardAiModelCatalog.parse(File("src/main/assets/modelconfig.json").readText())
        folder = requireNotNull(context.getExternalFilesDir(null))
        folder.listFiles()?.forEach(File::delete)
        AiPrefs(context).setSelectedCardAiModel(null)
        AiPrefs(context).setSelectedChatAiModel(null)
        AiPrefs(context).setUnloadableCardAiModels(emptySet())
        AiPrefs(context).setCardAiPartialBuilds(emptySet())
        OnDeviceAiModelStore.clearProcessState()
        Robolectric.setupContentProvider(PickedFileProvider::class.java, PickedFileProvider.AUTHORITY)
    }

    @After
    fun tearDown() {
        PickedFileProvider.file = null
    }

    @Test
    fun `lists recommended models and any other model file, never partial copies`() {
        install(QWEN)
        install(E2B)
        install(".$E4B.part")
        install("notes.txt")

        val models = store().models()

        assertEquals(listOf(E4B, E2B, LFM3, MINICPM_V4, QWEN35_VL, GEMMA4_12B, QWEN), models.map { it.fileName })
        assertEquals(listOf(false, true, false, false, false, false, true), models.map { it.installed })
    }

    @Test
    fun `chat lists a text-only model the scanner keeps out`() {
        noVision += QWEN
        install(QWEN)
        install(E2B)
        val store = store()

        assertEquals(setOf(E2B, QWEN), store.chatModels().map { it.name }.toSet())
        assertEquals(listOf(E2B), store.usableModels().map { it.name })
    }

    @Test
    fun `the chat model choice is independent of the scanner model`() {
        noVision += QWEN
        install(QWEN)
        install(E2B)
        val store = store()

        assertTrue(store.setChatModel(QWEN))
        assertEquals(QWEN, store.chatModelName())
        assertEquals(QWEN, store.chatModels().first().name)
        // The scanner keeps its own list and never sees the text-only model.
        assertEquals(listOf(E2B), store.usableModels().map { it.name })

        assertFalse(store.setChatModel("missing.litertlm"))
        assertEquals(QWEN, store.chatModelName())
    }

    @Test
    fun `tools capability comes from the metadata reader`() {
        install(QWEN)
        val reader = ModelCapabilityReader { ModelCapabilities(vision = false, tools = true) }
        val store = OnDeviceAiModelStore(
            context,
            inspector,
            capabilityReader = reader,
            isSupported = true,
            downloader = FakeDownloader(),
            catalog = catalog,
        )

        assertEquals(ModelCapabilities(vision = false, tools = true), store.capabilitiesOf(File(folder, QWEN)))
    }

    @Test
    fun `a model without image input is listed with its problem and never used`() {
        noVision += QWEN
        install(QWEN)
        install(E2B)

        val store = store()

        assertEquals(ModelProblem.NO_VISION, store.models().single { it.fileName == QWEN }.problem)
        assertFalse(store.models().single { it.fileName == QWEN }.canSwitchTo)
        assertEquals(listOf(E2B), store.usableModels().map { it.name })
    }

    @Test
    fun `metadata is inspected once per file version`() {
        install(E2B)
        val store = store()

        repeat(3) { store.models() }
        assertEquals(1, inspections)

        install(E2B, bytes = 32)
        store.models()
        assertEquals(2, inspections)
    }

    @Test
    fun `switching puts the chosen valid model first and survives a new store`() = runBlocking {
        install(E4B)
        install(E2B)
        install(OTHER)
        assertEquals(E4B, store().usableModels().first().name)

        assertTrue(store().select(OTHER))

        val reopened = store()
        assertEquals(listOf(OTHER, E4B, E2B), reopened.usableModels().map { it.name })
        val other = reopened.models().single { it.fileName == OTHER }
        assertTrue(other.active)
        assertTrue(other.selected)
        assertFalse(other.canSwitchTo)
        assertTrue(reopened.models().single { it.fileName == E4B }.canSwitchTo)
    }

    @Test
    fun `invalid, failed or missing models cannot be switched to`() = runBlocking {
        noVision += QWEN
        install(QWEN)
        val broken = install(E4B)
        store().markUnloadable(broken)
        val store = store()

        assertFalse(store.select(QWEN))
        assertFalse(store.select(E4B))
        assertFalse(store.select(E2B))
        assertNull(AiPrefs(context).getSelectedCardAiModel())
    }

    @Test
    fun `legacy prefs keys still drive model selection and failure records`() {
        // The extraction must not rename the persisted keys: write them as the
        // old DevPrefs did, then read through the new AiPrefs.
        context.getSharedPreferences("aircraft_prefs", Context.MODE_PRIVATE).edit()
            .putString("card_ai_selected_model", E2B)
            .putStringSet("card_ai_unloadable_models", setOf("legacy|1"))
            .commit()

        val prefs = AiPrefs(context)
        assertEquals(E2B, prefs.getSelectedCardAiModel())
        assertEquals(setOf("legacy|1"), prefs.getUnloadableCardAiModels())
    }

    @Test
    fun `deleting the chosen model returns the scanner to automatic`() = runBlocking {
        install(E4B)
        install(E2B)
        val store = store()
        store.select(E2B)

        assertTrue(store.delete(E2B))

        assertNull(AiPrefs(context).getSelectedCardAiModel())
        assertEquals(listOf(E4B), store.usableModels().map { it.name })
        assertFalse(store.delete("../secrets.litertlm"))
    }

    @Test
    fun `importing a model that is already installed keeps it instead of copying again`() = runBlocking {
        val installed = install(E2B, bytes = 64)
        val before = installed.lastModified()
        pick(E2B, bytes = 64)
        val progress = mutableListOf<Int>()

        val result = store().import(PickedFileProvider.uri) { progress += it }

        assertEquals(ModelImportResult.ALREADY_INSTALLED, result)
        assertTrue(progress.isEmpty())
        assertEquals(before, installed.lastModified())
    }

    @Test
    fun `a same-size copy still replaces an installed model that failed to load`() = runBlocking {
        val broken = install(E4B, bytes = 64)
        store().markUnloadable(broken)
        pick(E4B, bytes = 64, fill = 2)

        val result = store(catalog = catalogOf()).import(PickedFileProvider.uri) {}

        assertEquals(ModelImportResult.SUCCESS, result)
        assertEquals(2.toByte(), File(folder, E4B).readBytes().first())
        // The fresh copy is a new file version, so it gets a fresh chance to load.
        assertFalse(store().models().single { it.fileName == E4B }.unusable)
        assertEquals(E4B, store().usableModels().single().name)
    }

    @Test
    fun `a picked model without image input never replaces the installed one`() = runBlocking {
        install(E2B, bytes = 64)
        // The fake rejects anything named like E2B, including the temporary copy being checked.
        noVision += E2B
        pick(E2B, bytes = 128)

        val result = store().import(PickedFileProvider.uri) {}

        assertEquals(ModelImportResult.INVALID_MODEL, result)
        assertEquals(64L, File(folder, E2B).length())
        assertTrue(folder.listFiles().orEmpty().none { it.name.endsWith(".part") })
    }

    @Test
    fun `a model no backend loads stays skipped after a restart until the file changes`() {
        install(E4B)
        install(E2B)
        store().markUnloadable(File(folder, E4B))
        // A new process: only the persisted record remains.
        OnDeviceAiModelStore.clearProcessState()

        val reopened = store()
        val e4b = reopened.models().single { it.fileName == E4B }
        assertTrue(e4b.unusable)
        assertFalse(e4b.active)
        assertFalse(e4b.canSwitchTo)
        assertEquals(listOf(E2B), reopened.usableModels().map { it.name })

        install(E4B, bytes = 32)
        assertEquals(listOf(E4B, E2B), store().usableModels().map { it.name })
    }

    @Test
    fun `deleting an unloadable model forgets the failure`() = runBlocking {
        val broken = install(E4B)
        val modified = broken.lastModified()
        store().markUnloadable(broken)

        assertTrue(store().delete(E4B))

        assertTrue(AiPrefs(context).getUnloadableCardAiModels().isEmpty())
        install(E4B).setLastModified(modified)
        assertFalse(store().models().single { it.fileName == E4B }.unusable)
    }

    @Test
    fun `only plain litertlm file names are accepted`() = runBlocking {
        assertTrue(isModelFileName(OTHER))
        assertFalse(isModelFileName("model.bin"))
        assertFalse(isModelFileName(".litertlm"))
        assertFalse(isModelFileName("../x.litertlm"))
        assertFalse(isModelFileName(".hidden.litertlm"))

        pick("weights.bin", bytes = 8)
        assertEquals(ModelImportResult.UNSUPPORTED_FILE, store().import(PickedFileProvider.uri) {})
    }

    @Test
    fun `load order puts the selection first, then the recommended order, then names`() {
        assertEquals(listOf(E4B, E2B, OTHER, QWEN), orderCardAiModels(listOf(QWEN, OTHER, E2B, E4B), null, catalog))
        assertEquals(listOf(QWEN, E4B, E2B, OTHER), orderCardAiModels(listOf(OTHER, E2B, E4B, QWEN), QWEN, catalog))
        assertEquals(listOf(E4B, E2B), orderCardAiModels(listOf(E2B, E4B), "deleted.litertlm", catalog))
    }

    @Test
    fun `catalog models download from the mirror's resolve path`() {
        assertEquals(
            "https://hf-mirror.com/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
            catalog.source(E4B)?.downloadUrl,
        )
        assertEquals(
            "https://hf-mirror.com/litert-community/LFM3-VL-2B-LiteRT/resolve/main/LFM3-VL-2B_int4.litertlm",
            catalog.source(LFM3)?.downloadUrl,
        )
        assertEquals(
            "https://hf-mirror.com/litert-community/MiniCPM-V-4/resolve/main/MiniCPM-V-4-int8.litertlm",
            catalog.source(MINICPM_V4)?.downloadUrl,
        )
        assertEquals(null, catalog.source("other.litertlm"))
        assertEquals(listOf(E4B, E2B, LFM3, MINICPM_V4, QWEN35_VL, GEMMA4_12B), catalog.fileNames)
        assertTrue(catalog.models.all { it.sizeBytes > 0 })
        assertEquals(
            listOf(
                CardAiModelNote.E4B,
                CardAiModelNote.E2B,
                CardAiModelNote.LFM3,
                CardAiModelNote.MINICPM_V4,
                CardAiModelNote.QWEN35_VL,
                CardAiModelNote.GEMMA4_12B,
            ),
            catalog.models.map { it.note },
        )
    }

    @Test
    fun `missing catalog models say they can be downloaded`() {
        install(LFM3)

        val models = store().models()

        val e4b = models.first { it.fileName == E4B }
        assertTrue(e4b.canDownload)
        assertEquals(3_486_040_064, e4b.downloadSizeBytes)
        assertFalse(models.first { it.fileName == LFM3 }.canDownload)
    }

    @Test
    fun `downloading a catalog model installs it at full progress`() = runBlocking {
        val downloader = FakeDownloader(reportedBytes = 2_481_831_936) { file ->
            file.writeBytes(ByteArray(32) { 3 })
        }
        val progress = mutableListOf<Int>()

        val result = store(downloader, catalogWithoutHashes()).download(E2B) { progress += it }

        assertEquals(ModelImportResult.SUCCESS, result)
        assertEquals(3.toByte(), File(folder, E2B).readBytes().first())
        assertTrue(folder.listFiles().orEmpty().none { it.name.endsWith(".part") })
        assertEquals(1, downloader.calls)
        assertEquals(
            "https://hf-mirror.com/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
            downloader.url,
        )
        assertEquals(100, progress.last())
        assertEquals(E2B, store().usableModels().single().name)
    }

    @Test
    fun `progress follows the length the server reports, not the published size`() = runBlocking {
        // E4B is published at 3.2 GB; the transfer below reports 1000 bytes total.
        val downloader = FakeDownloader(reportedBytes = 1_000)
        val progress = mutableListOf<Int>()

        store(downloader).download(E4B) { progress += it }

        assertEquals(listOf(50, 100), progress)
    }

    @Test
    fun `an installed model is not downloaded again`() = runBlocking {
        install(E2B, bytes = 64)
        val downloader = FakeDownloader()

        assertEquals(ModelImportResult.ALREADY_INSTALLED, store(downloader).download(E2B) {})

        assertEquals(0, downloader.calls)
        assertEquals(64L, File(folder, E2B).length())
    }

    @Test
    fun `a download without image input never replaces the installed model`() = runBlocking {
        install(LFM3, bytes = 64)
        // The fake rejects any name it is told to, including the partial copy being checked.
        noVision += LFM3
        val downloader = FakeDownloader { file -> file.writeBytes(ByteArray(128) { 2 }) }

        val result = store(downloader).download(LFM3) {}

        assertEquals(ModelImportResult.INVALID_MODEL, result)
        assertEquals(64L, File(folder, LFM3).length())
        assertTrue(folder.listFiles().orEmpty().none { it.name.endsWith(".part") })
    }

    @Test
    fun `verify records a match and leaves unpinned models alone`() = runBlocking {
        val bytes = ByteArray(16) { 7 }
        install(E2B, bytes = 16).writeBytes(bytes)
        val pinned = catalogOf(CardAiModelSource(E2B, "org/name", 16, sha256(bytes)))
        val store = store(catalog = pinned)

        assertEquals(ModelChecksumState.UNKNOWN, store.models().single { it.fileName == E2B }.checksum)
        assertEquals(ModelChecksumState.VERIFIED, store.verify(E2B))
        assertEquals(ModelChecksumState.VERIFIED, store.models().single { it.fileName == E2B }.checksum)
        // A new store reads the persisted digest instead of hashing the file again.
        assertEquals(
            ModelChecksumState.VERIFIED,
            store(catalog = pinned).models().single { it.fileName == E2B }.checksum,
        )
        assertEquals(ModelChecksumState.NOT_APPLICABLE, store.verify(OTHER))
    }

    @Test
    fun `verify reports an older build when the hash differs`() = runBlocking {
        install(E2B, bytes = 16)
        val pinned = catalogOf(CardAiModelSource(E2B, "org/name", 16, sha256(ByteArray(16) { 9 })))
        val store = store(catalog = pinned)

        assertEquals(ModelChecksumState.OUTDATED, store.verify(E2B))

        val model = store.models().single { it.fileName == E2B }
        assertEquals(ModelChecksumState.OUTDATED, model.checksum)
        assertTrue(model.canUpdate)
        assertFalse(model.canDownload)
    }

    @Test
    fun `a download whose hash does not match is discarded`() = runBlocking {
        val pinned = catalogOf(CardAiModelSource(E2B, "org/name", 16, sha256(ByteArray(16) { 9 })))
        val downloader = FakeDownloader { file -> file.writeBytes(ByteArray(16) { 1 }) }

        val result = store(downloader, pinned).download(E2B) {}

        assertEquals(ModelImportResult.CHECKSUM_MISMATCH, result)
        assertFalse(File(folder, E2B).exists())
        assertFalse(partialFile(folder, E2B).exists())
    }

    @Test
    fun `a matching download replaces an outdated copy and records the digest`() = runBlocking {
        val bytes = ByteArray(16) { 3 }
        val pinned = catalogOf(CardAiModelSource(E2B, "org/name", 16, sha256(bytes)))
        install(E2B, bytes = 16)
        val store = store(catalog = pinned)
        assertEquals(ModelChecksumState.OUTDATED, store.verify(E2B))

        val result = store(FakeDownloader { file -> file.writeBytes(bytes) }, pinned).download(E2B) {}

        assertEquals(ModelImportResult.SUCCESS, result)
        assertArrayEquals(bytes, File(folder, E2B).readBytes())
        assertEquals(
            ModelChecksumState.VERIFIED,
            store(catalog = pinned).models().single { it.fileName == E2B }.checksum,
        )
    }

    @Test
    fun `a model outside the catalog is never downloaded`() = runBlocking {
        val downloader = FakeDownloader()

        assertEquals(ModelImportResult.UNSUPPORTED_FILE, store(downloader).download("other.litertlm") {})

        assertEquals(0, downloader.calls)
    }

    @Test
    fun `a failed download keeps its bytes so the next attempt can resume`() = runBlocking {
        val downloader = FakeDownloader { file -> file.writeBytes(ByteArray(32) { 4 }) }
            .apply { failure = IOException("network down") }

        val error = runCatching { store(downloader).download(E4B) {} }.exceptionOrNull()

        assertTrue(error is IOException)
        assertFalse(File(folder, E4B).exists())
        assertEquals(32L, partialFile(folder, E4B).length())
        assertEquals(32L, store().downloadCacheBytes())
        assertEquals(32L, store().models().single { it.fileName == E4B }.keptBytes)
    }

    @Test
    fun `a kept part from an older build is dropped instead of resumed`() = runBlocking {
        val bytes = ByteArray(16) { 3 }
        val pinned = catalogOf(CardAiModelSource(E2B, "org/name", 16, sha256(bytes)))
        partialFile(folder, E2B).writeBytes(ByteArray(8) { 9 })
        // An interrupted download of the build the catalog pinned before the update.
        AiPrefs(context).setCardAiPartialBuilds(setOf("$E2B|${"a".repeat(64)}"))

        val downloader = FakeDownloader { file -> file.writeBytes(bytes) }
        val result = store(downloader, pinned).download(E2B) {}

        assertEquals(ModelImportResult.SUCCESS, result)
        assertEquals(0L, downloader.partialBytesOnCall)
        assertArrayEquals(bytes, File(folder, E2B).readBytes())
    }

    @Test
    fun `a kept part with no build on record is not resumed either`() = runBlocking {
        val bytes = ByteArray(16) { 3 }
        val pinned = catalogOf(CardAiModelSource(E2B, "org/name", 16, sha256(bytes)))
        partialFile(folder, E2B).writeBytes(ByteArray(8) { 9 })

        val downloader = FakeDownloader { file -> file.writeBytes(bytes) }
        val result = store(downloader, pinned).download(E2B) {}

        assertEquals(ModelImportResult.SUCCESS, result)
        assertEquals(0L, downloader.partialBytesOnCall)
    }

    @Test
    fun `a failed download records its build so the next attempt resumes it`() = runBlocking {
        val bytes = ByteArray(16) { 3 }
        val pinned = catalogOf(CardAiModelSource(E2B, "org/name", 16, sha256(bytes)))
        val failing = FakeDownloader { file -> file.writeBytes(ByteArray(8) { 3 }) }
            .apply { failure = IOException("network down") }

        val error = runCatching { store(failing, pinned).download(E2B) {} }.exceptionOrNull()

        assertTrue(error is IOException)
        assertEquals(8L, partialFile(folder, E2B).length())
        assertEquals(setOf("$E2B|${sha256(bytes)}"), AiPrefs(context).getCardAiPartialBuilds())

        // A new store reads the record and hands the kept bytes back.
        val resuming = FakeDownloader { file -> file.writeBytes(ByteArray(16) { 3 }) }
        val result = store(resuming, pinned).download(E2B) {}

        assertEquals(ModelImportResult.SUCCESS, result)
        assertEquals(8L, resuming.partialBytesOnCall)
    }

    @Test
    fun `a kept part is handed back to the next attempt and installed`() = runBlocking {
        partialFile(folder, E2B).writeBytes(ByteArray(16) { 1 })
        val downloader = FakeDownloader { file -> file.writeBytes(ByteArray(16) { 2 }) }

        val result = store(downloader, catalogWithoutHashes()).download(E2B) {}

        assertEquals(ModelImportResult.SUCCESS, result)
        assertEquals(16L, downloader.partialBytesOnCall)
        assertFalse(partialFile(folder, E2B).exists())
        assertEquals(2.toByte(), File(folder, E2B).readBytes().first())
    }

    @Test
    fun `a part that already reached the published size is installed without a request`() = runBlocking {
        val downloader = FakeDownloader()
        // A sparse file: the size is what matters, and the fake inspector does not read it.
        RandomAccessFile(partialFile(folder, E2B), "rw").use { it.setLength(2_481_831_936) }

        val result = store(downloader, catalogWithoutHashes()).download(E2B) {}

        assertEquals(ModelImportResult.SUCCESS, result)
        assertEquals(0, downloader.calls)
        assertTrue(File(folder, E2B).isFile)
    }

    @Test
    fun `clearing the cache drops only partial files, never installed models`() = runBlocking {
        install(E2B, bytes = 64)
        partialFile(folder, E4B).writeBytes(ByteArray(32))
        File(folder, ".hidden.litertlm").writeBytes(ByteArray(8))
        val store = store()

        assertEquals(32L, store.downloadCacheBytes())
        assertTrue(store.clearDownloadCache())

        assertFalse(partialFile(folder, E4B).exists())
        assertTrue(File(folder, ".hidden.litertlm").exists())
        assertEquals(64L, File(folder, E2B).length())
        assertEquals(listOf(E2B), store.usableModels().map { it.name })
        assertEquals(0L, store.downloadCacheBytes())
        assertTrue(store.clearDownloadCache())
    }

    @Test
    fun `a partial file is recognised by its dot and suffix, not by its model name`() {
        assertTrue(isPartialFileName(".gemma-4-E4B-it.litertlm.part"))
        assertFalse(isPartialFileName("gemma-4-E4B-it.litertlm"))
        assertFalse(isPartialFileName(".gemma-4-E4B-it.litertlm"))
        assertFalse(isPartialFileName(".part"))
    }

    private fun catalogOf(vararg sources: CardAiModelSource) = CardAiModelCatalog(sources.toList())

    /** The shipped catalog without pinned hashes, for tests about the transfer itself. */
    private fun catalogWithoutHashes() = CardAiModelCatalog(catalog.models.map { it.copy(sha256 = null) })

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun pick(name: String, bytes: Int, fill: Int = 1) {
        val file = File(context.cacheDir, "picked-$name").apply { writeBytes(ByteArray(bytes) { fill.toByte() }) }
        PickedFileProvider.file = file
        PickedFileProvider.displayName = name
    }

    /** Replays a download without network access; [reportedBytes] drives the progress figures. */
    private class FakeDownloader(
        private val reportedBytes: Long = 1_000,
        private val write: (File) -> Unit = { it.writeBytes(ByteArray(16) { 1 }) },
    ) : ModelDownloader {
        var calls = 0
        var url: String? = null
        var failure: Exception? = null
        /** Bytes the store kept from an earlier attempt when this one started. */
        var partialBytesOnCall = -1L

        override suspend fun download(url: String, target: File, onProgress: (Long, Long) -> Unit) {
            calls++
            this.url = url
            partialBytesOnCall = if (target.isFile) target.length() else 0L
            onProgress(reportedBytes / 2, reportedBytes)
            write(target)
            onProgress(reportedBytes, reportedBytes)
            failure?.let { throw it }
        }
    }

    /** Stands in for the system file picker's document provider. */
    class PickedFileProvider : ContentProvider() {
        override fun onCreate() = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply {
            addRow(arrayOf<Any?>(displayName, file?.length()))
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
            ParcelFileDescriptor.open(requireNotNull(file), ParcelFileDescriptor.MODE_READ_ONLY)

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

        companion object {
            const val AUTHORITY = "com.young.ondeviceai.test.models"
            val uri: Uri = Uri.parse("content://$AUTHORITY/picked")
            var file: File? = null
            var displayName: String = ""
        }
    }

    private companion object {
        const val E4B = "gemma-4-E4B-it.litertlm"
        const val E2B = "gemma-4-E2B-it.litertlm"
        const val QWEN = "Qwen3-ASR-1.7B-15s.litertlm"
        const val OTHER = "gemma-3n-E2B-it.litertlm"
        const val LFM3 = "LFM3-VL-2B_int4.litertlm"
        const val MINICPM_V4 = "MiniCPM-V-4-int8.litertlm"
        const val QWEN35_VL = "Qwen3.5-2B-VL_int8.litertlm"
        const val GEMMA4_12B = "gemma-4-12B-it.litertlm"
    }

    @Test
    fun `installed models are listed recommended first, then any other model by name`() {
        assertTrue(installedCardAiModels(null, catalog).isEmpty())
        assertTrue(installedCardAiModels(folder, catalog).isEmpty())

        File(folder, ".gemma-4-E4B-it.litertlm.part").writeText("x")
        File(folder, "gemma-4-E4B-it.litertlm").createNewFile()
        File(folder, "readme.txt").writeText("x")
        assertTrue(installedCardAiModels(folder, catalog).isEmpty())

        File(folder, "Qwen3-ASR-1.7B-15s.litertlm").writeText("x")
        catalog.fileNames.reversed().forEach { File(folder, it).writeText("x") }
        assertEquals(
            catalog.fileNames + "Qwen3-ASR-1.7B-15s.litertlm",
            installedCardAiModels(folder, catalog).map { it.name },
        )
    }

}