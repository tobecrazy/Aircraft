package com.young.aircraft.gui

import com.young.foundation.R as FoundationR

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.young.aircraft.R
import com.young.aircraft.data.SettingsRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w420dp-h2000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DataPrivacyActivityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<DataPrivacyActivity>()

    private fun repository() = SettingsRepository(ApplicationProvider.getApplicationContext<Context>())

    @Before
    fun acceptPolicyFirst() {
        repository().setPrivacyPolicyAccepted(true)
    }

    @Test
    fun `withdraw row shows themed confirmation and cancel dismisses`() {
        composeRule.onNodeWithTag("row_withdraw_consent").performClick()
        val shownDialog = latestShownDialog()

        val nodes = dialogTexts(shownDialog)
        assertTrue(nodes.contains(activityString(FoundationR.string.privacy_withdraw_title)))
        assertTrue(nodes.contains(activityString(FoundationR.string.privacy_withdraw_summary)))
        assertTrue(nodes.contains(activityString(FoundationR.string.history_cancel)))

        assertTrue(
            "Cancel must dismiss the dialog",
            requireNotNull(dialogRoot(shownDialog))
                .clickOnText(activityString(FoundationR.string.history_cancel))
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(shownDialog.isShowing)
    }

    @Test
    fun `confirming withdrawal clears the stored consent`() {
        composeRule.onNodeWithTag("row_withdraw_consent").performClick()
        val shownDialog = latestShownDialog()

        assertTrue(
            "Confirm must run the withdrawal",
            requireNotNull(dialogRoot(shownDialog))
                .clickOnText(activityString(FoundationR.string.privacy_withdraw_confirm))
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(repository().isPrivacyPolicyAccepted())
    }

    private fun activityString(resId: Int): String = composeRule.activity.getString(resId)

    private fun latestShownDialog(): android.app.Dialog {
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("Confirmation dialog should be shown", dialog)
        val shown = requireNotNull(dialog)
        assertTrue(shown.isShowing)
        // The dialog's ComposeView composes asynchronously; wait until its tree exists.
        val decorView = requireNotNull(shown.window).decorView
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            decorView.findSemanticsOwner() != null
        }
        return shown
    }

    private fun dialogRoot(dialog: android.app.Dialog): SemanticsNode {
        val decorView = requireNotNull(dialog.window).decorView
        return requireNotNull(decorView.findSemanticsOwner()).rootSemanticsNode
    }

    private fun dialogTexts(dialog: android.app.Dialog): List<String> =
        findAllNodes(dialogRoot(dialog)).mapNotNull { it.displayText() }
}
