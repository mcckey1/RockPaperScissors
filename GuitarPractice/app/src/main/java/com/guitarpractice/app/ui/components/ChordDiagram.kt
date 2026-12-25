package com.guitarpractice.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.guitarpractice.app.domain.Chord

/** A chord box: thickest string on the left, nut at the top. */
@Composable
fun ChordDiagram(chord: Chord, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.outline
    val dot = MaterialTheme.colorScheme.primary
    val label = MaterialTheme.typography.labelSmall
    Column(
        modifier.width(104.dp).clearAndSetSemantics { contentDescription = chord.spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(chord.name, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Canvas(Modifier.size(104.dp, 116.dp)) {
            val left = 22.dp.toPx()
            val top = 20.dp.toPx()
            val across = (size.width - left - 10.dp.toPx()) / 5
            val down = (size.height - top - 6.dp.toPx()) / Chord.DIAGRAM_FRETS
            fun x(index: Int) = left + index * across
            fun y(fret: Int) = top + (fret - chord.baseFret + 0.5f) * down

            for (i in 0..5) drawLine(faint, Offset(x(i), top), Offset(x(i), top + down * Chord.DIAGRAM_FRETS), 1.dp.toPx())
            for (i in 0..Chord.DIAGRAM_FRETS) {
                val nut = i == 0 && chord.baseFret == 1
                drawLine(
                    if (nut) ink else faint,
                    Offset(x(0), top + i * down),
                    Offset(x(5), top + i * down),
                    if (nut) 4.dp.toPx() else 1.dp.toPx(),
                )
            }
            if (chord.baseFret > 1) {
                centredText(measurer, "${chord.baseFret}", Offset(8.dp.toPx(), y(chord.baseFret)), label.copy(ink))
            }

            val radius = 7.5.dp.toPx()
            chord.barres.values.forEach { (fret, strings) ->
                drawRoundRect(
                    dot,
                    Offset(x(strings.first) - radius, y(fret) - radius),
                    Size(x(strings.last) - x(strings.first) + 2 * radius, 2 * radius),
                    CornerRadius(radius),
                )
            }
            chord.frets.forEachIndexed { i, fret ->
                when (fret) {
                    null -> {
                        val r = 3.5.dp.toPx()
                        val centre = Offset(x(i), 9.dp.toPx())
                        drawLine(ink, centre + Offset(-r, -r), centre + Offset(r, r), 1.5.dp.toPx())
                        drawLine(ink, centre + Offset(-r, r), centre + Offset(r, -r), 1.5.dp.toPx())
                    }
                    0 -> drawCircle(ink, 4.dp.toPx(), Offset(x(i), 9.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                    else -> drawCircle(dot, radius, Offset(x(i), y(fret)))
                }
            }
        }
        // Finger numbers go under the box, where they stay readable at any size.
        Canvas(Modifier.size(104.dp, 16.dp)) {
            val left = 22.dp.toPx()
            val across = (size.width - left - 10.dp.toPx()) / 5
            chord.fingers.forEachIndexed { i, finger ->
                if (finger > 0) {
                    centredText(
                        measurer,
                        "$finger",
                        Offset(left + i * across, size.height / 2),
                        label.copy(ink, fontWeight = FontWeight.Medium),
                    )
                }
            }
        }
    }
}

internal fun DrawScope.centredText(measurer: TextMeasurer, text: String, centre: Offset, style: TextStyle) {
    val layout = measurer.measure(text, style, softWrap = false)
    drawText(layout, topLeft = centre - Offset(layout.size.width / 2f, layout.size.height / 2f))
}
