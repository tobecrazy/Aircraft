package com.young.nfctools.ui

import android.content.Context
import android.os.Looper
import androidx.compose.ui.graphics.Color
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.young.nfctools.emv.CardBrand
import com.young.nfctools.emv.CardInfo
import com.young.nfctools.emv.Expiry
import com.young.nfctools.gui.NfcCardActivity
import com.young.nfctools.utils.NfcPrefs
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NfcCardScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<NfcCardActivity>()

    private val copied = mutableListOf<String>()

    @Test
    fun successPanelMasksTheNumberUntilRevealedAndCopiesAll() {
        show(NfcReadState.Success(sampleCard()))

        composeRule.onNodeWithTag("txt_nfc_pan").assertTextEquals("4111 **** **** 1111")
        composeRule.onNodeWithTag("btn_nfc_toggle").performClick()
        composeRule.onNodeWithTag("txt_nfc_pan").assertTextEquals("4111111111111111")

        composeRule.onNodeWithTag("btn_copy_all").performClick()

        assertEquals(listOf("4111111111111111\n12/28"), copied)
        composeRule.onNodeWithTag("txt_nfc_copied").assertExists()
    }

    @Test
    fun waitingPanelOffersTheCameraFallback() {
        show(NfcReadState.Waiting)

        composeRule.onNodeWithTag("btn_fallback_ocr").assertExists()
        composeRule.onNodeWithTag("txt_nfc_pan").assertDoesNotExist()
    }

    @Test
    fun unsupportedPanelHasNoSettingsButton() {
        show(NfcReadState.Unsupported)

        composeRule.onNodeWithTag("txt_nfc_state").assertExists()
        composeRule.onNodeWithTag("btn_open_nfc_settings").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_fallback_ocr").assertExists()
    }

    @Test
    fun sharedThemeFollowsPreferenceChangesLive() {
        var primary: Color? = null
        composeRule.activity.setContent {
            AircraftTheme(typography = TacticalTypography, extended = true) {
                primary = MaterialTheme.colorScheme.primary
            }
        }
        composeRule.waitForIdle()
        assertEquals(Color(0xFF00FF88), primary)

        composeRule.activity.getSharedPreferences(NfcPrefs.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(NfcPrefs.KEY_THEME, NfcPrefs.THEME_BLUE)
            .commit()
        shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()

        assertEquals(Color(0xFF64B5FF), primary)
    }

    @Test
    fun themeInheritsOuterTypographyUnlessConsoleTypographyIsPassed() {
        var inheritedFamily: FontFamily? = null
        var consoleFamily: FontFamily? = null
        val outer = Typography(titleLarge = TextStyle(fontFamily = FontFamily.Serif))
        composeRule.activity.setContent {
            MaterialTheme(typography = outer) {
                AircraftTheme {
                    inheritedFamily = MaterialTheme.typography.titleLarge.fontFamily
                }
                AircraftTheme(typography = TacticalTypography, extended = true) {
                    consoleFamily = MaterialTheme.typography.titleLarge.fontFamily
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(FontFamily.Serif, inheritedFamily)
        assertEquals(FontFamily.Monospace, consoleFamily)
    }

    private fun show(state: NfcReadState) {
        composeRule.activity.setContent {
            AircraftTheme(typography = TacticalTypography, extended = true) {
                NfcCardScreen(
                    state = state,
                    onBack = {},
                    onRetry = {},
                    onOpenNfcSettings = {},
                    onFallbackToOcr = {},
                    onCopy = { copied += it }
                )
            }
        }
    }

    private fun sampleCard() = CardInfo(
        pan = "4111111111111111",
        expiry = Expiry(month = 12, year = 2028),
        brand = CardBrand.VISA
    )
}