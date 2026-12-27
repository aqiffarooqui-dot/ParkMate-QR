package com.parkmate.companion

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun NativeRoadSafetyScreen() {
    val context = LocalContext.current
    val roadInk = Color(0xFF080F1D)
    val roadPanel = Color(0xB31A2B48)
    val roadPanelSoft = Color(0xCC263D60)
    val roadLime = Color(0xFFC7F36B)
    val roadMint = Color(0xFF62DFFF)
    val roadMuted = Color(0xFF9BAABD)
    var section by remember { mutableStateOf("Overview") }
    var distance by remember { mutableStateOf("100") }
    var fuel by remember { mutableStateOf("8") }
    var price by remember { mutableStateOf("100") }
    var quizIndex by remember { mutableIntStateOf(0) }
    var answer by remember { mutableIntStateOf(-1) }
    var score by remember { mutableIntStateOf(0) }
    var quizComplete by remember { mutableStateOf(false) }
    val checked = remember { mutableStateListOf<Int>() }
    val sections = listOf("Overview", "Rules", "Signs", "Quiz", "Checklist", "Tools", "Emergency")
    val rules = listOf(
        "Helmet & seat belt" to "Wear a properly fastened certified helmet on two-wheelers. Driver and passengers should use seat belts wherever fitted.",
        "Speed limits" to "Follow the limit posted for the road and vehicle class. Limits vary by road, location and vehicle type.",
        "Signals & stop lines" to "Stop before the stop line on red. Do not block pedestrian crossings or junctions.",
        "Lane discipline" to "Signal before changing lanes or turning, check mirrors and blind spots, and avoid weaving.",
        "Overtaking" to "Overtake only where permitted and visibility is clear. Never overtake near bends, junctions or crossings.",
        "Mobile phones" to "Do not hold or operate a phone while driving. Pull over safely before using it.",
        "Drink / drug driving" to "Never drive after consuming alcohol or impairing substances. Arrange a sober driver.",
        "Pedestrians & emergency vehicles" to "Slow down near crossings and give way safely to emergency vehicles."
    )
    val signs = listOf(
        "🛑 STOP" to "Come to a complete stop, check all directions, then proceed when safe.",
        "⛔ NO ENTRY" to "Do not enter from this direction.",
        "🚫 NO PARKING" to "Parking is prohibited where this sign applies.",
        "↪️ NO U-TURN" to "U-turns are not permitted at this location.",
        "⚠️ CAUTION" to "Slow down and watch for the specific hazard.",
        "🚸 SCHOOL / CHILDREN" to "Reduce speed and be prepared to stop for children crossing.",
        "🚶 PEDESTRIAN CROSSING" to "Slow down and give pedestrians the right of way.",
        "🏥 HOSPITAL" to "Hospital nearby; avoid unnecessary horn use and drive carefully."
    )
    val checklist = listOf(
        "Tyres have no visible damage and appear properly inflated",
        "Brakes, indicators, headlamps and tail lamps work",
        "Mirrors, windscreen and number plate are clear",
        "Helmet or seat belt is ready for every occupant",
        "Fuel or battery range is sufficient for the trip",
        "Driving licence, RC, insurance and PUC are valid",
        "Navigation is set before moving"
    )
    val questions = listOf(
        Triple("What should you do when the signal is red?", listOf("Speed up", "Stop before the stop line", "Stop on the crossing"), 1),
        Triple("When should you use a handheld phone while driving?", listOf("At low speed", "In slow traffic", "After safely parking"), 2),
        Triple("An ambulance approaches with its siren on. You should:", listOf("Race ahead", "Give way safely", "Follow closely"), 1),
        Triple("Before changing lanes, you should:", listOf("Signal and check mirrors/blind spot", "Only sound the horn", "Move immediately"), 0),
        Triple("After consuming alcohol, you should:", listOf("Drive slowly", "Wait 15 minutes", "Not drive; arrange a sober ride"), 2)
    )
    val mileage = (distance.toDoubleOrNull() ?: 0.0) / (fuel.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0)
    val cost = (fuel.toDoubleOrNull() ?: 0.0) * (price.toDoubleOrNull() ?: 0.0)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp).padding(bottom=52.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = roadPanel),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("PARKMATE · SMART MOBILITY", color = roadMint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Text("Road Safety & Driving Hub", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Traffic learning, safer driving checklists and trip tools.", color = roadMuted, fontSize = 13.sp)
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            sections.forEach { item ->
                Surface(
                    onClick = { section = item },
                    shape = RoundedCornerShape(50),
                    color = if (section == item) roadLime else roadPanelSoft,
                    contentColor = if (section == item) roadInk else Color.White
                ) { Text(item, Modifier.padding(horizontal = 14.dp, vertical = 9.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        when (section) {
            "Overview" -> {
                SafetyCard(roadPanel) {
                    Text("🛡️ Every trip starts with safety", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Review the checklist, learn road signs and stay alert. Always follow posted signs and instructions from authorities.", color = roadMuted, fontSize = 13.sp)
                    Button(onClick = { section = "Checklist" }) { Text("Start pre-drive check") }
                }
                listOf(
                    Triple("🚦 Traffic rules", "Learn common road-safety practices.", "Rules"),
                    Triple("🪧 Road signs", "Understand common sign meanings.", "Signs"),
                    Triple("🎯 Driving quiz", "Test your traffic knowledge.", "Quiz"),
                    Triple("⛽ Trip tools", "Calculate mileage and fuel cost.", "Tools"),
                    Triple("🆘 Emergency guide", "Review safe steps after a road incident.", "Emergency")
                ).forEach { item ->
                    SafetyCard(roadPanel) {
                        Text(item.first, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(item.second, color = roadMuted, fontSize = 12.sp)
                        TextButton(onClick = { section = item.third }) { Text("Open ${item.third} →") }
                    }
                }
            }
            "Rules" -> SafetyCard(roadPanel) {
                Text("Indian road-safety basics", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                rules.forEachIndexed { index, rule ->
                    var expanded by remember { mutableStateOf(index == 0) }
                    Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 9.dp)) {
                        Text("${index + 1}. ${rule.first}    ${if (expanded) "−" else "+"}", color = Color.White, fontWeight = FontWeight.SemiBold)
                        if (expanded) Text(rule.second, color = roadMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 7.dp))
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                }
            }
            "Signs" -> SafetyCard(roadPanel) {
                Text("Common road signs", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                signs.forEach { sign ->
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(sign.first, color = roadLime, fontWeight = FontWeight.Bold)
                        Text(sign.second, color = roadMuted, fontSize = 13.sp)
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                }
                Text("Symbols are learning aids, not exact reproductions of official Indian road-sign artwork.", color = roadMuted, fontSize = 11.sp)
            }
            "Quiz" -> SafetyCard(roadPanel) {
                if (quizComplete) {
                    Text("QUIZ COMPLETE", color = roadMint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Your score: $score / ${questions.size}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (score == questions.size) "Excellent work. Keep following safe driving practices."
                        else "Review the rules and signs, then try again.",
                        color = roadMuted,
                        fontSize = 13.sp
                    )
                    Button(onClick = {
                        quizIndex = 0
                        answer = -1
                        score = 0
                        quizComplete = false
                    }) { Text("Restart quiz") }
                } else {
                    val q = questions[quizIndex]
                    Text("KNOWLEDGE CHECK · ${quizIndex + 1} / ${questions.size}", color = roadMint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(q.first, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    q.second.forEachIndexed { index, option ->
                        OutlinedButton(
                            onClick = { if (answer == -1) { answer = index; if (index == q.third) score++ } },
                            enabled = answer == -1,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(option) }
                    }
                    if (answer != -1) {
                        Text(if (answer == q.third) "Correct — well done!" else "Not quite. Review the safe action.", color = roadLime, fontWeight = FontWeight.Bold)
                        TextButton(onClick = {
                            if (quizIndex == questions.lastIndex) quizComplete = true else quizIndex++
                            answer = -1
                        }) { Text(if (quizIndex == questions.lastIndex) "View final score" else "Next question") }
                    }
                    Text("Score: $score", color = roadMuted, fontSize = 12.sp)
                }
            }
            "Checklist" -> SafetyCard(roadPanel) {
                Text("Pre-drive safety check", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("${checked.size} / ${checklist.size} completed", color = roadMint, fontSize = 12.sp)
                checklist.forEachIndexed { index, item ->
                    Row(
                        Modifier.fillMaxWidth().clickable { if (checked.contains(index)) checked.remove(index) else checked.add(index) }.padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (checked.contains(index)) "☑" else "□", color = roadLime, fontSize = 20.sp)
                        Spacer(Modifier.width(10.dp))
                        Text(item, color = if (checked.contains(index)) roadMuted else Color.White, fontSize = 13.sp)
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                }
                TextButton(onClick = { checked.clear() }) { Text("Reset checklist") }
            }
            "Tools" -> SafetyCard(roadPanel) {
                Text("Trip & mileage calculator", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(distance, { distance = it }, label = { Text("Distance (km)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(fuel, { fuel = it }, label = { Text("Fuel used (litres)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Text("Estimated mileage: ${if (mileage.isFinite() && mileage > 0) String.format(Locale.getDefault(), "%.1f km/L", mileage) else "—"}", color = roadLime, fontWeight = FontWeight.Bold)
                OutlinedTextField(price, { price = it }, label = { Text("Fuel price (₹ / litre)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Text("Estimated fuel cost: ₹${String.format(Locale.getDefault(), "%.2f", cost)}", color = roadLime, fontWeight = FontWeight.Bold)
                Text("Estimates only; actual mileage and fuel cost vary with conditions and current prices.", color = roadMuted, fontSize = 11.sp)
            }
            "Emergency" -> SafetyCard(roadPanel) {
                Text("Road incident: immediate safe steps", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                listOf(
                    "Stop in a safe place if possible. Switch on hazard lights and stay away from moving traffic if safe.",
                    "Call 112 in India for emergency assistance if anyone is injured or in immediate danger.",
                    "Do not move a seriously injured person unless there is immediate danger.",
                    "Share your location, number of people affected and visible hazards with responders.",
                    "Do not stand in the roadway to take photos. Document the scene only when safe and lawful.",
                    "Follow instructions from emergency responders and local authorities."
                ).forEachIndexed { index, step -> Text("${index + 1}. $step", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(vertical = 5.dp)) }
                Button(onClick = {
                    try { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) }
                    catch (_: ActivityNotFoundException) { }
                }) { Text("Call 112 · India emergency") }
                Text("This guide does not replace emergency responders or medical care.", color = roadMuted, fontSize = 11.sp)
            }
        }
        Text("Educational information only. Rules, fines and speed limits vary by state, road and vehicle class. Follow current official signs and authority instructions.", color = roadMuted, fontSize = 10.sp, modifier = Modifier.padding(bottom = 18.dp))
    }
}

@Composable
private fun SafetyCard(panelColor: Color, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = panelColor)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
    }
}
