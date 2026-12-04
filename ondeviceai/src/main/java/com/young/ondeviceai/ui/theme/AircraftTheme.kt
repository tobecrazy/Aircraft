package com.young.ondeviceai.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.young.ondeviceai.utils.AiPrefs

/**
 * Shared tactical palette. Screens in this module reference these instead of
 * declaring file-local copies, so the extracted screen keeps the host's look.
 */
val BackgroundDark = Color(0xFF0F1118)
val HeaderBackground = Color(0xFF161A26)
val AccentGreen: Color
    @Composable get() = MaterialTheme.colorScheme.primary
val DividerGreen: Color
    @Composable get() = MaterialTheme.colorScheme.outline
val TextBright = Color(0xFFD8E0EF)
val TextBody = Color(0xFFCDD2E0)
val TextSubtle = Color(0xFFAAB4C8)
val TextMuted = Color(0x88FFFFFF)

val FlashSurface = Color(0xFF151A24)
val FlashCritical = Color(0xFFFF6F7E)

/** Accent for a theme id; THEME_DYNAMIC follows the wallpaper. */
internal fun themeAccent(context: Context, theme: String): Color = when (theme) {
    AiPrefs.THEME_DYNAMIC -> dynamicDarkColorScheme(context).primary
    AiPrefs.THEME_BLUE -> Color(0xFF64B5FF)
    AiPrefs.THEME_PURPLE -> Color(0xFFC4A0FF)
    AiPrefs.THEME_YELLOW -> Color(0xFFFFD54F)
    AiPrefs.THEME_RED -> Color(0xFFFF5252)
    else -> Color(0xFF00FF88)
}

internal fun aircraftColorScheme(context: Context, theme: String) = themeAccent(context, theme).let { accent ->
    darkColorScheme(
        primary = accent,
        onPrimary = Color(0xFF07120D),
        primaryContainer = accent.copy(alpha = 0.18f),
        onPrimaryContainer = accent,
        secondary = accent,
        onSecondary = Color(0xFF07120D),
        secondaryContainer = accent.copy(alpha = 0.18f),
        onSecondaryContainer = accent,
        tertiary = accent,
        onTertiary = Color(0xFF07120D),
        tertiaryContainer = accent.copy(alpha = 0.18f),
        onTertiaryContainer = accent,
        surfaceTint = accent,
        inversePrimary = accent,
        inverseSurface = HeaderBackground,
        inverseOnSurface = TextBright,
        background = BackgroundDark,
        onBackground = TextBright,
        surface = BackgroundDark,
        surfaceVariant = FlashSurface,
        surfaceContainerLowest = BackgroundDark,
        surfaceContainerLow = FlashSurface,
        surfaceContainer = HeaderBackground,
        surfaceContainerHigh = FlashSurface,
        surfaceContainerHighest = HeaderBackground,
        surfaceDim = BackgroundDark,
        surfaceBright = HeaderBackground,
        onSurface = TextBright,
        onSurfaceVariant = TextSubtle,
        outline = accent.copy(alpha = 0x44 / 255f),
        error = FlashCritical,
        onError = Color.White
    )
}

/** Dark tactical surfaces with a persisted, live accent selection. */
@Composable
fun AircraftTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { AiPrefs(context) }
    var theme by remember(prefs) { mutableStateOf(prefs.getTheme()) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == AiPrefs.KEY_THEME) theme = prefs.getTheme()
        }
        prefs.registerListener(listener)
        theme = prefs.getTheme()
        onDispose { prefs.unregisterListener(listener) }
    }
    val colorScheme = remember(theme, context) { aircraftColorScheme(context, theme) }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

// Switch track follows SwitchCompat's rendered look: solid white pill when checked,
// dark pill when not; the accent only ever paints the thumb.
private val SwitchTrackOn = Color(0xFFFFFFFF)
private val SwitchTrackOff = Color(0xFF1F2330)
private val SwitchThumbOff = Color(0xFF8F939E)

/** Single switch palette for every screen. */
@Composable
fun aircraftSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = AccentGreen,
    checkedTrackColor = SwitchTrackOn,
    checkedBorderColor = SwitchTrackOn,
    uncheckedThumbColor = SwitchThumbOff,
    uncheckedTrackColor = SwitchTrackOff,
    uncheckedBorderColor = SwitchTrackOff,
    disabledCheckedTrackColor = SwitchTrackOn.copy(alpha = 0.35f),
    disabledUncheckedTrackColor = SwitchTrackOff.copy(alpha = 0.6f)
)

/** Thin accent divider under/above screen headers. */
@Composable
fun NeonDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(DividerGreen)
    )
}
