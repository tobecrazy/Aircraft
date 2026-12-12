package com.young.nfctools.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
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
import com.young.nfctools.utils.NfcPrefs

/**
 * Module-private palette. The NFC screens keep the host's console look without
 * importing :app or :developtools, so this module still builds and tests alone.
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
val PanelBg = Color(0xB3252A3A)
val WarningAmber = Color(0xFFFFC107)
val DangerRed = Color(0xFFFF6F7E)

private val FlashSurface = Color(0xFF151A24)

/**
 * Accent for a theme id. THEME_DYNAMIC pulls the Material You primary from the wallpaper;
 * the five fixed ids keep their literal neon accents, exactly like the host app.
 */
internal fun themeAccent(context: Context, theme: String): Color = when (theme) {
    NfcPrefs.THEME_DYNAMIC -> dynamicDarkColorScheme(context).primary
    NfcPrefs.THEME_BLUE -> Color(0xFF64B5FF)
    NfcPrefs.THEME_PURPLE -> Color(0xFFC4A0FF)
    NfcPrefs.THEME_YELLOW -> Color(0xFFFFD54F)
    NfcPrefs.THEME_RED -> Color(0xFFFF5252)
    else -> Color(0xFF00FF88)
}

internal fun aircraftColorScheme(context: Context, theme: String) =
    themeAccent(context, theme).let { accent ->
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
            outlineVariant = accent.copy(alpha = 0x22 / 255f),
            error = DangerRed,
            onError = Color.White,
            errorContainer = DangerRed.copy(alpha = 0.16f),
            onErrorContainer = DangerRed
        )
    }

/** Monospace titles carry the console look; body text stays in the default family. */
private val TacticalTypography = Typography(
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

/** Dark tactical surfaces with a persisted, live accent selection. */
@Composable
fun AircraftTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { NfcPrefs(context) }
    var theme by remember(prefs) { mutableStateOf(prefs.getTheme()) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == NfcPrefs.KEY_THEME) theme = prefs.getTheme()
        }
        prefs.registerListener(listener)
        theme = prefs.getTheme()
        onDispose { prefs.unregisterListener(listener) }
    }
    val colorScheme = remember(theme, context) { aircraftColorScheme(context, theme) }
    MaterialTheme(colorScheme = colorScheme, typography = TacticalTypography, content = content)
}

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
