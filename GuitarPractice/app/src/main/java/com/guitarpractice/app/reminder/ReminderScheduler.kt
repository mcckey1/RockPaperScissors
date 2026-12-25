package com.guitarpractice.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.guitarpractice.app.domain.Schedule
import com.guitarpractice.app.domain.Settings
import java.time.Clock
import java.time.ZonedDateTime

/** Keeps exactly one alarm set, for the next reminder. The receiver sets the one after it. */
class ReminderScheduler(private val context: Context, private val clock: Clock) {

    fun schedule(settings: Settings) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_REMIND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val next = if (settings.remindersOn && settings.onboarded) {
            Schedule.nextReminder(ZonedDateTime.now(clock), settings.practiceDays, settings.reminderTime)
        } else {
            null
        }
        if (next == null) {
            alarms.cancel(intent)
        } else {
            // Inexact on purpose: a practice reminder can be a few minutes late, and this needs no permission.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), intent)
        }
    }
}
