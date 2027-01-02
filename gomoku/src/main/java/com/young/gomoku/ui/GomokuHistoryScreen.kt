package com.young.gomoku.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.young.foundation.R as FoundationR
import com.young.foundation.ui.theme.AccentGreen
import com.young.foundation.ui.theme.BackgroundDark
import com.young.foundation.ui.theme.DangerRed
import com.young.foundation.ui.theme.HeaderBackground
import com.young.foundation.ui.theme.NeonDivider
import com.young.foundation.ui.theme.TextBright
import com.young.foundation.ui.theme.TextSubtle
import com.young.gomoku.R
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.Stone
import com.young.gomoku.game.GOMOKU_MAX_RECORDS
import com.young.gomoku.game.GomokuRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GomokuHistoryScreen(
    records: List<GomokuRecord>,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val visible = remember(records) { records.takeLast(GOMOKU_MAX_RECORDS).reversed() }
    val formatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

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
                        .testTag("btn_history_back")
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_gomoku_back),
                        contentDescription = stringResource(FoundationR.string.gomoku_back),
                        tint = AccentGreen
                    )
                }
                Text(
                    text = stringResource(FoundationR.string.gomoku_records_title),
                    modifier = Modifier.align(Alignment.Center),
                    color = AccentGreen,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = Mono,
                    letterSpacing = 0.25.sp
                )
            }
            NeonDivider()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .maxContentWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(FoundationR.string.gomoku_history_summary, GOMOKU_MAX_RECORDS),
                    color = TextSubtle,
                    fontSize = 11.sp,
                    fontFamily = Mono
                )
                if (visible.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row {
                            StoneIcon(stone = Stone.BLACK)
                            Spacer(modifier = Modifier.width(10.dp))
                            StoneIcon(stone = Stone.WHITE)
                        }
                        Text(
                            text = stringResource(FoundationR.string.gomoku_records_empty),
                            color = TextSubtle,
                            fontSize = 12.sp,
                            fontFamily = Mono,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 16.dp)
                        )
                    }
                } else {
                    visible.forEach { record ->
                        HistoryRow(record = record, formatter = formatter)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(record: GomokuRecord, formatter: SimpleDateFormat) {
    val delta = record.pointsDelta
    val deltaText = if (delta >= 0) "+$delta" else delta.toString()
    val humanWon = (record.result == GameResult.BLACK_WIN && record.humanStone == Stone.BLACK) ||
        (record.result == GameResult.WHITE_WIN && record.humanStone == Stone.WHITE)
    val outcomeColor = when {
        record.result == GameResult.DRAW -> TextSubtle
        humanWon -> AccentGreen
        else -> DangerRed
    }
    val stoneLabel = stringResource(
        if (record.humanStone == Stone.BLACK) {
            FoundationR.string.gomoku_color_black
        } else {
            FoundationR.string.gomoku_color_white
        }
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(TileBg, RoundedCornerShape(12.dp))
            .border(1.dp, TileBorder, RoundedCornerShape(12.dp))
            .testTag("history_row_${record.timestampMs}")
    ) {
        // Outcome accent bar: win green, loss red, draw neutral.
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(outcomeColor)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = stringResource(
                    FoundationR.string.gomoku_record_summary,
                    outcomeLabel(record.result, record.humanStone),
                    difficultyLabel(record.difficulty),
                    deltaText
                ),
                color = outcomeColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Mono
            )
            Text(
                text = stringResource(
                    FoundationR.string.gomoku_history_detail,
                    ruleLabel(record.ruleProfile),
                    stoneLabel,
                    record.moveCount,
                    record.undoCount
                ),
                color = TextBright,
                fontSize = 11.sp,
                fontFamily = Mono,
                modifier = Modifier.padding(top = 5.dp)
            )
            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        FoundationR.string.gomoku_duration_format,
                        formatDuration(record.durationMs)
                    ),
                    color = TextSubtle,
                    fontSize = 10.sp,
                    fontFamily = Mono
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatter.format(Date(record.timestampMs)),
                    color = TextSubtle,
                    fontSize = 10.sp,
                    fontFamily = Mono
                )
            }
        }
    }
}
