package com.parkmate.companion

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import java.util.EnumMap


private val nativeAdminFeatureLabels = listOf(
    "smartParking" to "Smart Parking Intelligence",
    "emergencyAlerts" to "Advanced Emergency Alerts",
    "qrStudio" to "Premium QR Studio",
    "multipleVehicles" to "Multiple Vehicle Management",
    "vehicleCare" to "Vehicle Care & Reminders",
    "vehicleSecurity" to "Vehicle Security Tools",
    "qrAnalytics" to "QR Scan Analytics",
    "personalization" to "Premium Personalization",
    "appIcons" to "Premium App Icons"
)
private val nativeAdminFeatureDefaults = nativeAdminFeatureLabels.associate { it.first to true }

private data class NativePlan(val id: String, val title: String, val price: Int, val details: List<String>)
private val nativePlans = listOf(
    NativePlan("basic", "Basic", 10, listOf("Smart parking intelligence", "Premium QR Studio and printable stickers")),
    NativePlan("plus", "Plus", 20, listOf("Everything in Basic", "Up to 3 vehicles", "Advanced emergency alerts")),
    NativePlan("pro", "Pro", 30, listOf("Everything in Plus", "Up to 10 vehicles", "Vehicle care and security tools", "QR analytics and premium personalization", "Weekly and monthly parking insights with busiest-day trends"))
)

private fun nativePaymentQr(value: String): Bitmap? = try {
    val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java)
    hints[EncodeHintType.MARGIN] = 1
    val matrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 720, 720, hints)
    Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).also { bitmap ->
        for (x in 0 until matrix.width) for (y in 0 until matrix.height) {
            bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
    }
} catch (_: Exception) { null }

