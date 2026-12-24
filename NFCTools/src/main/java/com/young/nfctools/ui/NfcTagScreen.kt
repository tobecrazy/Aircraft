package com.young.nfctools.ui

import com.young.foundation.R as FoundationR

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.young.nfctools.R
import com.young.nfctools.tag.TagDraft
import com.young.nfctools.tag.TagMessage
import com.young.nfctools.tag.TagMode
import com.young.nfctools.tag.TagReadResult
import com.young.nfctools.tag.TagRecord
import com.young.nfctools.tag.TagScreenState
import com.young.nfctools.tag.TAG_LANGUAGES
import com.young.nfctools.tag.TagTnf
import com.young.nfctools.tag.WriteResult
import com.young.nfctools.tag.asDisplayText
import com.young.foundation.ui.theme.AccentGreen
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography
import com.young.foundation.ui.theme.BackgroundDark
import com.young.foundation.ui.theme.DangerRed
import com.young.foundation.ui.theme.HeaderBackground
import com.young.foundation.ui.theme.NeonDivider
import com.young.foundation.ui.theme.TextBody
import com.young.foundation.ui.theme.TextBright
import com.young.foundation.ui.theme.TextSubtle
import com.young.foundation.ui.theme.WarningAmber

private val ButtonShape = RoundedCornerShape(14.dp)
private val DarkText: Color
    @Composable get() = MaterialTheme.colorScheme.onPrimary

/** Characters of tag content shown per record before it is cut with an ellipsis. */
private const val RECORD_PREVIEW_CHARS = 400

/**
 * NDEF tag reader and writer. Tag content is untrusted: links are only opened after an
 * explicit confirmation, and nothing is written until the user presses "start writing".
 */
@Composable
fun NfcTagScreen(
    state: TagScreenState,
    mode: TagMode,
    draft: TagDraft,
    onBack: () -> Unit,
    onModeChange: (TagMode) -> Unit,
    onDraftChange: (TagDraft) -> Unit,
    onStartWrite: () -> Unit,
    onConfirmOverwrite: () -> Unit,
    onCancelOverwrite: () -> Unit,
    onRetry: () -> Unit,
    onOpenNfcSettings: () -> Unit,
    onOpenLink: (String) -> Unit
) {
    // Survives a rotation, so the confirmation does not vanish mid-decision.
    var linkToConfirm by rememberSaveable { mutableStateOf<String?>(null) }
    val unavailable = state == TagScreenState.Unsupported || state == TagScreenState.Disabled
    // A read or write owns the radio until it finishes; switching modes would cancel it.
    val busy = state == TagScreenState.Reading || state == TagScreenState.Writing

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TagHeader(onBack = onBack)
            NeonDivider()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 20.dp)
            ) {
                ModeSelector(
                    mode = mode,
                    enabled = !unavailable && !busy,
                    onModeChange = onModeChange
                )
                Box(modifier = Modifier.padding(top = 16.dp)) {
                    when {
                        state == TagScreenState.Unsupported -> StatusPanel(
                            title = stringResource(FoundationR.string.nfc_state_unsupported_title),
                            message = stringResource(FoundationR.string.nfc_tag_unsupported_message),
                            actionLabel = null,
                            onAction = null
                        )
                        state == TagScreenState.Disabled -> StatusPanel(
                            title = stringResource(FoundationR.string.nfc_state_disabled_title),
                            message = stringResource(FoundationR.string.nfc_tag_disabled_message),
                            actionLabel = stringResource(FoundationR.string.nfc_open_settings),
                            onAction = onOpenNfcSettings
                        )
                        mode == TagMode.READ -> ReadSection(
                            state = state,
                            onRetry = onRetry,
                            onRequestOpenLink = { linkToConfirm = it }
                        )
                        else -> WriteSection(
                            state = state,
                            draft = draft,
                            onDraftChange = onDraftChange,
                            onStartWrite = onStartWrite,
                            onEditAgain = onRetry
                        )
                    }
                }
            }
        }

        linkToConfirm?.let { url ->
            AlertDialog(
                onDismissRequest = { linkToConfirm = null },
                title = { Text(stringResource(FoundationR.string.nfc_tag_open_link_title)) },
                text = { Text(url.asDisplayText(RECORD_PREVIEW_CHARS)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            linkToConfirm = null
                            onOpenLink(url)
                        }
                    ) {
                        Text(stringResource(FoundationR.string.nfc_tag_open), color = AccentGreen)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { linkToConfirm = null }) {
                        Text(stringResource(FoundationR.string.nfc_tag_cancel), color = TextSubtle)
                    }
                },
                containerColor = HeaderBackground
            )
        }

        val overwrite = state as? TagScreenState.OverwriteRequired
        if (overwrite != null) {
            AlertDialog(
                onDismissRequest = onCancelOverwrite,
                title = { Text(stringResource(FoundationR.string.nfc_tag_overwrite_title)) },
                text = {
                    Text(
                        stringResource(
                            FoundationR.string.nfc_tag_overwrite_message,
                            overwrite.recordCount,
                            overwrite.usedSize
                        )
                    )
                },
                confirmButton = {
                    TextButton(onClick = onConfirmOverwrite) {
                        Text(stringResource(FoundationR.string.nfc_tag_overwrite_confirm), color = DangerRed)
                    }
                },
                dismissButton = {
                    TextButton(onClick = onCancelOverwrite) {
                        Text(stringResource(FoundationR.string.nfc_tag_cancel), color = TextSubtle)
                    }
                },
                containerColor = HeaderBackground
            )
        }
    }
}

