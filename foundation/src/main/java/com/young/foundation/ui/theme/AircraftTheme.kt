package com.young.foundation.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Typography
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared preference keys for the persisted accent theme. */
const val AIRCRAFT_PREFS_NAME = "aircraft_prefs"
const val AIRCRAFT_THEME_KEY = "theme"

/** Theme ids understood by the shared palette. */
object AircraftThemeIds {
    const val GREEN = "green"
    const val BLUE = "blue"
    const val PURPLE = "purple"
    const val YELLOW = "yellow"
    const val RED = "red"
    const val DYNAMIC = "dynamic"

    val ALL = setOf(GREEN, BLUE, PURPLE, YELLOW, RED, DYNAMIC)
}

/**
 * Shared tactical palette. Every Compose screen must reference these instead of
 * declaring file-local copies; colors used by a single screen only stay local.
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

// Flashlight-originated slots consumed by the shared color scheme below.
val FlashSurface = Color(0xFF151A24)
val FlashCritical = Color(0xFFFF6F7E)

// NFC-console surfaces kept in the shared palette so the module needs no theme files of its own.
val PanelBg = Color(0xB3252A3A)
val WarningAmber = Color(0xFFFFC107)
val DangerRed: Color = FlashCritical

/**
 * Accent for a theme id. THEME_DYNAMIC pulls the Material You primary from the wallpaper;
 * the five fixed ids keep their literal neon accents so existing users see no change.
 * Context is required for the dynamic lookup — it is unused by the fixed branches.
 */
fun themeAccent(context: Context, theme: String): Color = when (theme) {
    AircraftThemeIds.DYNAMIC -> dynamicDarkColorScheme(context).primary
    AircraftThemeIds.BLUE -> Color(0xFF64B5FF)
    AircraftThemeIds.PURPLE -> Color(0xFFC4A0FF)
    AircraftThemeIds.YELLOW -> Color(0xFFFFD54F)
    AircraftThemeIds.RED -> Color(0xFFFF5252)
    else -> Color(0xFF00FF88)
}

/**
 * Builds the dark tactical color scheme for [theme]. [extended] additionally fills
 * the outline-variant and error-container slots used by the console-style modules
 * (NFC and on-device AI), while the app and developer tools keep Material defaults.
 */
fun aircraftColorScheme(
    context: Context,
    theme: String,
    extended: Boolean = false,
): ColorScheme {
    val accent = themeAccent(context, theme)
    val base = darkColorScheme(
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
    if (!extended) return base
    return base.copy(
        outlineVariant = accent.copy(alpha = 0x22 / 255f),
        errorContainer = FlashCritical.copy(alpha = 0.16f),
        onErrorContainer = FlashCritical
    )
}

/**
 * Monospace titles and labels carry the console look; body text keeps the
 * default family so long model replies stay comfortable to read.
 */
val TacticalTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.25.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
)

/** Reads and validates the persisted accent theme from [prefs]. */
fun readAircraftTheme(prefs: SharedPreferences): String =
    prefs.getString(AIRCRAFT_THEME_KEY, AircraftThemeIds.GREEN)
        ?.takeIf { it in AircraftThemeIds.ALL }
        ?: AircraftThemeIds.GREEN

/** Dark tactical surfaces with a persisted, live accent selection. */
@Composable
fun AircraftTheme(
    typography: Typography? = null,
    extended: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) {
        context.getSharedPreferences(AIRCRAFT_PREFS_NAME, Context.MODE_PRIVATE)
    }
    var theme by remember(prefs) { mutableStateOf(readAircraftTheme(prefs)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == AIRCRAFT_THEME_KEY) theme = readAircraftTheme(prefs)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        theme = readAircraftTheme(prefs)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val colorScheme = remember(theme, context, extended) {
        aircraftColorScheme(context, theme, extended)
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography ?: MaterialTheme.typography,
        content = content
    )
}

// Switch track follows SwitchCompat's rendered look: solid white pill when checked,
// dark pill when not; the accent only ever paints the thumb.
private val SwitchTrackOn = Color(0xFFFFFFFF)
private val SwitchTrackOff = Color(0xFF1F2330)
private val SwitchThumbOff = Color(0xFF8F939E)

/** Single switch palette for every screen — replaces per-screen track colors. */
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