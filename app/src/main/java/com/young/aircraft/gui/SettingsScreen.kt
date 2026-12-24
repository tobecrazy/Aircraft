package com.young.aircraft.gui

import com.young.foundation.R as FoundationR

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.young.foundation.ui.theme.AccentGreen
import com.young.foundation.ui.theme.DividerGreen
import com.young.foundation.ui.theme.themeAccent
import com.young.aircraft.R
import com.young.aircraft.data.GameDifficulty
import com.young.aircraft.data.SettingsRepository
import com.young.aircraft.viewmodel.SettingsUiState

/** Screens reachable from the settings list (clear-cache is an action, not a destination). */
enum class SettingsDestination {
    GAME_SETTINGS,
    DEVICE_INFO,
    QR_CODE_TOOL,
    ON_DEVICE_AI_MODEL,
    FLASHLIGHT,
    PUZZLE,
    LANGUAGE,
    ABOUT_AIRCRAFT,
    ABOUT_ME,
    PRIVACY_POLICY,
    DATA_AND_PRIVACY,
    DEVELOP_SETTINGS,
    ASSISTANT_TOOLS
}

// Visuals lifted from settings_* / difficulty_* / badge_* / switch_* drawables (XML→Compose migration).
// ScreenBg is shared with GameSettingsScreen (same package).
internal val ScreenBg = Color(0xFF0F1118)
internal val TileBg = Color(0x22252A3A)
internal val TitleWhite = Color(0xFFFFFFFF)
private val HeaderBg = Color(0xFF161A26)
private val HeroGradient = Brush.linearGradient(listOf(Color(0x2E162033), Color(0x1F15242F)))
private val HeroBorder: Color
    @Composable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0x33 / 255f)
private val TileBorder: Color
    @Composable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0x22 / 255f)
private val TilePressedBg = Color(0xFF2A2E44)
private val TilePressedBorder: Color
    @Composable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0x44 / 255f)
private val ChipBg = Color(0x18FFFFFF)
private val ChipBorder = Color(0x28FFFFFF)
private val ChipActiveBg: Color
    @Composable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0x26 / 255f)
private val ChipActiveBorder: Color
    @Composable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0x66 / 255f)
private val ChipText = Color(0xFFD8E0EF)
private val OptionBg = Color(0x10FFFFFF)
private val OptionBorder = Color(0x22FFFFFF)
private val OptionSelectedBg: Color
    @Composable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0x22 / 255f)
private val OptionSelectedBorder: Color
    @Composable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0xAA / 255f)
private val SummaryColor = Color(0xFFAAB4C8)
private val BannerSummaryColor = Color(0xFFCDD2E0)
private val SectionLabelColor = Color(0x88FFFFFF)
private val ActiveLabelColor = Color(0x88FFFFFF)
private val DescColor = Color(0x75FFFFFF)
private val EasyColor = Color(0xFF00FF88)
private val NormalColor = Color(0xFFFFFF00)
private val HardColor = Color(0xFFFF4444)
private val DangerText = Color(0xFFFF808D)

