package com.young.developtools.gui

import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.young.developtools.R
import com.young.developtools.gui.dialogs.showThemed
import com.young.developtools.ui.maxContentWidth
import com.young.developtools.ui.theme.AccentGreen
import com.young.developtools.ui.theme.AircraftTheme
import com.young.developtools.ui.theme.BackgroundDark
import com.young.developtools.ui.theme.HeaderBackground
import com.young.developtools.ui.theme.NeonDivider
import com.young.developtools.ui.theme.TextBody
import com.young.developtools.ui.theme.TextSubtle
import com.young.developtools.utils.DeveloperMode
import com.young.developtools.utils.ModelProblem
import com.young.developtools.utils.OnDeviceAiModel
import com.young.developtools.utils.SUPPORTED_CARD_AI_MODELS
import com.young.developtools.viewmodel.OnDeviceAiSettingsUiState
import com.young.developtools.viewmodel.OnDeviceAiSettingsViewModel

private val PanelBg = Color(0x22252A3A)
private val PanelBorder = Color(0x2200FF88)
private val SectionLabel = Color(0x66FFFFFF)
private val WarningAmber = Color(0xFFFFC107)
private val DangerRed = Color(0xFFFF5555)

/**
 * Developer screen for the models the card scanner falls back to: device
 * support, the model folder, every model file with its status, import with
 * progress, delete, and switching to any valid model after a confirmation.
 * Imported models stay in the folder until deleted here. Reached from
 * Developer Settings › Internal tools and from the card scanner's AI status line.
 */
class OnDeviceAiSettingsActivity : BaseAircraftActivity() {

    private lateinit var viewModel: OnDeviceAiSettingsViewModel

    // A .litertlm file has no registered MIME type, so any document is offered;
    // the store rejects names it does not support.
    private val modelPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importModel(uri)
    }

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        if (!DeveloperMode.isEnabled(this)) {
            finish()
            return
        }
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
        enableEdgeToEdge()
        setContent {
            AircraftTheme {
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
                    onDelete = ::confirmDelete,
                    onSwitch = ::confirmSwitch,
                )
            }
        }
    }

    private fun confirmSwitch(fileName: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.ai_model_settings_switch_title)
            .setMessage(getString(R.string.ai_model_settings_switch_message, fileName.removeSuffix(".litertlm")))
            .setPositiveButton(R.string.ai_model_settings_switch_confirm) { _, _ -> viewModel.switchModel(fileName) }
            .setNegativeButton(R.string.history_cancel, null)
            .showThemed()
    }

    private fun confirmDelete(fileName: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.ai_model_settings_delete_title)
            .setMessage(getString(R.string.ai_model_settings_delete_message, fileName))
            .setPositiveButton(R.string.ai_model_settings_delete) { _, _ -> viewModel.deleteModel(fileName) }
            .setNegativeButton(R.string.history_cancel, null)
            .showThemed()
    }
}

@Composable
internal fun OnDeviceAiSettingsScreen(
    uiState: OnDeviceAiSettingsUiState,
    onBack: () -> Unit,
    onImport: () -> Unit,
    onDelete: (String) -> Unit,
    onSwitch: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AiSettingsHeader(onBack = onBack)
        NeonDivider()
        Column(
            modifier = Modifier
                .weight(1f)
                .maxContentWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.ai_model_settings_summary),
                color = TextBody,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontFamily = FontFamily.Monospace,
            )
            if (!uiState.isSupported) {
                Text(
                    text = stringResource(R.string.ai_model_settings_unsupported),
                    color = WarningAmber,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.testTag("txt_ai_unsupported")
                )
            } else {
                ModelSettingsContent(uiState = uiState, onImport = onImport, onDelete = onDelete, onSwitch = onSwitch)
            }
        }
    }
}

