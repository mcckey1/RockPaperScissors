package com.guitarpractice.app

import com.guitarpractice.app.data.ExerciseCatalogue
import com.guitarpractice.app.domain.ChordLibrary
import com.guitarpractice.app.domain.Exercise
import com.guitarpractice.app.domain.Guitar
import com.guitarpractice.app.domain.GuitarChoice
import com.guitarpractice.app.domain.Level
import com.guitarpractice.app.domain.Progress
import com.guitarpractice.app.domain.Skill
import com.guitarpractice.app.domain.Slur
import com.guitarpractice.app.domain.Theory
import com.guitarpractice.app.domain.Tuning
import com.guitarpractice.app.domain.toScore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reads the shipped exercise files. */
val catalogue: ExerciseCatalogue by lazy {
    ExerciseCatalogue(
        File("src/main/assets/exercises").listFiles()!!.sorted()
            .flatMap { ExerciseCatalogue.parse(it.readText()) }.sortedBy { it.level },
    )
}

/** Checks that the teaching material is complete and musically correct. */
class ContentTest {
    private fun forEach(check: (Exercise) -> Unit) = catalogue.all.forEach { exercise ->
        try {
            check(exercise)
        } catch (e: Throwable) {
            throw AssertionError("${exercise.id}: ${e.message}", e)
        }
    }

    @Test
    fun `every exercise is filled in and has a unique id`() {
        assertEquals(catalogue.all.size, catalogue.all.map { it.id }.toSet().size)
        assertEquals(catalogue.all.size, catalogue.all.map { it.title }.toSet().size)
        forEach {
            assertTrue("has steps", it.steps.size >= 3)
            assertTrue("has text", (it.steps + it.title + it.goal + it.tip).none(String::isBlank))
            assertTrue("minutes", it.minutes in 3..15)
            assertTrue("guitars", it.guitars.isNotEmpty())
            it.tempo?.let { tempo ->
                assertTrue("tempo rises", tempo.start < tempo.target)
                assertTrue("metronome covers it", tempo.start >= Progress.MIN_BPM && tempo.target <= Progress.MAX_BPM)
            }
            if (it.strum != null) assertTrue("strumming has a tempo", it.tempo != null)
            assertTrue("one notation only", it.tab == null || it.strum == null)
        }
    }

    @Test
    fun `every level covers every skill on each guitar`() {
        for (level in Level.entries) for (choice in GuitarChoice.entries) for (skill in Skill.entries) {
            val count = catalogue.all.count { it.level == level && it.skill == skill && it.suits(choice) }
            assertTrue("$level $choice $skill has $count", count >= 1)
        }
        for (level in Level.entries) for (guitar in Guitar.entries) {
            val own = catalogue.all.count { it.level == level && it.onlyFor == guitar && it.skill in Skill.core }
            assertTrue("$level has $own core exercises only for $guitar", own >= 3)
        }
    }

    @Test
    fun `tab bars are full and use real frets`() = forEach { exercise ->
        val tab = exercise.tab ?: return@forEach
        tab.bars.forEachIndexed { i, bar ->
            assertEquals("steps in bar ${i + 1}", tab.stepsPerBeat * tab.beatsPerBar, bar.size)
            bar.forEach { step ->
                assertEquals("one note per string", step.size, step.map { it.string }.toSet().size)
                step.forEach { note -> assertTrue("fret ${note.fret}", (note.fret ?: 0) in 0..17) }
            }
        }
    }

    @Test
    fun `slurs join two different frets on one string in the right direction`() = forEach { exercise ->
        val tab = exercise.tab ?: return@forEach
        val steps = tab.bars.flatten()
        // Start one loop early so that slurs across the repeat are checked too.
        val lastFret = mutableMapOf<Int, Int?>()
        repeat(2) { round ->
            steps.flatten().forEach { note ->
                val from = lastFret[note.string]
                if (round == 1 && note.slur != null) {
                    val rises = note.fret!! > from!!
                    when (note.slur) {
                        Slur.HAMMER, Slur.TAP -> assertTrue("hammer from $from to ${note.fret}", rises)
                        Slur.PULL -> assertTrue("pull from $from to ${note.fret}", note.fret < from)
                        Slur.SLIDE -> assertTrue("slide from $from to ${note.fret}", note.fret != from)
                    }
                }
                lastFret[note.string] = note.fret
            }
        }
    }