private val Mono = FontFamily.Monospace
private val ChipShape = RoundedCornerShape(50)
private val TileShape = RoundedCornerShape(16.dp)
private val OptionShape = RoundedCornerShape(10.dp)
private val BadgeShape = RoundedCornerShape(12.dp)

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onNavigate: (SettingsDestination) -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier,
    onThemeSelected: (String) -> Unit = {}
) {
    Column(modifier = modifier.fillMaxSize().background(ScreenBg)) {
        SettingsHeader(title = stringResource(FoundationR.string.title_activity_settings), onBack = onBack)
        Box(Modifier.fillMaxWidth().height(1.dp).background(DividerGreen))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp).padding(horizontal = 14.dp)
            ) {
                HeroCard(state)
                NavRow(
                    title = stringResource(FoundationR.string.game_settings_title),
                    summary = stringResource(FoundationR.string.game_settings_summary),
                    topMargin = 16,
                    onClick = { onNavigate(SettingsDestination.GAME_SETTINGS) }
                )
                ThemeCard(state.theme, onThemeSelected)
                SectionLabel(
                    label = stringResource(FoundationR.string.settings_support_header),
                    topMargin = 22,
                    startContent = {
                        SmallChip(text = stringResource(FoundationR.string.other_settings_header))
                    }
                )
                NavRow(
                    title = stringResource(FoundationR.string.language_settings_title),
                    summary = stringResource(FoundationR.string.language_settings_summary),
                    topMargin = 10,
                    onClick = { onNavigate(SettingsDestination.LANGUAGE) }
                )
                NavRow(
                    title = stringResource(FoundationR.string.device_info_title),
                    summary = stringResource(FoundationR.string.device_info_summary),
                    topMargin = 10,
                    onClick = { onNavigate(SettingsDestination.DEVICE_INFO) }
                )
                NavRow(
                    title = stringResource(FoundationR.string.qr_code_tool_title),
                    summary = stringResource(FoundationR.string.qr_code_tool_summary),
                    onClick = { onNavigate(SettingsDestination.QR_CODE_TOOL) }
                )
                NavRow(
                    title = stringResource(FoundationR.string.on_device_ai_model_title),
                    summary = stringResource(FoundationR.string.on_device_ai_model_summary),
                    onClick = { onNavigate(SettingsDestination.ON_DEVICE_AI_MODEL) }
                )
                NavRow(
                    title = stringResource(FoundationR.string.flashlight_title),
                    summary = stringResource(FoundationR.string.flashlight_summary),
                    onClick = { onNavigate(SettingsDestination.FLASHLIGHT) }
                )
                NavRow(
                    title = stringResource(FoundationR.string.puzzle_game_title),
                    summary = stringResource(FoundationR.string.puzzle_game_summary),
                    onClick = { onNavigate(SettingsDestination.PUZZLE) }
                )
                NavRow(
                    title = stringResource(FoundationR.string.clear_cache_title),
                    summary = stringResource(FoundationR.string.clear_cache_summary),
                    onClick = onClearCache
                ) {
                    Text(
                        text = stringResource(FoundationR.string.clear_cache_chip),
                        color = DangerText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = Mono,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .background(ChipBg, ChipShape)
                            .border(1.dp, ChipBorder, ChipShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (state.showDevelopSettings) {
                    NavRow(
                        title = stringResource(FoundationR.string.develop_settings_title),
                        summary = stringResource(FoundationR.string.develop_settings_summary),
                        onClick = { onNavigate(SettingsDestination.DEVELOP_SETTINGS) }
                    ) {
                        Text(
                            text = stringResource(FoundationR.string.develop_settings_debug_badge),
                            color = DangerText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = Mono,
                            modifier = Modifier
                                .padding(start = 12.dp)
                                .background(ChipBg, ChipShape)
                                .border(1.dp, ChipBorder, ChipShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                        Chevron(Modifier.padding(start = 12.dp))
                    }
                    NavRow(
                        title = stringResource(FoundationR.string.develop_settings_assistant_tools_button),
                        summary = stringResource(FoundationR.string.android_dev_assistant_tools_summary),
                        onClick = { onNavigate(SettingsDestination.ASSISTANT_TOOLS) }
                    ) {
                        Text(
                            text = stringResource(FoundationR.string.develop_settings_debug_badge),
                            color = DangerText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = Mono,
                            modifier = Modifier
                                .padding(start = 12.dp)
                                .background(ChipBg, ChipShape)
                                .border(1.dp, ChipBorder, ChipShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                        Chevron(Modifier.padding(start = 12.dp))
                    }
                }
                SectionLabel(
                    label = stringResource(FoundationR.string.settings_project_header),
                    topMargin = 22,
                    startContent = {
                        SmallChip(text = stringResource(FoundationR.string.about_us_title))
                    }
                )
                NavRow(
                    title = stringResource(FoundationR.string.about_aircraft_title),
                    summary = stringResource(FoundationR.string.about_aircraft_summary),
                    topMargin = 10,
                    onClick = { onNavigate(SettingsDestination.ABOUT_AIRCRAFT) }
                )
                NavRow(
                    title = stringResource(FoundationR.string.about_me_title),
                    summary = stringResource(FoundationR.string.about_me_summary),
                    onClick = { onNavigate(SettingsDestination.ABOUT_ME) }
                )
                NavRow(
                    title = stringResource(FoundationR.string.privacy_policy_title),
                    summary = stringResource(FoundationR.string.privacy_policy_summary),
                    onClick = { onNavigate(SettingsDestination.PRIVACY_POLICY) }
                )
                NavRow(
                    title = stringResource(FoundationR.string.privacy_data_title),
                    summary = stringResource(FoundationR.string.privacy_data_summary),
                    bottomMargin = 20,
                    onClick = { onNavigate(SettingsDestination.DATA_AND_PRIVACY) }
                )
            }
        }
    }
}

private val ThemeOptions = listOf(
    SettingsRepository.THEME_GREEN to FoundationR.string.theme_green,
    SettingsRepository.THEME_BLUE to FoundationR.string.theme_blue,
    SettingsRepository.THEME_PURPLE to FoundationR.string.theme_purple,
    SettingsRepository.THEME_YELLOW to FoundationR.string.theme_yellow,
    SettingsRepository.THEME_RED to FoundationR.string.theme_red,
    SettingsRepository.THEME_DYNAMIC to FoundationR.string.theme_dynamic
)

@Composable
private fun ThemeCard(selectedTheme: String, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val selectedLabel = ThemeOptions.firstOrNull { it.first == selectedTheme }?.second ?: FoundationR.string.theme_green
    SectionLabel(label = stringResource(FoundationR.string.theme_settings_title), topMargin = 22)
    BoxWithConstraints(Modifier.padding(top = 10.dp).fillMaxWidth()) {
        val rowWidth = maxWidth
        NavRow(
            title = stringResource(selectedLabel),
            summary = null,
            onClick = { expanded = true }
        ) {
            ThemeDot(themeAccent(context, selectedTheme))
            Text(
                text = if (expanded) "⌃" else "⌄",
                color = DividerGreen,
                fontSize = 16.sp,
                fontFamily = Mono,
                modifier = Modifier.padding(start = 10.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(rowWidth).background(TileBg)
        ) {
            ThemeOptions.forEach { (theme, label) ->
                val selected = theme == selectedTheme
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ThemeDot(themeAccent(context, theme))
                            Text(
                                text = stringResource(label),
                                color = if (selected) AccentGreen else TitleWhite,
                                fontFamily = Mono,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    },
                    trailingIcon = if (selected) {
                        { Text("✓", color = AccentGreen, fontFamily = Mono) }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelected(theme)
                    }
                )
            }
        }
    }
}

@Composable
private fun ThemeDot(accent: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(14.dp).background(accent, CircleShape))
}

@Composable
internal fun SettingsHeader(
    title: String,
    onBack: () -> Unit,
    endContent: (@Composable () -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding() // <- push the whole header below the status bar
            .height(52.dp)
            .background(HeaderBg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = AccentGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            letterSpacing = 0.25.sp
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .size(48.dp)
                .clickable(onClick = onBack, role = Role.Button),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_header_back),
                contentDescription = stringResource(FoundationR.string.history_cancel),
                tint = AccentGreen
            )
        }
        if (endContent != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp)
            ) {
                endContent()
            }
        }
    }
}

