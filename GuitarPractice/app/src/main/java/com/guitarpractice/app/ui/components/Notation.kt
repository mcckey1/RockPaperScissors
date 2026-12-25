package com.guitarpractice.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.guitarpractice.app.domain.Strum
import com.guitarpractice.app.domain.Tab
import com.guitarpractice.app.domain.TabNote

private val LineGap = 15.dp
private val CountHeight = 20.dp
private val TopSpace = 14.dp

/** What to say for a step: "1", "&", "2", "&" and so on. Two beats of three are 6/8, counted one to six. */
internal fun countLabel(step: Int, stepsPerBeat: Int, beatsPerBar: Int): String {
    val part = step % stepsPerBeat
    return when {
        stepsPerBeat == 3 && beatsPerBar == 2 -> "${step + 1}"
        part == 0 -> "${step / stepsPerBeat + 1}"
        stepsPerBeat == 2 -> "&"
        stepsPerBeat == 4 -> listOf("e", "&", "a")[part - 1]
        else -> listOf("&", "a")[part - 1]
    }
}

/** Draws tab over as many rows as the width needs. [activeStep] is highlighted and kept on screen. */
@Composable
fun TabView(tab: Tab, activeStep: Int?, modifier: Modifier = Modifier) {
    val stepsPerBar = tab.stepsPerBeat * tab.beatsPerBar
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val usable = maxWidth - 4.dp
        val barsPerRow = (usable / (24.dp * stepsPerBar)).toInt().coerceIn(1, tab.bars.size)
        val stepWidth = minOf(usable / (stepsPerBar * barsPerRow), 40.dp)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tab.bars.chunked(barsPerRow).forEachIndexed { row, bars ->
                val firstStep = row * barsPerRow * stepsPerBar
                TabRow(
                    tab = tab,
                    bars = bars,
                    firstBar = row * barsPerRow + 1,
                    stepWidth = stepWidth,
                    active = activeStep?.minus(firstStep)?.takeIf { it in 0 until bars.size * stepsPerBar },
                )
            }
        }
    }
}

@Composable
private fun TabRow(tab: Tab, bars: List<List<List<TabNote>>>, firstBar: Int, stepWidth: Dp, active: Int?) {
    val measurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    val number = MaterialTheme.typography.labelLarge.copy(color = colors.onSurface, fontWeight = FontWeight.SemiBold)
    val small = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val background = colors.surfaceContainerLow
    val stepsPerBar = tab.stepsPerBeat * tab.beatsPerBar

    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(active != null) { if (active != null) requester.bringIntoView() }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(TopSpace + LineGap * 5 + 10.dp + CountHeight)
            .bringIntoViewRequester(requester)
            .clearAndSetSemantics { contentDescription = describe(bars, firstBar) },
    ) {
        val step = stepWidth.toPx()
        val left = 2.dp.toPx()
        val width = step * stepsPerBar * bars.size
        fun x(i: Int) = left + (i + 0.5f) * step
        fun y(string: Int) = (TopSpace + LineGap * (string - 1)).toPx()

        if (active != null) {
            drawRoundRect(
                colors.primaryContainer,
                Offset(left + active * step, 0f),
                Size(step, size.height),
                CornerRadius(6.dp.toPx()),
            )
        }
        for (string in 1..6) {
            drawLine(colors.outline, Offset(left, y(string)), Offset(left + width, y(string)), 1.dp.toPx())
        }
        for (bar in 0..bars.size) {
            val barX = left + bar * stepsPerBar * step
            drawLine(colors.outline, Offset(barX, y(1)), Offset(barX, y(6)), 1.5.dp.toPx())
        }
        bars.flatten().forEachIndexed { i, notes ->
            val lit = i == active
            notes.forEach { note ->
                val text = measurer.measure(note.text, number, softWrap = false)
                val centre = Offset(x(i), y(note.string))
                // Clear the string line behind the number.
                drawRect(
                    if (lit) colors.primaryContainer else background,
                    centre - Offset(text.size.width / 2f + 1.dp.toPx(), text.size.height / 2f),
                    Size(text.size.width + 2.dp.toPx(), text.size.height.toFloat()),
                )
                centredText(
                    measurer,
                    note.text,
                    centre,
                    if (lit) number.copy(color = colors.onPrimaryContainer) else number,
                )
            }
            if (notes.any { it.palmMute }) centredText(measurer, "PM", Offset(x(i), 4.dp.toPx()), small.copy(fontSize = small.fontSize * 0.8f))
            centredText(
                measurer,
                countLabel(i % stepsPerBar, tab.stepsPerBeat, tab.beatsPerBar),
                Offset(x(i), size.height - CountHeight.toPx() / 2),
                if (lit) small.copy(color = colors.onPrimaryContainer, fontWeight = FontWeight.Bold) else small,
            )
        }
    }
}

