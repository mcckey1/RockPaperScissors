package com.guitarpractice.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

object Schedule {
    fun isOver(plan: Plan, today: LocalDate) = !today.isBefore(plan.end)

    /**
     * When the plan that follows [previous] begins. Plans stay on the rhythm of the first one, so a weekly
     * plan that starts on a Monday keeps starting on Mondays even if the app isn't opened until Wednesday.
     */
    fun nextStart(previous: Plan?, periodDays: Int, today: LocalDate): LocalDate {
        if (previous == null || previous.periodDays != periodDays || today.isBefore(previous.end)) return today
        val elapsed = ChronoUnit.DAYS.between(previous.start, today)
        return previous.start.plusDays(elapsed / periodDays * periodDays)
    }

    /** The next time a reminder is due, strictly after [now], or null if no days are chosen. */
    fun nextReminder(now: ZonedDateTime, days: Set<DayOfWeek>, time: LocalTime): ZonedDateTime? =
        (0L..7L).firstNotNullOfOrNull { ahead ->
            val day = now.toLocalDate().plusDays(ahead)
            day.atTime(time).atZone(now.zone).takeIf { day.dayOfWeek in days && it.isAfter(now) }
        }

    fun describePeriod(days: Int): String = when {
        days == 1 -> "Every day"
        days == 7 -> "Every week"
        days % 7 == 0 -> "Every ${days / 7} weeks"
        else -> "Every $days days"
    }
}
