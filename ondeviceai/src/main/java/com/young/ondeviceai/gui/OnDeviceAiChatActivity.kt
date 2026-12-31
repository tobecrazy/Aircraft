package com.young.ondeviceai.gui

import com.young.foundation.R as FoundationR

import android.net.Uri
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import com.young.ondeviceai.R
import com.young.ondeviceai.data.ChatConfig
import com.young.ondeviceai.data.ModelCapabilities
import com.young.ondeviceai.ui.maxContentWidth
import com.young.foundation.ui.theme.AccentGreen
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography
import com.young.foundation.ui.theme.BackgroundDark
import com.young.foundation.ui.theme.FlashCritical
import com.young.foundation.ui.theme.TextBody
import com.young.foundation.ui.theme.TextBright
import com.young.foundation.ui.theme.TextSubtle
import com.young.ondeviceai.skill.qrcode.ZxingQrCodeGenerator
import com.young.ondeviceai.skill.qrcode.pngDataUri
import com.young.ondeviceai.utils.GeneratedImage
import com.young.ondeviceai.utils.OnDeviceAiHost
import com.young.ondeviceai.viewmodel.ChatTurn
import com.young.ondeviceai.viewmodel.OnDeviceAiChatUiState
import com.young.ondeviceai.viewmodel.OnDeviceAiChatViewModel
import kotlinx.coroutines.launch

private val ComposerShape = RoundedCornerShape(26.dp)
private val BubbleShape = RoundedCornerShape(18.dp)
private val PreviewShape = RoundedCornerShape(12.dp)
private val QrShape = RoundedCornerShape(10.dp)

/**
 * Local AI chat page: sends prompts (and an optional image) to the installed
 * on-device model, streams the reply into the bubble, and keeps the
 * conversation in memory for follow-up turns. Nothing typed here leaves the
 * device or is written to disk.
 */
class OnDeviceAiChatActivity : BaseOnDeviceAiActivity() {

    private lateinit var viewModel: OnDeviceAiChatViewModel

    // Consumes system back (button or gesture) while a reply is streaming, so
    // the screen can only be left once the model has finished.
    private val backBlockCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = Unit
    }

    private val imagePicker = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) viewModel.attachImage(uri)
    }

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        viewModel = ViewModelProvider(this, OnDeviceAiChatViewModel.Factory(this))[OnDeviceAiChatViewModel::class.java]
    }

    override fun onResume() {
        super.onResume()
        // A model may have been imported or switched in the settings screen.
        if (::viewModel.isInitialized) viewModel.refreshModel()
    }

    /**
     * Hands a generated code to the shared image-details screen. The PNG travels
     * as a data URI, so tapping the bubble never writes anything to disk.
     */
    private fun openQrDetails(content: String) {
        val dataUri = qrRenderer.pngDataUri(content) ?: return
        OnDeviceAiHost.openGeneratedImage?.invoke(
            this,
            GeneratedImage(name = QR_FILE_NAME, description = content, dataUri = dataUri),
        )
    }

    override fun initializeUI() {
        // Use SystemBarStyle.dark on both bars so the system always renders light icons,
        // even when the device is in light mode: this screen is always dark.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        onBackPressedDispatcher.addCallback(this, backBlockCallback)
        setContent {
            AircraftTheme(typography = TacticalTypography, extended = true) {
                val uiState by viewModel.uiState.collectAsState()
                LaunchedEffect(uiState.isGenerating) {
                    backBlockCallback.isEnabled = uiState.isGenerating
                }
                LaunchedEffect(uiState.message) {
                    uiState.message?.let { message ->
                        val text = message.arg?.let { getString(message.res, it) } ?: getString(message.res)
                        ThemedMessage.makeText(this@OnDeviceAiChatActivity, text, ThemedMessage.LENGTH_SHORT).show()
                        viewModel.consumeMessage()
                    }
                }
                OnDeviceAiChatScreen(
                    uiState = uiState,
                    onBack = { if (!viewModel.uiState.value.isGenerating) finish() },
                    onNewChat = viewModel::newChat,
                    onDraftChange = viewModel::onDraftChange,
                    onPickImage = { imagePicker.launch("image/*") },
                    onRemoveImage = viewModel::removeAttachment,
                    onOpenQrDetails = ::openQrDetails,
                    onSend = viewModel::send,
                    onStop = viewModel::stop,
                    onApplyConfig = viewModel::applyConfig,
                    onOpenSession = viewModel::openSession,
                    onDeleteSession = viewModel::deleteSession,
                    onClearHistory = viewModel::clearHistory,
                    onToggleSkill = viewModel::toggleSkill,
                    onSelectChatModel = viewModel::selectChatModel,
                )
            }
        }
    }
}