@Composable
private fun HeroCard(state: SettingsUiState) {
    Column(
        modifier = Modifier
            .padding(top = 16.dp)
            .fillMaxWidth()
            .background(HeroGradient, RoundedCornerShape(18.dp))
            .border(1.dp, HeroBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        SmallChip(text = stringResource(FoundationR.string.title_activity_settings))
        Text(
            text = stringResource(FoundationR.string.settings_banner_title),
            color = TitleWhite,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            modifier = Modifier.padding(top = 14.dp)
        )
        Text(
            text = stringResource(FoundationR.string.settings_banner_summary),
            color = BannerSummaryColor,
            fontSize = 13.sp,
            fontFamily = Mono,
            lineHeight = 20.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
        FlowRow(
            modifier = Modifier
                .padding(top = 16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val difficultyLabel = when (state.difficulty) {
                GameDifficulty.EASY -> stringResource(FoundationR.string.difficulty_easy)
                GameDifficulty.HARD -> stringResource(FoundationR.string.difficulty_hard)
                else -> stringResource(FoundationR.string.difficulty_normal)
            }
            StatusChip(
                text = stringResource(FoundationR.string.settings_profile_chip, difficultyLabel),
                active = true
            )
            StatusChip(
                text = stringResource(FoundationR.string.settings_sound_profile_chip, state.enabledSoundCount, state.soundOptionCount),
                active = state.enabledSoundCount > 0
            )
        }
    }
}

@Composable
internal fun DifficultyCard(state: SettingsUiState, onSelected: (GameDifficulty) -> Unit) {
    Column(
        modifier = Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .background(TileBg, TileShape)
            .border(1.dp, TileBorder, TileShape)
            .padding(16.dp)
    ) {
        Text(
            text = stringResource(FoundationR.string.settings_difficulty_card_title),
            color = TitleWhite,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono
        )
        Text(
            text = stringResource(FoundationR.string.settings_difficulty_card_summary),
            color = SummaryColor,
            fontSize = 12.sp,
            fontFamily = Mono,
            lineHeight = 17.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
        Row(
            modifier = Modifier
                .padding(top = 14.dp)
                .height(IntrinsicSize.Max)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Each card stretches to the tallest one so all three keep a consistent height.
            DifficultyOption(
                difficulty = GameDifficulty.EASY,
                selected = state.difficulty == GameDifficulty.EASY,
                badgeText = "1.2x",
                badgeColor = EasyColor,
                badgeBg = Color(0x3300FF88),
                descRes = FoundationR.string.difficulty_easy_desc,
                onClick = onSelected,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            DifficultyOption(
                difficulty = GameDifficulty.NORMAL,
                selected = state.difficulty == GameDifficulty.NORMAL,
                badgeText = "1.0x",
                badgeColor = NormalColor,
                badgeBg = Color(0x33FFFF00),
                descRes = FoundationR.string.difficulty_normal_desc,
                onClick = onSelected,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            DifficultyOption(
                difficulty = GameDifficulty.HARD,
                selected = state.difficulty == GameDifficulty.HARD,
                badgeText = "0.8x",
                badgeColor = HardColor,
                badgeBg = Color(0x33FF4444),
                descRes = FoundationR.string.difficulty_hard_desc,
                onClick = onSelected,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
        val (dotColor, labelRes) = when (state.difficulty) {
            GameDifficulty.EASY -> EasyColor to FoundationR.string.difficulty_easy
            GameDifficulty.HARD -> HardColor to FoundationR.string.difficulty_hard
            else -> NormalColor to FoundationR.string.difficulty_normal
        }
        Row(modifier = Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).background(dotColor, CircleShape))
            Text(
                text = stringResource(FoundationR.string.difficulty_current, stringResource(labelRes)),
                color = ActiveLabelColor,
                fontSize = 11.sp,
                fontFamily = Mono,
                letterSpacing = 0.1.sp,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

@Composable
private fun DifficultyOption(
    difficulty: GameDifficulty,
    selected: Boolean,
    badgeText: String,
    badgeColor: Color,
    badgeBg: Color,
    descRes: Int,
    onClick: (GameDifficulty) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(if (selected) OptionSelectedBg else OptionBg, OptionShape)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) OptionSelectedBorder else OptionBorder,
                shape = OptionShape
            )
            .selectable(selected = selected, role = Role.RadioButton) { onClick(difficulty) }
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(8.dp).background(
                when (difficulty) {
                    GameDifficulty.EASY -> EasyColor
                    GameDifficulty.HARD -> HardColor
                    else -> NormalColor
                },
                CircleShape
            )
        )
        Text(
            text = stringResource(difficulty.labelRes()),
            color = TitleWhite,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            text = badgeText,
            color = badgeColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            modifier = Modifier
                .padding(top = 4.dp)
                .background(badgeBg, BadgeShape)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        )
        Text(
            text = stringResource(descRes),
            color = DescColor,
            fontSize = 9.sp,
            fontFamily = Mono,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

private fun GameDifficulty.labelRes(): Int = when (this) {
    GameDifficulty.EASY -> FoundationR.string.difficulty_easy
    GameDifficulty.HARD -> FoundationR.string.difficulty_hard
    else -> FoundationR.string.difficulty_normal
}

@Composable
internal fun ToggleRow(
    title: String,
    status: String,
    topMargin: Int,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .padding(top = topMargin.dp)
            .fillMaxWidth()
            .background(TileBg, TileShape)
            .border(1.dp, TileBorder, TileShape)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onToggle)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = TitleWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono
            )
            Text(
                text = status,
                color = SummaryColor,
                fontSize = 11.sp,
                fontFamily = Mono,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Text(
            text = stringResource(if (checked) FoundationR.string.settings_state_on else FoundationR.string.settings_state_off),
            color = TitleWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            modifier = Modifier
                .padding(start = 12.dp)
                .background(if (checked) ChipActiveBg else ChipBg, ChipShape)
                .border(1.dp, if (checked) ChipActiveBorder else ChipBorder, ChipShape)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
        SettingsSwitch(checked = checked, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun SettingsSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(width = 44.dp, height = 26.dp)
            .background(if (checked) Color.White else Color(0xFF1F2330), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(start = if (checked) 21.dp else 3.dp)
                .size(20.dp)
                .background(if (checked) AccentGreen else Color(0xFF8F939E), CircleShape)
        )
    }
}

@Composable
internal fun MusicFormatCard(state: SettingsUiState, onFormatSelected: (String) -> Unit) {
    val isOgg = state.bgmFormat == SettingsRepository.BGM_FORMAT_OGG
    val alpha = if (state.bgSoundEnabled) 1f else 0.5f
    Column(
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .background(TileBg, TileShape)
            .border(1.dp, TileBorder, TileShape)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(FoundationR.string.bgm_format_title),
                    color = TitleWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = Mono
                )
                Text(
                    text = stringResource(FoundationR.string.bgm_format_summary),
                    color = SummaryColor,
                    fontSize = 11.sp,
                    fontFamily = Mono,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Text(
                text = stringResource(if (isOgg) FoundationR.string.bgm_format_ogg else FoundationR.string.bgm_format_mp3),
                color = TitleWhite,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .background(if (state.bgSoundEnabled) ChipActiveBg else ChipBg, ChipShape)
                    .border(1.dp, if (state.bgSoundEnabled) ChipActiveBorder else ChipBorder, ChipShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        Row(
            modifier = Modifier
                .padding(top = 12.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BgmFormatOption(
                text = stringResource(FoundationR.string.bgm_format_mp3),
                selected = !isOgg,
                enabled = state.bgSoundEnabled,
                onClick = { onFormatSelected(SettingsRepository.BGM_FORMAT_MP3) },
                modifier = Modifier.weight(1f)
            )
            BgmFormatOption(
                text = stringResource(FoundationR.string.bgm_format_ogg),
                selected = isOgg,
                enabled = state.bgSoundEnabled,
                onClick = { onFormatSelected(SettingsRepository.BGM_FORMAT_OGG) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BgmFormatOption(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = TitleWhite,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = Mono,
        textAlign = TextAlign.Center,
        modifier = modifier
            .alpha(if (enabled) 1f else 0.5f)
            .background(if (selected) OptionSelectedBg else OptionBg, OptionShape)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) OptionSelectedBorder else OptionBorder,
                shape = OptionShape
            )
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton) { onClick(text) }
            .padding(horizontal = 8.dp, vertical = 12.dp)
    )
}

@Composable
private fun NavRow(
    title: String,
    summary: String? = null,
    onClick: () -> Unit,
    topMargin: Int = 12,
    bottomMargin: Int = 0,
    endContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .padding(top = topMargin.dp, bottom = bottomMargin.dp)
            .fillMaxWidth()
            .background(TileBg, TileShape)
            .border(1.dp, TileBorder, TileShape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = TitleWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono
            )
            if (summary != null) {
                Text(
                    text = summary,
                    color = SummaryColor,
                    fontSize = 11.sp,
                    fontFamily = Mono,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        if (endContent != null) {
            endContent()
        } else {
            Chevron(Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
private fun Chevron(modifier: Modifier = Modifier) {
    Text(
        text = "›",
        color = DividerGreen,
        fontSize = 22.sp,
        fontFamily = Mono,
        modifier = modifier
    )
}

@Composable
internal fun SectionLabel(
    label: String,
    topMargin: Int,
    startContent: (@Composable () -> Unit)? = null,
    endContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .padding(top = topMargin.dp)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(width = 3.dp, height = 14.dp).background(AccentGreen))
        if (startContent != null) {
            Box(Modifier.padding(start = 8.dp)) { startContent() }
        }
        Text(
            text = label,
            color = SectionLabelColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            letterSpacing = 0.2.sp,
            modifier = Modifier.padding(start = 8.dp)
        )
        Spacer(Modifier.weight(1f))
        if (endContent != null) {
            endContent()
        }
    }
}

@Composable
private fun SmallChip(text: String) {
    Text(
        text = text,
        color = ChipText,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = Mono,
        modifier = Modifier
            .background(ChipBg, ChipShape)
            .border(1.dp, ChipBorder, ChipShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
internal fun StatusChip(text: String, active: Boolean, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = TitleWhite,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = Mono,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .background(if (active) ChipActiveBg else ChipBg, ChipShape)
            .border(1.dp, if (active) ChipActiveBorder else ChipBorder, ChipShape)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Preview(name = "Settings Screen", widthDp = 420, heightDp = 920, showBackground = true, backgroundColor = 0xFF0F1118)
@Composable
private fun SettingsScreenPreview() {
    SettingsScreen(
        state = SettingsUiState(),
        onBack = {},
        onNavigate = {},
        onClearCache = {}
    )
}
