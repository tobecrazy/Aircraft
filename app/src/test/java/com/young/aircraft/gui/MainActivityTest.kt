package com.young.aircraft.gui

import com.young.foundation.R as FoundationR

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.young.aircraft.R
import com.young.aircraft.common.GameStateManager
import com.young.aircraft.data.AppDatabase
import com.young.aircraft.data.GameState
import com.young.aircraft.data.SettingsRepository
import com.young.aircraft.providers.DatabaseProvider
import com.young.aircraft.ui.GameCoreView
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainActivityTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    private val dbRule = object : ExternalResource() {
        override fun before() {
            context = ApplicationProvider.getApplicationContext()
            context.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .putString(SettingsRepository.KEY_INSTALL_ID, "main-activity-test-player")
                .putBoolean(SettingsRepository.KEY_TUTORIAL_VIDEO_SHOWN, true)
                .commit()
            db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .setQueryExecutor(Runnable::run)
                .setTransactionExecutor(Runnable::run)
                .build()
            DatabaseProvider.setDatabase(db)
        }

        override fun after() {
            db.close()
            DatabaseProvider.setDatabase(null)
            context.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
        }
    }

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(dbRule).around(composeRule)

    private fun resumeNodeCount(): Int =
        composeRule.onAllNodesWithText(context.getString(FoundationR.string.pause_resume))
            .fetchSemanticsNodes().size

    private fun skipNodeCount(): Int =
        composeRule.onAllNodesWithTag("tutorial_video_skip").fetchSemanticsNodes().size

    @Test
    fun `lunar festival dates match only their non leap month days`() {
        assertEquals(ChineseFestival.SPRING_FESTIVAL, chineseFestivalForLunarDate(0, 1, false))
        assertEquals(ChineseFestival.DRAGON_BOAT, chineseFestivalForLunarDate(4, 5, false))
        assertEquals(ChineseFestival.MID_AUTUMN, chineseFestivalForLunarDate(7, 15, false))
        assertEquals(null, chineseFestivalForLunarDate(4, 5, true))
        assertEquals(null, chineseFestivalForLunarDate(7, 14, false))
    }

    @Test
    fun `pause button shows overlay and resume hides it`() {
        composeRule.waitForIdle()
        org.junit.Assert.assertEquals(0, resumeNodeCount())

        composeRule.onNodeWithText(context.getString(FoundationR.string.game_hud_pause)).performClick()
        composeRule.waitUntil(10_000) { resumeNodeCount() > 0 }

        composeRule.onNodeWithText(context.getString(FoundationR.string.pause_resume)).performClick()
        composeRule.waitUntil(10_000) { resumeNodeCount() == 0 }
    }

    @Test
    fun `quit button finishes activity from pause overlay`() {
        composeRule.onNodeWithText(context.getString(FoundationR.string.game_hud_pause)).performClick()
        composeRule.waitUntil(10_000) { resumeNodeCount() > 0 }

        composeRule.onNodeWithText(context.getString(FoundationR.string.pause_quit)).performClick()
        composeRule.waitUntil(10_000) { composeRule.activity.isFinishing }
    }

    @Test
    fun `compose hierarchy hosts game core view`() {
        composeRule.waitForIdle()
        val content = composeRule.activity.findViewById<ViewGroup>(android.R.id.content)
        assertNotNull(findGameCoreView(content))
    }

    private fun findGameCoreView(view: View): GameCoreView? = when (view) {
        is GameCoreView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findGameCoreView(view.getChildAt(it)) }
        else -> null
    }

    @Test
    fun `mission briefing renders launch chips`() {
        SettingsRepository(context).setDifficulty(com.young.aircraft.data.GameDifficulty.HARD)
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(context.getString(FoundationR.string.game_hud_chip_sector, 1)).assertExists()
        composeRule.onNodeWithText(
            context.getString(FoundationR.string.game_hud_chip_difficulty, context.getString(FoundationR.string.difficulty_hard))
        ).assertExists()
        composeRule.onNodeWithText(context.getString(FoundationR.string.game_hud_chip_airframe, 1)).assertExists()
    }

    @Test
    fun `tutorial skip dismisses overlay and persists shown flag`() {
        SettingsRepository(context).setTutorialVideoShown(false)
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) { skipNodeCount() > 0 }

        composeRule.onNodeWithTag("tutorial_video_skip").performClick()

        composeRule.waitUntil(10_000) { skipNodeCount() == 0 }
        org.junit.Assert.assertTrue(SettingsRepository(context).isTutorialVideoShown())
    }

    @Test
    fun `low memory event shows pause overlay`() {
        GameStateManager.emit(GameState.LOW_MEMORY)
        composeRule.waitUntil(10_000) { resumeNodeCount() > 0 }
    }

    // ── Dialog-associated pause behavior ──────────────────────────────

    @Test
    fun `game dialog dismissal does not auto resume a paused game`() {
        composeRule.waitForIdle()
        val activity = composeRule.activity
        // Engage the pause overlay exactly like an occlusion (notification
        // shade over the dialog) would.
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "showPauseOverlay")
        composeRule.waitUntil(10_000) { resumeNodeCount() > 0 }

        // Show the game-over dialog and dismiss it.
        val coreView = findGameCoreView(activity.findViewById<ViewGroup>(android.R.id.content))!!
        coreView.onGameOver?.invoke()
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("expected the game-over dialog to show", dialog)
        composeRule.waitForIdle()
        dialog.dismiss()
        composeRule.waitForIdle()

        // The overlay must stay up: resuming requires a manual tap to continue.
        org.junit.Assert.assertTrue(resumeNodeCount() > 0)
    }
}
