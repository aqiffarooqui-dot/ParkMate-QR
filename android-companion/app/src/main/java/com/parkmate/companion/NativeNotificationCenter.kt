package com.parkmate.companion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ParkMateInboxItem(
    val id: String,
    val title: String,
    val body: String,
    val registration: String,
    val createdAt: Long,
    val type: String,
    val destination: Int,
    val conversationId: String? = null,
    val documentPath: String? = null
)

@Composable
fun NativeNotificationCenterScreen(
    ink: Color,
    panel: Color,
    accent: Color,
    muted: Color,
    onOpenAlerts: () -> Unit,
    onOpenChat: (String?) -> Unit,
    onUnreadCountChanged: (Int) -> Unit = {}
) {
    val user = remember { FirebaseAuth.getInstance().currentUser }
    val db = remember { FirebaseFirestore.getInstance() }
    val context = androidx.compose.ui.platform.LocalContext.current
    var items by remember { mutableStateOf<List<ParkMateInboxItem>>(emptyList()) }
    var isAdmin by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf("") }
    var deletingId by remember { mutableStateOf("") }
    var deletedItemIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var filter by remember { mutableStateOf("All") }
    val prefs = remember(user?.uid) {
        context.getSharedPreferences("parkmate_notification_center_${user?.uid ?: "signed_out"}", android.content.Context.MODE_PRIVATE)
    }
    var readIds by remember(user?.uid) { mutableStateOf(prefs.getStringSet("read_ids", emptySet())?.toSet() ?: emptySet()) }

    DisposableEffect(user?.uid, isAdmin) {
        val uid = user?.uid
        if (uid.isNullOrBlank()) {
            isAdmin = false
            loading = false
            items = emptyList()
            onDispose { }
        } else {
            val adminAccessListener = db.collection("adminUsers").document(uid)
                .addSnapshotListener { admin, _ -> isAdmin = admin?.getBoolean("active") == true }
            val vehicleListeners = mutableListOf<ListenerRegistration>()
            val collected = linkedMapOf<String, ParkMateInboxItem>()
            fun publish() {
                items = collected.values.filterNot { it.id in deletedItemIds }.sortedByDescending { it.createdAt }.take(100)
                loading = false
            }
            val vehicleListener = db.collection("users").document(uid).collection("vehicles")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        loadError = error.localizedMessage ?: "Could not load your vehicles."
                        loading = false
                        return@addSnapshotListener
                    }
                    vehicleListeners.forEach { it.remove() }
                    vehicleListeners.clear()
                    collected.keys.removeAll { it.startsWith("report:") || it.startsWith("chat:") }
                    snapshot?.documents.orEmpty().forEach { vehicle ->
                        val token = vehicle.getString("qrToken")
                        if (token.isNullOrBlank() || vehicle.getBoolean("qrDisabled") == true) return@forEach
                        val registration = vehicle.getString("registration") ?: "Your vehicle"
                        vehicleListeners += db.collection("publicVehicles").document(token).collection("reports")
                            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                            .limit(30)
                            .addSnapshotListener { reports, reportError ->
                                if (reportError != null) {
                                    loadError = reportError.localizedMessage ?: "Could not load parking alerts."
                                    return@addSnapshotListener
                                }
                                reports?.documents.orEmpty().forEach { report ->
                                    val category = report.getString("category") ?: "PARKING_ALERT"
                                    val urgent = category == "HIGH_LEVEL_ALERT"
                                    val id = "report:$token:${report.id}"
                                    collected[id] = ParkMateInboxItem(
                                        id = id,
                                        title = if (urgent) "Urgent parking alert" else category.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
                                        body = report.getString("message") ?: "A visitor sent a parking alert.",
                                        registration = registration,
                                        createdAt = report.getLong("createdAt") ?: 0L,
                                        type = "Alert",
                                        destination = 4,
                                        documentPath = report.reference.path
                                    )
                                }
                                publish()
                            }
                        vehicleListeners += db.collection("publicVehicles").document(token).collection("chats")
                            .limit(30)
                            .addSnapshotListener { chats, chatError ->
                                if (chatError != null) {
                                    loadError = chatError.localizedMessage ?: "Could not load visitor messages."
                                    return@addSnapshotListener
                                }
                                chats?.documents.orEmpty().forEach { chat ->
                                    if (chat.getString("lastSenderRole") != "visitor") return@forEach
                                    val id = "chat:$token:${chat.id}"
                                    collected[id] = ParkMateInboxItem(
                                        id = id,
                                        title = "New visitor message",
                                        body = chat.getString("lastMessage") ?: "A visitor sent you a message.",
                                        registration = registration,
                                        createdAt = chat.getLong("lastMessageAt") ?: chat.getLong("updatedAt") ?: chat.getLong("createdAt") ?: 0L,
                                        type = "Message",
                                        destination = 5,
                                        conversationId = chat.id,
                                        documentPath = chat.reference.path
                                    )
                                }
                                publish()
                            }
                    }
                    publish()
                }
            val adminListener = db.collection("adminAlerts").whereEqualTo("uid", uid).limit(50)
                .addSnapshotListener { alerts, alertError ->
                    if (alertError != null) {
                        loadError = alertError.localizedMessage ?: "Could not load administrator alerts."
                        return@addSnapshotListener
                    }
                    alerts?.documents.orEmpty().forEach { alert ->
                        // New alerts are represented by their live support conversation below.
                        // Keep a fallback inbox item for older alerts created before chat threads existed.
                        if (alert.getString("conversationId").isNullOrBlank()) {
                            val id = "admin:${alert.id}"
                            collected[id] = ParkMateInboxItem(
                                id = id,
                                title = alert.getString("title") ?: "ParkMate administrator alert",
                                body = alert.getString("body") ?: "Please review this update.",
                                registration = alert.getString("registration") ?: "Account notice",
                                createdAt = alert.getLong("createdAt") ?: 0L,
                                type = "Admin",
                                destination = 5,
                                conversationId = "legacy_${alert.id}",
                                documentPath = alert.reference.path
                            )
                        } else {
                            collected.remove("admin:${alert.id}")
                        }
                    }
                    publish()
                }
            val directMessageListener = db.collection("adminDirectMessages").document(uid).collection("messages")
                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(50)
                .addSnapshotListener { messages, messageError ->
                    if (messageError != null) {
                        loadError = messageError.localizedMessage ?: "Could not load ParkMate Team messages."
                        return@addSnapshotListener
                    }
                    val directReadIds = messages?.documents.orEmpty().filter { it.getBoolean("read") == true }.map { "direct:${it.id}" }.toSet()
                    val current = readIds.filterNot { it.startsWith("direct:") }.toSet() + directReadIds
                    readIds = current
                    prefs.edit().putStringSet("read_ids", current).apply()
                    messages?.documents.orEmpty().forEach { message ->
                        val id = "direct:${message.id}"
                        collected[id] = ParkMateInboxItem(
                            id = id,
                            title = message.getString("title") ?: "Message from ParkMate Team",
                            body = message.getString("body") ?: "",
                            registration = message.getString("senderLabel") ?: "ParkMate Team",
                            createdAt = message.getLong("createdAt") ?: 0L,
                            type = "Admin",
                            destination = 5,
                            documentPath = message.reference.path
                        )
                    }
                    publish()
                }
            val broadcastReceiptListeners = mutableListOf<ListenerRegistration>()
            val broadcastListener = db.collection("adminBroadcasts")
                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(50)
                .addSnapshotListener { broadcasts, broadcastError ->
                    if (broadcastError != null) {
                        loadError = broadcastError.localizedMessage ?: "Could not load ParkMate announcements."
                        return@addSnapshotListener
                    }
                    broadcastReceiptListeners.forEach { it.remove() }
                    broadcastReceiptListeners.clear()
                    broadcasts?.documents.orEmpty().forEach { broadcast ->
                        val id = "broadcast:${broadcast.id}"
                        collected[id] = ParkMateInboxItem(
                            id = id,
                            title = broadcast.getString("title") ?: "ParkMate announcement",
                            body = broadcast.getString("body") ?: "",
                            registration = broadcast.getString("senderLabel") ?: "ParkMate Team",
                            createdAt = broadcast.getLong("createdAt") ?: 0L,
                            type = "Admin",
                            destination = 5,
                            documentPath = broadcast.reference.path
                        )
                        broadcastReceiptListeners += broadcast.reference.collection("receipts").document(uid)
                            .addSnapshotListener { receipt, receiptError ->
                                if (receiptError != null) {
                                    loadError = receiptError.localizedMessage ?: "Could not sync announcement read status."
                                    return@addSnapshotListener
                                }
                                val updated = if (receipt?.getBoolean("read") == true) readIds + id else readIds - id
                                readIds = updated
                                prefs.edit().putStringSet("read_ids", updated).apply()
                            }
                    }
                    publish()
                }
            val supportQuery = if (isAdmin) db.collection("adminConversations")
                else db.collection("adminConversations").whereEqualTo("uid", uid)
            val supportListener = supportQuery
                .addSnapshotListener { conversations, conversationError ->
                    if (conversationError != null) {
                        loadError = conversationError.localizedMessage ?: "Could not load support conversations."
                        return@addSnapshotListener
                    }
                    conversations?.documents.orEmpty().forEach { conversation ->
                        val updatedAt = conversation.getLong("lastMessageAt") ?: conversation.getLong("createdAt") ?: 0L
                        val prefix = "adminconversation:${conversation.id}:"
                        collected.keys.removeAll { it.startsWith(prefix) }
                        val id = prefix + updatedAt
                        collected[id] = ParkMateInboxItem(
                            id = id,
                            title = if (conversation.getString("status") == "resolved") "Resolved ParkMate support chat" else if (isAdmin && conversation.getString("lastSenderRole") == "user") "QR owner replied" else "ParkMate support message",
                            body = conversation.getString("lastMessage") ?: "ParkMate support sent you a message.",
                            registration = conversation.getString("registration") ?: "ParkMate Support",
                            createdAt = updatedAt,
                            type = "Admin",
                            destination = 5,
                            conversationId = conversation.id,
                            documentPath = conversation.reference.path
                        )
                    }
                    publish()
                }
            onDispose { vehicleListener.remove(); adminListener.remove(); adminAccessListener.remove(); supportListener.remove(); directMessageListener.remove(); broadcastListener.remove(); broadcastReceiptListeners.forEach { it.remove() }; vehicleListeners.forEach { it.remove() } }
        }
    }

    val deleteItem: (ParkMateInboxItem) -> Unit = { item ->
        val path = item.documentPath
        if (path.isNullOrBlank() || deletingId.isNotBlank()) {
            loadError = "This notification cannot be deleted."
        } else {
            deletingId = item.id
            if (path.startsWith("adminConversations/")) {
                val conversationId = path.substringAfter("adminConversations/").substringBefore('/')
                db.collection("adminConversations").document(conversationId).collection("messages").get()
                    .addOnSuccessListener { messages ->
                        val batch = db.batch()
                        messages.documents.forEach { batch.delete(it.reference) }
                        batch.delete(db.document(path))
                        batch.commit().addOnSuccessListener {
                            deletedItemIds = deletedItemIds + item.id
                            items = items.filterNot { it.id == item.id }
                            readIds = readIds - item.id
                            prefs.edit().putStringSet("read_ids", readIds).apply()
                            deletingId = ""
                        }.addOnFailureListener { error ->
                            loadError = error.localizedMessage ?: "Could not delete this conversation."
                            deletingId = ""
                        }
                    }.addOnFailureListener { error ->
                        loadError = error.localizedMessage ?: "Could not load conversation messages."
                        deletingId = ""
                    }
            } else {
                db.document(path).delete().addOnSuccessListener {
                    deletedItemIds = deletedItemIds + item.id
                    items = items.filterNot { it.id == item.id }
                    readIds = readIds - item.id
                    prefs.edit().putStringSet("read_ids", readIds).apply()
                    deletingId = ""
                }.addOnFailureListener { error ->
                    loadError = error.localizedMessage ?: "Could not delete this notification."
                    deletingId = ""
                }
            }
        }
    }

    val visibleItems = items.filter { item ->
        when (filter) {
            "Unread" -> item.id !in readIds
            "Alerts" -> item.type == "Alert"
            // Admin direct messages, broadcasts and support replies are messages too;
            // keep them out of the parking-alert filter.
            "Messages" -> item.type == "Message" || item.type == "Admin"
            else -> true
        }
    }
    val unreadCount = items.count { it.id !in readIds }
    val alertCount = items.count { it.type == "Alert" }
    val messageCount = items.count { it.type == "Message" || it.type == "Admin" }
    LaunchedEffect(unreadCount) { onUnreadCountChanged(unreadCount) }
    Column(
        Modifier.fillMaxSize().background(ink).padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("PARKMATE UPDATES", color = accent, fontSize = 10.sp, letterSpacing = 1.7.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Notification Center", color = PrimaryText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Surface(color = accent.copy(alpha = 0.16f), shape = RoundedCornerShape(18.dp)) {
                    Text("$unreadCount unread", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
            Text("Visitor chats, parking alerts and administrator updates in one place.", color = muted, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf(
                "All" to items.size,
                "Unread" to unreadCount,
                "Alerts" to alertCount,
                "Messages" to messageCount
            ).forEach { (option, count) ->
                FilterChip(
                    selected = filter == option,
                    onClick = { filter = option },
                    label = { Text("$option · $count", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accent, selectedLabelColor = ink, labelColor = PrimaryText)
                )
            }
        }
        if (unreadCount > 0) {
            TextButton(
                onClick = {
                    val now = System.currentTimeMillis()
                    val updated = readIds + items.map { it.id }
                    readIds = updated
                    prefs.edit().putStringSet("read_ids", updated).apply()
                    items.forEach { item ->
                        when {
                            item.id.startsWith("direct:") && !item.documentPath.isNullOrBlank() ->
                                db.document(item.documentPath!!).update(mapOf("read" to true, "readAt" to now))
                                    .addOnFailureListener { error -> loadError = error.localizedMessage ?: "Could not sync message read status." }
                            item.id.startsWith("broadcast:") && !item.documentPath.isNullOrBlank() && !user?.uid.isNullOrBlank() ->
                                db.document(item.documentPath!!).collection("receipts").document(user!!.uid!!)
                                    .set(mapOf("read" to true, "readAt" to now))
                                    .addOnFailureListener { error -> loadError = error.localizedMessage ?: "Could not sync announcement read status." }
                        }
                    }
                },
                modifier = Modifier.align(Alignment.End)
            ) {
                Icon(Icons.Default.MarkEmailRead, contentDescription = null, tint = accent)
                Spacer(Modifier.width(5.dp))
                Text("Mark all as read", color = accent)
            }
        }
        when {
            user == null -> Card(colors = CardDefaults.cardColors(containerColor = panel)) {
                Text("Sign in to view your notifications.", color = PrimaryText, modifier = Modifier.padding(16.dp))
            }
            loading -> Card(colors = CardDefaults.cardColors(containerColor = panel)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Loading your updates…", color = muted, fontSize = 12.sp)
                }
            }
            visibleItems.isEmpty() -> Card(colors = CardDefaults.cardColors(containerColor = panel)) {
                Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Notifications, contentDescription = null, tint = accent, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(if (filter == "Unread") "You're all caught up." else "No notifications yet.", color = PrimaryText, fontWeight = FontWeight.Bold)
                    Text("New visitor messages and parking alerts will appear here.", color = muted, fontSize = 12.sp)
                }
            }
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(visibleItems, key = { it.id }) { item ->
                    val isRead = item.id in readIds
                    Card(
                        onClick = {
                            val updated = readIds + item.id
                            readIds = updated
                            prefs.edit().putStringSet("read_ids", updated).apply()
                            if (item.id.startsWith("direct:") && !item.documentPath.isNullOrBlank()) {
                                db.document(item.documentPath!!).update(mapOf("read" to true, "readAt" to System.currentTimeMillis()))
                                    .addOnFailureListener { error -> loadError = error.localizedMessage ?: "Could not mark the message as read." }
                            } else if (item.id.startsWith("broadcast:") && user?.uid != null) {
                                val broadcastId = item.id.removePrefix("broadcast:")
                                db.collection("adminBroadcasts").document(broadcastId)
                                    .collection("receipts").document(user.uid!!)
                                    .set(mapOf("read" to true, "readAt" to System.currentTimeMillis()))
                                    .addOnFailureListener { error -> loadError = error.localizedMessage ?: "Could not mark the announcement as read." }
                            }
                            val opensConversation = item.type == "Message" || item.documentPath?.startsWith("adminConversations/") == true
                            if (item.destination == 5 && opensConversation) onOpenChat(item.conversationId)
                            else if (item.destination == 4) onOpenAlerts()
                        },
                        colors = CardDefaults.cardColors(containerColor = panel),
                        shape = RoundedCornerShape(20.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isRead) accent.copy(alpha = 0.12f) else accent.copy(alpha = 0.45f))
                    ) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.Top) {
                            Icon(
                                when (item.type) {
                                    "Message" -> Icons.Default.Chat
                                    "Admin" -> Icons.Default.Security
                                    else -> Icons.Default.Notifications
                                },
                                contentDescription = null,
                                tint = if (item.type == "Alert" && item.title.contains("Urgent")) Color(0xFFFF8A8A) else accent,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.title, color = PrimaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                    if (!isRead) Surface(color = accent, shape = RoundedCornerShape(20.dp)) {
                                        Text("NEW", color = ink, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                    }
                                }
                                Text(item.registration, color = accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                Text(item.body, color = Color(0xFFEAF0F8), fontSize = 12.sp, maxLines = 3)
                                Text(
                                    if (item.createdAt > 0L) SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(item.createdAt)) else "Time unavailable",
                                    color = muted,
                                    fontSize = 10.sp
                                )
                                Text("Tap to open", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                if (item.type == "Alert" || (item.type == "Admin" && isAdmin)) {
                                    TextButton(onClick = { deleteItem(item) }, enabled = deletingId != item.id) {
                                        Text(if (deletingId == item.id) "Deleting…" else if (item.type == "Admin") "Delete support conversation" else "Delete notification", color = Color(0xFFFF9A9A), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (loadError.isNotBlank()) Text(loadError, color = Color(0xFFFFA5A5), fontSize = 11.sp)
    }
}