    @Test
    fun `tab stays inside the scale it teaches`() = forEach { exercise ->
        val scale = exercise.scale?.let(Theory::scale) ?: return@forEach
        val score = exercise.toScore() ?: return@forEach
        val played = score.steps.flatten().filterNot { it.dead }
            .flatMap { listOf(it.midi, it.midi + if (it.bend) 2 else 0) }.map { it % 12 }.toSet()
        assertTrue("plays ${played - scale.toSet()} outside ${exercise.scale}", scale.containsAll(played))
        if (exercise.skill == Skill.SCALES) assertEquals("covers the whole scale", scale.toSet(), played)
    }

    @Test
    fun `strumming patterns fit the bar and swing down on beats, up between them`() = forEach { exercise ->
        val strum = exercise.strum ?: return@forEach
        assertEquals("pattern length", strum.stepsPerBeat * strum.beatsPerBar, strum.pattern.length)
        assertTrue("pattern letters", strum.pattern.all { it in "DUBx-" })
        // Power chords are played with downstrokes throughout.
        if (strum.stepsPerBeat % 2 == 0 && strum.pattern.any { it != 'D' }) {
            strum.pattern.forEachIndexed { i, stroke ->
                if (stroke in "DB") assertEquals("down on step $i", 0, i % 2)
                if (stroke == 'U') assertEquals("up on step $i", 1, i % 2)
            }
        }
        strum.progression.forEach(ChordLibrary::get)
    }

    @Test
    fun `chord shapes exist for every chord mentioned`() = forEach { it.chords.forEach(ChordLibrary::get) }

    @Test
    fun `chord shapes contain the right notes and are playable`() = ChordLibrary.all.forEach { chord ->
        val expected = Theory.chord(chord.name)
        val played = chord.sounding.map { (string, fret) -> Tuning.STANDARD.pitch(string, fret) % 12 }
        assertTrue("${chord.name} has stray notes", expected.containsAll(played))
        // Only the fifth may be left out of a voicing.
        assertTrue("${chord.name} is missing notes", (expected - (expected[0] + 7) % 12).all { it in played })
        assertEquals(chord.name, 6, chord.frets.size)
        assertEquals(chord.name, 6, chord.fingers.size)
        chord.frets.zip(chord.fingers).forEach { (fret, finger) ->
            assertEquals("${chord.name}: a finger on each fretted string only", (fret ?: 0) > 0, finger > 0)
        }
        chord.fingers.indices.filter { chord.fingers[it] > 0 }.groupBy { chord.fingers[it] }.values.forEach { held ->
            assertEquals("${chord.name}: one finger, one fret", 1, held.map { chord.frets[it] }.toSet().size)
        }
        val used = chord.frets.filterNotNull().filter { it > 0 }
        assertTrue("${chord.name} fits its diagram", used.all { it - chord.baseFret in 0..3 })
        val byFret = chord.frets.indices.filter { chord.fingers[it] > 0 }.sortedBy { chord.fingers[it] }
        byFret.zipWithNext { a, b ->
            assertTrue("${chord.name}: fingers cross", chord.frets[a]!! <= chord.frets[b]!!)
        }
    }

    @Test
    fun `melodies are right`() {
        fun melody(id: String) = catalogue[id]!!.toScore()!!.steps.mapNotNull { step -> step.maxOfOrNull { it.midi } }
        // E E F G G F E D C C D E E D D, then the same with C C to finish
        val phrase = listOf(64, 64, 65, 67, 67, 65, 64, 62, 60, 60, 62, 64)
        assertEquals(phrase + listOf(64, 62, 62) + phrase + listOf(62, 60, 60), melody("b-rep-ode-to-joy"))
        // The opening of Greensleeves: A | C D E F E | D B G A B
        assertEquals(listOf(57, 60, 62, 64, 65, 64, 62, 59, 55, 57, 59), melody("i-rep-greensleeves").take(11))
    }
}
