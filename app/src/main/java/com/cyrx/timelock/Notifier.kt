package com.cyrx.timelock

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/** All notifications TimeLock posts: time warnings, "time's up" and the daily question reminder. */
object Notifier {
    private const val CH_ALERTS = "timelock_alerts"
    private const val ID_TIME = 1
    private const val ID_DECIDE = 2
    private const val ID_TEST = 3

    private fun nm(c: Context) = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CH_ALERTS, "Time alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Warnings before your time runs out, and the daily ON/OFF question"
                enableVibration(true)
            }
            nm(c).createNotificationChannel(ch)
        }
    }

    /** True when the app is allowed to show notifications (runtime permission on Android 13+ and not blocked in settings). */
    fun allowed(c: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return nm(c).areNotificationsEnabled()
    }

    private fun open(c: Context, cls: Class<*>, req: Int): PendingIntent =
        PendingIntent.getActivity(
            c, req,
            Intent(c, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun post(c: Context, id: Int, title: String, body: String, tap: PendingIntent) {
        if (!allowed(c)) return
        ensureChannel(c)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CH_ALERTS)
        else @Suppress("DEPRECATION") Notification.Builder(c).setPriority(Notification.PRIORITY_HIGH)
        val n = b.setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setDefaults(Notification.DEFAULT_ALL)
            .build()
        try { nm(c).notify(id, n) } catch (_: SecurityException) { }
    }

    fun timeLeft(c: Context, minutes: Int) = post(
        c, ID_TIME, "⏳ $minutes min left",
        "You have $minutes minute${if (minutes == 1) "" else "s"} left today on your limited apps.",
        open(c, MainActivity::class.java, ID_TIME)
    )

    fun timeUp(c: Context) = post(
        c, ID_TIME, "🔒 Time's up for today",
        "Your daily limit is used. The selected apps are locked until midnight.",
        open(c, MainActivity::class.java, ID_TIME)
    )

    fun askDecision(c: Context) = post(
        c, ID_DECIDE, "New day: keep TimeLock ON?",
        "Tap to answer. Your selected apps stay locked until you do.",
        open(c, DecisionActivity::class.java, ID_DECIDE)
    )

    fun cancelDecision(c: Context) = nm(c).cancel(ID_DECIDE)

    fun test(c: Context) = post(
        c, ID_TEST, "TimeLock notifications work ✅",
        "You'll get alerts 5 and 1 minutes before your time runs out.",
        open(c, MainActivity::class.java, ID_TEST)
    )
}
