package com.young.gomoku.ui

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.young.foundation.R as FoundationR
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography
import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Stone
import com.young.gomoku.game.GomokuRecord
import com.young.gomoku.gui.GomokuHistoryActivity
import org.junit.Assert.assertEquals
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
class GomokuHistoryScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<GomokuHistoryActivity>()

    private fun setScreen(records: List<GomokuRecord>, onBack: () -> Unit = {}) {
        composeRule.activity.setContent {
            AircraftTheme(typography = TacticalTypography, extended = true) {
                GomokuHistoryScreen(records = records, onBack = onBack)
            }
        }
    }

    @Test
    fun emptyHistoryShowsEmptyMessageAndBack() {
        var backs = 0
        setScreen(emptyList(), onBack = { backs++ })
        composeRule.onNodeWithText(
            composeRule.activity.getString(FoundationR.string.gomoku_records_empty)
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_history_back").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun showsNewestThirtyRecordsOnly() {
        val records = (1..35).map { index -> record(index.toLong()) }
        setScreen(records)
        composeRule.onNodeWithTag("history_row_35").assertIsDisplayed()
        composeRule.onNodeWithTag("history_row_6").assertExists()
        assertTrue(
            composeRule.onAllNodesWithTag("history_row_5").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeRule.onAllNodesWithTag("history_row_1").fetchSemanticsNodes().isEmpty()
        )
    }

    private fun record(timestamp: Long) = GomokuRecord(
        timestampMs = timestamp,
        difficulty = Difficulty.NORMAL,
        ruleProfile = RuleProfile.FREESTYLE,
        humanStone = Stone.BLACK,
        result = GameResult.BLACK_WIN,
        moveCount = 9,
        undoCount = 1,
        durationMs = 12_000L,
        humanThinkingMs = 5_000L,
        aiThinkingMs = 7_000L,
        pointsDelta = 25,
        totalPointsAfter = 25,
    )
}
