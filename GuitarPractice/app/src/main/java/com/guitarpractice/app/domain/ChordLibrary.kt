package com.guitarpractice.app.domain

/** A chord box. Lists run from string 6 (thickest) to string 1. A null fret means "don't play". */
data class Chord(val name: String, val frets: List<Int?>, val fingers: List<Int>) {
    /** (string, fret) for every string that sounds, thickest first. */
    val sounding: List<Pair<Int, Int>> = frets.mapIndexedNotNull { i, fret -> fret?.let { 6 - i to it } }

    /** The fret the diagram starts at: 1 for open-position shapes, otherwise the lowest one used. */
    val baseFret: Int = frets.filterNotNull().filter { it > 0 }.let { used ->
        if (used.isEmpty() || used.max() <= DIAGRAM_FRETS) 1 else used.min()
    }

    /** Fingers that hold down more than one string: finger to (fret, first and last index into [frets]). */
    val barres: Map<Int, Pair<Int, IntRange>> = (1..4).mapNotNull { finger ->
        val held = fingers.indices.filter { fingers[it] == finger }
        if (held.size < 2) null else finger to (frets[held.first()]!! to held.first()..held.last())
    }.toMap()

    /** Read out by screen readers in place of the picture. */
    val spoken: String
        get() = "$name chord. " + frets.mapIndexed { i, fret ->
            "String ${6 - i} " + when (fret) {
                null -> "not played"
                0 -> "open"
                else -> "fret $fret finger ${fingers[i]}"
            }
        }.joinToString(", ")

    companion object {
        const val DIAGRAM_FRETS = 4
    }
}

object ChordLibrary {
    private val chords: Map<String, Chord> = listOf(
        // Open chords
        chord("C", "x32010", "032010"),
        chord("A", "x02220", "001230"),
        chord("G", "320003", "210003"),
        chord("E", "022100", "023100"),
        chord("D", "xx0232", "000132"),
        chord("Am", "x02210", "002310"),
        chord("Em", "022000", "023000"),
        chord("Dm", "xx0231", "000231"),
        chord("Fmaj7", "xx3210", "003210"),
        chord("F (small)", "xx3211", "003211"),
        chord("G7", "320001", "320001"),
        chord("C7", "x32310", "032410"),
        chord("D7", "xx0212", "000213"),
        chord("A7", "x02020", "002030"),
        chord("E7", "020100", "020100"),
        chord("B7", "x21202", "021304"),
        chord("Dsus2", "xx0230", "000130"),
        chord("Dsus4", "xx0233", "000134"),
        chord("Cadd9", "x32033", "021034"),
        chord("G (anchored)", "320033", "210034"),
        chord("Em7", "022033", "012034"),
        // Power chords
        chord("E5", "022xxx", "012000"),
        chord("A5", "x022xx", "001200"),
        chord("D5", "xx023x", "000130"),
        chord("G5", "355xxx", "134000"),
        chord("C5", "x355xx", "013400"),
        // Barre and movable chords
        chord("F", "133211", "134211"),
        chord("Fm", "133111", "134111"),
        chord("B", "x24442", "013331"),
        chord("Bm", "x24432", "013421"),
        chord("F7", "131211", "131211"),
        chord("Am7", "5x555x", "203330"),
        chord("D9", "x54555", "021333"),
        chord("E9", "x76777", "021333"),
        chord("Gmaj7", "3x443x", "203410"),
        chord("Dm7", "x57565", "013121"),
        chord("G7 (barre)", "353433", "131211"),
        chord("Cmaj7", "x35453", "013241"),
        // Three-string triads
        chord("C (triad)", "xxx553", "000231"),
        chord("F (triad)", "xxx565", "000121"),
        chord("G (triad)", "xxx787", "000121"),
        // Drop-2 inversions
        chord("Cmaj7 (3rd in bass)", "xx2413", "002413"),
        chord("Cmaj7 (5th in bass)", "xx5557", "001113"),
        chord("Cmaj7 (7th in bass)", "xx9988", "002311"),
        chord("Cmaj7 (root in bass)", "x x 10 12 12 12", "001333"),
    ).associateBy { it.name }

    val all: Collection<Chord> get() = chords.values

    fun get(name: String): Chord = requireNotNull(chords[name]) { "No chord shape for '$name'" }

    private fun chord(name: String, frets: String, fingers: String): Chord {
        val parts = if (' ' in frets) frets.split(' ') else frets.map(Char::toString)
        return Chord(name, parts.map { it.toIntOrNull() }, fingers.map(Char::digitToInt))
    }
}
