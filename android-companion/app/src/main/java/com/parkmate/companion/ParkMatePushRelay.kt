package com.parkmate.companion

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Best-effort event push fast path; scheduled GitHub polling remains the fallback. */
fun dispatchParkMateEvent(kind: String, documentPath: String) {
    val endpoint = BuildConfig.PARKMATE_EVENT_RELAY_URL
    if (endpoint.isBlank()) return
    val user = FirebaseAuth.getInstance().currentUser ?: return
    user.getIdToken(false).addOnSuccessListener { result ->
        val idToken = result.token ?: return@addOnSuccessListener
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8000
                    readTimeout = 8000
                    doOutput = true
                    setRequestProperty("Content-Type", "text/plain;charset=utf-8")
                }
                val body = JSONObject().put("kind", kind).put("path", documentPath).put("idToken", idToken).toString()
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                if (status !in 200..299) Log.w("ParkMatePushRelay", "Relay returned HTTP $status")
            } catch (error: Exception) {
                Log.w("ParkMatePushRelay", "Fast relay unavailable; scheduled fallback remains active.", error)
            } finally {
                connection?.disconnect()
            }
        }.start()
    }.addOnFailureListener { error ->
        Log.w("ParkMatePushRelay", "Could not obtain Firebase ID token for relay.", error)
    }
}
