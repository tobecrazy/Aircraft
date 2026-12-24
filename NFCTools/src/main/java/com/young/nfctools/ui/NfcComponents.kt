package com.young.nfctools.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.young.foundation.ui.theme.AccentGreen
import com.young.foundation.ui.theme.PanelBg

/** Shared frame for the card and tag screens' content panels. */
@Composable
internal fun PanelCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = PanelBg,
        border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.22f))
    ) {
        Column(modifier = Modifier.padding(20.dp), content = content)
    }
}

/** Decorative contactless glyph; kept static so screen tests always idle. */
@Composable
internal fun NfcGlyph(tint: Color, modifier: Modifier = Modifier) {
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
