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

private data class NativePlan(val id: String, val title: String, val price: Int, val details: List<String>)
private val nativePlans = listOf(
    NativePlan("basic", "Basic", 10, listOf("Smart parking intelligence", "Premium QR Studio and printable stickers")),
    NativePlan("plus", "Plus", 20, listOf("Everything in Basic", "Up to 3 vehicles", "Advanced emergency alerts")),
    NativePlan("pro", "Pro", 30, listOf("Everything in Plus", "Up to 10 vehicles", "Vehicle care and security tools", "QR analytics and premium personalization"))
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
            Text("Premium plans", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text("Unlock more room for your vehicles and parking history.", color = muted, fontSize = 12.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
            item {
                NativePremiumCard(panel) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, null, tint = lime)
                        Spacer(Modifier.width(8.dp))
                        Text(if (active) "${planNow.uppercase()} · ACTIVE" else "FREE MEMBERSHIP", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Text(if (active) "Your access is active until ${java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(expiry))}." else "Choose a plan below. Your membership starts after admin payment verification.", color = muted, fontSize = 12.sp)
                }
            }
            items(nativePlans) { item ->
                NativePremiumCard(panel) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text("₹${item.price} / month · 30 days", color = lime, fontWeight = FontWeight.Bold)
                        }
                        RadioButton(selected = selectedPlan == item.id, onClick = { selectedPlan = item.id }, colors = RadioButtonDefaults.colors(selectedColor = lime))
                    }
                    item.details.forEach { Text("• $it", color = muted, fontSize = 12.sp) }
                }
            }
            item {
                NativePremiumCard(panel) {
                    Text("Pay with UPI", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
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
                    Text("Payment requests", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (requests.isEmpty()) Text("No payment requests yet.", color = muted, fontSize = 12.sp)
                    requests.forEach { request ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${(request.getString("plan") ?: "basic").uppercase()} · ₹${request.getLong("amount") ?: 0}", color = Color.White, fontWeight = FontWeight.SemiBold)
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
    var upiId by remember { mutableStateOf("") }
    var payee by remember { mutableStateOf("ParkMate QR") }
    var instructions by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busyId by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        val a = db.collection("premiumRequests").orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(200).addSnapshotListener { s, e -> if (e == null) requests = s?.documents.orEmpty() else message = e.localizedMessage ?: "Could not load requests." }
        val b = db.collection("userProfiles").orderBy("updatedAt", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(500).addSnapshotListener { s, e -> if (e == null) profiles = s?.documents.orEmpty() else message = e.localizedMessage ?: "Could not load users." }
        val c = db.collection("subscriptions").orderBy("updatedAt", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(500).addSnapshotListener { s, _ -> subscriptions = s?.documents.orEmpty().associateBy { it.id } }
        val d = db.collection("appConfig").document("payment").addSnapshotListener { s, _ ->
            if (s != null && s.exists()) { upiId = s.getString("upiId") ?: ""; payee = s.getString("payeeName") ?: ""; instructions = s.getString("instructions") ?: "" }
        }
        onDispose { a.remove(); b.remove(); c.remove(); d.remove() }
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
            Text("Premium control", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Text("Review UPI payments and control individual memberships.", color = muted, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Payments", "Users", "UPI settings").forEach { label ->
                FilterChip(selected = section == label, onClick = { section = label }, label = { Text(label) })
            }
        }
        if (message.isNotBlank()) Text(message, color = lime, fontSize = 12.sp)
        when (section) {
            "Payments" -> {
                val pending = requests.filter { it.getString("status") == "pending" }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                    item { Text("${pending.size} pending · ${requests.size} total", color = muted, fontSize = 12.sp) }
                    if (pending.isEmpty()) item { NativePremiumCard(panel) { Text("No pending payments", color = Color.White, fontWeight = FontWeight.Bold); Text("New UPI requests will appear here.", color = muted, fontSize = 12.sp) } }
                    items(pending, key = { it.id }) { request ->
                        NativePremiumCard(panel) {
                            Text("${(request.getString("plan") ?: "basic").uppercase()} · ₹${request.getLong("amount") ?: 0} / 30 days", color = Color.White, fontWeight = FontWeight.Bold)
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
            "Users" -> {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                    item { Text("${profiles.size} registered profiles · up to 500 shown", color = muted, fontSize = 12.sp) }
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
                                    Text(profile.getString("email") ?: "No email", color = Color.White, fontWeight = FontWeight.Bold)
                                    Text("UID: $uid", color = muted, fontSize = 9.sp)
                                }
                                Text(if (isActive) "ACTIVE" else "INACTIVE", color = if (isActive) lime else muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("Current plan: $currentPlan", color = muted, fontSize = 12.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                listOf("basic", "plus", "pro").forEach { p ->
                                    FilterChip(selected = selectedPlan == p, onClick = { selectedPlan = p }, label = { Text(p.replaceFirstChar { it.uppercase() }) }, modifier = Modifier.weight(1f))
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Premium access", color = Color.White, modifier = Modifier.weight(1f))
                                Switch(checked = enabled, onCheckedChange = { enabled = it }, colors = SwitchDefaults.colors(checkedThumbColor = lime))
                            }
                            Button(onClick = { savePlan(uid, selectedPlan, enabled) }, enabled = busyId != uid, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = lime, contentColor = ink)) {
                                Text(if (busyId == uid) "Saving…" else if (enabled) "Activate / extend 30 days" else "Deactivate premium")
                            }
                        }
                    }
                }
            }
            else -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NativePremiumCard(panel) {
                        Text("UPI destination", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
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
        Modifier.fillMaxWidth().border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
            .background(panel, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        content = content
    )
}
