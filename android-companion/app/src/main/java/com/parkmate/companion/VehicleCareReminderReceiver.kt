package com.parkmate.companion

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.ZoneId

class VehicleCareReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Vehicle document reminder"
        val vehicle = intent.getStringExtra(EXTRA_VEHICLE) ?: "Your vehicle"
        val detail = intent.getStringExtra(EXTRA_DETAIL) ?: "A vehicle document needs attention."
        val daysLeft = intent.getIntExtra(EXTRA_DAYS, -1)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Vehicle care reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "RC, insurance and PUC expiry reminders"
                }
            )
        }
        val openApp = PendingIntent.getActivity(
            context, 7401, Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val message = when {
            daysLeft == 0 -> "$vehicle · $detail expires today."
            daysLeft > 0 -> "$vehicle · $detail expires in $daysLeft days."
            else -> "$vehicle · $detail has expired."
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        manager.notify(intent.getIntExtra(EXTRA_NOTIFICATION_ID, 7402), notification)
    }

    companion object {
        private const val CHANNEL_ID = "parkmate_vehicle_care_v1"
        private const val EXTRA_TITLE = "care_title"
        private const val EXTRA_VEHICLE = "care_vehicle"
        private const val EXTRA_DETAIL = "care_detail"
        private const val EXTRA_DAYS = "care_days"
        private const val EXTRA_NOTIFICATION_ID = "care_notification_id"

        fun schedule(context: Context, docId: String, vehicle: String, type: String, expiryDate: String) {
            val expiry = runCatching { LocalDate.parse(expiryDate) }.getOrNull() ?: return
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val offsets = listOf(30, 15, 7, 1, 0)
            offsets.forEach { days ->
                val triggerDate = expiry.minusDays(days.toLong())
                val triggerAt = triggerDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val requestCode = 8200 + (docId.hashCode() * 31 + days).and(0x3fffffff)
                val intent = Intent(context, VehicleCareReminderReceiver::class.java).apply {
                    putExtra(EXTRA_TITLE, if (days == 0) "$type expiry today" else "$type expiry approaching")
                    putExtra(EXTRA_VEHICLE, vehicle)
                    putExtra(EXTRA_DETAIL, type)
                    putExtra(EXTRA_DAYS, days)
                    putExtra(EXTRA_NOTIFICATION_ID, requestCode)
                }
                val pending = PendingIntent.getBroadcast(
                    context, requestCode, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                if (triggerAt > System.currentTimeMillis()) {
                    alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                } else {
                    alarm.cancel(pending)
                }
            }
        }
    }
}
