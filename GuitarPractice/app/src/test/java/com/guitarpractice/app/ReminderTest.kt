package com.guitarpractice.app

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.app.Notification
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.guitarpractice.app.domain.Rating
import com.guitarpractice.app.reminder.ReminderReceiver
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class ReminderTest {
    private val app = TestApp() // Monday 17:00
    private val repository = app.repository
    private val alarms = shadowOf(app.context.getSystemService(AlarmManager::class.java))
    private val notifications = shadowOf(app.context.getSystemService(NotificationManager::class.java))

    private fun nextAlarm() = alarms.scheduledAlarms.singleOrNull()?.let {
        LocalDateTime.ofInstant(Instant.ofEpochMilli(it.triggerAtMs), ZoneId.systemDefault())
    }

    @Before
    fun setUp() = runTest {
        shadowOf(app.context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        repository.updateSettings {
            it.copy(onboarded = true, remindersOn = true, reminderTime = LocalTime.of(18, 0), periodDays = 7)
        }
    }

    @Test
    fun `a reminder shows the plan and sets the next alarm`() = runTest {
        app.clock.advance(Duration.ofHours(1))
        ReminderReceiver.handle(app.context, remind = true)

        val shown = notifications.allNotifications.single().extras
        val plan = repository.plan.first()!!
        assertEquals("Your new practice plan is ready", shown.getString(Notification.EXTRA_TITLE))
        assertTrue(catalogue[plan.items[0].exerciseId]!!.title in shown.getCharSequence(Notification.EXTRA_TEXT)!!)
        assertEquals(LocalDateTime.of(2027, 1, 5, 18, 0), nextAlarm())

        app.clock.advance(Duration.ofDays(1))
        ReminderReceiver.handle(app.context, remind = true)
        assertEquals(
            "Time to pick up your guitar",
            notifications.allNotifications.single().extras.getString(Notification.EXTRA_TITLE),
        )
    }

    @Test
    fun `no reminder after practising`() = runTest {
        repository.log("b-know-counting", 5, null, Rating.NAILED, "")
        ReminderReceiver.handle(app.context, remind = true)
        assertTrue(notifications.allNotifications.isEmpty())
        assertEquals(LocalDateTime.of(2027, 1, 4, 18, 0), nextAlarm())
    }

    @Test
    fun `a restart sets the alarm without a notification`() = runTest {
        ReminderReceiver.handle(app.context, remind = false)
        assertTrue(notifications.allNotifications.isEmpty())
        assertEquals(LocalDateTime.of(2027, 1, 4, 18, 0), nextAlarm())
    }

    @Test
    fun `turning reminders off cancels the alarm`() = runTest {
        app.container.reminders.schedule(repository.currentSettings())
        assertEquals(LocalDateTime.of(2027, 1, 4, 18, 0), nextAlarm())
        app.container.reminders.schedule(repository.currentSettings().copy(remindersOn = false))
        assertNull(nextAlarm())
    }
}
