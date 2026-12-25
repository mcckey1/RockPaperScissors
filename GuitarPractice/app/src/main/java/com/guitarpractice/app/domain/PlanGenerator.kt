package com.guitarpractice.app.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Chooses what to practise.
 *
 * A plan fills one session: a warm-up, a few core skills, something to learn, and music to finish. Skills that
 * have been neglected come up more often, exercises in progress come back until they are mastered, and
 * mastered ones return now and then for review.
 */
class PlanGenerator(private val catalogue: List<Exercise>, private val random: Random = Random.Default) {

    fun generate(
        settings: Settings,
        stats: Map<String, ExerciseStats>,
        today: LocalDate,
        previous: Set<String> = emptySet(),
    ): List<PlanItem> {
        val picker = Picker(settings, stats, today, previous)
        val chosen = mutableListOf<Exercise>()
        // Every plan includes something written specially for each guitar the player has chosen.
        val turns = settings.guitar.guitars.shuffled(random).toMutableList()

        for (slot in slots(settings, stats, today)) {
            val canBeSpecific = slot in Skill.core || slot == Skill.REPERTOIRE
            val turn = if (canBeSpecific) turns.firstOrNull() else null
            val forTurn = turn?.let { picker.pickFor(it, slot, chosen) ?: picker.pickAnyCoreFor(it, chosen) }
            if (forTurn != null) turns.remove(turn)
            chosen += forTurn ?: picker.pick(slot, chosen) ?: picker.pickAnyCore(chosen)
                ?: picker.pickEasier(slot, chosen) ?: continue
        }
        return share(settings.sessionMinutes, chosen)
    }

    /** A different exercise to stand in for the one at [index], or null if there is nothing else to offer. */
    fun swap(
        items: List<PlanItem>,
        index: Int,
        settings: Settings,
        stats: Map<String, ExerciseStats>,
        today: LocalDate,
    ): PlanItem? {
        val planned = items.mapNotNull { item -> catalogue.find { it.id == item.exerciseId } }
        val old = catalogue.find { it.id == items[index].exerciseId }
        val picker = Picker(settings, stats, today, emptySet())
        val pick = old?.onlyFor?.let { picker.pickFor(it, old.skill, planned) }
            ?: old?.let { picker.pick(it.skill, planned) }
            ?: picker.pickAnyCore(planned)
            ?: old?.let { picker.pickEasier(it.skill, planned) }
        return pick?.let { PlanItem(it.id, items[index].minutes) }
    }

    private fun slots(settings: Settings, stats: Map<String, ExerciseStats>, today: LocalDate): List<Skill> {
        val count = ((settings.sessionMinutes + 4) / 6).coerceIn(2, 8)
        val learn = if (settings.periodDays >= 7 && count >= 5) 2 else 1
        val warmUp = count >= 3
        val music = count >= 4
        val core = coreSkills(count - learn - (if (warmUp) 1 else 0) - (if (music) 1 else 0), settings, stats, today)
        return buildList {
            if (warmUp) add(Skill.WARMUP)
            addAll(core)
            repeat(learn) { add(Skill.KNOWLEDGE) }
            if (music) add(Skill.REPERTOIRE)
        }
    }

