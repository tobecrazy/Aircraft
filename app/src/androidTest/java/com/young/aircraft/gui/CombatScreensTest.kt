package com.young.aircraft.gui

import com.young.foundation.R as FoundationR

import android.content.Context
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.young.aircraft.R
import com.young.aircraft.data.SettingsRepository
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Connected screen tests for the two real-time game surfaces. Both render
 * through the GameCoreView canvas, so the
 * text assertions target their HUD chrome and the View tree covers the canvas.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class CombatScreensTest {

    private fun markTutorialSeen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(SettingsRepository.KEY_TUTORIAL_VIDEO_SHOWN, true)
            .commit()
    }

    @Test
    fun combatScreenShowsHudAndGameCoreView() {
        markTutorialSeen()
        withScreen(MainActivity::class.java) { game ->
            // The HUD overlay (Compose) and the canvas (GameCoreView) must both
            // be live — that coexistence is deliberate in MainActivity.
            assertTrue("pause action", game.waitForText(FoundationR.string.game_hud_pause))
            assertTrue("GameCoreView must be attached to the window", game.hasGameCoreView())
            game.parkBeforeClose()
        }
    }

    @Test
    fun pauseActionShowsPausePanel() {
        markTutorialSeen()
        withScreen(MainActivity::class.java) { game ->
            assertTrue("pause action", game.waitForText(FoundationR.string.game_hud_pause))
            assertTrue("pause action must be clickable", game.clickText(FoundationR.string.game_hud_pause))

            assertTrue("pause panel badge", game.waitForText(FoundationR.string.game_hud_pause_badge))
            assertTrue("resume action", game.waitForText(FoundationR.string.pause_resume))
            game.parkBeforeClose()
        }
    }

    @Test
    fun resumeActionHidesPausePanel() {
        markTutorialSeen()
        withScreen(MainActivity::class.java) { game ->
            assertTrue("pause action", game.waitForText(FoundationR.string.game_hud_pause))
            assertTrue("pause action must be clickable", game.clickText(FoundationR.string.game_hud_pause))
            assertTrue("pause panel badge", game.waitForText(FoundationR.string.game_hud_pause_badge))
            // Let the panel's fade-in settle before resuming so the exit
            // transition starts from a stable state on a starved emulator.
            Thread.sleep(500)

            assertTrue("resume action must be clickable", game.clickText(FoundationR.string.pause_resume))
            // Resuming must tear the panel down again, not just flip a label.
            // A transient system window (a system dialog on the overloaded CI
            // emulator) can steal focus and intentionally re-arm the overlay
            // through onWindowFocusChanged(false), so keep clicking resume
            // until the panel stays gone; a broken resume still times out.
            val badge = scenarioString(FoundationR.string.game_hud_pause_badge)
            val resume = scenarioString(FoundationR.string.pause_resume)
            val deadline = SystemClock.elapsedRealtime() + 30_000
            var hidden = false
            while (SystemClock.elapsedRealtime() < deadline) {
                hidden = game.waitForNoText(badge, timeoutMs = 1_500)
                if (hidden) break
                game.clickText(resume, timeoutMs = 1_000)
            }
            assertTrue("resume hides the panel", hidden)
            game.parkBeforeClose()
        }
    }

    /**
     * Parks the game before the window is torn down. The emulator's software EGL
     * driver can crash while destroying a surface that still has a frame in
     * flight, and a process crash aborts the whole instrumentation run; a paused
     * loop leaves nothing to tear down.
     */
    private fun MainActivity.parkBeforeClose() {
        clickText(FoundationR.string.game_hud_pause)
        Thread.sleep(300)
    }

}
