package com.young.nfctools.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import com.young.nfctools.utils.NfcPrefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The NFC screens must paint the accent the user picked in the host app, not a fixed green. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AircraftThemeTest {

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
        aircraftColorScheme(context, theme).primary.toArgb()

    private fun hostPrefs() =
        context.getSharedPreferences(NfcPrefs.PREFS_NAME, Context.MODE_PRIVATE)
}
