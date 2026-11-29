package com.parkmate.companion

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ParkMateScreen() }
    }

    @Composable
    private fun ParkMateScreen() {
        val auth = remember { FirebaseAuth.getInstance() }
        val db = remember { FirebaseFirestore.getInstance() }
        var user by remember { mutableStateOf(auth.currentUser) }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var vehicles by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        var selectedVehicle by remember { mutableStateOf<Pair<String, String>?>(null) }
        var devices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
        var selectedDevice by remember { mutableStateOf<BluetoothDevice?>(null) }
        var message by remember { mutableStateOf("Sign in with the same ParkMate account you use on the website.") }
        var monitoring by remember { mutableStateOf(getSharedPreferences("parkmate_monitor", MODE_PRIVATE).getBoolean("monitoring", false)) }
        var showDevices by remember { mutableStateOf(false) }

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
                    message = if (devices.isEmpty()) "No paired Bluetooth devices found. Pair your car audio system in Android Settings first." else "Select your car Bluetooth device."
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
                                .filterNotNull().filter { it.isNotBlank() }.distinct().joinToString(" · ")
                            doc.id to label
                        }.orEmpty()
                        if (selectedVehicle == null) selectedVehicle = vehicles.firstOrNull()
                    }
                onDispose { registration.remove() }
            }
        }

        MaterialTheme {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("ParkMate Companion", style = MaterialTheme.typography.headlineMedium)
                    Text("Bluetooth disconnect → GPS parking save", style = MaterialTheme.typography.bodyMedium)
                    if (user == null) {
                        OutlinedTextField(email, { email = it }, label = { Text("ParkMate account email") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(password, { password = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                        Button(onClick = {
                            if (email.isBlank() || password.isBlank()) { message = "Enter your email and password."; return@Button }
                            auth.signInWithEmailAndPassword(email.trim(), password)
                                .addOnSuccessListener { user = it.user; message = "Signed in. Choose your vehicle and Bluetooth device." }
                                .addOnFailureListener { message = it.localizedMessage ?: "Sign-in failed." }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Sign in") }
                    } else {
                        Text("Signed in: ${user?.email ?: "ParkMate user"}")
                        if (monitoring) {
                            Text("Bluetooth monitoring is active. Parking location saves when your selected device disconnects.", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text("Choose the vehicle whose parking history should be updated.")
                        var vehicleMenu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { vehicleMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(selectedVehicle?.second ?: "Select vehicle")
                            }
                            DropdownMenu(expanded = vehicleMenu, onDismissRequest = { vehicleMenu = false }) {
                                vehicles.forEach { vehicle ->
                                    DropdownMenuItem(text = { Text(vehicle.second) }, onClick = { selectedVehicle = vehicle; vehicleMenu = false })
                                }
                            }
                        }
                        OutlinedButton(onClick = {
                            val missing = permissions.filter { ContextCompat.checkSelfPermission(this@MainActivity, it) != PackageManager.PERMISSION_GRANTED }
                            if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
                            else {
                                try {
                                    devices = BluetoothAdapter.getDefaultAdapter()?.bondedDevices?.toList().orEmpty()
                                    showDevices = true
                                } catch (_: SecurityException) { message = "Bluetooth permission was denied." }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(selectedDevice?.name ?: "Choose paired car Bluetooth") }

                        if (showDevices) {
                            LazyColumn(Modifier.heightIn(max = 180.dp)) {
                                items(devices) { device ->
                                    TextButton(onClick = { selectedDevice = device; showDevices = false }) {
                                        Text(device.name ?: "Bluetooth device")
                                    }
                                }
                            }
                        }
                        Button(
                            enabled = !monitoring && selectedVehicle != null && selectedDevice != null,
                            onClick = {
                                val serviceIntent = Intent(this@MainActivity, BluetoothMonitorService::class.java).apply {
                                    putExtra(BluetoothMonitorService.EXTRA_UID, user!!.uid)
                                    putExtra(BluetoothMonitorService.EXTRA_VEHICLE_ID, selectedVehicle!!.first)
                                    putExtra(BluetoothMonitorService.EXTRA_DEVICE_ADDRESS, selectedDevice!!.address)
                                    putExtra(BluetoothMonitorService.EXTRA_DEVICE_NAME, selectedDevice!!.name ?: "Car Bluetooth")
                                }
                                ContextCompat.startForegroundService(this@MainActivity, serviceIntent)
                                monitoring = true
                                message = "Monitoring started. Keep the ongoing ParkMate notification enabled."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Start Bluetooth monitoring") }
                        OutlinedButton(onClick = {
                            stopService(Intent(this@MainActivity, BluetoothMonitorService::class.java))
                            monitoring = false
                            message = "Bluetooth monitoring stopped."
                        }, modifier = Modifier.fillMaxWidth()) { Text("Stop monitoring") }
                        TextButton(onClick = {
                            stopService(Intent(this@MainActivity, BluetoothMonitorService::class.java))
                            auth.signOut()
                            user = null
                            monitoring = false
                            selectedVehicle = null
                            selectedDevice = null
                            devices = emptyList()
                            showDevices = false
                            message = "Signed out. Bluetooth monitoring has been stopped."
                        }, modifier = Modifier.fillMaxWidth()) { Text("Sign out") }
                    }
                    Card(Modifier.fillMaxWidth()) {
                        Text(message, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("Location is saved only after the selected Bluetooth device disconnects. No continuous GPS tracking.", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
