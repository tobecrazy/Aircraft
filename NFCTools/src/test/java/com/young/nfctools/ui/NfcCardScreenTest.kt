package com.young.nfctools.ui

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.young.nfctools.emv.CardBrand
import com.young.nfctools.emv.CardInfo
import com.young.nfctools.emv.Expiry
import com.young.nfctools.gui.NfcCardActivity
import com.young.nfctools.ui.theme.AircraftTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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

    private fun show(state: NfcReadState) {
        composeRule.activity.setContent {
            AircraftTheme {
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
