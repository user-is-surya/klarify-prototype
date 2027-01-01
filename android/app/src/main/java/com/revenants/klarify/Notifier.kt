package com.revenants.klarify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat

/** Alerts are ordinary notifications, so a paired watch mirrors them along with the "Got it" button. */
class Notifier(private val c: Context) {
    private val nm = c.getSystemService(NotificationManager::class.java)

    init { channels() }

    /** Creating a channel again only renames it, which is how its name follows the app language. */
    fun channels() {
        val urgent = longArrayOf(0, 900, 250, 900, 250, 900, 250, 900)
        channel("urgent", Txt.CH_URGENT(), NotificationManager.IMPORTANCE_HIGH, urgent, 0xFFD7263D.toInt())
        channel("important", Txt.CH_IMPORTANT(), NotificationManager.IMPORTANCE_HIGH, longArrayOf(0, 450, 200, 450), 0xFFF2A900.toInt())
        channel("info", Txt.CH_INFO(), NotificationManager.IMPORTANCE_HIGH, longArrayOf(0, 200), 0xFF2F6FED.toInt())
        channel("offline", Txt.CH_OFFLINE(), NotificationManager.IMPORTANCE_HIGH, longArrayOf(0, 450, 200, 450), 0xFFF2A900.toInt())
        nm.createNotificationChannel(NotificationChannel("running", Txt.CH_RUNNING(), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
    }

    private fun channel(id: String, name: String, importance: Int, pattern: LongArray, light: Int) =
        nm.createNotificationChannel(NotificationChannel(id, name, importance).apply {
            enableVibration(true); vibrationPattern = pattern; enableLights(true); lightColor = light
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })

    private val open get() = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    private val gotIt get() = PendingIntent.getBroadcast(c, 1, Intent(c, AckReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)

    fun alert(a: Alert) = nm.notify(ALERT + a.sound.ordinal, NotificationCompat.Builder(c, a.level.name.lowercase())
        .setSmallIcon(a.sound.icon).setContentTitle(a.sound.label)
        .setContentText(if (a.demo) Txt.DEMO_ALERT(a.sound.action) else a.sound.action)
        .setSubText(a.level.word).setColor(Look.lamp(a.level).toArgb()).setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(if (a.level == Level.URGENT) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_EVENT)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setWhen(a.at).setShowWhen(true)
        .setContentIntent(open).setAutoCancel(a.level != Level.URGENT)
        .addAction(NotificationCompat.Action.Builder(R.drawable.ic_mark, Txt.GOT_IT(), gotIt).build()).build())

    fun clearAlerts() = Sound.entries.forEach { nm.cancel(ALERT + it.ordinal) }

    fun offline(why: String) = nm.notify(OFFLINE, NotificationCompat.Builder(c, "offline").setSmallIcon(R.drawable.ic_offline)
        .setContentTitle(Txt.NOT_LISTENING()).setContentText(why).setStyle(NotificationCompat.BigTextStyle().bigText(why))
        .setPriority(NotificationCompat.PRIORITY_MAX).setContentIntent(open).build())

    fun clearOffline() = nm.cancel(OFFLINE)

    fun running(text: String): Notification = NotificationCompat.Builder(c, "running").setSmallIcon(R.drawable.ic_listen)
        .setContentTitle("Klarify").setContentText(text).setOngoing(true).setSilent(true).setContentIntent(open).build()

    fun updateRunning(text: String) = nm.notify(RUNNING, running(text))

    companion object { const val RUNNING = 1; const val OFFLINE = 2; const val ALERT = 10 }
}
