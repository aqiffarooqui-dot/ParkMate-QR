package com.parkmate.companion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query

@Composable
fun NativeAdminAppUpdatesPanel(modifier: Modifier = Modifier) {
    val db = remember { FirebaseFirestore.getInstance() }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var updates by remember { mutableStateOf<List<com.google.firebase.firestore.DocumentSnapshot>>(emptyList()) }

    DisposableEffect(Unit) {
        val listener = db.collection("appUpdates")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(30)
            .addSnapshotListener { snapshot, error ->
                if (error != null) status = error.localizedMessage ?: "Could not load published updates."
                else updates = snapshot?.documents.orEmpty()
            }
        onDispose { listener.remove() }
    }

    Column(
        modifier.fillMaxSize().background(Ink).imePadding().padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("USER COMMUNICATION", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Text("Publish an app update", color = PrimaryText, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text("Updates appear in the Notifications area for signed-in ParkMate users.", color = Muted, fontSize = 12.sp)
        Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it.take(90) }, label = { Text("Update title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = body, onValueChange = { body = it.take(500) }, label = { Text("What's new?") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                Button(
                    onClick = {
                        val cleanTitle = title.trim()
                        val cleanBody = body.trim()
                        if (cleanTitle.isBlank() || cleanBody.isBlank() || busy) return@Button
                        busy = true
                        status = ""
                        db.collection("appUpdates").add(mapOf(
                            "title" to cleanTitle,
                            "body" to cleanBody,
                            "createdAt" to System.currentTimeMillis()
                        )).addOnSuccessListener {
                            title = ""
                            body = ""
                            status = "App update published to all signed-in users."
                        }.addOnFailureListener { error ->
                            status = error.localizedMessage ?: "Could not publish this update."
                        }.addOnCompleteListener { busy = false }
                    },
                    enabled = !busy && title.isNotBlank() && body.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink)
                ) { Text(if (busy) "Publishing…" else "Publish update", fontWeight = FontWeight.Bold) }
            }
        }
        if (status.isNotBlank()) Text(status, color = if (status.startsWith("App update")) Mint else Color(0xFFFFB4AB), fontSize = 11.sp)
        Text("RECENTLY PUBLISHED · ${updates.size}", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            if (updates.isEmpty()) item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("No updates published yet", color = PrimaryText, fontWeight = FontWeight.Bold)
                        Text("Your published user announcements will appear here.", color = Muted, fontSize = 11.sp)
                    }
                }
            }
            items(updates, key = { it.id }) { update ->
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(update.getString("title") ?: "ParkMate update", color = PrimaryText, fontWeight = FontWeight.Bold)
                        Text(update.getString("body") ?: "", color = Muted, fontSize = 12.sp)
                        Text(
                            update.getLong("createdAt")?.let { java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date(it)) } ?: "Date unavailable",
                            color = Muted,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
    }
}
