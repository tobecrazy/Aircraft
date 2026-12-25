package com.young.ondeviceai.gui

import com.young.foundation.R as FoundationR

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.young.ondeviceai.R
import com.young.foundation.ui.dialogs.showThemed
import com.young.ondeviceai.ui.maxContentWidth
import com.young.foundation.ui.theme.AccentGreen
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography
import com.young.foundation.ui.theme.BackgroundDark
import com.young.foundation.ui.theme.FlashSurface
import com.young.foundation.ui.theme.HeaderBackground
import com.young.foundation.ui.theme.NeonDivider
import com.young.foundation.ui.theme.TextBody
import com.young.foundation.ui.theme.TextBright
import com.young.foundation.ui.theme.TextSubtle
import com.young.ondeviceai.data.CardAiModelNote
import com.young.ondeviceai.data.ModelChecksumState
import com.young.ondeviceai.data.ModelProblem
import com.young.ondeviceai.data.OnDeviceAiModel
import com.young.ondeviceai.viewmodel.OnDeviceAiSettingsUiState
import com.young.ondeviceai.viewmodel.OnDeviceAiSettingsViewModel

private val WarningAmber = Color(0xFFFFC107)
private val CardShape = RoundedCornerShape(16.dp)
private val InnerShape = RoundedCornerShape(10.dp)
private val ButtonShape = RoundedCornerShape(14.dp)

/**
 * Screen for the models the card scanner and the local chat fall back to: device
 * support, the model folder, every model file with its status, import with
 * progress, delete, and switching to any valid model after a confirmation.
 * Imported models stay in the folder until deleted here. Reached from
 * Settings › Support & Tools and from the card scanner's AI status line, so it
 * stays open to every user regardless of the developer unlock.
 */
class OnDeviceAiSettingsActivity : BaseOnDeviceAiActivity() {

    private lateinit var viewModel: OnDeviceAiSettingsViewModel

    // A .litertlm file has no registered MIME type, so any document is offered;
    // the store rejects names it does not support.
    private val modelPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importModel(uri)
    }

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        viewModel = ViewModelProvider(
            this,
            OnDeviceAiSettingsViewModel.Factory(this)
        )[OnDeviceAiSettingsViewModel::class.java]
    }

    override fun onResume() {
        super.onResume()
        // adb may have copied a model in while this screen was in the background.
        if (::viewModel.isInitialized) viewModel.refresh()
    }

    override fun initializeUI() {
        // Use SystemBarStyle.dark on both bars so the system always renders light icons,
        // even when the device is in light mode: this screen is always dark.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            AircraftTheme(typography = TacticalTypography, extended = true) {
                val uiState by viewModel.uiState.collectAsState()
                LaunchedEffect(uiState.message) {
                    uiState.message?.let { message ->
                        val text = message.arg?.let { getString(message.res, it) } ?: getString(message.res)
                        ThemedMessage.makeText(this@OnDeviceAiSettingsActivity, text, ThemedMessage.LENGTH_SHORT).show()
                        viewModel.consumeMessage()
                    }
                }
                OnDeviceAiSettingsScreen(
                    uiState = uiState,
                    onBack = { finish() },
                    onImport = { modelPickerLauncher.launch(arrayOf("*/*")) },
                    onDownload = viewModel::downloadModel,
                    onClearCache = viewModel::clearDownloadCache,
                    onDelete = ::confirmDelete,
                    onSwitch = ::confirmSwitch,
                    onOpenChat = { startActivity(Intent(this@OnDeviceAiSettingsActivity, OnDeviceAiChatActivity::class.java)) },
                )
            }
        }
    }

    private fun confirmSwitch(fileName: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(FoundationR.string.ai_model_settings_switch_title)
            .setMessage(getString(FoundationR.string.ai_model_settings_switch_message, fileName.removeSuffix(".litertlm")))
            .setPositiveButton(FoundationR.string.ai_model_settings_switch_confirm) { _, _ -> viewModel.switchModel(fileName) }
            .setNegativeButton(FoundationR.string.ai_model_settings_cancel, null)
            .showThemed(cornerRadiusDp = 28f)
    }

    private fun confirmDelete(fileName: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(FoundationR.string.ai_model_settings_delete_title)
            .setMessage(getString(FoundationR.string.ai_model_settings_delete_message, fileName))
            .setPositiveButton(FoundationR.string.ai_model_settings_delete) { _, _ -> viewModel.deleteModel(fileName) }
            .setNegativeButton(FoundationR.string.ai_model_settings_cancel, null)
            .showThemed(cornerRadiusDp = 28f)
    }
}

