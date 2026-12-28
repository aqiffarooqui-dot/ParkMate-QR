package com.parkmate.companion

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class LocalLlmState(
    val modelReady: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val loading: Boolean = false,
    val ready: Boolean = false,
    val busy: Boolean = false,
    val reply: String = "",
    val status: String = "Optional on-device model · not downloaded",
    val error: String? = null
)

/**
 * Owns one LiteRT-LM Engine and Conversation on a dedicated single-thread executor.
 * Model download is user-initiated, Wi-Fi-only, and kept outside the APK.
 */
class LocalLlmController(context: Context) {
    companion object {
        const val MODEL_FILE = "Qwen3-0.6B.litertlm"
        const val MODEL_BYTES = 613722264L
        const val MODEL_SHA256 = "c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108"
        const val MODEL_URL = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm"
    }

    private val appContext = context.applicationContext
    private val modelFile: File = File(
        appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir,
        MODEL_FILE
    )
    private val executor = Executors.newSingleThreadExecutor()
    private val dispatcher = executor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var engine: Engine? = null
    private var conversation: Conversation? = null
    @Volatile private var closed = false
    @Volatile private var activeDownloadId: Long? = null

    private val _state = MutableStateFlow(LocalLlmState())
    val state: StateFlow<LocalLlmState> = _state.asStateFlow()

    private fun verifyModelIntegrity() {
        if (!modelFile.isFile || modelFile.length() != MODEL_BYTES) {
            throw IllegalStateException("Model file is missing or has an unexpected size. Download it again.")
        }
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(modelFile).use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val actualHash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        if (!actualHash.equals(MODEL_SHA256, ignoreCase = true)) {
            modelFile.delete()
            throw IllegalStateException("Model integrity check failed. The file was removed; please download it again.")
        }
    }

    fun refresh() {
        val valid = modelFile.isFile && modelFile.length() == MODEL_BYTES
        _state.value = _state.value.copy(
            modelReady = valid,
            status = if (valid) "Qwen3 0.6B downloaded · ready to load offline" else "Optional Qwen3 0.6B model · 614 MB · Wi-Fi download"
        )
        if (modelFile.exists() && !valid) modelFile.delete()
    }

