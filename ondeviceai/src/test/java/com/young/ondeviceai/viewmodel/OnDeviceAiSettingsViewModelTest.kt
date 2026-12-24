package com.young.ondeviceai.viewmodel

import com.young.foundation.R as FoundationR

import android.net.Uri
import com.young.ondeviceai.R
import com.young.ondeviceai.data.AiModelStore
import com.young.ondeviceai.data.ModelChecksumState
import com.young.ondeviceai.data.ModelImportResult
import com.young.ondeviceai.data.ModelProblem
import com.young.ondeviceai.data.OnDeviceAiModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnDeviceAiSettingsViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val source = Uri.parse("content://downloads/gemma")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(store: FakeStore) = OnDeviceAiSettingsViewModel(store, dispatcher)

    @Test
    fun `lists every supported model and the folder on start`() {
        val store = FakeStore().apply { install(E2B) }

        val state = viewModel(store).uiState.value

        assertTrue(state.isSupported)
        assertEquals("/storage/models", state.directoryPath)
        assertEquals(listOf(E4B, E2B), state.models.map { it.fileName })
        assertEquals(listOf(false, true), state.models.map { it.installed })
        assertTrue(state.models.single { it.installed }.active)
    }

    @Test
    fun `import reports progress, then refreshes the list and confirms`() {
        val store = FakeStore()
        val gate = CompletableDeferred<Unit>().also { store.importGate = it }
        val model = viewModel(store)

        model.importModel(source)
        assertEquals(40, model.uiState.value.importProgress)
        assertTrue(model.uiState.value.isImporting)

        // A second pick while copying must not start another import.
        model.importModel(source)
        assertEquals(1, store.importCalls)

        gate.complete(Unit)

        val state = model.uiState.value
        assertNull(state.importProgress)
        assertEquals(AiSettingsMessage(FoundationR.string.ai_model_settings_import_done), state.message)
        assertTrue(state.models.first { it.fileName == E4B }.installed)

        model.consumeMessage()
        assertNull(model.uiState.value.message)
    }

    @Test
    fun `import outcomes map to their messages`() {
        val cases = mapOf(
            ModelImportResult.ALREADY_INSTALLED to FoundationR.string.ai_model_settings_import_kept,
            ModelImportResult.INVALID_MODEL to FoundationR.string.ai_model_settings_import_invalid,
            ModelImportResult.UNSUPPORTED_FILE to FoundationR.string.ai_model_settings_import_unsupported,
            ModelImportResult.NO_SPACE to FoundationR.string.ai_model_settings_import_no_space,
            ModelImportResult.FAILED to FoundationR.string.ai_model_settings_import_failed,
            ModelImportResult.CHECKSUM_MISMATCH to FoundationR.string.ai_model_settings_checksum_mismatch,
        )
        cases.forEach { (result, message) ->
            val model = viewModel(FakeStore().apply { importResult = result })

            model.importModel(source)

            assertEquals(result.name, AiSettingsMessage(message), model.uiState.value.message)
            assertFalse(model.uiState.value.isImporting)
        }
    }

    @Test
    fun `an import that throws ends as a failure instead of crashing`() {
        val model = viewModel(FakeStore().apply { importError = IllegalStateException("disk") })

        model.importModel(source)

        assertEquals(AiSettingsMessage(FoundationR.string.ai_model_settings_import_failed), model.uiState.value.message)
        assertFalse(model.uiState.value.isImporting)
    }

    @Test
    fun `download reports progress, then refreshes the list and confirms`() {
        val store = FakeStore()
        val gate = CompletableDeferred<Unit>().also { store.downloadGate = it }
        val model = viewModel(store)

        model.downloadModel(E2B)
        assertEquals(E2B, model.uiState.value.downloadingModel)
        assertEquals(30, model.uiState.value.downloadProgress)
        assertTrue(model.uiState.value.isDownloading)

        // A second tap while fetching must not start another download.
        model.downloadModel(E4B)
        assertEquals(1, store.downloadCalls)

        gate.complete(Unit)

        val state = model.uiState.value
        assertNull(state.downloadingModel)
        assertEquals(0, state.downloadProgress)
        assertEquals(AiSettingsMessage(FoundationR.string.ai_model_settings_download_done), state.message)
        assertTrue(state.models.first { it.fileName == E2B }.installed)
    }

    @Test
    fun `only missing catalog models are downloaded`() {
        val store = FakeStore().apply { install(E4B) }
        val model = viewModel(store)

        model.downloadModel(E4B) // installed
        model.downloadModel(QWEN) // not in the catalog
        model.downloadModel(E2B) // available

        assertEquals(1, store.downloadCalls)
        assertEquals(E2B, store.downloaded)
    }

    @Test
    fun `download outcomes map to their messages`() {
        val cases = mapOf(
            ModelImportResult.SUCCESS to FoundationR.string.ai_model_settings_download_done,
            ModelImportResult.ALREADY_INSTALLED to FoundationR.string.ai_model_settings_import_kept,
            ModelImportResult.INVALID_MODEL to FoundationR.string.ai_model_settings_download_invalid,
            ModelImportResult.NO_SPACE to FoundationR.string.ai_model_settings_download_no_space,
            ModelImportResult.FAILED to FoundationR.string.ai_model_settings_download_failed,
            ModelImportResult.CHECKSUM_MISMATCH to FoundationR.string.ai_model_settings_checksum_mismatch,
        )
        cases.forEach { (result, message) ->
            val model = viewModel(FakeStore().apply { downloadResult = result })

            model.downloadModel(E2B)

            assertEquals(result.name, AiSettingsMessage(message), model.uiState.value.message)
            assertFalse(model.uiState.value.isDownloading)
        }
    }

    @Test
    fun `a download that throws ends as a failure instead of crashing`() {
        val model = viewModel(FakeStore().apply { downloadError = IllegalStateException("network") })

        model.downloadModel(E2B)

        assertEquals(AiSettingsMessage(FoundationR.string.ai_model_settings_download_failed), model.uiState.value.message)
        assertNull(model.uiState.value.downloadingModel)
    }

    @Test
    fun `an import blocks a download and vice versa`() {
        val store = FakeStore()
        val importGate = CompletableDeferred<Unit>().also { store.importGate = it }
        val model = viewModel(store)

        model.importModel(source)
        model.downloadModel(E2B)

        assertEquals(0, store.downloadCalls)
        importGate.complete(Unit)

        val downloadGate = CompletableDeferred<Unit>().also { store.downloadGate = it }
        model.downloadModel(E2B)
        model.importModel(source)

        assertEquals(1, store.importCalls)
        assertEquals(1, store.downloadCalls)
        downloadGate.complete(Unit)
    }

    @Test
    fun `an unverified installed model is hashed on start`() {
        val store = FakeStore().apply {
            install(E2B)
            checksums[E2B] = ModelChecksumState.UNKNOWN
        }
        val model = viewModel(store)

        assertEquals(1, store.verifyCalls)
        assertEquals(ModelChecksumState.VERIFIED, model.uiState.value.models.first { it.fileName == E2B }.checksum)
        assertTrue(model.uiState.value.verifying.isEmpty())
    }

    @Test
    fun `a changed hash alerts the user and offers an update`() {
        val store = FakeStore().apply {
            install(E2B)
            checksums[E2B] = ModelChecksumState.UNKNOWN
            verifyResult = ModelChecksumState.OUTDATED
        }
        val model = viewModel(store)

        assertEquals(
            AiSettingsMessage(FoundationR.string.ai_model_settings_outdated_alert, "gemma-4-E2B-it"),
            model.uiState.value.message,
        )
        assertTrue(model.uiState.value.models.first { it.fileName == E2B }.canUpdate)
    }

    @Test
    fun `an update of an outdated model is allowed even though it is installed`() {
        val store = FakeStore().apply {
            install(E2B)
            checksums[E2B] = ModelChecksumState.OUTDATED
        }
        val model = viewModel(store)

        model.downloadModel(E2B)

        assertEquals(1, store.downloadCalls)
        assertEquals(E2B, store.downloaded)
    }

    @Test
    fun `the size of kept downloads is listed and refreshed`() {
        val store = FakeStore().apply { cacheBytes = 1_500_000_000 }
        val model = viewModel(store)

        assertEquals(1_500_000_000L, model.uiState.value.cachedDownloadBytes)

        store.cacheBytes = 2_000_000_000
        model.refresh()

        assertEquals(2_000_000_000L, model.uiState.value.cachedDownloadBytes)
    }

    @Test
    fun `clearing the cache reports the outcome and empties the size`() {
        val store = FakeStore().apply { cacheBytes = 900_000_000 }
        val model = viewModel(store)

        model.clearDownloadCache()

        assertEquals(1, store.clearCacheCalls)
        assertEquals(0L, model.uiState.value.cachedDownloadBytes)
        assertEquals(AiSettingsMessage(FoundationR.string.ai_model_settings_cache_cleared), model.uiState.value.message)
    }

    @Test
    fun `a failed cache clear is reported`() {
        val store = FakeStore().apply {
            cacheBytes = 1
            clearCacheResult = false
        }
        val model = viewModel(store)

        model.clearDownloadCache()

        assertEquals(AiSettingsMessage(FoundationR.string.ai_model_settings_cache_clear_failed), model.uiState.value.message)
    }

    @Test
    fun `a running transfer blocks clearing the cache`() {
        val store = FakeStore()
        val gate = CompletableDeferred<Unit>().also { store.downloadGate = it }
        val model = viewModel(store)

        model.downloadModel(E2B)
        model.clearDownloadCache()

        assertEquals(0, store.clearCacheCalls)
        gate.complete(Unit)
    }

    @Test
    fun `delete removes the model and reports the outcome`() {
        val store = FakeStore().apply { install(E4B) }
        val model = viewModel(store)

        model.deleteModel(E4B)
        assertEquals(AiSettingsMessage(FoundationR.string.ai_model_settings_deleted), model.uiState.value.message)
        assertFalse(model.uiState.value.models.first { it.fileName == E4B }.installed)

        model.deleteModel(E4B)
        assertEquals(AiSettingsMessage(FoundationR.string.ai_model_settings_delete_failed), model.uiState.value.message)
    }

    @Test
    fun `switching to a valid model makes it active and names it in the message`() {
        val store = FakeStore().apply {
            install(E4B)
            install(E2B)
        }
        val model = viewModel(store)
        assertTrue(model.uiState.value.models.first { it.fileName == E4B }.active)

        model.switchModel(E2B)

        val state = model.uiState.value
        assertFalse(state.isSwitching)
        assertTrue(state.models.first { it.fileName == E2B }.active)
        assertEquals(AiSettingsMessage(FoundationR.string.ai_model_settings_switched, "gemma-4-E2B-it"), state.message)
    }

    @Test
    fun `only models that can be switched to reach the store`() {
        val store = FakeStore().apply {
            install(E4B)
            install(QWEN)
            noVision += QWEN
        }
        val model = viewModel(store)

        model.switchModel(E4B) // already active
        model.switchModel(QWEN) // cannot read images
        model.switchModel(E2B) // not installed

        assertEquals(0, store.selectCalls)
        assertNull(model.uiState.value.message)
    }

    @Test
    fun `a switch the store refuses is reported`() {
        val store = FakeStore().apply {
            install(E4B)
            install(E2B)
            refuseSelect = true
        }
        val model = viewModel(store)

        model.switchModel(E2B)

        assertEquals(AiSettingsMessage(FoundationR.string.ai_model_settings_switch_failed), model.uiState.value.message)
        assertTrue(model.uiState.value.models.first { it.fileName == E4B }.active)
    }

    @Test
    fun `an unsupported device never starts an import`() {
        val store = FakeStore(supported = false)
        val model = viewModel(store)

        model.importModel(source)

        assertFalse(model.uiState.value.isSupported)
        assertEquals(0, store.importCalls)
    }

    @Test
    fun `refresh picks up a model copied in with adb`() {
        val store = FakeStore()
        val model = viewModel(store)
        assertTrue(model.uiState.value.models.none { it.installed })

        store.install(E2B)
        model.refresh()

        assertTrue(model.uiState.value.models.first { it.fileName == E2B }.installed)
    }

    private class FakeStore(supported: Boolean = true) : AiModelStore {
        override val isSupported = supported
        private val installed = mutableSetOf<String>()
        val noVision = mutableSetOf<String>()
        private var selected: String? = null
        var importResult = ModelImportResult.SUCCESS
        var importError: Exception? = null
        var importGate: CompletableDeferred<Unit>? = null
        var importCalls = 0
        var downloadCalls = 0
        var downloaded: String? = null
        var downloadResult = ModelImportResult.SUCCESS
        var downloadError: Exception? = null
        var downloadGate: CompletableDeferred<Unit>? = null
        var cacheBytes = 0L
        var clearCacheCalls = 0
        var clearCacheResult = true
        val checksums = mutableMapOf<String, ModelChecksumState>()
        var verifyCalls = 0
        var verifyResult: ModelChecksumState? = null
        var selectCalls = 0
        var refuseSelect = false

        fun install(name: String) {
            installed += name
        }

        private fun names() = (listOf(E4B, E2B) + installed).distinct()

        override fun directoryPath() = "/storage/models"

        override fun models(): List<OnDeviceAiModel> {
            val active = usableModels().firstOrNull()?.name
            return names().map { name ->
                OnDeviceAiModel(
                    fileName = name,
                    sizeBytes = if (name in installed) 1L shl 30 else 0L,
                    installed = name in installed,
                    problem = if (name in noVision) ModelProblem.NO_VISION else null,
                    active = name == active,
                    selected = name == selected,
                    downloadSizeBytes = if (name in listOf(E4B, E2B)) 1L shl 30 else 0L,
                    checksum = when {
                        name !in installed -> ModelChecksumState.NOT_APPLICABLE
                        else -> checksums[name] ?: ModelChecksumState.VERIFIED
                    },
                )
            }
        }

        override fun usableModels(): List<File> =
            names().filter { it in installed && it !in noVision }
                .sortedBy { it != selected }
                .map { File(directoryPath(), it) }

        override suspend fun select(fileName: String): Boolean {
            selectCalls++
            if (refuseSelect) return false
            selected = fileName
            return true
        }

        override fun markUnloadable(model: File) = Unit

        override suspend fun import(source: Uri, onProgress: (Int) -> Unit): ModelImportResult {
            importCalls++
            onProgress(40)
            importGate?.await()
            importError?.let { throw it }
            if (importResult == ModelImportResult.SUCCESS) installed += E4B
            return importResult
        }

        override suspend fun download(fileName: String, onProgress: (Int) -> Unit): ModelImportResult {
            downloadCalls++
            downloaded = fileName
            onProgress(30)
            downloadGate?.await()
            downloadError?.let { throw it }
            if (downloadResult == ModelImportResult.SUCCESS) installed += fileName
            return downloadResult
        }

        override suspend fun verify(fileName: String): ModelChecksumState {
            verifyCalls++
            val state = verifyResult ?: ModelChecksumState.VERIFIED
            checksums[fileName] = state
            return state
        }

        override fun downloadCacheBytes(): Long = cacheBytes

        override suspend fun clearDownloadCache(): Boolean {
            clearCacheCalls++
            if (clearCacheResult) cacheBytes = 0
            return clearCacheResult
        }

        override suspend fun delete(fileName: String): Boolean = installed.remove(fileName)
    }

    private companion object {
        const val E4B = "gemma-4-E4B-it.litertlm"
        const val E2B = "gemma-4-E2B-it.litertlm"
        const val QWEN = "Qwen3-ASR-1.7B-15s.litertlm"
    }
}
