package com.parkmate.companion

import android.content.Context
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private data class GuardianVehicle(val id: String, val name: String, val registration: String)
private data class GuardianDocument(val id: String, val type: String, val expiry: String, val createdAt: Long)
private data class GuardianService(val id: String, val date: String, val odometer: Long, val details: String, val nextDate: String, val nextOdometer: Long)

@Composable
fun NativeAIGuardianScreen(uid: String, ink: Color, panel: Color, accent: Color, muted: Color) {
    val context = LocalContext.current
    val db = remember { FirebaseFirestore.getInstance() }
    val llmController = remember { LocalLlmController(context) }
    val llmState by llmController.state.collectAsState()
    DisposableEffect(llmController) {
        llmController.refresh()
        onDispose { llmController.close() }
    }
    var vehicles by remember { mutableStateOf<List<GuardianVehicle>>(emptyList()) }
    var selected by remember { mutableStateOf<GuardianVehicle?>(null) }
    var documents by remember { mutableStateOf<List<GuardianDocument>>(emptyList()) }
    var services by remember { mutableStateOf<List<GuardianService>>(emptyList()) }
    var aiQuestion by remember { mutableStateOf("") }
    var lookupQuestion by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("I work locally with your saved ParkMate vehicle records. Ask about RC, insurance, PUC, service history or maintenance reminders.") }
    var status by remember { mutableStateOf("Local mode · No cloud AI requests") }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var photoBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        photoUri = uri
        photoBitmap = uri?.let { runCatching { context.contentResolver.openInputStream(it)?.use(BitmapFactory::decodeStream) }.getOrNull() }
        status = if (uri == null) "Photo selection cancelled." else "Photo loaded locally. No upload or automatic damage diagnosis."
    }

    DisposableEffect(uid) {
        var listener: ListenerRegistration? = null
        if (uid.isNotBlank()) {
            listener = db.collection("users").document(uid).collection("vehicles")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) { status = "Could not load vehicles. Check connection and permissions."; return@addSnapshotListener }
                    vehicles = snapshot?.documents?.map { doc ->
                        GuardianVehicle(doc.id, doc.getString("displayName")?.takeIf { it.isNotBlank() }
                            ?: doc.getString("makeModel") ?: "Vehicle",
                            doc.getString("registration") ?: "")
                    } ?: emptyList()
                    if (selected == null || vehicles.none { it.id == selected?.id }) selected = vehicles.firstOrNull()
                }
        }
        onDispose { listener?.remove() }
    }

    DisposableEffect(uid, selected?.id) {
        var docsListener: ListenerRegistration? = null
        var serviceListener: ListenerRegistration? = null
        val vehicleId = selected?.id
        if (!uid.isBlank() && !vehicleId.isNullOrBlank()) {
            val base = db.collection("users").document(uid).collection("vehicles").document(vehicleId)
            docsListener = base.collection("careDocuments").addSnapshotListener { snap, _ ->
                documents = snap?.documents?.map { d ->
                    GuardianDocument(d.id, d.getString("type") ?: "Document",
                        d.getString("expiryDate") ?: "", d.getLong("createdAt") ?: 0L)
                }?.filter { it.expiry.isNotBlank() }?.sortedBy { it.expiry } ?: emptyList()
            }
            serviceListener = base.collection("serviceRecords").addSnapshotListener { snap, _ ->
                services = snap?.documents?.map { d ->
                    GuardianService(d.id, d.getString("date") ?: "", d.getLong("odometer") ?: 0L,
                        d.getString("details") ?: "Service entry", d.getString("nextDate") ?: "",
                        d.getLong("nextOdometer") ?: 0L)
                }?.filter { it.date.isNotBlank() }?.sortedByDescending { it.date } ?: emptyList()
            }
        } else { documents = emptyList(); services = emptyList() }
        onDispose { docsListener?.remove(); serviceListener?.remove() }
    }

    DisposableEffect(Unit) {
        val engine = TextToSpeech(context) { result ->
            if (result == TextToSpeech.SUCCESS) tts?.language = Locale("en", "IN")
        }
        tts = engine
        onDispose { engine.stop(); engine.shutdown(); tts = null }
    }

    fun localAnswer(raw: String): String {
        val q = raw.lowercase(Locale.ROOT)
        val matchingDoc = when {
            q.contains("insurance") || q.contains("policy") || q.contains("बीमा") -> documents.firstOrNull { it.type.contains("insurance", true) }
            q.contains("puc") || q.contains("pollution") || q.contains("प्रदूषण") -> documents.firstOrNull { it.type.contains("puc", true) || it.type.contains("pollution", true) }
            q.contains("rc") || q.contains("registration") || q.contains("आरसी") -> documents.firstOrNull { it.type.contains("rc", true) }
            else -> null
        }
        if (matchingDoc != null) return "${matchingDoc.type} saved expiry: ${matchingDoc.expiry}. Please verify validity with the issuing authority."
        if (q.contains("insurance") || q.contains("policy") || q.contains("puc") || q.contains("pollution") || q.contains("rc") || q.contains("registration") || q.contains("बीमा") || q.contains("प्रदूषण") || q.contains("आरसी")) {
            return "That document's expiry date is not saved in ParkMate yet. Add it in Vehicle Care to receive reminders."
        }
        if (q.contains("service") || q.contains("maintenance") || q.contains("oil") || q.contains("सर्विस") || q.contains("मेंटेनेंस")) {
            val latest = services.firstOrNull() ?: return "No service history is saved for this vehicle. Add a service record in Vehicle Care."
            return "Latest saved service: ${latest.date}, ${latest.details}, odometer ${latest.odometer} km. Follow your owner's manual for the next service interval."
        }
        if (q.contains("document") || q.contains("expiry") || q.contains("expire") || q.contains("due") || q.contains("कागज़") || q.contains("एक्सपायरी")) {
            return if (documents.isEmpty()) "No document expiry dates are saved yet. Add RC, Insurance and PUC in Vehicle Care."
            else documents.joinToString("\n") { "${it.type}: ${it.expiry}" } + "\nPlease verify each date with the issuing authority."
        }
        if (q.contains("vehicle") || q.contains("car") || q.contains("गाड़ी") || q.contains("कार")) {
            return selected?.let { "Selected vehicle: ${it.name}, registration ${it.registration}. I can read saved ParkMate records, but I cannot access live car sensors." } ?: "Add a vehicle first."
        }
        return "I can answer locally from saved RC, Insurance, PUC and service records. Try asking: insurance expiry, PUC expiry, RC details, last service, or show documents. I do not provide live diagnostics or manufacturer-specific advice."
    }

    val latest = services.firstOrNull()
    val trend = remember(services) {
        val ordered = services.filter { it.odometer > 0 && it.date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }.sortedBy { it.date }
        if (ordered.size < 2) null else {
            val first = ordered.first(); val last = ordered.last()
            val days = runCatching { (SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(last.date)!!.time - SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(first.date)!!.time) / 86400000.0 }.getOrNull()
            if (days == null || days < 14 || ordered.zipWithNext().any { it.second.odometer <= it.first.odometer }) null
            else {
                val kmPerDay = (last.odometer - first.odometer) / days
                if (kmPerDay <= 0 || last.nextOdometer <= last.odometer) null
                else ceil((last.nextOdometer - last.odometer) / kmPerDay).toLong()
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(ink).verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("PARKMATE INTELLIGENCE", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            Text("AI Vehicle Guardian", color = PrimaryText, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text("Private local assistant · no Gemini API · no cloud AI calls", color = muted, fontSize = 12.sp)
        }
        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ACTIVE VEHICLE", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                if (vehicles.isEmpty()) Text("No vehicle found. Add one in Garage first.", color = PrimaryText)
                else vehicles.forEach { vehicle ->
                    OutlinedButton(onClick = { selected = vehicle }, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (selected?.id == vehicle.id) accent else PrimaryText)) {
                        Text((if (selected?.id == vehicle.id) "✓ " else "") + vehicle.name + " · " + vehicle.registration)
                    }
                }
                Text("${documents.size} document(s) · ${services.size} service record(s)", color = muted, fontSize = 12.sp)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ON-DEVICE AI COPILOT", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Optional Qwen3 0.6B · Apache-2.0 · runs locally after download", color = muted, fontSize = 11.sp)
                if (!llmState.modelReady) {
                    if (llmState.downloading) {
                        LinearProgressIndicator(progress = llmState.progress, modifier = Modifier.fillMaxWidth())
                        Text("Downloading model: ${(llmState.progress * 100).toInt()}%", color = accent, fontSize = 12.sp)
                    } else {
                        Button(onClick = { llmController.downloadModel() }) { Text("Download offline AI · 614 MB (Wi-Fi only)") }
                    }
                } else {
                    Button(onClick = { llmController.load() }, enabled = !llmState.loading && !llmState.ready) {
                        Text(if (llmState.loading) "Loading model…" else if (llmState.ready) "Offline AI loaded" else "Load offline AI")
                    }
                }
                Text(llmState.status, color = muted, fontSize = 11.sp)
                if (llmState.ready) {
                    OutlinedTextField(aiQuestion, { aiQuestion = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Ask the on-device AI in Hindi or English") })
                    Button(
                        onClick = {
                            val prompt = aiQuestion.trim()
                            val contextText = buildString {
                                append("Selected vehicle: ${selected?.name ?: "None"}; registration: ${selected?.registration ?: "not saved"}.")
                                append("\\nSaved documents: ")
                                append(if (documents.isEmpty()) "none" else documents.joinToString("; ") { "${it.type} expiry ${it.expiry}" })
                                append("\\nSaved service history: ")
                                append(if (services.isEmpty()) "none" else services.take(12).joinToString("; ") { "${it.date}: ${it.details}, odometer ${it.odometer} km, next service date ${it.nextDate}, next target ${it.nextOdometer} km" })
                                append("\\nUse these records only; they may be incomplete or outdated.")
                            }
                            llmController.send(prompt, contextText)
                            aiQuestion = ""
                        },
                        enabled = aiQuestion.isNotBlank() && !llmState.busy
                    ) { Text(if (llmState.busy) "Thinking on device…" else "Ask offline AI") }
                    if (llmState.reply.isNotBlank()) Text(llmState.reply, color = PrimaryText, fontSize = 13.sp)
                    TextButton(onClick = { tts?.speak(llmState.reply, TextToSpeech.QUEUE_FLUSH, null, "parkmate-offline-answer") }, enabled = llmState.reply.isNotBlank()) {
                        Text("Read AI answer aloud", color = accent)
                    }
                }
                llmState.error?.let { Text(it, color = Color(0xFFFF9A9A), fontSize = 11.sp) }
                Divider(color = PrimaryText.copy(alpha = 0.10f))
                Text("Quick local lookup (no model required)", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(lookupQuestion, { lookupQuestion = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Insurance / PUC / RC / service") })
                Button(onClick = { if (lookupQuestion.isNotBlank()) { answer = localAnswer(lookupQuestion); lookupQuestion = ""; status = "Answered on this device." } }, enabled = selected != null && lookupQuestion.isNotBlank()) { Text("Ask using saved records") }
                Text(answer, color = PrimaryText, fontSize = 13.sp)
                Text("The model download is optional. Prompts and vehicle records are processed on this phone after the model is installed; no Gemini or cloud AI inference is used.", color = muted, fontSize = 10.sp)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PREDICTIVE MAINTENANCE", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (latest == null) Text("Add dated odometer readings and next-service targets in Vehicle Care.", color = muted)
                else {
                    Text("Latest service: ${latest.date} · ${latest.odometer} km", color = PrimaryText)
                    Text("Entry: ${latest.details}", color = muted, fontSize = 12.sp)
                    if (latest.nextDate.isNotBlank()) Text("Saved next-service date: ${latest.nextDate}", color = PrimaryText, fontSize = 12.sp)
                    if (trend != null) Text("Based on saved usage trend: approx. ${trend} day(s) to your saved odometer target.", color = accent, fontSize = 12.sp)
                    else Text("No reliable mileage forecast yet. Need at least two increasing readings spanning 14 days and a saved next-odometer target.", color = muted, fontSize = 11.sp)
                }
                Text("Estimate only; verify maintenance intervals in your owner's manual.", color = muted, fontSize = 10.sp)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("VEHICLE LIFE TIMELINE", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                (documents.map { "${it.expiry} · ${it.type} document saved" } + services.map { "${it.date} · ${it.details} · ${it.odometer} km" })
                    .sortedDescending().forEach { Text("• $it", color = PrimaryText, fontSize = 12.sp) }
                if (documents.isEmpty() && services.isEmpty()) Text("Your saved service and document milestones will appear here.", color = muted, fontSize = 12.sp)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("DAMAGE PHOTO REVIEW", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Choose photo for private review") }
                photoBitmap?.let { Image(it.asImageBitmap(), contentDescription = "Local vehicle photo preview", modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) }
                Text("Local checklist only: inspect the panel under good light, compare both sides, check panel gaps, lamps, glass, tyres and any fluid leak. No AI damage classification is installed; this screen does not diagnose structural or safety damage.", color = muted, fontSize = 11.sp)
                if (photoUri != null) Text("Photo remains in this screen; it is not uploaded to ParkMate or an AI provider.", color = accent, fontSize = 10.sp)
            }
        }
        Text(status, color = muted, fontSize = 10.sp)
    }
}
