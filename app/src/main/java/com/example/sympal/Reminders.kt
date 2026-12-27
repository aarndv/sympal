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

import java.util.Calendar
import kotlin.concurrent.thread

data class Alert(val epoch: Long, val channel: String)

fun Diary.nextAlerts(now: Long): List<Alert> {
    val e = episode
    val checkTime = e.reminderTime ?: return emptyList()
    if (e.mode != Mode.POST_VISIT || e.phase != Phase.ACTIVE || e.id == DemoDiary.id) return emptyList()
    val today = localDate(now)
    val logs = days.associateBy { it.logDate }
    val recorded = entries.filter { it.status != Status.UNLOGGED }.map { it.dailyLogId to it.directiveId }.toSet()
    val dates = e.dates().dropWhile { it < today }
    fun next(time: String, directive: CareDirective?): Alert? {
        for (date in dates) {
            val day = logs[date]
            if (directive == null && day != null) continue
            if (directive != null && (!directive.applies(date) || (day?.id to directive.id) in recorded)) continue
            val (year, month, dayOfMonth) = date.split("-").map { it.toInt() }
            val epoch = Calendar.getInstance().apply {
                clear()
                set(year, month - 1, dayOfMonth, time.take(2).toInt(), time.takeLast(2).toInt())
            }.timeInMillis
            if (epoch > now) return Alert(epoch, if (directive == null) Reminders.DAILY else Reminders.MEDICATION)
        }
        return null
    }
    return listOfNotNull(next(checkTime, null)) + directives.filter { it.category == Category.MEDICATION }
        .mapNotNull { next(it.scheduleTime, it) }
}

object Reminders {
    const val UPDATE = "com.example.sympal.UPDATE"

    // One inexact alarm covers all active episodes, including simultaneous doses.
    @Synchronized fun refresh(context: Context, store: DiaryStore, fired: Long? = null) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, ReminderReceiver::class.java).setAction(UPDATE)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        manager.cancel(PendingIntent.getBroadcast(context, 0, intent, flags))
        if (!permitted(context)) return
        val now = System.currentTimeMillis()
        val diaries = store.episodes().filter { it.phase == Phase.ACTIVE && it.reminderTime != null }
            .mapNotNull { store.read(it.id) }
        if (fired != null && now - fired in 0..3600000 && localDate(now) == localDate(fired)) {
            diaries.flatMap { it.nextAlerts(fired - 1) }.filter { it.epoch <= now }
                .map { it.channel }.distinct().forEach { post(context, it) }
        }
        val next = diaries.flatMap { it.nextAlerts(now) }.minOfOrNull { it.epoch } ?: return
        val pending = PendingIntent.getBroadcast(context, 0, intent.putExtra("at", next), flags)
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
    }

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
            manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE) return false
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
        if (channel == Reminders.MEDICATION || channel == Reminders.DAILY) {
            Reminders.post(context, channel)
            return
        }
        val pending = goAsync()
        val fired = if (channel == Reminders.UPDATE) {
            intent.getLongExtra("at", 0).takeIf { time -> time > 0 }
        } else null
        thread {
            try {
                runCatching {
                    DiaryStore(context.applicationContext).use {
                        Reminders.refresh(context, it, fired)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
