package com.example.sympal

import android.Manifest
import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

object Reminders {
    const val MEDICATION = "medication_reminders"
    const val DAILY = "daily_checkin"

    fun register(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannels(
                listOf(NotificationChannel(MEDICATION, "Medication reminders", NotificationManager.IMPORTANCE_HIGH),
                    NotificationChannel(DAILY, "Daily check-in", NotificationManager.IMPORTANCE_HIGH)))
        }
    }

    fun permitted(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun schedule(context: Context, episode: Episode, channel: String, atMillis: Long, requestId: Int) {
        require(episode.mode == Mode.POST_VISIT && channel in listOf(MEDICATION, DAILY))
        val intent = Intent(context, ReminderReceiver::class.java).setAction(channel)
        val alarm = PendingIntent.getBroadcast(context, requestId, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, alarm)
    }

    fun post(context: Context, channel: String): Boolean {
        register(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!permitted(context) || !manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26 &&
            manager.getNotificationChannel(channel).importance == NotificationManager.IMPORTANCE_NONE) return false
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("SymPal")
            .setContentText(if (channel == DAILY) "Record your daily check-in." else "Review your medication schedule.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true).setContentIntent(open).build()
        return try {
            manager.notify(channel.hashCode(), notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val channel = intent.action ?: return
        if (channel == Reminders.MEDICATION || channel == Reminders.DAILY) Reminders.post(context, channel)
    }
}