private fun describe(bars: List<List<List<TabNote>>>, firstBar: Int) = bars.mapIndexed { i, bar ->
    "Bar ${firstBar + i}: " + bar.filter { it.isNotEmpty() }.joinToString(", ") { step ->
        step.joinToString(" with ") { "string ${it.string} ${it.fret?.let { fret -> "fret $fret" } ?: "muted"}" }
    }
}.joinToString(". ")

/** A strumming pattern as arrows, with the chords it is played over. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StrumView(strum: Strum, activeStep: Int?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.labelMedium.copy(color = colors.onSurfaceVariant)
    val steps = strum.pattern.length
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stepWidth = minOf(maxWidth / steps, 44.dp)
            Canvas(
                Modifier.fillMaxWidth().height(76.dp).clearAndSetSemantics {
                    contentDescription = "Strumming pattern: " + strum.pattern.mapIndexed { i, stroke ->
                        countLabel(i, strum.stepsPerBeat, strum.beatsPerBar) + " " + strokeName(stroke)
                    }.joinToString(", ")
                },
            ) {
                val step = stepWidth.toPx()
                strum.pattern.forEachIndexed { i, stroke ->
                    val lit = activeStep != null && activeStep % steps == i
                    if (lit) {
                        drawRoundRect(
                            colors.primaryContainer, Offset(i * step, 0f), Size(step, size.height),
                            CornerRadius(6.dp.toPx()),
                        )
                    }
                    val ink = if (lit) colors.onPrimaryContainer else colors.onSurface
                    drawStroke(stroke, (i + 0.5f) * step, minOf(step * 0.28f, 7.dp.toPx()), ink, colors.outline)
                    centredText(
                        measurer,
                        countLabel(i, strum.stepsPerBeat, strum.beatsPerBar),
                        Offset((i + 0.5f) * step, 64.dp.toPx()),
                        if (lit) small.copy(color = ink, fontWeight = FontWeight.Bold) else small,
                    )
                }
            }
        }
        if (strum.progression.size > 1) {
            val activeBar = activeStep?.div(steps)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                strum.progression.forEachIndexed { i, chord ->
                    val lit = i == activeBar
                    Text(
                        chord,
                        Modifier
                            .background(
                                if (lit) colors.primaryContainer else colors.surfaceContainer,
                                RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        color = if (lit) colors.onPrimaryContainer else colors.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            Text(
                "One chord per bar, then repeat.",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun strokeName(stroke: Char) = when (stroke) {
    'D' -> "down"
    'U' -> "up"
    'B' -> "bass note"
    'x' -> "muted"
    else -> "rest"
}

private fun DrawScope.drawStroke(stroke: Char, x: Float, head: Float, ink: Color, faint: Color) {
    val thickness = 2.5.dp.toPx()
    val top = 10.dp.toPx()
    val bottom = 46.dp.toPx()
    fun line(from: Offset, to: Offset) = drawLine(ink, from, to, thickness, StrokeCap.Round)
    when (stroke) {
        'D' -> {
            line(Offset(x, top), Offset(x, bottom))
            line(Offset(x - head, bottom - head), Offset(x, bottom))
            line(Offset(x + head, bottom - head), Offset(x, bottom))
        }
        'U' -> {
            line(Offset(x, top), Offset(x, bottom))
            line(Offset(x - head, top + head), Offset(x, top))
            line(Offset(x + head, top + head), Offset(x, top))
        }
        'x' -> {
            val middle = (top + bottom) / 2
            line(Offset(x - head, middle - head), Offset(x + head, middle + head))
            line(Offset(x - head, middle + head), Offset(x + head, middle - head))
        }
        'B' -> drawCircle(ink, head * 0.9f, Offset(x, bottom - head))
        else -> drawCircle(faint, 1.5.dp.toPx(), Offset(x, (top + bottom) / 2))
    }
}
