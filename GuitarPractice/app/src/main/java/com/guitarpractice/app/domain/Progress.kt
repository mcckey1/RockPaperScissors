package com.guitarpractice.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class Status(val label: String) {
    NEW("New"),
    LEARNING("In progress"),
    MASTERED("Mastered"),
}

/** Everything known about one exercise, worked out from its practice history. */
data class ExerciseStats(
    val status: Status,
    val timesPractised: Int,
    val lastDay: LocalDate,
    val lastRating: Rating,
    val lastBpm: Int?,
    val bestBpm: Int?,
)

data class SkillProgress(val skill: Skill, val mastered: Int, val total: Int)

data class WeekMinutes(val weekStart: LocalDate, val minutes: Int)

object Progress {
    /** Share of a level that has to be mastered before moving up is suggested. */
    const val LEVEL_UP_SHARE = 0.7

    const val MIN_BPM = 40
    const val MAX_BPM = 240

    fun stats(exercise: Exercise, entries: List<PracticeEntry>): ExerciseStats? {
        val history = entries.filter { it.exerciseId == exercise.id }.sortedBy { it.loggedAtMillis }
        val last = history.lastOrNull() ?: return null
        val reachedGoal = history.any { entry ->
            entry.rating == Rating.NAILED &&
                (exercise.tempo == null || (entry.bpm ?: 0) >= exercise.tempo.target)
        }
        return ExerciseStats(
            status = if (reachedGoal && last.rating != Rating.STRUGGLED) Status.MASTERED else Status.LEARNING,
            timesPractised = history.size,
            lastDay = last.day,
            lastRating = last.rating,
            lastBpm = history.lastOrNull { it.bpm != null }?.bpm,
            bestBpm = history.filter { it.rating != Rating.STRUGGLED }.mapNotNull { it.bpm }.maxOrNull(),
        )
    }

    fun allStats(exercises: List<Exercise>, entries: List<PracticeEntry>): Map<String, ExerciseStats> {
        val byExercise = entries.groupBy { it.exerciseId }
        return exercises.mapNotNull { exercise ->
            stats(exercise, byExercise[exercise.id].orEmpty())?.let { exercise.id to it }
        }.toMap()
    }

    /** The speed to set the metronome to next time, nudged by how the last attempt went. */
    fun suggestBpm(tempo: Tempo, stats: ExerciseStats?): Int {
        val last = stats?.lastBpm ?: return tempo.start
        val next = when (stats.lastRating) {
            Rating.STRUGGLED -> last - 8
            Rating.GETTING_THERE -> last + 2
            Rating.NAILED -> last + 6
        }
        return next.coerceIn(minOf(MIN_BPM, last), maxOf(tempo.target, last))
    }

    /**
     * Days practised in a row. Rest days (those not in [practiceDays]) never break a streak, and
     * neither does today until it is over. Practising on a rest day still counts.
     */
    fun streak(practised: Set<LocalDate>, practiceDays: Set<DayOfWeek>, today: LocalDate): Int {
        val first = practised.minOrNull() ?: return 0
        var day = today
        var count = 0
        while (!day.isBefore(first)) {
            if (day in practised) {
                count++
            } else if (day != today && day.dayOfWeek in practiceDays) {
                break
            }
            day = day.minusDays(1)
        }
        return count
    }

    /** Minutes for each of the last [weeks] weeks, oldest first, including weeks with none. */
    fun minutesByWeek(
        entries: List<PracticeEntry>,
        today: LocalDate,
        weeks: Int,
        firstDay: DayOfWeek = DayOfWeek.MONDAY,
    ): List<WeekMinutes> {
        val startOf = { day: LocalDate -> day.with(TemporalAdjusters.previousOrSame(firstDay)) }
        val totals = entries.groupBy { startOf(it.day) }.mapValues { (_, week) -> week.sumOf { it.minutes } }
        val thisWeek = startOf(today)
        return (weeks - 1 downTo 0).map { ago ->
            val start = thisWeek.minusWeeks(ago.toLong())
            WeekMinutes(start, totals[start] ?: 0)
        }
    }

    fun bySkill(
        exercises: List<Exercise>,
        stats: Map<String, ExerciseStats>,
        level: Level,
        guitar: GuitarChoice,
    ): List<SkillProgress> = exercises
        .filter { it.level == level && it.suits(guitar) }
        .groupBy { it.skill }
        .toSortedMap()
        .map { (skill, group) ->
            SkillProgress(skill, group.count { stats[it.id]?.status == Status.MASTERED }, group.size)
        }

    /** The next level, once enough of the current one is mastered. */
    fun suggestedLevel(level: Level, skills: List<SkillProgress>): Level? {
        val total = skills.sumOf { it.total }
        val ready = total > 0 && skills.sumOf { it.mastered } >= total * LEVEL_UP_SHARE
        return level.next.takeIf { ready }
    }
}
