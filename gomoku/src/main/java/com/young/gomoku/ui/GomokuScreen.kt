package com.young.gomoku.ui

import com.young.foundation.R as FoundationR

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.VibrationEffect
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.young.foundation.ui.theme.AccentGreen
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.BackgroundDark
import com.young.foundation.ui.theme.DangerRed
import com.young.foundation.ui.theme.DividerGreen
import com.young.foundation.ui.theme.HeaderBackground
import com.young.foundation.ui.theme.NeonDivider
import com.young.foundation.ui.theme.PanelBg
import com.young.foundation.ui.theme.TacticalTypography
import com.young.foundation.ui.theme.TextBody
import com.young.foundation.ui.theme.TextBright
import com.young.foundation.ui.theme.TextSubtle
import com.young.foundation.ui.theme.WarningAmber
import com.young.foundation.ui.theme.aircraftSwitchColors
import com.young.gomoku.R
import com.young.gomoku.engine.BOARD_SIZE
import com.young.gomoku.engine.CENTER
import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.ForbiddenReason
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.Point
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Stone
import com.young.gomoku.game.GOMOKU_MAX_RECORDS
import com.young.gomoku.game.GamePhase

internal val Mono = FontFamily.Monospace
private val BoardSurface = Color(0xFF171D2A)
private val BoardGrid = Color(0xFF8C97AD)
internal val TileBg = Color(0x22252A3A)
internal val TileBorder = Color(0x3300FF88)
private val SelectedBorder: Color
    @Composable get() = AccentGreen

@Composable
fun GomokuScreen(
    state: GomokuUiState,
    onBack: () -> Unit,
    onSelectDifficulty: (Difficulty) -> Unit,
    onSelectRule: (RuleProfile) -> Unit,
    onSelectHumanStone: (Stone) -> Unit,
    onToggleSlowAlert: (Boolean) -> Unit,
    onToggleUndoDisabled: (Boolean) -> Unit,
    onToggleLocalModel: (Boolean) -> Unit,
    onStart: () -> Unit,
    onOpenHistory: () -> Unit,
    onCellTap: (Int, Int) -> Unit,
    onUndo: () -> Unit,
    onRestart: () -> Unit,
    onResign: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onBackToSetup: () -> Unit,
) {
    var showResignConfirm by rememberSaveable { mutableStateOf(false) }
    var showLeaveConfirm by rememberSaveable { mutableStateOf(false) }
    val activeGame = state.phase == GamePhase.PLAYING || state.phase == GamePhase.PAUSED
    BackHandler(enabled = activeGame && !showLeaveConfirm) { showLeaveConfirm = true }
    val context = LocalContext.current
    LaunchedEffect(state.slowMoveLevel) {
        if (state.slowMoveLevel >= 2) vibrate(context)
    }
    // Keep the screen awake during an active game: the AI (especially the
    // on-device model) can take tens of seconds per move with no touches.
    val keepScreenOn = state.phase == GamePhase.PLAYING
    val view = LocalView.current
    DisposableEffect(view, keepScreenOn) {
        val window = view.context.findHostingActivity()?.window
        if (keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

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
            GomokuHeader(onBack = { if (activeGame) showLeaveConfirm = true else onBack() })
            NeonDivider()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                when (state.phase) {
                    GamePhase.SETUP -> SetupContent(
                        state = state,
                        onSelectDifficulty = onSelectDifficulty,
                        onSelectRule = onSelectRule,
                        onSelectHumanStone = onSelectHumanStone,
                        onToggleSlowAlert = onToggleSlowAlert,
                        onToggleUndoDisabled = onToggleUndoDisabled,
                        onToggleLocalModel = onToggleLocalModel,
                        onStart = onStart,
                        onOpenHistory = onOpenHistory,
                    )
                    GamePhase.PLAYING, GamePhase.PAUSED, GamePhase.FINISHED -> GameContent(
                        state = state,
                        onCellTap = onCellTap,
                        onUndo = onUndo,
                        onRestart = onRestart,
                        onResign = { showResignConfirm = true },
                        onPause = onPause,
                    )
                }
            }
        }

        if (state.phase == GamePhase.PAUSED) {
            PauseOverlay(
                onResume = onResume,
                onRestart = onRestart,
                onResign = { showResignConfirm = true },
            )
        }
        if (state.phase == GamePhase.FINISHED) {
            ResultOverlay(
                state = state,
                onNewGame = onRestart,
                onBackToSetup = onBackToSetup,
            )
        }
        if (showResignConfirm) {
            AlertDialog(
                onDismissRequest = { showResignConfirm = false },
                title = { Text(text = stringResource(FoundationR.string.gomoku_resign_title), fontFamily = Mono) },
                text = { Text(text = stringResource(FoundationR.string.gomoku_resign_message), fontFamily = Mono) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showResignConfirm = false
                            onResign()
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_gomoku_resign_confirm")
                    ) {
                        Text(text = stringResource(FoundationR.string.gomoku_resign_confirm), color = DangerRed, fontFamily = Mono)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showResignConfirm = false },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_gomoku_resign_cancel")
                    ) {
                        Text(text = stringResource(FoundationR.string.gomoku_cancel), fontFamily = Mono)
                    }
                },
                containerColor = HeaderBackground,
                textContentColor = TextBody,
            )
        }
        if (showLeaveConfirm) {
            AlertDialog(
                onDismissRequest = { showLeaveConfirm = false },
                title = { Text(text = stringResource(FoundationR.string.gomoku_leave_title), fontFamily = Mono) },
                text = { Text(text = stringResource(FoundationR.string.gomoku_leave_message), fontFamily = Mono) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showLeaveConfirm = false
                            onBackToSetup()
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_gomoku_leave_confirm")
                    ) {
                        Text(text = stringResource(FoundationR.string.gomoku_leave_confirm), color = DangerRed, fontFamily = Mono)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showLeaveConfirm = false },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_gomoku_leave_cancel")
                    ) {
                        Text(text = stringResource(FoundationR.string.gomoku_cancel), fontFamily = Mono)
                    }
                },
                containerColor = HeaderBackground,
                textContentColor = TextBody,
            )
        }
    }
}

