package com.young.nfctools.ui

import android.content.Context
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import com.young.foundation.ui.theme.FlashCritical
import com.young.foundation.ui.theme.aircraftColorScheme
import com.young.foundation.ui.theme.themeAccent
import com.young.nfctools.utils.NfcPrefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The NFC screens must paint the accent the user picked in the host app, not a fixed green. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NfcThemeTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun eachFixedThemeIdSelectsItsAccent() {
        assertEquals(0xFF64B5FF.toInt(), accentOf(NfcPrefs.THEME_BLUE))
        assertEquals(0xFFC4A0FF.toInt(), accentOf(NfcPrefs.THEME_PURPLE))
        assertEquals(0xFFFFD54F.toInt(), accentOf(NfcPrefs.THEME_YELLOW))
        assertEquals(0xFFFF5252.toInt(), accentOf(NfcPrefs.THEME_RED))
        assertEquals(0xFF00FF88.toInt(), accentOf(NfcPrefs.THEME_GREEN))
    }

    @Test
    fun extendedSchemeFillsConsoleErrorAndOutlineSlots() {
        val accent = themeAccent(context, NfcPrefs.THEME_BLUE)
        val scheme = aircraftColorScheme(context, NfcPrefs.THEME_BLUE, extended = true)

        assertEquals(accent.copy(alpha = 0x22 / 255f), scheme.outlineVariant)
        assertEquals(FlashCritical, scheme.error)
        assertEquals(FlashCritical.copy(alpha = 0.16f), scheme.errorContainer)
        assertEquals(FlashCritical, scheme.onErrorContainer)
    }

    @Test
    fun baseSchemeKeepsMaterialDefaultsForExtendedSlots() {
        val defaults = darkColorScheme()
        val scheme = aircraftColorScheme(context, NfcPrefs.THEME_BLUE)

        assertEquals(defaults.outlineVariant, scheme.outlineVariant)
        assertEquals(defaults.errorContainer, scheme.errorContainer)
        assertEquals(defaults.onErrorContainer, scheme.onErrorContainer)
    }

    @Test
    fun unknownThemeFallsBackToGreen() {
        assertEquals(0xFF00FF88.toInt(), accentOf("chartreuse"))
    }

    @Test
    fun themeIdIsReadFromTheHostPrefsFile() {
        hostPrefs().edit().putString(NfcPrefs.KEY_THEME, NfcPrefs.THEME_PURPLE).commit()

        assertEquals(NfcPrefs.THEME_PURPLE, NfcPrefs(context).getTheme())
    }

    @Test
    fun storedThemeThatIsNotAThemeIdFallsBackToGreen() {
        hostPrefs().edit().putString(NfcPrefs.KEY_THEME, "chartreuse").commit()

        assertEquals(NfcPrefs.THEME_GREEN, NfcPrefs(context).getTheme())
    }

    private fun accentOf(theme: String): Int =
        aircraftColorScheme(context, theme, extended = true).primary.toArgb()

    private fun hostPrefs() =
        context.getSharedPreferences(NfcPrefs.PREFS_NAME, Context.MODE_PRIVATE)
}