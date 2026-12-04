package com.young.ondeviceai.gui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.young.ondeviceai.R
import com.young.ondeviceai.data.ChatSession
import com.young.ondeviceai.ui.theme.AccentGreen
import com.young.ondeviceai.ui.theme.BackgroundDark
import com.young.ondeviceai.ui.theme.TextBody
import com.young.ondeviceai.ui.theme.TextBright
import com.young.ondeviceai.ui.theme.TextSubtle

/**
 * Full-screen chat history: start an empty chat, open a saved conversation,
 * delete one entry, or clear everything. Entries are stored on this device only.
 */
@Composable
internal fun ChatHistoryPanel(
    sessions: List<ChatSession>,
    onDismiss: () -> Unit,
    onNewChat: () -> Unit,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onClearAll: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = BackgroundDark) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(start = 4.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_history_back")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ondeviceai_back),
                            contentDescription = stringResource(R.string.ai_chat_history_close),
                            tint = AccentGreen
                        )
                    }
                    Text(
                        text = stringResource(R.string.ai_chat_history_title),
                        color = TextBright,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("txt_history_title")
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_history_close")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ai_chat_close),
                            contentDescription = stringResource(R.string.ai_chat_history_close),
                            tint = TextBody
                        )
                    }
                }
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = onNewChat,
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("btn_history_new"),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = AccentGreen
                        )
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ai_chat_new),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ai_chat_new_chat),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.ai_chat_history_title),
                            color = TextBody,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onClearAll,
                            enabled = sessions.isNotEmpty(),
                            modifier = Modifier.testTag("btn_history_clear_all")
                        ) {
                            Text(
                                text = stringResource(R.string.ai_chat_history_clear_all),
                                color = if (sessions.isNotEmpty()) AccentGreen else TextSubtle,
                                fontSize = 13.sp
                            )
                        }
                    }
                    if (sessions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.ai_chat_history_empty),
                                color = TextSubtle,
                                fontSize = 13.sp,
                                modifier = Modifier.testTag("txt_history_empty")
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(sessions, key = { it.id }) { session ->
                                HistoryRow(
                                    session = session,
                                    onOpen = { onOpen(session.id) },
                                    onDelete = { onDelete(session.id) }
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ai_chat_info),
                            contentDescription = null,
                            tint = TextSubtle,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ai_chat_history_note),
                            color = TextSubtle,
                            fontSize = 11.sp,
                            modifier = Modifier.testTag("txt_history_note")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(session: ChatSession, onOpen: () -> Unit, onDelete: () -> Unit) {
    val title = session.title.ifBlank { stringResource(R.string.ai_chat_history_image_chat) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen)
            .testTag("row_history_" + session.id)
            .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextBright,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.ai_chat_history_message_count, session.messages.size),
                color = TextSubtle,
                fontSize = 11.sp
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("btn_history_delete_" + session.id)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ai_model_delete),
                contentDescription = stringResource(R.string.ai_chat_history_delete),
                tint = TextSubtle,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
