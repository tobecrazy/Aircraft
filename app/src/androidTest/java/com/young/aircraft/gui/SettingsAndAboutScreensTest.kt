package com.young.aircraft.gui

import com.young.foundation.R as FoundationR

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.young.aircraft.R
import com.young.ondeviceai.gui.OnDeviceAiSettingsActivity
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Connected screen tests for the navigation pages opened from the launch hub.
 * Read-only: no settings rows are toggled.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class SettingsAndAboutScreensTest {

    @Test
    fun settingsScreenRenders() {
        withScreen(SettingsActivity::class.java) { screen ->
            assertTrue("settings title", screen.waitForText(FoundationR.string.title_activity_settings))
            assertTrue("game settings entry", screen.waitForText(FoundationR.string.game_settings_title))
        }
    }

    @Test
    fun settingsRowOpensGameSettings() {
        withScreen(SettingsActivity::class.java) { screen ->
            assertTrue("game settings entry", screen.waitForText(FoundationR.string.game_settings_title))
            assertTrue("entry must be clickable", screen.clickText(FoundationR.string.game_settings_title))

            val next = awaitResumed(GameSettingsActivity::class.java, timeoutMs = 60_000)
            assertNotNull("GameSettingsActivity must resume after the row tap", next)
            next?.closeScreen()
        }
    }

    @Test
    fun settingsRowOpensOnDeviceAiModel() {
        withScreen(SettingsActivity::class.java) { screen ->
            assertTrue("model entry", screen.waitForText(FoundationR.string.on_device_ai_model_title))
            assertTrue("entry must be clickable", screen.clickText(FoundationR.string.on_device_ai_model_title))

            val next = awaitResumed(OnDeviceAiSettingsActivity::class.java, timeoutMs = 60_000)
            assertNotNull("OnDeviceAiSettingsActivity must resume after the row tap", next)
            next?.closeScreen()
        }
    }

    @Test
    fun gameSettingsScreenRenders() {
        withScreen(GameSettingsActivity::class.java) { screen ->
            assertTrue("game settings title", screen.waitForText(FoundationR.string.game_settings_title))
            assertTrue("sound entry", screen.waitForText(FoundationR.string.background_sound_title))
        }
    }

    @Test
    fun languageSettingsScreenRenders() {
        withScreen(LanguageSettingsActivity::class.java) { screen ->
            assertTrue("language title", screen.waitForText(FoundationR.string.language_settings_title))
            assertTrue("english entry", screen.waitForText(FoundationR.string.language_english))
        }
    }

    @Test
    fun historyScreenRenders() {
        withScreen(HistoryActivity::class.java) { screen ->
            // The header reads LEADERBOARD; the summary card renders in both the
            // empty and the populated state.
            assertTrue("history header", screen.waitForText(FoundationR.string.leaderboard_title))
            assertTrue("history summary", screen.waitForText(FoundationR.string.history_summary_title))
        }
    }

    @Test
    fun aboutAircraftScreenRenders() {
        withScreen(AboutAircraftActivity::class.java) { screen ->
            assertTrue("about title", screen.waitForText(FoundationR.string.about_aircraft_title))
            assertTrue("update entry", screen.waitForText(FoundationR.string.about_check_update_title))
        }
    }

    @Test
    fun historyBackFinishesScreen() {
        withScreen(HistoryActivity::class.java) { screen ->
            assertTrue("back action must be clickable", screen.clickTag("btn_back"))
            assertTrue("back must finish the screen", screen.waitForFinish())
        }
    }

    @Test
    fun aboutVersionBadgeGatesDeveloperMode() {
        withScreen(AboutAircraftActivity::class.java) { screen ->
            // Eight taps is the unlock threshold; debug builds already count as enabled,
            // so the eighth tap reports that state instead of unlocking again.
            repeat(8) {
                assertTrue("version badge must be clickable", screen.clickTag("version_badge"))
            }
            assertTrue(
                "eighth tap reports the developer-mode state",
                screen.waitForViewText(FoundationR.string.develop_settings_already_enabled)
            )
        }
    }

    @Test
    fun aboutMeScreenRenders() {
        withScreen(AboutMeActivity::class.java) { screen ->
            assertTrue("about me title", screen.waitForText(FoundationR.string.about_me_title))
        }
    }
}
