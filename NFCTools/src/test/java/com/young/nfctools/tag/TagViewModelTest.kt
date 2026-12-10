package com.young.nfctools.tag

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.young.nfctools.nfc.NfcAvailability
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TagViewModelTest {

    @Test
    fun missingNfcReaderShowsUnsupported() {
        val viewModel = TagViewModel(application()) { NfcAvailability.UNSUPPORTED }

        viewModel.refreshAvailability()

        assertEquals(TagScreenState.Unsupported, viewModel.state.value)
    }

    @Test
    fun switchingModeReturnsToWaiting() {
        val viewModel = TagViewModel(application()) { NfcAvailability.ENABLED }
        viewModel.refreshAvailability()

        viewModel.setMode(TagMode.WRITE)

        assertEquals(TagMode.WRITE, viewModel.mode.value)
        assertEquals(TagScreenState.Waiting, viewModel.state.value)
    }

    @Test
    fun startWriteWithoutContentStaysInTheEditor() {
        val viewModel = TagViewModel(application()) { NfcAvailability.ENABLED }
        viewModel.refreshAvailability()
        viewModel.setMode(TagMode.WRITE)

        viewModel.startWrite()

        assertEquals(TagScreenState.Waiting, viewModel.state.value)
    }

    @Test
    fun startWriteWithAnInvalidLinkStaysInTheEditor() {
        val viewModel = TagViewModel(application()) { NfcAvailability.ENABLED }
        viewModel.refreshAvailability()
        viewModel.setMode(TagMode.WRITE)
        viewModel.updateDraft(TagDraft(uri = "javascript:alert(1)"))

        viewModel.startWrite()

        assertEquals(TagScreenState.Waiting, viewModel.state.value)
    }

    @Test
    fun startWriteWithAValidDraftArmsTheWriter() {
        val viewModel = TagViewModel(application()) { NfcAvailability.ENABLED }
        viewModel.refreshAvailability()
        viewModel.setMode(TagMode.WRITE)
        viewModel.updateDraft(TagDraft(text = "hello"))

        viewModel.startWrite()

        assertEquals(TagScreenState.Armed, viewModel.state.value)
    }

    @Test
    fun retryDisarmsTheWriter() {
        val viewModel = TagViewModel(application()) { NfcAvailability.ENABLED }
        viewModel.refreshAvailability()
        viewModel.setMode(TagMode.WRITE)
        viewModel.updateDraft(TagDraft(text = "hello"))
        viewModel.startWrite()

        viewModel.retry()

        assertEquals(TagScreenState.Waiting, viewModel.state.value)
    }

    @Test
    fun readModeWriteRequestIsIgnored() {
        val viewModel = TagViewModel(application()) { NfcAvailability.ENABLED }
        viewModel.refreshAvailability()
        viewModel.updateDraft(TagDraft(text = "hello"))

        viewModel.startWrite()

        assertEquals(TagScreenState.Waiting, viewModel.state.value)
    }

    private fun application(): Application = ApplicationProvider.getApplicationContext()
}
