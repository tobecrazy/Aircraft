package com.young.nfctools.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.young.nfctools.R
import com.young.nfctools.emv.CardBrand
import com.young.nfctools.emv.CardInfo
import com.young.nfctools.emv.Expiry
import com.young.nfctools.emv.ReadFailure
import com.young.nfctools.ui.theme.AccentGreen
import com.young.nfctools.ui.theme.AircraftTheme
import com.young.nfctools.ui.theme.BackgroundDark
import com.young.nfctools.ui.theme.HeaderBackground
import com.young.nfctools.ui.theme.NeonDivider
import com.young.nfctools.ui.theme.PanelBg
import com.young.nfctools.ui.theme.TextBright
import com.young.nfctools.ui.theme.TextSubtle
import com.young.nfctools.ui.theme.WarningAmber

private val PanelShape = RoundedCornerShape(18.dp)
private val ButtonShape = RoundedCornerShape(14.dp)
private val DarkText = Color(0xFF061317)

/**
 * NFC card reader screen. Card data is only shown while this screen is in the
 * foreground; the activity additionally sets FLAG_SECURE and copies through
 * SecureClipboard.
 */
@Composable
fun NfcCardScreen(
    state: NfcReadState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenNfcSettings: () -> Unit,
    onFallbackToOcr: () -> Unit,
    onCopy: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            NfcHeader(onBack = onBack)
            NeonDivider()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 20.dp)
            ) {
                when (state) {
                    NfcReadState.Unsupported -> StatusPanel(
                        title = stringResource(R.string.nfc_state_unsupported_title),
                        message = stringResource(R.string.nfc_state_unsupported_message),
                        primaryLabel = null,
                        onPrimary = null,
                        onFallbackToOcr = onFallbackToOcr
                    )
                    NfcReadState.Disabled -> StatusPanel(
                        title = stringResource(R.string.nfc_state_disabled_title),
                        message = stringResource(R.string.nfc_state_disabled_message),
                        primaryLabel = stringResource(R.string.nfc_open_settings),
                        onPrimary = onOpenNfcSettings,
                        onFallbackToOcr = onFallbackToOcr
                    )
                    NfcReadState.Waiting -> WaitingPanel(onFallbackToOcr = onFallbackToOcr)
                    NfcReadState.Reading -> ReadingPanel()
                    is NfcReadState.Success -> SuccessPanel(
                        card = state.card,
                        onCopy = onCopy,
                        onRetry = onRetry
                    )
                    is NfcReadState.Failure -> FailurePanel(
                        state = state,
                        onRetry = onRetry,
                        onFallbackToOcr = onFallbackToOcr
                    )
                }
            }
        }
    }
}

@Composable
private fun NfcHeader(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(HeaderBackground)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .testTag("btn_back")
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_nfc_back),
                contentDescription = stringResource(R.string.nfc_back),
                tint = AccentGreen
            )
        }
        Text(
            text = stringResource(R.string.nfc_card_title),
            modifier = Modifier.align(Alignment.Center),
            color = AccentGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.25.sp
        )
    }
}

