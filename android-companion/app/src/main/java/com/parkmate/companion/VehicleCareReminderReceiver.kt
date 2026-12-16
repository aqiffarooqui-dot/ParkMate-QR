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
import org.json.JSONObject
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
        private const val PREFS = "parkmate_vehicle_care_alarms"
        private const val ENTRY_PREFIX = "doc:"
        private const val EXTRA_TITLE = "care_title"
        private const val EXTRA_VEHICLE = "care_vehicle"
        private const val EXTRA_DETAIL = "care_detail"
        private const val EXTRA_DAYS = "care_days"
        private const val EXTRA_NOTIFICATION_ID = "care_notification_id"
        private fun offsets(reminderDays: Int) = listOf(reminderDays, 1, 0).distinct().filter { it >= 0 }

        fun schedule(context: Context, docId: String, vehicle: String, type: String, expiryDate: String, reminderDays: Int = 30) {
            if (runCatching { LocalDate.parse(expiryDate) }.isFailure) return
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val key = ENTRY_PREFIX + docId
            val previous = runCatching { JSONObject(prefs.getString(key, null) ?: "{}") }.getOrNull()
            if (previous != null) cancelAlarms(context, docId, previous.optInt("reminderDays", 30))
            prefs.edit().putString(key, JSONObject().apply {
                put("vehicle", vehicle)
                put("type", type)
                put("expiryDate", expiryDate)
                put("reminderDays", reminderDays)
            }.toString()).apply()
            scheduleAlarms(context, docId, vehicle, type, expiryDate, reminderDays)
        }

        private fun scheduleAlarms(context: Context, docId: String, vehicle: String, type: String, expiryDate: String, reminderDays: Int) {
            val expiry = runCatching { LocalDate.parse(expiryDate) }.getOrNull() ?: return
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            offsets(reminderDays).forEach { days ->
                val requestCode = requestCode(docId, days)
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
                alarm.cancel(pending)
                val triggerAt = expiry.minusDays(days.toLong())
                    .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                if (triggerAt > System.currentTimeMillis()) {
                    alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                }
            }
        }

        private fun requestCode(docId: String, days: Int): Int =
            8200 + (docId.hashCode() * 31 + days).and(0x3fffffff)

        fun reconcileVehicle(context: Context, vehicleId: String, activeDocIds: Set<String>) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val prefix = ENTRY_PREFIX + vehicleId + ":"
            val editor = prefs.edit()
            prefs.all.keys.filter { it.startsWith(prefix) }.forEach { key ->
                val docId = key.removePrefix(ENTRY_PREFIX)
                if (docId !in activeDocIds) {
                    val entry = runCatching { JSONObject(prefs.getString(key, null) ?: "{}") }.getOrNull()
                    cancelAlarms(context, docId, entry?.optInt("reminderDays", 30) ?: 30)
                    editor.remove(key)
                }
            }
            editor.apply()
        }

        private fun cancelAlarms(context: Context, docId: String, reminderDays: Int) {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            offsets(reminderDays).forEach { days ->
                val pending = PendingIntent.getBroadcast(
                    context, requestCode(docId, days),
                    Intent(context, VehicleCareReminderReceiver::class.java),
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pending != null) {
                    alarm.cancel(pending)
                    pending.cancel()
                }
            }
        }

        fun restoreAll(context: Context) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.all.forEach { (key, value) ->
                if (!key.startsWith(ENTRY_PREFIX) || value !is String) return@forEach
                val entry = runCatching { JSONObject(value) }.getOrNull() ?: return@forEach
                val docId = key.removePrefix(ENTRY_PREFIX)
                val vehicle = entry.optString("vehicle", "Your vehicle")
                val type = entry.optString("type", "Vehicle document")
                val expiryDate = entry.optString("expiryDate")
                scheduleAlarms(context, docId, vehicle, type, expiryDate, entry.optInt("reminderDays", 30))
            }
        }
    }
}

class VehicleCareBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            VehicleCareReminderReceiver.restoreAll(context)
        }
    }
}
