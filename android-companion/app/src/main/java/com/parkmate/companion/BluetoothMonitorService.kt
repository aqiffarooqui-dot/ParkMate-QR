package com.parkmate.companion

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class BluetoothMonitorService : Service() {
    private var uid: String? = null
    private var vehicleId: String? = null
    private var deviceAddress: String? = null
    private var deviceName: String = "Car Bluetooth"
    private var receiverRegistered = false
    private var serviceActive = false
    private var captureInProgress = false
    private var carConnected = false
    private var vehicleAlertListener: com.google.firebase.firestore.ListenerRegistration? = null
    private val reportAlertListeners = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()
    private val entitlementListeners = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()

    private val disconnectReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action != BluetoothDevice.ACTION_ACL_CONNECTED && action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
            if (Build.VERSION.SDK_INT >= 31 &&
                ContextCompat.checkSelfPermission(this@BluetoothMonitorService, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
            ) {
                updateNotification("Bluetooth permission was removed. Open ParkMate Companion to reconnect.")
                return
            }
            try {
                val device = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                if (device?.address != deviceAddress) return
                when (action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        carConnected = true
                        getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean(EXTRA_CAR_CONNECTED, true).apply()
                        updateNotification(deviceName + " connected. Automatic monitoring is active.")
                    }
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        if (carConnected) {
                            carConnected = false
                            getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean(EXTRA_CAR_CONNECTED, false).apply()
                            captureAndSaveLocation()
                        } else {
                            updateNotification("Waiting for " + deviceName + " to connect before saving a parking location.")
                        }
                    }
                }
            } catch (_: SecurityException) {
                updateNotification("Bluetooth permission is required. Open ParkMate Companion.")
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val preferences = getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (intent?.getBooleanExtra(EXTRA_STOP, false) == true) {
            serviceActive = false
            preferences.edit().clear().putBoolean("monitoring", false).apply()
            stopSelf()
            return START_NOT_STICKY
        }
        serviceActive = true
        uid = intent?.getStringExtra(EXTRA_UID) ?: preferences.getString(EXTRA_UID, null)
        vehicleId = intent?.getStringExtra(EXTRA_VEHICLE_ID) ?: preferences.getString(EXTRA_VEHICLE_ID, null)
        deviceAddress = intent?.getStringExtra(EXTRA_DEVICE_ADDRESS) ?: preferences.getString(EXTRA_DEVICE_ADDRESS, null)
        deviceName = intent?.getStringExtra(EXTRA_DEVICE_NAME) ?: preferences.getString(EXTRA_DEVICE_NAME, null) ?: "Car Bluetooth"
        // Preserve the active connection state if Android recreates this sticky service.
        carConnected = preferences.getBoolean(EXTRA_CAR_CONNECTED, false)

        if (uid.isNullOrBlank() || vehicleId.isNullOrBlank() || deviceAddress.isNullOrBlank()) {
            preferences.edit().putBoolean("monitoring", false).apply()
            stopSelf()
            return START_NOT_STICKY
        }

        preferences.edit()
            .putString(EXTRA_UID, uid)
            .putString(EXTRA_VEHICLE_ID, vehicleId)
            .putString(EXTRA_DEVICE_ADDRESS, deviceAddress)
            .putString(EXTRA_DEVICE_NAME, deviceName)
            .putBoolean("monitoring", true)
            .apply()

        createNotificationChannel()
        val startupMessage = if (carConnected) {
            deviceName + " was connected before service restart. Waiting for disconnect to save parking location."
        } else {
            "Waiting for " + deviceName + " to connect. Parking capture is armed."
        }
        val notification = buildNotification(startupMessage)
        val types = if (Build.VERSION.SDK_INT >= 29) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, types)
        } catch (_: SecurityException) {
            // Android may reject a location/connected-device foreground service when
            // permissions or system eligibility changed between arming and startup.
            preferences.edit().putBoolean("monitoring", false).apply()
            serviceActive = false
            stopSelf()
            return START_NOT_STICKY
        } catch (_: IllegalStateException) {
            preferences.edit().putBoolean("monitoring", false).apply()
            serviceActive = false
            stopSelf()
            return START_NOT_STICKY
        }

        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            }
            ContextCompat.registerReceiver(this, disconnectReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
            receiverRegistered = true
        }
        // If monitoring is armed after the car has already connected, no CONNECTED
        // broadcast will arrive. Query common car audio profiles so the next disconnect
        // can still trigger a parking save.
        checkAlreadyConnectedProfile(BluetoothProfile.A2DP)
        checkAlreadyConnectedProfile(BluetoothProfile.HEADSET)
        attachUrgentAlertListeners()
        attachSmartParkingEntitlementListeners()
        return START_STICKY
    }

    private fun attachSmartParkingEntitlementListeners() {
        val ownerUid = uid ?: return
        entitlementListeners.forEach { it.remove() }
        entitlementListeners.clear()
        val db = FirebaseFirestore.getInstance()
        var subscription: com.google.firebase.firestore.DocumentSnapshot? = null
        var flags: Map<String, Any> = emptyMap()
        var overrides: Map<String, Any> = emptyMap()
        var subscriptionLoaded = false
        var flagsLoaded = false
        var overridesLoaded = false
        fun enforceAccess() {
            if (!serviceActive || !subscriptionLoaded || !flagsLoaded || !overridesLoaded) return
            if (!nativeHasPremiumFeature("smartParking", subscription, flags, overrides)) {
                updateNotification("Smart Parking access is inactive. Automatic monitoring has stopped.")
                getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean("monitoring", false).apply()
                stopSelf()
            }
        }
        entitlementListeners.add(db.collection("subscriptions").document(ownerUid).addSnapshotListener { snap, _ ->
            subscription = snap
            subscriptionLoaded = true
            enforceAccess()
        })
        entitlementListeners.add(db.collection("appConfig").document("featureFlags").addSnapshotListener { snap, _ ->
            @Suppress("UNCHECKED_CAST")
            flags = snap?.get("flags") as? Map<String, Any> ?: emptyMap()
            flagsLoaded = true
            enforceAccess()
        })
        entitlementListeners.add(db.collection("userFeatureAccess").document(ownerUid).addSnapshotListener { snap, _ ->
            @Suppress("UNCHECKED_CAST")
            overrides = snap?.get("overrides") as? Map<String, Any> ?: emptyMap()
            overridesLoaded = true
            enforceAccess()
        })
    }

    private fun attachUrgentAlertListeners() {
        val ownerUid = uid ?: return
        val db = FirebaseFirestore.getInstance()
        vehicleAlertListener?.remove()
        reportAlertListeners.forEach { it.remove() }
        reportAlertListeners.clear()
        entitlementListeners.forEach { it.remove() }
        entitlementListeners.clear()
        vehicleAlertListener = db.collection("users").document(ownerUid).collection("vehicles")
            .addSnapshotListener { vehiclesSnapshot, vehicleError ->
                if (!serviceActive || vehicleError != null || vehiclesSnapshot == null) return@addSnapshotListener
                reportAlertListeners.forEach { it.remove() }
                reportAlertListeners.clear()
                vehiclesSnapshot.documents.forEach { vehicle ->
                    val token = vehicle.getString("qrToken")
                    if (token.isNullOrBlank() || vehicle.getBoolean("qrDisabled") == true) return@forEach
                    var firstSnapshot = true
                    val listener = db.collection("publicVehicles").document(token).collection("reports")
                        .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                        .limit(20)
                        .addSnapshotListener { reportsSnapshot, reportError ->
                            if (!serviceActive || reportError != null || reportsSnapshot == null) return@addSnapshotListener
                            if (firstSnapshot) {
                                firstSnapshot = false
                                return@addSnapshotListener
                            }
                            reportsSnapshot.documentChanges
                                .filter { it.type == com.google.firebase.firestore.DocumentChange.Type.ADDED }
                                .filter { it.document.getString("category") == "HIGH_LEVEL_ALERT" }
                                .forEach { change ->
                                    showUrgentAlert(
                                        vehicle.getString("registration") ?: "Your vehicle",
                                        change.document.getString("message") ?: "A visitor needs your immediate attention.",
                                        change.document.id
                                    )
                                }
                        }
                    reportAlertListeners.add(listener)
                }
            }
    }

    private fun showUrgentAlert(registration: String, message: String, reportId: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val prefs = getSharedPreferences("parkmate_alert_dedupe", Context.MODE_PRIVATE)
        val key = "report_$reportId"
        if (prefs.getBoolean(key, false)) return
        prefs.edit().putBoolean(key, true).apply()

        val channelId = "parkmate_high_level_alerts"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            manager.createNotificationChannel(
                NotificationChannel(channelId, "High-level vehicle alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Urgent alerts sent by visitors scanning your ParkMate QR sticker"
                    enableVibration(true)
                    setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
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
        val pending = PendingIntent.getActivity(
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
            .setVibrate(longArrayOf(0, 700, 300, 700, 300, 900))
            .setFullScreenIntent(pending, true)
            .setContentIntent(pending)
            .build()
        manager.notify(reportId.hashCode(), notification)
    }

    private fun checkAlreadyConnectedProfile(profile: Int) {
        val targetAddress = deviceAddress ?: return
        try {
            val adapter = BluetoothAdapter.getDefaultAdapter() ?: return
            adapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profileId: Int, proxy: BluetoothProfile) {
                    try {
                        if (serviceActive && profileId == profile && proxy.connectedDevices.any { it.address == targetAddress }) {
                            carConnected = true
                            getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
                                .putBoolean(EXTRA_CAR_CONNECTED, true).apply()
                            updateNotification(deviceName + " is already connected. Monitoring is active.")
                        }
                    } catch (_: SecurityException) {
                        updateNotification("Bluetooth permission is required. Open ParkMate Companion.")
                    } finally {
                        try { adapter.closeProfileProxy(profileId, proxy) } catch (_: Exception) { }
                    }
                }

                override fun onServiceDisconnected(profileId: Int) = Unit
            }, profile)
        } catch (_: SecurityException) {
            updateNotification("Bluetooth permission is required. Open ParkMate Companion.")
        }
    }

    private fun captureAndSaveLocation(attempt: Int = 0) {
        if (!serviceActive || captureInProgress) return
        val authenticatedUid = FirebaseAuth.getInstance().currentUser?.uid
        if (authenticatedUid.isNullOrBlank() || authenticatedUid != uid) {
            updateNotification("ParkMate session ended. Monitoring has stopped; sign in again to restart.")
            stopSelf()
            return
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            updateNotification("Location permission is needed. Open ParkMate Companion.")
            return
        }

        captureInProgress = true
        updateNotification("Bluetooth disconnected. Saving parking location…")
        try {
            LocationServices.getFusedLocationProviderClient(this)
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { location ->
                    if (!serviceActive || FirebaseAuth.getInstance().currentUser?.uid != uid) {
                        captureInProgress = false
                        return@addOnSuccessListener
                    }
                    if (location == null) {
                        if (attempt < 2) {
                            updateNotification("GPS fix not ready. Retrying parking capture (${attempt + 2}/3)…")
                            Handler(Looper.getMainLooper()).postDelayed({
                                captureInProgress = false
                                captureAndSaveLocation(attempt + 1)
                            }, 5_000L)
                        } else {
                            captureInProgress = false
                            updateNotification("Could not get GPS fix after 3 attempts. Keep Location enabled and check GPS.")
                        }
                        return@addOnSuccessListener
                    }
                    val currentUid = uid
                    if (currentUid.isNullOrBlank()) {
                        captureInProgress = false
                        if (serviceActive) updateNotification("Monitoring account is unavailable. Open ParkMate Companion and sign in again.")
                        return@addOnSuccessListener
                    }
                    val currentVehicleId = vehicleId ?: run {
                        captureInProgress = false
                        if (serviceActive) updateNotification("No vehicle is selected for parking capture.")
                        return@addOnSuccessListener
                    }
                    val data = mapOf(
                        "latitude" to location.latitude,
                        "longitude" to location.longitude,
                        "accuracy" to location.accuracy.toDouble(),
                        "createdAt" to System.currentTimeMillis()
                    )
                    FirebaseFirestore.getInstance()
                        .collection("users").document(currentUid)
                        .collection("vehicles").document(currentVehicleId)
                        .collection("parkingHistory").add(data)
                        .addOnSuccessListener {
                            captureInProgress = false
                            if (serviceActive) updateNotification("Parking location saved successfully.")
                        }
                        .addOnFailureListener {
                            captureInProgress = false
                            if (serviceActive) updateNotification("Location could not sync. Check internet and sign in again.")
                        }
                }
                .addOnFailureListener {
                    if (serviceActive && attempt < 2) {
                        updateNotification("GPS request failed. Retrying parking capture (${attempt + 2}/3)…")
                        Handler(Looper.getMainLooper()).postDelayed({
                            captureInProgress = false
                            captureAndSaveLocation(attempt + 1)
                        }, 5_000L)
                    } else {
                        captureInProgress = false
                        if (serviceActive) updateNotification("GPS request failed after 3 attempts. Check Location permission and settings.")
                    }
                }
        } catch (_: SecurityException) {
            captureInProgress = false
            updateNotification("Location permission was removed. Open ParkMate Companion.")
        }
    }

    private fun buildNotification(message: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("ParkMate Bluetooth monitoring")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Parking automation", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    override fun onDestroy() {
        serviceActive = false
        captureInProgress = false
        vehicleAlertListener?.remove()
        vehicleAlertListener = null
        reportAlertListeners.forEach { it.remove() }
        reportAlertListeners.clear()
        entitlementListeners.forEach { it.remove() }
        entitlementListeners.clear()
        if (receiverRegistered) {
            try { unregisterReceiver(disconnectReceiver) } catch (_: IllegalArgumentException) { }
            receiverRegistered = false
        }
        // Keep the selected vehicle/device and connection state so START_STICKY can restore monitoring.
        // Explicit user stop/sign-out clears these preferences through EXTRA_STOP.
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_UID = "uid"
        const val EXTRA_VEHICLE_ID = "vehicleId"
        const val EXTRA_DEVICE_ADDRESS = "deviceAddress"
        const val EXTRA_DEVICE_NAME = "deviceName"
        const val EXTRA_STOP = "stopMonitoring"
        private const val PREFERENCES = "parkmate_monitor"
        private const val EXTRA_CAR_CONNECTED = "carConnected"
        private const val CHANNEL_ID = "parkmate_bluetooth_monitor"
        private const val NOTIFICATION_ID = 4217
    }
}
