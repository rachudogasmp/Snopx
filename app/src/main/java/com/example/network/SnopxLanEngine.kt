package com.example.network

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import com.example.data.AppPreferences
import com.example.data.CallSessionState
import com.example.data.PerformanceProfile
import com.example.data.PeerDevice
import com.example.data.SnopxPorts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

sealed interface LanIncomingEvent {
    data class TextMessage(
        val messageId: String,
        val senderId: String,
        val senderName: String,
        val senderIp: String,
        val text: String,
        val timestamp: Long
    ) : LanIncomingEvent

    data class MessageAck(val messageId: String) : LanIncomingEvent
    data class Typing(val senderId: String, val isTyping: Boolean) : LanIncomingEvent
    data class CallInvite(
        val senderId: String,
        val senderName: String,
        val senderIp: String,
        val isVideo: Boolean
    ) : LanIncomingEvent
    data class CallAccept(val senderId: String, val senderIp: String, val isVideo: Boolean) : LanIncomingEvent
    data class CallReject(val senderId: String) : LanIncomingEvent
    data class CallEnd(val senderId: String) : LanIncomingEvent
    data class CallStateUpdate(
        val senderId: String,
        val isMuted: Boolean,
        val isCameraOn: Boolean,
        val isSharingScreen: Boolean
    ) : LanIncomingEvent
}

