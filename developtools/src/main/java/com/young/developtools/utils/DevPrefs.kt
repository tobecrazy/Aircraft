package com.young.developtools.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.young.foundation.ui.theme.AIRCRAFT_PREFS_NAME
import com.young.foundation.ui.theme.AIRCRAFT_THEME_KEY
import com.young.foundation.ui.theme.AircraftThemeIds
import com.young.foundation.ui.theme.readAircraftTheme

/**
 * Prefs accessor for the developer-tool state. Reads/writes the SAME SharedPreferences
 * file (`aircraft_prefs`) and keys as the app's SettingsRepository, so the extraction
 * migrates zero bytes: the invincible flag and the 8-tap unlock survive the move.
 *
 * Source of truth for key names stays in SettingsRepository; the constants below are
 * intentionally duplicated (with a comment each) because the module cannot depend on :app.
 */
class DevPrefs(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTheme(): String = readAircraftTheme(prefs)

    fun setTheme(theme: String) {
        require(theme in THEME_IDS) { "unknown theme: $theme" }
        prefs.edit { putString(KEY_THEME, theme) }
    }

    fun isInvincibleModeEnabled(): Boolean = prefs.getBoolean(KEY_INVINCIBLE_MODE, false)

    fun setInvincibleModeEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_INVINCIBLE_MODE, enabled) }
    }

    fun isDeveloperOptionsUnlocked(): Boolean =
        prefs.getBoolean(KEY_DEVELOPER_OPTIONS_UNLOCKED, false)

    fun setDeveloperOptionsUnlocked(unlocked: Boolean) {
        prefs.edit { putBoolean(KEY_DEVELOPER_OPTIONS_UNLOCKED, unlocked) }
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        // Shared theme keys and ids live in :foundation.
        const val PREFS_NAME = AIRCRAFT_PREFS_NAME
        const val KEY_THEME = AIRCRAFT_THEME_KEY
        const val THEME_GREEN = AircraftThemeIds.GREEN
        const val THEME_BLUE = AircraftThemeIds.BLUE
        const val THEME_PURPLE = AircraftThemeIds.PURPLE
        const val THEME_YELLOW = AircraftThemeIds.YELLOW
        const val THEME_RED = AircraftThemeIds.RED
        const val THEME_DYNAMIC = AircraftThemeIds.DYNAMIC

        val THEME_IDS = AircraftThemeIds.ALL

        // Mirrors SettingsRepository.KEY_INVINCIBLE_MODE / KEY_DEVELOPER_OPTIONS_UNLOCKED.
        const val KEY_INVINCIBLE_MODE = "invincible_mode"
        const val KEY_DEVELOPER_OPTIONS_UNLOCKED = "developer_options_unlocked"
    }
}