    fun downloadModel() {
        if (closed || _state.value.downloading || _state.value.modelReady) return
        downloadScope.launch {
            try {
                val directory = modelFile.parentFile
                if (directory == null || (!directory.exists() && !directory.mkdirs())) {
                    throw IllegalStateException("Could not create the app model folder.")
                }
                modelFile.delete()
                val manager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val request = DownloadManager.Request(Uri.parse(MODEL_URL))
                    .setTitle("ParkMate Offline AI model")
                    .setDescription("Downloading Qwen3 0.6B · about 614 MB · Wi-Fi only")
                    .setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, MODEL_FILE)
                val id = manager.enqueue(request)
                activeDownloadId = id
                _state.value = _state.value.copy(downloading = true, progress = 0f, error = null, status = "Downloading model over Wi-Fi…")
                var finished = false
                while (!finished && !closed) {
                    val cursor = manager.query(DownloadManager.Query().setFilterById(id))
                    cursor?.use {
                        if (it.moveToFirst()) {
                            val statusIndex = it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                            val status = it.getInt(statusIndex)
                            val downloaded = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                            val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                            val progress = if (total > 0) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                            _state.value = _state.value.copy(progress = progress)
                            when (status) {
                                DownloadManager.STATUS_SUCCESSFUL -> {
                                    finished = true
                                    _state.value = _state.value.copy(status = "Download complete · verifying model file…")
                                }
                                DownloadManager.STATUS_FAILED -> {
                                    val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                                    throw IllegalStateException("Model download failed (code $reason). Check Wi-Fi and retry.")
                                }
                            }
                        } else {
                            throw IllegalStateException("Model download record was not found.")
                        }
                    } ?: throw IllegalStateException("Android download service is unavailable.")
                    if (!finished) delay(900)
                }
                if (closed) return@launch
                if (!modelFile.isFile || modelFile.length() != MODEL_BYTES) {
                    modelFile.delete()
                    throw IllegalStateException("Downloaded model size does not match the verified 614 MB file.")
                }
                verifyModelIntegrity()
                activeDownloadId = null
                _state.value = _state.value.copy(
                    modelReady = true, downloading = false, progress = 1f,
                    status = "Verified Qwen3 model installed · ready to load offline", error = null
                )
            } catch (error: Exception) {
                activeDownloadId?.let { id ->
                    runCatching {
                        (appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).remove(id)
                    }
                }
                activeDownloadId = null
                modelFile.delete()
                if (!closed) _state.value = _state.value.copy(
                    downloading = false, modelReady = false, progress = 0f,
                    status = "Model download did not finish",
                    error = error.localizedMessage ?: "Unknown model download error"
                )
            }
        }
    }

    fun load() {
        if (closed) return
        scope.launch {
            mutex.withLock {
                if (engine != null && conversation != null) return@withLock
                if (!modelFile.isFile) {
                    _state.value = _state.value.copy(error = "Download and verify the model first.")
                    return@withLock
                }
                _state.value = _state.value.copy(loading = true, ready = false, error = null, status = "Loading on-device model…")
                val systemPrompt = "You are ParkMate's private on-device vehicle assistant. Answer in the user's language, including Hindi or English. Use only the vehicle records explicitly supplied in each prompt. Never claim access to live vehicle sensors, GPS history, OEM systems, or the internet. Do not invent service intervals, legal requirements, or document dates. For safety-critical issues, recommend a qualified mechanic or relevant authority. Clearly state when records are missing."
                var loadedEngine: Engine? = null
                var loadedConversation: Conversation? = null
                try {
                    verifyModelIntegrity()
                    try {
                        val candidate = Engine(
                            EngineConfig(
                                modelPath = modelFile.absolutePath,
                                backend = Backend.GPU(),
                                cacheDir = appContext.cacheDir.absolutePath
                            )
                        )
                        candidate.initialize()
                        loadedEngine = candidate
                    } catch (_: Exception) {
                        // GPU may be unavailable on a given firmware; retry on CPU.
                    }

                    if (loadedEngine == null) {
                        val candidate = Engine(
                            EngineConfig(
                                modelPath = modelFile.absolutePath,
                                backend = Backend.CPU(),
                                cacheDir = appContext.cacheDir.absolutePath
                            )
                        )
                        candidate.initialize()
                        loadedEngine = candidate
                    }

                    val readyEngine = loadedEngine
                        ?: throw IllegalStateException("No local inference backend is available.")
                    loadedConversation = readyEngine.createConversation(
                        ConversationConfig(systemInstruction = Contents.of(systemPrompt))
                    )
                    engine = readyEngine
                    conversation = loadedConversation
                    _state.value = _state.value.copy(
                        loading = false,
                        ready = true,
                        status = "Offline AI ready · running on this device"
                    )
                } catch (error: Exception) {
                    runCatching { loadedConversation?.close() }
                    runCatching { loadedEngine?.close() }
                    engine = null
                    conversation = null
                    _state.value = _state.value.copy(
                        loading = false,
                        ready = false,
                        status = "Could not load the on-device model",
                        error = error.localizedMessage ?: "Model runtime failed to initialize."
                    )
                }
            }
        }
    }

    fun send(prompt: String, vehicleContext: String) {
        if (closed || prompt.isBlank()) return
        scope.launch {
            mutex.withLock {
                val activeConversation = conversation
                if (activeConversation == null || _state.value.busy) return@withLock
                _state.value = _state.value.copy(busy = true, reply = "", error = null, status = "Generating privately on this device…")
                try {
                    val message = "$vehicleContext\n\nUser question: $prompt"
                    activeConversation.sendMessageStream(message).collect { chunk ->
                        _state.value = _state.value.copy(reply = _state.value.reply + chunk.toString())
                    }
                    _state.value = _state.value.copy(busy = false, status = "Offline answer generated on this device")
                } catch (error: Exception) {
                    _state.value = _state.value.copy(busy = false, status = "Offline response failed", error = error.localizedMessage ?: "Model inference failed.")
                }
            }
        }
    }

    fun close() {
        if (closed) return
        closed = true
        downloadScope.cancel()
        activeDownloadId?.let { id ->
            runCatching {
                (appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).remove(id)
            }
        }
        activeDownloadId = null
        scope.launch {
            mutex.withLock {
                conversation?.let { runCatching { it.close() } }
                conversation = null
                engine?.let { runCatching { it.close() } }
                engine = null
            }
        }.invokeOnCompletion {
            scope.cancel()
            dispatcher.close()
            executor.shutdown()
        }
    }
}
