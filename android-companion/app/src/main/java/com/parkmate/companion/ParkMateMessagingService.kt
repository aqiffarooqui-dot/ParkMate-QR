package com.parkmate.companion

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class ParkMateMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: return
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
            .collection("users").document(uid).collection("devices").document(token)
            .set(mapOf("fcmToken" to token, "updatedAt" to System.currentTimeMillis()))
    }

    override fun onMessageReceived(message: RemoteMessage) {
        when (message.data["kind"]) {
            "HIGH_LEVEL_ALERT" -> {
                val title = message.data["title"] ?: "Urgent vehicle alert"
                val body = message.data["body"] ?: "Someone needs your immediate attention."
                val registration = message.data["registration"] ?: "Your vehicle"
                val reportId = message.data["reportId"]
                if (!reportId.isNullOrBlank()) {
                    val prefs = getSharedPreferences("parkmate_alert_dedupe", MODE_PRIVATE)
                    val key = "report_$reportId"
                    if (prefs.getBoolean(key, false)) return
                    prefs.edit().putBoolean(key, true).apply()
                }
                showHighAlert(title, "$registration · $body", reportId)
            }
            "CHAT_MESSAGE" -> showChatNotification(message.data)
            "PARKING_REPORT" -> showParkingReportNotification(message.data)
            "ADMIN_ALERT" -> {
                val title = message.data["title"] ?: "ParkMate Team"
                val body = message.data["body"] ?: "You have a new ParkMate update."
                if (message.data["conversationType"] == "admin-direct" || message.data["conversationType"] == "admin-broadcast") {
                    showAdminMessage(title, body, message.data["messageId"] ?: message.data["broadcastId"] ?: title)
                } else {
                    val registration = message.data["registration"] ?: "Your vehicle"
                    showHighAlert(title, "$registration · $body", message.data["reportId"])
                }
            }
            else -> return
        }
    }

    private fun showChatNotification(data: Map<String, String>) {
        val manager = getSystemService(NotificationManager::class.java)
        val channelId = "parkmate_chat_messages_v3"
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "ParkMate message notifications",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Heads-up alerts for new messages sent from your vehicle QR page"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 150, 250)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
                setSound(
                    sound,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
            manager.createNotificationChannel(channel)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return

        val registration = data["registration"] ?: "Your vehicle"
        val title = data["title"] ?: "New ParkMate message"
        val messageText = data["body"] ?: "A visitor sent you a message."
        val body = "$registration · $messageText"
        val threadId = data["threadId"] ?: registration
        val openApp = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("openChat", true)
            putExtra("chatToken", data["token"])
            putExtra("chatThreadId", threadId)
        }
        val pending = PendingIntent.getActivity(
            this,
            threadId.hashCode(),
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PRIVATE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVibrate(longArrayOf(0, 250, 150, 250))
            .setTicker(title)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(pending)
            .apply { if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) setSound(sound) }
            .build()
        manager.notify(threadId.hashCode(), notification)
    }

    private fun showAdminMessage(title: String, body: String, eventId: String) {
        val manager = getSystemService(NotificationManager::class.java)
        val channelId = "parkmate_chat_messages_v3"
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(
                channelId, "ParkMate message notifications", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Private messages and announcements from ParkMate Team"
                enableVibration(true)
                setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            })
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("openInbox", true)
        }
        val pending = PendingIntent.getActivity(this, eventId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle("ParkMate Team · $title")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .apply { if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) setSound(sound) }
            .build()
        manager.notify(eventId.hashCode(), notification)
    }

    private fun showParkingReportNotification(data: Map<String, String>) {
        val manager = getSystemService(NotificationManager::class.java)
        val channelId = "parkmate_chat_messages_v3"
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channelId, "ParkMate message notifications", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Heads-up alerts for new visitor parking reports"
                enableVibration(true)
                setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            })
        }
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val title = data["title"] ?: "New parking report"
        val registration = data["registration"] ?: "Your vehicle"
        val body = "$registration · ${data["body"] ?: "A visitor sent a parking report."}"
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("openParkingAlerts", true)
            putExtra("reportId", data["reportId"])
            putExtra("qrToken", data["token"])
        }
        val pending = PendingIntent.getActivity(this, data["reportId"]?.hashCode() ?: System.currentTimeMillis().toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        manager.notify(data["reportId"]?.hashCode() ?: System.currentTimeMillis().toInt(), notification)
    }
    private fun showHighAlert(title: String, body: String, reportId: String?) {
        val manager = getSystemService(NotificationManager::class.java)
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "High-level vehicle alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Urgent alerts sent by visitors scanning your ParkMate QR sticker"
                enableVibration(true)
                setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
        val fullScreenIntent = Intent(this, HighAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("title", title)
            putExtra("body", body)
        }
        val pendingIntent = PendingIntent.getActivity(this, reportId?.hashCode() ?: System.currentTimeMillis().toInt(), fullScreenIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setVibrate(longArrayOf(0, 700, 300, 700, 300, 900))
            .setFullScreenIntent(pendingIntent, true)
            .setContentIntent(pendingIntent)
            .apply { if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) setSound(sound) }
            .build()
        manager.notify(reportId?.hashCode() ?: System.currentTimeMillis().toInt(), notification)
    }

    companion object {
        private const val CHANNEL_ID = "parkmate_high_level_alerts_v2"
    }
}