@Composable
private fun WaitingPanel(onFallbackToOcr: () -> Unit) {
    PanelCard {
        NfcGlyph(
            tint = AccentGreen,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Text(
            text = stringResource(R.string.nfc_waiting_title),
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
        )
        Text(
            text = stringResource(R.string.nfc_card_subtitle),
            color = TextSubtle,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
        Text(
            text = stringResource(R.string.nfc_waiting_hint),
            color = TextSubtle,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
        )
        FallbackButton(
            label = stringResource(R.string.nfc_fallback_ocr),
            onClick = onFallbackToOcr,
            modifier = Modifier.padding(top = 18.dp)
        )
    }
}

@Composable
private fun ReadingPanel() {
    PanelCard {
        NfcGlyph(
            tint = AccentGreen.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        CircularProgressIndicator(
            modifier = Modifier
                .padding(top = 18.dp)
                .size(28.dp)
                .align(Alignment.CenterHorizontally),
            color = AccentGreen,
            strokeWidth = 2.dp
        )
        Text(
            text = stringResource(R.string.nfc_reading_title),
            color = TextBright,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .testTag("txt_nfc_reading")
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

@Composable
private fun StatusPanel(
    title: String,
    message: String,
    primaryLabel: String?,
    onPrimary: (() -> Unit)?,
    onFallbackToOcr: () -> Unit
) {
    PanelCard {
        Text(
            text = title,
            color = WarningAmber,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.testTag("txt_nfc_state")
        )
        Text(
            text = message,
            color = TextSubtle,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 10.dp)
        )
        if (primaryLabel != null && onPrimary != null) {
            Button(
                onClick = onPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp)
                    .heightIn(min = 48.dp)
                    .testTag("btn_open_nfc_settings"),
                shape = ButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGreen,
                    contentColor = DarkText
                )
            ) {
                Text(primaryLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        FallbackButton(
            label = stringResource(R.string.nfc_fallback_ocr),
            onClick = onFallbackToOcr,
            modifier = Modifier.padding(top = 10.dp)
        )
    }
}

@Composable
private fun FailurePanel(
    state: NfcReadState.Failure,
    onRetry: () -> Unit,
    onFallbackToOcr: () -> Unit
) {
    val highlighted = state.failureCount >= 2
    PanelCard {
        Text(
            text = failureMessage(state.reason),
            color = TextBright,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .testTag("txt_nfc_failure")
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
        Button(
            onClick = onRetry,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .heightIn(min = 48.dp)
                .testTag("btn_nfc_retry"),
            shape = ButtonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentGreen,
                contentColor = DarkText
            )
        ) {
            Text(stringResource(R.string.nfc_retry), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        if (highlighted) {
            Button(
                onClick = onFallbackToOcr,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .heightIn(min = 48.dp)
                    .testTag("btn_fallback_ocr"),
                shape = ButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = WarningAmber,
                    contentColor = DarkText
                )
            ) {
                Text(
                    text = stringResource(R.string.nfc_fallback_ocr),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            FallbackButton(
                label = stringResource(R.string.nfc_fallback_ocr),
                onClick = onFallbackToOcr,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}

@Composable
private fun SuccessPanel(card: CardInfo, onCopy: (String) -> Unit, onRetry: () -> Unit) {
    var revealed by remember(card.pan) { mutableStateOf(false) }
    var copiedMessage by remember { mutableStateOf<String?>(null) }
    val copiedText = stringResource(R.string.nfc_copied)
    val copy: (String) -> Unit = { text ->
        onCopy(text)
        copiedMessage = copiedText
    }
    val copyAll = card.panDigits + (card.expiryMmYy?.let { "\n" + it } ?: "")

    PanelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = card.brand.label,
                color = AccentGreen,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .background(AccentGreen.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(R.string.nfc_success_title),
                color = TextSubtle,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Text(
            text = stringResource(R.string.nfc_label_card_number),
            color = TextSubtle,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 20.dp)
        )
        Text(
            text = if (revealed) card.panDigits else card.maskedPan,
            color = TextBright,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
            modifier = Modifier
                .padding(top = 6.dp)
                .testTag("txt_nfc_pan")
        )
        TextButton(
            onClick = { revealed = !revealed },
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
            modifier = Modifier.testTag("btn_nfc_toggle")
        ) {
            Text(
                text = stringResource(
                    if (revealed) R.string.nfc_hide_number else R.string.nfc_show_number
                ),
                color = AccentGreen,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.nfc_label_expiry),
                color = TextSubtle,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = card.expiryMmYy ?: stringResource(R.string.nfc_expiry_unknown),
                color = TextBright,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.testTag("txt_nfc_expiry")
            )
        }

        Button(
            onClick = { copy(copyAll) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 22.dp)
                .heightIn(min = 48.dp)
                .testTag("btn_copy_all"),
            shape = ButtonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentGreen,
                contentColor = DarkText
            )
        ) {
            Text(
                text = stringResource(R.string.nfc_copy_all),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { copy(card.panDigits) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("btn_copy_number"),
                shape = ButtonShape,
                border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.5f))
            ) {
                Text(
                    text = stringResource(R.string.nfc_copy_number),
                    color = AccentGreen,
                    fontSize = 12.sp
                )
            }
            OutlinedButton(
                onClick = {
                    card.expiryMmYy?.let(copy)
                },
                enabled = card.expiry != null,
                modifier = Modifier
                    .weight(1f)
                    .testTag("btn_copy_expiry"),
                shape = ButtonShape,
                border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.5f))
            ) {
                Text(
                    text = stringResource(R.string.nfc_copy_expiry),
                    color = AccentGreen,
                    fontSize = 12.sp
                )
            }
        }

        copiedMessage?.let { message ->
            Text(
                text = message,
                color = AccentGreen,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .padding(top = 14.dp)
                    .testTag("txt_nfc_copied")
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }

        Text(
            text = stringResource(R.string.nfc_privacy_note),
            color = TextSubtle,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 16.dp)
        )
        TextButton(
            onClick = onRetry,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 4.dp)
                .testTag("btn_read_again")
        ) {
            Text(
                text = stringResource(R.string.nfc_read_again),
                color = AccentGreen,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun FallbackButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("btn_fallback_ocr"),
        shape = ButtonShape,
        border = BorderStroke(1.dp, TextSubtle.copy(alpha = 0.45f))
    ) {
        Text(text = label, color = TextSubtle, fontSize = 13.sp)
    }
}

@Composable
private fun PanelCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PanelShape,
        color = PanelBg,
        border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.22f))
    ) {
        Column(modifier = Modifier.padding(20.dp), content = content)
    }
}

/** Decorative contactless glyph; kept static so screen tests always idle. */
@Composable
private fun NfcGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .size(92.dp)
            .clearAndSetSemantics {}
    ) {
        val stroke = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
        val origin = Offset(size.width * 0.16f, size.height / 2f)
        drawCircle(color = tint, radius = 6.dp.toPx(), center = origin)
        for (index in 0..2) {
            val radius = size.minDimension * (0.2f + index * 0.15f)
            drawArc(
                color = tint.copy(alpha = 1f - index * 0.22f),
                startAngle = -55f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(origin.x - radius, origin.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = stroke
            )
        }
    }
}

@Composable
private fun failureMessage(reason: ReadFailure): String = stringResource(
    when (reason) {
        ReadFailure.CARD_LOST -> R.string.nfc_failure_card_lost
        ReadFailure.TIMEOUT -> R.string.nfc_failure_timeout
        ReadFailure.NOT_SUPPORTED -> R.string.nfc_failure_not_supported
        ReadFailure.NO_PAYMENT_APP -> R.string.nfc_failure_no_payment_app
        ReadFailure.RESTRICTED -> R.string.nfc_failure_restricted
        ReadFailure.INVALID_CARD -> R.string.nfc_failure_invalid_card
        ReadFailure.READ_ERROR -> R.string.nfc_failure_read_error
    }
)

@Preview(name = "NFC waiting", showBackground = true, backgroundColor = 0xFF0F1118, widthDp = 400, heightDp = 840)
@Composable
private fun NfcCardWaitingPreview() {
    AircraftTheme {
        NfcCardScreen(
            state = NfcReadState.Waiting,
            onBack = {},
            onRetry = {},
            onOpenNfcSettings = {},
            onFallbackToOcr = {},
            onCopy = {}
        )
    }
}

@Preview(name = "NFC success", showBackground = true, backgroundColor = 0xFF0F1118, widthDp = 400, heightDp = 840)
@Composable
private fun NfcCardSuccessPreview() {
    AircraftTheme {
        NfcCardScreen(
            state = NfcReadState.Success(
                CardInfo(
                    pan = "6222021234567890123",
                    expiry = Expiry(month = 12, year = 2028),
                    brand = CardBrand.UNIONPAY
                )
            ),
            onBack = {},
            onRetry = {},
            onOpenNfcSettings = {},
            onFallbackToOcr = {},
            onCopy = {}
        )
    }
}

@Preview(name = "NFC failure", showBackground = true, backgroundColor = 0xFF0F1118, widthDp = 400, heightDp = 840)
@Composable
private fun NfcCardFailurePreview() {
    AircraftTheme {
        NfcCardScreen(
            state = NfcReadState.Failure(ReadFailure.RESTRICTED, failureCount = 2),
            onBack = {},
            onRetry = {},
            onOpenNfcSettings = {},
            onFallbackToOcr = {},
            onCopy = {}
        )
    }
}
