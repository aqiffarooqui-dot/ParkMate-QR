package com.parkmate.companion

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationManager
import android.app.NotificationChannel
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.content.ActivityNotFoundException
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import java.util.UUID
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.net.Uri
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.content.ContentValues
import android.provider.MediaStore
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.firestore.FirebaseFirestore
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.PageRange
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.graphics.pdf.PdfDocument
import android.graphics.RectF
import java.io.FileOutputStream

var Ink by mutableStateOf(Color(0xFF080F1D))
var Panel by mutableStateOf(Color(0xB31A2B48))
var PanelSoft by mutableStateOf(Color(0xCC263D60))
var Lime by mutableStateOf(Color(0xFFC7F36B))
var Mint by mutableStateOf(Color(0xFF62DFFF))
var Muted by mutableStateOf(Color(0xFF9BAABD))
private var ThemeCardRadius by mutableStateOf(22.dp)
private var ThemeHeroColors by mutableStateOf(listOf(Color(0xFF31495E), Color(0xFF172B3E), Color(0xFF183D3C)))
private var ThemeSurfaceBorder by mutableStateOf(Color(0x665CAEFF))
private var ThemeIsLight by mutableStateOf(false)
var PrimaryText by mutableStateOf(Color(0xFFEAF0F8))
private var ThemeOutline by mutableStateOf(Color.White)

private var ThemeIsGlass by mutableStateOf(false)
private var ThemeIsFlow by mutableStateOf(false)
private var ThemeIsAurora by mutableStateOf(false)
private var ThemeIsObsidian by mutableStateOf(false)
private var ThemeIsEmber by mutableStateOf(false)
private var ThemeIsOpal by mutableStateOf(false)

private fun applyParkMatePalette(name: String) {
    ThemeIsGlass = name == "iOS Colour"
    ThemeIsFlow = false
    ThemeIsAurora = name == "Aurora"
    ThemeIsObsidian = false
    ThemeIsEmber = false
    ThemeIsOpal = name == "One UI"
    when (name) {
        "iOS Colour" -> {
            Ink = Color(0xFF17152B); Panel = Color(0xA83B4775); PanelSoft = Color(0xC84D5F91)
            Lime = Color(0xFFFFB7D5); Mint = Color(0xFF8DEBFA); Muted = Color(0xFFE0DDF2)
            ThemeCardRadius = 30.dp
            ThemeHeroColors = listOf(Color(0xFFEE83B5), Color(0xFF8D82E8), Color(0xFF48C8DE))
            ThemeSurfaceBorder = Color(0x99F6DFFF); ThemeIsLight = false
            PrimaryText = Color(0xFFFFF9FF); ThemeOutline = Color(0xFFF7E9FF)
        }
        "One UI" -> {
            Ink = Color(0xFFF4F6FA); Panel = Color(0xFFFFFFFF); PanelSoft = Color(0xFFEAF0F9)
            Lime = Color(0xFF1769E8); Mint = Color(0xFF42A5F5); Muted = Color(0xFF65748B)
            ThemeCardRadius = 28.dp
            ThemeHeroColors = listOf(Color(0xFFE5F0FF), Color(0xFFF4F8FF), Color(0xFFDCEBFF))
            ThemeSurfaceBorder = Color(0xFFD8E4F5); ThemeIsLight = true
            PrimaryText = Color(0xFF17243A); ThemeOutline = Color(0xFF8AA8D5)
        }
        "Aurora" -> {
            Ink = Color(0xFF101629); Panel = Color(0xE0253551); PanelSoft = Color(0xFF304766)
            Lime = Color(0xFF8CE8D7); Mint = Color(0xFFB9A8FF); Muted = Color(0xFFAEBBD2)
            ThemeCardRadius = 25.dp; ThemeHeroColors = listOf(Color(0xFF277C82), Color(0xFF4C3B7A), Color(0xFF172B4B))
            ThemeSurfaceBorder = Color(0x665DE5D5); ThemeIsLight = false
            PrimaryText = Color(0xFFF3F7FF); ThemeOutline = Color(0xFF9BE9E6)
        }
        else -> {
            Ink = Color(0xFFF8F9FB); Panel = Color(0xFFFFFFFF); PanelSoft = Color(0xFFF1F3F6)
            Lime = Color(0xFF26384D); Mint = Color(0xFF344B63); Muted = Color(0xFF6C7886)
            ThemeCardRadius = 14.dp; ThemeHeroColors = listOf(Color(0xFFFFFFFF), Color(0xFFF8F9FB), Color(0xFFF0F2F5))
            ThemeSurfaceBorder = Color(0xFFE4E8ED); ThemeIsLight = true
            PrimaryText = Color(0xFF17212F); ThemeOutline = Color(0xFF26384D)
        }
    }
}
private fun applyParkMateAppearanceMode(dark: Boolean) {
    ThemeIsLight = !dark
    if (dark) {
        Ink = Color(0xFF0B1020)
        Panel = if (ThemeIsGlass) Color(0xA82A3B55) else Color(0xFF172238)
        PanelSoft = if (ThemeIsGlass) Color(0xC83A506D) else Color(0xFF22314A)
        Muted = Color(0xFFADBBD0)
        PrimaryText = Color(0xFFF4F7FC)
        ThemeOutline = Color(0xFFDCE8F8)
        ThemeHeroColors = when {
            ThemeIsAurora -> listOf(Color(0xFF205B68), Color(0xFF403568), Color(0xFF14253E))
            ThemeIsGlass -> listOf(Color(0xFF6F91B5), Color(0xFF263E5C), Color(0xFF172A43))
            else -> listOf(Color(0xFF24334D), Color(0xFF18243A), Color(0xFF111B2E))
        }
    } else {
        Ink = Color(0xFFF4F6FA)
        Panel = if (ThemeIsGlass) Color(0xD9FFFFFF) else Color(0xFFFFFFFF)
        PanelSoft = Color(0xFFE9EDF4)
        Muted = Color(0xFF68758A)
        PrimaryText = Color(0xFF1D293B)
        ThemeOutline = Color(0xFF65758D)
        ThemeHeroColors = when {
            ThemeIsAurora -> listOf(Color(0xFFE0F6F2), Color(0xFFECE7FF), Color(0xFFF5F7FC))
            ThemeIsGlass -> listOf(Color(0xFFEAF3FF), Color(0xFFD9E8F8), Color(0xFFF7FAFF))
            else -> listOf(Color(0xFFFFFFFF), Color(0xFFF3F5F9), Color(0xFFE9EDF4))
        }
    }
}

@Composable
private fun NativeSettingsAction(
    title: String,
    description: String,
    actionLabel: String,
    onClick: () -> Unit,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(description, color = Muted, fontSize = 11.sp)
        }
        TextButton(onClick = onClick) {
            Text(actionLabel, color = if (highlight) Lime else Mint, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
    }
}