@Composable
internal fun OnDeviceAiChatScreen(
    uiState: OnDeviceAiChatUiState,
    onBack: () -> Unit,
    onNewChat: () -> Unit,
    onDraftChange: (String) -> Unit,
    onPickImage: () -> Unit,
    onRemoveImage: () -> Unit,
    onOpenQrDetails: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onApplyConfig: (ChatConfig) -> Unit,
    onOpenSession: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onToggleSkill: (String) -> Unit,
    onSelectChatModel: (String) -> Unit,
) {
    var showConfig by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            // safeDrawing includes the IME, so the composer handles the bottom
            // (keyboard and navigation bar) itself instead of double-counting it.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        ChatTopBar(
            uiState = uiState,
            onBack = onBack,
            onOpenConfig = { showConfig = true },
            onOpenHistory = { showHistory = true },
        )
        SkillChipRow(uiState = uiState, onToggle = onToggleSkill)
        ChatModelRow(uiState = uiState, onSelect = onSelectChatModel)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .maxContentWidth()
        ) {
            if (uiState.turns.isEmpty()) {
                ChatEmptyState(uiState = uiState)
            } else {
                ChatTurnList(turns = uiState.turns, onOpenQrDetails = onOpenQrDetails)
            }
        }
        ChatComposer(
            uiState = uiState,
            onDraftChange = onDraftChange,
            onPickImage = onPickImage,
            onRemoveImage = onRemoveImage,
            onSend = onSend,
            onStop = onStop,
        )
    }
    if (showConfig) {
        ChatConfigDialog(
            config = uiState.config,
            onDismiss = { showConfig = false },
            onApply = { config ->
                onApplyConfig(config)
                showConfig = false
            },
        )
    }
    if (showHistory) {
        ChatHistoryPanel(
            sessions = uiState.sessions,
            onDismiss = { showHistory = false },
            onNewChat = {
                onNewChat()
                showHistory = false
            },
            onOpen = { id ->
                onOpenSession(id)
                showHistory = false
            },
            onDelete = onDeleteSession,
            onClearAll = onClearHistory,
        )
    }
}

@Composable
private fun ChatTopBar(
    uiState: OnDeviceAiChatUiState,
    onBack: () -> Unit,
    onOpenConfig: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .maxContentWidth()
            .padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            // Leaving mid-reply is only possible after stopping the generation.
            enabled = !uiState.isGenerating,
            modifier = Modifier.testTag("btn_back")
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ondeviceai_back),
                contentDescription = stringResource(FoundationR.string.ai_model_settings_back),
                tint = if (uiState.isGenerating) TextSubtle.copy(alpha = 0.4f) else AccentGreen
            )
        }
        Text(
            text = stringResource(FoundationR.string.ai_chat_title),
            color = AccentGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.25.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = 4.dp)
                .weight(1f)
                .testTag("txt_ai_chat_title")
        )
        IconButton(
            onClick = onOpenConfig,
            modifier = Modifier.testTag("btn_ai_chat_config")
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ai_chat_tune),
                contentDescription = stringResource(FoundationR.string.ai_chat_config_title),
                tint = TextBody
            )
        }
        IconButton(
            onClick = onOpenHistory,
            modifier = Modifier
                .testTag("btn_ai_chat_history")
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ai_chat_history),
                contentDescription = stringResource(FoundationR.string.ai_chat_history_title),
                tint = TextBright
            )
        }
    }
}

/**
 * One chip per shipped skill. Tool metadata does not disable skills: explicit
 * QR and flashlight requests have local fallbacks for models that omit tool calls.
 */
