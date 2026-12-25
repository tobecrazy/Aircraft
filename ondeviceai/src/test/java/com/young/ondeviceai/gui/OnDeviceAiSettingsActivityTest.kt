package com.young.ondeviceai.gui

import com.young.foundation.R as FoundationR

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.young.ondeviceai.R
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography
import com.young.ondeviceai.data.CardAiModelNote
import com.young.ondeviceai.data.ModelChecksumState
import com.young.ondeviceai.data.ModelProblem
import com.young.ondeviceai.data.OnDeviceAiModel
import com.young.ondeviceai.viewmodel.OnDeviceAiSettingsUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w420dp-h2000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnDeviceAiSettingsActivityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<OnDeviceAiSettingsActivity>()

    private fun string(res: Int) = composeRule.activity.getString(res)

    private val models = listOf(
        OnDeviceAiModel(
            E4B,
            sizeBytes = 3_659_530_240,
            installed = true,
            unusable = true,
            note = CardAiModelNote.E4B,
        ),
        OnDeviceAiModel(
            E2B,
            sizeBytes = 2_588_147_712,
            installed = true,
            active = true,
            note = CardAiModelNote.E2B,
        ),
    )

    private fun show(
        state: OnDeviceAiSettingsUiState,
        onImport: () -> Unit = {},
        onDownload: (String) -> Unit = {},
        onClearCache: () -> Unit = {},
        onDelete: (String) -> Unit = {},
        onSwitch: (String) -> Unit = {},
        onOpenChat: () -> Unit = {},
    ) {
        composeRule.activity.setContent {
            AircraftTheme(typography = TacticalTypography, extended = true) {
                OnDeviceAiSettingsScreen(
                    uiState = state,
                    onBack = {},
                    onImport = onImport,
                    onDownload = onDownload,
                    onClearCache = onClearCache,
                    onDelete = onDelete,
                    onSwitch = onSwitch,
                    onOpenChat = onOpenChat,
                )
            }
        }
    }

    @Test
    fun `each model shows its status and installed ones can be deleted`() {
        val deleted = mutableListOf<String>()
        show(
            OnDeviceAiSettingsUiState(
                directoryPath = "/storage/models",
                models = models + OnDeviceAiModel("other.litertlm", 0, installed = false),
            ),
            onDelete = { deleted += it },
        )

        composeRule.onNodeWithText(string(FoundationR.string.ai_model_settings_status_unusable)).assertIsDisplayed()
        composeRule.onNodeWithText(string(FoundationR.string.ai_model_settings_status_active)).assertIsDisplayed()
        composeRule.onNodeWithText(string(FoundationR.string.ai_model_settings_status_missing)).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_delete_other.litertlm").assertDoesNotExist()

        composeRule.onNodeWithTag("btn_delete_$E2B").performClick()
        assertEquals(listOf(E2B), deleted)
    }

    @Test
    fun `any valid model offers Use, invalid ones say why and offer only Delete`() {
        val switched = mutableListOf<String>()
        show(
            OnDeviceAiSettingsUiState(
                models = models + listOf(
                    OnDeviceAiModel(OTHER, sizeBytes = 3_000_000_000, installed = true),
                    OnDeviceAiModel(QWEN, sizeBytes = 2_701_438_880, installed = true, problem = ModelProblem.NO_VISION),
                ),
            ),
            onSwitch = { switched += it },
        )

        composeRule.onNodeWithTag("btn_use_$E2B").assertDoesNotExist() // already in use
        composeRule.onNodeWithTag("btn_use_$E4B").assertDoesNotExist() // failed to load
        composeRule.onNodeWithTag("btn_use_$QWEN").assertDoesNotExist() // no image input
        composeRule.onNodeWithTag("btn_delete_$QWEN").assertIsDisplayed()
        composeRule.onNodeWithText(string(FoundationR.string.ai_model_settings_problem_no_vision)).assertIsDisplayed()
        composeRule.onNodeWithText(string(FoundationR.string.ai_model_settings_note_other)).assertIsDisplayed()

        composeRule.onNodeWithTag("btn_use_$OTHER").performClick()
        assertEquals(listOf(OTHER), switched)
    }

    @Test
    fun `tapping a switchable model row asks to switch, other rows do nothing`() {
        val switched = mutableListOf<String>()
        show(
            OnDeviceAiSettingsUiState(
                models = models + listOf(
                    OnDeviceAiModel(OTHER, sizeBytes = 3_000_000_000, installed = true),
                    OnDeviceAiModel(QWEN, sizeBytes = 2_701_438_880, installed = true, problem = ModelProblem.NO_VISION),
                ),
            ),
            onSwitch = { switched += it },
        )

        listOf(E2B, E4B, QWEN).forEach { composeRule.onNodeWithTag("row_ai_model_$it").performClick() }
        assertEquals(emptyList<String>(), switched)

        composeRule.onNodeWithTag("row_ai_model_$OTHER").performClick()
        assertEquals(listOf(OTHER), switched)
    }

    @Test
    fun `nothing can be switched or deleted while a switch is applied`() {
        show(
            OnDeviceAiSettingsUiState(
                models = models + OnDeviceAiModel(OTHER, sizeBytes = 1, installed = true),
                isSwitching = true,
            ),
        )

        composeRule.onNodeWithTag("btn_use_$OTHER").assertIsNotEnabled()
        composeRule.onNodeWithTag("row_ai_model_$OTHER").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_delete_$OTHER").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_import_ai_model").assertIsNotEnabled()
    }

    @Test
    fun `import button opens the picker and the folder is shown with the adb command`() {
        var imports = 0
        show(OnDeviceAiSettingsUiState(directoryPath = "/storage/models", models = models), onImport = { imports++ })

        composeRule.onNodeWithTag("btn_import_ai_model").performClick()
        assertEquals(1, imports)
        composeRule.onNodeWithTag("txt_ai_model_folder").assertIsDisplayed()
        composeRule.onNodeWithText("adb shell cp /sdcard/Download/$E4B /storage/models/").assertIsDisplayed()
    }

    @Test
    fun `an import in progress shows its percentage and locks import and delete`() {
        show(OnDeviceAiSettingsUiState(models = models, importProgress = 42))

        composeRule.onNodeWithText(composeRule.activity.getString(FoundationR.string.ai_model_settings_importing, 42))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("btn_import_ai_model").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_delete_$E2B").assertIsNotEnabled()
    }

    @Test
    fun `a missing catalog model shows its download size and can be downloaded`() {
        val downloads = mutableListOf<String>()
        show(
            OnDeviceAiSettingsUiState(
                models = listOf(OnDeviceAiModel(E4B, 0, installed = false, downloadSizeBytes = 3_659_530_240)),
            ),
            onDownload = { downloads += it },
        )

        composeRule.onNodeWithTag("btn_download_$E4B").assertIsDisplayed()
        composeRule.onNodeWithText(string(FoundationR.string.ai_model_settings_status_missing)).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_delete_$E4B").assertDoesNotExist()

        composeRule.onNodeWithTag("btn_download_$E4B").performClick()
        assertEquals(listOf(E4B), downloads)
    }

    @Test
    fun `a download with kept bytes is offered as resume`() {
        val downloads = mutableListOf<String>()
        show(
            OnDeviceAiSettingsUiState(
                models = listOf(
                    OnDeviceAiModel(
                        E4B,
                        sizeBytes = 0,
                        installed = false,
                        downloadSizeBytes = 3_659_530_240,
                        keptBytes = 1_000_000_000,
                    )
                ),
            ),
            onDownload = { downloads += it },
        )

        composeRule.onNodeWithText(string(FoundationR.string.ai_model_settings_resume)).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_download_$E4B").performClick()
        assertEquals(listOf(E4B), downloads)
    }

    @Test
    fun `a model with no catalog entry gets no download button`() {
        show(OnDeviceAiSettingsUiState(models = listOf(OnDeviceAiModel("other.litertlm", 0, installed = false))))

        composeRule.onNodeWithTag("btn_download_other.litertlm").assertDoesNotExist()
    }

    @Test
    fun `a running download shows its percentage and locks other actions`() {
        show(
            OnDeviceAiSettingsUiState(
                models = listOf(OnDeviceAiModel(E4B, 0, installed = false, downloadSizeBytes = 3_659_530_240)),
                downloadingModel = E4B,
                downloadProgress = 42,
            ),
        )

        composeRule.onNodeWithText(composeRule.activity.getString(FoundationR.string.ai_model_settings_downloading, 42))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("btn_download_$E4B").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_import_ai_model").assertIsNotEnabled()
    }

    @Test
    fun `kept downloads show their size and a one-tap clear`() {
        var cleared = 0
        show(
            OnDeviceAiSettingsUiState(models = models, cachedDownloadBytes = 1_500_000_000),
            onClearCache = { cleared++ },
        )

        composeRule.onNodeWithTag("txt_ai_cache_size").assertIsDisplayed()
        composeRule.onNodeWithText(string(FoundationR.string.ai_model_settings_cache_title)).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_clear_download_cache").performClick()
        assertEquals(1, cleared)
    }

    @Test
    fun `no cache panel without kept downloads`() {
        show(OnDeviceAiSettingsUiState(models = models))

        composeRule.onNodeWithTag("btn_clear_download_cache").assertDoesNotExist()
    }

    @Test
    fun `clearing the cache is disabled while a transfer runs`() {
        show(
            OnDeviceAiSettingsUiState(
                models = models,
                cachedDownloadBytes = 1_000,
                downloadingModel = E2B,
                downloadProgress = 10,
            ),
        )

        composeRule.onNodeWithTag("btn_clear_download_cache").assertIsNotEnabled()
    }

    @Test
    fun `an outdated model warns and offers a one-tap update`() {
        val downloads = mutableListOf<String>()
        show(
            OnDeviceAiSettingsUiState(
                models = listOf(
                    OnDeviceAiModel(
                        E2B,
                        sizeBytes = 100,
                        installed = true,
                        note = CardAiModelNote.E2B,
                        checksum = ModelChecksumState.OUTDATED,
                    )
                ),
            ),
            onDownload = { downloads += it },
        )

        composeRule.onNodeWithText(string(FoundationR.string.ai_model_settings_checksum_outdated)).assertIsDisplayed()
        composeRule.onNodeWithTag("txt_ai_checksum_$E2B", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_update_$E2B").performClick()
        assertEquals(listOf(E2B), downloads)
    }

    @Test
    fun `a running update shows its percentage in place of the Update button`() {
        show(
            OnDeviceAiSettingsUiState(
                models = listOf(
                    OnDeviceAiModel(
                        E2B,
                        sizeBytes = 100,
                        installed = true,
                        note = CardAiModelNote.E2B,
                        checksum = ModelChecksumState.OUTDATED,
                    )
                ),
                downloadingModel = E2B,
                downloadProgress = 42,
            )
        )

        composeRule.onNodeWithText(composeRule.activity.getString(FoundationR.string.ai_model_settings_downloading, 42))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("btn_update_$E2B").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_delete_$E2B").assertIsNotEnabled()
    }

    @Test
    fun `a verified model says so and offers no update`() {
        show(
            OnDeviceAiSettingsUiState(
                models = listOf(
                    OnDeviceAiModel(E2B, sizeBytes = 100, installed = true, checksum = ModelChecksumState.VERIFIED)
                ),
            ),
        )

        composeRule.onNodeWithText(string(FoundationR.string.ai_model_settings_checksum_ok)).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_update_$E2B").assertDoesNotExist()
    }

    @Test
    fun `a model being hashed says so`() {
        show(
            OnDeviceAiSettingsUiState(
                models = listOf(OnDeviceAiModel(E2B, sizeBytes = 100, installed = true)),
                verifying = setOf(E2B),
            ),
        )

        composeRule.onNodeWithText(string(FoundationR.string.ai_model_settings_checksum_checking)).assertIsDisplayed()
    }

    @Test
    fun `an installed model offers the chat page`() {
        var opened = 0
        show(OnDeviceAiSettingsUiState(models = models), onOpenChat = { opened++ })

        composeRule.onNodeWithTag("btn_open_ai_chat").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun `a folder without a usable model offers no chat page`() {
        show(OnDeviceAiSettingsUiState(models = listOf(OnDeviceAiModel(E4B, 0, installed = false))))

        composeRule.onNodeWithTag("btn_open_ai_chat").assertDoesNotExist()
    }

    @Test
    fun `an unsupported device explains why and offers no import`() {
        show(OnDeviceAiSettingsUiState(isSupported = false, models = models))

        composeRule.onNodeWithTag("txt_ai_unsupported").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_import_ai_model").assertDoesNotExist()
    }

    private companion object {
        const val E4B = "gemma-4-E4B-it.litertlm"
        const val E2B = "gemma-4-E2B-it.litertlm"
        const val OTHER = "gemma-3n-E2B-it.litertlm"
        const val QWEN = "Qwen3-ASR-1.7B-15s.litertlm"
    }
}
