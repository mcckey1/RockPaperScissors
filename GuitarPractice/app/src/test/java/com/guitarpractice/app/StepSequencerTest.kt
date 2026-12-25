package com.guitarpractice.app

import com.guitarpractice.app.audio.StepSequencer
import com.guitarpractice.app.domain.Pluck
import com.guitarpractice.app.domain.Score
import com.guitarpractice.app.domain.toScore
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RATE = 44_100

class StepSequencerTest {
    private fun note(pluck: Pluck) = StepSequencer(RATE, Score(1, 1, listOf(listOf(pluck))), 40).apply {
        clickOn = false
        notesOn = true
    }

    /** Pitch of a stretch of audio, by finding the delay at which it best matches itself. */
    private fun frequency(audio: FloatArray, from: Int, expected: Double): Double {
        val window = 6000
        fun likeness(lag: Int): Double {
            var sum = 0.0
            for (i in from until from + window) sum += audio[i] * audio[i + lag]
            return sum
        }
        val guess = RATE / expected
        val best = ((guess * 0.85).toInt()..(guess * 1.15).toInt() + 1).maxBy(::likeness)
        val (a, b, c) = listOf(likeness(best - 1), likeness(best), likeness(best + 1))
        return RATE / (best + 0.5 * (a - c) / (a - 2 * b + c))
    }

    private fun cents(actual: Double, expected: Double) = abs(1200 * log2(actual / expected))

    @Test
    fun `notes are in tune over the whole neck`() {
        for (midi in 38..79) {
            val expected = 440 * 2.0.pow((midi - 69) / 12.0)
            val audio = FloatArray(RATE / 2).also { note(Pluck(1, midi)).render(it) }
            val error = cents(frequency(audio, 4000, expected), expected)
            assertTrue("midi $midi is $error cents out", error < 6)
        }
    }

    @Test
    fun `a bend rises a whole step`() {
        val expected = 440 * 2.0.pow((64 - 69) / 12.0)
        val audio = FloatArray(RATE).also { note(Pluck(3, 62, bend = true)).render(it) }
        assertTrue(cents(frequency(audio, RATE / 2, expected), expected) < 8)
    }

    @Test
    fun `steps are evenly spaced and never drift`() {
        val sequencer = StepSequencer(RATE, Score.click(4), 97)
        val starts = mutableListOf<Long>()
        val chunk = FloatArray(512)
        while (starts.size < 200) sequencer.render(chunk) { _, frame -> starts += frame }
        starts.forEachIndexed { i, frame -> assertTrue(abs(frame - i * RATE * 60.0 / 97) <= 1.0) }
    }

    @Test
    fun `clicks accent the first beat and leave the gaps silent`() {
        val sequencer = StepSequencer(RATE, Score.click(4), 60)
        val audio = FloatArray(RATE * 4).also { sequencer.render(it) }
        fun peak(beat: Int) = (beat * RATE until beat * RATE + 2000).maxOf { abs(audio[it]) }
        assertTrue(peak(0) > peak(1) * 1.2)
        assertEquals(peak(1), peak(2), 0.01f)
        assertEquals(0f, (RATE / 2 until RATE - 10).maxOf { abs(audio[it]) }, 0f)
    }

    @Test
    fun `a new tempo takes over from the next step`() {
        val sequencer = StepSequencer(RATE, Score.click(4), 60)
        val starts = mutableListOf<Long>()
        sequencer.render(FloatArray(100)) { _, frame -> starts += frame }
        sequencer.bpm = 120
        sequencer.render(FloatArray(RATE * 2)) { _, frame -> starts += frame }
        assertEquals(listOf(0L, 44_100L, 66_150L), starts.take(3))
    }

    @Test
    fun `every exercise renders without clipping or going silent`() {
        catalogue.all.forEach { exercise ->
            val score = exercise.toScore() ?: return@forEach
            val sequencer = StepSequencer(RATE, score, exercise.tempo?.target ?: 60).apply { notesOn = true }
            val audio = FloatArray(RATE * 3).also { sequencer.render(it) }
            val peak = audio.maxOf { abs(it) }
            assertTrue("${exercise.id} peaks at $peak", peak in 0.1f..0.95f && audio.none { it.isNaN() })
        }
    }
}
