package com.monolabs.speedlimiter

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.alphynia.pakomo.R
import kotlin.random.Random

internal const val MIN_WHATS_NEW_DELAY_MS = 3_000L
internal const val MAX_WHATS_NEW_DELAY_MS = 15L * 60L * 1_000L

internal fun randomizedWhatsNewDelayMs(random: Random = Random.Default): Long =
    random.nextLong(MIN_WHATS_NEW_DELAY_MS, MAX_WHATS_NEW_DELAY_MS + 1L)

internal class UpdateReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            schedule(context)
            return
        }

        try {
            createChannel(context)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                NotificationManagerCompat.from(context).areNotificationsEnabled()
            ) {
                val openApp = PendingIntent.getActivity(
                    context,
                    22080,
                    Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_WHATS_NEW, true),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_monolabs)
                    .setContentTitle("MONOLABS WHAT'S NEW")
                    .setContentText("See the latest MONOLABS updates and server locations.")
                    .setStyle(NotificationCompat.BigTextStyle().bigText("Open MONOLABS to see added server locations, fixed servers, and the latest update."))
                    .setContentIntent(openApp)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(false)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .build()
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            }
        } finally {
            schedule(context)
        }
    }

    companion object {
        private const val CHANNEL_ID = "monolabs_whats_new_v2"
        private const val NOTIFICATION_ID = 22080
        private const val REQUEST_CODE = 22080

        fun schedule(context: Context) {
            val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
            val intent = Intent(context, UpdateReminderReceiver::class.java).setAction(ACTION_REMINDER)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val triggerAtMs = System.currentTimeMillis() + randomizedWhatsNewDelayMs()
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMs,
                pendingIntent,
            )
        }

        private fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "MONOLABS What's New",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Randomized MONOLABS What's New notifications"
                }
                context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
            }
        }

        private const val ACTION_REMINDER = "com.monolabs.speedlimiter.UPDATE_REMINDER"
    }
}
