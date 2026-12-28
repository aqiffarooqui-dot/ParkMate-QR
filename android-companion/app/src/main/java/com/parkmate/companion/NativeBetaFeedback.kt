package com.parkmate.companion

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query

private val FeedbackInk = Color(0xFF080F1D)
private val FeedbackPanel = Color(0xFF1A2B48)
private val FeedbackAccent = Color(0xFFC7F36B)
private val FeedbackMuted = Color(0xFF9BAABD)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeBetaFeedbackFormScreen() {
    val context = LocalContext.current
    val user = FirebaseAuth.getInstance().currentUser
    val db = remember { FirebaseFirestore.getInstance() }
    var category by remember { mutableStateOf("Bug") }
    var categoryExpanded by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    val categories = listOf("Bug", "App crash", "Login / account", "AI feature", "Notifications", "QR / parking", "Performance", "Suggestion", "Other")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("BETA FEEDBACK", color = FeedbackAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Text("Feedback & Bug Reports", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text("This is a beta build. Tell us what went wrong or what could be improved. Please avoid sharing passwords, OTPs or sensitive personal data.", color = FeedbackMuted, fontSize = 12.sp)
        Card(colors = CardDefaults.cardColors(containerColor = FeedbackPanel), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = !categoryExpanded }) {
                    OutlinedTextField(value = category, onValueChange = {}, readOnly = true, label = { Text("Category") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(categoryExpanded) }, modifier = Modifier.fillMaxWidth().menuAnchor())
                    ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false }) {
                        categories.forEach { item -> DropdownMenuItem(text = { Text(item) }, onClick = { category = item; categoryExpanded = false }) }
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it.take(100) }, label = { Text("Short title") }, supportingText = { Text("${title.length}/100") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = details, onValueChange = { details = it.take(2000) }, label = { Text("Describe the issue") }, supportingText = { Text("At least 10 characters · ${details.length}/2000") }, modifier = Modifier.fillMaxWidth(), minLines = 5)
                Text("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} · ${Build.MODEL}", color = FeedbackMuted, fontSize = 10.sp)
                Button(onClick = {
                    val current = user ?: FirebaseAuth.getInstance().currentUser
                    if (current == null) { result = "Please sign in before submitting feedback."; return@Button }
                    if (title.trim().isEmpty() || details.trim().length < 10) { result = "Add a title and at least 10 characters describing the issue."; return@Button }
                    busy = true; result = ""
                    val now = System.currentTimeMillis()
                    val deviceInfo = "manufacturer=${Build.MANUFACTURER}; model=${Build.MODEL}; android=${Build.VERSION.RELEASE}; sdk=${Build.VERSION.SDK_INT}".take(400)
                    val payload = mapOf(
                        "reporterUid" to current.uid,
                        "reporterEmail" to (current.email ?: ""),
                        "reporterName" to (current.displayName ?: ""),
                        "category" to category,
                        "title" to title.trim(),
                        "details" to details.trim(),
                        "appVersion" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        "platform" to "Android",
                        "deviceInfo" to deviceInfo,
                        "createdAt" to now,
                        "status" to "pending"
                    )
                    db.collection("betaFeedbackReports").add(payload)
                        .addOnSuccessListener { result = "✓ Report submitted. Thank you for helping improve ParkMate."; title = ""; details = "" }
                        .addOnFailureListener { error -> result = "Could not submit report: ${error.localizedMessage ?: "Check your connection and try again."}" }
                        .addOnCompleteListener { busy = false }
                }, enabled = !busy, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = FeedbackAccent, contentColor = FeedbackInk)) {
                    Text(if (busy) "Submitting…" else "Submit beta report", fontWeight = FontWeight.Bold)
                }
                if (result.isNotBlank()) Text(result, color = if (result.startsWith("✓")) FeedbackAccent else Color(0xFFFFB4AB), fontSize = 12.sp)
            }
        }
        Text("Reports are visible to authorised administrators in Admin Center → Beta Feedback.", color = FeedbackMuted, fontSize = 11.sp)
    }
}

