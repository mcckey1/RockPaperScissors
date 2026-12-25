package com.guitarpractice.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.guitarpractice.app.domain.WeekMinutes
import com.guitarpractice.app.ui.theme.LocalChartColor
import java.time.format.DateTimeFormatter

private val DayMonth = DateTimeFormatter.ofPattern("d MMM")

/** Columns of minutes per week. Tapping a column shows its value in the heading. */
@Composable
fun WeeklyMinutesChart(weeks: List<WeekMinutes>, modifier: Modifier = Modifier) {
    var selected by rememberSaveable(weeks.size) { mutableIntStateOf(weeks.lastIndex) }
    val most = weeks.maxOf { it.minutes }.coerceAtLeast(1)
    val bar = LocalChartColor.current
    val chosen = weeks[selected]
    Column(modifier.fillMaxWidth()) {
        Text(formatMinutes(chosen.minutes), style = MaterialTheme.typography.headlineSmall)
        Text(
            if (selected == weeks.lastIndex) "This week" else "Week of ${chosen.weekStart.format(DayMonth)}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(Modifier.fillMaxWidth().height(120.dp)) {
            weeks.forEachIndexed { i, week ->
                val name = "Week of ${week.weekStart.format(DayMonth)}: ${formatMinutes(week.minutes)}"
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, indication = null) { selected = i }
                        .semantics {
                            contentDescription = name
                            this.selected = i == selected
                        },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (week.minutes > 0) {
                        Box(
                            Modifier.width(24.dp)
                                .fillMaxHeight((week.minutes.toFloat() / most * 0.9f).coerceAtLeast(0.03f))
                                .background(
                                    if (i == selected) bar else bar.copy(alpha = 0.45f),
                                    RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                ),
                        )
                    }
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            weeks.forEachIndexed { i, week ->
                Text(
                    // Every other label, counting back from the present, so that they never touch.
                    if ((weeks.lastIndex - i) % 2 == 0) week.weekStart.format(DayMonth) else "",
                    Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

/** How far along something is, as a bar on a pale track of the same colour. */
@Composable
fun Meter(label: String, done: Int, total: Int, modifier: Modifier = Modifier) {
    val fill = LocalChartColor.current
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$label: $done of $total mastered" },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(
                "$done of $total",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(fill.copy(alpha = 0.18f))) {
            if (total > 0 && done > 0) {
                Box(Modifier.fillMaxWidth(done.toFloat() / total).fillMaxHeight().background(fill, CircleShape))
            }
        }
    }
}

/** Speeds reached over time against the target. The numbers that matter are written underneath by the caller. */
@Composable
fun TempoChart(speeds: List<Int>, target: Int, modifier: Modifier = Modifier) {
    val line = LocalChartColor.current
    val reference = MaterialTheme.colorScheme.onSurfaceVariant
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val low = minOf(speeds.min(), target) - 5
    val high = maxOf(speeds.max(), target) + 5
    Canvas(
        modifier.fillMaxWidth().height(88.dp).clearAndSetSemantics {
            contentDescription = "Speeds practised, oldest first: ${speeds.joinToString()}. Target $target beats per minute."
        },
    ) {
        val inset = 8.dp.toPx()
        fun point(i: Int) = Offset(
            inset + (size.width - 2 * inset) * i / (speeds.size - 1).coerceAtLeast(1),
            size.height * (1 - (speeds[i] - low).toFloat() / (high - low)),
        )
        val targetY = size.height * (1 - (target - low).toFloat() / (high - low))
        drawLine(
            reference, Offset(0f, targetY), Offset(size.width, targetY), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        )
        for (i in 1..speeds.lastIndex) drawLine(line, point(i - 1), point(i), 2.dp.toPx(), StrokeCap.Round)
        drawCircle(surface, 7.dp.toPx(), point(speeds.lastIndex))
        drawCircle(line, 5.dp.toPx(), point(speeds.lastIndex))
    }
}