@Composable
private fun GomokuHeader(onBack: () -> Unit) {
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
                painter = painterResource(R.drawable.ic_gomoku_back),
                contentDescription = stringResource(FoundationR.string.gomoku_back),
                tint = AccentGreen
            )
        }
        Text(
            text = stringResource(FoundationR.string.gomoku_title),
            modifier = Modifier.align(Alignment.Center),
            color = AccentGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            letterSpacing = 0.25.sp
        )
    }
}

@Composable
private fun SetupContent(
    state: GomokuUiState,
    onSelectDifficulty: (Difficulty) -> Unit,
    onSelectRule: (RuleProfile) -> Unit,
    onSelectHumanStone: (Stone) -> Unit,
    onToggleSlowAlert: (Boolean) -> Unit,
    onToggleUndoDisabled: (Boolean) -> Unit,
    onToggleLocalModel: (Boolean) -> Unit,
    onStart: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .maxContentWidth()
            .padding(horizontal = 14.dp, vertical = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TileBg, RoundedCornerShape(16.dp))
                .border(1.dp, TileBorder, RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(FoundationR.string.gomoku_setup_badge),
                color = AccentGreen,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono
            )
            Text(
                text = stringResource(FoundationR.string.gomoku_setup_title),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono,
                modifier = Modifier.padding(top = 10.dp)
            )
            Text(
                text = stringResource(FoundationR.string.gomoku_setup_summary),
                color = TextBody,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontFamily = Mono,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                text = stringResource(FoundationR.string.gomoku_points_format, state.totalPoints),
                color = AccentGreen,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono,
                modifier = Modifier.padding(top = 12.dp)
            )
        }

        SectionTitle(stringResource(FoundationR.string.gomoku_rule_title))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OptionCard(
                title = stringResource(FoundationR.string.gomoku_rule_freestyle),
                description = stringResource(FoundationR.string.gomoku_rule_freestyle_desc),
                selected = state.settings.ruleProfile == RuleProfile.FREESTYLE,
                onClick = { onSelectRule(RuleProfile.FREESTYLE) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("opt_rule_freestyle")
            )
            OptionCard(
                title = stringResource(FoundationR.string.gomoku_rule_renju),
                description = stringResource(FoundationR.string.gomoku_rule_renju_desc),
                selected = state.settings.ruleProfile == RuleProfile.RENJU,
                onClick = { onSelectRule(RuleProfile.RENJU) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("opt_rule_renju")
            )
        }

        SectionTitle(stringResource(FoundationR.string.gomoku_difficulty_title))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Difficulty.entries.forEach { difficulty ->
                OptionCard(
                    title = difficultyLabel(difficulty),
                    description = difficultyDesc(difficulty),
                    selected = state.settings.difficulty == difficulty,
                    onClick = { onSelectDifficulty(difficulty) },
                    accent = difficultyAccent(difficulty),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("opt_difficulty_${difficulty.name.lowercase()}")
                )
            }
        }

        SectionTitle(stringResource(FoundationR.string.gomoku_color_title))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OptionCard(
                title = stringResource(FoundationR.string.gomoku_color_black),
                description = stringResource(FoundationR.string.gomoku_color_black_desc),
                selected = state.settings.humanStone == Stone.BLACK,
                onClick = { onSelectHumanStone(Stone.BLACK) },
                stone = Stone.BLACK,
                modifier = Modifier
                    .weight(1f)
                    .testTag("opt_color_black")
            )
            OptionCard(
                title = stringResource(FoundationR.string.gomoku_color_white),
                description = stringResource(FoundationR.string.gomoku_color_white_desc),
                selected = state.settings.humanStone == Stone.WHITE,
                onClick = { onSelectHumanStone(Stone.WHITE) },
                stone = Stone.WHITE,
                modifier = Modifier
                    .weight(1f)
                    .testTag("opt_color_white")
            )
        }

        SettingSwitchRow(
            title = stringResource(FoundationR.string.gomoku_slow_alert_setting),
            summary = stringResource(FoundationR.string.gomoku_slow_alert_setting_summary),
            checked = state.settings.slowMoveAlertEnabled,
            onCheckedChange = onToggleSlowAlert,
            testTag = "switch_gomoku_slow_alert",
            modifier = Modifier.padding(top = 16.dp),
        )

        SettingSwitchRow(
            title = stringResource(FoundationR.string.gomoku_undo_setting),
            summary = stringResource(FoundationR.string.gomoku_undo_setting_summary),
            checked = state.settings.undoDisabled,
            onCheckedChange = onToggleUndoDisabled,
            testTag = "switch_gomoku_undo_disabled",
            modifier = Modifier.padding(top = 10.dp),
        )

        SettingSwitchRow(
            title = stringResource(FoundationR.string.gomoku_local_model_setting),
            summary = stringResource(FoundationR.string.gomoku_local_model_setting_summary),
            checked = state.settings.useLocalModel,
            onCheckedChange = onToggleLocalModel,
            testTag = "switch_gomoku_local_model",
            modifier = Modifier.padding(top = 10.dp),
        )

        Button(
            onClick = onStart,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .height(48.dp)
                .testTag("btn_gomoku_start"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color(0xFF07120D))
        ) {
            Text(
                text = stringResource(FoundationR.string.gomoku_start),
                fontWeight = FontWeight.Bold,
                fontFamily = Mono,
                fontSize = 14.sp
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .background(TileBg, RoundedCornerShape(14.dp))
                .border(1.dp, TileBorder, RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenHistory)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("btn_gomoku_history"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(FoundationR.string.gomoku_records_title),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = Mono
                )
                Text(
                    text = stringResource(FoundationR.string.gomoku_history_summary, GOMOKU_MAX_RECORDS),
                    color = TextSubtle,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontFamily = Mono,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Text(
                text = "›",
                color = AccentGreen,
                fontSize = 20.sp,
                fontFamily = Mono
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .background(AccentGreen)
        )
        Text(
            text = text,
            color = TextBright,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@Composable
private fun OptionCard(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stone: Stone? = null,
    accent: Color? = null,
) {
    // Optional per-option accent colors the title and the selected state;
    // cards without one keep the shared green highlight.
    val highlight = accent ?: AccentGreen
    Column(
        modifier = modifier
            .fillMaxHeight()
            .padding(top = 8.dp)
            .background(
                if (selected) highlight.copy(alpha = 0.14f) else TileBg,
                RoundedCornerShape(12.dp)
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) highlight else TileBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (stone != null) {
                StoneIcon(stone = stone, modifier = Modifier.padding(end = 6.dp))
            }
            Text(
                text = title,
                color = if (accent != null) highlight else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono
            )
        }
        Text(
            text = description,
            color = TextSubtle,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            fontFamily = Mono,
            modifier = Modifier.padding(top = 5.dp)
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(TileBg, RoundedCornerShape(14.dp))
            .border(1.dp, TileBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono
            )
            Text(
                text = summary,
                color = TextSubtle,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontFamily = Mono,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = aircraftSwitchColors(),
            modifier = Modifier.testTag(testTag)
        )
    }
}

/** Turn-aware player plate: the side to move is highlighted with the accent. */
@Composable
private fun PlayerCard(
    stone: Stone,
    label: String,
    timeText: String,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .background(
                if (active) AccentGreen.copy(alpha = 0.12f) else TileBg,
                RoundedCornerShape(12.dp)
            )
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) SelectedBorder else TileBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StoneIcon(stone = stone)
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono,
                maxLines = 1
            )
            Text(
                text = timeText,
                color = if (active) AccentGreen else TextSubtle,
                fontSize = 10.sp,
                fontFamily = Mono,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun StoneIcon(stone: Stone, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(20.dp)) {
        drawStone(center = center, radius = size.minDimension * 0.42f, black = stone == Stone.BLACK)
    }
}

@Composable
private fun GameContent(
    state: GomokuUiState,
    onCellTap: (Int, Int) -> Unit,
    onUndo: () -> Unit,
    onRestart: () -> Unit,
    onResign: () -> Unit,
    onPause: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .maxContentWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusChip(ruleLabel(state.ruleProfile), AccentGreen)
            StatusChip(difficultyLabel(state.difficulty), TextBright)
            StatusChip(stringResource(FoundationR.string.gomoku_points_format, state.totalPoints), AccentGreen)
            Spacer(modifier = Modifier.weight(1f))
            StatusChip(
                stringResource(FoundationR.string.gomoku_duration_format, formatDuration(state.gameDurationMs)),
                TextSubtle
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayerCard(
                stone = Stone.BLACK,
                label = stringResource(FoundationR.string.gomoku_color_black),
                timeText = stringResource(FoundationR.string.gomoku_black_time, formatDuration(state.blackThinkingMs)),
                active = state.currentTurn == Stone.BLACK,
                modifier = Modifier.weight(1f)
            )
            PlayerCard(
                stone = Stone.WHITE,
                label = stringResource(FoundationR.string.gomoku_color_white),
                timeText = stringResource(FoundationR.string.gomoku_white_time, formatDuration(state.whiteThinkingMs)),
                active = state.currentTurn == Stone.WHITE,
                modifier = Modifier.weight(1f)
            )
        }

        // Reserved two-line status so the board never shifts when the model
        // name wraps or the search info appears.
        Text(
            text = if (state.aiThinking) {
                stringResource(FoundationR.string.gomoku_ai_thinking, state.aiModelName)
            } else if (state.currentTurn == state.humanStone) {
                stringResource(FoundationR.string.gomoku_your_turn)
            } else {
                stringResource(FoundationR.string.gomoku_ai_turn)
            },
            color = if (state.aiThinking) WarningAmber else TextBright,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            textAlign = TextAlign.End,
            maxLines = 2,
            minLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .testTag("txt_gomoku_turn")
        )
        Text(
            text = if (state.searchEngine != null && !state.aiThinking) {
                stringResource(
                    FoundationR.string.gomoku_search_info,
                    state.searchDepth,
                    state.searchNodes,
                    state.searchEngine
                )
            } else {
                ""
            },
            color = TextSubtle,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontFamily = Mono,
            minLines = 1,
            modifier = Modifier.fillMaxWidth()
        )

        if (state.slowMoveLevel >= 1) {
            Text(
                text = if (state.slowMoveLevel >= 2) {
                    stringResource(FoundationR.string.gomoku_slow_alert)
                } else {
                    stringResource(FoundationR.string.gomoku_slow_hint)
                },
                color = if (state.slowMoveLevel >= 2) DangerRed else WarningAmber,
                fontSize = 11.sp,
                fontFamily = Mono,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .testTag("txt_gomoku_slow_alert")
            )
        }

        GomokuBoard(
            state = state,
            onCellTap = onCellTap,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, TileBorder, RoundedCornerShape(14.dp))
        )

        Text(
            text = stringResource(FoundationR.string.gomoku_tap_hint),
            color = TextSubtle,
            fontSize = 11.sp,
            fontFamily = Mono,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GameActionButton(
                label = stringResource(FoundationR.string.gomoku_undo),
                tag = "btn_gomoku_undo",
                onClick = onUndo,
                enabled = state.undoAvailable,
                modifier = Modifier.weight(1f)
            )
            GameActionButton(
                label = stringResource(FoundationR.string.gomoku_restart),
                tag = "btn_gomoku_restart",
                onClick = onRestart,
                modifier = Modifier.weight(1f)
            )
            GameActionButton(
                label = stringResource(FoundationR.string.gomoku_resign),
                tag = "btn_gomoku_resign",
                onClick = onResign,
                modifier = Modifier.weight(1f)
            )
            GameActionButton(
                label = stringResource(FoundationR.string.gomoku_pause),
                tag = "btn_gomoku_pause",
                onClick = onPause,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = if (state.settings.undoDisabled) {
                stringResource(FoundationR.string.gomoku_undo_disabled)
            } else {
                stringResource(FoundationR.string.gomoku_undo_unlimited)
            },
            color = TextSubtle,
            fontSize = 10.sp,
            fontFamily = Mono,
            modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
        )
    }
}

@Composable
private fun GameActionButton(
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = 48.dp)
            .testTag(tag),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontFamily = Mono,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatusChip(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = Mono,
        maxLines = 1,
        modifier = Modifier
            .background(TileBg, RoundedCornerShape(50))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 5.dp)
    )
}

