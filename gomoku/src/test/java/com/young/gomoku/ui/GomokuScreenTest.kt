package com.young.gomoku.ui

import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.young.foundation.R as FoundationR
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography
import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.ForbiddenReason
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Stone
import com.young.gomoku.game.GamePhase
import com.young.gomoku.game.GomokuSettings
import com.young.gomoku.gui.GomokuActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w420dp-h2000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GomokuScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<GomokuActivity>()

    private fun setScreen(
        state: () -> GomokuUiState,
        calls: MutableList<String>,
        fontScale: Float = 1f,
    ) {
        composeRule.activity.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale)
            ) {
                AircraftTheme(typography = TacticalTypography, extended = true) {
                    GomokuScreen(
                        state = state(),
                        onBack = { calls += "back" },
                        onSelectDifficulty = { calls += "difficulty:${it.name}" },
                        onSelectRule = { calls += "rule:${it.name}" },
                        onSelectHumanStone = { calls += "color:${it.name}" },
                        onToggleSlowAlert = { calls += "slow:$it" },
                        onToggleUndoDisabled = { calls += "undo_disabled:$it" },
                        onToggleLocalModel = { calls += "local_model:$it" },
                        onStart = { calls += "start" },
                        onOpenHistory = { calls += "history" },
                        onCellTap = { row, col -> calls += "tap:$row:$col" },
                        onUndo = { calls += "undo" },
                        onRestart = { calls += "restart" },
                        onResign = { calls += "resign" },
                        onPause = { calls += "pause" },
                        onResume = { calls += "resume" },
                        onBackToSetup = { calls += "back_setup" },
                    )
                }
            }
        }
    }

    @Test
    fun setupOptionsAndStartInvokeCallbacks() {
        val calls = mutableListOf<String>()
        setScreen({ GomokuUiState(phase = GamePhase.SETUP, totalPoints = 7) }, calls)

        composeRule.onNodeWithTag("btn_back").performClick()
        composeRule.onNodeWithTag("opt_rule_renju").performClick()
        composeRule.onNodeWithTag("opt_rule_freestyle").performClick()
        composeRule.onNodeWithTag("opt_difficulty_easy").performClick()
        composeRule.onNodeWithTag("opt_difficulty_normal").performClick()
        composeRule.onNodeWithTag("opt_difficulty_hard").performClick()
        composeRule.onNodeWithTag("opt_color_black").performClick()
        composeRule.onNodeWithTag("opt_color_white").performClick()
        composeRule.onNodeWithTag("switch_gomoku_slow_alert").performClick()
        composeRule.onNodeWithTag("switch_gomoku_undo_disabled").performClick()
        composeRule.onNodeWithTag("switch_gomoku_local_model").performClick()
        composeRule.onNodeWithTag("btn_gomoku_history").performClick()
        composeRule.onNodeWithTag("btn_gomoku_start").performClick()

        assertEquals(
            listOf(
                "back",
                "rule:RENJU",
                "rule:FREESTYLE",
                "difficulty:EASY",
                "difficulty:NORMAL",
                "difficulty:HARD",
                "color:BLACK",
                "color:WHITE",
                "slow:false",
                "undo_disabled:true",
                "local_model:true",
                "history",
                "start",
            ),
            calls,
        )
    }

    @Test
    fun boardCellTapMapsToIntersectionAndDescribesCell() {
        val calls = mutableListOf<String>()
        setScreen({ GomokuUiState(phase = GamePhase.PLAYING) }, calls)
        val label = composeRule.activity.getString(
            FoundationR.string.gomoku_cell_desc,
            "H8",
            composeRule.activity.getString(FoundationR.string.gomoku_cell_empty),
        )
        composeRule.onNodeWithTag("cell_gomoku_7_7")
            .assertContentDescriptionEquals(label)
            .performClick()
        assertEquals(listOf("tap:7:7"), calls)
    }

    @Test
    fun backDuringActiveGameAsksBeforeLeaving() {
        val calls = mutableListOf<String>()
        setScreen({ GomokuUiState(phase = GamePhase.PLAYING) }, calls)
        composeRule.waitForIdle()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithTag("btn_gomoku_leave_cancel").performClick()
        assertTrue(calls.isEmpty())

        composeRule.onNodeWithTag("btn_back").performClick()
        composeRule.onNodeWithTag("btn_gomoku_leave_confirm").performClick()
        assertEquals(listOf("back_setup"), calls)
    }

    @Test
    fun forbiddenPointIsDescribedAndPlacedDirectlyOnTap() {
        val calls = mutableListOf<String>()
        val state = GomokuUiState(
            phase = GamePhase.PLAYING,
            ruleProfile = RuleProfile.RENJU,
            humanStone = Stone.BLACK,
            forbiddenPoints = mapOf(7 * 15 + 7 to ForbiddenReason.DOUBLE_FOUR),
        )
        setScreen({ state }, calls)
        val label = composeRule.activity.getString(
            FoundationR.string.gomoku_cell_desc,
            "H8",
            composeRule.activity.getString(FoundationR.string.gomoku_cell_forbidden) +
                " (" + composeRule.activity.getString(FoundationR.string.gomoku_forbidden_double_four) + ")",
        )
        composeRule.onNodeWithTag("cell_gomoku_7_7")
            .assertContentDescriptionEquals(label)
            .performClick()
        assertEquals(listOf("tap:7:7"), calls)
    }

    @Test
    fun undoButtonFollowsAvailabilityAndGameActionsInvokeCallbacks() {
        val calls = mutableListOf<String>()
        val state = mutableStateOf(
            GomokuUiState(
                phase = GamePhase.PLAYING,
                undoAvailable = false,
                currentTurn = Stone.BLACK,
                humanStone = Stone.BLACK,
            )
        )
        setScreen({ state.value }, calls)
        composeRule.onNodeWithTag("btn_gomoku_undo").assertIsNotEnabled()
        state.value = state.value.copy(undoAvailable = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_gomoku_undo").assertIsEnabled()

        composeRule.onNodeWithTag("btn_gomoku_undo").performClick()
        composeRule.onNodeWithTag("btn_gomoku_restart").performClick()
        composeRule.onNodeWithTag("btn_gomoku_pause").performClick()
        assertEquals(listOf("undo", "restart", "pause"), calls)
    }

    @Test
    fun gameActionButtonsKeepEqualHeightAndCapTextAtTwoLines() {
        val calls = mutableListOf<String>()
        val state = GomokuUiState(phase = GamePhase.PLAYING, undoAvailable = true)
        // Large font scale forces the longer labels to wrap while Undo stays on one line.
        setScreen({ state }, calls, fontScale = 2f)

        val tags = listOf(
            "btn_gomoku_undo",
            "btn_gomoku_restart",
            "btn_gomoku_resign",
            "btn_gomoku_pause",
        )
        val heights = tags.map { tag ->
            composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.height
        }
        val minHeightPx = with(composeRule.density) { 48.dp.toPx() }
        assertTrue("heights=$heights", heights.all { it >= minHeightPx })
        assertEquals("heights=$heights", 1, heights.distinct().size)

        val labels = listOf(
            FoundationR.string.gomoku_undo,
            FoundationR.string.gomoku_restart,
            FoundationR.string.gomoku_resign,
            FoundationR.string.gomoku_pause,
        )
        labels.forEach { labelRes ->
            val label = composeRule.activity.getString(labelRes)
            val results = mutableListOf<TextLayoutResult>()
            val layoutAction = composeRule.onNodeWithText(label, useUnmergedTree = true)
                .fetchSemanticsNode()
                .config[SemanticsActions.GetTextLayoutResult]
                .action
            assertTrue("$label has no layout action", layoutAction != null)
            assertTrue("$label layout failed", layoutAction?.invoke(results) == true)
            assertTrue("$label has no layout result", results.isNotEmpty())
            assertTrue("$label wraps to ${results.first().lineCount} lines", results.first().lineCount <= 2)
        }
    }

    @Test
    fun disabledUndoSettingDisablesUndoButtonAndShowsStatus() {
        val calls = mutableListOf<String>()
        val state = GomokuUiState(
            phase = GamePhase.PLAYING,
            // The ViewModel reports undoAvailable=false when the setting is on.
            undoAvailable = false,
            settings = GomokuSettings(undoDisabled = true),
        )
        setScreen({ state }, calls)
        composeRule.onNodeWithTag("btn_gomoku_undo").assertIsNotEnabled()
        composeRule.onNodeWithText(
            composeRule.activity.getString(FoundationR.string.gomoku_undo_disabled)
        ).assertIsDisplayed()
        assertTrue(calls.isEmpty())
    }

    @Test
    fun resignRequiresConfirmation() {
        val calls = mutableListOf<String>()
        setScreen({ GomokuUiState(phase = GamePhase.PLAYING) }, calls)

        composeRule.onNodeWithTag("btn_gomoku_resign").performClick()
        composeRule.onNodeWithTag("btn_gomoku_resign_cancel").performClick()
        assertTrue(calls.isEmpty())

        composeRule.onNodeWithTag("btn_gomoku_resign").performClick()
        composeRule.onNodeWithTag("btn_gomoku_resign_confirm").performClick()
        assertEquals(listOf("resign"), calls)
    }

    @Test
    fun pauseOverlayControlsInvokeCallbacks() {
        val calls = mutableListOf<String>()
        setScreen({ GomokuUiState(phase = GamePhase.PAUSED) }, calls)

        composeRule.onNodeWithTag("btn_pause_resume").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_pause_restart").performClick()
        composeRule.onNodeWithTag("btn_pause_resign").performClick()
        composeRule.onNodeWithTag("btn_gomoku_resign_confirm").performClick()
        assertEquals(listOf("resume", "restart", "resign"), calls)
    }

    @Test
    fun resultOverlayShowsOutcomeAndButtons() {
        val calls = mutableListOf<String>()
        val state = GomokuUiState(
            phase = GamePhase.FINISHED,
            result = GameResult.BLACK_WIN,
            humanStone = Stone.BLACK,
            lastPointsDelta = 11,
            gameDurationMs = 65_000L,
            undoCount = 1,
        )
        setScreen({ state }, calls)

        composeRule.onNodeWithTag("txt_gomoku_result")
            .assertTextEquals(composeRule.activity.getString(FoundationR.string.gomoku_result_win))
        composeRule.onNodeWithTag("btn_gomoku_new_game").performClick()
        composeRule.onNodeWithTag("btn_gomoku_back_setup").performClick()
        assertEquals(listOf("restart", "back_setup"), calls)
    }

    @Test
    fun aiThinkingShowsModelName() {
        val calls = mutableListOf<String>()
        val state = GomokuUiState(
            phase = GamePhase.PLAYING,
            aiThinking = true,
            aiModelName = "search+vcf",
            currentTurn = Stone.WHITE,
            humanStone = Stone.BLACK,
        )
        setScreen({ state }, calls)
        composeRule.onNodeWithTag("txt_gomoku_turn").assertTextEquals(
            composeRule.activity.getString(FoundationR.string.gomoku_ai_thinking, "search+vcf")
        )
    }

    @Test
    fun slowMoveHintChangesToAlertAtSecondLevel() {
        val calls = mutableListOf<String>()
        val state = mutableStateOf(GomokuUiState(phase = GamePhase.PLAYING, slowMoveLevel = 1))
        setScreen({ state.value }, calls)

        composeRule.onNodeWithTag("txt_gomoku_slow_alert")
            .assertTextEquals(composeRule.activity.getString(FoundationR.string.gomoku_slow_hint))
        state.value = state.value.copy(slowMoveLevel = 2)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("txt_gomoku_slow_alert")
            .assertTextEquals(composeRule.activity.getString(FoundationR.string.gomoku_slow_alert))
        assertFalse(calls.isNotEmpty())
    }

    @Test
    fun keepScreenOnOnlyWhilePlaying() {
        val calls = mutableListOf<String>()
        val state = mutableStateOf(GomokuUiState(phase = GamePhase.SETUP))
        setScreen({ state.value }, calls)
        composeRule.waitForIdle()
        assertFalse(hasKeepScreenOn())

        state.value = state.value.copy(phase = GamePhase.PLAYING)
        composeRule.waitForIdle()
        assertTrue(hasKeepScreenOn())

        state.value = state.value.copy(phase = GamePhase.PAUSED)
        composeRule.waitForIdle()
        assertFalse(hasKeepScreenOn())

        state.value = state.value.copy(phase = GamePhase.PLAYING)
        composeRule.waitForIdle()
        assertTrue(hasKeepScreenOn())

        state.value = state.value.copy(phase = GamePhase.FINISHED)
        composeRule.waitForIdle()
        assertFalse(hasKeepScreenOn())
    }

    private fun hasKeepScreenOn(): Boolean =
        composeRule.activity.window.attributes.flags and
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
}
