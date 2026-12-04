package com.young.ondeviceai.viewmodel

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.young.ondeviceai.R
import com.young.ondeviceai.data.AiModelStore
import com.young.ondeviceai.data.ModelImportResult
import com.young.ondeviceai.data.OnDeviceAiModel
import com.young.ondeviceai.data.OnDeviceAiModelStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A one-shot message, optionally formatted with one argument (a model name). */
data class AiSettingsMessage(@StringRes val res: Int, val arg: String? = null)

data class OnDeviceAiSettingsUiState(
    val isSupported: Boolean = true,
    val directoryPath: String? = null,
    val models: List<OnDeviceAiModel> = emptyList(),
    /** 0–100 while a model file is being copied in, null otherwise. */
    val importProgress: Int? = null,
    /** The catalog model being fetched, null when no download is running. */
    val downloadingModel: String? = null,
    /** 0–100 while [downloadingModel] is being fetched. */
    val downloadProgress: Int = 0,
    /** Bytes kept from interrupted downloads, resumable or removable. */
    val cachedDownloadBytes: Long = 0,
    /** True while a switch is being applied, so a second tap cannot race it. */
    val isSwitching: Boolean = false,
    /** For the screen to show and then [OnDeviceAiSettingsViewModel.consumeMessage]. */
    val message: AiSettingsMessage? = null,
) {
    val isImporting: Boolean get() = importProgress != null
    val isDownloading: Boolean get() = downloadingModel != null

    /** Import, download, delete and switch are mutually exclusive. */
    val isBusy: Boolean get() = isImporting || isDownloading || isSwitching
}

/**
 * Manages the side-loaded models the card scanner falls back to: lists them
 * with their status, imports a picked file, deletes one, and switches the
 * scanner to any valid model (the screen confirms a switch first).
 */
class OnDeviceAiSettingsViewModel(
    private val store: AiModelStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnDeviceAiSettingsUiState(isSupported = store.isSupported))
    val uiState: StateFlow<OnDeviceAiSettingsUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    /** Re-reads the folder; called on resume because adb can copy a model in meanwhile. */
    fun refresh() {
        viewModelScope.launch(ioDispatcher) { reload() }
    }

    /** Downloads a catalog model the screen listed as [OnDeviceAiModel.canDownload]. */
    fun downloadModel(fileName: String) {
        val state = _uiState.value
        if (!store.isSupported || state.isBusy) return
        if (state.models.none { it.fileName == fileName && it.canDownload }) return
        _uiState.update { it.copy(downloadingModel = fileName, downloadProgress = 0) }
        viewModelScope.launch(ioDispatcher) {
            val result = try {
                store.download(fileName) { progress -> _uiState.update { it.copy(downloadProgress = progress) } }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                ModelImportResult.FAILED
            }
            reload()
            _uiState.update {
                it.copy(
                    downloadingModel = null,
                    downloadProgress = 0,
                    message = AiSettingsMessage(result.downloadMessageRes()),
                )
            }
        }
    }

    fun importModel(source: Uri) {
        if (!store.isSupported || _uiState.value.isBusy) return
        _uiState.update { it.copy(importProgress = 0) }
        viewModelScope.launch(ioDispatcher) {
            val result = try {
                store.import(source) { progress -> _uiState.update { it.copy(importProgress = progress) } }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                ModelImportResult.FAILED
            }
            reload()
            _uiState.update { it.copy(importProgress = null, message = AiSettingsMessage(result.messageRes())) }
        }
    }

    /** Applies a switch the user already confirmed; ignored for a model that cannot be used. */
    fun switchModel(fileName: String) {
        val state = _uiState.value
        if (state.isBusy || state.models.none { it.fileName == fileName && it.canSwitchTo }) return
        _uiState.update { it.copy(isSwitching = true) }
        viewModelScope.launch(ioDispatcher) {
            val switched = try {
                store.select(fileName)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                false
            }
            reload()
            _uiState.update {
                it.copy(
                    isSwitching = false,
                    message = if (switched) {
                        AiSettingsMessage(R.string.ai_model_settings_switched, fileName.removeSuffix(".litertlm"))
                    } else {
                        AiSettingsMessage(R.string.ai_model_settings_switch_failed)
                    },
                )
            }
        }
    }

    fun deleteModel(fileName: String) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch(ioDispatcher) {
            val deleted = try {
                store.delete(fileName)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                false
            }
            reload()
            _uiState.update {
                it.copy(
                    message = AiSettingsMessage(
                        if (deleted) R.string.ai_model_settings_deleted else R.string.ai_model_settings_delete_failed
                    )
                )
            }
        }
    }

    /** Drops every incomplete download; installed models are untouched. */
    fun clearDownloadCache() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch(ioDispatcher) {
            val cleared = try {
                store.clearDownloadCache()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                false
            }
            reload()
            _uiState.update {
                it.copy(
                    message = AiSettingsMessage(
                        if (cleared) R.string.ai_model_settings_cache_cleared
                        else R.string.ai_model_settings_cache_clear_failed
                    )
                )
            }
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun reload() {
        val models = store.models()
        val directory = store.directoryPath()
        val cached = store.downloadCacheBytes()
        _uiState.update { it.copy(models = models, directoryPath = directory, cachedDownloadBytes = cached) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OnDeviceAiSettingsViewModel(OnDeviceAiModelStore(context.applicationContext)) as T
        }
    }
}

internal fun ModelImportResult.downloadMessageRes(): Int = when (this) {
    ModelImportResult.SUCCESS -> R.string.ai_model_settings_download_done
    ModelImportResult.ALREADY_INSTALLED -> R.string.ai_model_settings_import_kept
    ModelImportResult.UNSUPPORTED_FILE -> R.string.ai_model_settings_import_unsupported
    ModelImportResult.INVALID_MODEL -> R.string.ai_model_settings_download_invalid
    ModelImportResult.NO_SPACE -> R.string.ai_model_settings_download_no_space
    ModelImportResult.FAILED -> R.string.ai_model_settings_download_failed
}

internal fun ModelImportResult.messageRes(): Int = when (this) {
    ModelImportResult.SUCCESS -> R.string.ai_model_settings_import_done
    ModelImportResult.ALREADY_INSTALLED -> R.string.ai_model_settings_import_kept
    ModelImportResult.UNSUPPORTED_FILE -> R.string.ai_model_settings_import_unsupported
    ModelImportResult.INVALID_MODEL -> R.string.ai_model_settings_import_invalid
    ModelImportResult.NO_SPACE -> R.string.ai_model_settings_import_no_space
    ModelImportResult.FAILED -> R.string.ai_model_settings_import_failed
}
