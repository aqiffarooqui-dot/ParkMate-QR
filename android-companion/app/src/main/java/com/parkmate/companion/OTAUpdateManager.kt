package com.parkmate.companion

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

object OTAUpdateManager {
    private const val MANIFEST = "https://parkmate-qr.web.app/version.json"
    private const val PREFS = "parkmate_ota"
    private const val KEY_DOWNLOAD_ID = "download_id"
    private const val KEY_VERSION = "download_version"
    private const val KEY_SHA256 = "download_sha256"
    private val worker = Executors.newSingleThreadExecutor()

    fun check(activity: Activity) {
        worker.execute {
            try {
                val connection = URL(MANIFEST).openConnection() as HttpURLConnection
                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                connection.setRequestProperty("Cache-Control", "no-cache")
                val manifest = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                connection.disconnect()

                val latest = manifest.optInt("versionCode", 0)
                val apkUrl = manifest.optString("apkUrl")
                val expectedHash = manifest.optString("sha256")
                val minSupported = manifest.optInt("minSupportedVersionCode", 1)
                val installed = installedVersionCode(activity)

                if (latest <= 0 || latest <= installed) {
                    activity.getSharedPreferences(PREFS, 0).edit().clear().apply()
                    return@execute
                }
                if (installed < minSupported) {
                    activity.runOnUiThread {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            AlertDialog.Builder(activity)
                                .setTitle("ParkMate update required")
                                .setMessage("Your installed version is no longer supported. Please update ParkMate to continue.")
                                .setPositiveButton("OK", null)
                                .show()
                        }
                    }
                    return@execute
                }
                if (!apkUrl.startsWith("https://github.com/aqiffarooqui-dot/ParkMate-QR/releases/") ||
                    !expectedHash.matches(Regex("[a-fA-F0-9]{64}"))) return@execute

                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    resumeOrStartDownload(activity, latest, apkUrl, expectedHash)
                }
            } catch (_: Exception) {
                // OTA is best-effort: network or manifest errors must never block app startup.
            }
        }
    }

    private fun installedVersionCode(activity: Activity): Int {
        val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
    }

    private fun resumeOrStartDownload(activity: Activity, version: Int, url: String, hash: String) {
        val prefs = activity.getSharedPreferences(PREFS, 0)
        val savedId = prefs.getLong(KEY_DOWNLOAD_ID, -1L)
        val savedVersion = prefs.getInt(KEY_VERSION, 0)

        if (savedId > 0 && savedVersion == version) {
            val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val status = getDownloadStatus(manager, savedId)
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    installDownloadedApk(activity, savedId, hash)
                    return
                }
                DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED -> {
                    registerCompletionReceiver(activity, savedId, hash)
                    return
                }
            }
        }

        prefs.edit().remove(KEY_DOWNLOAD_ID).remove(KEY_VERSION).remove(KEY_SHA256).apply()
        startDownload(activity, version, url, hash)
    }

    private fun getDownloadStatus(manager: DownloadManager, id: Long): Int? {
        return try {
            manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) else null
            }
        } catch (_: Exception) { null }
    }

    private fun startDownload(activity: Activity, version: Int, url: String, hash: String) {
        val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("ParkMate update")
            .setDescription("Downloading version $version")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, "parkmate-$version.apk")
        val id = manager.enqueue(request)
        activity.getSharedPreferences(PREFS, 0).edit()
            .putLong(KEY_DOWNLOAD_ID, id)
            .putInt(KEY_VERSION, version)
            .putString(KEY_SHA256, hash)
            .apply()
        registerCompletionReceiver(activity, id, hash)
        Toast.makeText(activity, "ParkMate update downloading", Toast.LENGTH_LONG).show()
    }

    private fun registerCompletionReceiver(activity: Activity, downloadId: Long, hash: String) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != downloadId) return
                try {
                    activity.unregisterReceiver(this)
                } catch (_: Exception) { }
                if (activity.isFinishing || activity.isDestroyed) return
                installDownloadedApk(activity, downloadId, hash)
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                activity.registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                activity.registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
            }
        } catch (_: Exception) { }
    }

    private fun installDownloadedApk(activity: Activity, downloadId: Long, expectedHash: String) {
        try {
            val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            check(getDownloadStatus(manager, downloadId) == DownloadManager.STATUS_SUCCESSFUL) { "Download is not complete yet" }
            val uri = manager.getUriForDownloadedFile(downloadId) ?: error("Downloaded APK not found")
            val digest = MessageDigest.getInstance("SHA-256")
            activity.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            } ?: error("Cannot read downloaded APK")
            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            check(actualHash.equals(expectedHash, ignoreCase = true)) { "APK checksum verification failed" }

            if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
                AlertDialog.Builder(activity)
                    .setTitle("Allow ParkMate updates")
                    .setMessage("Enable 'Install unknown apps' for ParkMate. After enabling it, reopen ParkMate to continue the update.")
                    .setPositiveButton("Open settings") { _, _ ->
                        activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")))
                    }
                    .setNegativeButton("Later", null)
                    .show()
                return
            }

            val installIntent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(installIntent)
        } catch (error: Exception) {
            activity.getSharedPreferences(PREFS, 0).edit()
                .remove(KEY_DOWNLOAD_ID).remove(KEY_VERSION).remove(KEY_SHA256).apply()
            Toast.makeText(activity, error.localizedMessage ?: "ParkMate update failed", Toast.LENGTH_LONG).show()
        }
    }
}
