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

internal class UpdateReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            schedule(context)
            return
        }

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
                .setContentTitle("MONOLABS SERVER WHAT'S NEW")
                .setContentText("New server locations and fixed server updates are ready.")
                .setStyle(NotificationCompat.BigTextStyle().bigText("Open MONOLABS to see added server locations, fixed servers, and the latest update."))
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val CHANNEL_ID = "monolabs_updates"
        private const val NOTIFICATION_ID = 22080
        private const val REQUEST_CODE = 22080
        private const val REMINDER_INTERVAL_MS = 80L * 60L * 1000L

        fun schedule(context: Context) {
            val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
            val intent = Intent(context, UpdateReminderReceiver::class.java).setAction(ACTION_REMINDER)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + REMINDER_INTERVAL_MS,
                REMINDER_INTERVAL_MS,
                pendingIntent,
            )
        }

        private fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "MONOLABS updates",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Periodic MONOLABS APK update reminders"
                }
                context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
            }
        }

        private const val ACTION_REMINDER = "com.monolabs.speedlimiter.UPDATE_REMINDER"
    }
}
