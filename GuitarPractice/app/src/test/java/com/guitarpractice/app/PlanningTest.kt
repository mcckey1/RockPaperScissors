package com.guitarpractice.app

import com.guitarpractice.app.domain.ExerciseStats
import com.guitarpractice.app.domain.Guitar
import com.guitarpractice.app.domain.GuitarChoice
import com.guitarpractice.app.domain.Level
import com.guitarpractice.app.domain.Plan
import com.guitarpractice.app.domain.PlanGenerator
import com.guitarpractice.app.domain.Rating
import com.guitarpractice.app.domain.Schedule
import com.guitarpractice.app.domain.Settings
import com.guitarpractice.app.domain.Skill
import com.guitarpractice.app.domain.Status
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val MONDAY = LocalDate.of(2027, 1, 4)

class PlanGeneratorTest {
    private fun exercises(plan: List<com.guitarpractice.app.domain.PlanItem>) =
        plan.map { catalogue[it.exerciseId]!! }

    private fun stats(status: Status, rating: Rating, day: LocalDate = MONDAY.minusDays(1)) =
        ExerciseStats(status, 1, day, rating, null, null)

    @Test
    fun `every combination of settings gives a sensible plan`() {
        for (choice in GuitarChoice.entries) for (level in Level.entries) {
            for (minutes in Settings.SESSION_MINUTES) for (period in listOf(1, 7)) {
                val settings = Settings(guitar = choice, level = level, sessionMinutes = minutes, periodDays = period)
                val plan = PlanGenerator(catalogue.all, Random(minutes)).generate(settings, emptyMap(), MONDAY)
                val chosen = exercises(plan)
                val label = "$choice $level $minutes min every $period: ${plan.map { it.exerciseId }}"
                assertEquals(label, minutes, plan.sumOf { it.minutes })
                assertTrue(label, plan.all { it.minutes >= 2 })
                assertEquals(label, plan.size, plan.map { it.exerciseId }.toSet().size)
                assertTrue(label, chosen.all { it.suits(choice) && it.level == level })
                assertTrue(label, chosen.any { it.skill == Skill.KNOWLEDGE })
                assertTrue(label, chosen.any { it.skill in Skill.core })
                if (minutes >= 15) assertEquals(label, Skill.WARMUP, chosen.first().skill)
                if (minutes >= 20) assertEquals(label, Skill.REPERTOIRE, chosen.last().skill)
            }
        }
    }

    @Test
    fun `a plan for both guitars has something specific to each`() {
        for (level in Level.entries) for (seed in 1..50) {
            val settings = Settings(guitar = GuitarChoice.BOTH, level = level, sessionMinutes = 20)
            val chosen = exercises(PlanGenerator(catalogue.all, Random(seed)).generate(settings, emptyMap(), MONDAY))
            assertEquals("$level seed $seed: ${chosen.map { it.id }}", Guitar.entries.toSet(),
                chosen.mapNotNull { it.onlyFor }.toSet())
        }
    }

    @Test
    fun `unfinished exercises come back more often than mastered ones`() {
        val rhythm = catalogue.all.filter {
            it.level == Level.BEGINNER && it.skill == Skill.RHYTHM && it.suits(GuitarChoice.ELECTRIC)
        }
        val struggled = rhythm.first().id
        val stats = rhythm.associate {
            it.id to if (it.id == struggled) stats(Status.LEARNING, Rating.STRUGGLED) else stats(Status.MASTERED, Rating.NAILED)
        }
        val settings = Settings(guitar = GuitarChoice.ELECTRIC, sessionMinutes = 60)
        val picks = (1..200).flatMap { seed ->
            PlanGenerator(catalogue.all, Random(seed)).generate(settings, stats, MONDAY).map { it.exerciseId }
        }.groupingBy { it }.eachCount()
        val others = rhythm.drop(1).maxOf { picks[it.id] ?: 0 }
        assertTrue("$struggled ${picks[struggled]} vs $others", picks[struggled]!! > others * 3)
    }