@Composable
private fun GomokuBoard(
    state: GomokuUiState,
    onCellTap: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = AccentGreen
    val danger = DangerRed
    val tap by rememberUpdatedState(onCellTap)
    val boardDescription = stringResource(FoundationR.string.gomoku_board_desc)
    Box(modifier = modifier.testTag("gomoku_board")) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = boardDescription }
        ) {
            val boardSize = size.minDimension
            val cell = boardSize / BOARD_SIZE
            val origin = cell / 2f
            drawRect(color = BoardSurface)
            val gridStroke = 1.dp.toPx()
            for (i in 0 until BOARD_SIZE) {
                val offset = origin + i * cell
                drawLine(
                    color = BoardGrid,
                    start = Offset(origin, offset),
                    end = Offset(origin + (BOARD_SIZE - 1) * cell, offset),
                    strokeWidth = gridStroke
                )
                drawLine(
                    color = BoardGrid,
                    start = Offset(offset, origin),
                    end = Offset(offset, origin + (BOARD_SIZE - 1) * cell),
                    strokeWidth = gridStroke
                )
            }
            val starPoints = listOf(3 to 3, 3 to 11, 11 to 3, 11 to 11, CENTER to CENTER)
            for ((r, c) in starPoints) {
                drawCircle(
                    color = BoardGrid,
                    radius = cell * 0.10f,
                    center = Offset(origin + c * cell, origin + r * cell)
                )
            }

            if (state.winningLine.size >= 2) {
                val first = state.winningLine.first()
                val last = state.winningLine.last()
                drawLine(
                    color = accent.copy(alpha = 0.85f),
                    start = Offset(origin + first.col * cell, origin + first.row * cell),
                    end = Offset(origin + last.col * cell, origin + last.row * cell),
                    strokeWidth = cell * 0.12f,
                    cap = StrokeCap.Round
                )
            }

            for (index in 0 until BOARD_SIZE * BOARD_SIZE) {
                val value = state.boardCells[index]
                if (value == 0) continue
                val row = index / BOARD_SIZE
                val col = index % BOARD_SIZE
                val center = Offset(origin + col * cell, origin + row * cell)
                drawStone(
                    center = center,
                    radius = cell * 0.42f,
                    black = value == Stone.BLACK.value
                )
            }

            state.lastMove?.let { last ->
                val center = Offset(origin + last.col * cell, origin + last.row * cell)
                val lastStone = state.boardCells[last.index]
                val markerColor = if (lastStone == Stone.BLACK.value) accent else Color(0xFF0F1118)
                drawCircle(
                    color = Color(0x66000000),
                    radius = cell * 0.14f,
                    center = Offset(center.x, center.y + cell * 0.01f)
                )
                drawCircle(
                    color = markerColor,
                    radius = cell * 0.11f,
                    center = center
                )
            }

            for ((index, _) in state.forbiddenPoints) {
                val row = index / BOARD_SIZE
                val col = index % BOARD_SIZE
                drawForbiddenMark(
                    center = Offset(origin + col * cell, origin + row * cell),
                    radius = cell * 0.24f,
                    color = danger,
                    strokeWidth = cell * 0.08f
                )
            }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            for (row in 0 until BOARD_SIZE) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    for (col in 0 until BOARD_SIZE) {
                        val label = cellDescription(row, col, state)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("cell_gomoku_${row}_${col}")
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { tap(row, col) },
                                )
                                .semantics { contentDescription = label }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun cellDescription(row: Int, col: Int, state: GomokuUiState): String {
    val index = row * BOARD_SIZE + col
    val point = Point(row, col)
    val forbidden = state.forbiddenPoints[index]
    val stateLabel = when {
        forbidden != null -> "${stringResource(FoundationR.string.gomoku_cell_forbidden)} (${forbiddenLabel(forbidden)})"
        state.boardCells[index] == Stone.BLACK.value -> stringResource(FoundationR.string.gomoku_cell_black)
        state.boardCells[index] == Stone.WHITE.value -> stringResource(FoundationR.string.gomoku_cell_white)
        else -> stringResource(FoundationR.string.gomoku_cell_empty)
    }
    return stringResource(FoundationR.string.gomoku_cell_desc, point.coordinate(), stateLabel)
}

private fun DrawScope.drawStone(center: Offset, radius: Float, black: Boolean) {
    // Soft drop shadow lifts the stone off the board surface.
    drawCircle(
        color = Color(0x55000000),
        radius = radius * 1.02f,
        center = Offset(center.x + radius * 0.10f, center.y + radius * 0.14f)
    )
    val highlightCenter = Offset(center.x - radius * 0.32f, center.y - radius * 0.36f)
    val brush = Brush.radialGradient(
        colors = if (black) {
            listOf(Color(0xFF6B768C), Color(0xFF252B38), Color(0xFF06080D))
        } else {
            listOf(Color(0xFFFFFFFF), Color(0xFFE9EDF6), Color(0xFFAEB8CB))
        },
        center = highlightCenter,
        radius = radius * 1.55f
    )
    drawCircle(brush = brush, radius = radius, center = center)
    drawCircle(
        color = if (black) Color(0xFF3D4659) else Color(0xFF8F9AB0),
        radius = radius,
        center = center,
        style = Stroke(width = radius * 0.06f)
    )
    drawCircle(
        color = if (black) Color(0x55FFFFFF) else Color(0xCCFFFFFF),
        radius = radius * 0.20f,
        center = highlightCenter
    )
}

private fun DrawScope.drawForbiddenMark(
    center: Offset,
    radius: Float,
    color: Color,
    strokeWidth: Float,
) {
    drawLine(
        color = color,
        start = Offset(center.x - radius, center.y - radius),
        end = Offset(center.x + radius, center.y + radius),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
    drawLine(
        color = color,
        start = Offset(center.x - radius, center.y + radius),
        end = Offset(center.x + radius, center.y - radius),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
}

@Composable
private fun PauseOverlay(
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onResign: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB30F1118)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(18.dp),
            color = HeaderBackground,
            border = BorderStroke(1.dp, TileBorder)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(FoundationR.string.gomoku_paused_title),
                    color = AccentGreen,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = Mono
                )
                Text(
                    text = stringResource(FoundationR.string.gomoku_paused_message),
                    color = TextBody,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    fontFamily = Mono,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                        .heightIn(min = 48.dp)
                        .testTag("btn_pause_resume"),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color(0xFF07120D))
                ) {
                    Text(stringResource(FoundationR.string.gomoku_resume), fontFamily = Mono)
                }
                OutlinedButton(
                    onClick = onRestart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .heightIn(min = 48.dp)
                        .testTag("btn_pause_restart")
                ) {
                    Text(stringResource(FoundationR.string.gomoku_restart), fontFamily = Mono)
                }
                OutlinedButton(
                    onClick = onResign,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .heightIn(min = 48.dp)
                        .testTag("btn_pause_resign")
                ) {
                    Text(stringResource(FoundationR.string.gomoku_resign), color = DangerRed, fontFamily = Mono)
                }
            }
        }
    }
}

