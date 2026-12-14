package com.parkmate.companion

import android.Manifest
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.firebase.firestore.FirebaseFirestore

class PremiumAlertReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val token = intent.getStringExtra(EXTRA_TOKEN) ?: return
        val reportId = intent.getStringExtra(EXTRA_REPORT_ID) ?: return
        val registration = intent.getStringExtra(EXTRA_REGISTRATION) ?: "Your vehicle"
        val message = intent.getStringExtra(EXTRA_MESSAGE) ?: "A visitor needs your immediate attention."
        val createdAt = intent.getLongExtra(EXTRA_CREATED_AT, System.currentTimeMillis())
        val pending = goAsync()
        FirebaseFirestore.getInstance().collection("publicVehicles").document(token)
            .collection("reports").document(reportId).get()
            .addOnCompleteListener { task ->
                try {
                    val report = task.result
                    if (!task.isSuccessful || report == null || !report.exists() ||
                        report.getBoolean("acknowledgedByOwner") == true ||
                        report.getString("category") != "HIGH_LEVEL_ALERT"
                    ) {
                        cancel(context, token, reportId)
                        return@addOnCompleteListener
                    }
                    postReminder(context, registration, message, reportId, createdAt)
                    schedule(context, token, reportId, registration, message, createdAt, INTERVAL_MS)
                } finally {
                    pending.finish()
                }
            }
    }

    companion object {
        private const val EXTRA_TOKEN = "alert_token"
        private const val EXTRA_REPORT_ID = "alert_report_id"
        private const val EXTRA_REGISTRATION = "alert_registration"
        private const val EXTRA_MESSAGE = "alert_message"
        private const val EXTRA_CREATED_AT = "alert_created_at"
        private const val INTERVAL_MS = 10 * 60 * 1000L
        private const val CHANNEL_ID = "parkmate_high_level_alerts_v2"

        fun schedule(context: Context, token: String, reportId: String, registration: String, message: String, createdAt: Long, delayMs: Long = INTERVAL_MS) {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarm.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + delayMs,
                pendingIntent(context, token, reportId, registration, message, createdAt)
            )
        }

        fun cancel(context: Context, token: String, reportId: String) {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarm.cancel(pendingIntent(context, token, reportId, "", "", 0L))
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(reportId.hashCode())
        }

        private fun pendingIntent(context: Context, token: String, reportId: String, registration: String, message: String, createdAt: Long): PendingIntent {
            val intent = Intent(context, PremiumAlertReminderReceiver::class.java).apply {
                putExtra(EXTRA_TOKEN, token)
                putExtra(EXTRA_REPORT_ID, reportId)
                putExtra(EXTRA_REGISTRATION, registration)
                putExtra(EXTRA_MESSAGE, message)
                putExtra(EXTRA_CREATED_AT, createdAt)
            }
            return PendingIntent.getBroadcast(
                context, reportId.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun postReminder(context: Context, registration: String, message: String, reportId: String, createdAt: Long) {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val manager = context.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "High-level vehicle alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Repeated reminders for unacknowledged urgent vehicle alerts"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 700, 300, 700, 300, 900)
                    setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                })
            }
            val ageMs = (System.currentTimeMillis() - createdAt).coerceAtLeast(0L)
            val escalated = ageMs >= 30 * 60 * 1000L
            val title = if (escalated) "URGENT · Still not acknowledged" else "Reminder · Urgent vehicle alert"
            val body = "$registration · $message"
            val openAlert = Intent(context, HighAlertActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("title", title)
                putExtra("body", body)
            }
            val content = PendingIntent.getActivity(context, reportId.hashCode(), openAlert, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setFullScreenIntent(content, true)
                .setContentIntent(content)
                .build()
            manager.notify(reportId.hashCode(), notification)
        }
    }
}
