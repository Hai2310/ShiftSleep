package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

/**
 * Android Ongoing Lock-Screen Timer Notification (Android counterpart to iOS Live Activity)
 * plus Anti-Annoyance Shift Notification Channel setup (strictly 4 shift milestones, zero emojis).
 */
object ShiftNotificationHelper {
    private const val CHANNEL_TIMER_ID = "shiftsleep_live_timer"
    private const val CHANNEL_ALERTS_ID = "shiftsleep_milestones"
    private const val LIVE_TIMER_NOTIFICATION_ID = 4102

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val timerChannel = NotificationChannel(
                CHANNEL_TIMER_ID,
                "Active Sleep & Nap Timer",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Lock screen countdown during Pre-Shift Nap and Day Sleep Mode."
                setShowBadge(false)
            }
            val alertsChannel = NotificationChannel(
                CHANNEL_ALERTS_ID,
                "Shift Sleep Milestones",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Main sleep, pre-shift nap, wake alarm, caffeine cutoff, and roster rotation alerts."
            }
            manager.createNotificationChannel(timerChannel)
            manager.createNotificationChannel(alertsChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun showOngoingTimerNotification(
        context: Context,
        title: String,
        body: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_TIMER_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(LIVE_TIMER_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun dismissOngoingTimerNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(LIVE_TIMER_NOTIFICATION_ID)
    }

    fun notifyRosterRotated(context: Context, sleepWindowSummary: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Your roster rotated. Sleep plan recalculated.")
            .setContentText("Next sleep window: $sleepWindowSummary")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(4109, notification)
        } catch (_: SecurityException) {
        }
    }
}