@Composable
private fun ResultOverlay(
    state: GomokuUiState,
    onNewGame: () -> Unit,
    onBackToSetup: () -> Unit,
) {
    val humanWon = (state.result == GameResult.BLACK_WIN && state.humanStone == Stone.BLACK) ||
        (state.result == GameResult.WHITE_WIN && state.humanStone == Stone.WHITE)
    val title = when {
        state.result == GameResult.DRAW -> stringResource(FoundationR.string.gomoku_result_draw)
        humanWon -> stringResource(FoundationR.string.gomoku_result_win)
        else -> stringResource(FoundationR.string.gomoku_result_lose)
    }
    val delta = state.lastPointsDelta ?: 0
    val deltaText = if (delta >= 0) "+$delta" else delta.toString()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC0F1118)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(18.dp),
            color = HeaderBackground,
            border = BorderStroke(1.dp, TileBorder)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = title,
                    color = if (humanWon) AccentGreen else TextBright,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = Mono,
                    modifier = Modifier.testTag("txt_gomoku_result")
                )
                Text(
                    text = stringResource(FoundationR.string.gomoku_points_delta_format, deltaText),
                    color = AccentGreen,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = Mono,
                    modifier = Modifier.padding(top = 10.dp)
                )
                Text(
                    text = stringResource(FoundationR.string.gomoku_result_summary, formatDuration(state.gameDurationMs), state.undoCount),
                    color = TextSubtle,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    fontFamily = Mono,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Button(
                    onClick = onNewGame,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                        .heightIn(min = 48.dp)
                        .testTag("btn_gomoku_new_game"),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = Color(0xFF07120D))
                ) {
                    Text(stringResource(FoundationR.string.gomoku_new_game), fontFamily = Mono)
                }
                OutlinedButton(
                    onClick = onBackToSetup,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .heightIn(min = 48.dp)
                        .testTag("btn_gomoku_back_setup")
                ) {
                    Text(stringResource(FoundationR.string.gomoku_back_to_setup), fontFamily = Mono)
                }
            }
        }
    }
}