@Composable
private fun SkillChipRow(
    uiState: OnDeviceAiChatUiState,
    onToggle: (String) -> Unit,
) {
    if (uiState.skills.isEmpty()) return
    val capabilities = ModelCapabilities(vision = uiState.modelHasVision, tools = uiState.modelSupportsTools)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .maxContentWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (skill in uiState.skills) {
                val supported = skill.isSupported(capabilities)
                FilterChip(
                    selected = skill.id in uiState.enabledSkills,
                    onClick = { onToggle(skill.id) },
                    enabled = uiState.skillsAvailable && supported,
                    label = {
                        Text(
                            text = skill.name,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentGreen.copy(alpha = 0.18f),
                        selectedLabelColor = AccentGreen
                    ),
                    modifier = Modifier.testTag("chip_skill_" + skill.id)
                )
            }
        }
        // Metadata is not a gate; only a text-only model has something to warn about.
        if (uiState.hasModel && !uiState.modelHasVision) {
            Text(
                text = stringResource(FoundationR.string.ai_chat_skill_no_vision),
                color = TextSubtle,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.testTag("txt_skill_hint")
            )
        }
    }
}

/**
 * Which model answers here. Separate from the scanner's model because a
 * text-only model can chat and call tools but cannot read a card. Hidden when
 * only one model is installed: a choice of one is not a choice.
 */
@Composable
private fun ChatModelRow(
    uiState: OnDeviceAiChatUiState,
    onSelect: (String) -> Unit,
) {
    if (uiState.chatModels.size < 2) return
    var expanded by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .maxContentWidth()
            .padding(horizontal = 14.dp)
    ) {
        TextButton(
            onClick = { expanded = true },
            enabled = !uiState.isGenerating,
            modifier = Modifier.testTag("btn_chat_model")
        ) {
            Text(
                text = stringResource(FoundationR.string.ai_chat_model_label) + ": " +
                    (uiState.chatModelName?.removeSuffix(MODEL_SUFFIX) ?: "-") + "  ▾",
                color = TextSubtle,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (name in uiState.chatModels) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = name.removeSuffix(MODEL_SUFFIX),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (name == uiState.chatModelName) AccentGreen else TextBody
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(name)
                    }
                )
            }
        }
    }
}

@Composable
private fun ChatEmptyState(uiState: OnDeviceAiChatUiState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = stringResource(FoundationR.string.ai_chat_title),
            color = TextBright,
            fontSize = 38.sp,
            lineHeight = 44.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(FoundationR.string.ai_chat_subtitle),
            color = TextSubtle,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center
        )
        if (!uiState.isSupported || (uiState.modelChecked && !uiState.hasModel)) {
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = stringResource(
                    if (uiState.isSupported) FoundationR.string.ai_chat_no_model else FoundationR.string.ai_model_settings_unsupported
                ),
                color = FlashCritical,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.testTag("txt_ai_chat_no_model")
            )
        }
        Spacer(modifier = Modifier.weight(1.25f))
    }
}

@Composable
private fun ChatTurnList(turns: List<ChatTurn>, onOpenQrDetails: (String) -> Unit) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // A drag is the user reading back, so following the stream stops. Scrolling
    // back to the bottom resumes it.
    val dragging by listState.interactionSource.collectIsDraggedAsState()
    var userScrolledUp by remember { mutableStateOf(false) }
    LaunchedEffect(dragging) { if (dragging) userScrolledUp = true }
    LaunchedEffect(listState) {
        snapshotFlow { !listState.canScrollForward }.collect { atBottom ->
            if (atBottom) userScrolledUp = false
        }
    }
    // A new turn scrolls into view; streamed deltas follow only while the user has
    // not scrolled away. Both jump to the END of the last bubble: scrolling to its
    // start leaves a tall reply still scrolled out of view, which is why the jump
    // button used to stay on screen after being tapped.
    LaunchedEffect(turns.size) {
        if (turns.isNotEmpty()) {
            userScrolledUp = false
            listState.animateScrollToItem(turns.lastIndex, SCROLL_TO_END)
        }
    }
    LaunchedEffect(turns.lastOrNull()?.text?.length) {
        if (turns.isNotEmpty() && !userScrolledUp) listState.scrollToItem(turns.lastIndex, SCROLL_TO_END)
    }
    // Only offered while an earlier part of the conversation is scrolled out of view.
    val showJumpToLatest by remember { derivedStateOf { listState.canScrollForward } }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("lst_turns"),
            // Bottom room for the jump button, so it never sits on the last line.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 76.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(turns, key = { it.id }) { turn ->
                ChatBubble(turn = turn, onOpenQrDetails = onOpenQrDetails)
            }
        }
        if (showJumpToLatest) {
            SmallFloatingActionButton(
                onClick = {
                    scope.launch {
                        userScrolledUp = false
                        listState.animateScrollToItem(turns.lastIndex, SCROLL_TO_END)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 10.dp)
                    // SmallFloatingActionButton is 40dp; keep the 48dp touch target.
                    .minimumInteractiveComponentSize()
                    .testTag("btn_ai_chat_jump_latest"),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = AccentGreen
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ai_chat_arrow_down),
                    contentDescription = stringResource(FoundationR.string.ai_chat_jump_latest),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Rebuilds the code from the payload instead of holding a Bitmap: the turn
 * survives rotation, and history only needs text. ZXing is deterministic, so
 * the image is identical to the one the tool encoded.
 */
@Composable
private fun QrCodeImage(content: String, onClick: () -> Unit) {
    val bitmap = remember(content) { qrRenderer.encode(content) }
    Surface(
        color = Color.White,
        shape = QrShape,
        modifier = Modifier
            .testTag("img_chat_qr")
            .clip(QrShape)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(FoundationR.string.ai_chat_qr_open_details),
                onClick = onClick
            )
    ) {
        if (bitmap == null) {
            Text(
                text = content,
                color = Color.Black,
                fontSize = 12.sp,
                modifier = Modifier.padding(10.dp)
            )
        } else {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = stringResource(FoundationR.string.ai_chat_qr_code),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(200.dp)
                    .padding(6.dp)
            )
        }
    }
}