@Composable
fun NativePremiumCenter(db: FirebaseFirestore, user: FirebaseUser, ink: Color, panel: Color, lime: Color, muted: Color) {
    val context = LocalContext.current
    var selectedPlan by remember { mutableStateOf("basic") }
    var upiId by remember { mutableStateOf("") }
    var payee by remember { mutableStateOf("ParkMate QR") }
    var instructions by remember { mutableStateOf("Pay the exact amount and enter the UPI transaction reference below.") }
    var utr by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var subscription by remember { mutableStateOf<com.google.firebase.firestore.DocumentSnapshot?>(null) }
    var requests by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(user.uid) {
        val a = db.collection("appConfig").document("payment").addSnapshotListener { s, _ ->
            if (s != null && s.exists()) {
                upiId = s.getString("upiId") ?: ""
                payee = s.getString("payeeName") ?: "ParkMate QR"
                instructions = s.getString("instructions") ?: instructions
            }
        }
        val b = db.collection("subscriptions").document(user.uid).addSnapshotListener { s, _ ->
            subscription = s?.takeIf { it.exists() }
        }
        val c = db.collection("premiumRequests").whereEqualTo("uid", user.uid).limit(20).addSnapshotListener { s, _ ->
            requests = s?.documents.orEmpty().sortedByDescending { it.getLong("createdAt") ?: 0L }
        }
        onDispose { a.remove(); b.remove(); c.remove() }
    }

    val active = subscription?.getBoolean("active") == true && (subscription?.getLong("expiresAt") ?: 0L) > System.currentTimeMillis()
    val planNow = subscription?.getString("plan") ?: "free"
    val expiry = subscription?.getLong("expiresAt") ?: 0L
    val plan = nativePlans.first { it.id == selectedPlan }
    val upiUri = if (upiId.isNotBlank()) "upi://pay?pa=${Uri.encode(upiId)}&pn=${Uri.encode(payee)}&am=${plan.price}.00&cu=INR&tn=${Uri.encode("ParkMate ${plan.title} monthly subscription")}" else ""
    val qr = remember(upiUri) { if (upiUri.isNotBlank()) nativePaymentQr(upiUri) else null }

    Column(Modifier.fillMaxSize().background(ink).padding(horizontal = 18.dp)) {
        Column(Modifier.padding(top = 18.dp, bottom = 12.dp)) {
            Text("PARKMATE MEMBERSHIP", color = lime, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
            Text("Premium plans", color = PrimaryText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text("Unlock more room for your vehicles and parking history.", color = muted, fontSize = 12.sp)
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 52.dp)) {
            item {
                NativePremiumCard(panel) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, null, tint = lime)
                        Spacer(Modifier.width(8.dp))
                        Text(if (active) "${planNow.uppercase()} · ACTIVE" else "FREE MEMBERSHIP", color = PrimaryText, fontWeight = FontWeight.Bold)
                    }
                    Text(if (active) "Your access is active until ${java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(expiry))}." else "Choose a plan below. Your membership starts after admin payment verification.", color = muted, fontSize = 12.sp)
                }
            }
            items(nativePlans) { item ->
                NativePremiumCard(panel) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, color = PrimaryText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text("₹${item.price} / month · 30 days", color = lime, fontWeight = FontWeight.Bold)
                        }
                        RadioButton(selected = selectedPlan == item.id, onClick = { selectedPlan = item.id }, colors = RadioButtonDefaults.colors(selectedColor = lime))
                    }
                    item.details.forEach { Text("• $it", color = muted, fontSize = 12.sp) }
                }
            }
            item {
                NativePremiumCard(panel) {
                    Text("Pay with UPI", color = PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(if (upiId.isBlank()) "UPI payment is not configured yet. Please try again later." else "Pay ₹${plan.price} to ${payee.ifBlank { "ParkMate QR" }} and submit the UTR for manual approval.", color = muted, fontSize = 12.sp)
                    if (qr != null) {
                        Image(qr.asImageBitmap(), contentDescription = "UPI payment QR", modifier = Modifier.size(210.dp).align(Alignment.CenterHorizontally).background(Color.White, RoundedCornerShape(14.dp)).padding(8.dp))
                        Text(upiId, color = lime, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally))
                        Button(onClick = {
                            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(upiUri))) }
                            catch (_: ActivityNotFoundException) { message = "No UPI app was found on this device." }
                        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = lime, contentColor = ink)) {
                            Icon(Icons.Default.CreditCard, null); Spacer(Modifier.width(7.dp)); Text("Open UPI app")
                        }
                    }
                    if (instructions.isNotBlank()) Text(instructions, color = muted, fontSize = 11.sp)
                    OutlinedTextField(value = utr, onValueChange = { utr = it.take(40) }, label = { Text("UPI transaction reference / UTR") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = note, onValueChange = { note = it.take(250) }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Button(
                        onClick = {
                            if (upiId.isBlank()) { message = "UPI payment is not configured by admin."; return@Button }
                            if (utr.trim().length < 6) { message = "Enter a valid UTR/reference (at least 6 characters)."; return@Button }
                            busy = true; message = ""
                            db.collection("premiumRequests").add(mapOf(
                                "uid" to user.uid, "email" to (user.email ?: ""), "plan" to plan.id,
                                "amount" to plan.price, "utr" to utr.trim(), "note" to note.trim(),
                                "status" to "pending", "createdAt" to System.currentTimeMillis()
                            )).addOnSuccessListener { busy = false; utr = ""; note = ""; message = "Request submitted. Your plan activates after admin verification." }
                                .addOnFailureListener { busy = false; message = it.localizedMessage ?: "Could not submit payment request." }
                        },
                        enabled = !busy && upiId.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = lime, contentColor = ink)
                    ) { Text(if (busy) "Submitting…" else "Submit payment reference") }
                    if (message.isNotBlank()) Text(message, color = lime, fontSize = 12.sp)
                }
            }
            item {
                NativePremiumCard(panel) {
                    Text("Payment requests", color = PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (requests.isEmpty()) Text("No payment requests yet.", color = muted, fontSize = 12.sp)
                    requests.forEach { request ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${(request.getString("plan") ?: "basic").uppercase()} · ₹${request.getLong("amount") ?: 0}", color = PrimaryText, fontWeight = FontWeight.SemiBold)
                                Text("UTR: ${request.getString("utr") ?: "—"}", color = muted, fontSize = 11.sp)
                            }
                            Text((request.getString("status") ?: "pending").uppercase(), color = if (request.getString("status") == "approved") lime else muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NativePremiumAdmin(db: FirebaseFirestore, ink: Color, panel: Color, lime: Color, muted: Color) {
    var section by remember { mutableStateOf("Payments") }
    var requests by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
    var profiles by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
    var subscriptions by remember { mutableStateOf<Map<String, com.google.firebase.firestore.DocumentSnapshot>>(emptyMap()) }
    var accountAccess by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    val adminUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    var upiId by remember { mutableStateOf("") }
    var payee by remember { mutableStateOf("ParkMate QR") }
    var instructions by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busyId by remember { mutableStateOf("") }
    var featureFlags by remember { mutableStateOf(nativeAdminFeatureDefaults) }

    DisposableEffect(Unit) {
        val a = db.collection("premiumRequests").orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(200).addSnapshotListener { s, e -> if (e == null) requests = s?.documents.orEmpty() else message = e.localizedMessage ?: "Could not load requests." }
        val b = db.collection("userProfiles").limit(500).addSnapshotListener { s, e -> if (e == null) profiles = s?.documents.orEmpty().sortedByDescending { it.getLong("updatedAt") ?: it.getLong("createdAt") ?: 0L } else message = e.localizedMessage ?: "Could not load users." }
        val accessListener = db.collection("accountAccess").addSnapshotListener { s, e -> if (e == null) accountAccess = s?.documents.orEmpty().associate { it.id to (it.getBoolean("enabled") != false) } else message = e.localizedMessage ?: "Could not load account access." }
        val c = db.collection("subscriptions").orderBy("updatedAt", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(500).addSnapshotListener { s, _ -> subscriptions = s?.documents.orEmpty().associateBy { it.id } }
        val d = db.collection("appConfig").document("payment").addSnapshotListener { s, _ ->
            if (s != null && s.exists()) { upiId = s.getString("upiId") ?: ""; payee = s.getString("payeeName") ?: ""; instructions = s.getString("instructions") ?: "" }
        }
        val e = db.collection("appConfig").document("featureFlags").addSnapshotListener { s, _ ->
            val saved = s?.get("flags") as? Map<String, Any> ?: emptyMap()
            featureFlags = nativeAdminFeatureDefaults.mapValues { (key, default) -> saved[key] as? Boolean ?: default }
        }
        onDispose { a.remove(); b.remove(); c.remove(); accessListener.remove(); d.remove(); e.remove() }
    }

    fun savePlan(uid: String, plan: String, enabled: Boolean) {
        busyId = uid
        val now = System.currentTimeMillis()
        val ref = db.collection("subscriptions").document(uid)
        if (!enabled || plan == "free") {
            ref.set(mapOf("uid" to uid, "plan" to "free", "active" to false, "updatedAt" to now, "manual" to true))
                .addOnSuccessListener { busyId = ""; message = "Premium access deactivated." }
                .addOnFailureListener { busyId = ""; message = it.localizedMessage ?: "Could not update access." }
        } else {
            val old = subscriptions[uid]
            val previousExpiry = old?.getLong("expiresAt") ?: 0L
            val start = if (old?.getBoolean("active") == true && previousExpiry > now) previousExpiry else now
            ref.set(mapOf("uid" to uid, "plan" to plan, "active" to true, "startedAt" to now, "expiresAt" to start + 30L * 24 * 60 * 60 * 1000, "updatedAt" to now, "manual" to true))
                .addOnSuccessListener { busyId = ""; message = "Premium access activated for 30 days." }
                .addOnFailureListener { busyId = ""; message = it.localizedMessage ?: "Could not update access." }
        }
    }

    fun review(request: com.google.firebase.firestore.DocumentSnapshot, approve: Boolean) {
        val uid = request.getString("uid") ?: return
        val plan = request.getString("plan") ?: "basic"
        busyId = request.id
        val now = System.currentTimeMillis()
        val finish: () -> Unit = {
            request.reference.update(mapOf("status" to if (approve) "approved" else "rejected", "reviewedAt" to now, "approvedPlan" to plan))
                .addOnSuccessListener { busyId = ""; message = if (approve) "Payment approved; 30-day membership activated." else "Payment request rejected." }
                .addOnFailureListener { busyId = ""; message = it.localizedMessage ?: "Could not update payment request." }
        }
        if (!approve) { finish(); return }
        val old = subscriptions[uid]
        val oldExpiry = old?.getLong("expiresAt") ?: 0L
        val start = if (old?.getBoolean("active") == true && oldExpiry > now) oldExpiry else now
        db.collection("subscriptions").document(uid).set(mapOf(
            "uid" to uid, "plan" to plan, "active" to true, "startedAt" to now,
            "expiresAt" to start + 30L * 24 * 60 * 60 * 1000, "updatedAt" to now, "manual" to true
        )).addOnSuccessListener { finish() }.addOnFailureListener { busyId = ""; message = it.localizedMessage ?: "Could not activate membership." }
    }

    Column(Modifier.fillMaxSize().background(ink).padding(horizontal = 18.dp)) {
        Column(Modifier.padding(top = 18.dp, bottom = 10.dp)) {
            Text("PRIVATE ADMIN", color = lime, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
            Text("Premium control", color = PrimaryText, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Text("Review UPI payments and control individual memberships.", color = muted, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Payments", "Users", "UPI settings", "Features").forEach { label ->
                FilterChip(selected = section == label, onClick = { section = label }, label = { Text(label) })
            }
        }
        if (message.isNotBlank()) Text(message, color = lime, fontSize = 12.sp)
        when (section) {
            "Payments" -> {
                val pending = requests.filter { it.getString("status") == "pending" }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                    item { Text("${pending.size} pending · ${requests.size} total", color = muted, fontSize = 12.sp) }
                    if (pending.isEmpty()) item { NativePremiumCard(panel) { Text("No pending payments", color = PrimaryText, fontWeight = FontWeight.Bold); Text("New UPI requests will appear here.", color = muted, fontSize = 12.sp) } }
                    items(pending, key = { it.id }) { request ->
                        NativePremiumCard(panel) {
                            Text("${(request.getString("plan") ?: "basic").uppercase()} · ₹${request.getLong("amount") ?: 0} / 30 days", color = PrimaryText, fontWeight = FontWeight.Bold)
                            Text(request.getString("email") ?: "No email", color = muted, fontSize = 12.sp)
                            Text("UID: ${request.getString("uid") ?: "—"}", color = muted, fontSize = 10.sp)
                            Text("UTR: ${request.getString("utr") ?: "—"}", color = lime, fontWeight = FontWeight.Bold)
                            if (!request.getString("note").isNullOrBlank()) Text("Note: ${request.getString("note")}", color = muted, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { review(request, true) }, enabled = busyId != request.id, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = lime, contentColor = ink)) { Text(if (busyId == request.id) "Saving…" else "Approve") }
                                OutlinedButton(onClick = { review(request, false) }, enabled = busyId != request.id, modifier = Modifier.weight(1f)) { Text("Reject") }
                            }
                        }
                    }
                }
            }
            "Features" -> {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                    item { Text("GLOBAL FEATURE ROLLOUT · A disabled feature is unavailable to every plan.", color = muted, fontSize = 11.sp) }
                    items(nativeAdminFeatureLabels, key = { it.first }) { (key, label) ->
                        val enabled = featureFlags[key] != false
                        NativePremiumCard(panel) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(label, color = PrimaryText, fontWeight = FontWeight.Bold)
                                    Text(if (enabled) "Global rollout enabled" else "Global rollout disabled", color = muted, fontSize = 11.sp)
                                }
                                Switch(checked = enabled, onCheckedChange = { next ->
                                    val updated = featureFlags.toMutableMap().apply { put(key, next) }
                                    busyId = "feature-$key"
                                    db.collection("appConfig").document("featureFlags").set(mapOf("flags" to updated, "updatedAt" to System.currentTimeMillis()))
                                        .addOnSuccessListener { featureFlags = updated; busyId = ""; message = "$label rollout setting saved." }
                                        .addOnFailureListener { busyId = ""; message = it.localizedMessage ?: "Could not save feature rollout." }
                                }, enabled = busyId != "feature-$key")
                            }
                        }
                    }
                }
            }
            "Users" -> {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                    item { Text("${profiles.size} registered profiles · account access is independent of Premium status", color = muted, fontSize = 12.sp) }
                    items(profiles, key = { it.id }) { profile ->
                        val uid = profile.id
                        val current = subscriptions[uid]
                        val currentPlan = current?.getString("plan") ?: "free"
                        val isActive = current?.getBoolean("active") == true && (current.getLong("expiresAt") ?: 0L) > System.currentTimeMillis()
                        var selectedPlan by remember(uid, currentPlan) { mutableStateOf(if (currentPlan in listOf("basic", "plus", "pro")) currentPlan else "basic") }
                        var enabled by remember(uid, isActive) { mutableStateOf(isActive) }
                        NativePremiumCard(panel) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(profile.getString("email") ?: "No email", color = PrimaryText, fontWeight = FontWeight.Bold)
                                    Text("UID: $uid", color = muted, fontSize = 9.sp)
                                }
                                Text(if (isActive) "ACTIVE" else "INACTIVE", color = if (isActive) lime else muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("Current plan: $currentPlan", color = muted, fontSize = 12.sp)
                            val accountIsEnabled = accountAccess[uid] != false
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("App account access", color = PrimaryText, fontWeight = FontWeight.SemiBold)
                                    Text(if (accountIsEnabled) "ENABLED · user can sign in" else "DISABLED · user is blocked and signed out", color = if (accountIsEnabled) lime else Color(0xFFFF9999), fontSize = 10.sp)
                                }
                                OutlinedButton(onClick = {
                                    if (uid == adminUid) { message = "The current administrator account cannot be disabled."; return@OutlinedButton }
                                    busyId = "account-$uid"
                                    val next = !accountIsEnabled
                                    db.collection("accountAccess").document(uid).set(mapOf("uid" to uid, "enabled" to next, "updatedAt" to System.currentTimeMillis(), "updatedBy" to (adminUid ?: "")))
                                        .addOnSuccessListener { busyId = ""; message = if (next) "User account access enabled." else "User account disabled; active sessions will be signed out." }
                                        .addOnFailureListener { busyId = ""; message = it.localizedMessage ?: "Could not change user access." }
                                }, enabled = busyId != "account-$uid" && uid != adminUid) {
                                    Text(if (busyId == "account-$uid") "Saving…" else if (accountIsEnabled) "Disable access" else "Enable access")
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                listOf("basic", "plus", "pro").forEach { p ->
                                    FilterChip(selected = selectedPlan == p, onClick = { selectedPlan = p }, label = { Text(p.replaceFirstChar { it.uppercase() }) }, modifier = Modifier.weight(1f))
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Premium access", color = PrimaryText, modifier = Modifier.weight(1f))
                                Switch(checked = enabled, onCheckedChange = { enabled = it }, colors = SwitchDefaults.colors(checkedThumbColor = lime))
                            }
                            Button(onClick = { savePlan(uid, selectedPlan, enabled) }, enabled = busyId != uid, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = lime, contentColor = ink)) {
                                Text(if (busyId == uid) "Saving…" else if (enabled) "Activate / extend 30 days" else "Deactivate premium")
                            }
                            var showOverrides by remember(uid) { mutableStateOf(false) }
                            var overrides by remember(uid) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
                            DisposableEffect(uid) {
                                val listener = db.collection("userFeatureAccess").document(uid).addSnapshotListener { snap, _ ->
                                    @Suppress("UNCHECKED_CAST")
                                    overrides = snap?.get("overrides") as? Map<String, Boolean> ?: emptyMap()
                                }
                                onDispose { listener.remove() }
                            }
                            TextButton(onClick = { showOverrides = !showOverrides }) {
                                Text(if (showOverrides) "Hide individual feature overrides" else "Individual feature overrides")
                            }
                            if (showOverrides) {
                                Text("Plan default inherits the subscription. Grant/deny affects only this account; global disable always wins.", color = muted, fontSize = 10.sp)
                                nativeAdminFeatureLabels.forEach { (featureKey, featureName) ->
                                    val selectedOverride = overrides[featureKey]
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(featureName, color = PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            FilterChip(selected = selectedOverride == null, onClick = {
                                                val next = overrides.toMutableMap().apply { remove(featureKey) }
                                                db.collection("userFeatureAccess").document(uid).set(mapOf("uid" to uid, "overrides" to next, "updatedAt" to System.currentTimeMillis()))
                                                    .addOnSuccessListener { overrides = next; message = "$featureName restored to plan default." }
                                                    .addOnFailureListener { message = it.localizedMessage ?: "Could not save feature override." }
                                            }, label = { Text("Plan default") })
                                            FilterChip(selected = selectedOverride == true, onClick = {
                                                val next = overrides.toMutableMap().apply { put(featureKey, true) }
                                                db.collection("userFeatureAccess").document(uid).set(mapOf("uid" to uid, "overrides" to next, "updatedAt" to System.currentTimeMillis()))
                                                    .addOnSuccessListener { overrides = next; message = "$featureName granted to this user." }
                                                    .addOnFailureListener { message = it.localizedMessage ?: "Could not save feature override." }
                                            }, label = { Text("Grant") })
                                            FilterChip(selected = selectedOverride == false, onClick = {
                                                val next = overrides.toMutableMap().apply { put(featureKey, false) }
                                                db.collection("userFeatureAccess").document(uid).set(mapOf("uid" to uid, "overrides" to next, "updatedAt" to System.currentTimeMillis()))
                                                    .addOnSuccessListener { overrides = next; message = "$featureName denied for this user." }
                                                    .addOnFailureListener { message = it.localizedMessage ?: "Could not save feature override." }
                                            }, label = { Text("Deny") })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NativePremiumCard(panel) {
                        Text("UPI destination", color = PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = upiId, onValueChange = { upiId = it.take(120) }, label = { Text("UPI ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = payee, onValueChange = { payee = it.take(100) }, label = { Text("Payee name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = instructions, onValueChange = { instructions = it.take(300) }, label = { Text("Payment instructions") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                        Button(onClick = {
                            busyId = "settings"
                            db.collection("appConfig").document("payment").set(mapOf("upiId" to upiId.trim(), "payeeName" to payee.trim(), "instructions" to instructions.trim(), "updatedAt" to System.currentTimeMillis()))
                                .addOnSuccessListener { busyId = ""; message = "UPI settings saved." }
                                .addOnFailureListener { busyId = ""; message = it.localizedMessage ?: "Could not save UPI settings." }
                        }, enabled = busyId != "settings", modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = lime, contentColor = ink)) { Text(if (busyId == "settings") "Saving…" else "Save UPI settings") }
                    }
                }
            }
        }
    }
}

@Composable
private fun NativePremiumCard(panel: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().border(1.dp, PrimaryText.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
            .background(panel, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        content = content
    )
}


@Composable
fun NativeVehicleCareScreen() {
    val context = LocalContext.current
    val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
    val db = FirebaseFirestore.getInstance()
    val uid = user?.uid
    var vehicles by remember { mutableStateOf(emptyList<com.google.firebase.firestore.DocumentSnapshot>()) }
    var selectedId by remember { mutableStateOf("") }
    var docs by remember { mutableStateOf(emptyList<com.google.firebase.firestore.DocumentSnapshot>()) }
    var services by remember { mutableStateOf(emptyList<com.google.firebase.firestore.DocumentSnapshot>()) }
    var subscription by remember { mutableStateOf<com.google.firebase.firestore.DocumentSnapshot?>(null) }
    var flags by remember { mutableStateOf<Map<String, Any>?>(null) }
    var overrides by remember { mutableStateOf<Map<String, Any>?>(null) }
    var docType by remember { mutableStateOf("Insurance") }
    var reference by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf("") }
    var reminder by remember { mutableStateOf("30") }
    var serviceDate by remember { mutableStateOf(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())) }
    var odometer by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var nextDate by remember { mutableStateOf("") }
    var nextOdometer by remember { mutableStateOf("") }
    var showService by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val allowed = nativeHasPremiumFeature("vehicleCare", subscription, flags, overrides)
    LaunchedEffect(uid) {
        if (uid != null) {
            db.collection("users").document(uid).collection("vehicles").addSnapshotListener { snap, _ ->
                vehicles = snap?.documents ?: emptyList()
                if (selectedId.isBlank() && vehicles.isNotEmpty()) selectedId = vehicles.first().id
            }
            db.collection("subscriptions").document(uid).addSnapshotListener { snap, _ -> subscription = snap }
            db.collection("appConfig").document("featureFlags").addSnapshotListener { snap, _ -> flags = snap?.get("flags") as? Map<String, Any> }
            db.collection("userFeatureAccess").document(uid).addSnapshotListener { snap, _ -> overrides = snap?.get("overrides") as? Map<String, Any> }
        }
    }
    LaunchedEffect(uid, selectedId, allowed) {
        if (uid != null && selectedId.isNotBlank() && allowed) {
            db.collection("users").document(uid).collection("vehicles").document(selectedId).collection("careDocuments").orderBy("expiryDate").addSnapshotListener { snap, error ->
                if (error == null && snap != null) {
                    val currentDocs = snap.documents
                    docs = currentDocs
                    val vehicleName = vehicles.firstOrNull { it.id == selectedId }?.getString("registration") ?: "Your vehicle"
                    val activeReminderIds = currentDocs.map { "$selectedId:${it.id}" }.toSet()
                    VehicleCareReminderReceiver.reconcileVehicle(context, selectedId, activeReminderIds)
                    currentDocs.forEach { item ->
                        val type = item.getString("type") ?: "Vehicle document"
                        val date = item.getString("expiryDate") ?: return@forEach
                        VehicleCareReminderReceiver.schedule(context, "$selectedId:${item.id}", vehicleName, type, date, (item.getLong("reminderDays") ?: 30L).toInt())
                    }
                }
            }
            db.collection("users").document(uid).collection("vehicles").document(selectedId).collection("serviceRecords").orderBy("date", com.google.firebase.firestore.Query.Direction.DESCENDING).addSnapshotListener { snap, _ -> services = snap?.documents ?: emptyList() }
        } else { docs = emptyList(); services = emptyList() }
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF09131F)).verticalScroll(rememberScrollState()).imePadding().padding(18.dp).padding(bottom = 52.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("PRO VEHICLE CARE", color = Color(0xFF70E1D1), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Text("Keep your vehicle road-ready.", color = PrimaryText, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
        if (uid == null) Text("Please sign in to continue.", color = Color(0xFF9BAABD))
        else if (!allowed) {
            NativeCareCard {
                Text("Vehicle Care is a Pro feature", color = PrimaryText, fontWeight = FontWeight.Bold)
                Text("Track RC, Insurance, PUC expiry dates and service history.", color = Color(0xFF9BAABD))
            }
        } else {
            if (vehicles.isEmpty()) Text("Add a vehicle to your garage first.", color = Color(0xFF9BAABD))
            else {
                Text("SELECT VEHICLE", color = Color(0xFF70E1D1), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                vehicles.forEach { vehicle ->
                    val title = (vehicle.getString("registration") ?: "Vehicle") + " · " + (vehicle.getString("makeModel") ?: "")
                    FilterChip(selected = selectedId == vehicle.id, onClick = { selectedId = vehicle.id }, label = { Text(title) })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NativeCareMetric("DOCUMENTS", docs.size.toString(), Color(0xFF142235), Color(0xFFC7F36B), Color(0xFF9BAABD), Modifier.weight(1f))
                    NativeCareMetric("SERVICE LOG", services.size.toString(), Color(0xFF142235), Color(0xFFC7F36B), Color(0xFF9BAABD), Modifier.weight(1f))
                }
                NativeCareCard {
                    Text("DOCUMENT VAULT", color = Color(0xFF70E1D1), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    listOf("RC", "Insurance", "PUC").forEach { kind ->
                        val entry = docs.filter { it.getString("type") == kind }.maxByOrNull { it.getLong("createdAt") ?: 0L }
                        val expiryValue = entry?.getString("expiryDate")
                        val status = if (expiryValue.isNullOrBlank()) "Not added" else {
                            val left = runCatching { java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), java.time.LocalDate.parse(expiryValue)) }.getOrDefault(0L)
                            if (left < 0) "Expired" else if (left <= 30) "Expiring soon" else "Valid"
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) { Text(kind, color = PrimaryText, fontWeight = FontWeight.Bold); Text(expiryValue ?: "Add expiry details", color = Color(0xFF9BAABD), fontSize = 11.sp) }
                            Text(status, color = if (status == "Expired") Color(0xFFFF8888) else Color(0xFFC7F36B), fontSize = 11.sp)
                        }
                    }
                }
                NativeCareCard {
                    Text("SAVED DOCUMENT FILES", color = Color(0xFF70E1D1), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("Attach a PDF or photo to each saved document. Files stay privately on this phone and are not cloud-synced.", color = Color(0xFF9BAABD), fontSize = 11.sp)
                    docs.forEach { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(item.getString("type") ?: "Vehicle document", color = PrimaryText, fontWeight = FontWeight.SemiBold)
                                Text(item.getString("expiryDate") ?: "", color = Color(0xFF9BAABD), fontSize = 10.sp)
                            }
                            NativeCareAttachment(uid, selectedId, item.id)
                            TextButton(onClick = {
                                db.collection("users").document(uid).collection("vehicles").document(selectedId).collection("careDocuments").document(item.id).delete()
                                    .addOnFailureListener { error = it.localizedMessage ?: "Could not delete document record." }
                            }) { Text("Delete", color = Color(0xFFFF8888)) }
                        }
                    }
                    if (docs.isEmpty()) Text("Save an RC, Insurance or PUC entry first.", color = Color(0xFF9BAABD), fontSize = 11.sp)
                }
                NativeCareCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showService = false }, modifier = Modifier.weight(1f)) { Text("Add document") }
                        OutlinedButton(onClick = { showService = true }, modifier = Modifier.weight(1f)) { Text("Add service") }
                    }
                    if (!showService) {
                        Text("DOCUMENT DETAILS", color = Color(0xFF70E1D1), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("RC", "Insurance", "PUC").forEach { FilterChip(selected = docType == it, onClick = { docType = it }, label = { Text(it) }) } }
                        OutlinedTextField(reference, { reference = it }, label = { Text("Reference number (optional)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(expiry, { expiry = it }, label = { Text("Expiry date · YYYY-MM-DD") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(reminder, { reminder = it.filter(Char::isDigit).take(2) }, label = { Text("Reminder days: 7 / 15 / 30 / 60") }, modifier = Modifier.fillMaxWidth())
                        Button(onClick = {
                            val validDate = runCatching { java.time.LocalDate.parse(expiry); true }.getOrDefault(false)
                            if (!validDate || (reminder.toIntOrNull() ?: -1) !in listOf(7, 15, 30, 60)) error = "Enter a valid date and reminder interval."
                            else {
                                val data = hashMapOf<String, Any>("type" to docType, "reference" to reference.trim(), "expiryDate" to expiry, "reminderDays" to reminder.toInt(), "createdAt" to System.currentTimeMillis())
                                db.collection("users").document(uid).collection("vehicles").document(selectedId).collection("careDocuments").add(data)
                                    .addOnSuccessListener { reference = ""; expiry = ""; error = "Document details saved." }
                                    .addOnFailureListener { error = it.localizedMessage ?: "Could not save document." }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Save document") }
                    } else {
                        Text("SERVICE RECORD", color = Color(0xFF70E1D1), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(serviceDate, { serviceDate = it }, label = { Text("Service date · YYYY-MM-DD") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(odometer, { odometer = it.filter(Char::isDigit) }, label = { Text("Odometer (km)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(details, { details = it }, label = { Text("Work performed") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(nextDate, { nextDate = it }, label = { Text("Next service date (optional)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(nextOdometer, { nextOdometer = it.filter(Char::isDigit) }, label = { Text("Next service odometer (optional)") }, modifier = Modifier.fillMaxWidth())
                        Button(onClick = {
                            val validDate = runCatching { java.time.LocalDate.parse(serviceDate); true }.getOrDefault(false)
                            if (!validDate || odometer.toLongOrNull() == null || details.isBlank()) error = "Enter service date, odometer and work details."
                            else {
                                val data = hashMapOf<String, Any>("date" to serviceDate, "odometer" to odometer.toLong(), "details" to details.trim(), "createdAt" to System.currentTimeMillis())
                                if (nextDate.isNotBlank()) data["nextDate"] = nextDate
                                if (nextOdometer.isNotBlank()) data["nextOdometer"] = nextOdometer.toLongOrNull() ?: 0L
                                db.collection("users").document(uid).collection("vehicles").document(selectedId).collection("serviceRecords").add(data)
                                    .addOnSuccessListener { odometer = ""; details = ""; nextDate = ""; nextOdometer = ""; error = "Service record saved." }
                                    .addOnFailureListener { error = it.localizedMessage ?: "Could not save service record." }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Save service record") }
                    }
                    if (error.isNotBlank()) Text(error, color = Color(0xFF70E1D1), fontSize = 11.sp)
                }
                NativeCareCard {
                    Text("SERVICE HISTORY", color = Color(0xFF70E1D1), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    services.forEach { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text((item.getString("date") ?: "") + " · " + (item.getString("details") ?: "Service"), color = PrimaryText, fontWeight = FontWeight.SemiBold)
                                Text((item.getLong("odometer") ?: 0L).toString() + " km", color = Color(0xFF9BAABD), fontSize = 11.sp)
                            }
                            TextButton(onClick = {
                                db.collection("users").document(uid).collection("vehicles").document(selectedId).collection("serviceRecords").document(item.id).delete()
                                    .addOnFailureListener { error = it.localizedMessage ?: "Could not delete service record." }
                            }) { Text("Delete", color = Color(0xFFFF8888)) }
                        }
                    }
                    if (services.isEmpty()) Text("No service records yet.", color = Color(0xFF9BAABD), fontSize = 12.sp)
                }
                Text("Private account records only. Local reminders follow your selected interval, plus 1 day before expiry and on the expiry date. Keep notifications enabled for alerts. PDF/photo attachments are stored privately on this device only; they are not cloud-synced.", color = Color(0xFF9BAABD), fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun NativeCareMetric(label: String, value: String, panel: Color, lime: Color, muted: Color, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = panel)) {
        Column(Modifier.padding(14.dp)) {
            Text(label, color = muted, fontSize = 9.sp)
            Text(value, color = lime, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun NativeCareCard(content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF142235)), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
    }
}
