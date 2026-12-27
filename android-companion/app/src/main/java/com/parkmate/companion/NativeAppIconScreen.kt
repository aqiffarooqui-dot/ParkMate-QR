package com.parkmate.companion

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.android.gms.tasks.Tasks

private data class ParkMateIconOption(val title: String, val alias: String, val premium: Boolean, val tint: Color)

@Composable
internal fun NativeAppIconScreen(db: FirebaseFirestore, uid: String, ink: Color, panel: Color, accent: Color, muted: Color) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("parkmate_preferences", Context.MODE_PRIVATE) }
    var selected by remember { mutableStateOf(prefs.getString("launcher_icon", "default") ?: "default") }
    var entitled by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var accessVerified by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(uid) {
        val requests = listOf(
            db.collection("subscriptions").document(uid).get(),
            db.collection("appConfig").document("featureFlags").get(),
            db.collection("userFeatureAccess").document(uid).get()
        )
        Tasks.whenAllSuccess<com.google.firebase.firestore.DocumentSnapshot>(requests)
            .addOnSuccessListener { docs ->
                @Suppress("UNCHECKED_CAST")
                val flags = docs[1].get("flags") as? Map<String, Any> ?: emptyMap()
                @Suppress("UNCHECKED_CAST")
                val overrides = docs[2].get("overrides") as? Map<String, Any> ?: emptyMap()
                entitled = nativeHasPremiumFeature("appIcons", docs[0], flags, overrides)
                accessVerified = true
                loaded = true
            }
            .addOnFailureListener { loaded = true; message = "Could not verify your membership. Please try again." }
    }
    val options = listOf(
        ParkMateIconOption("Default", "default", false, accent),
        ParkMateIconOption("Royal Gold", "royal", true, Color(0xFFF5C96A)),
        ParkMateIconOption("Neon Drive", "neon", true, Color(0xFF37E7FF)),
        ParkMateIconOption("Ocean Blue", "ocean", true, Color(0xFF4E9DFF)),
        ParkMateIconOption("Emerald Pro", "emerald", true, Color(0xFF55D6A0)),
        ParkMateIconOption("Carbon Luxe", "carbon", true, Color(0xFFB9C4D3))
    )
    val aliases = mapOf(
        "default" to "com.parkmate.companion.LauncherDefault",
        "royal" to "com.parkmate.companion.LauncherRoyal",
        "neon" to "com.parkmate.companion.LauncherNeon",
        "ocean" to "com.parkmate.companion.LauncherOcean",
        "emerald" to "com.parkmate.companion.LauncherEmerald",
        "carbon" to "com.parkmate.companion.LauncherCarbon"
    )
    LaunchedEffect(accessVerified, entitled, selected) {
        if (accessVerified && !entitled && selected != "default") {
            val defaultAlias = aliases.getValue("default")
            aliases.values.forEach { className ->
                context.packageManager.setComponentEnabledSetting(
                    ComponentName(context.packageName, className),
                    if (className == defaultAlias) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
            selected = "default"
            prefs.edit().putString("launcher_icon", "default").apply()
            message = "Your Pro access has ended. ParkMate has switched back to the default icon."
        }
    }
    Column(Modifier.fillMaxSize().background(ink).verticalScroll(rememberScrollState()).imePadding().padding(18.dp).padding(bottom = 52.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("APP ICON STUDIO", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
        Text("Make ParkMate yours", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
        Text("Choose a launcher icon. Android may take a few seconds to refresh the home-screen icon.", color = muted, fontSize = 12.sp)
        if (!loaded) LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent)
        options.forEach { option ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = panel),
                onClick = {
                    if (option.premium && !entitled) {
                        message = "Premium App Icons are available with an active Pro membership."
                    } else {
                        val chosen = aliases.getValue(option.alias)
                        aliases.values.forEach { className ->
                            context.packageManager.setComponentEnabledSetting(
                                ComponentName(context.packageName, className),
                                if (className == chosen) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                                PackageManager.DONT_KILL_APP
                            )
                        }
                        selected = option.alias
                        prefs.edit().putString("launcher_icon", selected).apply()
                        message = "Icon updated. If it does not refresh immediately, wait a moment or return to the home screen."
                    }
                }
            ) {
                Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(Modifier.size(42.dp), shape = RoundedCornerShape(13.dp), color = option.tint) {
                        Box(contentAlignment = Alignment.Center) { Text("P", color = Color(0xFF101722), fontSize = 22.sp, fontWeight = FontWeight.Black) }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(option.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(if (option.premium) "PRO • PREMIUM ICON" else "Included", color = muted, fontSize = 10.sp)
                    }
                    when {
                        selected == option.alias -> Text("ACTIVE", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        option.premium && loaded && !entitled -> Text("LOCKED", color = muted, fontSize = 10.sp)
                        else -> Text("SELECT", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (message.isNotBlank()) Text(message, color = accent, fontSize = 11.sp)
    }
}
