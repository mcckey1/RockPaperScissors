package com.guitarpractice.app.audio

import com.guitarpractice.app.domain.Pluck
import com.guitarpractice.app.domain.Score
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Turns a looping [Score] into audio one sample at a time, so the click can't drift.
 *
 * Has no Android dependencies. [bpm], [clickOn] and [notesOn] may be changed from another thread while
 * [render] runs; a tempo change takes effect from the next step.
 */
class StepSequencer(private val sampleRate: Int, val score: Score, bpm: Int) {
    @Volatile var bpm: Int = bpm
    @Volatile var clickOn: Boolean = true
    @Volatile var notesOn: Boolean = false

    private val strings = Array(6) { PluckedString(sampleRate) }
    private val pending = ArrayList<Pair<Double, Pluck>>()
    private val click = Click(sampleRate)

    private var frame = 0L
    private var nextStepAt = 0.0
    private var nextStep = 0

    /** Fills [out] and calls [onStep] with the step index and the frame at which each new step begins. */
    fun render(out: FloatArray, onStep: (step: Int, frame: Long) -> Unit = { _, _ -> }) {
        for (i in out.indices) {
            if (frame >= nextStepAt) startStep(onStep)
            startPendingPlucks()
            var sample = click.next()
            for (string in strings) sample += string.next()
            // Gentle limiting: loud chords round off instead of crackling.
            out[i] = sample / (1f + kotlin.math.abs(sample))
            frame++
        }
    }

    private fun startStep(onStep: (Int, Long) -> Unit) {
        val step = nextStep
        onStep(step, frame)
        if (clickOn && step % score.stepsPerBeat == 0) {
            click.start(accent = step / score.stepsPerBeat % score.beatsPerBar == 0)
        }
        if (notesOn) {
            score.steps[step].forEach { pending += nextStepAt + it.delayMillis * sampleRate / 1000.0 to it }
        }
        nextStepAt += sampleRate * 60.0 / (bpm * score.stepsPerBeat)
        nextStep = (step + 1) % score.steps.size
    }

    private fun startPendingPlucks() {
        if (pending.isEmpty()) return
        val due = pending.iterator()
        while (due.hasNext()) {
            val (at, pluck) = due.next()
            if (frame >= at) {
                strings[pluck.string - 1].pluck(pluck)
                due.remove()
            }
        }
    }
}

private class Click(private val sampleRate: Int) {
    private var age = Int.MAX_VALUE
    private var frequency = 0.0
    private var level = 0f

    fun start(accent: Boolean) {
        age = 0
        frequency = if (accent) 1760.0 else 1175.0
        level = if (accent) 0.9f else 0.55f
    }

    fun next(): Float {
        if (age >= sampleRate / 20) return 0f
        val t = age++.toDouble() / sampleRate
        return (level * exp(-t * 90) * sin(2 * PI * frequency * t)).toFloat()
    }
}

/** A Karplus-Strong string: a burst of noise circulating in a filtered loop as long as one wave. */
private class PluckedString(private val sampleRate: Int) {
    private val buffer = FloatArray(sampleRate / 50)
    private val noise = Random(7)
    private var write = 0
    private var previous = 0f
    private var decay = 0f
    private var period = 0.0
    private var glide = 1.0
    private var glideUntil = 0.0
    private var sounding = false

    fun pluck(note: Pluck) {
        val frequency = 440.0 * 2.0.pow((note.midi - 69) / 12.0)
        period = sampleRate / frequency
        glideUntil = if (note.bend) period / WHOLE_STEP else period
        glide = if (note.bend) WHOLE_STEP.pow(-1.0 / (sampleRate * BEND_SECONDS)) else 1.0

        // Lose 60 dB in this many seconds; thin strings die away sooner than thick ones.
        val seconds = when {
            note.dead -> 0.05
            note.muted -> 0.35
            else -> (5.0 - (note.midi - 40) * 0.07).coerceAtLeast(1.5)
        }
        decay = 10.0.pow(-3 / (frequency * seconds)).toFloat()

        val level = if (note.soft) 0.28f else 0.42f
        val brightness = if (note.muted || note.dead) 0.25f else 0.6f
        var smooth = 0f
        for (i in 0..period.toInt() + 1) {
            smooth += brightness * ((noise.nextFloat() * 2 - 1) * level - smooth)
            buffer[Math.floorMod(write - 1 - i, buffer.size)] = smooth
        }
        previous = 0f
        sounding = true
    }

    fun next(): Float {
        if (!sounding) return 0f
        if (period > glideUntil) period = maxOf(period * glide, glideUntil)
        // The averaging filter below delays the loop by half a sample.
        val position = write - (period - 0.5)
        val whole = kotlin.math.floor(position)
        val fraction = (position - whole).toFloat()
        val index = Math.floorMod(whole.toInt(), buffer.size)
        val current = buffer[index] * (1 - fraction) + buffer[(index + 1) % buffer.size] * fraction
        val out = decay * 0.5f * (current + previous)
        previous = current
        buffer[write] = out
        write = (write + 1) % buffer.size
        return out
    }

    private companion object {
        val WHOLE_STEP = 2.0.pow(2 / 12.0)
        const val BEND_SECONDS = 0.18
    }
}
