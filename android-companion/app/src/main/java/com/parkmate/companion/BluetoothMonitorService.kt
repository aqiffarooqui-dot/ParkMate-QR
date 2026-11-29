package com.parkmate.companion

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.firestore.FirebaseFirestore

class BluetoothMonitorService : Service() {
    private var uid: String? = null
    private var vehicleId: String? = null
    private var deviceAddress: String? = null
    private var receiverRegistered = false

    private val disconnectReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
            val device = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            if (device?.address == deviceAddress) captureAndSaveLocation()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        uid = intent?.getStringExtra(EXTRA_UID) ?: uid
        vehicleId = intent?.getStringExtra(EXTRA_VEHICLE_ID) ?: vehicleId
        deviceAddress = intent?.getStringExtra(EXTRA_DEVICE_ADDRESS) ?: deviceAddress
        val deviceName = intent?.getStringExtra(EXTRA_DEVICE_NAME) ?: "Car Bluetooth"
        if (uid.isNullOrBlank() || vehicleId.isNullOrBlank() || deviceAddress.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        createNotificationChannel()
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("ParkMate is monitoring Bluetooth")
            .setContentText("Waiting for $deviceName to disconnect")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        val types = if (Build.VERSION.SDK_INT >= 29)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, types)
        if (!receiverRegistered) {
            val filter = IntentFilter(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            ContextCompat.registerReceiver(this, disconnectReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
            receiverRegistered = true
        }
        return START_STICKY
    }

    private fun captureAndSaveLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        val cancellation = CancellationTokenSource()
        LocationServices.getFusedLocationProviderClient(this)
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancellation.token)
            .addOnSuccessListener { location ->
                if (location == null) return@addOnSuccessListener
                val currentUid = uid ?: return@addOnSuccessListener
                val currentVehicleId = vehicleId ?: return@addOnSuccessListener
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
            }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Parking automation", NotificationManager.IMPORTANCE_LOW))
        }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(disconnectReceiver) } catch (_: IllegalArgumentException) { }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_UID = "uid"
        const val EXTRA_VEHICLE_ID = "vehicleId"
        const val EXTRA_DEVICE_ADDRESS = "deviceAddress"
        const val EXTRA_DEVICE_NAME = "deviceName"
        private const val CHANNEL_ID = "parkmate_bluetooth_monitor"
        private const val NOTIFICATION_ID = 4217
    }
}
