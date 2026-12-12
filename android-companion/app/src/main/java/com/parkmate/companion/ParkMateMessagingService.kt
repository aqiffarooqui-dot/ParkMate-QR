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
        when (message.data["kind"]) {\n            "HIGH_LEVEL_ALERT" -> {\n                val title = message.data["title"] ?: "Urgent vehicle alert"\n                val body = message.data["body"] ?: "Someone needs your immediate attention."\n                val registration = message.data["registration"] ?: "Your vehicle"\n                val reportId = message.data["reportId"]\n                if (!reportId.isNullOrBlank()) {\n                    val prefs = getSharedPreferences("parkmate_alert_dedupe", MODE_PRIVATE)\n                    val key = "report_$reportId"\n                    if (prefs.getBoolean(key, false)) return\n                    prefs.edit().putBoolean(key, true).apply()\n                }\n                showHighAlert(title, "$registration · $body", reportId)\n            }\n            "CHAT_MESSAGE" -> showChatNotification(message.data)\n            else -> return\n        }\n    }\n\n    private fun showChatNotification(data: Map<String, String>) {\n        val manager = getSystemService(NotificationManager::class.java)\n        val channelId = "parkmate_chat_messages"\n        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {\n            val channel = NotificationChannel(channelId, "ParkMate chat messages", NotificationManager.IMPORTANCE_HIGH).apply {\n                description = "New messages from people contacting your vehicle through its QR code"\n                enableVibration(true)\n                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())\n            }\n            manager.createNotificationChannel(channel)\n        }\n        val registration = data["registration"] ?: "Your vehicle"\n        val title = data["title"] ?: "New ParkMate message"\n        val body = "$registration · ${data["body"] ?: "A visitor sent you a message."}"\n        val openApp = Intent(this, MainActivity::class.java).apply {\n            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP\n            putExtra("openChat", true)\n            putExtra("chatToken", data["token"])\n            putExtra("chatThreadId", data["threadId"])\n        }\n        val pending = PendingIntent.getActivity(this, (data["threadId"] ?: registration).hashCode(), openApp, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)\n        val notification = NotificationCompat.Builder(this, channelId)\n            .setSmallIcon(android.R.drawable.sym_action_chat)\n            .setContentTitle(title)\n            .setContentText(body)\n            .setStyle(NotificationCompat.BigTextStyle().bigText(body))\n            .setPriority(NotificationCompat.PRIORITY_HIGH)\n            .setAutoCancel(true)\n            .setContentIntent(pending)\n            .build()\n        manager.notify((data["threadId"] ?: registration).hashCode(), notification)\n    }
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

    private fun showHighAlert(title: String, body: String, reportId: String?) {
        val manager = getSystemService(NotificationManager::class.java)
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "High-level vehicle alerts", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent alerts sent by visitors scanning your ParkMate QR sticker"
                enableVibration(true)
                setSound(sound, AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build())
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }

        val fullScreenIntent = Intent(this, HighAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("title", title)
            putExtra("body", body)
        }
        val pendingIntent = PendingIntent.getActivity(
            this, reportId?.hashCode() ?: System.currentTimeMillis().toInt(), fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setVibrate(longArrayOf(0, 700, 300, 700, 300, 900))
            .setFullScreenIntent(pendingIntent, true)
            .setContentIntent(pendingIntent)
            .apply { if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) setSound(sound) }
            .build()
        manager.notify(reportId?.hashCode() ?: System.currentTimeMillis().toInt(), notification)
    }

    companion object {
        private const val CHANNEL_ID = "parkmate_high_level_alerts"
    }
}
