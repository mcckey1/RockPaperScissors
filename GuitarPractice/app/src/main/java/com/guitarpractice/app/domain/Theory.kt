package com.guitarpractice.app.domain

/** Pitch-class arithmetic used to label scales and to check that the written material is right. */
object Theory {
    private val SHARPS = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val FLATS = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

    private val SCALES = mapOf(
        "major" to listOf(0, 2, 4, 5, 7, 9, 11),
        "natural minor" to listOf(0, 2, 3, 5, 7, 8, 10),
        "harmonic minor" to listOf(0, 2, 3, 5, 7, 8, 11),
        "minor pentatonic" to listOf(0, 3, 5, 7, 10),
        "major pentatonic" to listOf(0, 2, 4, 7, 9),
        "Dorian" to listOf(0, 2, 3, 5, 7, 9, 10),
        "Mixolydian" to listOf(0, 2, 4, 5, 7, 9, 10),
    )

    private val CHORDS = mapOf(
        "" to listOf(0, 4, 7),
        "m" to listOf(0, 3, 7),
        "5" to listOf(0, 7),
        "7" to listOf(0, 4, 7, 10),
        "9" to listOf(0, 4, 7, 10, 2),
        "m7" to listOf(0, 3, 7, 10),
        "maj7" to listOf(0, 4, 7, 11),
        "sus2" to listOf(0, 2, 7),
        "sus4" to listOf(0, 5, 7),
        "add9" to listOf(0, 4, 7, 2),
    )

    fun pitchClass(note: String): Int =
        (if ('b' in note) FLATS else SHARPS).indexOf(note).also { require(it >= 0) { "Unknown note '$note'" } }

    /** Pitch classes of a scale such as "A minor pentatonic", root first. */
    fun scale(name: String): List<Int> {
        val root = pitchClass(name.substringBefore(' '))
        val steps = requireNotNull(SCALES[name.substringAfter(' ')]) { "Unknown scale '$name'" }
        return steps.map { (root + it) % 12 }
    }

    fun scaleNotes(name: String): List<String> = scale(name).map { SHARPS[it] }

    /** Pitch classes of a chord such as "Cmaj7", root first. Anything after a space is a voicing label. */
    fun chord(name: String): List<Int> {
        val symbol = name.substringBefore(' ')
        val rootLength = if (symbol.length > 1 && symbol[1] in "#b") 2 else 1
        val root = pitchClass(symbol.take(rootLength))
        val steps = requireNotNull(CHORDS[symbol.drop(rootLength)]) { "Unknown chord '$name'" }
        return steps.map { (root + it) % 12 }
    }
}
