package com.young.nfctools.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.young.nfctools.emv.CardBrand
import com.young.nfctools.emv.CardInfo
import com.young.nfctools.emv.Expiry
import com.young.nfctools.emv.ReadResult
import com.young.nfctools.nfc.NfcAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NfcCardViewModelTest {

    @Test
    fun retryAfterSuccessShowsWaitingAgain() {
        val viewModel = NfcCardViewModel(application()) { NfcAvailability.ENABLED }
        viewModel.publish(ReadResult.Success(sampleCard()))
        assertTrue(viewModel.state.value is NfcReadState.Success)

        viewModel.retry()

        assertEquals(NfcReadState.Waiting, viewModel.state.value)
    }

    @Test
    fun retryWithoutNfcShowsUnsupported() {
        val viewModel = NfcCardViewModel(application()) { NfcAvailability.UNSUPPORTED }
        viewModel.publish(ReadResult.Success(sampleCard()))

        viewModel.retry()

        assertEquals(NfcReadState.Unsupported, viewModel.state.value)
    }

    private fun application(): Application =
        ApplicationProvider.getApplicationContext()

    private fun sampleCard() = CardInfo(
        pan = "4111111111111111",
        expiry = Expiry(month = 12, year = 2028),
        brand = CardBrand.VISA
    )
}
