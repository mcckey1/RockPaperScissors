package com.guitarpractice.app

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.guitarpractice.app.audio.AudioTrackPlayer
import com.guitarpractice.app.audio.Player
import com.guitarpractice.app.data.AppDatabase
import com.guitarpractice.app.data.ExerciseCatalogue
import com.guitarpractice.app.data.PracticeRepository
import com.guitarpractice.app.data.SettingsStore
import com.guitarpractice.app.domain.PlanGenerator
import com.guitarpractice.app.reminder.ReminderScheduler
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore("settings")

/** Builds and holds the objects shared across the app. */
class AppContainer(
    context: Context,
    val clock: Clock = SystemClock,
    val player: Player = AudioTrackPlayer(),
    random: Random = Random.Default,
    database: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "practice.db").build(),
    settingsStore: SettingsStore = SettingsStore(context.settingsDataStore),
) {
    private val catalogue = ExerciseCatalogue.fromAssets(context)

    val repository = PracticeRepository(
        catalogue = catalogue,
        dao = database.practice(),
        settingsStore = settingsStore,
        generator = PlanGenerator(catalogue.all, random),
        clock = clock,
    )
    val reminders = ReminderScheduler(context, clock)
}

/** Looks the time zone up on every call, so the app notices when the phone travels. */
private object SystemClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()
    override fun instant(): Instant = Instant.now()
    override fun withZone(zone: ZoneId): Clock = system(zone)
}
