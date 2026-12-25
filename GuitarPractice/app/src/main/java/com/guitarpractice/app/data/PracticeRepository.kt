package com.guitarpractice.app.data

import com.guitarpractice.app.domain.ExerciseStats
import com.guitarpractice.app.domain.Plan
import com.guitarpractice.app.domain.PlanGenerator
import com.guitarpractice.app.domain.PracticeEntry
import com.guitarpractice.app.domain.Progress
import com.guitarpractice.app.domain.Rating
import com.guitarpractice.app.domain.Schedule
import com.guitarpractice.app.domain.Settings
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PracticeRepository(
    val catalogue: ExerciseCatalogue,
    private val dao: PracticeDao,
    private val settingsStore: SettingsStore,
    private val generator: PlanGenerator,
    private val clock: Clock,
) {
    /** Keeps the app and a reminder from both creating a plan at the same moment. */
    private val planLock = Mutex()

    val settings: Flow<Settings> = settingsStore.settings
    val entries: Flow<List<PracticeEntry>> = dao.observePractice().map { rows -> rows.map { it.toDomain() } }
    val plan: Flow<Plan?> = dao.observeLatestPlan().map { it?.toDomain() }

    fun today(): LocalDate = LocalDate.now(clock)

    suspend fun updateSettings(change: (Settings) -> Settings) = settingsStore.update(change)

    suspend fun currentSettings(): Settings = settingsStore.current()

    suspend fun practisedToday(): Boolean = dao.allPractice().any { it.epochDay == today().toEpochDay() }

    /** Returns the plan for today, making a new one if there is none or the last one has run out. */
    suspend fun ensurePlan(): Plan = planLock.withLock {
        val latest = dao.latestPlan()?.toDomain()
        if (latest != null && !Schedule.isOver(latest, today())) {
            latest
        } else {
            val settings = settingsStore.current()
            createPlan(settings, latest, Schedule.nextStart(latest, settings.periodDays, today()))
        }
    }

    /** Throws the current plan away and starts a new one today, using the latest settings. */
    suspend fun rebuildPlan(): Plan = planLock.withLock {
        createPlan(settingsStore.current(), dao.latestPlan()?.toDomain(), today())
    }

    private suspend fun createPlan(settings: Settings, previous: Plan?, start: LocalDate): Plan {
        val plan = Plan(
            start = start,
            periodDays = settings.periodDays,
            guitar = settings.guitar,
            level = settings.level,
            sessionMinutes = settings.sessionMinutes,
            items = generator.generate(
                settings,
                stats(),
                today(),
                previous?.items.orEmpty().map { it.exerciseId }.toSet(),
            ),
        )
        return plan.copy(id = dao.savePlan(plan))
    }

    /** Replaces one exercise in the plan. Returns false if there is nothing else to offer. */
    suspend fun swap(index: Int): Boolean = planLock.withLock {
        val plan = dao.latestPlan()?.toDomain() ?: return false
        if (index !in plan.items.indices) return false
        val replacement = generator.swap(plan.items, index, settingsStore.current(), stats(), today()) ?: return false
        dao.replaceItem(plan.id, index, replacement.exerciseId)
        true
    }

    suspend fun log(exerciseId: String, minutes: Int, bpm: Int?, rating: Rating, note: String) {
        dao.insert(
            PracticeEntry(
                exerciseId = exerciseId,
                day = today(),
                loggedAtMillis = clock.millis(),
                minutes = minutes,
                bpm = bpm,
                rating = rating,
                note = note.trim(),
            ).toRow(),
        )
    }

    suspend fun delete(entry: PracticeEntry) = dao.deletePractice(entry.id)

    /** Puts back an entry removed with [delete]. */
    suspend fun restore(entry: PracticeEntry) {
        dao.insert(entry.toRow())
    }

    private suspend fun stats(): Map<String, ExerciseStats> =
        Progress.allStats(catalogue.all, dao.allPractice().map { it.toDomain() })
}
