package com.parkmate.companion

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

private data class TrustedContactItem(
    val id: String,
    val name: String,
    val phone: String,
    val relation: String
)

@Composable
internal fun NativeTrustedContactsScreen() {
    val context = LocalContext.current
    val user = FirebaseAuth.getInstance().currentUser
    val db = remember { FirebaseFirestore.getInstance() }
    val bg = Color(0xFF09131F)
    val panel = Color(0xFF142235)
    val accent = Color(0xFFC7F36B)
    val muted = Color(0xFF9BAABD)
    var contacts by remember { mutableStateOf<List<TrustedContactItem>>(emptyList()) }
    var securityEnabled by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TrustedContactItem?>(null) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var relation by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var pendingSosContact by remember { mutableStateOf<TrustedContactItem?>(null) }
    var sosStatus by remember { mutableStateOf<String?>(null) }

    fun openSosComposer(contact: TrustedContactItem, location: android.location.Location?) {
        val locationLine = if (location != null) {
            "My current location: https://maps.google.com/?q=${location.latitude},${location.longitude}"
        } else {
            "My current location is unavailable. Please call me."
        }
        val message = "SOS ALERT: I need help. Please contact me as soon as possible. $locationLine"
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:${contact.phone}")
            putExtra("sms_body", message)
        }
        try {
            context.startActivity(intent)
            sosStatus = "SMS draft opened for ${contact.name}. Review it and press Send in your messaging app."
        } catch (_: ActivityNotFoundException) {
            sosStatus = "No SMS app is available on this device."
        }
    }

    fun fetchLocationAndOpenSos(contact: TrustedContactItem) {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            openSosComposer(contact, null)
            return
        }
        val priority = if (fine) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY
        LocationServices.getFusedLocationProviderClient(context)
            .getCurrentLocation(priority, CancellationTokenSource().token)
            .addOnSuccessListener { location -> openSosComposer(contact, location) }
            .addOnFailureListener { openSosComposer(contact, null) }
    }

    val sosLocationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val contact = pendingSosContact
        pendingSosContact = null
        if (contact != null) fetchLocationAndOpenSos(contact)
    }

    DisposableEffect(user?.uid) {
        val uid = user?.uid
        if (uid == null) {
            loading = false
            onDispose { }
        } else {
            var subscription: com.google.firebase.firestore.DocumentSnapshot? = null
            var flags: Map<String, Any> = emptyMap()
            var overrides: Map<String, Any> = emptyMap()
            fun refreshAccess() {
                securityEnabled = nativeHasPremiumFeature("vehicleSecurity", subscription, flags, overrides)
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
            val registration = db.collection("users").document(uid).collection("trustedContacts")
                .addSnapshotListener { snapshot, exception ->
                    if (exception != null) {
                        error = exception.localizedMessage ?: "Could not load trusted contacts."
                        loading = false
                    } else {
                        contacts = snapshot?.documents.orEmpty().mapNotNull { doc ->
                            val contactName = doc.getString("name") ?: return@mapNotNull null
                            TrustedContactItem(doc.id, contactName, doc.getString("phone") ?: "", doc.getString("relation") ?: "")
                        }.sortedBy { it.name.lowercase() }
                        loading = false
                        error = null
                    }
                }
            onDispose { registration.remove(); subListener.remove(); flagListener.remove(); overrideListener.remove() }
        }
    }

    fun openEditor(contact: TrustedContactItem? = null) {
        editing = contact
        name = contact?.name ?: ""
        phone = contact?.phone ?: ""
        relation = contact?.relation ?: ""
        showEditor = true
    }

    Column(
        Modifier.fillMaxSize().background(bg).imePadding().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("VEHICLE SECURITY", color = Color(0xFF70E1D1), fontSize = 10.sp, letterSpacing = 1.7.sp, fontWeight = FontWeight.Bold)
            Text("Trusted contacts", color = PrimaryText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text("Keep emergency contacts ready. This list is private to your ParkMate account.", color = muted, fontSize = 12.sp)
        }
        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Security, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Private contact storage", color = PrimaryText, fontWeight = FontWeight.Bold)
                    Text("Up to 5 contacts · owner-only access", color = muted, fontSize = 11.sp)
                }
                Text("${contacts.size}/5", color = accent, fontWeight = FontWeight.Bold)
            }
        }
        if (!securityEnabled) Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Vehicle Security · Pro", color = PrimaryText, fontWeight = FontWeight.Bold)
                Text("Trusted contacts are a Pro feature. Activate Pro or ask the administrator to enable access.", color = muted, fontSize = 12.sp)
            }
        }
        Button(
            onClick = { openEditor() },
            enabled = securityEnabled && user != null && contacts.size < 5,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = bg)
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Add trusted contact")
        }
        if (securityEnabled && loading) CircularProgressIndicator(color = accent)
        if (securityEnabled && error != null) Text(error!!, color = Color(0xFFFFA5A5), fontSize = 12.sp)
        if (securityEnabled && !loading && contacts.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
                Text("No trusted contacts added yet. Add someone you would want to contact in an emergency.", color = muted, modifier = Modifier.padding(16.dp), fontSize = 13.sp)
            }
        }
        if (securityEnabled) LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 44.dp)) {
            items(contacts, key = { it.id }) { contact ->
                Card(
                    onClick = { openEditor(contact) },
                    colors = CardDefaults.cardColors(containerColor = panel),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(contact.name, color = PrimaryText, fontWeight = FontWeight.Bold)
                            Text(contact.phone, color = muted, fontSize = 12.sp)
                            if (contact.relation.isNotBlank()) Text(contact.relation, color = Color(0xFF70E1D1), fontSize = 11.sp)
                            TextButton(
                                onClick = {
                                    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                    if (fine || coarse) fetchLocationAndOpenSos(contact)
                                    else {
                                        pendingSosContact = contact
                                        sosLocationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                            ) { Text("Prepare SOS SMS", color = accent, fontSize = 12.sp) }
                        }
                        IconButton(onClick = {
                            user?.let { current ->
                                db.collection("users").document(current.uid).collection("trustedContacts").document(contact.id)
                                    .delete().addOnFailureListener { error = it.localizedMessage ?: "Could not delete contact." }
                            }
                        }) { Icon(Icons.Default.Delete, contentDescription = "Delete contact", tint = Color(0xFFFFA5A5)) }
                    }
                }
            }
        }
        if (securityEnabled) {
            Text("SOS opens your SMS app with a message and location link. Nothing is sent automatically; review and press Send yourself.", color = muted, fontSize = 11.sp)
            sosStatus?.let { Text(it, color = Color(0xFF70E1D1), fontSize = 11.sp) }
        }
    }

    if (showEditor) AlertDialog(
        onDismissRequest = { if (!saving) showEditor = false },
        title = { Text(if (editing == null) "Add trusted contact" else "Edit trusted contact") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, label = { Text("Contact name") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' || c == '-' || c == ' ' || c == '(' || c == ')' }.take(20) }, label = { Text("Phone number") }, singleLine = true)
                OutlinedTextField(value = relation, onValueChange = { relation = it.take(40) }, label = { Text("Relationship (optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && name.trim().isNotEmpty() && phone.count { it.isDigit() } >= 7, onClick = {
                val current = user ?: return@TextButton
                saving = true
                val collection = db.collection("users").document(current.uid).collection("trustedContacts")
                val ref = editing?.let { collection.document(it.id) } ?: collection.document()
                val now = System.currentTimeMillis()
                val data = mapOf(
                    "name" to name.trim(),
                    "phone" to phone.trim(),
                    "relation" to relation.trim(),
                    "createdAt" to (editing?.let { contacts.firstOrNull { c -> c.id == it.id }?.let { now } } ?: now),
                    "updatedAt" to now
                )
                ref.set(data).addOnSuccessListener {
                    saving = false
                    showEditor = false
                }.addOnFailureListener {
                    saving = false
                    error = it.localizedMessage ?: "Could not save trusted contact."
                }
            }) { Text(if (saving) "Saving…" else "Save") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = { showEditor = false }) { Text("Cancel") } }
    )
}
