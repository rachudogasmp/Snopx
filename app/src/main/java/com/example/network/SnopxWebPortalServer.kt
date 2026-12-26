package com.example.network

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.data.ChatMessageEntity
import com.example.service.SnopxMediaHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

data class WebPortalState(
    val isRunning: Boolean = false,
    val port: Int = 8080,
    val requirePin: Boolean = false,
    val pin: String = "4821",
    val activeVisitors: Int = 0
)

/**
 * Lightweight pure-Kotlin HTTP server exposing SnOpX Chat to any browser (PC, iPhone, Tablet, remote tunnel).
 * Serves assets/snopx_web.html, JSON chat endpoints, and live JPEG frame previews with zero extra deps.
 */
class SnopxWebPortalServer(
    context: Context,
    private val getHostName: () -> String,
    private val getRecentMessages: () -> List<ChatMessageEntity>,
    private val onIncomingBrowserMessage: (senderName: String, text: String) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(WebPortalState(pin = generatePin()))
    val state: StateFlow<WebPortalState> = _state.asStateFlow()

    private val visitorLastSeen = ConcurrentHashMap<String, Long>()
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var webHtmlBytes: ByteArray = ByteArray(0)

    init {
        runCatching {
            webHtmlBytes = appContext.assets.open("snopx_web.html").use { it.readBytes() }
        }.onFailure {
            Log.e(TAG, "Failed to load snopx_web.html: ${it.message}")
        }
    }

    fun start(port: Int = DEFAULT_PORT) {
        if (_state.value.isRunning) return
        _state.value = _state.value.copy(isRunning = true, port = port)

        serverJob = scope.launch {
            try {
                val ss = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port))
                }
                serverSocket = ss
                while (isActive && _state.value.isRunning) {
                    val client = ss.accept()
                    scope.launch { handleClient(client) }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Web portal stopped: ${e.message}")
            } finally {
                runCatching { serverSocket?.close() }
                serverSocket = null
                _state.value = _state.value.copy(isRunning = false, activeVisitors = 0)
            }
        }
    }

    fun stop() {
        _state.value = _state.value.copy(isRunning = false, activeVisitors = 0)
        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        visitorLastSeen.clear()
    }

    fun setRequirePin(enabled: Boolean) {
        _state.value = _state.value.copy(requirePin = enabled)
    }

    fun regeneratePin() {
        _state.value = _state.value.copy(pin = generatePin())
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.use { s ->
                s.soTimeout = 5000
                val clientIp = s.inetAddress?.hostAddress ?: "browser"
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val rawTarget = parts[1]

                var contentLength = 0
                while (true) {
                    val header = reader.readLine() ?: break
                    if (header.isEmpty()) break
                    if (header.startsWith("Content-Length:", ignoreCase = true)) {
                        contentLength = header.substringAfter(":").trim().toIntOrNull() ?: 0
                    }
                }

                val body = if (method == "POST" && contentLength in 1..65536) {
                    val chars = CharArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = reader.read(chars, read, contentLength - read)
                        if (n <= 0) break
                        read += n
                    }
                    String(chars, 0, read)
                } else ""

                val path = rawTarget.substringBefore("?")
                val query = parseQuery(rawTarget.substringAfter("?", ""))
                val out = BufferedOutputStream(s.getOutputStream())

                when {
                    path == "/" || path == "/index.html" -> {
                        writeResponse(out, "200 OK", "text/html; charset=utf-8", webHtmlBytes)
                    }

                    path == "/api/messages" -> {
                        val providedPin = query["pin"].orEmpty()
                        if (!isPinAllowed(providedPin)) {
                            writeJson(out, "401 Unauthorized", """{"error":"pin_required"}""")
                            return
                        }
                        markVisitor(clientIp)
                        val since = query["since"]?.toLongOrNull() ?: 0L
                        val msgs = getRecentMessages()
                            .filter { it.timestamp >= since }
                            .takeLast(80)
                        val arr = JSONArray()
                        for (m in msgs) {
                            arr.put(
                                JSONObject().apply {
                                    put("id", m.id)
                                    put("senderName", if (m.isOutgoing) getHostName() else m.peerName)
                                    put("text", m.text)
                                    put("timestamp", m.timestamp)
                                    put("fromBrowser", !m.isOutgoing && m.peerId.startsWith("WEB-"))
                                }
                            )
                        }
                        val resp = JSONObject().apply {
                            put("hostName", getHostName())
                            put("messages", arr)
                        }
                        writeJson(out, "200 OK", resp.toString())
                    }

                    path == "/api/send" && method == "POST" -> {
                        val json = runCatching { JSONObject(body) }.getOrNull() ?: JSONObject()
                        val providedPin = json.optString("pin")
                        if (!isPinAllowed(providedPin)) {
                            writeJson(out, "401 Unauthorized", """{"error":"pin_required"}""")
                            return
                        }
                        markVisitor(clientIp)
                        val sender = json.optString("senderName").trim().take(24).ifBlank { "Browser" }
                        val text = json.optString("text").trim().take(500)
                        if (text.isNotEmpty()) {
                            onIncomingBrowserMessage(sender, text)
                        }
                        writeJson(out, "200 OK", """{"ok":true}""")
                    }

                    path == "/api/frame" -> {
                        val providedPin = query["pin"].orEmpty()
                        if (!isPinAllowed(providedPin)) {
                            writeResponse(out, "401 Unauthorized", "text/plain", ByteArray(0))
                            return
                        }
                        markVisitor(clientIp)
                        val bmp = SnopxMediaHub.localScreenPreview.value
                            ?: SnopxMediaHub.remoteScreenFrame.value
                            ?: SnopxMediaHub.remoteVideoFrame.value
                        if (bmp != null && !bmp.isRecycled) {
                            val baos = ByteArrayOutputStream(32 * 1024)
                            bmp.compress(Bitmap.CompressFormat.JPEG, 60, baos)
                            writeResponse(out, "200 OK", "image/jpeg", baos.toByteArray())
                        } else {
                            writeResponse(out, "204 No Content", "image/jpeg", ByteArray(0))
                        }
                    }

                    else -> {
                        writeResponse(out, "404 Not Found", "text/plain", "Not Found".toByteArray())
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore dropped browser sockets
        }
    }

    private fun isPinAllowed(provided: String): Boolean {
        val current = _state.value
        return !current.requirePin || provided == current.pin
    }

    private fun markVisitor(ip: String) {
        val now = System.currentTimeMillis()
        visitorLastSeen[ip] = now
        visitorLastSeen.entries.removeIf { now - it.value > 15_000L }
        _state.value = _state.value.copy(activeVisitors = visitorLastSeen.size)
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                k to v
            }
        }.toMap()
    }

    private fun writeJson(out: BufferedOutputStream, status: String, json: String) {
        writeResponse(out, status, "application/json; charset=utf-8", json.toByteArray(Charsets.UTF_8))
    }

    private fun writeResponse(
        out: BufferedOutputStream,
        status: String,
        contentType: String,
        body: ByteArray
    ) {
        val header = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        if (body.isNotEmpty()) out.write(body)
        out.flush()
    }

    private fun generatePin(): String = ((1000..9999).random()).toString()

    companion object {
        private const val TAG = "SnopxWebPortal"
        const val DEFAULT_PORT = 8080
    }
}
