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
    private const val KEY_DISMISSED_VERSION = "dismissed_version"
    private const val KEY_WHATS_NEW_VERSION = "whats_new_version"
    private val worker = Executors.newSingleThreadExecutor()

    /** Startup check is quiet when the user has already chosen Later; manual checks always show the result. */
    fun check(activity: Activity, manual: Boolean = false) {
        worker.execute {
            try {
                val connection = URL(MANIFEST).openConnection() as HttpURLConnection
                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                connection.setRequestProperty("Cache-Control", "no-cache")
                connection.setRequestProperty("Pragma", "no-cache")
                val manifest = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                connection.disconnect()

                val latest = manifest.optInt("versionCode", 0)
                val latestName = manifest.optString("versionName", "new version")
                val apkUrl = manifest.optString("apkUrl")
                val expectedHash = manifest.optString("sha256")
                val minSupported = manifest.optInt("minSupportedVersionCode", 1)
                val installed = installedVersionCode(activity)
                val prefs = activity.getSharedPreferences(PREFS, 0)

                if (latest <= 0) return@execute
                if (latest <= installed) {
                    activity.runOnUiThread {
                        if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                        showWhatsNewIfNeeded(activity, manifest, latest, latestName)
                        if (manual) Toast.makeText(activity, "ParkMate is up to date.", Toast.LENGTH_LONG).show()
                    }
                    return@execute
                }
                if (installed < minSupported) {
                    activity.runOnUiThread {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            AlertDialog.Builder(activity)
                                .setTitle("ParkMate update required")
                                .setMessage("Your installed version is no longer supported. Update to version $latestName to continue.")
                                .setPositiveButton("Download now") { _, _ ->
                                    if (isValidUpdate(apkUrl, expectedHash)) resumeOrStartDownload(activity, latest, apkUrl, expectedHash)
                                }
                                .setNegativeButton("Later", null)
                                .show()
                        }
                    }
                    return@execute
                }
                if (!isValidUpdate(apkUrl, expectedHash)) return@execute
                if (!manual && prefs.getInt(KEY_DISMISSED_VERSION, 0) == latest) return@execute

                val notes = manifest.optString("releaseNotes", "").ifBlank { "Bug fixes and improvements." }
                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    AlertDialog.Builder(activity)
                        .setTitle("ParkMate $latestName is available")
                        .setMessage("WHAT'S NEW\n\n$notes\n\nWould you like to download this update now?")
                        .setPositiveButton("Download now") { _, _ ->
                            prefs.edit().remove(KEY_DISMISSED_VERSION).apply()
                            resumeOrStartDownload(activity, latest, apkUrl, expectedHash)
                        }
                        .setNegativeButton("Later") { _, _ ->
                            prefs.edit().putInt(KEY_DISMISSED_VERSION, latest).apply()
                        }
                        .setNeutralButton("Not now", null)
                        .show()
                }
            } catch (_: Exception) {
                if (manual) activity.runOnUiThread {
                    if (!activity.isFinishing && !activity.isDestroyed)
                        AlertDialog.Builder(activity).setTitle("Could not check updates")
                            .setMessage("Please check your internet connection and try again.")
                            .setPositiveButton("OK", null).show()
                }
                // Update checks never block app startup.
            }
        }
    }

    private fun isValidUpdate(url: String, hash: String): Boolean =
        url.startsWith("https://github.com/aqiffarooqui-dot/ParkMate-QR/releases/") &&
            hash.matches(Regex("[a-fA-F0-9]{64}"))

    private fun showWhatsNewIfNeeded(activity: Activity, manifest: JSONObject, installed: Int, versionName: String) {
        val prefs = activity.getSharedPreferences(PREFS, 0)
        if (prefs.getInt(KEY_WHATS_NEW_VERSION, 0) >= installed) return
        val notes = manifest.optString("releaseNotes", "").ifBlank { "Bug fixes and improvements." }
        AlertDialog.Builder(activity)
            .setTitle("What's new in ParkMate $versionName")
            .setMessage(notes)
            .setPositiveButton("Got it") { _, _ -> prefs.edit().putInt(KEY_WHATS_NEW_VERSION, installed).apply() }
            .setOnCancelListener { prefs.edit().putInt(KEY_WHATS_NEW_VERSION, installed).apply() }
            .show()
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
            when (getDownloadStatus(manager, savedId)) {
                DownloadManager.STATUS_SUCCESSFUL -> { installDownloadedApk(activity, savedId, hash); return }
                DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED -> {
                    registerCompletionReceiver(activity, savedId, hash); return
                }
            }
        }
        prefs.edit().remove(KEY_DOWNLOAD_ID).remove(KEY_VERSION).remove(KEY_SHA256).apply()
        startDownload(activity, version, url, hash)
    }

    private fun getDownloadStatus(manager: DownloadManager, id: Long): Int? = try {
        manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) else null
        }
    } catch (_: Exception) { null }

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
            .putLong(KEY_DOWNLOAD_ID, id).putInt(KEY_VERSION, version).putString(KEY_SHA256, hash).apply()
        registerCompletionReceiver(activity, id, hash)
        Toast.makeText(activity, "ParkMate update downloading", Toast.LENGTH_LONG).show()
    }

    private fun registerCompletionReceiver(activity: Activity, downloadId: Long, hash: String) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != downloadId) return
                try { activity.unregisterReceiver(this) } catch (_: Exception) { }
                if (activity.isFinishing || activity.isDestroyed) return
                installDownloadedApk(activity, downloadId, hash)
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= 33) activity.registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_NOT_EXPORTED)
            else {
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
                while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
            } ?: error("Cannot read downloaded APK")
            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            check(actualHash.equals(expectedHash, ignoreCase = true)) { "APK checksum verification failed" }
            if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
                AlertDialog.Builder(activity).setTitle("Allow ParkMate updates")
                    .setMessage("Enable 'Install unknown apps' for ParkMate. After enabling it, reopen ParkMate to continue the update.")
                    .setPositiveButton("Open settings") { _, _ ->
                        activity.startActivity(Intent(Settings.ACTION_MANAGE_APP_UNKNOWN_SOURCES, Uri.parse("package:${activity.packageName}")))
                    }.setNegativeButton("Later", null).show()
                return
            }
            val installIntent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(installIntent)
        } catch (error: Exception) {
            activity.getSharedPreferences(PREFS, 0).edit().remove(KEY_DOWNLOAD_ID).remove(KEY_VERSION).remove(KEY_SHA256).apply()
            Toast.makeText(activity, error.localizedMessage ?: "ParkMate update failed", Toast.LENGTH_LONG).show()
        }
    }
}