@Composable
private fun TagHeader(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(HeaderBackground)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .testTag("btn_back")
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_nfc_back),
                contentDescription = stringResource(FoundationR.string.nfc_back),
                tint = AccentGreen
            )
        }
        Text(
            text = stringResource(FoundationR.string.nfc_tag_title),
            modifier = Modifier.align(Alignment.Center),
            color = AccentGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.25.sp
        )
    }
}

@Composable
private fun ModeSelector(mode: TagMode, enabled: Boolean, onModeChange: (TagMode) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ModeButton(
            label = stringResource(FoundationR.string.nfc_tag_mode_read),
            selected = mode == TagMode.READ,
            enabled = enabled,
            testTag = "btn_mode_read",
            onClick = { onModeChange(TagMode.READ) },
            modifier = Modifier.weight(1f)
        )
        ModeButton(
            label = stringResource(FoundationR.string.nfc_tag_mode_write),
            selected = mode == TagMode.WRITE,
            enabled = enabled,
            testTag = "btn_mode_write",
            onClick = { onModeChange(TagMode.WRITE) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ModeButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = 44.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) AccentGreen else HeaderBackground,
        border = BorderStroke(1.dp, if (selected) AccentGreen else AccentGreen.copy(alpha = 0.3f))
    ) {
        Text(
            text = label,
            color = if (selected) DarkText else TextSubtle,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        )
    }
}

@Composable
private fun ReadSection(
    state: TagScreenState,
    onRetry: () -> Unit,
    onRequestOpenLink: (String) -> Unit
) {
    when (state) {
        TagScreenState.Reading -> ProgressPanel(title = stringResource(FoundationR.string.nfc_tag_reading))
        is TagScreenState.ReadDone -> when (val result = state.result) {
            is TagReadResult.Ok -> RecordsPanel(
                result = result,
                onRetry = onRetry,
                onRequestOpenLink = onRequestOpenLink
            )
            is TagReadResult.NotNdef -> {
                val notNdef = stringResource(FoundationR.string.nfc_tag_not_ndef_message)
                val technologies = if (result.technologies.isEmpty()) {
                    null
                } else {
                    stringResource(
                        FoundationR.string.nfc_tag_tech_list,
                        result.technologies.joinToString(", ")
                    )
                }
                StatusPanel(
                    title = stringResource(FoundationR.string.nfc_tag_not_ndef_title),
                    message = if (technologies == null) notNdef else notNdef + "\n" + technologies,
                    actionLabel = stringResource(FoundationR.string.nfc_retry),
                    onAction = onRetry,
                    titleColor = WarningAmber
                )
            }
            else -> StatusPanel(
                title = stringResource(FoundationR.string.nfc_tag_failure_title),
                message = readFailureMessage(result),
                actionLabel = stringResource(FoundationR.string.nfc_retry),
                onAction = onRetry,
                titleColor = WarningAmber
            )
        }
        else -> WaitingPanel()
    }
}

