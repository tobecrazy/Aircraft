package com.young.aircraft.gui

import com.young.foundation.R as FoundationR

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.young.aircraft.R
import com.young.aircraft.data.SettingsRepository
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Connected verification of the launch hub. The activity is really rendered on
 * a device or emulator while the test runs.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class LaunchActivityScreenTest {

    @Test
    fun launchHubScreenShowsTitleHintAndActions() {
        withScreen(LaunchActivity::class.java) { hub ->
            // The entrance animation runs on the real clock; polling tolerates it.
            assertTrue(
                "hub title must render",
                hub.waitForText(scenarioString(FoundationR.string.app_name).uppercase())
            )
            assertTrue("jet hint must render", hub.waitForText(FoundationR.string.launch_jet_hint))
            assertTrue("start action must be present", hub.waitForText(FoundationR.string.launch_start_mission))
        }
    }

    @Test
    fun hubSettingsActionOpensSettings() {
        withScreen(LaunchActivity::class.java) { hub ->
            assertTrue("settings action must render", hub.waitForText(FoundationR.string.launch_jet_hint))
            assertTrue("settings action must be clickable", hub.clickTag("btn_settings"))

            val settings = awaitResumed(SettingsActivity::class.java, timeoutMs = 60_000)
            assertNotNull("SettingsActivity must resume after the hub action", settings)
            settings?.closeScreen()
        }
    }

    @Test
    fun startMissionNavigatesToCombatScreen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(SettingsRepository.KEY_TUTORIAL_VIDEO_SHOWN, true)
            .commit()
        withScreen(LaunchActivity::class.java) { hub ->
            assertTrue("start action must render", hub.waitForText(FoundationR.string.launch_start_mission))

            // A stored save opens the resume dialog first; both paths lead into
            // MainActivity, so pick whichever action the hub is offering.
            val clicked = if (hub.hasTagNow("saved_game_dialog")) {
                hub.clickTag("dialog_btn_continue") || hub.clickTag("dialog_btn_new_game")
            } else {
                hub.clickTag("btn_start_mission")
            }
            assertTrue("launch action node must exist", clicked)

            val game = awaitResumed(MainActivity::class.java, timeoutMs = 60_000)
            assertNotNull("MainActivity must resume after START MISSION", game)
            game?.closeScreen()
        }
    }
}