    @Test
    fun `everything mastered still gives a full plan`() {
        val stats = catalogue.all.associate { it.id to stats(Status.MASTERED, Rating.NAILED) }
        val plan = PlanGenerator(catalogue.all, Random(1))
            .generate(Settings(level = Level.ADVANCED, sessionMinutes = 45), stats, MONDAY)
        assertEquals(8, plan.size)
    }

    @Test
    fun `swapping keeps the skill, the minutes and the rest of the plan`() {
        val generator = PlanGenerator(catalogue.all, Random(3))
        val settings = Settings(sessionMinutes = 45)
        val plan = generator.generate(settings, emptyMap(), MONDAY)
        plan.indices.forEach { i ->
            val new = generator.swap(plan, i, settings, emptyMap(), MONDAY)!!
            assertFalse(new.exerciseId in plan.map { it.exerciseId })
            assertEquals(plan[i].minutes, new.minutes)
        }
        val warmUp = generator.swap(plan, 0, settings, emptyMap(), MONDAY)!!
        assertEquals(Skill.WARMUP, catalogue[warmUp.exerciseId]!!.skill)
        assertNotEquals(plan[0].exerciseId, warmUp.exerciseId)
    }
}

class ScheduleTest {
    private val zone = ZoneId.of("Europe/London")

    private fun plan(start: LocalDate, days: Int) =
        Plan(1, start, days, GuitarChoice.BOTH, Level.BEGINNER, 20, emptyList())

    @Test
    fun `a plan lasts for its whole period`() {
        val weekly = plan(MONDAY, 7)
        assertFalse(Schedule.isOver(weekly, MONDAY))
        assertFalse(Schedule.isOver(weekly, MONDAY.plusDays(6)))
        assertTrue(Schedule.isOver(weekly, MONDAY.plusDays(7)))
        assertTrue(Schedule.isOver(plan(MONDAY, 1), MONDAY.plusDays(1)))
    }

    @Test
    fun `weekly plans keep starting on the same weekday`() {
        assertEquals(MONDAY.plusDays(7), Schedule.nextStart(plan(MONDAY, 7), 7, MONDAY.plusDays(9)))
        assertEquals(MONDAY.plusDays(21), Schedule.nextStart(plan(MONDAY, 7), 7, MONDAY.plusDays(25)))
        assertEquals(MONDAY.plusDays(9), Schedule.nextStart(plan(MONDAY, 1), 7, MONDAY.plusDays(9)))
        assertEquals(MONDAY, Schedule.nextStart(null, 7, MONDAY))
    }

    @Test
    fun `reminders fall on the next chosen day`() {
        val six = LocalTime.of(18, 0)
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)
        fun next(day: LocalDate, hour: Int, chosen: Set<DayOfWeek> = days) =
            Schedule.nextReminder(ZonedDateTime.of(day, LocalTime.of(hour, 0), zone), chosen, six)?.toLocalDateTime()

        assertEquals(MONDAY.atTime(six), next(MONDAY, 9))
        assertEquals(MONDAY.plusDays(3).atTime(six), next(MONDAY, 18))
        assertEquals(MONDAY.plusDays(7).atTime(six), next(MONDAY.plusDays(4), 9))
        assertEquals(MONDAY.plusDays(7).atTime(six), next(MONDAY, 19, setOf(DayOfWeek.MONDAY)))
        assertNull(next(MONDAY, 9, emptySet()))
    }

    @Test
    fun `reminders keep their clock time when the clocks change`() {
        // The clocks go forward in the UK on 28 March 2027.
        val before = ZonedDateTime.of(LocalDate.of(2027, 3, 27), LocalTime.of(20, 0), zone)
        val next = Schedule.nextReminder(before, DayOfWeek.entries.toSet(), LocalTime.of(18, 0))!!
        assertEquals(LocalDate.of(2027, 3, 28).atTime(18, 0), next.toLocalDateTime())
    }

    @Test
    fun `periods read naturally`() {
        assertEquals(
            listOf("Every day", "Every 3 days", "Every week", "Every 2 weeks"),
            listOf(1, 3, 7, 14).map(Schedule::describePeriod),
        )
    }
}
