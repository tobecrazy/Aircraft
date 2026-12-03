package com.young.developtools.viewmodel

import android.net.Uri
import com.young.developtools.R
import com.young.developtools.utils.AiModelStore
import com.young.developtools.utils.ModelImportResult
import com.young.developtools.utils.ModelProblem
import com.young.developtools.utils.OnDeviceAiModel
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
        assertEquals(AiSettingsMessage(R.string.ai_model_settings_import_done), state.message)
        assertTrue(state.models.first { it.fileName == E4B }.installed)

        model.consumeMessage()
        assertNull(model.uiState.value.message)
    }

    @Test
    fun `import outcomes map to their messages`() {
        val cases = mapOf(
            ModelImportResult.ALREADY_INSTALLED to R.string.ai_model_settings_import_kept,
            ModelImportResult.INVALID_MODEL to R.string.ai_model_settings_import_invalid,
            ModelImportResult.UNSUPPORTED_FILE to R.string.ai_model_settings_import_unsupported,
            ModelImportResult.NO_SPACE to R.string.ai_model_settings_import_no_space,
            ModelImportResult.FAILED to R.string.ai_model_settings_import_failed,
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

        assertEquals(AiSettingsMessage(R.string.ai_model_settings_import_failed), model.uiState.value.message)
        assertFalse(model.uiState.value.isImporting)
    }

    @Test
    fun `delete removes the model and reports the outcome`() {
        val store = FakeStore().apply { install(E4B) }
        val model = viewModel(store)

        model.deleteModel(E4B)
        assertEquals(AiSettingsMessage(R.string.ai_model_settings_deleted), model.uiState.value.message)
        assertFalse(model.uiState.value.models.first { it.fileName == E4B }.installed)

        model.deleteModel(E4B)
        assertEquals(AiSettingsMessage(R.string.ai_model_settings_delete_failed), model.uiState.value.message)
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
        assertEquals(AiSettingsMessage(R.string.ai_model_settings_switched, "gemma-4-E2B-it"), state.message)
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

        assertEquals(AiSettingsMessage(R.string.ai_model_settings_switch_failed), model.uiState.value.message)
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

        override suspend fun delete(fileName: String): Boolean = installed.remove(fileName)
    }

    private companion object {
        const val E4B = "gemma-4-E4B-it.litertlm"
        const val E2B = "gemma-4-E2B-it.litertlm"
        const val QWEN = "Qwen3-ASR-1.7B-15s.litertlm"
    }
}
