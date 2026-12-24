package com.young.aircraft.gui

import com.young.foundation.R as FoundationR

import android.content.res.Configuration
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import com.young.aircraft.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Layout checks for the privacy page under enlarged text: the language switch
 * must wrap as whole chips, the hero pane must scroll, and the document must
 * keep a usable height instead of collapsing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h700dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrivacyPolicyFontScaleTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Before
    fun enlargeText() {
        val app = RuntimeEnvironment.getApplication()
        val config = Configuration(app.resources.configuration).apply { fontScale = FONT_SCALE }
        app.resources.updateConfiguration(config, app.resources.displayMetrics)
    }

    private fun text(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    @Test
    fun `segments wrap as whole chips at 200 percent font`() {
        ActivityScenario.launch(PrivacyPolicyActivity::class.java).use {
            composeRule.waitForIdle()
            // The hero is taller than its pane at 200%, so scroll the switch into view.
            composeRule.onNodeWithTag("privacy_header_scroll")
                .performScrollToNode(hasText(text(FoundationR.string.policy_lang_en)))

            val labels = listOf(
                text(FoundationR.string.policy_lang_hans),
                text(FoundationR.string.policy_lang_hant),
                text(FoundationR.string.policy_lang_en)
            )
            val segments = labels.map {
                composeRule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot
            }

            // A segment squeezed into stacked characters is taller than wide;
            // wrapping whole segments keeps every label on a single line.
            labels.zip(segments).forEach { (label, box) ->
                assertTrue("$label must not stack characters vertically", box.width > box.height)
            }

            // Wrapped segments must not overlap each other.
            for (i in segments.indices) {
                for (j in i + 1 until segments.size) {
                    assertFalse(
                        "${labels[i]} overlaps ${labels[j]}",
                        segments[i].overlaps(segments[j])
                    )
                }
            }

            // The third option moves to a second line instead of being clipped.
            assertTrue(
                "English must wrap below the traditional Chinese segment",
                segments[2].top >= segments[1].bottom
            )
        }
    }

    @Test
    fun `hero pane scrolls while the document keeps a usable height`() {
        ActivityScenario.launch(PrivacyPolicyActivity::class.java).use {
            composeRule.waitForIdle()

            // The hero overflows at 200%, but the document must stay on screen
            // instead of being squeezed to zero height.
            val document = composeRule.onNodeWithTag("privacy_document")
                .fetchSemanticsNode().boundsInRoot
            // The card's own 10/20 dp padding sits inside the pane split, so the
            // visible surface is the ~280 dp the WebView actually renders into.
            assertTrue("document must keep a usable height", document.height >= 280f)
            assertTrue("document must stay on screen", document.bottom <= 700f)

            val pane = composeRule.onNodeWithTag("privacy_header_scroll")
            pane.assert(hasScrollAction())

            val title = composeRule.onNodeWithText(text(FoundationR.string.privacy_policy_banner_title))
            val before = title.fetchSemanticsNode().boundsInRoot
            pane.performTouchInput { swipeUp() }
            composeRule.waitForIdle()
            val after = title.fetchSemanticsNode().boundsInRoot
            assertTrue("hero pane must scroll with the gesture", after.top < before.top)
        }
    }

    private companion object {
        const val FONT_SCALE = 2f
    }
}
