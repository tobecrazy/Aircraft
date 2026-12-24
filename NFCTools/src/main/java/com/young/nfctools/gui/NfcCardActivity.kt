package com.young.nfctools.gui

import com.young.foundation.R as FoundationR

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.young.nfctools.R
import com.young.nfctools.nfc.NfcTagSource
import com.young.nfctools.nfc.SecureClipboard
import com.young.nfctools.ui.NfcCardScreen
import com.young.nfctools.ui.NfcCardViewModel
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography

/**
 * Reads a contactless bank card and offers copy actions. Leaves with
 * [EXTRA_FALLBACK_TO_OCR] when the user chooses to scan with the camera
 * instead, so the host can open its existing card scanner.
 */
class NfcCardActivity : BaseNfcActivity() {

    private lateinit var viewModel: NfcCardViewModel

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        viewModel = ViewModelProvider(this)[NfcCardViewModel::class.java]
    }

    override fun initializeUI() {
        // Card data must not appear in screenshots or the recents thumbnail.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // Edge-to-edge with permanently dark system bars to match the tactical theme.
        // SystemBarStyle.dark keeps the system icons light regardless of the device's
        // day/night setting; the auto style would paint dark icons on our dark background.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            AircraftTheme(typography = TacticalTypography, extended = true) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                ReaderModeEffect()
                NfcCardScreen(
                    state = state,
                    onBack = { finish() },
                    onRetry = viewModel::retry,
                    onOpenNfcSettings = {
                        try {
                            startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
                        } catch (ignored: ActivityNotFoundException) {
                            // A device without NFC settings has nothing to open.
                        }
                    },
                    onFallbackToOcr = {
                        setResult(RESULT_OK, Intent().putExtra(EXTRA_FALLBACK_TO_OCR, true))
                        finish()
                    },
                    onCopy = { text ->
                        SecureClipboard.copy(this, getString(FoundationR.string.nfc_card_title), text)
                    }
                )
            }
        }
    }

    /** Reader mode is on only while the screen is resumed. */
    @Composable
    private fun ReaderModeEffect() {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                NfcTagSource(this@NfcCardActivity).tags().collect { tag ->
                    viewModel.onTag(tag)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshAvailability()
    }

    override fun onPause() {
        if (::viewModel.isInitialized) viewModel.clearResult()
        super.onPause()
    }

    companion object {
        const val EXTRA_FALLBACK_TO_OCR = "com.young.nfctools.extra.FALLBACK_TO_OCR"

        fun fallbackRequested(resultCode: Int, data: Intent?): Boolean =
            resultCode == RESULT_OK && data?.getBooleanExtra(EXTRA_FALLBACK_TO_OCR, false) == true
    }
}