class SnopxLanEngine(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _localIp = MutableStateFlow<String?>(NetworkUtils.getLocalIpv4Address())
    val localIp: StateFlow<String?> = _localIp.asStateFlow()

    private val _isWifiActive = MutableStateFlow(NetworkUtils.isLocalWifiOrHotspotActive(appContext))
    val isWifiActive: StateFlow<Boolean> = _isWifiActive.asStateFlow()

    private val _peers = MutableStateFlow<Map<String, PeerDevice>>(emptyMap())
    val peers: StateFlow<Map<String, PeerDevice>> = _peers.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _events = MutableSharedFlow<LanIncomingEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<LanIncomingEvent> = _events.asSharedFlow()

    private val peerMap = ConcurrentHashMap<String, PeerDevice>()
    private val pingSentAt = ConcurrentHashMap<String, Long>()

    private var currentPrefs: AppPreferences = AppPreferences()
    private var currentCallState: CallSessionState = CallSessionState()
    private var started = false

    private var discoverySocket: DatagramSocket? = null
    private var serverSocket: ServerSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var jobs = mutableListOf<Job>()

    fun updateLocalState(prefs: AppPreferences, callState: CallSessionState) {
        currentPrefs = prefs
        currentCallState = callState
    }

    fun start() {
        if (started) return
        started = true
        acquireMulticastLock()

        jobs += scope.launch { runDiscoveryReceiver() }
        jobs += scope.launch { runDiscoveryBroadcaster() }
        jobs += scope.launch { runTcpServer() }
        jobs += scope.launch { runPeerPruner() }
    }

    fun stop() {
        started = false
        jobs.forEach { it.cancel() }
        jobs.clear()
        runCatching { discoverySocket?.close() }
        discoverySocket = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        releaseMulticastLock()
    }

    fun triggerScan() {
        scope.launch {
            _isScanning.value = true
            refreshNetworkInfo()
            repeat(3) {
                broadcastBeacon()
                pingKnownPeers()
                delay(450L)
            }
            _isScanning.value = false
        }
    }

    fun addManualPeer(ipOrHost: String, customName: String, tcpPort: Int = SnopxPorts.TCP_CONTROL): PeerDevice {
        val cleanHost = ipOrHost.trim()
        val id = "IP-${cleanHost.replace('.', '-').replace(':', '-')}"
        val existing = peerMap.values.firstOrNull { it.ipAddress == cleanHost }
        val peer = existing?.copy(tcpPort = tcpPort, isDirectManual = true) ?: PeerDevice(
            deviceId = id,
            name = customName.trim().ifBlank { "SnOpX-$cleanHost" },
            ipAddress = cleanHost,
            tcpPort = tcpPort,
            isDirectManual = true,
            lastSeenMs = System.currentTimeMillis()
        )
        peerMap[peer.deviceId] = peer
        publishPeers()
        // Send a direct unicast discovery beacon & ping to establish handshake immediately
        scope.launch {
            sendBeaconTo(cleanHost)
            sendPingTo(cleanHost)
        }
        return peer
    }

    fun removePeer(deviceId: String) {
        peerMap.remove(deviceId)
        publishPeers()
    }

    fun refreshNetworkInfo() {
        _localIp.value = NetworkUtils.getLocalIpv4Address()
        _isWifiActive.value = NetworkUtils.isLocalWifiOrHotspotActive(appContext)
    }

    suspend fun sendTextMessage(
        targetIp: String,
        messageId: String,
        text: String,
        timestamp: Long
    ): Boolean {
        val payload = JSONObject().apply {
            put("type", "TEXT")
            put("id", messageId)
            put("senderId", currentPrefs.deviceId)
            put("senderName", currentPrefs.nickname)
            put("text", text)
            put("ts", timestamp)
        }
        return sendTcpPacket(targetIp, payload)
    }

    fun sendTyping(targetIp: String, isTyping: Boolean) {
        scope.launch {
            val payload = JSONObject().apply {
                put("type", "TYPING")
                put("senderId", currentPrefs.deviceId)
                put("typing", isTyping)
            }
            sendTcpPacket(targetIp, payload)
        }
    }

    suspend fun sendCallInvite(targetIp: String, isVideo: Boolean): Boolean {
        val payload = JSONObject().apply {
            put("type", "CALL_INVITE")
            put("senderId", currentPrefs.deviceId)
            put("senderName", currentPrefs.nickname)
            put("video", isVideo)
        }
        return sendTcpPacket(targetIp, payload)
    }

    fun sendCallAccept(targetIp: String, isVideo: Boolean) {
        scope.launch {
            val payload = JSONObject().apply {
                put("type", "CALL_ACCEPT")
                put("senderId", currentPrefs.deviceId)
                put("video", isVideo)
            }
            sendTcpPacket(targetIp, payload)
        }
    }

    fun sendCallReject(targetIp: String) {
        scope.launch {
            val payload = JSONObject().apply {
                put("type", "CALL_REJECT")
                put("senderId", currentPrefs.deviceId)
            }
            sendTcpPacket(targetIp, payload)
        }
    }

    fun sendCallEnd(targetIp: String) {
        scope.launch {
            val payload = JSONObject().apply {
                put("type", "CALL_END")
                put("senderId", currentPrefs.deviceId)
            }
            sendTcpPacket(targetIp, payload)
        }
    }

    fun sendCallState(targetIp: String, isMuted: Boolean, isCameraOn: Boolean, isSharingScreen: Boolean) {
        scope.launch {
            val payload = JSONObject().apply {
                put("type", "CALL_STATE")
                put("senderId", currentPrefs.deviceId)
                put("muted", isMuted)
                put("camera", isCameraOn)
                put("screen", isSharingScreen)
            }
            sendTcpPacket(targetIp, payload)
        }
    }

    private suspend fun sendTcpPacket(targetIp: String, json: JSONObject): Boolean {
        val customPort = peerMap.values.firstOrNull { it.ipAddress == targetIp }?.tcpPort
            ?: SnopxPorts.TCP_CONTROL
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(targetIp, customPort), 2800)
                socket.soTimeout = 2800
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                writer.write(json.toString())
                writer.newLine()
                writer.flush()
            }
            true
        } catch (e: Exception) {
            Log.d(TAG, "TCP send failed to $targetIp:$customPort: ${e.message}")
            false
        }
    }

    private suspend fun runTcpServer() {
        while (scope.isActive && started) {
            try {
                val server = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(SnopxPorts.TCP_CONTROL))
                }
                serverSocket = server
                while (scope.isActive && started) {
                    val client = server.accept()
                    scope.launch { handleTcpClient(client) }
                }
            } catch (e: Exception) {
                if (started) {
                    Log.d(TAG, "TCP server restarting: ${e.message}")
                    delay(1500L)
                }
            }
        }
    }

    private suspend fun handleTcpClient(socket: Socket) {
        try {
            socket.use { s ->
                s.soTimeout = 4000
                val senderIp = s.inetAddress?.hostAddress ?: return
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                val line = reader.readLine() ?: return
                val json = JSONObject(line)
                when (json.optString("type")) {
                    "TEXT" -> {
                        val id = json.optString("id")
                        val senderId = json.optString("senderId")
                        val senderName = json.optString("senderName").ifBlank { senderIp }
                        val text = json.optString("text")
                        val ts = json.optLong("ts", System.currentTimeMillis())
                        if (id.isNotBlank() && senderId.isNotBlank() && text.isNotBlank()) {
                            _events.emit(
                                LanIncomingEvent.TextMessage(
                                    messageId = id,
                                    senderId = senderId,
                                    senderName = senderName,
                                    senderIp = senderIp,
                                    text = text,
                                    timestamp = ts
                                )
                            )
                            val ack = JSONObject().apply {
                                put("type", "ACK")
                                put("id", id)
                            }
                            sendTcpPacket(senderIp, ack)
                        }
                    }
                    "ACK" -> {
                        val id = json.optString("id")
                        if (id.isNotBlank()) _events.emit(LanIncomingEvent.MessageAck(id))
                    }
                    "TYPING" -> {
                        _events.emit(
                            LanIncomingEvent.Typing(
                                senderId = json.optString("senderId"),
                                isTyping = json.optBoolean("typing", false)
                            )
                        )
                    }
                    "CALL_INVITE" -> {
                        _events.emit(
                            LanIncomingEvent.CallInvite(
                                senderId = json.optString("senderId"),
                                senderName = json.optString("senderName").ifBlank { senderIp },
                                senderIp = senderIp,
                                isVideo = json.optBoolean("video", false)
                            )
                        )
                    }
                    "CALL_ACCEPT" -> {
                        _events.emit(
                            LanIncomingEvent.CallAccept(
                                senderId = json.optString("senderId"),
                                senderIp = senderIp,
                                isVideo = json.optBoolean("video", false)
                            )
                        )
                    }
                    "CALL_REJECT" -> {
                        _events.emit(LanIncomingEvent.CallReject(json.optString("senderId")))
                    }
                    "CALL_END" -> {
                        _events.emit(LanIncomingEvent.CallEnd(json.optString("senderId")))
                    }
                    "CALL_STATE" -> {
                        _events.emit(
                            LanIncomingEvent.CallStateUpdate(
                                senderId = json.optString("senderId"),
                                isMuted = json.optBoolean("muted", false),
                                isCameraOn = json.optBoolean("camera", false),
                                isSharingScreen = json.optBoolean("screen", false)
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "TCP client error: ${e.message}")
        }
    }

    private suspend fun runDiscoveryBroadcaster() {
        while (scope.isActive && started) {
            refreshNetworkInfo()
            if (currentPrefs.deviceId.isNotBlank() && _isWifiActive.value) {
                broadcastBeacon()
                pingKnownPeers()
            }
            // Slower beacon interval in Ultra-Lite mode to save CPU & battery
            val interval = if (currentPrefs.performanceProfile == PerformanceProfile.ULTRA_LITE) 3500L else 2200L
            delay(interval)
        }
    }

    private suspend fun runDiscoveryReceiver() {
        val buf = ByteArray(2048)
        while (scope.isActive && started) {
            try {
                val socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(SnopxPorts.UDP_DISCOVERY))
                }
                discoverySocket = socket
                while (scope.isActive && started) {
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val senderIp = packet.address?.hostAddress ?: continue
                    if (senderIp == _localIp.value) continue
                    handleDiscoveryPacket(text, senderIp)
                }
            } catch (e: Exception) {
                if (started) {
                    Log.d(TAG, "Discovery receiver restarting: ${e.message}")
                    delay(1500L)
                }
            }
        }
    }

    private fun handleDiscoveryPacket(raw: String, senderIp: String) {
        try {
            val json = JSONObject(raw)
            when (json.optString("type")) {
                "BEACON" -> {
                    val id = json.optString("id")
                    if (id.isBlank() || id == currentPrefs.deviceId) return
                    val prev = peerMap[id]
                    val peer = PeerDevice(
                        deviceId = id,
                        name = json.optString("name").ifBlank { senderIp },
                        ipAddress = senderIp,
                        tcpPort = json.optInt("port", SnopxPorts.TCP_CONTROL),
                        latencyMs = prev?.latencyMs ?: 0,
                        isLowEndMode = json.optBoolean("lite", false),
                        isInCall = json.optBoolean("inCall", false),
                        isSharingScreen = json.optBoolean("sharing", false),
                        isOnline = true,
                        isDirectManual = prev?.isDirectManual ?: false,
                        lastSeenMs = System.currentTimeMillis()
                    )
                    peerMap[id] = peer
                    publishPeers()
                }
                "PING" -> {
                    val seq = json.optString("seq")
                    val pong = JSONObject().apply {
                        put("type", "PONG")
                        put("id", currentPrefs.deviceId)
                        put("seq", seq)
                    }.toString().toByteArray(Charsets.UTF_8)
                    runCatching {
                        val packet = DatagramPacket(pong, pong.size, InetAddress.getByName(senderIp), SnopxPorts.UDP_DISCOVERY)
                        discoverySocket?.send(packet)
                    }
                }
                "PONG" -> {
                    val id = json.optString("id")
                    val seq = json.optString("seq")
                    val sent = pingSentAt.remove(seq) ?: return
                    val rtt = ((System.currentTimeMillis() - sent).coerceIn(1L, 999L)).toInt()
                    val existing = peerMap[id] ?: peerMap.values.firstOrNull { it.ipAddress == senderIp }
                    if (existing != null) {
                        peerMap[existing.deviceId] = existing.copy(
                            latencyMs = rtt,
                            lastSeenMs = System.currentTimeMillis()
                        )
                        publishPeers()
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore malformed packets on shared LAN
        }
    }

    private fun buildBeaconBytes(): ByteArray {
        val json = JSONObject().apply {
            put("type", "BEACON")
            put("id", currentPrefs.deviceId)
            put("name", currentPrefs.nickname)
            put("port", SnopxPorts.TCP_CONTROL)
            put("lite", currentPrefs.performanceProfile == PerformanceProfile.ULTRA_LITE)
            put("inCall", currentCallState.isInSession)
            put("sharing", currentCallState.isSharingScreen)
        }
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    private fun broadcastBeacon() {
        val bytes = buildBeaconBytes()
        val socket = discoverySocket ?: return
        for (addr in NetworkUtils.getBroadcastAddresses()) {
            runCatching {
                val packet = DatagramPacket(bytes, bytes.size, addr, SnopxPorts.UDP_DISCOVERY)
                socket.send(packet)
            }
        }
    }

    private fun sendBeaconTo(targetIp: String) {
        val bytes = buildBeaconBytes()
        val socket = discoverySocket ?: return
        runCatching {
            val packet = DatagramPacket(bytes, bytes.size, InetAddress.getByName(targetIp), SnopxPorts.UDP_DISCOVERY)
            socket.send(packet)
        }
    }

    private fun pingKnownPeers() {
        peerMap.values.forEach { sendPingTo(it.ipAddress) }
    }

    private fun sendPingTo(targetIp: String) {
        val socket = discoverySocket ?: return
        val seq = "${System.nanoTime()}"
        pingSentAt[seq] = System.currentTimeMillis()
        val bytes = JSONObject().apply {
            put("type", "PING")
            put("id", currentPrefs.deviceId)
            put("seq", seq)
        }.toString().toByteArray(Charsets.UTF_8)
        runCatching {
            val packet = DatagramPacket(bytes, bytes.size, InetAddress.getByName(targetIp), SnopxPorts.UDP_DISCOVERY)
            socket.send(packet)
        }
    }

    private suspend fun runPeerPruner() {
        while (scope.isActive && started) {
            delay(4000L)
            val now = System.currentTimeMillis()
            var changed = false
            val iterator = peerMap.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                val timeout = if (entry.value.isDirectManual) 45_000L else 12_000L
                if (now - entry.value.lastSeenMs > timeout) {
                    iterator.remove()
                    changed = true
                }
            }
            if (pingSentAt.size > 40) pingSentAt.clear()
            if (changed) publishPeers()
        }
    }

    private fun publishPeers() {
        _peers.value = peerMap.toMap()
    }

    private fun acquireMulticastLock() {
        runCatching {
            val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wm?.createMulticastLock("snopx_discovery_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
            multicastLock = null
        }
    }

    companion object {
        private const val TAG = "SnopxLanEngine"
    }
}