@Composable
internal fun ruleLabel(profile: RuleProfile): String = stringResource(
    if (profile == RuleProfile.RENJU) FoundationR.string.gomoku_rule_renju else FoundationR.string.gomoku_rule_freestyle
)

@Composable
internal fun difficultyLabel(difficulty: Difficulty): String = stringResource(
    when (difficulty) {
        Difficulty.EASY -> FoundationR.string.difficulty_easy
        Difficulty.NORMAL -> FoundationR.string.difficulty_normal
        Difficulty.HARD -> FoundationR.string.difficulty_hard
    }
)

@Composable
private fun difficultyDesc(difficulty: Difficulty): String = stringResource(
    when (difficulty) {
        Difficulty.EASY -> FoundationR.string.gomoku_difficulty_easy_desc
        Difficulty.NORMAL -> FoundationR.string.gomoku_difficulty_normal_desc
        Difficulty.HARD -> FoundationR.string.gomoku_difficulty_hard_desc
    }
)

/** Fixed color identity per difficulty: green easy, amber normal, red hard. */
@Composable
private fun difficultyAccent(difficulty: Difficulty): Color = when (difficulty) {
    Difficulty.EASY -> AccentGreen
    Difficulty.NORMAL -> WarningAmber
    Difficulty.HARD -> DangerRed
}

