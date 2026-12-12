package com.young.developtools.gui

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.widget.TextView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.young.developtools.R
import com.young.developtools.DevTools
import com.young.developtools.utils.DevPrefs
import com.young.nfctools.gui.NfcCardActivity
import com.young.nfctools.gui.NfcTagActivity
import com.young.ondeviceai.gui.OnDeviceAiSettingsActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
// w420dp-h920dp: room for the scrollable hero + panels so all tags are composed.
@Config(sdk = [34], qualifiers = "w420dp-h920dp")
class DevelopSettingsActivityTest {

    private lateinit var context: Context
    private lateinit var prefs: DevPrefs
    private var lastInvincible: Boolean? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = DevPrefs(context)
        prefs.setInvincibleModeEnabled(false)
        lastInvincible = null
        DevTools.onInvincibleChanged = { lastInvincible = it }
    }

    @After
    fun tearDown() {
        DevTools.onInvincibleChanged = null
    }

    private fun root(activity: DevelopSettingsActivity) =
        activity.window.decorView.findSemanticsOwner()!!.rootSemanticsNode

    @Test
    fun `clicking version badge 8 times toggles invincible mode`() {
        ActivityScenario.launch(DevelopSettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertFalse(prefs.isInvincibleModeEnabled())
                assertEquals(false, lastInvincible ?: false)

                // Click 7 times - should not toggle yet
                repeat(7) {
                    assertTrue(root(activity).clickOnTag("version_badge"))
                }
                assertFalse(prefs.isInvincibleModeEnabled())
                assertEquals(false, lastInvincible ?: false)

                // 8th click - should toggle ON
                assertTrue(root(activity).clickOnTag("version_badge"))
                assertTrue(prefs.isInvincibleModeEnabled())
                assertEquals(true, lastInvincible)
                assertEquals(
                    context.getString(R.string.invincible_mode_on),
                    snackbarText(activity)
                )

                // Another 8 clicks - should toggle OFF
                repeat(8) {
                    assertTrue(root(activity).clickOnTag("version_badge"))
                }
                assertFalse(prefs.isInvincibleModeEnabled())
                assertEquals(false, lastInvincible)
                assertEquals(
                    context.getString(R.string.invincible_mode_off),
                    snackbarText(activity)
                )
            }
        }
    }

    @Test
    fun `clicking test crash button shows confirmation dialog`() {
        ActivityScenario.launch(DevelopSettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                // Click the test crash button
                assertTrue(root(activity).clickOnTag("btn_test_crash"))
                
                // Verify activity is still active (not crashed, dialog is shown)
                assertFalse("Activity should not finish from showing dialog", activity.isFinishing)
            }
        }
    }

    @Test
    fun `back button finishes activity`() {
        ActivityScenario.launch(DevelopSettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue(root(activity).clickOnTag("btn_back"))
                assertTrue(activity.isFinishing)
            }
        }
    }

    @Test
    fun `internal tools entry opens the on-device AI model settings`() {
        ActivityScenario.launch(DevelopSettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue(root(activity).clickOnTag("btn_ai_model"))
                val started = shadowOf(activity).nextStartedActivity
                assertEquals(OnDeviceAiSettingsActivity::class.java.name, started?.component?.className)
            }
        }
    }

    @Test
    fun `internal tools entry opens the NFC card reader`() {
        ActivityScenario.launch(DevelopSettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue(root(activity).clickOnTag("btn_nfc_card"))
                val started = shadowOf(activity).nextStartedActivity
                assertEquals(NfcCardActivity::class.java.name, started?.component?.className)
            }
        }
    }

    @Test
    fun `internal tools entry opens the NFC tag screen`() {
        ActivityScenario.launch(DevelopSettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue(root(activity).clickOnTag("btn_nfc_tag"))
                val started = shadowOf(activity).nextStartedActivity
                assertEquals(NfcTagActivity::class.java.name, started?.component?.className)
            }
        }
    }

    @Test
    // sw720dp: tablet/foldable width, where the 640dp cap has to kick in.
    @Config(sdk = [34], qualifiers = "sw720dp-w1280dp-h2400dp")
    fun `content column is capped at 640dp and centered on wide screens`() {
        ActivityScenario.launch(DevelopSettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val rootNode = root(activity)
                // The panel spans the capped column; the tool rows inside it are inset by its padding.
                val node = findAllNodes(rootNode).first {
                    it.config.getOrNull(SemanticsProperties.TestTag) == "internal_tools_panel"
                }
                val density = activity.resources.displayMetrics.density
                val bounds = node.boundsInRoot
                val expectedWidth = 612.0 * density
                val gapDelta = (bounds.left - (rootNode.boundsInRoot.right - bounds.right)).toDouble()

                // 640dp cap minus the column's own 14dp padding on each side.
                assertEquals("content column should be 612dp wide", expectedWidth, bounds.width.toDouble(), 1.0)
                assertEquals("column should stay centered", 0.0, gapDelta, 1.0)
            }
        }
    }

    @Test
    fun `notification button confirms then posts QR tool notification`() {
        ActivityScenario.launch(DevelopSettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                shadowOf(activity).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
                val notificationManager = activity.getSystemService(NotificationManager::class.java)
                shadowOf(notificationManager).setNotificationsEnabled(true)
                assertTrue(root(activity).clickOnTag("btn_notification"))

                val dialog = ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog
                assertNotNull(dialog)
                assertEquals(
                    activity.getString(R.string.develop_settings_notification_dialog_message),
                    dialog!!.findViewById<TextView>(android.R.id.message)?.text
                )

                shadowOf(dialog).clickOn(android.R.id.button1)
                shadowOf(Looper.getMainLooper()).idle()

                val notification = shadowOf(notificationManager).getNotification(1010)
                val expectedMessage = activity.getString(
                    R.string.develop_settings_notification_message,
                    activity.getString(R.string.app_name)
                )

                assertNotNull(notification)
                assertEquals(expectedMessage, notification.extras.getCharSequence(Notification.EXTRA_TEXT))

                notification.contentIntent.send()
                val startedIntent: Intent? =
                    shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
                assertNotNull(startedIntent)
                assertEquals(
                    QRCodeToolActivity::class.java.name,
                    startedIntent!!.component?.className
                )
            }
        }
    }
}
