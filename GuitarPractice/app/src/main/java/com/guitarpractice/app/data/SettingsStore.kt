package com.guitarpractice.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.guitarpractice.app.domain.GuitarChoice
import com.guitarpractice.app.domain.Level
import com.guitarpractice.app.domain.Settings
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class SettingsStore(private val store: DataStore<Preferences>) {
    val settings: Flow<Settings> = store.data.map { it.toSettings() }

    suspend fun current() = settings.first()

    suspend fun update(change: (Settings) -> Settings) {
        store.edit { prefs ->
            val new = change(prefs.toSettings())
            prefs[ONBOARDED] = new.onboarded
            prefs[GUITAR] = new.guitar.name
            prefs[LEVEL] = new.level.name
            prefs[SESSION_MINUTES] = new.sessionMinutes
            prefs[PERIOD_DAYS] = new.periodDays
            prefs[PRACTICE_DAYS] = new.practiceDays.map { it.name }.toSet()
            prefs[REMINDERS_ON] = new.remindersOn
            prefs[REMINDER_MINUTE] = new.reminderTime.toSecondOfDay() / 60
        }
    }

    private fun Preferences.toSettings(): Settings {
        val defaults = Settings()
        return Settings(
            onboarded = this[ONBOARDED] ?: defaults.onboarded,
            guitar = GuitarChoice.entries.find { it.name == this[GUITAR] } ?: defaults.guitar,
            level = Level.entries.find { it.name == this[LEVEL] } ?: defaults.level,
            sessionMinutes = (this[SESSION_MINUTES] ?: defaults.sessionMinutes).coerceIn(Settings.SESSION_MINUTES),
            periodDays = (this[PERIOD_DAYS] ?: defaults.periodDays).coerceIn(Settings.PERIOD_DAYS),
            practiceDays = this[PRACTICE_DAYS]
                ?.mapNotNull { name -> DayOfWeek.entries.find { it.name == name } }?.toSet()
                ?.takeIf { it.isNotEmpty() } ?: defaults.practiceDays,
            remindersOn = this[REMINDERS_ON] ?: defaults.remindersOn,
            reminderTime = this[REMINDER_MINUTE]?.let { LocalTime.ofSecondOfDay(it * 60L) } ?: defaults.reminderTime,
        )
    }

    private companion object {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val GUITAR = stringPreferencesKey("guitar")
        val LEVEL = stringPreferencesKey("level")
        val SESSION_MINUTES = intPreferencesKey("session_minutes")
        val PERIOD_DAYS = intPreferencesKey("period_days")
        val PRACTICE_DAYS = stringSetPreferencesKey("practice_days")
        val REMINDERS_ON = booleanPreferencesKey("reminders_on")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
    }
}
