package com.guitarpractice.app

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.guitarpractice.app.audio.Player
import com.guitarpractice.app.data.AppDatabase
import com.guitarpractice.app.data.SettingsStore
import com.guitarpractice.app.domain.Score
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow

/** A clock that only moves when told to. */
class TestClock(start: LocalDateTime) : Clock() {
    private val zone = ZoneId.systemDefault()
    private var now = start.atZone(zone).toInstant()

    fun advance(duration: Duration) {
        now += duration
    }

    override fun getZone(): ZoneId = zone
    override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
    override fun instant(): Instant = now
}

class FakePlayer : Player {
    override val step = MutableStateFlow<Int?>(null)
    var playing: Score? = null
    var bpm = 0
    var click = false
    var notes = false

    override fun start(score: Score, bpm: Int, click: Boolean, notes: Boolean) {
        playing = score
        update(bpm, click, notes)
    }

    override fun update(bpm: Int, click: Boolean, notes: Boolean) {
        this.bpm = bpm
        this.click = click
        this.notes = notes
    }

    override fun stop() {
        playing = null
        step.value = null
    }
}

/** The real app wiring with storage that starts empty, a clock under test control, and no sound. */
class TestApp(start: LocalDateTime = LocalDateTime.of(2027, 1, 4, 17, 0), seed: Int = 1) {
    val context: Context = ApplicationProvider.getApplicationContext()
    val clock = TestClock(start)
    val player = FakePlayer()
    val container = AppContainer(
        context = context,
        clock = clock,
        player = player,
        random = Random(seed),
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build(),
        settingsStore = SettingsStore(
            PreferenceDataStoreFactory.create {
                File.createTempFile("settings", ".preferences_pb", context.cacheDir).also { it.delete() }
            },
        ),
    ).also { (context as GuitarPracticeApp).container = it }
    val repository = container.repository
}
