package de.tilgp.kanistertracker

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Receives the daily alarm, reboot and app update. */
class Reminders : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        notifyDue(c)
        schedule(c)
    }

    companion object {
        /** Sets one inexact alarm for the next reminder time; it reschedules itself when it fires. */
        fun schedule(c: Context) {
            var next = LocalDate.now().atTime(Store.time(c))
            if (next <= LocalDateTime.now()) next = next.plusDays(1)
            val pi = PendingIntent.getBroadcast(c, 0, Intent(c, Reminders::class.java), PendingIntent.FLAG_IMMUTABLE)
            c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
        }

        /** Notifies all pending reminders. Before today's reminder time only earlier days count. */
        fun notifyDue(c: Context) {
            val manager = NotificationManagerCompat.from(c)
            if (!manager.areNotificationsEnabled()) return // stays pending until allowed
            val now = LocalDateTime.now()
            val day = if (now.toLocalTime() < Store.time(c)) now.toLocalDate().minusDays(1) else now.toLocalDate()
            manager.createNotificationChannel(
                NotificationChannel("due", c.getString(R.string.channel), NotificationManager.IMPORTANCE_DEFAULT))
            val days = Store.days(c)
            Store.all(c).forEach { k ->
                val due = Store.due(c, k.fill)
                if (!reminderPending(due, days, k.notified, day)) return@forEach
                val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                val n = NotificationCompat.Builder(c, "due")
                    .setSmallIcon(R.drawable.ic_gas)
                    .setContentTitle(c.getString(R.string.due_title, k.label.ifEmpty { k.fill.fuel.code }, c.relative(due, true)))
                    .setContentText(c.getString(R.string.due_text, k.fill.fuel.code, k.fill.date.de(), due.de()))
                    .setContentIntent(open).setAutoCancel(true).build()
                try { manager.notify(k.id, 0, n) } catch (e: SecurityException) { return }
                Store.save(c, k.copy(notified = day))
            }
        }
    }
}