    /** Core skills in random order, favouring those that haven't been practised lately. */
    private fun coreSkills(
        count: Int,
        settings: Settings,
        stats: Map<String, ExerciseStats>,
        today: LocalDate,
    ): List<Skill> {
        val available = Skill.core.filter { skill ->
            catalogue.any { it.skill == skill && it.level == settings.level && it.suits(settings.guitar) }
        }
        if (available.isEmpty()) return emptyList()
        val lastPractised = catalogue.mapNotNull { exercise -> stats[exercise.id]?.let { exercise.skill to it.lastDay } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, days) -> days.max() }
        val result = mutableListOf<Skill>()
        while (result.size < count) {
            val remaining = available.toMutableList()
            while (remaining.isNotEmpty() && result.size < count) {
                val skill = remaining.weighted { skill ->
                    val idle = lastPractised[skill]?.let { ChronoUnit.DAYS.between(it, today) } ?: IDLE_CAP
                    1.0 + idle.coerceIn(0, IDLE_CAP)
                } ?: break
                remaining -= skill
                result += skill
            }
        }
        return result
    }

    private inner class Picker(
        private val settings: Settings,
        private val stats: Map<String, ExerciseStats>,
        private val today: LocalDate,
        private val previous: Set<String>,
    ) {
        private val pool = catalogue.filter { it.suits(settings.guitar) && it.level <= settings.level }

        /** An exercise at the current level written only for [guitar]. */
        fun pickFor(guitar: Guitar, skill: Skill, taken: List<Exercise>): Exercise? =
            free(skill, taken).filter { it.onlyFor == guitar && it.level == settings.level }.weighted(::weight)

        fun pickAnyCoreFor(guitar: Guitar, taken: List<Exercise>): Exercise? =
            Skill.core.shuffled(random).firstNotNullOfOrNull { pickFor(guitar, it, taken) }

        fun pickAnyCore(taken: List<Exercise>): Exercise? =
            Skill.core.shuffled(random).firstNotNullOfOrNull { pick(it, taken) }

        /** Something at the current level, or now and then a review from the one below. Null if both are used up. */
        fun pick(skill: Skill, taken: List<Exercise>): Exercise? {
            val free = free(skill, taken)
            val atLevel = free.filter { it.level == settings.level }
            val below = free.filter { it.level == settings.level.previous && worthReviewing(it) }
            val review = below.isNotEmpty() && (atLevel.isEmpty() || random.nextDouble() < REVIEW_CHANCE)
            return (if (review) below else atLevel).weighted(::weight)
        }

        /** The last resort, for when everything at the current level is already in the plan. */
        fun pickEasier(skill: Skill, taken: List<Exercise>): Exercise? = free(skill, taken).weighted(::weight)

        private fun free(skill: Skill, taken: List<Exercise>) = pool.filter { it.skill == skill && it !in taken }

        /** Material from the level below only comes back if it was started and could do with another look. */
        private fun worthReviewing(exercise: Exercise): Boolean {
            val known = stats[exercise.id] ?: return false
            return known.status != Status.MASTERED || daysSince(known) >= 21
        }

        private fun weight(exercise: Exercise): Double {
            val known = stats[exercise.id]
            val base = when {
                known == null -> 3.0
                known.status == Status.MASTERED -> 0.2 + (daysSince(known) / 30.0).coerceIn(0.0, 2.0)
                known.lastRating == Rating.STRUGGLED -> 5.0
                else -> 4.0
            }
            return if (exercise.id in previous) base * 0.3 else base
        }

        private fun daysSince(known: ExerciseStats) = ChronoUnit.DAYS.between(known.lastDay, today)
    }

    private fun <T> List<T>.weighted(weight: (T) -> Double): T? {
        if (isEmpty()) return null
        val weights = map(weight)
        var target = random.nextDouble() * weights.sum()
        forEachIndexed { i, item ->
            target -= weights[i]
            if (target < 0) return item
        }
        return last()
    }

    companion object {
        private const val IDLE_CAP = 14L
        private const val REVIEW_CHANCE = 0.2
        private const val MIN_MINUTES = 2

        /** Splits the session between exercises in proportion to how long each one needs. */
        internal fun share(total: Int, exercises: List<Exercise>): List<PlanItem> {
            var minutesLeft = total
            var weightLeft = exercises.sumOf { it.minutes }
            return exercises.mapIndexed { i, exercise ->
                val others = exercises.size - 1 - i
                val minutes = (minutesLeft.toDouble() * exercise.minutes / weightLeft).roundToInt()
                    .coerceIn(MIN_MINUTES, minutesLeft - others * MIN_MINUTES)
                minutesLeft -= minutes
                weightLeft -= exercise.minutes
                PlanItem(exercise.id, minutes)
            }
        }
    }
}