@Composable
internal fun outcomeLabel(result: GameResult, humanStone: Stone): String {
    val humanWon = (result == GameResult.BLACK_WIN && humanStone == Stone.BLACK) ||
        (result == GameResult.WHITE_WIN && humanStone == Stone.WHITE)
    return stringResource(
        when {
            result == GameResult.DRAW -> FoundationR.string.gomoku_outcome_draw
            humanWon -> FoundationR.string.gomoku_outcome_win
            else -> FoundationR.string.gomoku_outcome_loss
        }
    )
}

@Composable
private fun forbiddenLabel(reason: ForbiddenReason?): String = stringResource(
    when (reason) {
        ForbiddenReason.OVERLINE -> FoundationR.string.gomoku_forbidden_overline
        ForbiddenReason.DOUBLE_FOUR -> FoundationR.string.gomoku_forbidden_double_four
        ForbiddenReason.DOUBLE_THREE -> FoundationR.string.gomoku_forbidden_double_three
        else -> FoundationR.string.gomoku_forbidden_generic
    }
)

internal fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

private fun vibrate(context: Context) {
    val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
    if (!vibrator.hasVibrator()) return
    try {
        vibrator.vibrate(VibrationEffect.createOneShot(220L, VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (_: RuntimeException) {
        // Vibration is best-effort feedback; missing permission or hardware must not crash.
    }
}

/** Unwraps the Activity hosting this composition, tolerating context wrappers. */
private fun Context.findHostingActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Preview(showBackground = true, widthDp = 420, heightDp = 900)
@Composable
private fun GomokuSetupPreview() {
    GomokuPreview(GomokuUiState(phase = GamePhase.SETUP, totalPoints = 25))
}

@Preview(showBackground = true, widthDp = 420, heightDp = 900)
@Composable
private fun GomokuPlayingPreview() {
    val cells = List(225) { 0 }.toMutableList().apply {
        this[7 * 15 + 7] = Stone.BLACK.value
        this[7 * 15 + 8] = Stone.WHITE.value
    }
    GomokuPreview(
        GomokuUiState(
            phase = GamePhase.PLAYING,
            boardCells = cells,
            lastMove = Point(7, 8),
            currentTurn = Stone.BLACK,
            humanStone = Stone.BLACK,
            gameDurationMs = 83_000L,
            blackThinkingMs = 21_000L,
            whiteThinkingMs = 19_000L,
        )
    )
}

@Preview(showBackground = true, widthDp = 420, heightDp = 900)
@Composable
private fun GomokuFinishedPreview() {
    GomokuPreview(
        GomokuUiState(
            phase = GamePhase.FINISHED,
            result = GameResult.BLACK_WIN,
            humanStone = Stone.BLACK,
            lastPointsDelta = 28,
            gameDurationMs = 125_000L,
            undoCount = 1,
        )
    )
}

@Composable
private fun GomokuPreview(state: GomokuUiState) {
    AircraftTheme(typography = TacticalTypography, extended = true) {
        GomokuScreen(
            state = state,
            onBack = {},
            onSelectDifficulty = {},
            onSelectRule = {},
            onSelectHumanStone = {},
            onToggleSlowAlert = {},
            onToggleUndoDisabled = {},
            onToggleLocalModel = {},
            onStart = {},
            onOpenHistory = {},
            onCellTap = { _, _ -> },
            onUndo = {},
            onRestart = {},
            onResign = {},
            onPause = {},
            onResume = {},
            onBackToSetup = {},
        )
    }
}
