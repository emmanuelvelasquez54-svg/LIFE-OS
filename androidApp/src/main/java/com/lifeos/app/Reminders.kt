package com.lifeos.app

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

object Reminders {
    private fun pending(context: Context, id: Long, title: String = "", text: String = "") =
        PendingIntent.getBroadcast(context, id.toInt(),
            Intent(context, ReminderReceiver::class.java).setAction("remind")
                .putExtra("id", id).putExtra("title", title).putExtra("text", text),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun cancel(context: Context, id: Long) =
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, id))

    fun schedule(context: Context, e: Event) {
        cancel(context, e.id)
        if (e.remind < 0) return
        val time = if (e.start < 0) 540 else e.start
        val from = maxOf(LocalDate.now(), LocalDate.ofEpochDay(e.day))
        val at = (0L..1500L).asSequence().map { from.plusDays(it) }.filter { e.on(it) }
            .map { it.atStartOfDay().plusMinutes((time - e.remind).toLong()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
            .firstOrNull { it > System.currentTimeMillis() } ?: return
        val text = if (e.start < 0) "Todo el día" else "Empieza a las %02d:%02d".format(e.start / 60, e.start % 60)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = pending(context, e.id, e.title, text)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms())
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val allowed = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (intent.action == "remind" && allowed) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel("events", "Recordatorios", NotificationManager.IMPORTANCE_HIGH))
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            manager.notify(intent.getLongExtra("id", 0).toInt(), Notification.Builder(context, "events")
                .setSmallIcon(R.drawable.bell).setContentTitle(intent.getStringExtra("title"))
                .setContentText(intent.getStringExtra("text")).setContentIntent(open).setAutoCancel(true).build())
        }
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { Db.get(context).events().list().forEach { Reminders.schedule(context, it) } }
            finally { result.finish() }
        }
    }
}
