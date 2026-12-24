package com.young.aircraft.gui.dialogs

import com.young.foundation.ui.dialogs.LocalDialogDismiss
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Tactical gradient over the shared surface slots so the dialog follows the color scheme. */
@Composable
private fun dialogGradient(): Brush {
    val colors = MaterialTheme.colorScheme
    return Brush.linearGradient(
        listOf(
            colors.surfaceContainer.copy(alpha = 0xF1 / 255f),
            colors.surface.copy(alpha = 0xE4 / 255f)
        )
    )
}

/** Dialog colors derived from the current theme's accent. */
data class GameDialogPalette(
    val titleColor: Color,
    val dividerColor: Color,
    val badgeContainer: Color,
    val badgeBorder: Color,
    val statCardContainer: Color,
    val statCardBorder: Color,
    val statLabelColor: Color,
    val positiveButtonContainer: Color
)

internal fun gameDialogPalette(accent: Color) = GameDialogPalette(
    titleColor = accent,
    dividerColor = accent.copy(alpha = 0x44 / 255f),
    badgeContainer = accent.copy(alpha = 0x26 / 255f),
    badgeBorder = accent.copy(alpha = 0x66 / 255f),
    statCardContainer = accent.copy(alpha = 0.09f),
    statCardBorder = accent.copy(alpha = 0.13f),
    statLabelColor = accent.copy(alpha = 0.8f),
    positiveButtonContainer = accent
)

/** One stat card. Overrides fall back to the palette defaults when null. */
data class GameDialogStat(
    val label: String,
    val value: String,
    val labelColor: Color? = null,
    val cardContainer: Color? = null,
    val cardBorder: Color? = null,
    val countUp: Boolean = false
)

@Composable
fun GameDialogContent(
    title: String,
    message: String,
    positiveText: String,
    onPositive: () -> Unit,
    badgeText: String? = null,
    primaryStat: GameDialogStat? = null,
    secondaryStat: GameDialogStat? = null,
    negativeText: String? = null,
    onNegative: (() -> Unit)? = null,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    val colors = MaterialTheme.colorScheme
    val palette = gameDialogPalette(accent)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(dialogGradient(), RoundedCornerShape(20.dp))
            .border(
                1.5.dp,
                accent.copy(alpha = 0x66 / 255f),
                RoundedCornerShape(20.dp)
            )
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (badgeText != null) {
            Text(
                text = badgeText,
                color = colors.onSurface,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .background(palette.badgeContainer, RoundedCornerShape(999.dp))
                    .border(1.dp, palette.badgeBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        Text(
            text = title,
            color = palette.titleColor,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = if (badgeText != null) 14.dp else 0.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 16.dp)
                .height(1.dp)
                .background(palette.dividerColor)
        )

        Text(
            text = message,
            color = colors.onSurface,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        if (primaryStat != null || secondaryStat != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                primaryStat?.let { StatCard(it, palette, Modifier.weight(1f)) }
                secondaryStat?.let { StatCard(it, palette, Modifier.weight(1f)) }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (negativeText != null) {
                val dismiss = LocalDialogDismiss.current
                DialogButton(
                    text = negativeText,
                    textColor = colors.onSurface,
                    container = colors.onSurface.copy(alpha = 0.08f),
                    border = colors.onSurface.copy(alpha = 0x44 / 255f),
                    onClick = {
                        dismiss?.invoke()
                        onNegative?.invoke()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            DialogButton(
                text = positiveText,
                textColor = MaterialTheme.colorScheme.onPrimary,
                container = palette.positiveButtonContainer,
                border = Color.Transparent,
                onClick = onPositive,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatCard(stat: GameDialogStat, palette: GameDialogPalette, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(
                stat.cardContainer ?: palette.statCardContainer,
                RoundedCornerShape(14.dp)
            )
            .border(
                1.dp,
                stat.cardBorder ?: palette.statCardBorder,
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 10.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stat.label,
            color = stat.labelColor ?: palette.statLabelColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = animateIfNeeded(stat),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

/** Counts up from 0 over 800ms (200ms delay), mirroring the legacy ValueAnimator. */
@Composable
private fun animateIfNeeded(stat: GameDialogStat): String {
    val target = stat.value.toIntOrNull()
    if (!stat.countUp || target == null || target <= 0) return stat.value

    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(target) {
        delay(200)
        animate(0f, target.toFloat(), animationSpec = tween(800)) { value, _ ->
            shown = value.roundToInt()
        }
    }
    return shown.toString()
}

@Composable
private fun DialogButton(
    text: String,
    textColor: Color,
    container: Color,
    border: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .background(container, RoundedCornerShape(12.dp))
            .then(if (border == Color.Transparent) Modifier else Modifier.border(1.dp, border, RoundedCornerShape(12.dp)))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
