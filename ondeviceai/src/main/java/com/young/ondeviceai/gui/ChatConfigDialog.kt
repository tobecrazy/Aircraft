package com.young.ondeviceai.gui

import com.young.foundation.R as FoundationR

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.young.ondeviceai.R
import com.young.ondeviceai.data.ChatAccelerator
import com.young.ondeviceai.data.ChatConfig
import com.young.foundation.ui.theme.AccentGreen
import com.young.foundation.ui.theme.BackgroundDark
import com.young.foundation.ui.theme.TextBody
import com.young.foundation.ui.theme.TextBright
import com.young.foundation.ui.theme.TextSubtle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Sampling and prompting settings for the local chat. Edits stay local until OK,
 * and the caller applies them to the next message.
 */
@Composable
internal fun ChatConfigDialog(
    config: ChatConfig,
    onDismiss: () -> Unit,
    onApply: (ChatConfig) -> Unit,
) {
    var draft by remember(config) { mutableStateOf(config) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                // Clamp first, then take a margin of that width, so a tablet
                // cannot stretch the dialog to the full screen.
                .widthIn(max = 420.dp)
                .fillMaxWidth(0.92f)
                .heightIn(max = 680.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(vertical = 20.dp)) {
                Text(
                    text = stringResource(FoundationR.string.ai_chat_config_title),
                    color = TextBright,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 22.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                PrimaryTabRow(
                    selectedTabIndex = tab,
                    containerColor = Color.Transparent,
                    contentColor = AccentGreen
                ) {
                    ConfigTab(
                        selected = tab == 0,
                        text = stringResource(FoundationR.string.ai_chat_config_tab_models),
                        tag = "tab_config_models",
                        onClick = { tab = 0 }
                    )
                    ConfigTab(
                        selected = tab == 1,
                        text = stringResource(FoundationR.string.ai_chat_config_tab_prompt),
                        tag = "tab_config_prompt",
                        onClick = { tab = 1 }
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (tab == 0) {
                        ModelConfigTab(config = draft, onChange = { draft = it })
                    } else {
                        PromptTab(config = draft, onChange = { draft = it })
                    }
                    Text(
                        text = stringResource(FoundationR.string.ai_chat_config_hint),
                        color = TextSubtle,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_config_cancel")
                    ) {
                        Text(stringResource(FoundationR.string.ai_model_settings_cancel), color = AccentGreen)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onApply(draft) },
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("btn_config_ok"),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentGreen,
                            contentColor = BackgroundDark
                        )
                    ) {
                        Text(stringResource(FoundationR.string.ai_chat_config_ok), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfigTab(selected: Boolean, text: String, tag: String, onClick: () -> Unit) {
    Tab(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag(tag),
        text = {
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        }
    )
}

@Composable
private fun ModelConfigTab(config: ChatConfig, onChange: (ChatConfig) -> Unit) {
    ConfigSlider(
        label = stringResource(FoundationR.string.ai_chat_config_max_tokens),
        valueText = config.maxTokens.toString(),
        value = config.maxTokens.toFloat(),
        range = ChatConfig.MIN_TOKENS.toFloat()..ChatConfig.MAX_TOKENS.toFloat(),
        onValueChange = { raw ->
            onChange(config.copy(maxTokens = (raw / 64f).roundToInt() * 64))
        }
    )
    ConfigSlider(
        label = stringResource(FoundationR.string.ai_chat_config_top_k),
        valueText = config.topK.toString(),
        value = config.topK.toFloat(),
        range = ChatConfig.MIN_TOP_K.toFloat()..ChatConfig.MAX_TOP_K.toFloat(),
        onValueChange = { raw ->
            onChange(config.copy(topK = raw.roundToInt()))
        }
    )
    ConfigSlider(
        label = stringResource(FoundationR.string.ai_chat_config_top_p),
        valueText = formatDecimal(config.topP),
        value = config.topP,
        range = ChatConfig.MIN_TOP_P..ChatConfig.MAX_TOP_P,
        onValueChange = { raw -> onChange(config.copy(topP = raw)) }
    )
    ConfigSlider(
        label = stringResource(FoundationR.string.ai_chat_config_temperature),
        valueText = formatDecimal(config.temperature),
        value = config.temperature,
        range = ChatConfig.MIN_TEMPERATURE..ChatConfig.MAX_TEMPERATURE,
        onValueChange = { raw -> onChange(config.copy(temperature = raw)) }
    )
    Text(
        text = stringResource(FoundationR.string.ai_chat_config_accelerator),
        color = TextBody,
        fontSize = 13.sp,
        modifier = Modifier.padding(top = 6.dp)
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AcceleratorChip(
            label = stringResource(FoundationR.string.ai_chat_config_cpu),
            selected = config.accelerator == ChatAccelerator.CPU,
            tag = "chip_accelerator_cpu",
            onClick = { onChange(config.copy(accelerator = ChatAccelerator.CPU)) }
        )
        AcceleratorChip(
            label = stringResource(FoundationR.string.ai_chat_config_gpu),
            selected = config.accelerator == ChatAccelerator.GPU,
            tag = "chip_accelerator_gpu",
            onClick = { onChange(config.copy(accelerator = ChatAccelerator.GPU)) }
        )
    }
}

@Composable
private fun PromptTab(config: ChatConfig, onChange: (ChatConfig) -> Unit) {
    OutlinedTextField(
        value = config.systemPrompt,
        onValueChange = { onChange(config.copy(systemPrompt = it.take(ChatConfig.MAX_SYSTEM_PROMPT_CHARS))) },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 160.dp)
            .testTag("input_system_prompt"),
        minLines = 6,
        maxLines = 12,
        textStyle = androidx.compose.ui.text.TextStyle(
            color = TextBright,
            fontSize = 13.sp,
            lineHeight = 19.sp
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AccentGreen,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            cursorColor = AccentGreen,
            focusedTextColor = TextBright,
            unfocusedTextColor = TextBright
        ),
        placeholder = {
            Text(
                text = stringResource(FoundationR.string.ai_chat_config_prompt_hint),
                color = TextSubtle,
                fontSize = 13.sp
            )
        }
    )
}

@Composable
private fun ConfigSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                color = TextBody,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
            ConfigValueBox(valueText)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = AccentGreen,
                activeTrackColor = AccentGreen,
                inactiveTrackColor = AccentGreen.copy(alpha = 0.2f)
            )
        )
    }
}

@Composable
private fun ConfigValueBox(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Text(
            text = text,
            color = TextBright,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .widthIn(min = 58.dp)
                .padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun AcceleratorChip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag(tag),
        label = { Text(label, fontSize = 12.sp) },
        leadingIcon = if (selected) {
            {
                Icon(
                    painter = painterResource(R.drawable.ic_ai_chat_check),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            null
        }
    )
}

/** Fixed dot decimal separator, matching the labels the dialog shows. */
private fun formatDecimal(value: Float): String = String.format(Locale.US, "%.2f", value)
