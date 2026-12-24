package com.young.nfctools.gui

import com.young.foundation.R as FoundationR

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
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
import com.young.nfctools.tag.TagViewModel
import com.young.nfctools.ui.NfcTagScreen
import com.young.foundation.ui.theme.AircraftTheme
import com.young.foundation.ui.theme.TacticalTypography

/**
 * Reads and writes NDEF records on NFC tags. Unlike the bank-card screen this one keeps the
 * display on, because a write only succeeds while the tag stays on the phone.
 */
class NfcTagActivity : BaseNfcActivity() {

    private lateinit var viewModel: TagViewModel

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        viewModel = ViewModelProvider(this)[TagViewModel::class.java]
    }

    override fun initializeUI() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
                val mode by viewModel.mode.collectAsStateWithLifecycle()
                val draft by viewModel.draft.collectAsStateWithLifecycle()
                ReaderModeEffect()
                NfcTagScreen(
                    state = state,
                    mode = mode,
                    draft = draft,
                    onBack = { finish() },
                    onModeChange = viewModel::setMode,
                    onDraftChange = viewModel::updateDraft,
                    onStartWrite = viewModel::startWrite,
                    onConfirmOverwrite = viewModel::confirmOverwrite,
                    onCancelOverwrite = viewModel::cancelOverwrite,
                    onRetry = viewModel::retry,
                    onOpenNfcSettings = ::openNfcSettings,
                    onOpenLink = ::openLink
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
                NfcTagSource(this@NfcTagActivity).tags(NfcTagSource.TAG_FLAGS).collect { tag ->
                    viewModel.onTag(tag)
                }
            }
        }
    }

    /** Tag content is untrusted: only http and https links may leave the app. */
    private fun openLink(url: String) {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
        if (uri.host.isNullOrBlank()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (ignored: ActivityNotFoundException) {
            Toast.makeText(this, FoundationR.string.nfc_tag_link_open_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openNfcSettings() {
        try {
            startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
        } catch (ignored: ActivityNotFoundException) {
            // A device without NFC settings has nothing to open.
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshAvailability()
    }

    override fun onPause() {
        if (::viewModel.isInitialized) viewModel.onPause()
        super.onPause()
    }
}
