package com.young.nfctools.utils

import android.content.Context
import android.content.SharedPreferences
import com.young.foundation.ui.theme.AIRCRAFT_PREFS_NAME
import com.young.foundation.ui.theme.AIRCRAFT_THEME_KEY
import com.young.foundation.ui.theme.AircraftThemeIds
import com.young.foundation.ui.theme.readAircraftTheme

/**
 * Reads the theme the user picked in the host app through the shared :foundation
 * preference keys and theme ids, so the NFC screens follow the selected accent.
 */
class NfcPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTheme(): String = readAircraftTheme(prefs)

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
    }
}