@Composable
internal fun OnDeviceAiSettingsScreen(
    uiState: OnDeviceAiSettingsUiState,
    onBack: () -> Unit,
    onImport: () -> Unit,
    onDownload: (String) -> Unit,
    onClearCache: () -> Unit,
    onDelete: (String) -> Unit,
    onSwitch: (String) -> Unit,
    onOpenChat: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
    ) {
        AiSettingsHeader(onBack = onBack)
        NeonDivider()
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                // Content scrolls behind the navigation bar but its end stays reachable.
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                )
                .maxContentWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AiSummaryCard(supported = uiState.isSupported)
            if (uiState.isSupported) {
                if (uiState.models.any { it.installed && it.problem == null && !it.unusable }) {
                    ChatEntryButton(onClick = onOpenChat)
                }
                ModelSettingsContent(
                    uiState = uiState,
                    onImport = onImport,
                    onDownload = onDownload,
                    onClearCache = onClearCache,
                    onDelete = onDelete,
                    onSwitch = onSwitch,
                )
            }
        }
    }
}

@Composable
private fun AiSummaryCard(supported: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(Brush.linearGradient(listOf(AccentGreen.copy(alpha = 0.16f), HeaderBackground)))
            .border(1.dp, AccentGreen.copy(alpha = 0.3f), CardShape)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        IconBadge(iconRes = R.drawable.ic_ondeviceai_model, tint = AccentGreen, size = 44.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(FoundationR.string.ai_model_settings_summary),
                color = TextBody,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.Monospace,
            )
            if (!supported) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(InnerShape)
                        .background(WarningAmber.copy(alpha = 0.12f))
                        .border(1.dp, WarningAmber.copy(alpha = 0.35f), InnerShape)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_ondeviceai_warning),
                        contentDescription = null,
                        tint = WarningAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(FoundationR.string.ai_model_settings_unsupported),
                        color = WarningAmber,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.testTag("txt_ai_unsupported")
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatEntryButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("btn_open_ai_chat"),
        shape = ButtonShape,
        border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.4f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentGreen)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ai_chat_new),
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(FoundationR.string.ai_chat_open),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ModelSettingsContent(
    uiState: OnDeviceAiSettingsUiState,
    onImport: () -> Unit,
    onDownload: (String) -> Unit,
    onClearCache: () -> Unit,
    onDelete: (String) -> Unit,
    onSwitch: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AiSectionLabel(FoundationR.string.ai_model_settings_section_models)
        uiState.models.forEach { model ->
            ModelRow(
                model = model,
                actionsEnabled = !uiState.isBusy,
                checking = model.fileName in uiState.verifying,
                downloadProgress = if (uiState.downloadingModel == model.fileName) uiState.downloadProgress else null,
                onDownload = { onDownload(model.fileName) },
                onDelete = { onDelete(model.fileName) },
                onSwitch = { onSwitch(model.fileName) },
            )
        }

        uiState.importProgress?.let { progress -> ImportProgressPanel(progress = progress) }

        Button(
            onClick = onImport,
            enabled = !uiState.isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("btn_import_ai_model"),
            shape = ButtonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentGreen,
                contentColor = BackgroundDark,
                disabledContainerColor = AccentGreen.copy(alpha = 0.16f),
                disabledContentColor = TextSubtle
            )
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ondeviceai_import),
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(FoundationR.string.ai_model_settings_import),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
        }

        if (uiState.cachedDownloadBytes > 0) {
            DownloadCachePanel(
                bytes = uiState.cachedDownloadBytes,
                enabled = !uiState.isBusy,
                onClear = onClearCache,
            )
        }

        uiState.directoryPath?.let { directory ->
            AiSectionLabel(FoundationR.string.ai_model_settings_section_folder)
            ModelFolderPanel(
                directory = directory,
                command = "adb shell cp /sdcard/Download/${uiState.models.firstOrNull()?.fileName.orEmpty()} $directory/"
            )
        }
    }
}

@Composable
private fun DownloadCachePanel(bytes: Long, enabled: Boolean, onClear: () -> Unit) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(FlashSurface)
            .border(1.dp, AccentGreen.copy(alpha = 0.14f), CardShape)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(FoundationR.string.ai_model_settings_cache_title),
                color = TextBright,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = stringResource(
                    FoundationR.string.ai_model_settings_cache_body,
                    Formatter.formatShortFileSize(context, bytes)
                ),
                color = TextSubtle,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.testTag("txt_ai_cache_size"),
            )
        }
        TextButton(
            onClick = onClear,
            enabled = enabled,
            modifier = Modifier.testTag("btn_clear_download_cache"),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ai_model_delete),
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(FoundationR.string.ai_model_settings_cache_clear),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ImportProgressPanel(progress: Int) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress / 100f,
        label = "importProgress"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(FlashSurface)
            .border(1.dp, AccentGreen.copy(alpha = 0.3f), CardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(FoundationR.string.ai_model_settings_importing, progress),
            color = AccentGreen,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .testTag("txt_ai_import_progress")
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
        LinearProgressIndicator(
            progress = { animatedProgress },
            color = AccentGreen,
            trackColor = AccentGreen.copy(alpha = 0.18f),
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
        )
    }
}

