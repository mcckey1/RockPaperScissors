package com.guitarpractice.app.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.guitarpractice.app.MainActivity
import com.guitarpractice.app.R
import com.guitarpractice.app.container
import com.guitarpractice.app.domain.Plan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Shows the practice reminder, and sets the alarm again after it fires, a restart, or a clock change. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                handle(context, remind = intent.action == ACTION_REMIND)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMIND = "com.guitarpractice.app.REMIND"
        const val NOTIFICATION_ID = 1
        private const val CHANNEL = "reminders"

        fun createChannel(context: Context) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Practice reminders", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }

        suspend fun handle(context: Context, remind: Boolean) {
            val container = context.container
            val settings = container.repository.currentSettings()
            container.reminders.schedule(settings)
            if (remind && settings.remindersOn && settings.onboarded && !container.repository.practisedToday()) {
                show(context, container.repository.ensurePlan())
            }
        }

        private fun show(context: Context, plan: Plan) {
            val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!allowed) return

            val repository = context.container.repository
            val titles = plan.items.mapNotNull { repository.catalogue[it.exerciseId]?.title }
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val fresh = plan.start == repository.today()
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_pick)
                .setContentTitle(if (fresh) "Your new practice plan is ready" else "Time to pick up your guitar")
                .setContentText("${plan.sessionMinutes} minutes: ${titles.joinToString(", ")}")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(titles.joinToString("\n", prefix = "${plan.sessionMinutes} minutes\n") { "• $it" }),
                )
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }
}
