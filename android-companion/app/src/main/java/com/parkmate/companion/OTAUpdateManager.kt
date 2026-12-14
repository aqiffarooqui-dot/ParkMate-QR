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
    private val worker = Executors.newSingleThreadExecutor()
    fun check(activity: Activity) {
        worker.execute {
            try {
                val c = URL(MANIFEST).openConnection() as HttpURLConnection
                c.connectTimeout = 10000; c.readTimeout = 10000
                val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() }); c.disconnect()
                val latest = j.optInt("versionCode")
                val installed = activity.packageManager.getPackageInfo(activity.packageName, 0).longVersionCode.toInt()
                val apk = j.optString("apkUrl"); val hash = j.optString("sha256")
                if (latest <= installed || !apk.startsWith("https://github.com/") || !hash.matches(Regex("[a-fA-F0-9]{64}"))) return@execute
                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    val prefs = activity.getSharedPreferences("parkmate_ota", 0)
                    if (prefs.getInt("queued", 0) >= latest) return@runOnUiThread
                    AlertDialog.Builder(activity).setTitle("ParkMate update available")
                        .setMessage("Version ${j.optString("versionName")} is ready. Download the update, then approve installation in Android.")
                        .setNegativeButton("Later", null)
                        .setPositiveButton("Download") { _, _ -> prefs.edit().putInt("queued", latest).apply(); download(activity, latest, apk, hash) }.show()
                }
            } catch (_: Exception) { }
        }
    }
    private fun download(a: Activity, version: Int, url: String, expected: String) {
        val dm = a.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = dm.enqueue(DownloadManager.Request(Uri.parse(url)).setTitle("ParkMate update")
            .setDescription("Downloading version $version").setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(a, Environment.DIRECTORY_DOWNLOADS, "parkmate-$version.apk"))
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != id) return
                try {
                    dm.query(DownloadManager.Query().setFilterById(id)).use { cur ->
                        check(cur.moveToFirst() && cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) == DownloadManager.STATUS_SUCCESSFUL) { "Download failed" }
                    }
                    val uri = dm.getUriForDownloadedFile(id) ?: error("APK not found")
                    val digest = MessageDigest.getInstance("SHA-256")
                    a.contentResolver.openInputStream(uri)!!.use { input ->
                        val b = ByteArray(8192); while (true) { val n=input.read(b); if(n<0) break; digest.update(b,0,n) }
                    }
                    check(digest.digest().joinToString("") { "%02x".format(it) }.equals(expected, true)) { "APK checksum mismatch" }
                    if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
                        AlertDialog.Builder(a).setMessage("Allow ParkMate to install updates in Android settings.")
                            .setPositiveButton("Settings") { _, _ -> a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}"))) }
                            .setNegativeButton("Later", null).show()
                    } else a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    a.getSharedPreferences("parkmate_ota", 0).edit().remove("queued").apply()
                    Toast.makeText(a, e.localizedMessage ?: "Update failed", Toast.LENGTH_LONG).show()
                } finally { try { a.unregisterReceiver(this) } catch (_: Exception) {} }
            }
        }
        if (Build.VERSION.SDK_INT >= 33) a.registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_NOT_EXPORTED)
        else a.registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
        Toast.makeText(a, "ParkMate update downloading", Toast.LENGTH_LONG).show()
    }
}
