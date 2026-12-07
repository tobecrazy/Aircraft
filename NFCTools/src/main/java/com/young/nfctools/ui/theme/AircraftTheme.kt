package com.young.nfctools.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Module-private palette. The NFC screens keep the host's console look without
 * importing :app or :developtools, so this module still builds and tests alone.
 */
val BackgroundDark = Color(0xFF0F1118)
val HeaderBackground = Color(0xFF161A26)
val AccentGreen = Color(0xFF00FF88)
val TextBright = Color(0xFFD8E0EF)
val TextBody = Color(0xFFCDD2E0)
val TextSubtle = Color(0xFFAAB4C8)
val PanelBg = Color(0xB3252A3A)
val WarningAmber = Color(0xFFFFC107)
val DangerRed = Color(0xFFFF6F7E)

private val NightScheme = darkColorScheme(
    primary = AccentGreen,
    onPrimary = Color(0xFF061317),
    primaryContainer = Color(0x2E00FF88),
    onPrimaryContainer = AccentGreen,
    secondary = AccentGreen,
    onSecondary = Color(0xFF061317),
    secondaryContainer = Color(0x2E00FF88),
    onSecondaryContainer = AccentGreen,
    background = BackgroundDark,
    onBackground = TextBright,
    surface = BackgroundDark,
    surfaceVariant = HeaderBackground,
    surfaceContainerLow = HeaderBackground,
    surfaceContainer = HeaderBackground,
    surfaceContainerHigh = HeaderBackground,
    onSurface = TextBright,
    onSurfaceVariant = TextSubtle,
    outline = Color(0x4400FF88),
    outlineVariant = Color(0x2200FF88),
    error = DangerRed,
    onError = Color.White,
    errorContainer = Color(0x29FF6F7E),
    onErrorContainer = DangerRed
)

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

@Composable
fun AircraftTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NightScheme,
        typography = TacticalTypography,
        content = content
    )
}

/** Thin accent divider under/above screen headers. */
@Composable
fun NeonDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color(0x4400FF88))
    )
}