class MainActivity : ComponentActivity() {
    var activityResumed by mutableStateOf(false)
        private set
    var notificationDestination by mutableIntStateOf(0)
        private set

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        notificationDestination = when {
            intent.getBooleanExtra("openChat", false) -> 16
            intent.getBooleanExtra("openInbox", false) -> 16
            else -> 0
        }
    }

    override fun onResume() {
        super.onResume()
        activityResumed = true
    }

    override fun onPause() {
        activityResumed = false
        super.onPause()
    }

    private fun printStickerAtExactSize(bitmap: Bitmap) {
        val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize("PARKMATE_3_5_IN", "ParkMate 3.5 x 3.5 inch", 3500, 3500))
            .setResolution(PrintAttributes.Resolution("PARKMATE_300_DPI", "ParkMate 300 DPI", 300, 300))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal.isCanceled) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("ParkMate-3.5-inch-sticker.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal,
                callback: WriteResultCallback
            ) {
                val document = PdfDocument()
                try {
                    if (cancellationSignal.isCanceled) {
                        callback.onWriteCancelled()
                        return
                    }
                    val page = document.startPage(
                        PdfDocument.PageInfo.Builder(252, 252, 1).create()
                    )
                    page.canvas.drawBitmap(bitmap, null, RectF(0f, 0f, 252f, 252f), null)
                    document.finishPage(page)
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        document.writeTo(output)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (error: Exception) {
                    callback.onWriteFailed(error.localizedMessage ?: "Could not create the sticker PDF.")
                } finally {
                    document.close()
                }
            }
        }
        printManager.print("ParkMate 3.5 x 3.5 inch sticker", adapter, attributes)
    }

    private fun schedulePremiumAlertReminder(token: String, reportId: String, registration: String, message: String, createdAt: Long, uid: String) {
        val db = FirebaseFirestore.getInstance()
        val tasks = listOf(
            db.collection("subscriptions").document(uid).get(),
            db.collection("appConfig").document("featureFlags").get(),
            db.collection("userFeatureAccess").document(uid).get()
        )
        Tasks.whenAllSuccess<com.google.firebase.firestore.DocumentSnapshot>(tasks)
            .addOnSuccessListener { docs ->
                @Suppress("UNCHECKED_CAST")
                val flags = docs[1].get("flags") as? Map<String, Any> ?: emptyMap()
                @Suppress("UNCHECKED_CAST")
                val overrides = docs[2].get("overrides") as? Map<String, Any> ?: emptyMap()
                if (nativeHasPremiumFeature("emergencyAlerts", docs[0], flags, overrides)) {
                    PremiumAlertReminderReceiver.schedule(this, token, reportId, registration, message, createdAt)
                } else {
                    PremiumAlertReminderReceiver.cancel(this, token, reportId)
                }
            }
    }

    private fun showForegroundUrgentAlert(registration: String, message: String, reportId: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val alertPrefs = getSharedPreferences("parkmate_alert_dedupe", Context.MODE_PRIVATE)
        val dedupeKey = "report_$reportId"
        if (alertPrefs.getBoolean(dedupeKey, false)) return
        alertPrefs.edit().putBoolean(dedupeKey, true).apply()

        val manager = getSystemService(NotificationManager::class.java)
        val channelId = "parkmate_high_level_alerts_v2"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            manager.createNotificationChannel(
                NotificationChannel(channelId, "High-level vehicle alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Urgent alerts sent by visitors scanning your ParkMate QR sticker"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 700, 300, 700, 300, 900)
                    setSound(
                        alarmSound,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                }
            )
        }

        val title = "Urgent vehicle alert"
        val body = "$registration · $message"
        val alertIntent = Intent(this, HighAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("title", title)
            putExtra("body", body)
        }
        val pendingIntent = PendingIntent.getActivity(
            this, reportId.hashCode(), alertIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setFullScreenIntent(pendingIntent, true)
            .setContentIntent(pendingIntent)
            .build()
        manager.notify(reportId.hashCode(), notification)
    }

    private fun showBackgroundChatNotification(registration: String, message: String, token: String, threadId: String) {
        if (activityResumed) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = getSystemService(NotificationManager::class.java)
        val channelId = "parkmate_chat_messages_v3"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) manager.createNotificationChannel(
            NotificationChannel(channelId, "ParkMate message notifications", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Heads-up alerts for new messages sent from your vehicle QR page"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 150, 250)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
            }
        )
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("openChat", true)
            putExtra("chatToken", token)
            putExtra("chatThreadId", threadId)
        }
        val pending = PendingIntent.getActivity(this, threadId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val body = "$registration · $message"
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle("New ParkMate message")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVibrate(longArrayOf(0, 250, 150, 250))
            .setTicker("New ParkMate message")
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(pending)
            .apply { if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)) }
            .build()
        manager.notify(threadId.hashCode(), notification)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4201)
        }
        if (Build.VERSION.SDK_INT >= 34 &&
            !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        ) {
            AlertDialog.Builder(this)
                .setTitle("Enable urgent full-screen alerts")
                .setMessage("Allow ParkMate to show an urgent visitor alert over the lock screen. If this access is unavailable, Android will show a high-priority notification instead.")
                .setNegativeButton("Later", null)
                .setPositiveButton("Open settings") { _, _ ->
                    startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
                }
                .show()
        }
        OTAUpdateManager.check(this)
        setContent { ParkMateApp() }
    }

    @Composable
    private fun ParkMateApp() {
        val context = LocalContext.current
        val launchActivity = context as? MainActivity
        var selectedTheme by remember {
            mutableStateOf(
                context.getSharedPreferences("parkmate_preferences", Context.MODE_PRIVATE)
                    .getString("theme", "Mono Minimal")
                    .let { saved -> when (saved) { "Liquid Glass" -> "iOS Colour"; "Opal" -> "One UI"; in setOf("Mono Minimal", "iOS Colour", "Aurora", "One UI") -> saved ?: "Mono Minimal"; else -> "Mono Minimal" } }
            )
        }
        var appearanceMode by remember {
            mutableStateOf(context.getSharedPreferences("parkmate_preferences", Context.MODE_PRIVATE).getString("appearance_mode", "system") ?: "system")
        }
        val systemDark = isSystemInDarkTheme()
        LaunchedEffect(selectedTheme, appearanceMode, systemDark) {
            applyParkMatePalette(selectedTheme)
            val useDark = when (appearanceMode) { "light" -> false; "dark" -> true; else -> systemDark }
            applyParkMateAppearanceMode(useDark)
            launchActivity?.window?.let { window ->
                window.statusBarColor = Ink.toArgb()
                window.navigationBarColor = Ink.toArgb()
                window.decorView.systemUiVisibility = if (ThemeIsLight) {
                    android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                } else 0
            }
        }
        var tab by remember { mutableStateOf(if (launchActivity?.intent?.getBooleanExtra("openChat", false) == true) 16 else if (launchActivity?.intent?.getBooleanExtra("openInbox", false) == true) 16 else 0) }
        var requestedChatConversationId by remember { mutableStateOf<String?>(null) }
        var inboxUnreadCount by remember { mutableIntStateOf(0) }
        var tabHistory by remember { mutableStateOf(listOf(tab)) }
        LaunchedEffect(tab) { if (tabHistory.lastOrNull() != tab) tabHistory = tabHistory + tab }
        LaunchedEffect(Unit) {
            launchActivity?.intent?.removeExtra("openChat")
            launchActivity?.intent?.removeExtra("openInbox")
        }
        LaunchedEffect(launchActivity?.notificationDestination) {
            val destination = launchActivity?.notificationDestination ?: 0
            if (destination != 0) {
                tab = destination
                launchActivity?.notificationDestination = 0
            }
        }
        var showExitDialog by remember { mutableStateOf(false) }
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        var signedInUser by remember { mutableStateOf(auth.currentUser) }
        var accountAccessReady by remember { mutableStateOf(auth.currentUser == null) }
        var isAdmin by remember { mutableStateOf(false) }
        var premiumThemesUnlocked by remember { mutableStateOf(false) }
        var showThemePaywall by remember { mutableStateOf(false) }
        DisposableEffect(signedInUser?.uid) {
            val uid = signedInUser?.uid
            if (uid == null) { premiumThemesUnlocked = false; onDispose { } }
            else {
                var subscription: com.google.firebase.firestore.DocumentSnapshot? = null
                var flags: Map<String, Any> = emptyMap()
                var overrides: Map<String, Any> = emptyMap()
                fun refreshThemeAccess() { premiumThemesUnlocked = nativeHasPremiumFeature("personalization", subscription, flags, overrides) }
                val subscriptionListener = db.collection("subscriptions").document(uid).addSnapshotListener { snap, _ -> subscription = snap; refreshThemeAccess() }
                val flagsListener = db.collection("appConfig").document("featureFlags").addSnapshotListener { snap, _ ->
                    @Suppress("UNCHECKED_CAST")
                    flags = snap?.get("flags") as? Map<String, Any> ?: emptyMap()
                    refreshThemeAccess()
                }
                val overridesListener = db.collection("userFeatureAccess").document(uid).addSnapshotListener { snap, _ ->
                    @Suppress("UNCHECKED_CAST")
                    overrides = snap?.get("overrides") as? Map<String, Any> ?: emptyMap()
                    refreshThemeAccess()
                }
                onDispose { subscriptionListener.remove(); flagsListener.remove(); overridesListener.remove() }
            }
        }
        DisposableEffect(auth) {
            val listener = FirebaseAuth.AuthStateListener { state -> signedInUser = state.currentUser; accountAccessReady = state.currentUser == null }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
        DisposableEffect(signedInUser?.uid) {
            val uid = signedInUser?.uid
            if (uid == null) {
                accountAccessReady = true
                onDispose { }
            } else {
                accountAccessReady = false
                val accessListener = db.collection("accountAccess").document(uid)
                    .addSnapshotListener { access, error ->
                        if (error != null || access == null) {
                            android.util.Log.e("ParkMateAccess", "Could not verify account access: ${error?.message}")
                            accountAccessReady = false
                        } else if (access.exists() && access.getBoolean("enabled") == false) {
                            android.util.Log.w("ParkMateAccess", "Account access disabled by administrator; signing out.")
                            accountAccessReady = true
                            auth.signOut()
                        } else {
                            accountAccessReady = true
                        }
                    }
                onDispose { accessListener.remove() }
            }
        }
        LaunchedEffect(signedInUser?.uid, accountAccessReady) {
            val uid = signedInUser?.uid ?: return@LaunchedEffect
            if (!accountAccessReady) return@LaunchedEffect
            FirebaseMessaging.getInstance().token
                .addOnSuccessListener { token ->
                    db.collection("users").document(uid).collection("devices").document(token)
                        .set(mapOf(
                            "fcmToken" to token,
                            "updatedAt" to System.currentTimeMillis()
                        ))
                        .addOnSuccessListener { android.util.Log.i("ParkMatePush", "FCM device token registered for signed-in user.") }
                        .addOnFailureListener { error -> android.util.Log.e("ParkMatePush", "FCM token registration failed: ${error.message}", error) }
                }
                .addOnFailureListener { error -> android.util.Log.e("ParkMatePush", "Unable to obtain FCM registration token: ${error.message}", error) }
            val profileRef = db.collection("userProfiles").document(uid)
            profileRef.get().addOnSuccessListener { profile ->
                val now = System.currentTimeMillis()
                val values = mapOf("uid" to uid, "email" to (signedInUser?.email ?: ""), "displayName" to (signedInUser?.displayName ?: ""), "updatedAt" to now)
                if (profile.exists()) profileRef.update(values)
                else profileRef.set(values + ("createdAt" to now))
            }
        }
        DisposableEffect(signedInUser?.uid) {
            val uid = signedInUser?.uid
            if (uid == null) {
                onDispose { }
            } else {
                val reportListeners = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()
                var vehicleListener: com.google.firebase.firestore.ListenerRegistration? = null
                vehicleListener = db.collection("users").document(uid).collection("vehicles")
                    .addSnapshotListener { vehiclesSnapshot, vehicleError ->
                        if (vehicleError != null || vehiclesSnapshot == null) return@addSnapshotListener
                        reportListeners.forEach { it.remove() }
                        reportListeners.clear()
                        vehiclesSnapshot.documents.forEach { vehicle ->
                            val token = vehicle.getString("qrToken")
                            if (token.isNullOrBlank() || vehicle.getBoolean("qrDisabled") == true) return@forEach
                            var firstSnapshot = true
                            val listener = db.collection("publicVehicles").document(token).collection("reports")
                                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                                .limit(20)
                                .addSnapshotListener { reportsSnapshot, reportError ->
                                    if (reportError != null || reportsSnapshot == null) return@addSnapshotListener
                                    if (firstSnapshot) {
                                        firstSnapshot = false
                                        return@addSnapshotListener
                                    }
                                    reportsSnapshot.documentChanges
                                        .filter { it.type == com.google.firebase.firestore.DocumentChange.Type.ADDED }
                                        .filter { it.document.getString("category") == "HIGH_LEVEL_ALERT" }
                                        .forEach { change ->
                                            val reportId = change.document.id
                                            val reportMessage = change.document.getString("message") ?: "A visitor needs your immediate attention."
                                            val registration = vehicle.getString("registration") ?: "Your vehicle"
                                            showForegroundUrgentAlert(registration, reportMessage, reportId)
                                            schedulePremiumAlertReminder(
                                                token, reportId, registration, reportMessage,
                                                change.document.getLong("createdAt") ?: System.currentTimeMillis(), uid
                                            )
                                        }
                                }
                            reportListeners.add(listener)
                            var firstChatSnapshot = true
                            val chatListener = db.collection("publicVehicles").document(token).collection("chats")
                                .addSnapshotListener { chatsSnapshot, chatError ->
                                    if (chatError != null || chatsSnapshot == null) return@addSnapshotListener
                                    if (firstChatSnapshot) { firstChatSnapshot = false; return@addSnapshotListener }
                                    chatsSnapshot.documentChanges
                                        .filter { it.type == com.google.firebase.firestore.DocumentChange.Type.ADDED || it.type == com.google.firebase.firestore.DocumentChange.Type.MODIFIED }
                                        .filter { it.document.getString("lastSenderRole") == "visitor" }
                                        .forEach { change ->
                                            showBackgroundChatNotification(vehicle.getString("registration") ?: "Your vehicle", change.document.getString("lastMessage") ?: "A visitor sent you a message.", token, change.document.id)
                                        }
                                }
                            reportListeners.add(chatListener)
                        }
                    }
                onDispose {
                    vehicleListener?.remove()
                    reportListeners.forEach { it.remove() }
                }
            }
        }
        DisposableEffect(signedInUser?.uid) {
            val uid = signedInUser?.uid
            if (uid.isNullOrBlank()) {
                isAdmin = false
                onDispose { }
            } else {
                val task = db.collection("adminUsers").document(uid).get()
                task.addOnSuccessListener { isAdmin = it.exists() && it.getBoolean("active") == true }
                task.addOnFailureListener { isAdmin = false }
                onDispose { }
            }
        }
        LaunchedEffect(isAdmin) { if (!isAdmin && (tab == 6 || tab == 9)) tab = 0 }
        BackHandler(enabled = signedInUser != null) {
            if (tabHistory.size > 1) {
                val previousTab = tabHistory[tabHistory.lastIndex - 1]
                tabHistory = tabHistory.dropLast(1)
                tab = previousTab
            } else showExitDialog = true
        }
        if (showExitDialog) AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Exit ParkMate?") },
            text = { Text("Your parking monitor can continue running in the background. Do you want to leave the app?") },
            confirmButton = { TextButton(onClick = { showExitDialog = false; moveTaskToBack(true) }) { Text("Minimise") } },
            dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text("Stay") } }
        )
        MaterialTheme(
            colorScheme = if (ThemeIsLight) lightColorScheme(
                primary = Lime, onPrimary = Color.White, secondary = Mint,
                background = Ink, surface = Panel, onSurface = PrimaryText, onBackground = PrimaryText
            ) else darkColorScheme(
                primary = Lime, onPrimary = Ink, secondary = Mint,
                background = Ink, surface = Panel,
                onSurface = PrimaryText, onBackground = PrimaryText
            )
        ) {
            Scaffold(
                containerColor = Ink,
                bottomBar = {
                    if (signedInUser != null && accountAccessReady) Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = if (ThemeIsFlow) 0.dp else if (ThemeIsGlass) 12.dp else 16.dp, vertical = if (ThemeIsFlow) 0.dp else 6.dp),
                        shape = RoundedCornerShape(if (ThemeIsGlass) 34.dp else if (ThemeIsFlow) 26.dp else 18.dp),
                        color = when { ThemeIsGlass -> Panel.copy(alpha = 0.62f); ThemeIsAurora -> Panel.copy(alpha = 0.94f); ThemeIsOpal -> if (ThemeIsLight) Color.White.copy(alpha = 0.86f) else Panel.copy(alpha = 0.9f); ThemeIsFlow -> Panel; else -> Panel },
                        border = androidx.compose.foundation.BorderStroke(if (ThemeIsGlass || ThemeIsAurora || ThemeIsOpal) 1.4.dp else 1.dp, ThemeSurfaceBorder),
                        shadowElevation = if (ThemeIsGlass) 22.dp else if (ThemeIsAurora) 10.dp else if (ThemeIsOpal || ThemeIsFlow) 0.dp else 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (ThemeIsFlow) 78.dp else 68.dp)
                                .padding(horizontal = if (ThemeIsFlow) 10.dp else 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val destinations = buildList {
                                add(Triple(0, "Home", Icons.Default.Home))
                                add(Triple(16, "Inbox", Icons.Default.Notifications))
                                add(Triple(1, "Garage", Icons.Default.DirectionsCar))
                                add(Triple(15, "Safety", Icons.Default.Security))
                                if (isAdmin) add(Triple(6, "Admin", Icons.Default.Security))
                                add(Triple(7, "Account", Icons.Default.AccountCircle))
                            }
                            destinations.forEach { (destination, label, icon) ->
                                val selected = tab == destination
                                val pillColor by androidx.compose.animation.animateColorAsState(
                                    targetValue = if (selected) Lime else Color.Transparent,
                                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
                                    label = "navigation-pill-color"
                                )
                                val iconSize by androidx.compose.animation.core.animateDpAsState(
                                    targetValue = if (selected) 21.dp else 19.dp,
                                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
                                    label = "navigation-icon-size"
                                )
                                Surface(
                                    onClick = { tab = destination },
                                    modifier = Modifier.weight(1f).height(56.dp),
                                    shape = RoundedCornerShape(if (ThemeIsGlass) 28.dp else if (ThemeIsFlow) 18.dp else 13.dp),
                                    color = if (selected) Lime else if (ThemeIsGlass) Color.White.copy(alpha = 0.055f) else pillColor,
                                    contentColor = if (selected) if (ThemeIsGlass) Color(0xFF17283B) else Ink else Muted
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 1.dp, vertical = 7.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        if (destination == 16) {
                                            BadgedBox(badge = {
                                                if (inboxUnreadCount > 0) Badge {
                                                    Text(if (inboxUnreadCount > 99) "99+" else inboxUnreadCount.toString())
                                                }
                                            }) {
                                                Icon(icon, contentDescription = label, modifier = Modifier.size(iconSize))
                                            }
                                        } else {
                                            Icon(icon, contentDescription = label, modifier = Modifier.size(iconSize))
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            label,
                                            fontSize = 9.sp,
                                            lineHeight = 11.sp,
                                            letterSpacing = 0.1.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { padding ->
                Box(
                    Modifier.fillMaxSize()
                        .background(Brush.verticalGradient(listOf(ThemeHeroColors.first().copy(alpha = 0.55f), Ink, ThemeHeroColors.last().copy(alpha = 0.24f))))
                        .padding(padding)
                ) {
                    if (signedInUser == null) {
                        NativeLoginScreen(auth)
                    } else if (!accountAccessReady) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Lime)
                        }
                    } else {
                        AnimatedVisibility(visible = tab == 0, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { CompanionScreen(onNavigate = { destination -> tab = destination }) }
                        AnimatedVisibility(visible = tab == 16, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) {
                            NativeNotificationCenterScreen(ink = Ink, panel = Panel, accent = Lime, muted = Muted, onOpenAlerts = { tab = 4 }, onOpenChat = { conversationId -> requestedChatConversationId = conversationId; tab = 5 }, onUnreadCountChanged = { inboxUnreadCount = it })
                        }
                        if (tab != 16) {
                            Box(Modifier.size(0.dp)) {
                                NativeNotificationCenterScreen(ink = Ink, panel = Panel, accent = Lime, muted = Muted, onOpenAlerts = { tab = 4 }, onOpenChat = { conversationId -> requestedChatConversationId = conversationId; tab = 5 }, onUnreadCountChanged = { inboxUnreadCount = it })
                            }
                        }
                        AnimatedVisibility(visible = tab == 1, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeGarageScreen(onNavigate = { destination -> tab = destination }) }
                        AnimatedVisibility(visible = tab == 2, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeQrStudioScreen() }
                        AnimatedVisibility(visible = tab == 3, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeParkingHistoryScreen() }
                        AnimatedVisibility(visible = tab == 4, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeParkingAlertsScreen() }
                        AnimatedVisibility(visible = tab == 5, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeChatInboxScreen(requestedConversationId = requestedChatConversationId, onConversationOpened = { requestedChatConversationId = null }) }
                        AnimatedVisibility(visible = tab == 15, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeRoadSafetyScreen() }
                        AnimatedVisibility(visible = tab == 17, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { signedInUser?.let { NativeAppIconScreen(db, it.uid, Ink, Panel, Lime, Muted) } }
                        AnimatedVisibility(visible = tab == 18, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { signedInUser?.let { NativeExpenseTrackerScreen(db, it.uid, Ink, Panel, Lime, Muted) } }
                        AnimatedVisibility(visible = tab == 12, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeTrustedContactsScreen() }
                        AnimatedVisibility(visible = tab == 13, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeQrAnalyticsScreen() }
                        AnimatedVisibility(visible = tab == 14, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeVehicleCareScreen() }
                        AnimatedVisibility(visible = tab == 19, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { signedInUser?.let { NativeAIGuardianScreen(it.uid, Ink, Panel, Lime, Muted) } }
                        AnimatedVisibility(visible = tab == 20, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeBetaFeedbackFormScreen() }
                        AnimatedVisibility(visible = tab == 8, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) {
                            signedInUser?.let { NativePremiumCenter(db, it, Ink, Panel, Lime, Muted) }
                        }
                        AnimatedVisibility(visible = tab == 7, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) {
                            NativeSettingsHub(
                                email = signedInUser?.email ?: "",
                                isAdmin = isAdmin,
                                onAppearance = { tab = 10 },
                                onAppIcons = { tab = 17 },
                                onPremium = { tab = 8 },
                                onTrustedContacts = { tab = 12 },
                                onVehicleCare = { tab = 14 },
                                onAIGuardian = { tab = 19 },
                                onExpenseTracker = { tab = 18 },
                                onAnalytics = { tab = 13 },
                                onAutomation = { tab = 11 },
                                onCheckUpdates = { launchActivity?.let { OTAUpdateManager.check(it, manual = true) } },
                                onBetaFeedback = { tab = 20 },
                                onAdmin = { if (isAdmin) tab = 6 },
                                onSignOut = {
                val uid = auth.currentUser?.uid
                startService(Intent(this@MainActivity, BluetoothMonitorService::class.java).putExtra(BluetoothMonitorService.EXTRA_STOP, true))
                getSharedPreferences("parkmate_monitor", Context.MODE_PRIVATE).edit().putBoolean("monitoring", false).apply()
                fun finishSignOut() { auth.signOut(); tab = 0 }
                if (uid.isNullOrBlank()) finishSignOut()
                else FirebaseMessaging.getInstance().token
                    .addOnSuccessListener { token ->
                        db.collection("users").document(uid).collection("devices").document(token).delete()
                            .addOnCompleteListener { finishSignOut() }
                    }
                    .addOnFailureListener { finishSignOut() }
            }
                            )
                        }
                        AnimatedVisibility(visible = tab == 11, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeAutomationSettingsScreen() }
                        AnimatedVisibility(visible = tab == 12, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeTrustedContactsScreen() }
                        AnimatedVisibility(visible = tab == 13, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeQrAnalyticsScreen() }
                         AnimatedVisibility(visible = tab == 14, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut()) { NativeVehicleCareScreen() }
                        AnimatedVisibility(visible = tab == 10, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) {
                            NativeThemeScreen(
                                selectedTheme = selectedTheme,
                                appearanceMode = appearanceMode,
                                premiumUnlocked = premiumThemesUnlocked,
                                onAppearanceMode = { value ->
                                    appearanceMode = value
                                    context.getSharedPreferences("parkmate_preferences", Context.MODE_PRIVATE).edit().putString("appearance_mode", value).apply()
                                },
                                onLocked = { showThemePaywall = true },
                                onSelect = { theme ->
                                    selectedTheme = theme
                                    context.getSharedPreferences("parkmate_preferences", Context.MODE_PRIVATE).edit().putString("theme", theme).apply()
                                }
                            )
                        }
                        if (isAdmin) AnimatedVisibility(visible = tab == 6, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativeAdminScreen(onPremiumClick = { tab = 9 }, onSupportChatsClick = { tab = 5 }) }
                        if (isAdmin) AnimatedVisibility(visible = tab == 9, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) { NativePremiumAdmin(db, Ink, Panel, Lime, Muted) }
                        if (showThemePaywall) AlertDialog(
                            onDismissRequest = { showThemePaywall = false },
                            title = { Text("Premium themes") },
                            text = { Text("Glass, Aurora, Obsidian, Flow and Ember are complete premium appearance collections. An eligible active ParkMate Pro plan unlocks every theme, including its navigation, surfaces and layout styling. Open Account → Membership to view plans.") },
                            confirmButton = { TextButton(onClick = { showThemePaywall = false }) { Text("Got it") } },
                            dismissButton = { TextButton(onClick = { showThemePaywall = false }) { Text("Close") } }
                        )
                    }
                }
            }
        }
    }







    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun NativeAutomationSettingsScreen() {
        val context = LocalContext.current
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        val user = auth.currentUser
        var vehicles by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        var selectedVehicle by remember { mutableStateOf<Pair<String, String>?>(null) }
        var devices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
        var selectedDevice by remember { mutableStateOf<BluetoothDevice?>(null) }
        var expanded by remember { mutableStateOf(false) }
        var showDevices by remember { mutableStateOf(false) }
        var monitoring by remember { mutableStateOf(context.getSharedPreferences("parkmate_monitor", Context.MODE_PRIVATE).getBoolean("monitoring", false)) }
        var status by remember { mutableStateOf("Choose a vehicle and your car's paired Bluetooth device.") }
        var smartParkingEnabled by remember { mutableStateOf(false) }
        val permissions = remember {
            buildList {
                if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }.toTypedArray()
        }
        val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val granted = result.values.all { it }
            if (granted) {
                try {
                    devices = BluetoothAdapter.getDefaultAdapter()?.bondedDevices?.toList().orEmpty()
                    showDevices = true
                    status = if (devices.isEmpty()) "Pair your car Bluetooth in Android Settings first." else "Select your car Bluetooth device."
                } catch (_: SecurityException) { status = "Bluetooth permission was denied." }
            } else status = "Allow Bluetooth, Location and Notifications permissions to continue."
        }
        DisposableEffect(user?.uid) {
            val uid = user?.uid
            if (uid == null) {
                smartParkingEnabled = false
                onDispose { }
            } else {
                var subscription: com.google.firebase.firestore.DocumentSnapshot? = null
                var flags: Map<String, Any> = emptyMap()
                var overrides: Map<String, Any> = emptyMap()
                fun refreshAccess() {
                    smartParkingEnabled = nativeHasPremiumFeature("smartParking", subscription, flags, overrides)
                }
                val subListener = db.collection("subscriptions").document(uid).addSnapshotListener { snap, _ -> subscription = snap; refreshAccess() }
                val flagListener = db.collection("appConfig").document("featureFlags").addSnapshotListener { snap, _ ->
                    @Suppress("UNCHECKED_CAST")
                    flags = snap?.get("flags") as? Map<String, Any> ?: emptyMap()
                    refreshAccess()
                }
                val overrideListener = db.collection("userFeatureAccess").document(uid).addSnapshotListener { snap, _ ->
                    @Suppress("UNCHECKED_CAST")
                    overrides = snap?.get("overrides") as? Map<String, Any> ?: emptyMap()
                    refreshAccess()
                }
                onDispose { subListener.remove(); flagListener.remove(); overrideListener.remove() }
            }
        }
        LaunchedEffect(user?.uid) {
            val uid = user?.uid ?: return@LaunchedEffect
            db.collection("users").document(uid).collection("vehicles").get()
                .addOnSuccessListener { snapshot ->
                    vehicles = snapshot.documents.mapNotNull { vehicle ->
                        val registration = vehicle.getString("registration") ?: return@mapNotNull null
                        vehicle.id to registration
                    }
                    if (selectedVehicle == null || vehicles.none { it.first == selectedVehicle?.first }) selectedVehicle = vehicles.firstOrNull()
                }
                .addOnFailureListener { status = it.localizedMessage ?: "Could not load your vehicles." }
        }
        DisposableEffect(Unit) {
            val prefs = context.getSharedPreferences("parkmate_monitor", Context.MODE_PRIVATE)
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == "monitoring") monitoring = prefs.getBoolean("monitoring", false)
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(PanelSoft.copy(alpha = 0.42f), Ink, Ink))).verticalScroll(rememberScrollState()).imePadding().padding(18.dp).padding(bottom = 52.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionTitle("Automated parking setup", "Configure Bluetooth-based parking detection. When your car disconnects, ParkMate saves its parking location.")
            if (!smartParkingEnabled) {
                CardBlock {
                    Text("Smart Parking · Basic / Plus / Pro", color = PrimaryText, fontWeight = FontWeight.Bold)
                    Text("Bluetooth auto-parking is a premium feature. Activate an eligible plan or ask the administrator to enable smartParking for your account.", color = Muted, fontSize = 12.sp)
                }
            }
            CardBlock {
                Text("1 · Select your vehicle", color = PrimaryText, fontWeight = FontWeight.Bold)
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (!monitoring) expanded = !expanded }) {
                    OutlinedTextField(
                        value = selectedVehicle?.second ?: "Select a vehicle",
                        onValueChange = {}, readOnly = true,
                        label = { Text("Your vehicle") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(), colors = fieldColors()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        vehicles.forEach { vehicle ->
                            DropdownMenuItem(text = { Text(vehicle.second) }, enabled = !monitoring, onClick = { selectedVehicle = vehicle; expanded = false })
                        }
                    }
                }
                if (vehicles.isEmpty()) Text("Add a vehicle in My Garage before setting up automatic parking.", color = Muted, fontSize = 12.sp)
            }
            CardBlock {
                Text("2 · Pair your car Bluetooth", color = PrimaryText, fontWeight = FontWeight.Bold)
                OutlinedButton(
                    enabled = !monitoring,
                    onClick = {
                        val missing = permissions.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
                        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
                        else try {
                            devices = BluetoothAdapter.getDefaultAdapter()?.bondedDevices?.toList().orEmpty()
                            showDevices = true
                            status = if (devices.isEmpty()) "Pair your car Bluetooth in Android Settings first." else "Select your car Bluetooth device."
                        } catch (_: SecurityException) { status = "Bluetooth permission was denied." }
                    },
                    modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Mint)
                ) {
                    Icon(Icons.Default.Bluetooth, contentDescription = null); Spacer(Modifier.width(8.dp))
                    Text(selectedDevice?.name ?: "Choose car Bluetooth")
                }
                AnimatedVisibility(showDevices) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).padding(8.dp)) {
                        if (devices.isEmpty()) Text("No paired devices found.", color = Muted, modifier = Modifier.padding(12.dp))
                        devices.forEach { device ->
                            TextButton(onClick = { selectedDevice = device; showDevices = false }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Bluetooth, null, tint = Mint); Spacer(Modifier.width(8.dp))
                                Text(device.name ?: "Bluetooth device", color = PrimaryText)
                            }
                        }
                    }
                }
            }
            CardBlock {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("3 · Automatic monitoring", color = PrimaryText, fontWeight = FontWeight.Bold)
                        Text(if (monitoring) "Monitoring is armed on this device." else "Monitoring starts when you enable it.", color = Muted, fontSize = 12.sp)
                    }
                    Text(if (monitoring) "ACTIVE" else "READY", color = if (monitoring) Lime else Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    enabled = smartParkingEnabled && !monitoring && selectedVehicle != null && selectedDevice != null && user != null,
                    onClick = {
                        val intent = Intent(context, BluetoothMonitorService::class.java).apply {
                            putExtra(BluetoothMonitorService.EXTRA_UID, user!!.uid)
                            putExtra(BluetoothMonitorService.EXTRA_VEHICLE_ID, selectedVehicle!!.first)
                            putExtra(BluetoothMonitorService.EXTRA_DEVICE_ADDRESS, selectedDevice!!.address)
                            putExtra(BluetoothMonitorService.EXTRA_DEVICE_NAME, selectedDevice!!.name ?: "Car Bluetooth")
                        }
                        try {
                            ContextCompat.startForegroundService(context, intent)
                            monitoring = true
                            status = "Automatic parking is armed. A Bluetooth disconnect will trigger a GPS location save."
                        } catch (_: SecurityException) {
                            status = "Android blocked monitoring. Check Bluetooth, Location and Notification permissions."
                        } catch (_: IllegalStateException) {
                            status = "Android could not start background monitoring. Reopen ParkMate and try again."
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)
                ) { Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text("Enable automatic parking") }
                if (monitoring) OutlinedButton(
                    onClick = {
                        context.startService(Intent(context, BluetoothMonitorService::class.java).putExtra(BluetoothMonitorService.EXTRA_STOP, true))
                        monitoring = false
                        status = "Bluetooth monitoring stopped."
                    }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFA5A5))
                ) { Icon(Icons.Default.Stop, null); Spacer(Modifier.width(8.dp)); Text("Stop monitoring") }
            }
            Text(status, color = Muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).padding(14.dp))
            Text("After restarting your phone, open ParkMate and enable automatic parking again. Android may not automatically restart this location foreground service after reboot.", color = Muted, fontSize = 11.sp)
        }
    }

    @Composable
    private fun NativeQrAnalyticsScreen() {
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        val uid = auth.currentUser?.uid
        var allowed by remember { mutableStateOf(false) }
        var entitlementLoaded by remember { mutableStateOf(false) }
        var vehicles by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        var eventCounts by remember { mutableStateOf<Map<String, Map<String, Int>>>(emptyMap()) }
        var loadError by remember { mutableStateOf("") }
        DisposableEffect(uid) {
            if (uid.isNullOrBlank()) {
                entitlementLoaded = true
                onDispose { }
            } else {
                val listeners = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()
                val analyticsListeners = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()
                var subscription: com.google.firebase.firestore.DocumentSnapshot? = null
                var flags: Map<String, Any> = emptyMap()
                var overrides: Map<String, Any> = emptyMap()
                var subscriptionLoaded = false
                var flagsLoaded = false
                var overridesLoaded = false
                fun refreshAccess() {
                    if (!subscriptionLoaded || !flagsLoaded || !overridesLoaded) return
                    allowed = nativeHasPremiumFeature("qrAnalytics", subscription, flags, overrides)
                    entitlementLoaded = true
                }
                listeners.add(db.collection("subscriptions").document(uid).addSnapshotListener { snap, error ->
                    if (error != null) loadError = error.localizedMessage ?: "Could not load plan."
                    subscription = snap
                    subscriptionLoaded = true
                    refreshAccess()
                })
                listeners.add(db.collection("appConfig").document("featureFlags").addSnapshotListener { snap, error ->
                    if (error != null) loadError = error.localizedMessage ?: "Could not load feature settings."
                    @Suppress("UNCHECKED_CAST")
                    flags = snap?.get("flags") as? Map<String, Any> ?: emptyMap()
                    flagsLoaded = true
                    refreshAccess()
                })
                listeners.add(db.collection("userFeatureAccess").document(uid).addSnapshotListener { snap, error ->
                    if (error != null) loadError = error.localizedMessage ?: "Could not load account access."
                    @Suppress("UNCHECKED_CAST")
                    overrides = snap?.get("overrides") as? Map<String, Any> ?: emptyMap()
                    overridesLoaded = true
                    refreshAccess()
                })
                listeners.add(db.collection("users").document(uid).collection("vehicles").addSnapshotListener { snap, error ->
                    if (error != null) { loadError = error.localizedMessage ?: "Could not load vehicles."; return@addSnapshotListener }
                    analyticsListeners.forEach { it.remove() }
                    analyticsListeners.clear()
                    val docs = snap?.documents.orEmpty()
                    vehicles = docs.mapNotNull { doc -> doc.getString("registration")?.let { doc.id to it } }
                    val counts = mutableMapOf<String, Map<String, Int>>()
                    docs.forEach { vehicle ->
                        val token = vehicle.getString("qrToken") ?: return@forEach
                        if (vehicle.getBoolean("qrDisabled") == true) return@forEach
                        val since = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
                        val listener = db.collection("publicVehicles").document(token).collection("analytics")
                            .whereGreaterThanOrEqualTo("createdAt", since)
                            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                            .limit(500)
                            .addSnapshotListener { events, eventError ->
                                if (eventError != null) { loadError = eventError.localizedMessage ?: "Could not load QR analytics."; return@addSnapshotListener }
                                val grouped = mutableMapOf<String, Int>()
                                events?.documents.orEmpty().forEach { event ->
                                    val type = event.getString("eventType") ?: return@forEach
                                    grouped[type] = (grouped[type] ?: 0) + 1
                                }
                                counts[vehicle.id] = grouped
                                eventCounts = counts.toMap()
                            }
                        analyticsListeners.add(listener)
                    }
                })
                onDispose {
                    listeners.forEach { it.remove() }
                    analyticsListeners.forEach { it.remove() }
                }
            }
        }
        Column(Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp).padding(top = 18.dp, bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Text("QR PERFORMANCE · LAST 30 DAYS", color = Mint, fontSize = 10.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
            Text("QR Analytics", color = PrimaryText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text("Only page visits and contact-button clicks are counted. Visitor identity, phone numbers and location are not collected.", color = Muted, fontSize = 12.sp)
            if (!entitlementLoaded) {
                CardBlock { Text("Checking QR Analytics access…", color = Muted) }
            } else if (!allowed) {
                CardBlock {
                    Text("QR Analytics · Pro", color = PrimaryText, fontWeight = FontWeight.Bold)
                    Text("Activate Pro or ask the administrator for an individual QR Analytics grant. Global feature controls still apply.", color = Muted, fontSize = 12.sp)
                }
            } else if (vehicles.isEmpty()) {
                CardBlock { Text("Add a vehicle and generate its QR code to view analytics.", color = Muted) }
            } else {
                vehicles.forEach { vehicle ->
                    val counts = eventCounts[vehicle.first].orEmpty()
                    CardBlock {
                        Text(vehicle.second, color = PrimaryText, fontWeight = FontWeight.Bold)
                        Text("QR page visits", color = Muted, fontSize = 11.sp)
                        Text((counts["page_view"] ?: 0).toString(), color = Lime, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Call  ${counts["call_click"] ?: 0}", color = PrimaryText, fontSize = 12.sp)
                            Text("SMS  ${counts["sms_click"] ?: 0}", color = PrimaryText, fontSize = 12.sp)
                            Text("WhatsApp  ${counts["whatsapp_click"] ?: 0}", color = PrimaryText, fontSize = 12.sp)
                        }
                    }
                }
            }
            if (loadError.isNotBlank() && allowed) Text(loadError, color = Color(0xFFFFA5A5), fontSize = 12.sp)
            Text("Counts include up to 500 events per vehicle in the last 30 days. Analytics may be unavailable if a QR is disabled.", color = Muted, fontSize = 10.sp)
        }
    }

    @Composable
    private fun NativeSettingsHub(
        email: String,
        isAdmin: Boolean,
        onAppearance: () -> Unit,
        onAppIcons: () -> Unit,
        onPremium: () -> Unit,
        onTrustedContacts: () -> Unit,
        onVehicleCare: () -> Unit,
        onAIGuardian: () -> Unit,
        onExpenseTracker: () -> Unit,
        onAnalytics: () -> Unit,
        onAutomation: () -> Unit,
        onCheckUpdates: () -> Unit,
        onBetaFeedback: () -> Unit,
        onAdmin: () -> Unit,
        onSignOut: () -> Unit
    ) {
        val context = LocalContext.current
        val preferences = remember { context.getSharedPreferences("parkmate_preferences", Context.MODE_PRIVATE) }
        var profilePhotoUri by remember { mutableStateOf(preferences.getString("profile_photo_uri", null)) }
        val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                profilePhotoUri = uri.toString()
                preferences.edit().putString("profile_photo_uri", profilePhotoUri).apply()
            }
        }
        val profileBitmap = remember(profilePhotoUri) {
            runCatching {
                profilePhotoUri?.let { saved ->
                    context.contentResolver.openInputStream(Uri.parse(saved))?.use { BitmapFactory.decodeStream(it) }
                }
            }.getOrNull()
        }
        Column(
            Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp).padding(top = 18.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Column(Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                Text("ACCOUNT & PREFERENCES", color = Mint, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                Text("Settings", color = PrimaryText, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text("Manage your ParkMate account, appearance and membership.", color = Muted, fontSize = 12.sp)
            }
            CardBlock {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = { photoPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        shape = CircleShape, color = PanelSoft, modifier = Modifier.size(76.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Lime.copy(alpha = 0.65f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (profileBitmap != null) Image(profileBitmap.asImageBitmap(), contentDescription = "Profile photo", modifier = Modifier.fillMaxSize().clip(CircleShape))
                            else Icon(Icons.Default.AccountCircle, contentDescription = "Add profile photo", tint = Lime, modifier = Modifier.size(48.dp))
                            Icon(Icons.Default.PhotoCamera, contentDescription = "Change photo", tint = PrimaryText, modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).size(17.dp))
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Your account", color = PrimaryText, fontWeight = FontWeight.Bold)
                        Text(email.ifBlank { "Signed-in ParkMate account" }, color = Muted, fontSize = 11.sp)
                        Text("Tap photo to update", color = Mint, fontSize = 10.sp)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { photoPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(if (profilePhotoUri == null) "Add photo" else "Change photo")
                    }
                    if (profilePhotoUri != null) OutlinedButton(onClick = { profilePhotoUri = null; preferences.edit().remove("profile_photo_uri").apply() }) { Text("Remove") }
                }
                OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Logout, contentDescription = null); Spacer(Modifier.width(7.dp)); Text("Sign out")
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PERSONALIZE", color = Mint, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                CardBlock {
                    NativeSettingsAction("Appearance & themes", "Mono Minimal, iOS Colour, One UI and Aurora", "Change theme", onAppearance)
                    HorizontalDivider(color = ThemeOutline.copy(alpha = 0.08f))
                    NativeSettingsAction("Premium app icons", "Five exclusive launcher styles for Pro members", "Customize icon", onAppIcons, highlight = true)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("VEHICLE & SAFETY", color = Mint, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                CardBlock {
                    NativeSettingsAction("Automated parking", "Bluetooth pairing and automatic parking detection", "Configure automation", onAutomation)
                    HorizontalDivider(color = ThemeOutline.copy(alpha = 0.08f))
                    NativeSettingsAction("Trusted contacts & SOS", "Private emergency contacts and location-ready SOS", "Manage trusted contacts", onTrustedContacts)
                    HorizontalDivider(color = ThemeOutline.copy(alpha = 0.08f))
                    NativeSettingsAction("Vehicle care & reminders", "RC, insurance, PUC and service records", "Open vehicle care", onVehicleCare)
                    HorizontalDivider(color = ThemeOutline.copy(alpha = 0.08f))
                    NativeSettingsAction("AI Vehicle Guardian", "Private local copilot, maintenance insights and vehicle timeline", "Open local AI", onAIGuardian, highlight = true)
                    HorizontalDivider(color = ThemeOutline.copy(alpha = 0.08f))
                    NativeSettingsAction("Vehicle expense tracker", "Fuel, repairs, insurance and monthly running costs", "Track expenses", onExpenseTracker, highlight = true)
                    HorizontalDivider(color = ThemeOutline.copy(alpha = 0.08f))
                    NativeSettingsAction("QR analytics", "Review scans and engagement for your vehicle QR", "View analytics", onAnalytics)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("MEMBERSHIP", color = Mint, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                CardBlock {
                    NativeSettingsAction("Plan & subscription", "View benefits, UPI payment requests and membership status", "Manage membership", onPremium, highlight = true)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("APP & ACCOUNT", color = Mint, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                CardBlock {
                    NativeSettingsAction("App updates", "Manually check for updates; download only when you choose", "Check for updates", onCheckUpdates)
                    HorizontalDivider(color = ThemeOutline.copy(alpha = 0.08f))
                    NativeSettingsAction("Feedback & Bug Reports", "Report beta bugs, crashes, login issues or suggestions", "Send feedback", onBetaFeedback, highlight = true)
                }
                CardBlock {
                    Text("BETA PROGRAM · EARLY ACCESS", color = Lime, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                    Text("What is available", color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Vehicle garage and QR access • visitor chat and parking reports • owner notifications • private parking history • themes • road-safety guidance • vehicle care and reminders.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                    HorizontalDivider(color = ThemeOutline.copy(alpha = 0.08f))
                    Text("Beta features & requirements", color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("Instant alerts depend on internet access, notification permission and device background settings. Automated parking needs a paired car Bluetooth device, location permission and an enabled monitoring service. Local AI is optional and requires a model download. Email delivery is still being validated.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                    Text("This is an early-access build. Features may change or behave unexpectedly. Do not rely on beta alerts or guidance for emergencies or safety-critical decisions. Please report issues through Feedback & Bug Reports.", color = Color(0xFFFFD28A), fontSize = 11.sp, lineHeight = 17.sp)
                }
                CardBlock {
                    Text("ParkMate Companion", color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Developer: ParkMate Team", color = Muted, fontSize = 11.sp)
                    HorizontalDivider(color = ThemeOutline.copy(alpha = 0.08f))
                    Text("APP FEATURES", color = Mint, fontSize = 10.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                    Text("Permanent vehicle QR • Visitor chat & parking alerts • Admin support inbox • Membership & themes • QR analytics • Automated parking • Vehicle care & reminders • Road safety guidance • Secure account and profile photo", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
                    Text("Built for safer, simpler parking.", color = Muted, fontSize = 10.sp)
                }
            }
            if (isAdmin) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ADMINISTRATION", color = Mint, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                CardBlock {
                    NativeSettingsAction("Admin console", "Restricted tools for the authorized administrator", "Open admin panel", onAdmin)
                }
            }
        }
    }

        @Composable
    private fun NativeThemeScreen(selectedTheme: String, appearanceMode: String, premiumUnlocked: Boolean, onLocked: () -> Unit, onAppearanceMode: (String) -> Unit, onSelect: (String) -> Unit) {
        val themes = listOf(
            Triple("Mono Minimal", Color(0xFF344B63), "FREE · Clean, flat, precise and completely shadow-free"),
            Triple("iOS Colour", Color(0xFFFFB7D5), "PRO · Vibrant pink, violet and cyan gradients with translucent glass surfaces"),
            Triple("Aurora", Color(0xFF8DE8D7), "PRO · Atmospheric colour gradients, layered depth and fluid transitions"),
            Triple("One UI", Color(0xFF1769E8), "PRO · Samsung-inspired spacious hierarchy, rounded cards and vivid blue accents")
        )
        Column(Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp).padding(top = 18.dp, bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("PERSONALISE YOUR SPACE", color = Mint, fontSize = 10.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                Text("Appearance", color = PrimaryText, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text("Four distinct visual systems with coordinated colour, typography, surfaces and navigation.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            }
            themes.forEach { (name, accent, subtitle) ->
                val active = selectedTheme == name
                val premium = name != "Mono Minimal"
                Surface(onClick = { if (premium && !premiumUnlocked) onLocked() else onSelect(name) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(if (name == "Mono Minimal") 16.dp else 28.dp), color = if (name == "iOS Colour") Panel.copy(alpha = 0.78f) else Panel, border = androidx.compose.foundation.BorderStroke(if (active) 2.dp else 1.dp, if (active) accent else ThemeOutline.copy(alpha = if (ThemeIsGlass) 0.38f else 0.12f)), shadowElevation = if (name == "iOS Colour") 12.dp else 0.dp) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.size(52.dp).clip(RoundedCornerShape(if (name == "iOS Colour") 20.dp else 15.dp)).background(if (name == "iOS Colour") Brush.linearGradient(listOf(Color(0xFFFF8FBE), Color(0xFF9B83F5), Color(0xFF54D6E8))) else if (name == "One UI") Brush.linearGradient(listOf(Color(0xFF9CC5FF), Color(0xFF347FE8), Color(0xFF1557B8))) else Brush.linearGradient(listOf(Ink, PanelSoft))), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(25.dp).clip(CircleShape).background(accent))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text(name, color = PrimaryText, fontWeight = FontWeight.Bold)
                                if (premium) Text("PREMIUM", color = accent, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Text(subtitle, color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                        if (active) Text("✓", color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        else if (premium && !premiumUnlocked) Icon(Icons.Default.Star, contentDescription = "Premium theme", tint = accent, modifier = Modifier.size(17.dp))
                    }
                }
            }
            CardBlock {
                Text("Day & night appearance", color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("Choose how every theme adapts its background, text, cards, fields and navigation.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("system" to "System default", "light" to "Day", "dark" to "Night").forEach { (value, label) ->
                        FilterChip(selected = appearanceMode == value, onClick = { onAppearanceMode(value) }, label = { Text(label, fontSize = 11.sp) }, modifier = Modifier.weight(1f))
                    }
                }
            }
            CardBlock {
                Text("What changes with a theme?", color = PrimaryText, fontWeight = FontWeight.Bold)
                Text("Mono Minimal is flat and shadow-free. iOS Colour uses vivid pink, violet and cyan gradients with translucent glass and floating controls. One UI follows Samsung-inspired spacious layouts, clear hierarchy, rounded surfaces and confident blue accents. Aurora adds atmospheric teal and violet gradients. Every theme adapts its surfaces and text for Day, Night or System appearance.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
    @Composable
    private fun NativeAdminScreen(onPremiumClick: () -> Unit, onSupportChatsClick: () -> Unit) {
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        var user by remember { mutableStateOf(auth.currentUser) }
        var reports by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
        var filter by remember { mutableStateOf("All") }
        var adminSection by remember { mutableStateOf("Active users") }
        var busyId by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        var accessGranted by remember { mutableStateOf(false) }
        var ownerInfo by remember { mutableStateOf<Map<String, Triple<String, String, String>>>(emptyMap()) }
        var ownerEmails by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
        var ownerLookupErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
        var ownerLookupStarted by remember { mutableStateOf<Set<String>>(emptySet()) }
        var qrInventory by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
        var accountAccessStates by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
        var qrOwnerProfiles by remember { mutableStateOf<Map<String, Pair<String, String>>>(emptyMap()) }
        var allUserProfiles by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
        var pendingDeleteReport by remember { mutableStateOf<com.google.firebase.firestore.DocumentSnapshot?>(null) }
        var messageMode by remember { mutableStateOf("all") }
        var messageTitle by remember { mutableStateOf("") }
        var messageBody by remember { mutableStateOf("") }
        var messageRecipientUid by remember { mutableStateOf("") }
        var recipientMenuOpen by remember { mutableStateOf(false) }
        var messageSending by remember { mutableStateOf(false) }

        DisposableEffect(auth) {
            val listener = FirebaseAuth.AuthStateListener { user = it.currentUser }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
        DisposableEffect(user?.uid) {
            val current = user
            if (current == null) {
                accessGranted = false
                reports = emptyList()
                onDispose { }
            } else {
                val adminRef = db.collection("adminUsers").document(current.uid)
                val adminListener = adminRef.addSnapshotListener { snapshot, error ->
                    accessGranted = error == null && snapshot?.exists() == true && snapshot.getBoolean("active") == true
                    if (error != null) message = error.localizedMessage ?: "Could not verify admin access."
                }
                onDispose { adminListener.remove() }
            }
        }
        DisposableEffect(user?.uid, accessGranted) {
            val current = user
            if (current == null || !accessGranted) onDispose { }
            else {
                val listener = db.collection("publicAbuseReports")
                    .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(100)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) message = error.localizedMessage ?: "Could not load abuse reports."
                        else { reports = snapshot?.documents.orEmpty(); message = "" }
                    }
                onDispose { listener.remove() }
            }
        }
        DisposableEffect(user?.uid, accessGranted) {
            if (user == null || !accessGranted) onDispose { }
            else {
                val inventoryListener = db.collectionGroup("vehicles").addSnapshotListener { snapshot, error ->
                    if (error != null) message = "QR inventory could not load: ${error.localizedMessage ?: "Firestore access denied"}"
                    else qrInventory = snapshot?.documents.orEmpty().filter { !it.getString("qrToken").isNullOrBlank() }
                }
                val accessListener = db.collection("accountAccess").addSnapshotListener { snapshot, error ->
                    if (error != null) message = error.localizedMessage ?: "Could not load user access states."
                    else accountAccessStates = snapshot?.documents.orEmpty().associate { it.id to (it.getBoolean("enabled") != false) }
                }
                val profilesListener = db.collection("userProfiles").addSnapshotListener { snapshot, error ->
                    if (error != null) message = error.localizedMessage ?: "Could not load user profiles."
                    else allUserProfiles = snapshot?.documents.orEmpty()
                }
                onDispose { inventoryListener.remove(); accessListener.remove(); profilesListener.remove() }
            }
        }
        LaunchedEffect(qrInventory, accessGranted) {
            if (!accessGranted) return@LaunchedEffect
            qrInventory.forEach { vehicle ->
                val ownerUid = vehicle.reference.parent.parent?.id ?: return@forEach
                val key = vehicle.reference.path
                if (qrOwnerProfiles.containsKey(key)) return@forEach
                db.collection("userProfiles").document(ownerUid).get().addOnSuccessListener { profile ->
                    val display = profile.getString("displayName")?.takeIf { it.isNotBlank() } ?: "ParkMate user"
                    val email = profile.getString("email")?.takeIf { it.isNotBlank() } ?: "Email unavailable"
                    qrOwnerProfiles = qrOwnerProfiles + (key to (display to email))
                }
            }
        }
        LaunchedEffect(reports, qrInventory, accessGranted) {
            if (!accessGranted) return@LaunchedEffect
            reports.forEach { report ->
                if (ownerInfo.containsKey(report.id) || ownerLookupStarted.contains(report.id)) return@forEach
                val token = report.getString("token")?.trim().orEmpty()
                if (token.isBlank()) {
                    ownerLookupErrors = ownerLookupErrors + (report.id to "This report has no QR ID.")
                    ownerLookupStarted = ownerLookupStarted + report.id
                    return@forEach
                }
                ownerLookupStarted = ownerLookupStarted + report.id
                fun resolveVehicle(vehicle: com.google.firebase.firestore.DocumentSnapshot?) {
                    if (vehicle == null || !vehicle.exists()) {
                        ownerLookupErrors = ownerLookupErrors + (report.id to "QR ID was not found in the active vehicle inventory or public QR mapping.")
                        return
                    }
                    val ownerUid = vehicle.reference.parent.parent?.id
                    if (ownerUid.isNullOrBlank()) {
                        ownerLookupErrors = ownerLookupErrors + (report.id to "Vehicle was found, but its owner account could not be identified.")
                        return
                    }
                    db.collection("userProfiles").document(ownerUid).get()
                        .addOnSuccessListener { profile ->
                            val email = profile.getString("email")?.takeIf { it.isNotBlank() }.orEmpty()
                            val name = profile.getString("displayName")?.takeIf { it.isNotBlank() }
                                ?: email.ifBlank { "ParkMate user" }
                            val registration = vehicle.getString("registration") ?: "Vehicle"
                            val model = vehicle.getString("makeModel").orEmpty()
                            val qrName = vehicle.getString("displayName")?.takeIf { it.isNotBlank() } ?: model
                            ownerInfo = ownerInfo + (report.id to Triple(name, listOf(qrName, registration, model).filter { it.isNotBlank() }.distinct().joinToString(" · "), ownerUid))
                            ownerEmails = ownerEmails + (report.id to email)
                            ownerLookupErrors = ownerLookupErrors - report.id
                        }
                        .addOnFailureListener { error ->
                            ownerLookupErrors = ownerLookupErrors + (report.id to "Vehicle owner found, but profile lookup failed: ${error.localizedMessage ?: "Firestore read denied"}.")
                        }
                }
                val exactMatch = qrInventory.firstOrNull {
                    it.getString("qrToken")?.trim()?.equals(token, ignoreCase = true) == true
                }
                if (exactMatch != null) {
                    resolveVehicle(exactMatch)
                } else {
                    db.collection("publicVehicles").document(token).get()
                        .addOnSuccessListener { publicQr ->
                            val vehicleId = publicQr.getString("vehicleId")?.trim().orEmpty()
                            val mappedVehicle = qrInventory.firstOrNull { vehicle ->
                                vehicle.id == vehicleId ||
                                    vehicle.getString("vehicleId") == vehicleId ||
                                    vehicle.getString("id") == vehicleId
                            }
                            resolveVehicle(mappedVehicle)
                        }
                        .addOnFailureListener { error ->
                            ownerLookupErrors = ownerLookupErrors + (report.id to "QR owner lookup failed: ${error.localizedMessage ?: "Firestore read denied"}.")
                        }
                }
            }
        }
        if (pendingDeleteReport != null) AlertDialog(
            onDismissRequest = { pendingDeleteReport = null },
            title = { Text("Delete report?") },
            text = { Text("This report will be permanently deleted from the admin inbox, regardless of its current status.") },
            confirmButton = { TextButton(onClick = {
                val target = pendingDeleteReport ?: return@TextButton
                busyId = target.id
                db.collection("publicAbuseReports").document(target.id).delete()
                    .addOnSuccessListener {
                        busyId = ""
                        pendingDeleteReport = null
                        message = "Report deleted."
                    }
                    .addOnFailureListener {
                        busyId = ""
                        message = it.localizedMessage ?: "Could not delete issue."
                    }
            }, enabled = busyId.isBlank()) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { pendingDeleteReport = null }) { Text("Cancel") } }
        )
        fun updateStatus(report: com.google.firebase.firestore.DocumentSnapshot, status: String) {
            busyId = report.id
            val storedStatus = if (status == "resolved") "reviewed" else status
            val now = System.currentTimeMillis()
            val reportRef = db.collection("publicAbuseReports").document(report.id)
            val conversationRef = db.collection("adminConversations").document(report.id)
            fun commitResolution(conversationExists: Boolean) {
                val batch = db.batch()
                batch.update(reportRef, mapOf("status" to storedStatus, "reviewedAt" to now))
                if (status == "resolved" && conversationExists) {
                    batch.update(conversationRef, mapOf("status" to "resolved", "closedAt" to now, "updatedAt" to now))
                }
                batch.commit()
                    .addOnSuccessListener {
                        busyId = ""
                        message = if (status == "resolved") "Report resolved. Admin chat is now closed; no further replies are accepted." else "Report marked $status."
                    }
                    .addOnFailureListener { busyId = ""; message = it.localizedMessage ?: "Could not update report." }
            }
            if (status == "resolved") {
                conversationRef.get()
                    .addOnSuccessListener { conversation -> commitResolution(conversation.exists() && conversation.getString("status") == "open") }
                    .addOnFailureListener { busyId = ""; message = it.localizedMessage ?: "Could not check support conversation before resolving." }
            } else commitResolution(false)
        }
        val pending = reports.count { it.getString("status").isNullOrBlank() }
        val resolved = reports.count { it.getString("status") == "resolved" || it.getString("status") == "reviewed" }
        val dismissed = reports.count { it.getString("status") == "dismissed" }
        val qrCount = qrInventory.size
        val activeQrCount = qrInventory.count { it.getBoolean("qrDisabled") != true }
        val disabledQrCount = qrCount - activeQrCount
        val visible = reports.filter {
            val status = it.getString("status")
            when (filter) {
                "Pending" -> status.isNullOrBlank()
                "Resolved" -> status == "resolved" || status == "reviewed"
                "Dismissed" -> status == "dismissed"
                else -> true
            }
        }
        Column(
            Modifier.fillMaxSize().background(Ink).padding(horizontal = 16.dp).padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.padding(top = 20.dp)) {
                Text("PRIVATE ADMIN", color = Mint, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                Text("Trust & safety", color = PrimaryText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                Text(user?.email ?: "Authorised ParkMate administrator", color = Muted, fontSize = 12.sp)
            }
            if (!accessGranted) {
                CardBlock { SectionTitle("Admin access unavailable", "This account must be authorised and active in the ParkMate adminUsers collection.") }
            } else {
                Button(onClick = onPremiumClick, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)) {
                    Icon(Icons.Default.Star, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Premium payments & user access")
                }
                OutlinedButton(onClick = onSupportChatsClick, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Chat, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Open owner support chats")
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Active users", "Reported issues", "Broadcast & messages", "Support chats", "App updates", "Beta feedback").forEach { section ->
                        FilterChip(
                            selected = adminSection == section,
                            onClick = { adminSection = section },
                            label = { Text(section, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 42.dp)
                        )
                    }
                }
                if (adminSection == "Reported issues") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCard(Modifier.weight(1f), "PENDING", pending.toString(), Icons.Default.Security)
                    MetricCard(Modifier.weight(1f), "RESOLVED", resolved.toString(), Icons.Default.Refresh)
                    MetricCard(Modifier.weight(1f), "DISMISSED", dismissed.toString(), Icons.Default.Stop)
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Pending", "Resolved", "Dismissed").forEach { choice ->
                        FilterChip(
                            selected = filter == choice,
                            onClick = { filter = choice },
                            label = { Text(choice, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 40.dp)
                        )
                    }
                }
                }
                if (adminSection == "Active users") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricCard(Modifier.weight(1f), "QR CODES", qrCount.toString(), Icons.Default.QrCode2)
                        MetricCard(Modifier.weight(1f), "ACTIVE", activeQrCount.toString(), Icons.Default.Security)
                        MetricCard(Modifier.weight(1f), "DISABLED", disabledQrCount.toString(), Icons.Default.Stop)
                    }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                        item {
                            Text("ACTIVE USERS & QR INVENTORY · $qrCount TOTAL QR", color = Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                            Text("$activeQrCount active · $disabledQrCount disabled · Owner details and all generated QR codes", color = Muted, fontSize = 11.sp)
                        }
                        if (qrInventory.isEmpty()) item {
                            CardBlock { SectionTitle("No active users found", "Users and their generated QR codes will appear here.") }
                        }
                        items(qrInventory, key = { "qr-${it.reference.path}" }) { vehicle ->
                        val token = vehicle.getString("qrToken") ?: ""
                        val ownerUid = vehicle.reference.parent.parent?.id ?: "Unknown"
                        val owner = qrOwnerProfiles[vehicle.reference.path]
                        val registration = vehicle.getString("registration") ?: "Registration unavailable"
                        val statusLabel = if (vehicle.getBoolean("qrDisabled") == true) "DISABLED" else "ACTIVE"
                        CardBlock {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(statusLabel, color = if (statusLabel == "ACTIVE") Lime else Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text(
                                    "Created: ${vehicle.getLong("createdAt")?.let { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(it)) } ?: "Date unavailable"}",
                                    color = Muted, fontSize = 10.sp, maxLines = 2,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(owner?.first ?: "Loading owner name…", color = PrimaryText, fontWeight = FontWeight.Bold)
                            Text(owner?.second ?: "Loading owner email…", color = Mint, fontSize = 11.sp)
                            Text("Vehicle: $registration · ${vehicle.getString("makeModel") ?: "Model unavailable"}", color = PrimaryText, fontSize = 12.sp)
                            Text("Type: ${vehicle.getString("type") ?: "—"} · Colour: ${vehicle.getString("color") ?: "—"}", color = Muted, fontSize = 11.sp)
                            Text("Contact: ${vehicle.getString("contactPhone")?.takeIf { it.isNotBlank() } ?: "Not provided"}", color = Muted, fontSize = 11.sp)
                            Text("Owner UID: $ownerUid", color = Muted, fontSize = 10.sp)
                            val userAccessEnabled = accountAccessStates[ownerUid] != false
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (userAccessEnabled) "ACCOUNT ENABLED" else "ACCOUNT DISABLED", color = if (userAccessEnabled) Lime else Color(0xFFFF9999), fontSize = 10.sp, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = {
                                    if (ownerUid == user?.uid) { message = "You cannot disable your own administrator account."; return@OutlinedButton }
                                    busyId = "access-$ownerUid"
                                    val next = !userAccessEnabled
                                    db.collection("accountAccess").document(ownerUid).set(mapOf("uid" to ownerUid, "enabled" to next, "updatedAt" to System.currentTimeMillis(), "updatedBy" to (user?.uid ?: "")))
                                        .addOnSuccessListener { busyId = ""; message = if (next) "User access enabled." else "User access disabled; user sessions will be signed out." }
                                        .addOnFailureListener { busyId = ""; message = it.localizedMessage ?: "Could not update user access." }
                                }, enabled = busyId != "access-$ownerUid" && ownerUid != user?.uid) {
                                    Text(if (busyId == "access-$ownerUid") "Saving…" else if (userAccessEnabled) "Disable" else "Enable")
                                }
                            }
                            Text("QR ID: $token", color = Muted, fontSize = 10.sp)
                        }
                    }
                    }
                } else if (adminSection == "Reported issues") {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                    item { Text("ISSUE & ABUSE REPORTS", color = Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp) }
                    if (visible.isEmpty()) item {
                        CardBlock { SectionTitle("No reports here", "New visitor abuse reports will appear in this inbox.") }
                    }
                    items(visible, key = { it.id }) { report ->
                        val status = report.getString("status") ?: "pending"
                        val createdAt = report.getLong("createdAt") ?: 0L
                        CardBlock {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(status.uppercase(), color = if (status == "pending") Lime else Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text(
                                    if (createdAt > 0) SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(createdAt)) else "Time unavailable",
                                    color = Muted, fontSize = 10.sp, maxLines = 2,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(report.getString("reason") ?: "Abuse report", color = PrimaryText, fontWeight = FontWeight.Bold)
                            Text(report.getString("details")?.ifBlank { "No additional details provided." } ?: "No additional details provided.", color = Muted, fontSize = 12.sp)
                            val reporterUid = report.getString("reporterUid")
                            val reporterName = report.getString("reporterName")?.takeIf { it.isNotBlank() }
                                ?: if (reporterUid.isNullOrBlank()) "Anonymous visitor" else "Name not provided"
                            Text("Reported by: $reporterName", color = PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            report.getString("reporterEmail")?.takeIf { it.isNotBlank() }?.let {
                                Text("Reporter email: $it", color = Muted, fontSize = 11.sp)
                            }
                            reporterUid?.takeIf { it.isNotBlank() }?.let {
                                Text("Reporter UID: $it", color = Muted, fontSize = 10.sp)
                            }
                            val token = report.getString("token") ?: ""
                            val owner = ownerInfo[report.id]
                            Text("QR owner: ${owner?.first ?: "Loading owner details…"}", color = PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("Vehicle / QR name: ${owner?.second ?: "Resolving vehicle…"}", color = Mint, fontSize = 11.sp)
                            Text("QR ID: ${token.ifBlank { "Unknown" }}", color = Muted, fontSize = 10.sp)
                            var alertText by remember(report.id) { mutableStateOf("A complaint has been received for your vehicle QR. Please review it in ParkMate.") }
                            var alertFeedback by remember(report.id) { mutableStateOf("") }
                            var alertSending by remember(report.id) { mutableStateOf(false) }
                            OutlinedTextField(value = alertText, onValueChange = { alertText = it.take(300) }, label = { Text("Alert message to QR owner") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                            ownerLookupErrors[report.id]?.let { lookupError ->
                                Text(lookupError, color = Color(0xFFFFB4AB), fontSize = 11.sp)
                                TextButton(onClick = {
                                    ownerLookupStarted = ownerLookupStarted - report.id
                                    ownerLookupErrors = ownerLookupErrors - report.id
                                    alertFeedback = "Retrying QR owner lookup…"
                                }) { Text("Retry QR owner lookup", color = Mint) }
                            }
                            OutlinedButton(
                                onClick = {
                                    val target = owner
                                    if (target == null) {
                                        alertFeedback = ownerLookupErrors[report.id] ?: "QR owner details are still loading. Retry the owner lookup, then send again."
                                        return@OutlinedButton
                                    }
                                    if (alertText.isBlank()) {
                                        alertFeedback = "Enter an alert message first."
                                        return@OutlinedButton
                                    }
                                    alertSending = true
                                    alertFeedback = "Sending alert to ${target.first}…"
                                    busyId = report.id
                                    val ownerEmail = ownerEmails[report.id].orEmpty()
                                    val now = System.currentTimeMillis()
                                    val conversationRef = db.collection("adminConversations").document(report.id)
                                    val conversationData = mapOf(
                                        "uid" to target.third, "token" to token, "registration" to target.second,
                                        "reportId" to report.id, "status" to "open", "createdAt" to now,
                                        "updatedAt" to now, "lastMessageAt" to now, "lastMessage" to alertText.trim(), "lastSenderRole" to "admin",
                                        "emailStatus" to if (ownerEmail.isNotBlank()) "pending" else "no_owner_email"
                                    )
                                    conversationRef.get().addOnSuccessListener { existingConversation ->
                                        if (existingConversation.exists() && existingConversation.getString("status") != "open") {
                                            alertSending = false; busyId = ""
                                            alertFeedback = "This support conversation is already resolved and closed."
                                        } else {
                                            val saveConversation = if (existingConversation.exists()) {
                                                conversationRef.update(mapOf("lastMessage" to alertText.trim(), "lastSenderRole" to "admin", "lastMessageAt" to now, "updatedAt" to now))
                                            } else conversationRef.set(conversationData)
                                            saveConversation.addOnSuccessListener {
                                            conversationRef.collection("messages").add(mapOf(
                                                "text" to alertText.trim(), "senderUid" to user?.uid.orEmpty(),
                                                "senderRole" to "admin", "createdAt" to now
                                            )).addOnSuccessListener {
                                                db.collection("adminAlerts").add(mapOf(
                                                    "uid" to target.third, "token" to token, "registration" to target.second,
                                                    "ownerEmail" to ownerEmail, "emailStatus" to if (ownerEmail.isNotBlank()) "pending" else "no_owner_email",
                                                    "title" to "ParkMate support message", "body" to alertText.trim(),
                                                    "reportId" to report.id, "conversationId" to report.id, "createdAt" to now
                                                )).addOnSuccessListener { alertDoc ->
                                                    dispatchParkMateEvent("ADMIN_ALERT", alertDoc.path)
                                                    alertSending = false
                                                    busyId = ""
                                                    alertFeedback = if (ownerEmail.isNotBlank()) "✓ Chat opened and message queued. Email delivery is pending worker confirmation." else "✓ Chat opened. Owner email is unavailable."
                                                    message = alertFeedback
                                                }.addOnFailureListener { error ->
                                                    alertSending = false
                                                    busyId = ""
                                                    alertFeedback = "Chat saved, but notification/email queue failed: ${error.localizedMessage ?: "Unknown error"}"
                                                    message = alertFeedback
                                                }
                                            }.addOnFailureListener { error ->
                                                alertSending = false; busyId = ""
                                                alertFeedback = "Chat created, but first message failed: ${error.localizedMessage ?: "Unknown error"}"
                                            }
                                            }.addOnFailureListener { error ->
                                                alertSending = false; busyId = ""
                                                alertFeedback = "Could not create admin chat: ${error.localizedMessage ?: "Firestore permission or network error"}"
                                                message = alertFeedback
                                                android.util.Log.e("ParkMateAdmin", "QR owner admin chat failed for report ${report.id}", error)
                                            }
                                        }
                                    }.addOnFailureListener { error ->
                                        alertSending = false; busyId = ""
                                        alertFeedback = "Could not check admin chat: ${error.localizedMessage ?: "Firestore permission or network error"}"
                                    }
                                },
                                enabled = !alertSending && busyId != report.id,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Mint)
                            ) { Text(if (alertSending) "Sending alert…" else "Send alert to QR owner") }
                            if (alertFeedback.isNotBlank()) {
                                Text(
                                    alertFeedback,
                                    color = if (alertFeedback.startsWith("✓")) Mint else Color(0xFFFFB4AB),
                                    fontSize = 11.sp
                                )
                            }
                            if (status == "pending") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { updateStatus(report, "resolved") }, enabled = busyId != report.id, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)) {
                                        Text(if (busyId == report.id) "Saving…" else "Mark as resolved")
                                    }
                                    OutlinedButton(onClick = { updateStatus(report, "dismissed") }, enabled = busyId != report.id, modifier = Modifier.weight(1f)) {
                                        Text("Dismiss")
                                    }
                                }
                            } else {
                                Text("Resolved/reviewed at: ${report.getLong("reviewedAt")?.let { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(it)) } ?: "—"}", color = Muted, fontSize = 10.sp)
                            }
                            OutlinedButton(onClick = { pendingDeleteReport = report }, enabled = busyId != report.id, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Delete, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Delete report")
                            }
                        }
                    }
                    if (message.isNotBlank()) item { Text(message, color = Muted, fontSize = 12.sp) }
                    }
                } else if (adminSection == "Support chats") {
                    NativeChatInboxScreen(adminOnly = true, modifier = Modifier.weight(1f))
                } else if (adminSection == "App updates") {
                    NativeAdminAppUpdatesPanel(modifier = Modifier.weight(1f))
                } else if (adminSection == "Beta feedback") {
                    NativeBetaFeedbackInboxScreen()
                } else {
                    val recipients = allUserProfiles.map { it.id }.filter { it != user?.uid && accountAccessStates[it] != false }
                    val recipientLabel = allUserProfiles.firstOrNull { it.id == messageRecipientUid }?.let { profile ->
                        profile.getString("displayName")?.takeIf { it.isNotBlank() }
                            ?: profile.getString("email")?.takeIf { it.isNotBlank() }
                    } ?: messageRecipientUid.ifBlank { "Select a user" }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CardBlock {
                            Text("ParkMate Team messages", color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Send a private message to one account or publish an announcement to all active users. Your personal administrator name is not shown to recipients.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = messageMode == "all", onClick = { messageMode = "all" }, label = { Text("All active users") })
                                FilterChip(selected = messageMode == "individual", onClick = { messageMode = "individual" }, label = { Text("One user") })
                            }
                            if (messageMode == "individual") {
                                Box {
                                    OutlinedButton(onClick = { recipientMenuOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Recipient: $recipientLabel") }
                                    DropdownMenu(expanded = recipientMenuOpen, onDismissRequest = { recipientMenuOpen = false }) {
                                        recipients.forEach { uid ->
                                            val label = allUserProfiles.firstOrNull { it.id == uid }?.let { profile ->
                                                profile.getString("displayName")?.takeIf { it.isNotBlank() }
                                                    ?: profile.getString("email")?.takeIf { it.isNotBlank() }
                                            } ?: uid
                                            DropdownMenuItem(text = { Text(label) }, onClick = { messageRecipientUid = uid; recipientMenuOpen = false })
                                        }
                                    }
                                }
                                if (recipients.isEmpty()) Text("No other QR owner accounts are available for selection yet.", color = Muted, fontSize = 11.sp)
                            }
                            OutlinedTextField(value = messageTitle, onValueChange = { messageTitle = it.take(90) }, label = { Text("Message title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(value = messageBody, onValueChange = { messageBody = it.take(1000) }, label = { Text("Message") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                            Button(
                                onClick = {
                                    val title = messageTitle.trim()
                                    val body = messageBody.trim()
                                    val target = messageRecipientUid
                                    if (title.isBlank() || body.isBlank() || (messageMode == "individual" && target.isBlank())) {
                                        message = "Enter a title and message, then select a recipient if sending privately."
                                        return@Button
                                    }
                                    messageSending = true
                                    val now = System.currentTimeMillis()
                                    val payload = if (messageMode == "all") {
                                        mapOf("title" to title, "body" to body, "senderLabel" to "ParkMate Team", "senderUid" to (user?.uid ?: ""), "createdAt" to now)
                                    } else {
                                        mapOf("title" to title, "body" to body, "senderLabel" to "ParkMate Team", "senderUid" to (user?.uid ?: ""), "createdAt" to now, "read" to false)
                                    }
                                    if (messageMode == "all") {
                                        db.collection("adminBroadcasts").add(payload)
                                            .addOnSuccessListener { doc ->
                                                dispatchParkMateEvent("ADMIN_BROADCAST", doc.path)
                                                messageSending = false
                                                message = "Announcement published to active-user inboxes."
                                                messageTitle = ""; messageBody = ""
                                            }.addOnFailureListener { error ->
                                                messageSending = false
                                                message = error.localizedMessage ?: "Message could not be sent. Check admin permissions and network."
                                            }
                                    } else {
                                        val conversationId = "direct_$target"
                                        val threadRef = db.collection("adminConversations").document(conversationId)
                                        val messageRef = threadRef.collection("messages").document()
                                        val chatText = "$title\n\n$body".take(1000)
                                        threadRef.get().addOnSuccessListener { existing ->
                                            val batch = db.batch()
                                            if (existing.exists()) {
                                                batch.update(threadRef, mapOf(
                                                    "status" to "open",
                                                    "lastMessage" to chatText,
                                                    "lastSenderRole" to "admin",
                                                    "lastMessageAt" to now,
                                                    "updatedAt" to now
                                                ))
                                            } else {
                                                batch.set(threadRef, mapOf(
                                                    "uid" to target,
                                                    "token" to "",
                                                    "registration" to recipientLabel,
                                                    "reportId" to "direct-message",
                                                    "status" to "open",
                                                    "createdAt" to now,
                                                    "updatedAt" to now,
                                                    "lastMessageAt" to now,
                                                    "lastMessage" to chatText,
                                                    "lastSenderRole" to "admin"
                                                ))
                                            }
                                            batch.set(messageRef, mapOf(
                                                "text" to chatText,
                                                "senderUid" to (user?.uid ?: ""),
                                                "senderRole" to "admin",
                                                "createdAt" to now
                                            ))
                                            batch.commit().addOnSuccessListener {
                                                dispatchParkMateEvent("ADMIN_CONVERSATION_MESSAGE", messageRef.path)
                                                messageSending = false
                                                message = "Private message sent. Its conversation and message history are saved in Inbox."
                                                messageTitle = ""; messageBody = ""
                                            }.addOnFailureListener { error ->
                                                messageSending = false
                                                message = error.localizedMessage ?: "Private message could not be saved."
                                            }
                                        }.addOnFailureListener { error ->
                                            messageSending = false
                                            message = error.localizedMessage ?: "Could not open the user's chat history."
                                        }
                                    }
                                },
                                enabled = !messageSending && messageTitle.isNotBlank() && messageBody.isNotBlank() && (messageMode == "all" || messageRecipientUid.isNotBlank()),
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)
                            ) { Text(if (messageSending) "Sending…" else if (messageMode == "all") "Send to all active users" else "Send private message") }
                        }
                        if (message.isNotBlank()) Text(message, color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    @Composable
    private fun NativeParkingAlertsScreen() {
        val context = LocalContext.current
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        var user by remember { mutableStateOf(auth.currentUser) }
        var vehicles by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
        var reportsByVehicle by remember { mutableStateOf<Map<String, List<com.google.firebase.firestore.DocumentSnapshot>>>(emptyMap()) }
        var message by remember { mutableStateOf("") }
        var pendingDelete by remember { mutableStateOf<com.google.firebase.firestore.DocumentSnapshot?>(null) }
        var confirmClearAll by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var subscriptionDoc by remember { mutableStateOf<com.google.firebase.firestore.DocumentSnapshot?>(null) }
        var globalFeatureFlags by remember { mutableStateOf<Map<String, Any>?>(null) }
        var userFeatureOverrides by remember { mutableStateOf<Map<String, Any>?>(null) }

        DisposableEffect(auth) {
            val listener = FirebaseAuth.AuthStateListener { user = it.currentUser }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
        DisposableEffect(user?.uid) {
            val current = user
            if (current == null) onDispose { } else {
                val listener = db.collection("users").document(current.uid).collection("vehicles")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) message = error.localizedMessage ?: "Could not load vehicles."
                        else vehicles = snapshot?.documents.orEmpty()
                    }
                val subscriptionListener = db.collection("subscriptions").document(current.uid)
                    .addSnapshotListener { snapshot, _ -> subscriptionDoc = snapshot?.takeIf { it.exists() } }
                val flagsListener = db.collection("appConfig").document("featureFlags")
                    .addSnapshotListener { snapshot, _ ->
                        @Suppress("UNCHECKED_CAST")
                        globalFeatureFlags = snapshot?.get("flags") as? Map<String, Any> ?: emptyMap()
                    }
                val overridesListener = db.collection("userFeatureAccess").document(current.uid)
                    .addSnapshotListener { snapshot, _ ->
                        @Suppress("UNCHECKED_CAST")
                        userFeatureOverrides = snapshot?.get("overrides") as? Map<String, Any> ?: emptyMap()
                    }
                onDispose { listener.remove(); subscriptionListener.remove(); flagsListener.remove(); overridesListener.remove() }
            }
        }
        val qrKey = vehicles.mapNotNull { v -> v.getString("qrToken")?.takeIf { it.isNotBlank() && v.getBoolean("qrDisabled") != true }?.let { v.id + ":" + it } }.joinToString("|")
        DisposableEffect(user?.uid, qrKey) {
            val listeners = vehicles.mapNotNull { vehicle ->
                val token = vehicle.getString("qrToken")
                if (token.isNullOrBlank() || vehicle.getBoolean("qrDisabled") == true || user == null) null
                else db.collection("publicVehicles").document(token).collection("reports")
                    .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) message = error.localizedMessage ?: "Could not load parking alerts."
                        else reportsByVehicle = reportsByVehicle + (vehicle.id to snapshot?.documents.orEmpty())
                    }
            }
            onDispose { listeners.forEach { it.remove() } }
        }

        if (pendingDelete != null) AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete this alert?") },
            text = { Text("This alert will be permanently removed from your account.") },
            confirmButton = { TextButton(onClick = {
                val report = pendingDelete ?: return@TextButton
                busy = true
                report.reference.delete().addOnSuccessListener { message = "Alert deleted." }
                    .addOnFailureListener { message = it.localizedMessage ?: "Could not delete alert." }
                    .addOnCompleteListener { busy = false; pendingDelete = null }
            }, enabled = !busy) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
        if (confirmClearAll) AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear all alerts?") },
            text = { Text("All alerts for your active vehicle QR codes will be permanently deleted.") },
            confirmButton = { TextButton(onClick = {
                val docs = reportsByVehicle.values.flatten()
                busy = true
                val batches = docs.chunked(400)
                fun deleteBatch(index: Int) {
                    if (index >= batches.size) { busy = false; confirmClearAll = false; message = "All alerts cleared."; return }
                    val batch = db.batch()
                    batches[index].forEach { batch.delete(it.reference) }
                    batch.commit().addOnSuccessListener { deleteBatch(index + 1) }
                        .addOnFailureListener { busy = false; message = it.localizedMessage ?: "Could not clear alerts." }
                }
                deleteBatch(0)
            }, enabled = !busy) { Text("Clear all") } },
            dismissButton = { TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") } }
        )

        Column(Modifier.fillMaxSize().imePadding().background(Brush.verticalGradient(listOf(PanelSoft.copy(alpha = 0.42f), Ink, Ink))).padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.padding(top = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PARKING ALERTS", color = Mint, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                        Text("Messages from visitors", color = PrimaryText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Alerts sent by people scanning your active vehicle QR stickers.", color = Muted, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) { TextButton(onClick = { confirmClearAll = true }, enabled = !busy && reportsByVehicle.values.any { it.isNotEmpty() }) { Text("Clear all", color = Color(0xFFFF9999)) }; if (Build.VERSION.SDK_INT >= 34) TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))) }) { Text("Full-screen access", color = Mint) } }
                }
            }
            if (user == null) CardBlock { SectionTitle("Sign in required", "Sign in from the Home tab to view your parking alerts.") }
            else if (vehicles.none { !it.getString("qrToken").isNullOrBlank() && it.getBoolean("qrDisabled") != true }) CardBlock { SectionTitle("No active QR stickers", "Generate a vehicle QR in QR Studio to receive parking alerts from visitors.") }
            else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                    vehicles.filter { !it.getString("qrToken").isNullOrBlank() && it.getBoolean("qrDisabled") != true }.forEach { vehicle ->
                        item(key = "header-${vehicle.id}") { Text(vehicle.getString("registration") ?: "Vehicle", color = Mint, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                        val reports = reportsByVehicle[vehicle.id].orEmpty()
                        if (reports.isEmpty()) item(key = "empty-${vehicle.id}") { CardBlock { Text("No alerts received for this vehicle yet.", color = Muted, fontSize = 12.sp) } }
                        items(reports, key = { "${vehicle.id}-${it.id}" }) { report ->
                            val createdAt = report.getLong("createdAt") ?: 0L
                            val urgent = report.getString("category") == "HIGH_LEVEL_ALERT"
                            CardBlock {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Notifications, contentDescription = null, tint = if (urgent) Color(0xFFFF7777) else Mint)
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(if (urgent) "URGENT: Immediate attention" else report.getString("category") ?: "Parking alert", color = if (urgent) Color(0xFFFF9999) else PrimaryText, fontWeight = FontWeight.Bold)
                                        Text(if (createdAt > 0) SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(createdAt)) else "Time unavailable", color = Muted, fontSize = 11.sp)
                                    }
                                    IconButton(onClick = { pendingDelete = report }, enabled = !busy) { Icon(Icons.Default.Delete, contentDescription = "Delete alert", tint = Color(0xFFFF9999)) }
                                }
                                Text(report.getString("message") ?: "", color = Color(0xFFEAF0F8), fontSize = 13.sp)
                                val acknowledged = report.getBoolean("acknowledgedByOwner") == true
                                if (urgent) {
                                    Text(if (acknowledged) "Acknowledged" else "Awaiting acknowledgement", color = if (acknowledged) Mint else Color(0xFFFFB36B), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    if (!acknowledged) {
                                        OutlinedButton(
                                            onClick = {
                                                busy = true
                                                report.reference.update(mapOf("acknowledgedByOwner" to true, "acknowledgedAt" to System.currentTimeMillis()))
                                                    .addOnSuccessListener {
                                                        report.reference.parent.parent?.id?.let { token ->
                                                            PremiumAlertReminderReceiver.cancel(context, token, report.id)
                                                        }
                                                        message = "Urgent alert acknowledged."
                                                    }
                                                    .addOnFailureListener { message = it.localizedMessage ?: "Could not acknowledge alert." }
                                                    .addOnCompleteListener { busy = false }
                                            },
                                            enabled = !busy
                                        ) { Text("Acknowledge alert") }
                                    }
                                }
                            }
                        }
                    }
                    if (message.isNotBlank()) item { Text(message, color = Muted, fontSize = 12.sp) }
                }
            }
        }
    }

    @Composable
    private fun NativeParkingHistoryScreen() {
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        val context = LocalContext.current
        var user by remember { mutableStateOf(auth.currentUser) }
        var vehicles by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
        var selectedVehicleId by remember { mutableStateOf<String?>(null) }
        var history by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
        var message by remember { mutableStateOf("") }
        var pendingDeleteLocationId by remember { mutableStateOf<String?>(null) }
        var deletingLocationId by remember { mutableStateOf<String?>(null) }

        DisposableEffect(auth) {
            val listener = FirebaseAuth.AuthStateListener { user = it.currentUser }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
        DisposableEffect(user?.uid) {
            val current = user
            if (current == null) onDispose { }
            else {
                val listener = db.collection("users").document(current.uid).collection("vehicles")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) message = error.localizedMessage ?: "Could not load vehicles."
                        else {
                            vehicles = snapshot?.documents.orEmpty()
                            if (selectedVehicleId == null) selectedVehicleId = vehicles.firstOrNull()?.id
                        }
                    }
                onDispose { listener.remove() }
            }
        }
        DisposableEffect(user?.uid, selectedVehicleId) {
            val current = user
            val vehicleId = selectedVehicleId
            if (current == null || vehicleId == null) {
                history = emptyList()
                onDispose { }
            } else {
                val listener = db.collection("users").document(current.uid)
                    .collection("vehicles").document(vehicleId).collection("parkingHistory")
                    .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(30)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) message = error.localizedMessage ?: "Could not load parking history."
                        else { history = snapshot?.documents.orEmpty(); message = "" }
                    }
                onDispose { listener.remove() }
            }
        }

        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF12243A), Ink, Ink))).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(Modifier.padding(top = 20.dp)) {
                Text("PARKING HISTORY", color = Mint, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                Text("Where you parked", color = PrimaryText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                Text("Your latest Bluetooth disconnect locations, synced from your account.", color = Muted, fontSize = 12.sp)
            }
            if (user == null) {
                CardBlock { SectionTitle("Sign in required", "Sign in from the Home tab to view your saved parking locations.") }
            } else if (vehicles.isEmpty()) {
                CardBlock { SectionTitle("No vehicles yet", "Add a vehicle in My Garage to start saving parking history.") }
            } else {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vehicles.forEach { vehicle ->
                        val active = selectedVehicleId == vehicle.id
                        FilterChip(
                            selected = active,
                            onClick = { selectedVehicleId = vehicle.id },
                            label = { Text(vehicle.getString("registration") ?: "Vehicle") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Lime,
                                selectedLabelColor = Ink,
                                labelColor = PrimaryText
                            )
                        )
                    }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                    if (history.isEmpty()) item {
                        CardBlock { SectionTitle("No parking saved yet", "When your selected car Bluetooth disconnects, ParkMate will save its parking location here.") }
                    }
                    items(history, key = { it.id }) { record ->
                        val latitude = record.getDouble("latitude")
                        val longitude = record.getDouble("longitude")
                        val accuracy = record.getDouble("accuracy")
                        val createdAt = record.getLong("createdAt") ?: 0L
                        CardBlock {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LocationOn, contentDescription = null, tint = Mint)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Parking location", color = PrimaryText, fontWeight = FontWeight.Bold)
                                    Text(if (createdAt > 0) SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(createdAt)) else "Time unavailable", color = Muted, fontSize = 12.sp)
                                }
                            }
                            if (latitude != null && longitude != null) {
                                Text(String.format(Locale.getDefault(), "%.6f, %.6f", latitude, longitude), color = PrimaryText, fontSize = 13.sp)
                                Text("GPS accuracy: ${accuracy?.let { "${it.toInt()} m" } ?: "Not recorded"}", color = Muted, fontSize = 11.sp)
                                OutlinedButton(onClick = {
                                    val label = vehicles.firstOrNull { it.id == selectedVehicleId }?.getString("registration") ?: "Parked vehicle"
                                    val geo = Uri.parse("geo:0,0?q=$latitude,$longitude($label)")
                                    context.startActivity(Intent(Intent.ACTION_VIEW, geo))
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open in Maps")
                                }
                                TextButton(
                                    onClick = { pendingDeleteLocationId = record.id },
                                    enabled = deletingLocationId == null,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFF8A8A))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Delete saved location", color = Color(0xFFFF8A8A))
                                }
                            } else {
                                Text("Location coordinates are unavailable for this record.", color = Muted, fontSize = 12.sp)
                            }
                        }
                    }
                    if (message.isNotBlank()) item { Text(message, color = Muted, fontSize = 12.sp) }
                }
            }
        }
        pendingDeleteLocationId?.let { locationId ->
            AlertDialog(
                onDismissRequest = { if (deletingLocationId == null) pendingDeleteLocationId = null },
                title = { Text("Delete saved location?") },
                text = { Text("This parking location will be permanently removed from your history.") },
                confirmButton = {
                    TextButton(
                        enabled = deletingLocationId == null,
                        onClick = {
                            val current = user
                            val vehicleId = selectedVehicleId
                            if (current == null || vehicleId == null) {
                                pendingDeleteLocationId = null
                            } else {
                                deletingLocationId = locationId
                                db.collection("users").document(current.uid)
                                    .collection("vehicles").document(vehicleId)
                                    .collection("parkingHistory").document(locationId)
                                    .delete()
                                    .addOnSuccessListener {
                                        deletingLocationId = null
                                        pendingDeleteLocationId = null
                                        message = "Saved parking location deleted."
                                    }
                                    .addOnFailureListener { error ->
                                        deletingLocationId = null
                                        message = error.localizedMessage ?: "Could not delete saved location."
                                    }
                            }
                        }
                    ) { Text(if (deletingLocationId != null) "Deleting…" else "Delete", color = Color(0xFFFF8A8A)) }
                },
                dismissButton = {
                    TextButton(
                        enabled = deletingLocationId == null,
                        onClick = { pendingDeleteLocationId = null }
                    ) { Text("Cancel") }
                }
            )
        }
    }

    @Composable
    private fun NativeQrStudioScreen() {
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        val context = LocalContext.current
        var user by remember { mutableStateOf(auth.currentUser) }
        var vehicles by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
        var selectedId by remember { mutableStateOf<String?>(null) }
        var qrUrl by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }
        var subscriptionDoc by remember { mutableStateOf<com.google.firebase.firestore.DocumentSnapshot?>(null) }
        var globalFeatureFlags by remember { mutableStateOf<Map<String, Any>?>(null) }
        var userFeatureOverrides by remember { mutableStateOf<Map<String, Any>?>(null) }
        var premiumStickerStyle by remember { mutableStateOf("Ocean") }
        val stickerPreferences = remember { context.getSharedPreferences("parkmate_qr_studio", Context.MODE_PRIVATE) }
        var customTopText by remember { mutableStateOf(stickerPreferences.getString("custom_top_text", "") ?: "") }
        var customBottomText by remember { mutableStateOf(stickerPreferences.getString("custom_bottom_text", "") ?: "") }
        var customTextSize by remember { mutableStateOf(stickerPreferences.getFloat("custom_text_size", 24f)) }
        var customTextColor by remember { mutableStateOf(stickerPreferences.getString("custom_text_color", "White") ?: "White") }
        var customTextAlignment by remember { mutableStateOf(stickerPreferences.getString("custom_text_alignment", "Center") ?: "Center") }
        LaunchedEffect(customTopText, customBottomText, customTextSize, customTextColor, customTextAlignment) {
            stickerPreferences.edit()
                .putString("custom_top_text", customTopText)
                .putString("custom_bottom_text", customBottomText)
                .putFloat("custom_text_size", customTextSize)
                .putString("custom_text_color", customTextColor)
                .putString("custom_text_alignment", customTextAlignment)
                .apply()
        }
        val canUsePremiumQrStudio = nativeHasPremiumFeature("qrStudio", subscriptionDoc, globalFeatureFlags, userFeatureOverrides)
        val effectiveStickerStyle = if (premiumStickerStyle == "Aurora" && canUsePremiumQrStudio) "Aurora" else "Ocean"
        DisposableEffect(auth) {
            val listener = FirebaseAuth.AuthStateListener { user = it.currentUser }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
        DisposableEffect(user?.uid) {
            val current = user
            if (current == null) onDispose { }
            else {
                val listener = db.collection("users").document(current.uid).collection("vehicles")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) message = error.localizedMessage ?: "Could not load vehicles."
                        else vehicles = snapshot?.documents.orEmpty()
                    }
                val subscriptionListener = db.collection("subscriptions").document(current.uid)
                    .addSnapshotListener { snapshot, _ -> subscriptionDoc = snapshot?.takeIf { it.exists() } }
                val flagsListener = db.collection("appConfig").document("featureFlags")
                    .addSnapshotListener { snapshot, _ ->
                        @Suppress("UNCHECKED_CAST")
                        globalFeatureFlags = snapshot?.get("flags") as? Map<String, Any> ?: emptyMap()
                    }
                val overridesListener = db.collection("userFeatureAccess").document(current.uid)
                    .addSnapshotListener { snapshot, _ ->
                        @Suppress("UNCHECKED_CAST")
                        userFeatureOverrides = snapshot?.get("overrides") as? Map<String, Any> ?: emptyMap()
                    }
                onDispose { listener.remove(); subscriptionListener.remove(); flagsListener.remove(); overridesListener.remove() }
            }
        }
        fun disableQr(vehicle: com.google.firebase.firestore.DocumentSnapshot) {
            val current = user ?: return
            val token = vehicle.getString("qrToken") ?: return
            busy = true
            db.collection("publicVehicles").document(token).delete()
                .onSuccessTask { db.collection("users").document(current.uid).collection("vehicles").document(vehicle.id)
                    .update(mapOf("qrDisabled" to true, "updatedAt" to System.currentTimeMillis())) }
                .addOnSuccessListener {
                    if (selectedId == vehicle.id) { qrUrl = null; selectedId = null }
                    busy = false
                    message = "QR disabled. The old sticker will no longer open the vehicle page."
                }
                .addOnFailureListener {
                    busy = false
                    message = it.localizedMessage ?: "Could not disable QR."
                }
        }
        fun prepareQr(vehicle: com.google.firebase.firestore.DocumentSnapshot) {
            val current = user ?: return
            val oldToken = vehicle.getString("qrToken")
            val token = oldToken ?: UUID.randomUUID().toString().replace("-", "")
            busy = true
            val publicData = hashMapOf<String, Any>(
                "vehicleId" to vehicle.id,
                                "registration" to (vehicle.getString("registration")?.takeIf { it.isNotBlank() } ?: "Vehicle"),
                "type" to (vehicle.getString("type") ?: "Car"),
                "makeModel" to (vehicle.getString("makeModel")?.takeIf { it.isNotBlank() } ?: (vehicle.getString("registration") ?: "Vehicle")),
                "color" to (vehicle.getString("color") ?: ""),
                "showPhone" to (vehicle.getBoolean("showPhone") ?: false),
                "showCall" to (vehicle.getBoolean("showCall") ?: vehicle.getBoolean("shareContact") ?: false),
                "showSms" to (vehicle.getBoolean("showSms") ?: vehicle.getBoolean("shareContact") ?: false),
                "showWhatsApp" to (vehicle.getBoolean("showWhatsApp") ?: vehicle.getBoolean("shareContact") ?: false),
                "updatedAt" to System.currentTimeMillis()
            )
            val allowContact = (publicData["showPhone"] as Boolean) ||
                (publicData["showCall"] as Boolean) || (publicData["showSms"] as Boolean) || (publicData["showWhatsApp"] as Boolean)
            if (allowContact) vehicle.getString("contactPhone")?.trim()?.takeIf { it.isNotBlank() }?.let { publicData["contactPhone"] = it }
            db.collection("users").document(current.uid).collection("vehicles").document(vehicle.id)
                .update(mapOf("qrToken" to token, "qrDisabled" to false, "updatedAt" to System.currentTimeMillis()))
                .onSuccessTask { db.collection("publicVehicles").document(token).set(publicData) }
                .addOnSuccessListener {
                    selectedId = vehicle.id
                    qrUrl = "https://parkmate-qr.web.app/v/" + token
                    busy = false
                    message = "Vehicle QR is ready."
                }
                .addOnFailureListener {
                    busy = false
                    message = it.localizedMessage ?: "Could not create vehicle QR."
                }
        }
        val selected = vehicles.firstOrNull { it.id == selectedId }
        val bitmap = remember(qrUrl) {
            qrUrl?.let { value ->
                runCatching {
                    val matrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 640, 640, mapOf(EncodeHintType.MARGIN to 1))
                    Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).also { image ->
                        for (x in 0 until 640) for (y in 0 until 640) {
                            image.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                        }
                    }
                }.getOrNull()
            }
        }

        val stickerBitmap = remember(bitmap, selectedId, vehicles, effectiveStickerStyle, customTopText, customBottomText, customTextSize, customTextColor) {
            bitmap?.let { qr ->
                runCatching {
                    // Premium 3.5-inch square windshield decal, matching the web sticker palette.
                    val output = Bitmap.createBitmap(1400, 1400, Bitmap.Config.ARGB_8888).apply { density = 400 }
                    val canvas = android.graphics.Canvas(output)
                    canvas.scale(1.4f, 1.4f)

                    val backgroundPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        shader = android.graphics.LinearGradient(
                            0f, 0f, 1000f, 1000f,
                            if (effectiveStickerStyle == "Aurora") intArrayOf(
                                android.graphics.Color.rgb(28, 28, 64),
                                android.graphics.Color.rgb(66, 42, 112),
                                android.graphics.Color.rgb(18, 75, 91)
                            ) else intArrayOf(
                                android.graphics.Color.rgb(16, 42, 67),
                                android.graphics.Color.rgb(23, 76, 101),
                                android.graphics.Color.rgb(29, 53, 87)
                            ),
                            null,
                            android.graphics.Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRoundRect(8f, 8f, 992f, 992f, 42f, 42f, backgroundPaint)

                    val accent = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        shader = android.graphics.LinearGradient(
                            8f, 0f, 992f, 0f,
                            intArrayOf(
                                if (effectiveStickerStyle == "Aurora") android.graphics.Color.rgb(170, 139, 255) else android.graphics.Color.rgb(255, 184, 107),
                                if (effectiveStickerStyle == "Aurora") android.graphics.Color.rgb(100, 218, 255) else android.graphics.Color.rgb(255, 127, 107),
                                if (effectiveStickerStyle == "Aurora") android.graphics.Color.rgb(112, 245, 204) else android.graphics.Color.rgb(112, 225, 209)
                            ),
                            null,
                            android.graphics.Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRoundRect(8f, 8f, 992f, 24f, 8f, 8f, accent)

                    val white = android.graphics.Color.rgb(247, 251, 255)
                    val mint = if (effectiveStickerStyle == "Aurora") android.graphics.Color.rgb(112, 245, 204) else android.graphics.Color.rgb(112, 225, 209)
                    val muted = android.graphics.Color.rgb(197, 216, 229)
                    val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = white
                        textAlign = android.graphics.Paint.Align.LEFT
                        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                    }
                    val markPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        shader = android.graphics.LinearGradient(
                            54f, 55f, 126f, 130f,
                            if (effectiveStickerStyle == "Aurora") intArrayOf(android.graphics.Color.rgb(170, 139, 255), android.graphics.Color.rgb(100, 218, 255))
                            else intArrayOf(android.graphics.Color.rgb(255, 207, 138), android.graphics.Color.rgb(255, 144, 111)),
                            null,
                            android.graphics.Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRoundRect(54f, 52f, 126f, 124f, 18f, 18f, markPaint)
                    textPaint.color = android.graphics.Color.rgb(16, 42, 67)
                    textPaint.textAlign = android.graphics.Paint.Align.CENTER
                    textPaint.textSize = 48f
                    canvas.drawText("P", 90f, 104f, textPaint)

                    textPaint.color = white
                    textPaint.textAlign = android.graphics.Paint.Align.LEFT
                    textPaint.textSize = 43f
                    canvas.drawText("ParkMate QR", 148f, 88f, textPaint)
                    textPaint.color = mint
                    textPaint.textSize = 15f
                    textPaint.letterSpacing = 0.12f
                    canvas.drawText("SMART PARKING CONTACT", 150f, 113f, textPaint)

                    val dividerPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.argb(75, 255, 255, 255)
                        strokeWidth = 2f
                    }
                    canvas.drawLine(54f, 150f, 946f, 150f, dividerPaint)

                    textPaint.color = muted
                    textPaint.textAlign = android.graphics.Paint.Align.CENTER
                    textPaint.textSize = 17f
                    textPaint.letterSpacing = 0.08f
                    canvas.drawText("VEHICLE IDENTIFICATION", 500f, 190f, textPaint)
                    textPaint.color = white
                    textPaint.textSize = 43f
                    textPaint.letterSpacing = 0f
                    canvas.drawText((selected?.getString("registration") ?: "Vehicle").take(26), 500f, 242f, textPaint)

                    val customColor = when (customTextColor) { "Mint" -> mint; "Amber" -> android.graphics.Color.rgb(255, 190, 120); else -> white }
                    textPaint.color = customColor
                    val customAlign = when (customTextAlignment) {
                        "Left" -> android.graphics.Paint.Align.LEFT
                        "Right" -> android.graphics.Paint.Align.RIGHT
                        else -> android.graphics.Paint.Align.CENTER
                    }
                    val customX = when (customTextAlignment) { "Left" -> 78f; "Right" -> 922f; else -> 500f }
                    textPaint.textAlign = customAlign
                    textPaint.textSize = customTextSize.coerceIn(14f, 34f)
                    textPaint.letterSpacing = 0f
                    if (customTopText.isNotBlank()) canvas.drawText(customTopText.trim().take(36), customX, 278f, textPaint)

                    val qrPanelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE
                    }
                    canvas.drawRoundRect(174f, 292f, 826f, 882f, 28f, 28f, qrPanelPaint)
                    val qrBorderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = mint
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = 7f
                    }
                    canvas.drawRoundRect(174f, 292f, 826f, 882f, 28f, 28f, qrBorderPaint)
                    canvas.drawBitmap(qr, null, android.graphics.Rect(224, 322, 776, 852), null)

                    textPaint.color = customColor
                    textPaint.textSize = customTextSize.coerceIn(14f, 34f)
                    textPaint.letterSpacing = 0f
                    if (customBottomText.isNotBlank()) canvas.drawText(customBottomText.trim().take(36), customX, 912f, textPaint)
                    textPaint.color = white
                    textPaint.textSize = 22f
                    textPaint.letterSpacing = 0.06f
                    canvas.drawText("SCAN FOR PARKING CONTACT", 500f, 958f, textPaint)
                    textPaint.color = muted
                    textPaint.textSize = 16f
                    textPaint.letterSpacing = 0f
                    canvas.drawText("Keep this sticker visible on your vehicle", 500f, 982f, textPaint)
                    output
                }.getOrNull()
            }
        }
        fun saveOrShareSticker(share: Boolean) {
            val image = stickerBitmap ?: return
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "ParkMate-${(selected?.getString("registration") ?: "QR").replace(" ", "-")}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ParkMate")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri == null) { message = "Could not save sticker. Please try again."; return }
            try {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    if (!image.compress(Bitmap.CompressFormat.PNG, 100, stream)) error("Image encoding failed")
                } ?: error("Could not open image destination")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
                if (share) {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Share ParkMate sticker"))
                } else message = "Printable sticker saved in Gallery > Pictures > ParkMate."
            } catch (error: Exception) {
                context.contentResolver.delete(uri, null, null)
                message = error.localizedMessage ?: "Could not export sticker."
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().background(Brush.verticalGradient(listOf(PanelSoft.copy(alpha = 0.42f), Ink, Ink))).padding(horizontal = 20.dp).padding(bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.padding(top = 20.dp)) {
                Text("PARKMATE QR STUDIO", color = Mint, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                Text("Your parking QR", color = PrimaryText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                Text("Generate a native QR sticker for visitors. The public scan page opens in their phone browser.", color = Muted, fontSize = 12.sp)
            }
            if (user == null) {
                CardBlock { SectionTitle("Sign in required", "Sign in from the Home tab to manage your QR codes.") }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                    if (vehicles.isEmpty()) { CardBlock { SectionTitle("No vehicles yet", "Add a vehicle in My Garage first.") } }
                    vehicles.forEach { vehicle ->
                        val active = !vehicle.getString("qrToken").isNullOrBlank() && vehicle.getBoolean("qrDisabled") != true
                        CardBlock {
                            Text(vehicle.getString("registration") ?: "Vehicle", color = PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(vehicle.getString("makeModel") ?: vehicle.getString("type") ?: "Vehicle", color = Muted, fontSize = 12.sp)
                            Button(onClick = { prepareQr(vehicle) }, enabled = !busy, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)) {
                                Text(if (active) "View QR" else if (!vehicle.getString("qrToken").isNullOrBlank()) "Enable QR" else "Generate QR")
                            }
                            if (active) OutlinedButton(onClick = { disableQr(vehicle) }, enabled = !busy, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFA5A5))) {
                                Text("Disable QR")
                            }
                        }
                    }
                    if (selected != null && bitmap != null && stickerBitmap != null) {
                        CardBlock {
                            SectionTitle("Printable QR sticker", selected.getString("registration") ?: "Vehicle QR")
                            Text("STICKER STYLE", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { premiumStickerStyle = "Ocean" }, modifier = Modifier.weight(1f)) {
                                    Text(if (effectiveStickerStyle == "Ocean") "✓ Ocean · Free" else "Ocean · Free")
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (canUsePremiumQrStudio) premiumStickerStyle = "Aurora"
                                        else message = "Aurora sticker style is included with Basic, Plus and Pro plans."
                                    },
                                    modifier = Modifier.weight(1f),
                                    enabled = canUsePremiumQrStudio
                                ) {
                                    Text(if (effectiveStickerStyle == "Aurora") "✓ Aurora · Premium" else "Aurora · Premium")
                                }
                            }
                            Text("CUSTOM STICKER TEXT", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            OutlinedTextField(value = customTopText, onValueChange = { customTopText = it.take(36) }, modifier = Modifier.fillMaxWidth(), label = { Text("Text above QR") }, placeholder = { Text("e.g. Please scan for parking help") }, singleLine = true, colors = fieldColors())
                            OutlinedTextField(value = customBottomText, onValueChange = { customBottomText = it.take(36) }, modifier = Modifier.fillMaxWidth(), label = { Text("Text below QR") }, placeholder = { Text("e.g. Thank you for keeping this spot clear") }, singleLine = true, colors = fieldColors())
                            Text("Text size · ${customTextSize.toInt()} px", color = Muted, fontSize = 12.sp)
                            Slider(value = customTextSize, onValueChange = { customTextSize = it }, valueRange = 14f..34f)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("White", "Mint", "Amber").forEach { option ->
                                    FilterChip(selected = customTextColor == option, onClick = { customTextColor = option }, label = { Text(option) })
                                }
                            }
                            Text("TEXT ALIGNMENT", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Left", "Center", "Right").forEach { option ->
                                    FilterChip(selected = customTextAlignment == option, onClick = { customTextAlignment = option }, label = { Text(option) })
                                }
                            }
                            Text("Your custom text is printed into the sticker image. It does not change the permanent QR destination.", color = Muted, fontSize = 11.sp)
                            Image(bitmap = stickerBitmap.asImageBitmap(), contentDescription = "Printable ParkMate vehicle QR sticker", modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color.White))
                            Button(onClick = { saveOrShareSticker(false) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)) {
                                Text("Save printable sticker to Gallery")
                            }
                            OutlinedButton(onClick = { saveOrShareSticker(true) }, modifier = Modifier.fillMaxWidth()) { Text("Share sticker image") }
                            OutlinedButton(onClick = {
                                val image = stickerBitmap
                                if (image == null) message = "Sticker image is not ready."
                                else runCatching { printStickerAtExactSize(image) }
                                    .onFailure { message = it.localizedMessage ?: "Could not open the print service." }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Print sticker") }
                            OutlinedButton(onClick = {
                                val url = qrUrl
                                if (url.isNullOrBlank()) {
                                    message = "QR link is not ready yet."
                                } else {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("ParkMate QR link", url))
                                    message = "QR link copied. You can paste it anywhere."
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Copy QR link") }
                            OutlinedButton(onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, qrUrl) }
                                startActivity(Intent.createChooser(share, "Share ParkMate QR link"))
                            }, modifier = Modifier.fillMaxWidth()) { Text("Share QR link") }
                            OutlinedButton(onClick = {
                                qrUrl?.let { url -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                    .onFailure { message = it.localizedMessage ?: "Could not open the public QR page." } }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Preview public QR page") }
                        }
                    }
                    if (message.isNotBlank()) Text(message, color = Muted, fontSize = 12.sp)
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun NativeGarageScreen(onNavigate: (Int) -> Unit) {
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        val context = LocalContext.current
        var user by remember { mutableStateOf(auth.currentUser) }
        var vehicles by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
        var subscriptionDoc by remember { mutableStateOf<com.google.firebase.firestore.DocumentSnapshot?>(null) }
        var globalFeatureFlags by remember { mutableStateOf<Map<String, Any>?>(null) }
        var userFeatureOverrides by remember { mutableStateOf<Map<String, Any>?>(null) }
        var registration by remember { mutableStateOf("") }
        var makeModel by remember { mutableStateOf("") }
        var displayName by remember { mutableStateOf("") }
        var color by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var contactPhone by remember { mutableStateOf("") }
        var showPhone by remember { mutableStateOf(false) }
        var showCall by remember { mutableStateOf(false) }
        var showSms by remember { mutableStateOf(false) }
        var showWhatsApp by remember { mutableStateOf(false) }
        var type by remember { mutableStateOf("Car") }
        var editingId by remember { mutableStateOf<String?>(null) }
        var showForm by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }
        var typeMenu by remember { mutableStateOf(false) }
        var pendingLocationVehicleId by remember { mutableStateOf<String?>(null) }
        val garageScrollState = rememberScrollState()
        LaunchedEffect(showForm) {
            if (showForm) {
                kotlinx.coroutines.delay(280)
                garageScrollState.animateScrollTo(garageScrollState.maxValue)
                kotlinx.coroutines.delay(180)
                garageScrollState.animateScrollTo(garageScrollState.maxValue)
            }
        }

        fun captureCurrentLocation(vehicleId: String) {
            val current = user ?: run { message = "Sign in to save a parking location."; return }
            val fineGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val coarseGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!fineGranted && !coarseGranted) { message = "Location permission is required."; return }
            busy = true
            message = "Getting your current location…"
            try {
                LocationServices.getFusedLocationProviderClient(context)
                    .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                    .addOnSuccessListener { location ->
                        if (location == null) {
                            busy = false
                            message = "Could not determine your location. Turn on GPS and try again."
                        } else {
                            val record = hashMapOf<String, Any>(
                                "latitude" to location.latitude,
                                "longitude" to location.longitude,
                                "accuracy" to location.accuracy.toDouble(),
                                "createdAt" to System.currentTimeMillis()
                            )
                            db.collection("users").document(current.uid).collection("vehicles")
                                .document(vehicleId).collection("parkingHistory").add(record)
                                .addOnSuccessListener { busy = false; message = "Current parking location saved securely." }
                                .addOnFailureListener { busy = false; message = it.localizedMessage ?: "Could not save parking location." }
                        }
                    }
                    .addOnFailureListener { busy = false; message = it.localizedMessage ?: "Location request failed." }
            } catch (_: SecurityException) {
                busy = false
                message = "Location permission is required. Please allow it and try again."
            }
        }
        val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            val target = pendingLocationVehicleId
            pendingLocationVehicleId = null
            if (granted && target != null) captureCurrentLocation(target)
            else message = "Location permission was denied. Allow location access to save your parking spot."
        }

        DisposableEffect(auth) {
            val listener = FirebaseAuth.AuthStateListener { user = it.currentUser }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
        DisposableEffect(user?.uid) {
            val current = user
            if (current == null) onDispose { }
            else {
                val registrationListener = db.collection("users").document(current.uid).collection("vehicles")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) message = error.localizedMessage ?: "Could not load vehicles."
                        else vehicles = snapshot?.documents.orEmpty()
                    }
                val subscriptionListener = db.collection("subscriptions").document(current.uid).addSnapshotListener { snapshot, _ -> subscriptionDoc = snapshot?.takeIf { it.exists() } }
                val flagsListener = db.collection("appConfig").document("featureFlags").addSnapshotListener { snapshot, _ ->
                    @Suppress("UNCHECKED_CAST")
                    globalFeatureFlags = snapshot?.get("flags") as? Map<String, Any> ?: emptyMap()
                }
                val overridesListener = db.collection("userFeatureAccess").document(current.uid).addSnapshotListener { snapshot, _ ->
                    @Suppress("UNCHECKED_CAST")
                    userFeatureOverrides = snapshot?.get("overrides") as? Map<String, Any> ?: emptyMap()
                }
                onDispose { registrationListener.remove(); subscriptionListener.remove(); flagsListener.remove(); overridesListener.remove() }
            }
        }

        fun resetForm() {
            registration = ""; makeModel = ""; displayName = ""; color = ""; notes = ""; contactPhone = ""
            showPhone = false; showCall = false; showSms = false; showWhatsApp = false
            type = "Car"; editingId = null; showForm = false
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(garageScrollState).imePadding().background(Brush.verticalGradient(listOf(Color(0xFF12243A), Ink, Ink))).padding(horizontal = 20.dp).padding(bottom = 52.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("MY GARAGE", color = Mint, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                    Text("Your vehicles", color = PrimaryText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Manage the vehicles linked to your ParkMate account.", color = Muted, fontSize = 12.sp)
                }
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Lime), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = Ink)
                }
            }
            if (user == null) {
                CardBlock {
                    SectionTitle("Sign in required", "Sign in from the Home tab to manage your vehicles.")
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlinedButton(onClick = { onNavigate(2) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.QrCode2, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("QR Studio")
                    }
                    OutlinedButton(onClick = { onNavigate(3) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.History, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Parking History")
                    }
                }
                val allowedVehicleCount = nativeVehicleLimit(subscriptionDoc, globalFeatureFlags, userFeatureOverrides)
                val canAddVehicle = vehicles.size < allowedVehicleCount
                Button(onClick = {
                    if (!canAddVehicle) message = if (allowedVehicleCount == 1) "Your current plan allows 1 vehicle. Upgrade to Plus or Pro to add more." else "Your vehicle limit has been reached."
                    else { resetForm(); showForm = true }
                }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(15.dp), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)) {
                    Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Add vehicle", fontWeight = FontWeight.Bold)
                }
                Text("${vehicles.size} / ${allowedVehicleCount} vehicle slots used", color = Muted, fontSize = 11.sp)
                if (showForm) {
                    CardBlock {
                        SectionTitle(if (editingId == null) "Add a vehicle" else "Edit vehicle", "Details are saved securely to your ParkMate account.")
                        OutlinedTextField(registration, { registration = it }, label = { Text("Registration number *") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                        OutlinedTextField(makeModel, { makeModel = it }, label = { Text("Make and model *") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                        OutlinedTextField(displayName, { displayName = it }, label = { Text("Display name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                        OutlinedTextField(color, { color = it }, label = { Text("Vehicle colour") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                        ExposedDropdownMenuBox(expanded = typeMenu, onExpandedChange = { typeMenu = !typeMenu }) {
                            OutlinedTextField(type, {}, readOnly = true, label = { Text("Vehicle type") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeMenu) }, modifier = Modifier.fillMaxWidth().menuAnchor(), colors = fieldColors())
                            ExposedDropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                                listOf("Car", "Bike", "Scooter", "Other").forEach { item ->
                                    DropdownMenuItem(text = { Text(item) }, onClick = { type = item; typeMenu = false })
                                }
                            }
                        }
                        OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2, colors = fieldColors())
                        OutlinedTextField(contactPhone, { contactPhone = it }, label = { Text("Contact / WhatsApp number (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                        Text("Public QR contact permissions", color = Mint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Show contact number", color = PrimaryText, modifier = Modifier.weight(1f))
                            Switch(checked = showPhone, onCheckedChange = { showPhone = it })
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Allow direct calls", color = PrimaryText, modifier = Modifier.weight(1f))
                            Switch(checked = showCall, onCheckedChange = { showCall = it })
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Allow SMS", color = PrimaryText, modifier = Modifier.weight(1f))
                            Switch(checked = showSms, onCheckedChange = { showSms = it })
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Allow WhatsApp", color = PrimaryText, modifier = Modifier.weight(1f))
                            Switch(checked = showWhatsApp, onCheckedChange = { showWhatsApp = it })
                        }
                        Button(onClick = {
                            val current = user ?: return@Button
                            if (registration.isBlank() || makeModel.isBlank()) { message = "Registration number and make/model are required."; return@Button }
                            val currentLimit = nativeVehicleLimit(subscriptionDoc, globalFeatureFlags, userFeatureOverrides)
                            if (editingId == null && vehicles.size >= currentLimit) { message = "Your current plan allows ${currentLimit} vehicle(s). Upgrade your plan to add more."; return@Button }
                            busy = true
                            val data = hashMapOf<String, Any>(
                                "registration" to registration.trim().uppercase(), "type" to type,
                                "makeModel" to makeModel.trim(), "displayName" to displayName.trim(),
                                "color" to color.trim(), "notes" to notes.trim(), "contactPhone" to contactPhone.trim(),
                                "showPhone" to showPhone, "showCall" to showCall, "showSms" to showSms, "showWhatsApp" to showWhatsApp,
                                "shareContact" to (showPhone || showCall || showSms || showWhatsApp), "updatedAt" to System.currentTimeMillis()
                            )
                            val collection = db.collection("users").document(current.uid).collection("vehicles")
                            val wasEditing = editingId != null
                            if (!wasEditing) {
                                data["createdAt"] = System.currentTimeMillis()
                                collection.add(data)
                                    .addOnSuccessListener { busy = false; message = "Vehicle added."; resetForm() }
                                    .addOnFailureListener { busy = false; message = it.localizedMessage ?: "Could not add vehicle." }
                            } else {
                                val currentVehicleId = editingId!!
                                val existingVehicle = vehicles.firstOrNull { it.id == currentVehicleId }
                                val activeToken = existingVehicle?.getString("qrToken")
                                    ?.takeIf { it.isNotBlank() && existingVehicle.getBoolean("qrDisabled") != true }
                                collection.document(currentVehicleId).update(data)
                                    .onSuccessTask {
                                        if (activeToken.isNullOrBlank()) com.google.android.gms.tasks.Tasks.forResult<Void>(null)
                                        else {
                                            val publicData = hashMapOf<String, Any>(
                                                "vehicleId" to currentVehicleId,
                                                                                                "registration" to registration.trim().uppercase(),
                                                "type" to type,
                                                "makeModel" to makeModel.trim(),
                                                "color" to color.trim(),
                                                "showPhone" to showPhone,
                                                "showCall" to showCall,
                                                "showSms" to showSms,
                                                "showWhatsApp" to showWhatsApp,
                                                "updatedAt" to System.currentTimeMillis()
                                            )
                                            if ((showPhone || showCall || showSms || showWhatsApp) && contactPhone.isNotBlank()) {
                                                publicData["contactPhone"] = contactPhone.trim()
                                            }
                                            db.collection("publicVehicles").document(activeToken).set(publicData)
                                        }
                                    }
                                    .addOnSuccessListener { busy = false; message = "Vehicle updated."; resetForm() }
                                    .addOnFailureListener { busy = false; message = it.localizedMessage ?: "Could not update vehicle." }
                            }
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)) {
                            Text(if (busy) "Saving…" else "Save vehicle", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = { resetForm() }, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
                    }
                }
                Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (vehicles.isEmpty()) {
                        CardBlock {
                            Text("Your garage is empty", color = PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("Add your first car, bike or scooter to get started.", color = Muted, fontSize = 13.sp)
                        }
                    }
                    vehicles.forEach { vehicle ->
                        CardBlock {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(vehicle.getString("registration") ?: "Vehicle", color = PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Text(listOfNotNull(vehicle.getString("makeModel"), vehicle.getString("type"), vehicle.getString("color")).filter { it.isNotBlank() }.joinToString(" • "), color = Muted, fontSize = 12.sp)
                                    vehicle.getString("displayName")?.takeIf { it.isNotBlank() }?.let { Text(it, color = Mint, fontSize = 11.sp) }
                                }
                                IconButton(onClick = {
                                    registration = vehicle.getString("registration") ?: ""
                                    makeModel = vehicle.getString("makeModel") ?: ""
                                    displayName = vehicle.getString("displayName") ?: ""
                                    color = vehicle.getString("color") ?: ""
                                    notes = vehicle.getString("notes") ?: ""
                                    contactPhone = vehicle.getString("contactPhone") ?: ""
                                    showPhone = vehicle.getBoolean("showPhone") ?: false
                                    showCall = vehicle.getBoolean("showCall") ?: vehicle.getBoolean("shareContact") ?: false
                                    showSms = vehicle.getBoolean("showSms") ?: vehicle.getBoolean("shareContact") ?: false
                                    showWhatsApp = vehicle.getBoolean("showWhatsApp") ?: vehicle.getBoolean("shareContact") ?: false
                                    type = vehicle.getString("type") ?: "Car"
                                    editingId = vehicle.id; showForm = true
                                }) { Icon(Icons.Default.Edit, contentDescription = "Edit vehicle", tint = Mint) }
                                IconButton(onClick = {
                                    val fineGranted = ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                    val coarseGranted = ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                    if (fineGranted || coarseGranted) captureCurrentLocation(vehicle.id)
                                    else {
                                        pendingLocationVehicleId = vehicle.id
                                        locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                    }
                                }) { Icon(Icons.Default.LocationOn, contentDescription = "Save current parking location", tint = Mint) }
                                IconButton(onClick = {
                                    val current = user ?: return@IconButton
                                    val token = vehicle.getString("qrToken")
                                    val removePublicQr = if (!token.isNullOrBlank()) db.collection("publicVehicles").document(token).delete()
                                        else com.google.android.gms.tasks.Tasks.forResult<Void>(null)
                                    removePublicQr.onSuccessTask {
                                        db.collection("users").document(current.uid).collection("vehicles").document(vehicle.id).delete()
                                    }.addOnSuccessListener { message = "Vehicle and its public QR were deleted." }
                                        .addOnFailureListener { message = it.localizedMessage ?: "Could not delete vehicle." }
                                }) { Icon(Icons.Default.Delete, contentDescription = "Delete vehicle", tint = Color(0xFFFFA5A5)) }
                            }
                            val phoneVisible = vehicle.getBoolean("showPhone") ?: false
                            val callVisible = vehicle.getBoolean("showCall") ?: vehicle.getBoolean("shareContact") ?: false
                            val smsVisible = vehicle.getBoolean("showSms") ?: vehicle.getBoolean("shareContact") ?: false
                            val whatsappVisible = vehicle.getBoolean("showWhatsApp") ?: vehicle.getBoolean("shareContact") ?: false
                            Text("PUBLIC CONTACT VISIBILITY", color = Mint, fontSize = 10.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                            fun updateContactVisibility(field: String, enabled: Boolean) {
                                val current = user ?: return
                                val nextPhone = if (field == "showPhone") enabled else phoneVisible
                                val nextCall = if (field == "showCall") enabled else callVisible
                                val nextSms = if (field == "showSms") enabled else smsVisible
                                val nextWhatsApp = if (field == "showWhatsApp") enabled else whatsappVisible
                                val anyContact = nextPhone || nextCall || nextSms || nextWhatsApp
                                busy = true
                                db.collection("users").document(current.uid).collection("vehicles").document(vehicle.id)
                                    .update(mapOf(field to enabled, "shareContact" to anyContact, "updatedAt" to System.currentTimeMillis()))
                                    .addOnSuccessListener {
                                        val token = vehicle.getString("qrToken")
                                        if (!token.isNullOrBlank() && vehicle.getBoolean("qrDisabled") != true) {
                                            val publicData = hashMapOf<String, Any>(
                                                "vehicleId" to vehicle.id,
                                                                                                "registration" to (vehicle.getString("registration")?.takeIf { it.isNotBlank() } ?: "Vehicle"),
                                                "type" to (vehicle.getString("type") ?: "Car"),
                                                "makeModel" to (vehicle.getString("makeModel")?.takeIf { it.isNotBlank() } ?: (vehicle.getString("registration") ?: "Vehicle")),
                                                "color" to (vehicle.getString("color") ?: ""),
                                                "showPhone" to nextPhone,
                                                "showCall" to nextCall,
                                                "showSms" to nextSms,
                                                "showWhatsApp" to nextWhatsApp,
                                                "updatedAt" to System.currentTimeMillis()
                                            )
                                            if (anyContact) vehicle.getString("contactPhone")?.takeIf { it.isNotBlank() }?.let { publicData["contactPhone"] = it }
                                            db.collection("publicVehicles").document(token).set(publicData)
                                                .addOnSuccessListener { busy = false; message = "Public contact visibility updated." }
                                                .addOnFailureListener { busy = false; message = it.localizedMessage ?: "Could not update public QR contact settings." }
                                        } else {
                                            busy = false
                                            message = "Contact visibility saved. It will apply when you enable the QR."
                                        }
                                    }
                                    .addOnFailureListener { busy = false; message = it.localizedMessage ?: "Could not update contact visibility." }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Show number", color = PrimaryText, modifier = Modifier.weight(1f), fontSize = 11.sp)
                                    Switch(checked = phoneVisible, onCheckedChange = { updateContactVisibility("showPhone", it) })
                                }
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Direct call", color = PrimaryText, modifier = Modifier.weight(1f), fontSize = 11.sp)
                                    Switch(checked = callVisible, onCheckedChange = { updateContactVisibility("showCall", it) })
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    Text("SMS", color = PrimaryText, modifier = Modifier.weight(1f), fontSize = 11.sp)
                                    Switch(checked = smsVisible, onCheckedChange = { updateContactVisibility("showSms", it) })
                                }
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    Text("WhatsApp", color = PrimaryText, modifier = Modifier.weight(1f), fontSize = 11.sp)
                                    Switch(checked = whatsappVisible, onCheckedChange = { updateContactVisibility("showWhatsApp", it) })
                                }
                            }
                        }
                    }
                }
                if (message.isNotBlank()) Text(message, color = Muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun CompanionScreen(onNavigate: (Int) -> Unit) {
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        var user by remember { mutableStateOf(auth.currentUser) }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var isSignUp by remember { mutableStateOf(false) }
        var vehicles by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        var selectedVehicle by remember { mutableStateOf<Pair<String, String>?>(null) }
        var devices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
        var selectedDevice by remember { mutableStateOf<BluetoothDevice?>(null) }
        var message by remember { mutableStateOf("Sign in to your ParkMate account.") }
        var homePlan by remember { mutableStateOf("FREE") }
        var homePlanExpiry by remember { mutableStateOf<Long?>(null) }
        var subscriptionDoc by remember { mutableStateOf<com.google.firebase.firestore.DocumentSnapshot?>(null) }
        var globalFeatureFlags by remember { mutableStateOf<Map<String, Any>?>(null) }
        var userFeatureOverrides by remember { mutableStateOf<Map<String, Any>?>(null) }
        var parkingSessions7d by remember { mutableStateOf(0) }
        var parkingSessions30d by remember { mutableStateOf(0) }
        var busiestParkingDay by remember { mutableStateOf<String?>(null) }
        var lastParkingSavedAt by remember { mutableStateOf<Long?>(null) }
        val accountPreferences = remember { getSharedPreferences("parkmate_preferences", MODE_PRIVATE) }
        var profilePhotoUri by remember { mutableStateOf(accountPreferences.getString("profile_photo_uri", null)) }
        val profileBitmap = remember(profilePhotoUri) {
            runCatching {
                profilePhotoUri?.let { saved -> contentResolver.openInputStream(Uri.parse(saved))?.use { BitmapFactory.decodeStream(it) } }
            }.getOrNull()
        }
        val monitorPreferences = remember { getSharedPreferences("parkmate_monitor", MODE_PRIVATE) }
        var monitoring by remember { mutableStateOf(monitorPreferences.getBoolean("monitoring", false)) }
        var showDevices by remember { mutableStateOf(false) }

        DisposableEffect(user?.uid) {
            val uid = user?.uid
            if (uid == null) {
                homePlan = "FREE"
                homePlanExpiry = null
                onDispose { }
            } else {
                val listener = db.collection("subscriptions").document(uid).addSnapshotListener { snapshot, _ ->
                    subscriptionDoc = snapshot?.takeIf { it.exists() }
                    val expiry = snapshot?.getLong("expiresAt")
                    val active = snapshot?.getBoolean("active") == true && (expiry ?: 0L) > System.currentTimeMillis()
                    homePlan = if (active) (snapshot?.getString("plan") ?: "premium").uppercase() else "FREE"
                    homePlanExpiry = if (active) expiry else null
                }
                val flagsListener = db.collection("appConfig").document("featureFlags").addSnapshotListener { snapshot, _ ->
                    @Suppress("UNCHECKED_CAST")
                    globalFeatureFlags = snapshot?.get("flags") as? Map<String, Any> ?: emptyMap()
                }
                val overridesListener = db.collection("userFeatureAccess").document(uid).addSnapshotListener { snapshot, _ ->
                    @Suppress("UNCHECKED_CAST")
                    userFeatureOverrides = snapshot?.get("overrides") as? Map<String, Any> ?: emptyMap()
                }
                onDispose { listener.remove(); flagsListener.remove(); overridesListener.remove() }
            }
        }

        DisposableEffect(user?.uid, selectedVehicle?.first) {
            val uid = user?.uid
            val vehicleId = selectedVehicle?.first
            if (uid == null || vehicleId == null) {
                parkingSessions7d = 0
                parkingSessions30d = 0
                busiestParkingDay = null
                lastParkingSavedAt = null
                onDispose { }
            } else {
                val historyListener = db.collection("users").document(uid).collection("vehicles")
                    .document(vehicleId).collection("parkingHistory")
                    .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(100)
                    .addSnapshotListener { snapshot, error ->
                        if (error == null) {
                            val records = snapshot?.documents.orEmpty()
                            val now = System.currentTimeMillis()
                            val cutoff7d = now - 7L * 24L * 60L * 60L * 1000L
                            val cutoff30d = now - 30L * 24L * 60L * 60L * 1000L
                            parkingSessions7d = records.count { (it.getLong("createdAt") ?: 0L) >= cutoff7d }
                            val last30d = records.mapNotNull { it.getLong("createdAt") }.filter { it >= cutoff30d }
                            parkingSessions30d = last30d.size
                            busiestParkingDay = last30d.map { SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(it)) }
                                .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
                            lastParkingSavedAt = records.firstOrNull()?.getLong("createdAt")
                        }
                    }
                onDispose { historyListener.remove() }
            }
        }

        DisposableEffect(monitorPreferences) {
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == "monitoring") {
                    monitoring = monitorPreferences.getBoolean("monitoring", false)
                }
            }
            monitorPreferences.registerOnSharedPreferenceChangeListener(listener)
            onDispose { monitorPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        var vehicleMenu by remember { mutableStateOf(false) }
        var dashboardVehicleMenu by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }

        DisposableEffect(auth) {
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth -> user = firebaseAuth.currentUser }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }

        val permissions = remember {
            buildList {
                if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }.toTypedArray()
        }
        val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            val bluetoothGranted = Build.VERSION.SDK_INT < 31 ||
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            val locationGranted =
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val notificationsGranted = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (bluetoothGranted && locationGranted && notificationsGranted) {
                try {
                    devices = BluetoothAdapter.getDefaultAdapter()?.bondedDevices?.toList().orEmpty()
                    showDevices = true
                    message = if (devices.isEmpty()) "No paired Bluetooth devices found. Pair your car audio system in Android Settings first." else "Choose your car Bluetooth device."
                } catch (_: SecurityException) { message = "Bluetooth permission is required to list paired devices." }
            } else message = "Bluetooth, location and notification permissions are needed for automatic parking capture."
        }

        DisposableEffect(user?.uid) {
            val current = user
            if (current == null) onDispose { }
            else {
                val registration = db.collection("users").document(current.uid).collection("vehicles")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) { message = error.localizedMessage ?: "Could not load vehicles."; return@addSnapshotListener }
                        vehicles = snapshot?.documents?.map { doc ->
                            val registration = doc.getString("registration") ?: "Vehicle"
                            val label = listOf(registration, doc.getString("displayName"), doc.getString("makeModel"))
                                .filterNotNull().filter { it.isNotBlank() }.distinct().joinToString("  •  ")
                            doc.id to label
                        }.orEmpty()
                        if (selectedVehicle == null || vehicles.none { it.first == selectedVehicle?.first }) selectedVehicle = vehicles.firstOrNull()
                    }
                onDispose { registration.remove() }
            }
        }

        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF12243A), Ink, Ink))).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Lime), contentAlignment = Alignment.Center) {
                    Text("P", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("ParkMate", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = PrimaryText)
                        Surface(onClick = { onNavigate(8) }, shape = CircleShape, color = Lime.copy(alpha = 0.14f), border = androidx.compose.foundation.BorderStroke(1.dp, Lime.copy(alpha = 0.35f))) {
                            Text(homePlan, color = Lime, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                        }
                    }
                    Text("SMART PARKING COMPANION", fontSize = 10.sp, letterSpacing = 1.8.sp, color = Mint, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = { onNavigate(7) },
                        shape = CircleShape,
                        color = PanelSoft,
                        border = androidx.compose.foundation.BorderStroke(1.dp, ThemeOutline.copy(alpha = 0.12f))
                    ) {
                        Box(Modifier.size(42.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
                            if (profileBitmap != null) Image(profileBitmap.asImageBitmap(), contentDescription = "Account profile photo", modifier = Modifier.fillMaxSize().clip(CircleShape))
                            else Icon(Icons.Default.AccountCircle, contentDescription = "Account profile", tint = PrimaryText)
                        }
                    }
                    Box(Modifier.clip(CircleShape).background(if (monitoring) Color(0xFF234B3C) else PanelSoft).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text(if (monitoring) "● ARMED" else "● READY", color = if (monitoring) Lime else Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 104.dp)
            ) {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("YOUR DASHBOARD", color = Mint, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Welcome" + (user?.displayName?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""),
                                color = PrimaryText, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold
                            )
                            Text("Everything about your parked vehicles, at a glance.", color = Muted, fontSize = 11.sp)
                        }
                        Surface(shape = CircleShape, color = if (monitoring) Color(0xFF234B3C) else PanelSoft) {
                            Row(Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(if (monitoring) Lime else Muted))
                                Spacer(Modifier.width(6.dp))
                                Text(if (monitoring) "ACTIVE" else "STANDBY", color = if (monitoring) Lime else Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.weight(1f)) {
                            Surface(
                                onClick = { dashboardVehicleMenu = !dashboardVehicleMenu },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                color = Panel.copy(alpha = 0.82f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, ThemeSurfaceBorder)
                            ) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(54.dp).clip(RoundedCornerShape(17.dp)).background(PanelSoft), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.DirectionsCar, contentDescription = "Selected vehicle", tint = Lime, modifier = Modifier.size(31.dp))
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("CURRENT VEHICLE", color = Mint, fontSize = 9.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                                        Text(selectedVehicle?.second ?: if (vehicles.isEmpty()) "Add your first vehicle" else "Choose a vehicle", color = PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                        Text(if (vehicles.isEmpty()) "Garage is empty" else "Tap to switch vehicle", color = Muted, fontSize = 10.sp)
                                    }
                                    Text("⌄", color = Mint, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            DropdownMenu(expanded = dashboardVehicleMenu, onDismissRequest = { dashboardVehicleMenu = false }) {
                                vehicles.forEach { vehicle ->
                                    DropdownMenuItem(text = { Text(vehicle.second) }, onClick = { selectedVehicle = vehicle; dashboardVehicleMenu = false })
                                }
                            }
                        }
                        Surface(onClick = { onNavigate(1) }, shape = CircleShape, color = Lime, contentColor = Ink) {
                            Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, contentDescription = "Add vehicle") }
                        }
                    }
                }
                item {
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(Brush.linearGradient(ThemeHeroColors.map { it.copy(alpha = 0.94f) }))
                            .padding(22.dp)
                    ) {
                        Text("YOUR PARKING, SIMPLIFIED", color = Mint, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text("Come back to your car.\nNot the parking hunt.", color = PrimaryText, fontSize = 27.sp, lineHeight = 33.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(8.dp))
                        Text("Automatically save your parking spot when your car Bluetooth disconnects.", color = Color(0xFFD0DCE7), fontSize = 13.sp, lineHeight = 19.sp)
                        Spacer(Modifier.height(18.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = Lime)
                            Text("  GPS capture • Private by design", color = Lime, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard(Modifier.weight(1f), "YOUR VEHICLES", vehicles.size.toString(), Icons.Default.DirectionsCar)
                        MetricCard(Modifier.weight(1f), "MONITORING", if (monitoring) "ARMED" else "OFF", Icons.Default.Bluetooth)
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("QUICK ACTIONS", color = Mint, fontSize = 10.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                        val actions = listOf(
                            Triple("QR Studio", 2, Icons.Default.QrCode2),
                            Triple("Parking History", 3, Icons.Default.History),
                            Triple("Inbox", 16, Icons.Default.Notifications),
                            Triple("Expense Tracker", 18, Icons.Default.Add)
                        )
                        actions.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { (label, destination, icon) ->
                                    Surface(
                                        onClick = { onNavigate(destination) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(18.dp),
                                        color = ThemeOutline.copy(alpha = 0.07f),
                                        contentColor = PrimaryText,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, ThemeOutline.copy(alpha = 0.12f))
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 15.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(icon, contentDescription = null, tint = Mint, modifier = Modifier.size(19.dp))
                                            Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    val insightsUnlocked = nativeHasPremiumFeature("parkingInsights", subscriptionDoc, globalFeatureFlags, userFeatureOverrides)
                    CardBlock {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("PARKING INSIGHTS", color = Mint, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                                Text("Your weekly parking snapshot", color = PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            }
                            Surface(shape = CircleShape, color = Lime.copy(alpha = 0.15f), border = androidx.compose.foundation.BorderStroke(1.dp, Lime.copy(alpha = 0.45f))) {
                                Text("PRO", color = Lime, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp))
                            }
                        }
                        if (insightsUnlocked) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(parkingSessions7d.toString(), color = Lime, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("Saves · 7 days", color = Muted, fontSize = 10.sp)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(parkingSessions30d.toString(), color = PrimaryText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("Saves · 30 days", color = Muted, fontSize = 10.sp)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(busiestParkingDay ?: "—", color = PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text("Busiest day · 30 days", color = Muted, fontSize = 10.sp)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(lastParkingSavedAt?.let { SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(it)) } ?: "—", color = PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text("Last saved parking", color = Muted, fontSize = 10.sp)
                                }
                            }
                            Text("Based on your saved parking history only. ParkMate does not continuously track your location.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                        } else {
                            Text("See your weekly parking activity and your latest saved parking session with Pro.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                            Button(onClick = { onNavigate(8) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)) {
                                Icon(Icons.Default.Star, contentDescription = null)
                                Spacer(Modifier.width(7.dp))
                                Text("Explore Pro insights", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (user == null) {
                    item {
                        CardBlock {
                            SectionTitle(if (isSignUp) "Create your account" else "Welcome back", if (isSignUp) "Create a ParkMate account to connect your vehicle." else "Sign in to connect your vehicle")
                            OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email address") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    if (email.isBlank() || password.isBlank()) { message = "Enter your email and password."; return@Button }
                                    busy = true
                                    val authTask = if (isSignUp) auth.createUserWithEmailAndPassword(email.trim(), password)
                                        else auth.signInWithEmailAndPassword(email.trim(), password)
                                    authTask
                                        .addOnSuccessListener { user = it.user; message = if (isSignUp) "Account created. Add your vehicle to get started." else "Signed in. Choose your vehicle and Bluetooth device."; busy = false }
                                        .addOnFailureListener { message = it.localizedMessage ?: if (isSignUp) "Account creation failed." else "Sign-in failed."; busy = false }
                                },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(15.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)
                            ) { Text(if (busy) "Please wait…" else if (isSignUp) "Create account" else "Sign in securely", fontWeight = FontWeight.Bold) }
                            TextButton(onClick = { isSignUp = !isSignUp; message = if (isSignUp) "Create a new ParkMate account." else "Sign in to your existing account." }) {
                                Text(if (isSignUp) "Already have an account? Sign in" else "New to ParkMate? Create account", color = Mint)
                            }
                        }
                    }
                } else {
                }

                item {
                    CardBlock {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = Mint, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Privacy comes first", color = PrimaryText, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text("ParkMate saves a location only after the selected car Bluetooth disconnects. It does not continuously track your location.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                            }
                        }
                    }
                }
                item {
                    Text(message, color = Muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).padding(14.dp))
                    Text("PARKMATE QR  •  SMARTER PARKING", color = Color(0xFF60748A), fontSize = 9.sp, letterSpacing = 1.4.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }

    @Composable
    private fun NativeChatInboxScreen(
        requestedConversationId: String? = null,
        onConversationOpened: () -> Unit = {},
        adminOnly: Boolean = false,
        modifier: Modifier = Modifier
    ) {
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        val uid = auth.currentUser?.uid
        var vehicles by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
        var conversations by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
        var selected by remember { mutableStateOf<Map<String, Any?>?>(null) }
        var messages by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
        val messageScrollState = rememberScrollState()
        LaunchedEffect(messages.size, selected?.get("id")) {
            androidx.compose.runtime.withFrameNanos { }
            messageScrollState.animateScrollTo(messageScrollState.maxValue)
        }
        var draft by remember { mutableStateOf("") }
        var status by remember { mutableStateOf("") }
        var sending by remember { mutableStateOf(false) }
        var deleteTarget by remember { mutableStateOf<Map<String, Any?>?>(null) }
        var clearAllChats by remember { mutableStateOf(false) }
        var isAdminUser by remember { mutableStateOf(false) }

        DisposableEffect(uid) {
            if (uid.isNullOrBlank()) {
                isAdminUser = false
                onDispose { }
            } else {
                val adminListener = db.collection("adminUsers").document(uid).addSnapshotListener { snap, _ ->
                    isAdminUser = snap?.getBoolean("active") == true
                }
                val listener = db.collection("users").document(uid).collection("vehicles")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) status = error.localizedMessage ?: "Could not load vehicles."
                        else vehicles = snapshot?.documents.orEmpty()
                    }
                onDispose { listener.remove(); adminListener.remove() }
            }
        }
        val chatVehicles = vehicles.mapNotNull { vehicle ->
            val token = vehicle.getString("qrToken")?.takeIf { it.isNotBlank() }
            if (token == null || vehicle.getBoolean("qrDisabled") == true) null
            else token to (vehicle.getString("registration") ?: "Vehicle")
        }
        DisposableEffect(uid, chatVehicles, adminOnly) {
            val listeners = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()
            if (uid.isNullOrBlank()) {
                conversations = emptyList()
                onDispose { }
            } else {
                if (!adminOnly) chatVehicles.forEach { (token, registration) ->
                    val listener = db.collection("publicVehicles").document(token).collection("chats")
                        .orderBy("updatedAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                        .addSnapshotListener { snapshot, error ->
                            if (error != null) {
                                status = "Chat sync failed (${error.code}): ${error.localizedMessage ?: "Firestore access denied"}"
                            } else {
                                val next = snapshot?.documents.orEmpty().map { d ->
                                    mapOf<String, Any?>(
                                        "id" to d.id,
                                        "token" to token,
                                        "registration" to (d.getString("registration") ?: registration),
                                        "lastMessage" to d.getString("lastMessage"),
                                        "updatedAt" to (d.getLong("updatedAt") ?: 0L)
                                    )
                                }
                                conversations = (conversations.filterNot { it["kind"] != "admin" && it["token"] == token } + next)
                                    .sortedByDescending { it["updatedAt"] as? Long ?: 0L }
                                status = "Live chat sync active · ${chatVehicles.size} active QR code(s)."
                            }
                        }
                    listeners.add(listener)
                }
                if (adminOnly) status = "Admin support inbox · live conversations."
                else if (chatVehicles.isEmpty() && !isAdminUser) {
                    conversations = conversations.filterNot { it["kind"] != "admin" }
                    status = "No active vehicle QR found. Your ParkMate support conversations remain available below."
                }
                onDispose { listeners.forEach { it.remove() } }
            }
        }
        DisposableEffect(uid, isAdminUser, selected?.get("id"), adminOnly) {
            if (uid.isNullOrBlank() || (adminOnly && !isAdminUser)) {
                if (adminOnly && !isAdminUser) { conversations = emptyList(); status = "Administrator access required." }
                onDispose { }
            } else {
                val query = if (isAdminUser) db.collection("adminConversations")
                    else db.collection("adminConversations").whereEqualTo("uid", uid)
                val listener = query.addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        status = "Admin chat sync failed: ${error.localizedMessage ?: "Firestore access denied"}"
                    } else {
                        val next = snapshot?.documents.orEmpty().map { d ->
                            mapOf<String, Any?>(
                                "id" to d.id, "token" to d.getString("token").orEmpty(),
                                "registration" to (d.getString("registration") ?: "ParkMate support"),
                                "lastMessage" to d.getString("lastMessage"),
                                "updatedAt" to (d.getLong("updatedAt") ?: 0L),
                                "status" to (d.getString("status") ?: "open"),
                                "emailStatus" to d.getString("emailStatus"),
                                "emailError" to d.getString("emailError"),
                                "uid" to d.getString("uid"), "kind" to "admin"
                            )
                        }
                        conversations = (conversations.filterNot { it["kind"] == "admin" } + next)
                            .sortedByDescending { it["updatedAt"] as? Long ?: 0L }
                        val selectedAdminId = selected?.takeIf { it["kind"] == "admin" }?.get("id")
                        if (selectedAdminId != null) selected = next.firstOrNull { it["id"] == selectedAdminId } ?: selected
                        if (selected == null && next.isNotEmpty()) selected = next.first()
                    }
                }
                onDispose { listener.remove() }
            }
        }
        LaunchedEffect(requestedConversationId, conversations) {
            val requested = requestedConversationId
            if (!requested.isNullOrBlank()) {
                val match = conversations.firstOrNull { it["id"] == requested }
                if (match != null) {
                    selected = match
                    onConversationOpened()
                }
            }
        }
        DisposableEffect(selected?.get("token"), selected?.get("id"), selected?.get("kind")) {
            val token = selected?.get("token") as? String
            val threadId = selected?.get("id") as? String
            if (threadId.isNullOrBlank()) { messages = emptyList(); onDispose { } }
            else {
                val messageCollection = if (selected?.get("kind") == "admin")
                    db.collection("adminConversations").document(threadId).collection("messages")
                else if (!token.isNullOrBlank())
                    db.collection("publicVehicles").document(token).collection("chats").document(threadId).collection("messages")
                else null
                if (messageCollection == null) { messages = emptyList(); onDispose { } }
                else {
                    val listener = messageCollection.orderBy("createdAt", com.google.firebase.firestore.Query.Direction.ASCENDING)
                        .addSnapshotListener { snapshot, error ->
                            if (error != null) status = "Message sync failed (${error.code}): ${error.localizedMessage ?: "Could not load messages."}"
                            else {
                                val received = snapshot?.documents.orEmpty()
                                // The owner app is the recipient for visitor messages. Opening this
                                // conversation marks them delivered and seen for the visitor.
                                received.filter { it.getString("senderRole") == "visitor" }.forEach { message ->
                                    val receipt = mutableMapOf<String, Any>()
                                    if (message.getLong("deliveredAt") == null) receipt["deliveredAt"] = System.currentTimeMillis()
                                    if (message.getLong("seenAt") == null) receipt["seenAt"] = System.currentTimeMillis()
                                    if (receipt.isNotEmpty()) message.reference.update(receipt)
                                }
                                messages = received
                            }
                        }
                    onDispose { listener.remove() }
                }
            }
        }
        if (deleteTarget != null) AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Delete conversation?") }, text = { Text("All messages in this conversation will be deleted.") }, confirmButton = { TextButton(onClick = {
            val item = deleteTarget ?: return@TextButton
            val id = item["id"] as? String ?: return@TextButton
            val isAdminConversation = item["kind"] == "admin"
            if (isAdminConversation && !isAdminUser) { status = "Only an administrator can delete support conversations."; deleteTarget = null; return@TextButton }
            val ref = if (isAdminConversation) db.collection("adminConversations").document(id)
                else {
                    val token = item["token"] as? String ?: return@TextButton
                    db.collection("publicVehicles").document(token).collection("chats").document(id)
                }
            ref.collection("messages").get().addOnSuccessListener { snap ->
                val batch = db.batch()
                snap.documents.forEach { batch.delete(it.reference) }
                if (isAdminConversation) {
                    db.collection("adminAlerts").whereEqualTo("conversationId", id).get()
                        .addOnSuccessListener { alerts ->
                            alerts.documents.forEach { batch.delete(it.reference) }
                            batch.delete(ref)
                            batch.commit().addOnSuccessListener {
                                if (selected?.get("id") == id) selected = null
                                status = "Support conversation and its inbox alert deleted for the owner."
                            }.addOnFailureListener { status = it.localizedMessage ?: "Could not delete support conversation." }
                        }.addOnFailureListener { status = it.localizedMessage ?: "Could not remove the linked owner inbox alert." }
                } else {
                    batch.delete(ref)
                    batch.commit().addOnSuccessListener { if (selected?.get("id") == id) selected = null; status = "Conversation deleted." }
                        .addOnFailureListener { status = it.localizedMessage ?: "Could not delete conversation." }
                }
            }.addOnFailureListener { status = it.localizedMessage ?: "Could not load messages." }
            deleteTarget = null
        }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } })
        if (clearAllChats) AlertDialog(onDismissRequest = { clearAllChats = false }, title = { Text("Delete all chats?") }, text = { Text("All conversations and their messages will be permanently deleted.") }, confirmButton = { TextButton(onClick = {
            val all = conversations.filter { it["kind"] != "admin" }; var remaining = all.size
            if (remaining == 0) { clearAllChats = false } else all.forEach { item ->
                val token = item["token"] as? String; val id = item["id"] as? String
                if (token == null || id == null) { remaining--; return@forEach }
                val ref = db.collection("publicVehicles").document(token).collection("chats").document(id)
                ref.collection("messages").get().addOnSuccessListener { snap -> val batch = db.batch(); snap.documents.forEach { batch.delete(it.reference) }; batch.commit().addOnSuccessListener { ref.delete().addOnCompleteListener { remaining--; if (remaining == 0) { selected = null; status = "All conversations deleted."; clearAllChats = false } } } }
            }
        }) { Text("Delete all") } }, dismissButton = { TextButton(onClick = { clearAllChats = false }) { Text("Cancel") } })
        Column(modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp).padding(top = 18.dp, bottom = 56.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionTitle(
                        if (adminOnly) "Admin support inbox" else if (isAdminUser) "Support & vehicle chat" else "Vehicle chat",
                        if (adminOnly) "Continue every private user conversation from the Admin Centre. History stays saved and updates live."
                        else if (isAdminUser) "Reply to QR owners in open support conversations, or respond to visitors."
                        else "Reply to visitors who contact you through your QR sticker."
                    )
                }
                if (!adminOnly) TextButton(onClick = { clearAllChats = true }, enabled = conversations.isNotEmpty()) { Text("Delete all", color = Color(0xFFFF9999)) }
            }
            if (adminOnly && !isAdminUser) {
                CardBlock { Text("Admin access required", color = PrimaryText, fontWeight = FontWeight.Bold); Text("Only an authorised ParkMate administrator can open this inbox.", color = Muted, fontSize = 12.sp) }
            } else if (conversations.isEmpty()) {
                CardBlock { Text("No conversations yet", color = PrimaryText, fontWeight = FontWeight.Bold); Text(if (adminOnly) "New private user messages and support threads will appear here." else "When a visitor starts a chat from your vehicle QR, it will appear here.", color = Muted, fontSize = 12.sp) }
            } else {
                Text("INBOX · ${conversations.size}", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Column(Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    conversations.forEach { thread ->
                        val isSelected = selected?.get("id") == thread["id"] && selected?.get("token") == thread["token"]
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(onClick = { selected = thread }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), color = if (isSelected) Color(0xFF254239) else Panel, border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) Mint else ThemeOutline.copy(alpha = 0.08f))) {
                                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(thread["registration"] as? String ?: "Vehicle chat", color = PrimaryText, fontWeight = FontWeight.Bold)
                                    Text(thread["lastMessage"] as? String ?: "New message", color = Muted, fontSize = 12.sp, maxLines = 1)
                                }
                            }
                            if (thread["kind"] != "admin" || isAdminUser) {
                                IconButton(onClick = { deleteTarget = thread }) { Icon(Icons.Default.Delete, contentDescription = "Delete conversation", tint = Color(0xFFFF9999)) }
                            }
                        }
                    }
                }
                if (selected != null) {
                    CardBlock {
                        Text("Conversation · ${selected?.get("registration") ?: "Vehicle"}", color = PrimaryText, fontWeight = FontWeight.Bold)
                        if (isAdminUser && selected?.get("kind") == "admin") {
                            val emailStatus = selected?.get("emailStatus") as? String
                            Text(
                                "Owner email: " + when (emailStatus) {
                                    "sent" -> "accepted by email provider"
                                    "sending", "pending" -> "sending / queued"
                                    "not_configured" -> "not configured — add Resend secrets"
                                    "failed" -> "failed: ${selected?.get("emailError") ?: "check worker logs"}"
                                    "no_owner_email" -> "owner email unavailable"
                                    "cancelled" -> "cancelled because chat was resolved"
                                    else -> "status pending"
                                },
                                color = if (emailStatus == "sent") Mint else Muted,
                                fontSize = 10.sp
                            )
                        }
                        Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(messageScrollState), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            messages.forEach { message ->
                                val senderRole = message.getString("senderRole")
                                val isAdminConversation = selected?.get("kind") == "admin"
                                val ownerMessage = if (isAdminConversation) {
                                    if (isAdminUser) senderRole == "admin" else senderRole == "user"
                                } else senderRole == "owner"
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (ownerMessage) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), horizontalAlignment = if (ownerMessage) Alignment.End else Alignment.Start) {
                                        val senderLabel = if (isAdminConversation) {
                                            if (ownerMessage) "You" else if (isAdminUser) "QR owner" else "ParkMate Admin"
                                        } else if (ownerMessage) "You" else "Visitor"
                                        Text(senderLabel, color = Muted, fontSize = 10.sp)
                                        Text(message.getString("text") ?: "", color = PrimaryText, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (ownerMessage) Color(0xFF254239) else PanelSoft).padding(11.dp))
                                        if (!isAdminConversation && ownerMessage) {
                                            val receiptLabel = when {
                                                message.getLong("seenAt") != null -> "✓✓ Seen"
                                                message.getLong("deliveredAt") != null -> "✓✓ Delivered"
                                                else -> "✓ Sent"
                                            }
                                            Text(receiptLabel, color = if (message.getLong("seenAt") != null) Mint else Muted, fontSize = 10.sp)
                                        }
                                    }
                                    if (!isAdminConversation || isAdminUser) {
                                        IconButton(onClick = { message.reference.delete().addOnFailureListener { status = it.localizedMessage ?: "Could not delete message." } }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete message", tint = Color(0xFFFF9999), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                        val selectedIsAdmin = selected?.get("kind") == "admin"
                        val selectedClosed = selectedIsAdmin && selected?.get("status") != "open"
                        if (selectedClosed) {
                            Text("This support conversation is resolved and closed. New messages are disabled.", color = Mint, fontSize = 12.sp)
                        } else {
                            OutlinedTextField(value = draft, onValueChange = { draft = it.take(1000) }, modifier = Modifier.fillMaxWidth(), label = { Text("Write a reply") }, colors = fieldColors())
                            Button(onClick = {
                                val thread = selected ?: return@Button
                                val threadId = thread["id"] as? String ?: return@Button
                                val text = draft.trim()
                                val sender = auth.currentUser?.uid ?: return@Button
                                if (text.isBlank() || sending) return@Button
                                sending = true
                                val now = System.currentTimeMillis()
                                val adminConversation = thread["kind"] == "admin"
                                val threadRef = if (adminConversation) db.collection("adminConversations").document(threadId)
                                    else db.collection("publicVehicles").document(thread["token"] as? String ?: return@Button).collection("chats").document(threadId)
                                threadRef.get().addOnSuccessListener { fresh ->
                                    if (adminConversation && fresh.getString("status") != "open") {
                                        status = "This conversation has been resolved. Replies are closed."
                                        sending = false
                                    } else {
                                        val role = if (adminConversation) { if (isAdminUser) "admin" else "user" } else "owner"
                                        threadRef.collection("messages").add(mapOf("text" to text, "senderUid" to sender, "senderRole" to role, "createdAt" to now))
                                            .addOnSuccessListener { messageDoc ->
                                                if (adminConversation) {
                                                    dispatchParkMateEvent("ADMIN_CONVERSATION_MESSAGE", messageDoc.path)
                                                } else if (role == "owner") {
                                                    dispatchParkMateEvent("CHAT_MESSAGE", messageDoc.path)
                                                }
                                                draft = ""
                                                threadRef.update(
                                                    if (adminConversation) mapOf("lastMessage" to text, "lastSenderRole" to role, "lastMessageAt" to now, "updatedAt" to now)
                                                    else mapOf("lastMessage" to text, "lastSenderRole" to role, "updatedAt" to now)
                                                )
                                                    .addOnSuccessListener { status = "Message sent."; sending = false }
                                                    .addOnFailureListener { error -> status = "Message saved, but preview update failed: ${error.localizedMessage ?: "Unknown Firestore error"}"; sending = false }
                                            }
                                            .addOnFailureListener { error -> status = "Message failed: ${error.localizedMessage ?: "Unknown Firestore error"}"; sending = false }
                                    }
                                }.addOnFailureListener { error -> status = error.localizedMessage ?: "Could not check conversation status."; sending = false }
                            }, enabled = draft.isNotBlank() && !sending, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)) { Text(if (sending) "Sending…" else if (isAdminUser && selectedIsAdmin) "Send admin reply" else "Send reply", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
            if (status.isNotBlank()) Text(status, color = Muted, fontSize = 11.sp)
            Text("Visitor contact details stay private. Only your account can read chats for your vehicles.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }

    @Composable
    private fun NativeLoginScreen(auth: FirebaseAuth) {
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var isSignUp by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf("") }
        val loginHandler = remember { Handler(Looper.getMainLooper()) }
        var loginTimeout by remember { mutableStateOf<Runnable?>(null) }
        val context = LocalContext.current
        val googleSignInClient = remember(context) {
            val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(context.getString(R.string.default_web_client_id))
                .requestEmail()
                .build()
            GoogleSignIn.getClient(context, options)
        }
        val googleSignInLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == android.app.Activity.RESULT_OK) {
                try {
                    val account = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                        .getResult(ApiException::class.java)
                    val idToken = account.idToken
                    if (idToken.isNullOrBlank()) {
                        busy = false
                        error = "Google did not return a sign-in token. Check the Firebase Android OAuth setup."
                    } else {
                        busy = true
                        error = ""
                        val credential = GoogleAuthProvider.getCredential(idToken, null)
                        auth.signInWithCredential(credential).addOnCompleteListener { completed ->
                            busy = false
                            if (completed.isSuccessful) error = ""
                            else error = "Google sign-in failed: ${completed.exception?.localizedMessage ?: "Firebase authentication failed."}"
                        }
                    }
                } catch (exception: ApiException) {
                    busy = false
                    error = "Google sign-in failed (code ${exception.statusCode}). Check Google provider and SHA-1 configuration in Firebase."
                }
            } else {
                busy = false
            }
        }
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(PanelSoft.copy(alpha = 0.62f), Ink, Color(0xFF070D18)))
            ).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Panel.copy(alpha = 0.92f), PanelSoft.copy(alpha = 0.72f), Panel.copy(alpha = 0.88f))))
                    .border(1.dp, ThemeOutline.copy(alpha = 0.16f), RoundedCornerShape(28.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Lime),
                    contentAlignment = Alignment.Center
                ) { Text("P", color = Ink, fontSize = 29.sp, fontWeight = FontWeight.Black) }
                Text("ParkMate QR", color = PrimaryText, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    if (isSignUp) "Create your account to get started." else "Sign in to access your garage, QR codes and parking alerts.",
                    color = Muted, fontSize = 13.sp, lineHeight = 19.sp
                )
                OutlinedTextField(
                    value = email, onValueChange = { email = it },
                    label = { Text("Email address") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = fieldColors()
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors()
                )
                if (error.isNotBlank()) {
                    Text(error, color = Color(0xFFFFA5A5), fontSize = 12.sp, lineHeight = 17.sp)
                }
                Button(
                    onClick = {
                        if (email.isBlank() || password.length < 6) {
                            error = "Enter a valid email and a password of at least 6 characters."
                            return@Button
                        }
                        busy = true
                        error = ""
                        val task = if (isSignUp) auth.createUserWithEmailAndPassword(email.trim(), password)
                            else auth.signInWithEmailAndPassword(email.trim(), password)
                        loginTimeout?.let { loginHandler.removeCallbacks(it) }
                        val timeout = Runnable {
                            if (busy) {
                                busy = false
                                error = "Firebase sign-in is taking too long. Check your internet connection and try again. If this repeats, share this message with support."
                            }
                        }
                        loginTimeout = timeout
                        loginHandler.postDelayed(timeout, 25_000L)
                        task.addOnCompleteListener { completed ->
                            loginHandler.removeCallbacks(timeout)
                            busy = false
                            if (completed.isSuccessful) {
                                error = ""
                            } else {
                                val cause = completed.exception
                                val detail = cause?.localizedMessage ?: "Unknown Firebase error"
                                val code = (cause as? com.google.firebase.FirebaseException)?.message
                                error = "Sign-in failed: $detail"
                                if (!code.isNullOrBlank() && code != detail) error += " ($code)"
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)
                ) {
                    Text(
                        if (busy) "Please wait…" else if (isSignUp) "Create account" else "Sign in securely",
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = {
                        busy = true
                        error = ""
                        googleSignInLauncher.launch(googleSignInClient.signInIntent)
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryText)
                ) {
                    Text(if (busy) "Connecting to Google…" else "G  Sign in with Google", fontWeight = FontWeight.SemiBold)
                }
                if (!isSignUp) TextButton(
                    onClick = {
                        if (email.isBlank()) { error = "Enter your account email first."; return@TextButton }
                        busy = true
                        error = ""
                        auth.sendPasswordResetEmail(email.trim())
                            .addOnSuccessListener { error = "Password reset link sent. Check your inbox and spam folder."; busy = false }
                            .addOnFailureListener { error = it.localizedMessage ?: "Could not send password reset email."; busy = false }
                    },
                    enabled = !busy,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) { Text("Forgot password?", color = Mint) }
                TextButton(
                    onClick = { isSignUp = !isSignUp; error = "" },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        if (isSignUp) "Already have an account? Sign in" else "New to ParkMate? Create account",
                        color = Mint
                    )
                }
                Text(
                    "Your account keeps your vehicles and private parking locations secure.",
                    color = Muted, fontSize = 10.sp, lineHeight = 15.sp
                )
            }
        }
    }

    @Composable
    private fun MetricCard(modifier: Modifier, label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
        Card(
            modifier = modifier.animateContentSize(),
            colors = CardDefaults.cardColors(containerColor = Color(0x991C3152)),
            shape = RoundedCornerShape(ThemeCardRadius),
            border = androidx.compose.foundation.BorderStroke(1.dp, ThemeSurfaceBorder)
        ) {
            Column(Modifier.padding(15.dp)) {
                Icon(icon, contentDescription = null, tint = Mint, modifier = Modifier.size(19.dp))
                Spacer(Modifier.height(12.dp))
                Text(value, color = PrimaryText, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                Text(label, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    @Composable
    private fun CardBlock(content: @Composable ColumnScope.() -> Unit) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(ThemeCardRadius))
                .then(when {
                    ThemeIsGlass -> Modifier.background(Brush.linearGradient(listOf(Panel.copy(alpha = 0.78f), Panel.copy(alpha = 0.48f), PanelSoft.copy(alpha = 0.72f))))
                    ThemeIsAurora -> Modifier.background(Brush.linearGradient(listOf(Panel.copy(alpha = 0.96f), PanelSoft.copy(alpha = 0.88f), Panel.copy(alpha = 0.94f))))
                    ThemeIsOpal -> Modifier.background(Brush.linearGradient(if (ThemeIsLight) listOf(Color.White.copy(alpha = 0.96f), Panel.copy(alpha = 0.9f), PanelSoft.copy(alpha = 0.92f)) else listOf(Panel.copy(alpha = 0.96f), PanelSoft.copy(alpha = 0.88f), Panel.copy(alpha = 0.94f))))
                    else -> Modifier.background(Panel)
                })
                .border(if (ThemeIsGlass || ThemeIsAurora || ThemeIsOpal) 1.2.dp else 1.dp, ThemeSurfaceBorder, RoundedCornerShape(ThemeCardRadius))
                .padding(if (ThemeIsFlow) 22.dp else if (ThemeIsGlass) 20.dp else 16.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }

    @Composable
    private fun SectionTitle(title: String, subtitle: String) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = PrimaryText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(6.dp))
    }

    @Composable
    private fun fieldColors() = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Lime,
        unfocusedBorderColor = Color(0xFF3A4D61),
        focusedLabelColor = Lime,
        unfocusedLabelColor = Muted,
        focusedTextColor = PrimaryText,
        unfocusedTextColor = PrimaryText,
        cursorColor = Lime
    )


}