/** Encoding is pure and cheap; one instance is enough for the screen. */
private val qrRenderer = ZxingQrCodeGenerator()

/** File names read better without the format suffix in the model menu. */
private const val MODEL_SUFFIX = ".litertlm"

/** Name shown on the details screen; the extension is the download's. */
private const val QR_FILE_NAME = "qrcode.png"

/** Far past any list height: `scrollToItem` clamps it to the end. */
private const val SCROLL_TO_END = 100_000

@Composable
private fun ChatBubble(turn: ChatTurn, onOpenQrDetails: (String) -> Unit) {
    val fromUser = turn.fromUser
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .clip(BubbleShape)
                .background(
                    if (fromUser) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                    shape = BubbleShape
                )
                .padding(horizontal = 14.dp, vertical = 11.dp)
                .testTag(if (fromUser) "bubble_user" else "bubble_model"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            turn.qrContent?.let { content ->
                QrCodeImage(content = content, onClick = { onOpenQrDetails(content) })
            }
            turn.attachment?.let { attachment ->
                Image(
                    bitmap = attachment.bitmap.asImageBitmap(),
                    contentDescription = attachment.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(PreviewShape)
                )
            }
            // Saved turns keep the decoded text without the image.
            (turn.decodedQr ?: turn.attachment?.qrText)?.let { qrText ->
                Text(
                    text = stringResource(FoundationR.string.ai_chat_qr_decoded, qrText),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.testTag("txt_chat_qr_decoded")
                )
            }
            when {
                turn.errorRes != null -> SelectionContainer {
                    Text(
                        text = stringResource(turn.errorRes),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }

                turn.text.isEmpty() && turn.isStreaming -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = AccentGreen,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(FoundationR.string.ai_chat_thinking),
                        color = TextSubtle,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                else -> SelectionContainer {
                    Text(
                        text = turn.text,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatComposer(
    uiState: OnDeviceAiChatUiState,
    onDraftChange: (String) -> Unit,
    onPickImage: () -> Unit,
    onRemoveImage: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .maxContentWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Surface(
            shape = ComposerShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                uiState.attachment?.let { attachment ->
                    AttachmentPreview(
                        label = attachment.label,
                        bitmap = attachment.bitmap.asImageBitmap(),
                        qrText = attachment.qrText,
                        onRemove = onRemoveImage
                    )
                }
                BasicTextField(
                    value = uiState.draft,
                    onValueChange = onDraftChange,
                    enabled = uiState.hasModel && uiState.isSupported,
                    textStyle = TextStyle(color = TextBright, fontSize = 15.sp, lineHeight = 21.sp),
                    cursorBrush = SolidColor(AccentGreen),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 28.dp)
                        .testTag("input_ai_chat"),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (uiState.draft.isEmpty()) {
                                Text(
                                    text = stringResource(FoundationR.string.ai_chat_input_hint),
                                    color = TextSubtle,
                                    fontSize = 15.sp
                                )
                            }
                            innerTextField()
                        }
                    }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircleIconButton(
                        iconRes = R.drawable.ic_ai_chat_plus,
                        description = stringResource(FoundationR.string.ai_chat_attach),
                        // A text-only chat model cannot read the image at all.
                        enabled = uiState.hasModel && uiState.isSupported &&
                            uiState.modelHasVision && !uiState.isGenerating,
                        filled = false,
                        tag = "btn_ai_chat_attach",
                        onClick = onPickImage
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (uiState.isGenerating) {
                        CircleIconButton(
                            iconRes = R.drawable.ic_ai_chat_stop,
                            description = stringResource(FoundationR.string.ai_chat_stop),
                            enabled = true,
                            filled = true,
                            tag = "btn_ai_chat_stop",
                            onClick = onStop
                        )
                    } else {
                        CircleIconButton(
                            iconRes = R.drawable.ic_ai_chat_send,
                            description = stringResource(FoundationR.string.ai_chat_send),
                            enabled = uiState.canSend,
                            filled = true,
                            tag = "btn_ai_chat_send",
                            onClick = onSend
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentPreview(
    label: String,
    bitmap: ImageBitmap,
    qrText: String?,
    onRemove: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(PreviewShape)
            .background(BackgroundDark)
            .padding(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Text(
                text = label,
                color = TextBody,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onRemove,
                // No explicit size: the Material touch target stays at 48dp.
                modifier = Modifier.testTag("btn_ai_chat_remove_image")
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ai_chat_close),
                    contentDescription = stringResource(FoundationR.string.ai_chat_remove_image),
                    tint = TextSubtle,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        qrText?.let { text ->
            Text(
                text = stringResource(FoundationR.string.ai_chat_qr_decoded, text),
                color = TextBody,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("txt_attachment_qr_decoded")
            )
        }
    }
}

@Composable
private fun CircleIconButton(
    iconRes: Int,
    description: String,
    enabled: Boolean,
    filled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val accent = if (enabled) AccentGreen else TextSubtle.copy(alpha = 0.5f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (filled) accent.copy(alpha = if (enabled) 0.2f else 0.08f) else Color.Transparent)
            .border(1.dp, if (filled) Color.Transparent else accent.copy(alpha = 0.45f), CircleShape)
            // The label is the only description; the icon itself has none.
            .semantics { contentDescription = description }
            .testTag(tag)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Preview(name = "AI chat · empty", widthDp = 411, heightDp = 891, showBackground = true, backgroundColor = 0xFF0F1118)
@Composable
private fun OnDeviceAiChatEmptyPreview() {
    AircraftTheme(typography = TacticalTypography, extended = true) {
        OnDeviceAiChatScreen(
            uiState = OnDeviceAiChatUiState(
                hasModel = true,
                modelChecked = true,
            ),
            onBack = {},
            onNewChat = {},
            onDraftChange = {},
            onPickImage = {},
            onRemoveImage = {},
            onOpenQrDetails = {},
            onSend = {},
            onStop = {},
            onApplyConfig = {},
            onOpenSession = {},
            onDeleteSession = {},
            onClearHistory = {},
            onToggleSkill = {},
            onSelectChatModel = {},
        )
    }
}

@Preview(name = "AI chat · conversation", widthDp = 411, heightDp = 891, showBackground = true, backgroundColor = 0xFF0F1118)
@Composable
private fun OnDeviceAiChatConversationPreview() {
    AircraftTheme(typography = TacticalTypography, extended = true) {
        OnDeviceAiChatScreen(
            uiState = OnDeviceAiChatUiState(
                hasModel = true,
                modelChecked = true,
                draft = "And how do I stop one?",
                turns = listOf(
                    ChatTurn(1, fromUser = true, text = "What does this on-device model run on?"),
                    ChatTurn(2, fromUser = false, text = "It runs entirely on this phone through LiteRT-LM, so nothing leaves the device."),
                ),
            ),
            onBack = {},
            onNewChat = {},
            onDraftChange = {},
            onPickImage = {},
            onRemoveImage = {},
            onOpenQrDetails = {},
            onSend = {},
            onStop = {},
            onApplyConfig = {},
            onOpenSession = {},
            onDeleteSession = {},
            onClearHistory = {},
            onToggleSkill = {},
            onSelectChatModel = {},
        )
    }
}
