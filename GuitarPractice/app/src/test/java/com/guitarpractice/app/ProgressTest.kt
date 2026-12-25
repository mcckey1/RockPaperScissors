package com.guitarpractice.app

import com.guitarpractice.app.domain.GuitarChoice
import com.guitarpractice.app.domain.Level
import com.guitarpractice.app.domain.PracticeEntry
import com.guitarpractice.app.domain.Progress
import com.guitarpractice.app.domain.Rating
import com.guitarpractice.app.domain.Status
import com.guitarpractice.app.domain.Tempo
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressTest {
    private val monday = LocalDate.of(2027, 1, 4)
    private val scale = catalogue["b-scales-c-major"]!! // target 90
    private val lesson = catalogue["b-know-counting"]!!

    private fun entry(id: String, rating: Rating, bpm: Int? = null, day: LocalDate = monday, minutes: Int = 5) =
        PracticeEntry(0, id, day, day.toEpochDay() * 1000 + (bpm ?: 0), minutes, bpm, rating)

    @Test
    fun `an exercise with a tempo is mastered at the target speed`() {
        fun status(vararg entries: PracticeEntry) = Progress.stats(scale, entries.toList())?.status
        assertNull(status())
        assertEquals(Status.LEARNING, status(entry(scale.id, Rating.NAILED, 70)))
        assertEquals(Status.LEARNING, status(entry(scale.id, Rating.GETTING_THERE, 90)))
        assertEquals(Status.MASTERED, status(entry(scale.id, Rating.NAILED, 90)))
        assertEquals(
            Status.LEARNING,
            status(entry(scale.id, Rating.NAILED, 90), entry(scale.id, Rating.STRUGGLED, 80, monday.plusDays(1))),
        )
    }

    @Test
    fun `a lesson without a tempo is mastered when nailed`() {
        assertEquals(Status.MASTERED, Progress.stats(lesson, listOf(entry(lesson.id, Rating.NAILED)))?.status)
        assertEquals(Status.LEARNING, Progress.stats(lesson, listOf(entry(lesson.id, Rating.GETTING_THERE)))?.status)
    }

    @Test
    fun `suggested speed follows the last attempt`() {
        val tempo = Tempo(60, 100)
        fun next(rating: Rating, bpm: Int) =
            Progress.suggestBpm(tempo, Progress.stats(scale, listOf(entry(scale.id, rating, bpm))))
        assertEquals(60, Progress.suggestBpm(tempo, null))
        assertEquals(76, next(Rating.NAILED, 70))
        assertEquals(72, next(Rating.GETTING_THERE, 70))
        assertEquals(62, next(Rating.STRUGGLED, 70))
        assertEquals(52, next(Rating.STRUGGLED, 60))
        assertEquals(100, next(Rating.NAILED, 98))
        assertEquals(110, next(Rating.NAILED, 110))
        assertEquals(30, next(Rating.STRUGGLED, 33))
    }

    @Test
    fun `streaks skip rest days and forgive today`() {
        val weekdays = DayOfWeek.entries.toSet() - DayOfWeek.SATURDAY - DayOfWeek.SUNDAY
        val everyDay = DayOfWeek.entries.toSet()
        val thursdayToMonday = setOf(monday.minusDays(4), monday.minusDays(3), monday)
        assertEquals(3, Progress.streak(thursdayToMonday, weekdays, monday))
        assertEquals(3, Progress.streak(thursdayToMonday, weekdays, monday.plusDays(1)))
        assertEquals(0, Progress.streak(thursdayToMonday, weekdays, monday.plusDays(2)))
        assertEquals(1, Progress.streak(thursdayToMonday, everyDay, monday))
        assertEquals(1, Progress.streak(setOf(monday.minusDays(1)), weekdays, monday))
        assertEquals(0, Progress.streak(emptySet(), weekdays, monday))
    }

    @Test
    fun `weeks without practice still appear`() {
        val entries = listOf(
            entry(scale.id, Rating.NAILED, day = monday, minutes = 10),
            entry(scale.id, Rating.NAILED, day = monday.minusDays(1), minutes = 7),
            entry(scale.id, Rating.NAILED, day = monday.minusDays(15), minutes = 3),
        )
        val weeks = Progress.minutesByWeek(entries, monday.plusDays(6), 4)
        assertEquals(listOf(3, 0, 7, 10), weeks.map { it.minutes })
        assertEquals(monday, weeks.last().weekStart)
    }

    @Test
    fun `moving up is suggested once most of a level is mastered`() {
        fun suggestion(level: Level, share: Double): Level? {
            val all = catalogue.all.filter { it.level == level && it.suits(GuitarChoice.ACOUSTIC) }
            val stats = Progress.allStats(
                catalogue.all,
                all.take(Math.ceil(all.size * share).toInt()).map { entry(it.id, Rating.NAILED, it.tempo?.target) },
            )
            return Progress.suggestedLevel(level, Progress.bySkill(catalogue.all, stats, level, GuitarChoice.ACOUSTIC))
        }
        assertNull(suggestion(Level.BEGINNER, 0.5))
        assertEquals(Level.IMPROVER, suggestion(Level.BEGINNER, 0.7))
        assertNull(suggestion(Level.ADVANCED, 1.0))
    }
}
