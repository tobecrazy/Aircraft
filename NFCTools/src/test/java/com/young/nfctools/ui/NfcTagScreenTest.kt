package com.young.nfctools.ui

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.young.nfctools.R
import com.young.nfctools.gui.NfcTagActivity
import com.young.nfctools.tag.TagDraft
import com.young.nfctools.tag.TagMode
import com.young.nfctools.tag.TagReadResult
import com.young.nfctools.tag.TagRecord
import com.young.nfctools.tag.TagScreenState
import com.young.nfctools.tag.TagTnf
import com.young.nfctools.tag.WriteResult
import com.young.nfctools.ui.theme.AircraftTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NfcTagScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<NfcTagActivity>()

    @Test
    fun readResultShowsCapacityAndOnlyOpensRealLinks() {
        show(
            state = TagScreenState.ReadDone(
                TagReadResult.Ok(
                    records = listOf(
                        TagRecord.Uri("https://example.com/p/1"),
                        TagRecord.Text("zh", "备注"),
                        TagRecord.Other(TagTnf.MIME_MEDIA, "application/pdf", 12)
                    ),
                    writable = true,
                    usedSize = 48,
                    maxSize = 137
                )
            )
        )

        composeRule.onNodeWithTag("txt_nfc_tag_capacity")
            .assertTextEquals(composeRule.activity.getString(R.string.nfc_tag_capacity, 48, 137))
        composeRule.onNodeWithTag("txt_nfc_tag_writable").assertExists()
        composeRule.onNodeWithTag("btn_open_link").assertExists()
    }

    @Test
    fun taggedRecordWithoutAWebLinkHasNoOpenButton() {
        show(
            state = TagScreenState.ReadDone(
                TagReadResult.Ok(
                    records = listOf(TagRecord.Uri("tel:+10000000000")),
                    writable = false,
                    usedSize = 12,
                    maxSize = 137
                )
            )
        )

        composeRule.onNodeWithTag("btn_open_link").assertDoesNotExist()
        composeRule.onNodeWithTag("txt_nfc_tag_writable")
            .assertTextEquals(composeRule.activity.getString(R.string.nfc_tag_locked))
    }

    @Test
    fun nonNdefTagExplainsItself() {
        show(state = TagScreenState.ReadDone(TagReadResult.NotNdef(listOf("IsoDep", "NfcA"))))

        composeRule.onNodeWithTag("txt_nfc_tag_state").assertExists()
        composeRule.onNodeWithText("IsoDep", substring = true).assertExists()
    }

    @Test
    fun writeEditorNeedsContentBeforeWriting() {
        show(state = TagScreenState.Waiting, mode = TagMode.WRITE, draft = TagDraft())

        composeRule.onNodeWithTag("btn_start_write").assertIsNotEnabled()
    }

    @Test
    fun writeEditorRejectsANonWebLink() {
        show(
            state = TagScreenState.Waiting,
            mode = TagMode.WRITE,
            draft = TagDraft(uri = "http://")
        )

        composeRule.onNodeWithTag("btn_start_write").assertIsNotEnabled()
    }

    @Test
    fun writeEditorAcceptsAValidLink() {
        show(
            state = TagScreenState.Waiting,
            mode = TagMode.WRITE,
            draft = TagDraft(uri = "https://example.com/p/1")
        )

        composeRule.onNodeWithTag("btn_start_write").assertIsEnabled()
    }

    @Test
    fun tooLargeWriteExplainsTheSizes() {
        show(state = TagScreenState.WriteDone(WriteResult.TooLarge(300, 137)), mode = TagMode.WRITE)

        composeRule.onNodeWithTag("txt_nfc_tag_write_failure").assertExists()
        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.nfc_tag_failure_too_large, 300, 137)
        ).assertExists()
    }

    private fun show(
        state: TagScreenState,
        mode: TagMode = TagMode.READ,
        draft: TagDraft = TagDraft()
    ) {
        composeRule.activity.setContent {
            AircraftTheme {
                NfcTagScreen(
                    state = state,
                    mode = mode,
                    draft = draft,
                    onBack = {},
                    onModeChange = {},
                    onDraftChange = {},
                    onStartWrite = {},
                    onConfirmOverwrite = {},
                    onCancelOverwrite = {},
                    onRetry = {},
                    onOpenNfcSettings = {},
                    onOpenLink = {}
                )
            }
        }
    }
}
