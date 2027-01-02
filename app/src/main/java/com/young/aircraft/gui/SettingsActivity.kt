package com.young.aircraft.gui

import com.young.foundation.R as FoundationR

import android.content.Intent
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.compose.setContent
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.young.aircraft.R
import com.young.aircraft.gui.dialogs.GameDialogContent
import com.young.aircraft.gui.dialogs.GameDialogStat
import com.young.foundation.ui.dialogs.setDialogComposeContent
import com.young.foundation.ui.theme.AircraftTheme
import com.young.developtools.gui.AndroidDevAssistantToolsActivity
import com.young.developtools.gui.DeviceInfoActivity
import com.young.developtools.gui.DevelopSettingsActivity
import com.young.ondeviceai.gui.OnDeviceAiSettingsActivity
import com.young.developtools.gui.FlashlightActivity
import com.young.developtools.gui.QRCodeToolActivity
import com.young.gomoku.gui.GomokuActivity
import com.young.aircraft.utils.BitmapUtils
import com.young.aircraft.utils.CrashReporter
import com.young.aircraft.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

class SettingsActivity : BaseAircraftActivity() {
    private lateinit var viewModel: SettingsViewModel

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        viewModel = ViewModelProvider(this, SettingsViewModel.Factory(this))[SettingsViewModel::class.java]
    }

    override fun initializeUI() {
        supportActionBar?.hide()

        setContent {
            AircraftTheme {
                val state by viewModel.uiState.collectAsState()
                SettingsScreen(
                    state = state,
                    onBack = { finish() },
                    onThemeSelected = viewModel::setTheme,
                    onNavigate = ::navigateTo,
                    onClearCache = ::showClearCacheDialog
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Hero card chips show difficulty/sound state that may have changed on GameSettingsActivity.
        viewModel.refresh()
    }

    private fun navigateTo(destination: SettingsDestination) {
        val target = when (destination) {
            SettingsDestination.GAME_SETTINGS -> GameSettingsActivity::class.java
            SettingsDestination.DEVICE_INFO -> DeviceInfoActivity::class.java
            SettingsDestination.QR_CODE_TOOL -> QRCodeToolActivity::class.java
            SettingsDestination.ON_DEVICE_AI_MODEL -> OnDeviceAiSettingsActivity::class.java
            SettingsDestination.FLASHLIGHT -> FlashlightActivity::class.java
            SettingsDestination.GOMOKU -> GomokuActivity::class.java
            SettingsDestination.LANGUAGE -> LanguageSettingsActivity::class.java
            SettingsDestination.ABOUT_AIRCRAFT -> AboutAircraftActivity::class.java
            SettingsDestination.ABOUT_ME -> AboutMeActivity::class.java
            SettingsDestination.PRIVACY_POLICY -> PrivacyPolicyActivity::class.java
            SettingsDestination.DATA_AND_PRIVACY -> DataPrivacyActivity::class.java
            SettingsDestination.DEVELOP_SETTINGS -> DevelopSettingsActivity::class.java
            SettingsDestination.ASSISTANT_TOOLS -> AndroidDevAssistantToolsActivity::class.java
        }
        startActivity(Intent(this, target))
    }

    private fun showClearCacheDialog() {
        lifecycleScope.launch {
            val cacheSizeBytes = runCatching {
                viewModel.getCachedGameDataSizeBytes()
            }.onFailure {
                CrashReporter.record(it, "settings_step" to "cache_size")
            }.getOrDefault(0L)
            showClearCacheDialog(formatCacheSize(cacheSizeBytes))
        }
    }

    private fun showClearCacheDialog(cacheSize: String) {
        val dialog = AlertDialog.Builder(this)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.attributes?.windowAnimations = R.style.DialogAnimation
        dialog.window?.setDimAmount(0.7f)

        dialog.setDialogComposeContent(this) {
            GameDialogContent(
                badgeText = getString(FoundationR.string.clear_cache_badge),
                title = getString(FoundationR.string.clear_cache_dialog_title),
                message = getString(FoundationR.string.clear_cache_dialog_message),
                primaryStat = GameDialogStat(
                    label = getString(FoundationR.string.clear_cache_size_label),
                    value = cacheSize
                ),
                secondaryStat = GameDialogStat(
                    label = getString(FoundationR.string.clear_cache_keep_label),
                    value = getString(FoundationR.string.clear_cache_keep_value)
                ),
                positiveText = getString(FoundationR.string.clear_cache_confirm),
                onPositive = {
                    dialog.dismiss()
                    clearCachedGameData()
                },
                negativeText = getString(FoundationR.string.history_cancel)
            )
        }
    }

    private fun formatCacheSize(bytes: Long): String {
        return if (bytes <= 0L) {
            getString(FoundationR.string.clear_cache_empty_size)
        } else {
            Formatter.formatShortFileSize(this, bytes)
        }
    }

    private fun clearCachedGameData() {
        lifecycleScope.launch {
            val result = runCatching {
                viewModel.clearCachedGameData()
                BitmapUtils.clearCaches()
            }.onFailure {
                CrashReporter.record(it, "settings_step" to "clear_cache")
            }
            val messageRes = if (result.isSuccess) {
                FoundationR.string.clear_cache_success
            } else {
                FoundationR.string.clear_cache_failed
            }
            ThemedMessage.makeText(this@SettingsActivity, messageRes, ThemedMessage.LENGTH_SHORT).show()
        }
    }
}
