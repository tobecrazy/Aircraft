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

    private fun store() = OnDeviceAiModelStore(context, inspector, isSupported = true)

    private fun install(name: String, bytes: Int = 16): File =
        File(folder, name).apply { writeBytes(ByteArray(bytes) { 1 }) }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        folder = requireNotNull(context.getExternalFilesDir(null))
        folder.listFiles()?.forEach(File::delete)
        AiPrefs(context).setSelectedCardAiModel(null)
        AiPrefs(context).setUnloadableCardAiModels(emptySet())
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

        assertEquals(listOf(E4B, E2B, QWEN), models.map { it.fileName })
        assertEquals(listOf(false, true, true), models.map { it.installed })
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

        val result = store().import(PickedFileProvider.uri) {}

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
        assertEquals(listOf(E4B, E2B, OTHER, QWEN), orderCardAiModels(listOf(QWEN, OTHER, E2B, E4B), null))
        assertEquals(listOf(QWEN, E4B, E2B, OTHER), orderCardAiModels(listOf(OTHER, E2B, E4B, QWEN), QWEN))
        assertEquals(listOf(E4B, E2B), orderCardAiModels(listOf(E2B, E4B), "deleted.litertlm"))
    }

    private fun pick(name: String, bytes: Int, fill: Int = 1) {
        val file = File(context.cacheDir, "picked-$name").apply { writeBytes(ByteArray(bytes) { fill.toByte() }) }
        PickedFileProvider.file = file
        PickedFileProvider.displayName = name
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
    }

    @Test
    fun `installed models are listed recommended first, then any other model by name`() {
        assertTrue(installedCardAiModels(null).isEmpty())
        assertTrue(installedCardAiModels(folder).isEmpty())

        File(folder, ".gemma-4-E4B-it.litertlm.part").writeText("x")
        File(folder, "gemma-4-E4B-it.litertlm").createNewFile()
        File(folder, "readme.txt").writeText("x")
        assertTrue(installedCardAiModels(folder).isEmpty())

        File(folder, "Qwen3-ASR-1.7B-15s.litertlm").writeText("x")
        File(folder, SUPPORTED_CARD_AI_MODELS[1]).writeText("x")
        File(folder, SUPPORTED_CARD_AI_MODELS[0]).writeText("x")
        assertEquals(
            SUPPORTED_CARD_AI_MODELS + "Qwen3-ASR-1.7B-15s.litertlm",
            installedCardAiModels(folder).map { it.name },
        )
    }

}