package com.parkmate.companion

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File

@Composable
fun NativeCareAttachment(uid: String, vehicleId: String, documentId: String) {
    val context = LocalContext.current
    val prefs = remember(uid) { context.getSharedPreferences("parkmate_care_attachments", android.content.Context.MODE_PRIVATE) }
    val key = "file:${uid}:${vehicleId}:${documentId}"
    var savedName by remember(key) { mutableStateOf(prefs.getString(key, null)) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                require(mime == "application/pdf" || mime.startsWith("image/")) { "Choose a PDF or image file." }
                val extension = when (mime) {
                    "application/pdf" -> "pdf"
                    "image/jpeg" -> "jpg"
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    else -> "img"
                }
                val directory = File(context.filesDir, "vehicle-care/${uid.filter { it.isLetterOrDigit() || it == '-' }}/${vehicleId.filter { it.isLetterOrDigit() || it == '-' }}")
                require(directory.mkdirs() || directory.isDirectory) { "Could not create private document folder." }
                val target = File(directory, "${documentId.filter { it.isLetterOrDigit() || it == '-' }}.$extension")
                context.contentResolver.openInputStream(uri).use { input ->
                    requireNotNull(input) { "Could not read selected file." }
                    target.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= MAX_BYTES) { "File must be 15 MB or smaller." }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                prefs.edit().putString(key, target.absolutePath).apply()
                savedName = target.name
                Toast.makeText(context, "Document saved privately on this phone.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, it.message ?: "Could not attach file.", Toast.LENGTH_LONG).show()
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = { picker.launch(arrayOf("application/pdf", "image/*")) }) {
            Text(if (savedName == null) "Attach" else "Replace")
        }
        if (savedName != null) {
            OutlinedButton(onClick = {
                val path = prefs.getString(key, null)
                val file = path?.let(::File)
                if (file == null || !file.exists()) {
                    Toast.makeText(context, "Attachment is missing. Please attach it again.", Toast.LENGTH_SHORT).show()
                } else {
                    runCatching {
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        val mime = if (file.extension.equals("pdf", true)) "application/pdf" else "image/*"
                        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(view)
                    }.onFailure {
                        val message = if (it is ActivityNotFoundException) "No PDF or image viewer is installed." else "Could not open attachment."
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    }
                }
            }) { Text("View") }
            OutlinedButton(onClick = {
                prefs.getString(key, null)?.let(::File)?.delete()
                prefs.edit().remove(key).apply()
                savedName = null
            }) { Text("Remove") }
        }
    }
}

private const val MAX_BYTES = 15L * 1024L * 1024L
