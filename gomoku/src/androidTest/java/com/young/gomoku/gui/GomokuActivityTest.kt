package com.young.gomoku.gui

import com.young.foundation.R as FoundationR

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.young.gomoku.game.PrefsGomokuStore
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Connected smoke test for the Gomoku screen: setup → play, pause/resume,
 * resign to result, and the leave confirmation on back. The game ticker keeps
 * running, so this follows the shared direct-start + semantics polling helpers.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class GomokuActivityTest {

    @Before
    fun resetPrefs() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences(PrefsGomokuStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun setupStartsGameAndTapPlacesStoneDirectly() {
        withScreen(GomokuActivity::class.java) { screen ->
            assertTrue("setup title", screen.waitForText(FoundationR.string.gomoku_setup_title))
            assertTrue("start button", screen.clickTag("btn_gomoku_start"))
            assertTrue("tap hint", screen.waitForText(FoundationR.string.gomoku_tap_hint))
            assertTrue("center cell", screen.clickTag("cell_gomoku_7_7"))
            val placed = scenarioString(
                FoundationR.string.gomoku_cell_desc,
                "H8",
                scenarioString(FoundationR.string.gomoku_cell_black),
            )
            assertTrue("H8 black", screen.waitForText(placed))
        }
    }

    @Test
    fun pauseOverlayResumesAndResignShowsResult() {
        withScreen(GomokuActivity::class.java) { screen ->
            assertTrue("start button", screen.clickTag("btn_gomoku_start"))
            assertTrue("tap hint", screen.waitForText(FoundationR.string.gomoku_tap_hint))
            assertTrue("pause", screen.clickTag("btn_gomoku_pause"))
            assertTrue("paused title", screen.waitForText(FoundationR.string.gomoku_paused_title))
            assertTrue("resume", screen.clickTag("btn_pause_resume"))
            assertTrue("paused overlay gone", screen.waitForNoText(FoundationR.string.gomoku_paused_title))
            assertTrue("pause again", screen.clickTag("btn_gomoku_pause"))
            assertTrue("paused title again", screen.waitForText(FoundationR.string.gomoku_paused_title))
            assertTrue("resign", screen.clickTag("btn_pause_resign"))
            assertTrue("resign dialog", screen.waitForText(FoundationR.string.gomoku_resign_title))
            assertTrue("confirm resign", screen.clickTag("btn_gomoku_resign_confirm"))
            assertTrue("result lose", screen.waitForText(FoundationR.string.gomoku_result_lose))
        }
    }

    @Test
    fun historyPageOpensFromSetupAndReturns() {
        withScreen(GomokuActivity::class.java) { screen ->
            assertTrue("history entry", screen.clickTag("btn_gomoku_history"))
            assertTrue("history empty", screen.waitForText(FoundationR.string.gomoku_records_empty))
            assertTrue("history back", screen.clickTag("btn_history_back"))
            assertTrue("back on setup", screen.waitForText(FoundationR.string.gomoku_setup_title))
        }
    }

    @Test
    fun backDuringGameAsksBeforeLeaving() {
        withScreen(GomokuActivity::class.java) { screen ->
            assertTrue("start button", screen.clickTag("btn_gomoku_start"))
            assertTrue("tap hint", screen.waitForText(FoundationR.string.gomoku_tap_hint))
            assertTrue("back", screen.clickTag("btn_back"))
            assertTrue("leave dialog", screen.waitForText(FoundationR.string.gomoku_leave_title))
            assertTrue("cancel leave", screen.clickTag("btn_gomoku_leave_cancel"))
            assertTrue("dialog gone", screen.waitForNoText(FoundationR.string.gomoku_leave_title))
            assertTrue("back again", screen.clickTag("btn_back"))
            assertTrue("leave dialog again", screen.waitForText(FoundationR.string.gomoku_leave_title))
            assertTrue("confirm leave", screen.clickTag("btn_gomoku_leave_confirm"))
            assertTrue("back on setup", screen.waitForText(FoundationR.string.gomoku_setup_title))
        }
    }
}