@Composable
private fun ModelSettingsContent(
    uiState: OnDeviceAiSettingsUiState,
    onImport: () -> Unit,
    onDelete: (String) -> Unit,
    onSwitch: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AiSectionLabel(R.string.ai_model_settings_section_models)
        uiState.models.forEach { model ->
            ModelRow(
                model = model,
                actionsEnabled = !uiState.isBusy,
                onDelete = { onDelete(model.fileName) },
                onSwitch = { onSwitch(model.fileName) },
            )
        }

        val progress = uiState.importProgress
        if (progress != null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.ai_model_settings_importing, progress),
                    color = AccentGreen,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.testTag("txt_ai_import_progress")
                )
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    color = AccentGreen,
                    trackColor = AccentGreen.copy(alpha = 0.2f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Button(
            onClick = onImport,
            enabled = !uiState.isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("btn_import_ai_model"),
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.40f)),
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentGreen.copy(alpha = 0.06f),
                contentColor = AccentGreen
            )
        ) {
            Text(
                text = stringResource(R.string.ai_model_settings_import),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
        }

        uiState.directoryPath?.let { directory ->
            AiSectionLabel(R.string.ai_model_settings_section_folder)
            SelectionContainer {
                Text(
                    text = directory,
                    color = TextBody,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.testTag("txt_ai_model_folder")
                )
            }
            Text(
                text = stringResource(R.string.ai_model_settings_adb_hint),
                color = TextSubtle,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
            )
            SelectionContainer {
                Text(
                    text = "adb shell cp /sdcard/Download/${uiState.models.firstOrNull()?.fileName.orEmpty()} $directory/",
                    color = AccentGreen,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PanelBg, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                )
            }
        }
    }
}

@Composable
private fun ModelRow(
    model: OnDeviceAiModel,
    actionsEnabled: Boolean,
    onDelete: () -> Unit,
    onSwitch: () -> Unit,
) {
    val context = LocalContext.current
    val (statusRes, statusColor) = when {
        !model.installed -> R.string.ai_model_settings_status_missing to TextSubtle
        model.problem == ModelProblem.NO_VISION -> R.string.ai_model_settings_problem_no_vision to WarningAmber
        model.problem == ModelProblem.NOT_LLM -> R.string.ai_model_settings_problem_not_llm to WarningAmber
        model.problem == ModelProblem.UNREADABLE -> R.string.ai_model_settings_problem_unreadable to WarningAmber
        model.unusable -> R.string.ai_model_settings_status_unusable to WarningAmber
        model.active -> R.string.ai_model_settings_status_active to AccentGreen
        else -> R.string.ai_model_settings_status_installed to TextBody
    }
    val noteRes = when (model.fileName) {
        SUPPORTED_CARD_AI_MODELS[0] -> R.string.ai_model_settings_note_e4b
        SUPPORTED_CARD_AI_MODELS[1] -> R.string.ai_model_settings_note_e2b
        else -> R.string.ai_model_settings_note_other.takeIf { model.problem == null }
    }
    val rowShape = RoundedCornerShape(12.dp)
    val useLabel = stringResource(R.string.ai_model_settings_use)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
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
        shape = rowShape,
        color = PanelBg,
        border = BorderStroke(1.dp, if (model.active) AccentGreen.copy(alpha = 0.5f) else PanelBorder)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = model.fileName.removeSuffix(".litertlm"),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
                noteRes?.let {
                    Text(
                        text = stringResource(it),
                        color = TextSubtle,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(statusRes),
                        color = statusColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .testTag("txt_ai_model_status_${model.fileName}")
                    )
                    if (model.installed) {
                        Text(
                            text = Formatter.formatShortFileSize(context, model.sizeBytes),
                            color = TextSubtle,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
            if (model.canSwitchTo) {
                TextButton(
                    onClick = onSwitch,
                    enabled = actionsEnabled,
                    modifier = Modifier.testTag("btn_use_${model.fileName}"),
                    colors = ButtonDefaults.textButtonColors(contentColor = AccentGreen)
                ) {
                    Text(useLabel, fontSize = 12.sp)
                }
            }
            if (model.installed) {
                TextButton(
                    onClick = onDelete,
                    enabled = actionsEnabled,
                    modifier = Modifier.testTag("btn_delete_${model.fileName}"),
                    colors = ButtonDefaults.textButtonColors(contentColor = DangerRed)
                ) {
                    Text(stringResource(R.string.ai_model_settings_delete), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun AiSectionLabel(titleRes: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .background(AccentGreen)
        )
        Text(
            text = stringResource(titleRes),
            color = SectionLabel,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.2.sp,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@Composable
private fun AiSettingsHeader(onBack: () -> Unit) {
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
                .testTag("btn_back")
                .padding(start = 4.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_header_back),
                contentDescription = stringResource(R.string.history_back),
                tint = AccentGreen
            )
        }
        Text(
            text = stringResource(R.string.ai_model_settings_title),
            modifier = Modifier.align(Alignment.Center),
            color = AccentGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.25.sp
        )
    }
}
