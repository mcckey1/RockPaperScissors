package com.guitarpractice.app.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Open-string pitches as MIDI notes, indexed from string 6 (thickest) to string 1. */
@Serializable
enum class Tuning(val label: String, private val pitches: List<Int>) {
    @SerialName("standard")
    STANDARD("Standard (E A D G B E)", listOf(40, 45, 50, 55, 59, 64)),

    @SerialName("drop-d")
    DROP_D("Drop D (D A D G B E)", listOf(38, 45, 50, 55, 59, 64)),

    @SerialName("dadgad")
    DADGAD("DADGAD (D A D G A D)", listOf(38, 45, 50, 55, 57, 62)),
    ;

    fun pitch(string: Int, fret: Int) = pitches[6 - string] + fret
}

/** How a note is reached from the one before it on the same string. */
enum class Slur(val code: Char, val symbol: String) {
    HAMMER('h', "h"),
    PULL('p', "p"),
    SLIDE('s', "/"),
    TAP('t', "T"),
}

/** One note in a tab column. [fret] is null for a muted "x". */
data class TabNote(
    val string: Int,
    val fret: Int?,
    val slur: Slur? = null,
    val bend: Boolean = false,
    val vibrato: Boolean = false,
    val palmMute: Boolean = false,
) {
    /** What is printed on the string line. */
    val text: String
        get() = buildString {
            slur?.let { append(it.symbol) }
            append(fret?.toString() ?: "x")
            if (bend) append("b")
            if (vibrato) append("~")
        }
}

/**
 * Tab in a compact text form that can be drawn and played.
 *
 * [notes] holds one token per step, with `|` between bars. A token is `-` (nothing new, let it ring)
 * or notes joined with `+`. A note is `string.fret`, for example `3.7`, with an optional slur in front
 * (`h` hammer-on, `p` pull-off, `s` slide, `t` tap) and options behind (`b` whole-step bend,
 * `~` vibrato, `m` palm mute). A fret of `x` is a dead note.
 */
@Serializable
data class Tab(
    val stepsPerBeat: Int = 2,
    val beatsPerBar: Int = 4,
    val tuning: Tuning = Tuning.STANDARD,
    val notes: String,
) {
    val bars: List<List<List<TabNote>>> by lazy {
        notes.split('|').map { bar -> bar.trim().split(WHITESPACE).map(::parseStep) }
    }

    private fun parseStep(token: String): List<TabNote> =
        if (token == "-") emptyList() else token.split('+').map(::parseNote)

    private fun parseNote(token: String): TabNote {
        val match = requireNotNull(NOTE.matchEntire(token)) { "Bad tab note '$token'" }
        val (slur, string, fret, options) = match.destructured
        return TabNote(
            string = string.toInt(),
            fret = fret.toIntOrNull(),
            slur = slur.firstOrNull()?.let { code -> Slur.entries.first { it.code == code } },
            bend = 'b' in options,
            vibrato = '~' in options,
            palmMute = 'm' in options,
        )
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")
        val NOTE = Regex("([hpst]?)([1-6])\\.(\\d{1,2}|x)([b~m]*)")
    }
}

/**
 * A strumming pattern played over a chord progression, one chord per bar.
 *
 * [pattern] has one character per step: `D` down, `U` up, `B` bass note only, `x` muted strum, `-` rest.
 */
@Serializable
data class Strum(
    val stepsPerBeat: Int = 2,
    val beatsPerBar: Int = 4,
    val pattern: String,
    val progression: List<String>,
)

/** A single string being played, ready for the synthesiser. */
data class Pluck(
    val string: Int,
    val midi: Int,
    val delayMillis: Int = 0,
    val bend: Boolean = false,
    val muted: Boolean = false,
    val dead: Boolean = false,
    val soft: Boolean = false,
)

/** An exercise as a loop of steps the player can click and sound. */
data class Score(val stepsPerBeat: Int, val beatsPerBar: Int, val steps: List<List<Pluck>>) {
    companion object {
        /** A plain metronome bar. */
        fun click(beatsPerBar: Int) = Score(1, beatsPerBar, List(beatsPerBar) { emptyList() })
    }
}

fun Tab.toScore() = Score(
    stepsPerBeat,
    beatsPerBar,
    bars.flatten().map { step ->
        step.map { note ->
            Pluck(
                string = note.string,
                midi = tuning.pitch(note.string, note.fret ?: 0),
                bend = note.bend,
                muted = note.palmMute,
                dead = note.fret == null,
                soft = note.slur == Slur.HAMMER || note.slur == Slur.PULL,
            )
        }
    },
)

fun Strum.toScore() = Score(
    stepsPerBeat,
    beatsPerBar,
    progression.flatMap { name ->
        val sounding = ChordLibrary.get(name).sounding // thickest string first
        pattern.map { stroke ->
            when (stroke) {
                'D' -> strum(sounding, dead = false)
                'U' -> strum(sounding.takeLast(4).reversed(), dead = false).map { it.copy(soft = true) }
                'x' -> strum(sounding.takeLast(4), dead = true)
                'B' -> strum(sounding.take(1), dead = false)
                else -> emptyList()
            }
        }
    },
)

private fun strum(notes: List<Pair<Int, Int>>, dead: Boolean) = notes.mapIndexed { i, (string, fret) ->
    Pluck(string, Tuning.STANDARD.pitch(string, fret), delayMillis = i * 9, dead = dead)
}

fun Exercise.toScore(): Score? = tab?.toScore() ?: strum?.toScore()
