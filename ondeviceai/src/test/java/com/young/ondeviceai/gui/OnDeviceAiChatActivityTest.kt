package com.young.ondeviceai.gui

import com.young.foundation.R as FoundationR

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.young.ondeviceai.R
import com.young.ondeviceai.data.ChatConfig
import com.young.ondeviceai.data.ChatMessageRecord
import com.young.ondeviceai.data.ChatSession
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography
import com.young.ondeviceai.viewmodel.ChatAttachment
import com.young.ondeviceai.viewmodel.ChatTurn
import com.young.ondeviceai.viewmodel.OnDeviceAiChatUiState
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
class OnDeviceAiChatActivityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<OnDeviceAiChatActivity>()

    private fun string(res: Int) = composeRule.activity.getString(res)

    private fun show(
        state: OnDeviceAiChatUiState,
        onBack: () -> Unit = {},
        onNewChat: () -> Unit = {},
        onDraftChange: (String) -> Unit = {},
        onPickImage: () -> Unit = {},
        onRemoveImage: () -> Unit = {},
        onOpenQrDetails: (String) -> Unit = {},
        onSend: () -> Unit = {},
        onStop: () -> Unit = {},
        onApplyConfig: (ChatConfig) -> Unit = {},
        onOpenSession: (Long) -> Unit = {},
        onDeleteSession: (Long) -> Unit = {},
        onClearHistory: () -> Unit = {},
        onToggleSkill: (String) -> Unit = {},
        onSelectChatModel: (String) -> Unit = {},
    ) {
        composeRule.activity.setContent {
            AircraftTheme(typography = TacticalTypography, extended = true) {
                OnDeviceAiChatScreen(
                    uiState = state,
                    onBack = onBack,
                    onNewChat = onNewChat,
                    onDraftChange = onDraftChange,
                    onPickImage = onPickImage,
                    onRemoveImage = onRemoveImage,
                    onOpenQrDetails = onOpenQrDetails,
                    onSend = onSend,
                    onStop = onStop,
                    onApplyConfig = onApplyConfig,
                    onOpenSession = onOpenSession,
                    onDeleteSession = onDeleteSession,
                    onClearHistory = onClearHistory,
                    onToggleSkill = onToggleSkill,
                    onSelectChatModel = onSelectChatModel,
                )
            }
        }
    }

    private val sessions = listOf(
        ChatSession(
            id = 1L,
            title = "First chat",
            messages = listOf(ChatMessageRecord(true, "Hi"), ChatMessageRecord(false, "Hello")),
            updatedAt = 2L,
        ),
        ChatSession(
            id = 2L,
            title = "",
            messages = listOf(ChatMessageRecord(true, "")),
            updatedAt = 1L,
        ),
    )

    @Test
    fun theHeaderShowsTheTitleAndAnEmptyComposerIsDisabled() {
        show(OnDeviceAiChatUiState(hasModel = true, modelChecked = true))

        composeRule.onNodeWithTag("txt_ai_chat_title").assertIsDisplayed()
        composeRule.onNodeWithText(string(FoundationR.string.ai_chat_subtitle)).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_ai_chat_send").assertIsNotEnabled()
    }

    @Test
    fun aDeviceWithoutAModelExplainsWhyAndCannotSend() {
        show(OnDeviceAiChatUiState(hasModel = false, modelChecked = true))

        composeRule.onNodeWithTag("txt_ai_chat_no_model").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_ai_chat_send").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_ai_chat_attach").assertIsNotEnabled()
    }

    @Test
    fun aQrCodeTurnRendersTheImageInsteadOfPlainText() {
        show(
            OnDeviceAiChatUiState(
                hasModel = true,
                modelChecked = true,
                turns = listOf(
                    ChatTurn(1, fromUser = true, text = "生成二维码 https://example.com"),
                    ChatTurn(2, fromUser = false, text = "Done.", qrContent = "https://example.com"),
                ),
            )
        )

        composeRule.onNodeWithTag("img_chat_qr").assertIsDisplayed()
    }

    @Test
    fun tappingAQrCodeAsksForItsDetails() {
        var opened: String? = null
        show(
            OnDeviceAiChatUiState(
                hasModel = true,
                modelChecked = true,
                turns = listOf(
                    ChatTurn(1, fromUser = false, text = "Done.", qrContent = "https://example.com"),
                ),
            ),
            onOpenQrDetails = { opened = it },
        )

        composeRule.onNodeWithTag("img_chat_qr").performClick()

        assertEquals("https://example.com", opened)
    }

    @Test
    fun theJumpButtonReturnsToTheEndAndThenDisappears() {
        val long = "Line of a long reply. ".repeat(40)
        val turns = (1..12).map { index ->
            ChatTurn(index.toLong(), fromUser = index % 2 == 1, text = "Turn " + index + " " + long)
        }
        show(OnDeviceAiChatUiState(hasModel = true, modelChecked = true, turns = turns))

        // Opening a conversation lands at the end, so there is nothing to jump to.
        composeRule.onNodeWithTag("btn_ai_chat_jump_latest").assertDoesNotExist()

        composeRule.onNodeWithTag("lst_turns").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_ai_chat_jump_latest").assertIsDisplayed()

        composeRule.onNodeWithTag("btn_ai_chat_jump_latest").performClick()
        composeRule.waitForIdle()
        // A jump that only aligns the last bubble's TOP leaves a tall reply below the
        // fold, so the button would stay forever. It must land on the end.
        composeRule.onNodeWithTag("btn_ai_chat_jump_latest").assertDoesNotExist()
    }

    @Test
    fun aSingleModelHidesTheSelectorAndTwoShowIt() {
        show(OnDeviceAiChatUiState(hasModel = true, modelChecked = true, chatModels = listOf("only.litertlm")))
        composeRule.onNodeWithTag("btn_chat_model").assertDoesNotExist()

        var selected: String? = null
        show(
            OnDeviceAiChatUiState(
                hasModel = true,
                modelChecked = true,
                chatModels = listOf("a.litertlm", "b.litertlm"),
                chatModelName = "a.litertlm",
            ),
            onSelectChatModel = { selected = it },
        )
        composeRule.onNodeWithTag("btn_chat_model").assertIsDisplayed().performClick()
        // The menu shows names without the .litertlm suffix.
        composeRule.onNodeWithText("b").performClick()
        assertEquals("b.litertlm", selected)
    }

    @Test
    fun theSkillChipIsAvailableEvenWhenMetadataDeniesToolCalling() {
        var toggles = 0
        show(
            OnDeviceAiChatUiState(
                hasModel = true,
                modelChecked = true,
                modelSupportsTools = false,
                skills = listOf(
                    com.young.ondeviceai.skill.qrcode.QrCodeSkill(
                        com.young.ondeviceai.skill.SkillDocument("QR Code", "Generate a QR code", "Use the tool."),
                        com.young.ondeviceai.skill.qrcode.ZxingQrCodeGenerator(),
                    )
                ),
            ),
            onToggleSkill = { toggles++ },
        )

        composeRule.onNodeWithTag("chip_skill_qrcode").assertIsEnabled()
        composeRule.onNodeWithTag("chip_skill_qrcode").performClick()
        assertEquals(1, toggles)
    }

    @Test
    fun typingReachesTheComposerAndAnAttachmentCanBePickedAndRemoved() {
        val drafts = mutableListOf<String>()
        var picked = 0
        var removed = 0
        val image = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        show(
            OnDeviceAiChatUiState(
                hasModel = true,
                modelChecked = true,
                attachment = ChatAttachment(image, "card.png"),
            ),
            onDraftChange = { drafts += it },
            onPickImage = { picked++ },
            onRemoveImage = { removed++ },
        )

        composeRule.onNodeWithTag("input_ai_chat").performTextInput("Hello")
        assertEquals(listOf("Hello"), drafts)

        composeRule.onNodeWithTag("btn_ai_chat_attach").performClick()
        assertEquals(1, picked)

        composeRule.onNodeWithText("card.png").assertIsDisplayed()
        composeRule.onNodeWithTag("txt_attachment_qr_decoded").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_ai_chat_remove_image").performClick()
        assertEquals(1, removed)
    }

    @Test
    fun aDecodedQrPayloadIsShownWithTheAttachmentAndInTheBubble() {
        val image = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        show(
            OnDeviceAiChatUiState(
                hasModel = true,
                modelChecked = true,
                attachment = ChatAttachment(image, "qr.png", "https://example.com"),
                turns = listOf(
                    ChatTurn(1, fromUser = true, text = "Read this", decodedQr = "https://example.com"),
                ),
            ),
        )

        composeRule.onNodeWithTag("txt_attachment_qr_decoded").assertIsDisplayed()
        composeRule.onNodeWithTag("txt_chat_qr_decoded").assertIsDisplayed()
    }

    @Test
    fun aStreamingReplyShowsStopAndBlocksBack() {
        var stops = 0
        var backs = 0
        show(
            OnDeviceAiChatUiState(
                hasModel = true,
                modelChecked = true,
                isGenerating = true,
                turns = listOf(
                    ChatTurn(1, fromUser = true, text = "Hello"),
                    ChatTurn(2, fromUser = false, isStreaming = true),
                ),
            ),
            onBack = { backs++ },
            onStop = { stops++ },
        )

        composeRule.onNodeWithTag("btn_ai_chat_send").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_ai_chat_stop").performClick()
        assertEquals(1, stops)
        composeRule.onNodeWithText(string(FoundationR.string.ai_chat_thinking)).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_ai_chat_attach").assertIsNotEnabled()

        composeRule.onNodeWithTag("btn_back").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_back").performClick()
        assertEquals(0, backs)
    }

    @Test
    fun backIsAvailableBeforeAndAfterAReply() {
        var backs = 0
        show(
            OnDeviceAiChatUiState(
                hasModel = true,
                modelChecked = true,
                turns = listOf(
                    ChatTurn(1, fromUser = true, text = "Hello"),
                    ChatTurn(2, fromUser = false, text = "Done"),
                ),
            ),
            onBack = { backs++ },
        )

        composeRule.onNodeWithTag("btn_back").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun theConfigDialogAppliesTheCurrentSettings() {
        val applied = mutableListOf<ChatConfig>()
        val config = ChatConfig(maxTokens = 512, topK = 8)
        show(
            OnDeviceAiChatUiState(hasModel = true, modelChecked = true, config = config),
            onApplyConfig = { applied += it },
        )

        composeRule.onNodeWithTag("btn_ai_chat_config").performClick()
        composeRule.onNodeWithText(string(FoundationR.string.ai_chat_config_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(FoundationR.string.ai_chat_config_tab_models)).assertIsDisplayed()
        composeRule.onNodeWithTag("tab_config_prompt").performClick()
        composeRule.onNodeWithTag("input_system_prompt").assertIsDisplayed()

        composeRule.onNodeWithTag("btn_config_ok").performClick()
        assertEquals(listOf(config), applied)
        composeRule.onNodeWithTag("btn_config_ok").assertDoesNotExist()
    }

    @Test
    fun theHistoryPanelListsOpensDeletesAndClearsChats() {
        var newChats = 0
        val opened = mutableListOf<Long>()
        val deleted = mutableListOf<Long>()
        var cleared = 0
        show(
            OnDeviceAiChatUiState(hasModel = true, modelChecked = true, sessions = sessions),
            onNewChat = { newChats++ },
            onOpenSession = { opened += it },
            onDeleteSession = { deleted += it },
            onClearHistory = { cleared++ },
        )

        composeRule.onNodeWithTag("btn_ai_chat_history").performClick()
        composeRule.onNodeWithTag("txt_history_title").assertIsDisplayed()
        composeRule.onNodeWithText(string(FoundationR.string.ai_chat_history_image_chat)).assertIsDisplayed()

        // Opening a chat closes the panel so the transcript is visible.
        composeRule.onNodeWithTag("row_history_1").performClick()
        assertEquals(listOf(1L), opened)
        composeRule.onNodeWithTag("btn_history_delete_1").assertDoesNotExist()

        composeRule.onNodeWithTag("btn_ai_chat_history").performClick()
        composeRule.onNodeWithTag("btn_history_delete_1").performClick()
        assertEquals(listOf(1L), deleted)

        composeRule.onNodeWithTag("btn_history_clear_all").performClick()
        assertEquals(1, cleared)

        composeRule.onNodeWithTag("btn_history_new").performClick()
        assertEquals(1, newChats)
    }

    @Test
    fun anEmptyHistorySaysSoAndClearAllIsDisabled() {
        show(OnDeviceAiChatUiState(hasModel = true, modelChecked = true))

        composeRule.onNodeWithTag("btn_ai_chat_history").performClick()
        composeRule.onNodeWithTag("txt_history_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_history_clear_all").assertIsNotEnabled()
    }
}
