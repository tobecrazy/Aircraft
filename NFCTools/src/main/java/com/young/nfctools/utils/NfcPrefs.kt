package com.young.nfctools.utils

import android.content.Context
import android.content.SharedPreferences

/**
 * Reads the theme the user picked in the host app. The module cannot depend on :app's
 * SettingsRepository, so the file name, key and ids are duplicated on purpose; they must
 * stay identical to it, otherwise the NFC screens ignore the selected accent.
 */
class NfcPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTheme(): String = prefs.getString(KEY_THEME, THEME_GREEN)
        ?.takeIf { it in THEME_IDS }
        ?: THEME_GREEN

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        // Mirrors SettingsRepository.PREFS_NAME / KEY_THEME / THEME_*.
        const val PREFS_NAME = "aircraft_prefs"
        const val KEY_THEME = "theme"
        const val THEME_GREEN = "green"
        const val THEME_BLUE = "blue"
        const val THEME_PURPLE = "purple"
        const val THEME_YELLOW = "yellow"
        const val THEME_RED = "red"
        const val THEME_DYNAMIC = "dynamic"

        val THEME_IDS = setOf(THEME_GREEN, THEME_BLUE, THEME_PURPLE, THEME_YELLOW, THEME_RED, THEME_DYNAMIC)
    }
}
