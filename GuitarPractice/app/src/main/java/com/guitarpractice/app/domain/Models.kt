package com.guitarpractice.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Level(val label: String, val description: String) {
    @SerialName("beginner")
    BEGINNER("Beginner", "New to guitar, or still working on open chords"),

    @SerialName("improver")
    IMPROVER("Improver", "You can change between open chords and play simple songs"),

    @SerialName("intermediate")
    INTERMEDIATE("Intermediate", "Barre chords are fine and you know a scale or two"),

    @SerialName("advanced")
    ADVANCED("Advanced", "You want speed, harmony and your own arrangements"),
    ;

    val next: Level? get() = entries.getOrNull(ordinal + 1)
    val previous: Level? get() = entries.getOrNull(ordinal - 1)
}

@Serializable
enum class Guitar(val label: String) {
    @SerialName("acoustic")
    ACOUSTIC("Acoustic"),

    @SerialName("electric")
    ELECTRIC("Electric"),
}

enum class GuitarChoice(val label: String, val description: String, val guitars: Set<Guitar>) {
    ACOUSTIC("Acoustic", "Strumming, fingerpicking and flatpicking", setOf(Guitar.ACOUSTIC)),
    ELECTRIC("Electric", "Riffs, power chords, bends and lead playing", setOf(Guitar.ELECTRIC)),
    BOTH("Both", "A balance of the two in every plan", Guitar.entries.toSet()),
}

@Serializable
enum class Skill(val label: String) {
    @SerialName("warmup")
    WARMUP("Warm-up"),

    @SerialName("chords")
    CHORDS("Chords"),

    @SerialName("rhythm")
    RHYTHM("Rhythm"),

    @SerialName("picking")
    PICKING("Fingerpicking & arpeggios"),

    @SerialName("lead")
    LEAD("Lead & melody"),

    @SerialName("scales")
    SCALES("Scales"),

    @SerialName("knowledge")
    KNOWLEDGE("Something to learn"),

    @SerialName("repertoire")
    REPERTOIRE("Play music"),
    ;

    companion object {
        /** The skills a plan rotates through between the warm-up and the music at the end. */
        val core = listOf(CHORDS, RHYTHM, PICKING, LEAD, SCALES)
    }
}

/** Metronome range for an exercise: where to begin and the speed that counts as mastered. */
@Serializable
data class Tempo(val start: Int, val target: Int)

@Serializable
data class Exercise(
    val id: String,
    val title: String,
    val level: Level,
    val skill: Skill,
    val guitars: Set<Guitar> = setOf(Guitar.ACOUSTIC, Guitar.ELECTRIC),
    val minutes: Int,
    val goal: String,
    val steps: List<String>,
    val tip: String,
    val chords: List<String> = emptyList(),
    val scale: String? = null,
    val tempo: Tempo? = null,
    val tab: Tab? = null,
    val strum: Strum? = null,
) {
    /** The guitar this is written for, or null when it works on either. */
    val onlyFor: Guitar? get() = guitars.singleOrNull()

    fun suits(choice: GuitarChoice) = guitars.any { it in choice.guitars }
}

enum class Rating(val label: String, val description: String) {
    STRUGGLED("Struggled", "It kept falling apart."),
    GETTING_THERE("Getting there", "Mostly fine, with a few stumbles."),
    NAILED("Nailed it", "Clean and relaxed from start to finish."),
}

data class PracticeEntry(
    val id: Long = 0,
    val exerciseId: String,
    val day: LocalDate,
    val loggedAtMillis: Long,
    val minutes: Int,
    val bpm: Int?,
    val rating: Rating,
    val note: String = "",
)

data class PlanItem(val exerciseId: String, val minutes: Int)

/** A set of exercises for one period. The settings it was built from are kept so changes can be spotted. */
data class Plan(
    val id: Long = 0,
    val start: LocalDate,
    val periodDays: Int,
    val guitar: GuitarChoice,
    val level: Level,
    val sessionMinutes: Int,
    val items: List<PlanItem>,
) {
    /** First day of the next plan. */
    val end: LocalDate get() = start.plusDays(periodDays.toLong())
}

data class Settings(
    val onboarded: Boolean = false,
    val guitar: GuitarChoice = GuitarChoice.BOTH,
    val level: Level = Level.BEGINNER,
    val sessionMinutes: Int = 20,
    val periodDays: Int = 1,
    val practiceDays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val remindersOn: Boolean = false,
    val reminderTime: LocalTime = LocalTime.of(18, 0),
) {
    fun matches(plan: Plan) =
        plan.guitar == guitar && plan.level == level &&
            plan.sessionMinutes == sessionMinutes && plan.periodDays == periodDays

    companion object {
        val SESSION_MINUTES = 10..90
        val PERIOD_DAYS = 1..28
    }
}