@Composable
fun NativeBetaFeedbackInboxScreen() {
    val db = remember { FirebaseFirestore.getInstance() }
    var reports by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    var busyId by remember { mutableStateOf("") }
    DisposableEffect(Unit) {
        val listener = db.collection("betaFeedbackReports").orderBy("createdAt", Query.Direction.DESCENDING).limit(100)
            .addSnapshotListener { snapshot, failure ->
                if (failure != null) error = failure.localizedMessage ?: "Could not load beta feedback."
                else { reports = snapshot?.documents.orEmpty(); error = "" }
            }
        onDispose { listener.remove() }
    }
    val visible = reports.filter { report ->
        val status = report.getString("status") ?: "pending"
        filter == "All" || (filter == "Pending" && status == "pending") || (filter == "In progress" && status == "in_progress") || (filter == "Resolved" && status == "resolved")
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("BETA FEEDBACK INBOX", color = FeedbackAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Text("Bug reports & suggestions", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
        Text("${reports.size} reports · Live updates", color = FeedbackMuted, fontSize = 11.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("All", "Pending", "In progress", "Resolved").forEach { value -> FilterChip(selected = filter == value, onClick = { filter = value }, label = { Text(value) }) }
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFFFB4AB), fontSize = 12.sp)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (visible.isEmpty()) item { Card(colors = CardDefaults.cardColors(containerColor = FeedbackPanel)) { Column(Modifier.padding(16.dp)) { Text("No beta reports", color = Color.White, fontWeight = FontWeight.Bold); Text("New Android and web beta reports will appear here.", color = FeedbackMuted, fontSize = 12.sp) } } }
            items(visible, key = { it.id }) { report ->
                val status = report.getString("status") ?: "pending"
                Card(colors = CardDefaults.cardColors(containerColor = FeedbackPanel), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row { Text(status.replace('_',' ').uppercase(), color = FeedbackAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text(report.getLong("createdAt")?.let { java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date(it)) } ?: "Date unavailable", color = FeedbackMuted, fontSize = 10.sp) }
                        Text("${report.getString("category") ?: "Other"} · ${report.getString("appVersion") ?: "Version unknown"}", color = FeedbackAccent, fontSize = 11.sp)
                        Text(report.getString("title") ?: "Untitled report", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(report.getString("details") ?: "", color = FeedbackMuted, fontSize = 12.sp)
                        Text("Reporter: ${report.getString("reporterName")?.ifBlank { report.getString("reporterEmail") ?: "Unknown" } ?: "Unknown"}", color = Color.White, fontSize = 11.sp)
                        Text("Email: ${report.getString("reporterEmail") ?: "Unavailable"}", color = FeedbackMuted, fontSize = 10.sp)
                        Text("Platform: ${report.getString("platform") ?: "Unknown"} · ${report.getString("deviceInfo") ?: "No diagnostics"}", color = FeedbackMuted, fontSize = 10.sp)
                        var note by remember(report.id) { mutableStateOf(report.getString("adminNotes") ?: "") }
                        OutlinedTextField(value = note, onValueChange = { note = it.take(1000) }, label = { Text("Admin notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("in_progress" to "In progress", "resolved" to "Resolved", "pending" to "Reopen").forEach { (newStatus, label) ->
                                OutlinedButton(onClick = {
                                    busyId = report.id
                                    report.reference.update(mapOf("status" to newStatus, "adminNotes" to note.trim(), "reviewedAt" to System.currentTimeMillis()))
                                        .addOnFailureListener { error = it.localizedMessage ?: "Could not update report." }
                                        .addOnCompleteListener { busyId = "" }
                                }, enabled = busyId != report.id, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) { Text(if (busyId == report.id) "Saving…" else label, fontSize = 10.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}