@Composable
private fun WaitingPanel() {
    PanelCard {
        NfcGlyph(
            tint = AccentGreen,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Text(
            text = stringResource(FoundationR.string.nfc_tag_waiting_title),
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
        )
        Text(
            text = stringResource(FoundationR.string.nfc_tag_subtitle),
            color = TextBody,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
        Text(
            text = stringResource(FoundationR.string.nfc_tag_waiting_hint),
            color = TextSubtle,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
        )
    }
}

@Composable
private fun ProgressPanel(title: String) {
    PanelCard {
        NfcGlyph(
            tint = AccentGreen.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        CircularProgressIndicator(
            modifier = Modifier
                .padding(top = 18.dp)
                .size(28.dp)
                .align(Alignment.CenterHorizontally),
            color = AccentGreen,
            strokeWidth = 2.dp
        )
        Text(
            text = title,
            color = TextBright,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .testTag("txt_nfc_tag_progress")
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
        Text(
            text = stringResource(FoundationR.string.nfc_tag_hold_still),
            color = TextSubtle,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
    }
}

@Composable
private fun RecordsPanel(
    result: TagReadResult.Ok,
    onRetry: () -> Unit,
    onRequestOpenLink: (String) -> Unit
) {
    PanelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(FoundationR.string.nfc_tag_records_title),
                color = AccentGreen,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(
                    if (result.writable) FoundationR.string.nfc_tag_writable else FoundationR.string.nfc_tag_locked
                ),
                color = if (result.writable) AccentGreen else WarningAmber,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .background(
                        if (result.writable) AccentGreen.copy(alpha = 0.12f)
                        else WarningAmber.copy(alpha = 0.12f),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("txt_nfc_tag_writable")
            )
        }

        Text(
            text = stringResource(
                FoundationR.string.nfc_tag_capacity,
                result.usedSize,
                result.maxSize
            ),
            color = TextSubtle,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .padding(top = 10.dp)
                .testTag("txt_nfc_tag_capacity")
        )

        if (result.records.isEmpty()) {
            Text(
                text = stringResource(FoundationR.string.nfc_tag_empty_tag),
                color = TextSubtle,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 16.dp)
            )
        } else {
            result.records.forEachIndexed { index, record ->
                RecordRow(
                    record = record,
                    onRequestOpenLink = onRequestOpenLink,
                    modifier = Modifier.padding(top = if (index == 0) 16.dp else 14.dp)
                )
            }
        }

        TextButton(
            onClick = onRetry,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 10.dp)
                .testTag("btn_read_again")
        ) {
            Text(
                text = stringResource(FoundationR.string.nfc_tag_read_again),
                color = AccentGreen,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun RecordRow(
    record: TagRecord,
    onRequestOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(recordLabel(record)),
                color = AccentGreen,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .background(AccentGreen.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
            if (record is TagRecord.Text && record.language.isNotBlank()) {
                Text(
                    text = record.language,
                    color = TextSubtle,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }

        when (record) {
            is TagRecord.Uri -> {
                Text(
                    text = record.uri.asDisplayText(RECORD_PREVIEW_CHARS),
                    color = TextBright,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(top = 8.dp)
                )
                if (TagMessage.isValidUri(record.uri)) {
                    TextButton(
                        onClick = { onRequestOpenLink(record.uri) },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("btn_open_link")
                    ) {
                        Text(
                            text = stringResource(FoundationR.string.nfc_tag_open_link),
                            color = AccentGreen,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
            is TagRecord.Text -> Text(
                text = record.text.asDisplayText(RECORD_PREVIEW_CHARS),
                color = TextBright,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 8.dp)
            )
            is TagRecord.Other -> {
                val detail = record.typeName?.takeIf { it.isNotBlank() }
                val sizeLabel = stringResource(FoundationR.string.nfc_tag_record_bytes, record.payloadSize)
                Text(
                    text = if (detail == null) sizeLabel else detail + " · " + sizeLabel,
                    color = TextSubtle,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

private fun recordLabel(record: TagRecord): Int = when (record) {
    is TagRecord.Uri -> FoundationR.string.nfc_tag_record_uri
    is TagRecord.Text -> FoundationR.string.nfc_tag_record_text
    is TagRecord.Other -> when (record.tnf) {
        TagTnf.EMPTY -> FoundationR.string.nfc_tag_record_empty
        TagTnf.MIME_MEDIA -> FoundationR.string.nfc_tag_record_mime
        TagTnf.EXTERNAL_TYPE -> FoundationR.string.nfc_tag_record_external
        else -> FoundationR.string.nfc_tag_record_other
    }
}

@Composable
private fun WriteSection(
    state: TagScreenState,
    draft: TagDraft,
    onDraftChange: (TagDraft) -> Unit,
    onStartWrite: () -> Unit,
    onEditAgain: () -> Unit
) {
    when (state) {
        TagScreenState.Armed -> ArmedPanel(onEditAgain = onEditAgain)
        TagScreenState.Writing -> ProgressPanel(title = stringResource(FoundationR.string.nfc_tag_writing))
        is TagScreenState.WriteDone -> WriteDonePanel(
            result = state.result,
            onWriteAnother = onStartWrite
        )
        else -> WriteEditor(draft = draft, onDraftChange = onDraftChange, onStartWrite = onStartWrite)
    }
}

@Composable
private fun ArmedPanel(onEditAgain: () -> Unit) {
    PanelCard {
        NfcGlyph(
            tint = WarningAmber,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Text(
            text = stringResource(FoundationR.string.nfc_tag_armed_title),
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
        )
        Text(
            text = stringResource(FoundationR.string.nfc_tag_armed_hint),
            color = TextSubtle,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
        )
        OutlinedButton(
            onClick = onEditAgain,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .heightIn(min = 48.dp)
                .testTag("btn_edit_content"),
            shape = ButtonShape,
            border = BorderStroke(1.dp, TextSubtle.copy(alpha = 0.45f))
        ) {
            Text(
                text = stringResource(FoundationR.string.nfc_tag_armed_edit),
                color = TextSubtle,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun WriteDonePanel(result: WriteResult, onWriteAnother: () -> Unit) {
    PanelCard {
        if (result == WriteResult.Success) {
            Text(
                text = stringResource(FoundationR.string.nfc_tag_written_title),
                color = AccentGreen,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.testTag("txt_nfc_tag_written")
            )
            Text(
                text = stringResource(FoundationR.string.nfc_tag_written_note),
                color = TextBody,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .padding(top = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        } else {
            Text(
                text = stringResource(FoundationR.string.nfc_tag_failure_title),
                color = WarningAmber,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.testTag("txt_nfc_tag_write_failure")
            )
            Text(
                text = writeFailureMessage(result),
                color = TextBright,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .padding(top = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }

        Button(
            onClick = onWriteAnother,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .heightIn(min = 48.dp)
                .testTag("btn_write_again"),
            shape = ButtonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentGreen,
                contentColor = DarkText
            )
        ) {
            Text(
                text = stringResource(
                    if (result == WriteResult.Success) FoundationR.string.nfc_tag_write_again else FoundationR.string.nfc_retry
                ),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun WriteEditor(
    draft: TagDraft,
    onDraftChange: (TagDraft) -> Unit,
    onStartWrite: () -> Unit
) {
    val size = remember(draft) { TagMessage.sizeOf(draft) }
    val uriInvalid = draft.hasUri && !TagMessage.isValidUri(draft.uri)

    PanelCard {
        Text(
            text = stringResource(FoundationR.string.nfc_tag_editor_title),
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = stringResource(FoundationR.string.nfc_tag_editor_subtitle),
            color = TextSubtle,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 8.dp)
        )

        OutlinedTextField(
            value = draft.uri,
            onValueChange = { value ->
                onDraftChange(draft.copy(uri = value.take(TagDraft.MAX_URI_CHARS)))
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .testTag("field_uri"),
            label = { Text(stringResource(FoundationR.string.nfc_tag_uri_label)) },
            singleLine = true,
            isError = uriInvalid,
            textStyle = TextStyle(
                color = TextBright,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace
            ),
            colors = tagFieldColors()
        )

        OutlinedTextField(
            value = draft.text,
            onValueChange = { value ->
                onDraftChange(draft.copy(text = value.take(TagDraft.MAX_TEXT_CHARS)))
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .testTag("field_text"),
            label = { Text(stringResource(FoundationR.string.nfc_tag_text_label)) },
            minLines = 3,
            maxLines = 6,
            textStyle = TextStyle(
                color = TextBright,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace
            ),
            colors = tagFieldColors()
        )

        LanguagePicker(
            selectedCode = draft.language,
            onSelect = { code -> onDraftChange(draft.copy(language = code)) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
        )

        Text(
            text = stringResource(FoundationR.string.nfc_tag_size_preview, size),
            color = if (draft.canWrite) AccentGreen else TextSubtle,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("txt_nfc_tag_size")
        )

        if (uriInvalid) {
            Text(
                text = stringResource(FoundationR.string.nfc_tag_uri_invalid),
                color = WarningAmber,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Text(
            text = stringResource(
                if (draft.hasUri || draft.hasText) {
                    FoundationR.string.nfc_tag_write_note
                } else {
                    FoundationR.string.nfc_tag_write_need_content
                }
            ),
            color = TextSubtle,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 12.dp)
        )

        Button(
            onClick = onStartWrite,
            enabled = draft.canWrite,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .heightIn(min = 48.dp)
                .testTag("btn_start_write"),
            shape = ButtonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentGreen,
                contentColor = DarkText
            )
        ) {
            Text(
                text = stringResource(FoundationR.string.nfc_tag_write_start),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Language of the text record. The list mirrors the app's language setting (four languages);
 * a tag cannot follow the system, so the current app locale is preselected instead.
 */
@Composable
private fun LanguagePicker(
    selectedCode: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = TAG_LANGUAGES.firstOrNull { it.code.equals(selectedCode, ignoreCase = true) }
        ?: TAG_LANGUAGES.first()

    BoxWithConstraints(modifier) {
        Surface(
            onClick = { expanded = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_language"),
            shape = RoundedCornerShape(4.dp),
            color = HeaderBackground,
            border = BorderStroke(
                1.dp,
                if (expanded) AccentGreen else AccentGreen.copy(alpha = 0.3f)
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(FoundationR.string.nfc_tag_language_label),
                    color = TextSubtle,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(selected.labelRes),
                    color = AccentGreen,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "\u25BE",
                    color = AccentGreen,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .clearAndSetSemantics {}
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(maxWidth)
        ) {
            TAG_LANGUAGES.forEach { language ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(language.labelRes),
                            color = if (language.code == selected.code) AccentGreen else Color.White,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    onClick = {
                        onSelect(language.code)
                        expanded = false
                    },
                    modifier = Modifier.testTag("language_option_" + language.code)
                )
            }
        }
    }
}

@Composable
private fun tagFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextBright,
    unfocusedTextColor = TextBright,
    focusedBorderColor = AccentGreen,
    unfocusedBorderColor = AccentGreen.copy(alpha = 0.3f),
    errorBorderColor = WarningAmber,
    focusedLabelColor = AccentGreen,
    unfocusedLabelColor = TextSubtle,
    cursorColor = AccentGreen
)

@Composable
private fun StatusPanel(
    title: String,
    message: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    titleColor: Color = WarningAmber
) {
    PanelCard {
        Text(
            text = title,
            color = titleColor,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.testTag("txt_nfc_tag_state")
        )
        Text(
            text = message,
            color = TextSubtle,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .padding(top = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
        if (actionLabel != null && onAction != null) {
            Button(
                onClick = onAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp)
                    .heightIn(min = 48.dp)
                    .testTag("btn_nfc_tag_action"),
                shape = ButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGreen,
                    contentColor = DarkText
                )
            ) {
                Text(actionLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun readFailureMessage(result: TagReadResult): String = stringResource(
    when (result) {
        TagReadResult.TagLost -> FoundationR.string.nfc_tag_failure_lost
        TagReadResult.IoError -> FoundationR.string.nfc_tag_failure_io
        TagReadResult.BadFormat -> FoundationR.string.nfc_tag_failure_format
        else -> FoundationR.string.nfc_tag_failure_io
    }
)

@Composable
private fun writeFailureMessage(result: WriteResult): String = when (result) {
    WriteResult.ReadOnly -> stringResource(FoundationR.string.nfc_tag_failure_read_only)
    is WriteResult.TooLarge -> stringResource(
        FoundationR.string.nfc_tag_failure_too_large,
        result.size,
        result.maxSize
    )
    WriteResult.VerifyFailed -> stringResource(FoundationR.string.nfc_tag_failure_verify)
    WriteResult.Unsupported -> stringResource(FoundationR.string.nfc_tag_failure_unsupported)
    WriteResult.TagLost -> stringResource(FoundationR.string.nfc_tag_failure_lost)
    WriteResult.IoError -> stringResource(FoundationR.string.nfc_tag_failure_io)
    WriteResult.BadFormat -> stringResource(FoundationR.string.nfc_tag_failure_format)
    WriteResult.Success, is WriteResult.OverwriteRequired -> ""
}

@Preview(name = "NFC tag read", showBackground = true, backgroundColor = 0xFF0F1118, widthDp = 400, heightDp = 840)
@Composable
private fun NfcTagReadPreview() {
    AircraftTheme(typography = TacticalTypography, extended = true) {
        NfcTagScreen(
            state = TagScreenState.ReadDone(
                TagReadResult.Ok(
                    records = listOf(
                        TagRecord.Uri("https://example.com/p/123"),
                        TagRecord.Text("zh", "示例文本")
                    ),
                    writable = true,
                    usedSize = 48,
                    maxSize = 137
                )
            ),
            mode = TagMode.READ,
            draft = TagDraft(),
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

@Preview(name = "NFC tag write", showBackground = true, backgroundColor = 0xFF0F1118, widthDp = 400, heightDp = 840)
@Composable
private fun NfcTagWritePreview() {
    AircraftTheme(typography = TacticalTypography, extended = true) {
        NfcTagScreen(
            state = TagScreenState.Waiting,
            mode = TagMode.WRITE,
            draft = TagDraft(uri = "https://example.com/p/123", text = "示例文本"),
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