@Composable
private fun ModelFolderPanel(directory: String, command: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(FlashSurface)
            .border(1.dp, AccentGreen.copy(alpha = 0.14f), CardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconBadge(iconRes = R.drawable.ic_ai_model_folder, tint = AccentGreen, size = 36.dp)
            SelectionContainer(modifier = Modifier.weight(1f)) {
                Text(
                    text = directory,
                    color = TextBright,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.testTag("txt_ai_model_folder")
                )
            }
        }
        Text(
            text = stringResource(FoundationR.string.ai_model_settings_adb_hint),
            color = TextSubtle,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.Monospace,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(InnerShape)
                .background(BackgroundDark)
                .border(1.dp, AccentGreen.copy(alpha = 0.18f), InnerShape)
                .padding(12.dp)
        ) {
            Text(
                text = "$",
                color = AccentGreen.copy(alpha = 0.5f),
                fontSize = 11.sp,
                lineHeight = 16.sp,
                fontFamily = FontFamily.Monospace,
            )
            SelectionContainer(modifier = Modifier.weight(1f)) {
                Text(
                    text = command,
                    color = AccentGreen,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
    }
}

@Composable
private fun ModelRow(
    model: OnDeviceAiModel,
    actionsEnabled: Boolean,
    /** True while this file's SHA-256 is being computed. */
    checking: Boolean,
    /** 0–100 while this model is downloading, null otherwise. */
    downloadProgress: Int?,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    onSwitch: () -> Unit,
) {
    val context = LocalContext.current
    val (statusRes, statusColor) = when {
        !model.installed -> FoundationR.string.ai_model_settings_status_missing to TextSubtle
        model.problem == ModelProblem.NO_VISION -> FoundationR.string.ai_model_settings_problem_no_vision to WarningAmber
        model.problem == ModelProblem.NOT_LLM -> FoundationR.string.ai_model_settings_problem_not_llm to WarningAmber
        model.problem == ModelProblem.UNREADABLE -> FoundationR.string.ai_model_settings_problem_unreadable to WarningAmber
        model.unusable -> FoundationR.string.ai_model_settings_status_unusable to WarningAmber
        model.active -> FoundationR.string.ai_model_settings_status_active to AccentGreen
        else -> FoundationR.string.ai_model_settings_status_installed to TextBody
    }
    val checksumRes = when {
        checking -> FoundationR.string.ai_model_settings_checksum_checking
        model.checksum == ModelChecksumState.VERIFIED -> FoundationR.string.ai_model_settings_checksum_ok
        model.checksum == ModelChecksumState.OUTDATED -> FoundationR.string.ai_model_settings_checksum_outdated
        else -> null
    }
    val checksumColor = if (model.checksum == ModelChecksumState.OUTDATED) WarningAmber else AccentGreen
    val noteRes = when (model.note) {
        CardAiModelNote.E4B -> FoundationR.string.ai_model_settings_note_e4b
        CardAiModelNote.E2B -> FoundationR.string.ai_model_settings_note_e2b
        CardAiModelNote.LFM3 -> FoundationR.string.ai_model_settings_note_lfm3
        CardAiModelNote.MINICPM_V4 -> FoundationR.string.ai_model_settings_note_minicpm_v4
        CardAiModelNote.QWEN35_VL -> FoundationR.string.ai_model_settings_note_qwen35_vl
        CardAiModelNote.GEMMA4_12B -> FoundationR.string.ai_model_settings_note_gemma4_12b
        CardAiModelNote.OTHER -> FoundationR.string.ai_model_settings_note_other.takeIf { model.problem == null }
    }
    val hasProblem = model.installed && (model.problem != null || model.unusable)
    val borderColor = when {
        model.active -> AccentGreen.copy(alpha = 0.6f)
        hasProblem -> WarningAmber.copy(alpha = 0.3f)
        else -> AccentGreen.copy(alpha = 0.14f)
    }
    val useLabel = stringResource(FoundationR.string.ai_model_settings_use)
    val downloadLabel = stringResource(
        if (model.keptBytes > 0) FoundationR.string.ai_model_settings_resume else FoundationR.string.ai_model_settings_download
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            // Tapping a model the scanner could use opens the same confirmation as Use.
            .then(
                if (model.canSwitchTo) {
                    Modifier.clickable(
                        enabled = actionsEnabled,
                        onClickLabel = useLabel,
                        role = Role.Button,
                        onClick = onSwitch,
                    )
                } else {
                    Modifier
                }
            )
            .testTag("row_ai_model_${model.fileName}"),
        shape = CardShape,
        color = FlashSurface,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (model.active) {
                        Modifier.background(
                            Brush.horizontalGradient(listOf(AccentGreen.copy(alpha = 0.1f), Color.Transparent))
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = if (model.installed) 6.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(
                    iconRes = if (hasProblem) R.drawable.ic_ondeviceai_warning else R.drawable.ic_ondeviceai_model,
                    tint = statusColor,
                    size = 40.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = model.fileName.removeSuffix(".litertlm"),
                        color = if (model.installed) TextBright else TextSubtle,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                    noteRes?.let {
                        Text(
                            text = stringResource(it),
                            color = TextSubtle,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(
                            text = stringResource(statusRes),
                            color = statusColor,
                            textTag = "txt_ai_model_status_${model.fileName}",
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val shownBytes = if (model.installed) model.sizeBytes else model.downloadSizeBytes
                        if (shownBytes > 0) {
                            Text(
                                text = Formatter.formatShortFileSize(context, shownBytes),
                                color = TextSubtle,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            }
            checksumRes?.let {
                Text(
                    text = stringResource(it),
                    color = if (checking) TextSubtle else checksumColor,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .padding(start = 52.dp)
                        .testTag("txt_ai_checksum_${model.fileName}"),
                )
            }
            if (model.installed) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // An update fetches the whole model again, so it shows the same progress as a download.
                    if (downloadProgress != null) {
                        ModelDownloadProgress(progress = downloadProgress, modifier = Modifier.weight(1f))
                    }
                    if (model.canUpdate && downloadProgress == null) {
                        Button(
                            onClick = onDownload,
                            enabled = actionsEnabled,
                            modifier = Modifier.testTag("btn_update_${model.fileName}"),
                            shape = ButtonShape,
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WarningAmber.copy(alpha = 0.18f),
                                contentColor = WarningAmber
                            )
                        ) {
                            Text(
                                text = stringResource(FoundationR.string.ai_model_settings_update),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    TextButton(
                        onClick = onDelete,
                        enabled = actionsEnabled,
                        modifier = Modifier.testTag("btn_delete_${model.fileName}"),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ai_model_delete),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(FoundationR.string.ai_model_settings_delete),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (model.canSwitchTo) {
                        Button(
                            onClick = onSwitch,
                            enabled = actionsEnabled,
                            modifier = Modifier.testTag("btn_use_${model.fileName}"),
                            shape = ButtonShape,
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentGreen.copy(alpha = 0.16f),
                                contentColor = AccentGreen
                            )
                        ) {
                            Text(useLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (model.canDownload) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (downloadProgress != null) {
                    ModelDownloadProgress(progress = downloadProgress)
                } else {
                    Button(
                        onClick = onDownload,
                        enabled = actionsEnabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_download_${model.fileName}"),
                        shape = ButtonShape,
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentGreen.copy(alpha = 0.16f),
                            contentColor = AccentGreen
                        )
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ondeviceai_import),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = downloadLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelDownloadProgress(progress: Int, modifier: Modifier = Modifier) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress / 100f,
        label = "downloadProgress"
    )
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(FoundationR.string.ai_model_settings_downloading, progress),
            color = AccentGreen,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .testTag("txt_ai_download_progress")
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
        LinearProgressIndicator(
            progress = { animatedProgress },
            color = AccentGreen,
            trackColor = AccentGreen.copy(alpha = 0.18f),
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
        )
    }
}

@Composable
private fun StatusPill(text: String, color: Color, textTag: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.testTag(textTag)
        )
    }
}

@Composable
private fun IconBadge(iconRes: Int, tint: Color, size: Dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.14f))
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.5f)
        )
    }
}

@Composable
private fun AiSectionLabel(titleRes: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(AccentGreen)
        )
        Text(
            text = stringResource(titleRes),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
            modifier = Modifier
                .padding(start = 8.dp)
                .semantics { heading() }
        )
    }
}

@Composable
private fun AiSettingsHeader(onBack: () -> Unit) {
    // The header background runs under the status bar; only its content is inset.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(HeaderBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .heightIn(min = 56.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .testTag("btn_back")
                .padding(start = 4.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ondeviceai_back),
                contentDescription = stringResource(FoundationR.string.ai_model_settings_back),
                tint = AccentGreen
            )
        }
        Text(
            text = stringResource(FoundationR.string.ai_model_settings_title),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 56.dp)
                .semantics { heading() },
            color = AccentGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.25.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
