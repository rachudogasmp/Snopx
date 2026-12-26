package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.SnopxApplication
import com.example.data.AppLanguage
import com.example.data.AppPreferences
import com.example.data.CallPhase
import com.example.data.CallSessionState
import com.example.data.ChatMessageEntity
import com.example.data.ConversationSummary
import com.example.data.KnownPeerEntity
import com.example.data.PeerDevice
import com.example.data.PerformanceProfile
import com.example.network.LanIncomingEvent
import com.example.network.RemoteInvite
import com.example.network.SnopxWebPortalServer
import com.example.network.WebPortalState
import com.example.service.ServiceControlAction
import com.example.service.SnopxCallService
import com.example.service.SnopxMediaHub
import com.example.util.LocaleHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

enum class SnopxTab { RADAR, CHATS, LIVE, WEB_REMOTE, SETTINGS }

class SnopxViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SnopxApplication
    private val repository = app.repository
    private val prefsRepo = app.preferencesRepository
    private val lanEngine = app.lanEngine

    private val _selectedTab = MutableStateFlow(SnopxTab.RADAR)
    val selectedTab: StateFlow<SnopxTab> = _selectedTab.asStateFlow()

    private val _activeChatPeerId = MutableStateFlow<String?>(null)
    val activeChatPeerId: StateFlow<String?> = _activeChatPeerId.asStateFlow()

    private val _callScreenOpen = MutableStateFlow(false)
    val callScreenOpen: StateFlow<Boolean> = _callScreenOpen.asStateFlow()

    private val _selectedLivePeerId = MutableStateFlow<String?>(null)
    val selectedLivePeerId: StateFlow<String?> = _selectedLivePeerId.asStateFlow()

    private val _typingPeers = MutableStateFlow<Set<String>>(emptySet())
    val typingPeers: StateFlow<Set<String>> = _typingPeers.asStateFlow()

    private val _callState = MutableStateFlow(CallSessionState())
    val callState: StateFlow<CallSessionState> = _callState.asStateFlow()

    private val _toastEvent = MutableSharedFlow<Int>(extraBufferCapacity = 16)
    val toastEvent: SharedFlow<Int> = _toastEvent.asSharedFlow()

    val preferences: StateFlow<AppPreferences> = repository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    val localIp: StateFlow<String?> = lanEngine.localIp
    val isWifiActive: StateFlow<Boolean> = lanEngine.isWifiActive
    val isScanning: StateFlow<Boolean> = lanEngine.isScanning
    val peersMap: StateFlow<Map<String, PeerDevice>> = lanEngine.peers

    val peerList: StateFlow<List<PeerDevice>> = peersMap
        .combine(repository.knownPeers) { online, _ ->
            online.values.sortedWith(
                compareByDescending<PeerDevice> { it.isOnline }
                    .thenBy { if (it.latencyMs > 0) it.latencyMs else Int.MAX_VALUE }
                    .thenBy { it.name.lowercase() }
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conversations: StateFlow<List<ConversationSummary>> = combine(
        repository.allMessages,
        peersMap
    ) { messages, online ->
        messages.groupBy { it.peerId }.map { (peerId, list) ->
            val latest = list.maxByOrNull { it.timestamp } ?: list.first()
            val peer = online[peerId]
            ConversationSummary(
                peerId = peerId,
                peerName = peer?.name ?: latest.peerName,
                lastMessage = latest.text,
                lastTimestamp = latest.timestamp,
                peerIp = peer?.ipAddress ?: latest.peerIp,
                unreadCount = list.count { !it.isOutgoing && !it.isRead },
                isOnline = peer != null
            )
        }.sortedByDescending { it.lastTimestamp }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeChatMessages: StateFlow<List<ChatMessageEntity>> = _activeChatPeerId
        .flatMapLatest { peerId ->
            if (peerId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMessages(peerId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val remoteVideoFrame = SnopxMediaHub.remoteVideoFrame
    val remoteScreenFrame = SnopxMediaHub.remoteScreenFrame
    val localScreenPreview = SnopxMediaHub.localScreenPreview

    private var cachedBrowserMessages: List<ChatMessageEntity> = emptyList()

    private val webPortalServer = SnopxWebPortalServer(
        context = app,
        getHostName = { preferences.value.nickname.ifBlank { "SnOpX Chat" } },
        getRecentMessages = { cachedBrowserMessages },
        onIncomingBrowserMessage = { senderName, text ->
            val safeId = "WEB-${senderName.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "guest" }}"
            val entity = ChatMessageEntity(
                id = UUID.randomUUID().toString(),
                peerId = safeId,
                peerName = senderName,
                peerIp = "browser",
                text = text,
                timestamp = System.currentTimeMillis(),
                isOutgoing = false,
                isDelivered = true,
                isRead = _activeChatPeerId.value == safeId
            )
            viewModelScope.launch { repository.saveMessage(entity) }
        }
    )

    val webPortalState: StateFlow<WebPortalState> = webPortalServer.state

    init {
        viewModelScope.launch {
            repository.allMessages.collect { list ->
                cachedBrowserMessages = list.sortedBy { it.timestamp }.takeLast(120)
            }
        }

        viewModelScope.launch {
            val initPrefs = prefsRepo.ensureInitialized()
            lanEngine.updateLocalState(initPrefs, _callState.value)
            lanEngine.start()
        }

        // Sync local preferences + call status into discovery beacons
        viewModelScope.launch {
            combine(preferences, _callState) { p, c -> p to c }
                .collect { (p, c) -> lanEngine.updateLocalState(p, c) }
        }

        // Sync incoming LAN events (messages, ACKs, typing, call signaling)
        viewModelScope.launch {
            lanEngine.events.collect { event -> handleLanEvent(event) }
        }

        // Sync notification controls from foreground service
        viewModelScope.launch {
            SnopxMediaHub.controlActions.collect { action ->
                when (action) {
                    ServiceControlAction.ToggleMute -> toggleMute()
                    ServiceControlAction.StopScreenShare -> stopScreenShareInternal(sendNotify = true)
                    ServiceControlAction.EndCall -> endCall()
                }
            }
        }

        // Live telemetry sampler (FPS, KB/s, Mic Level, RTT Latency)
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val frames = SnopxMediaHub.frameCounter.getAndSet(0)
                val bytes = SnopxMediaHub.byteCounter.getAndSet(0)
                val kbps = bytes / 1024
                SnopxMediaHub.setTelemetry(frames, kbps)
                val activePeerId = _callState.value.peerId
                val rtt = peersMap.value[activePeerId]?.latencyMs ?: _callState.value.latencyMs
                if (_callState.value.isInSession) {
                    _callState.update {
                        it.copy(
                            remoteFps = frames,
                            bandwidthKbps = kbps,
                            latencyMs = rtt,
                            localMicLevel = SnopxMediaHub.localMicLevel.value
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: SnopxTab) {
        _selectedTab.value = tab
    }

    fun triggerScan() {
        lanEngine.triggerScan()
    }

    fun addManualPeer(ip: String, name: String, tcpPort: Int = com.example.data.SnopxPorts.TCP_CONTROL) {
        val peer = lanEngine.addManualPeer(ip, name, tcpPort)
        _selectedLivePeerId.value = peer.deviceId
        viewModelScope.launch {
            repository.upsertKnownPeer(
                KnownPeerEntity(
                    deviceId = peer.deviceId,
                    name = peer.name,
                    ipAddress = peer.ipAddress,
                    tcpPort = tcpPort,
                    isManual = true
                )
            )
        }
    }

    fun joinRemoteInvite(invite: RemoteInvite) {
        val peer = lanEngine.addManualPeer(invite.host, invite.name, invite.tcpPort)
        _selectedLivePeerId.value = peer.deviceId
        openChat(peer.deviceId)
        viewModelScope.launch {
            repository.upsertKnownPeer(
                KnownPeerEntity(
                    deviceId = peer.deviceId,
                    name = peer.name,
                    ipAddress = peer.ipAddress,
                    tcpPort = invite.tcpPort,
                    isManual = true
                )
            )
        }
        _toastEvent.tryEmit(R.string.remote_joined_toast)
    }

    fun toggleWebPortal(enable: Boolean) {
        if (enable) webPortalServer.start() else webPortalServer.stop()
    }

    fun setWebPortalRequirePin(enabled: Boolean) {
        webPortalServer.setRequirePin(enabled)
    }

    fun regenerateWebPin() {
        webPortalServer.regeneratePin()
    }

    fun selectLivePeer(peerId: String) {
        _selectedLivePeerId.value = peerId
    }

    fun openChat(peerId: String) {
        _activeChatPeerId.value = peerId
        _selectedTab.value = SnopxTab.CHATS
        viewModelScope.launch { repository.markRead(peerId) }
    }

    fun closeChat() {
        _activeChatPeerId.value = null
    }

    fun openCallScreen() {
        if (_callState.value.isInSession) {
            _callScreenOpen.value = true
        }
    }

    fun minimizeCallScreen() {
        _callScreenOpen.value = false
    }

    fun sendMessage(peerId: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val peer = resolvePeerInfo(peerId) ?: return
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val entity = ChatMessageEntity(
            id = msgId,
            peerId = peer.peerId,
            peerName = peer.name,
            peerIp = peer.ip,
            text = trimmed,
            timestamp = now,
            isOutgoing = true,
            isDelivered = false,
            isRead = true
        )
        viewModelScope.launch {
            repository.saveMessage(entity)
            if (peer.ip != "browser") {
                val sent = lanEngine.sendTextMessage(peer.ip, msgId, trimmed, now)
                if (sent) {
                    repository.markDelivered(msgId)
                }
            } else {
                repository.markDelivered(msgId)
            }
        }
    }

    fun sendTyping(peerId: String, isTyping: Boolean) {
        val peer = resolvePeerInfo(peerId) ?: return
        lanEngine.sendTyping(peer.ip, isTyping)
    }

    fun clearChat(peerId: String) {
        viewModelScope.launch { repository.deleteChat(peerId) }
    }

    fun clearAllChats() {
        viewModelScope.launch { repository.clearAllChats() }
    }

    fun startOutgoingCall(peerId: String, isVideo: Boolean) {
        val peer = resolvePeerInfo(peerId) ?: return
        val prefs = preferences.value
        _callState.value = CallSessionState(
            phase = CallPhase.OUTGOING_RINGING,
            peerId = peer.peerId,
            peerName = peer.name,
            peerIp = peer.ip,
            isVideoCall = isVideo,
            isLocalCameraOn = isVideo,
            isSpeakerOn = prefs.speakerDefault,
            isMuted = false,
            latencyMs = peersMap.value[peer.peerId]?.latencyMs ?: 0
        )
        _callScreenOpen.value = true

        viewModelScope.launch {
            val ok = lanEngine.sendCallInvite(peer.ip, isVideo)
            if (!ok) {
                _toastEvent.tryEmit(R.string.live_call_failed)
                resetCallState()
            }
        }
    }

    fun acceptIncomingCall() {
        val current = _callState.value
        if (current.phase != CallPhase.INCOMING_RINGING) return
        val prefs = preferences.value
        _callState.update {
            it.copy(
                phase = CallPhase.ACTIVE,
                startedAtMs = System.currentTimeMillis(),
                isLocalCameraOn = current.isVideoCall,
                isSpeakerOn = prefs.speakerDefault
            )
        }
        _callScreenOpen.value = true
        lanEngine.sendCallAccept(current.peerIp, current.isVideoCall)
        SnopxCallService.startCall(
            context = app,
            peerName = current.peerName,
            peerIp = current.peerIp,
            isVideo = current.isVideoCall,
            speakerOn = prefs.speakerDefault,
            profile = prefs.performanceProfile
        )
        pushCallStateToPeer()
    }

    fun declineIncomingCall() {
        val current = _callState.value
        if (current.peerIp.isNotBlank()) {
            lanEngine.sendCallReject(current.peerIp)
        }
        resetCallState()
    }

    fun endCall() {
        val current = _callState.value
        if (current.peerIp.isNotBlank()) {
            lanEngine.sendCallEnd(current.peerIp)
        }
        SnopxCallService.stopCall(app)
        resetCallState()
    }

    fun toggleMute() {
        val next = !_callState.value.isMuted
        _callState.update { it.copy(isMuted = next) }
        val c = _callState.value
        SnopxCallService.updateCall(app, next, c.isSpeakerOn, c.isLocalCameraOn, preferences.value.performanceProfile)
        pushCallStateToPeer()
    }

    fun toggleSpeaker() {
        val next = !_callState.value.isSpeakerOn
        _callState.update { it.copy(isSpeakerOn = next) }
        val c = _callState.value
        SnopxCallService.updateCall(app, c.isMuted, next, c.isLocalCameraOn, preferences.value.performanceProfile)
    }

    fun toggleCamera() {
        val next = !_callState.value.isLocalCameraOn
        _callState.update { it.copy(isLocalCameraOn = next, isVideoCall = it.isVideoCall || next) }
        val c = _callState.value
        SnopxCallService.updateCall(app, c.isMuted, c.isSpeakerOn, next, preferences.value.performanceProfile)
        pushCallStateToPeer()
    }

    fun flipCamera() {
        _callState.update { it.copy(isFrontCamera = !it.isFrontCamera) }
    }

    fun onScreenSharePermissionResult(resultCode: Int, data: Intent?) {
        val current = _callState.value
        if (data == null) {
            _toastEvent.tryEmit(R.string.live_screen_permission_denied)
            return
        }
        // If no call is active yet, start a session with the selected peer
        val peerInfo = if (current.isInSession) {
            ResolvedPeer(current.peerId, current.peerName, current.peerIp)
        } else {
            val targetId = _selectedLivePeerId.value ?: peerList.value.firstOrNull()?.deviceId
            if (targetId == null) {
                _toastEvent.tryEmit(R.string.live_no_peer_hint)
                return
            }
            resolvePeerInfo(targetId) ?: return
        }

        if (!current.isInSession) {
            val prefs = preferences.value
            _callState.value = CallSessionState(
                phase = CallPhase.ACTIVE,
                peerId = peerInfo.peerId,
                peerName = peerInfo.name,
                peerIp = peerInfo.ip,
                isVideoCall = false,
                isSharingScreen = true,
                isSpeakerOn = prefs.speakerDefault,
                startedAtMs = System.currentTimeMillis()
            )
            _callScreenOpen.value = true
            viewModelScope.launch { lanEngine.sendCallInvite(peerInfo.ip, false) }
            SnopxCallService.startCall(app, peerInfo.name, peerInfo.ip, false, prefs.speakerDefault, prefs.performanceProfile)
        } else {
            _callState.update { it.copy(isSharingScreen = true) }
        }

        SnopxCallService.startScreenShare(
            context = app,
            resultCode = resultCode,
            data = data,
            peerName = peerInfo.name,
            peerIp = peerInfo.ip,
            profile = preferences.value.performanceProfile
        )
        pushCallStateToPeer()
    }

    fun stopScreenShare() {
        SnopxCallService.stopScreenShare(app)
        stopScreenShareInternal(sendNotify = true)
    }

    private fun stopScreenShareInternal(sendNotify: Boolean) {
        _callState.update { it.copy(isSharingScreen = false) }
        if (sendNotify) pushCallStateToPeer()
    }

    // Settings updates
    fun updateNickname(name: String) {
        viewModelScope.launch {
            prefsRepo.setNickname(name)
            _toastEvent.tryEmit(R.string.settings_saved)
        }
    }

    fun updateLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsRepo.setLanguage(language)
            LocaleHelper.applySystemAppLocale(app, language)
        }
    }

    fun updatePerformanceProfile(profile: PerformanceProfile) {
        viewModelScope.launch {
            prefsRepo.setPerformanceProfile(profile)
            if (_callState.value.isInSession) {
                val c = _callState.value
                SnopxCallService.updateCall(app, c.isMuted, c.isSpeakerOn, c.isLocalCameraOn, profile)
            }
        }
    }

    fun updateReduceAnimations(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setReduceAnimations(enabled) }
    }

    fun updateAutoPip(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoPip(enabled) }
    }

    fun updateSpeakerDefault(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSpeakerDefault(enabled) }
    }

    private fun pushCallStateToPeer() {
        val c = _callState.value
        if (c.peerIp.isNotBlank()) {
            lanEngine.sendCallState(c.peerIp, c.isMuted, c.isLocalCameraOn, c.isSharingScreen)
        }
    }

    private suspend fun handleLanEvent(event: LanIncomingEvent) {
        when (event) {
            is LanIncomingEvent.TextMessage -> {
                val isCurrentlyOpen = _activeChatPeerId.value == event.senderId
                repository.saveMessage(
                    ChatMessageEntity(
                        id = event.messageId,
                        peerId = event.senderId,
                        peerName = event.senderName,
                        peerIp = event.senderIp,
                        text = event.text,
                        timestamp = event.timestamp,
                        isOutgoing = false,
                        isDelivered = true,
                        isRead = isCurrentlyOpen
                    )
                )
                repository.upsertKnownPeer(
                    KnownPeerEntity(
                        deviceId = event.senderId,
                        name = event.senderName,
                        ipAddress = event.senderIp,
                        lastSeenMs = System.currentTimeMillis()
                    )
                )
            }

            is LanIncomingEvent.MessageAck -> {
                repository.markDelivered(event.messageId)
            }

            is LanIncomingEvent.Typing -> {
                _typingPeers.update { current ->
                    if (event.isTyping) current + event.senderId else current - event.senderId
                }
            }

            is LanIncomingEvent.CallInvite -> {
                if (!_callState.value.isInSession) {
                    _callState.value = CallSessionState(
                        phase = CallPhase.INCOMING_RINGING,
                        peerId = event.senderId,
                        peerName = event.senderName,
                        peerIp = event.senderIp,
                        isVideoCall = event.isVideo,
                        isPeerCameraOn = event.isVideo
                    )
                }
            }

            is LanIncomingEvent.CallAccept -> {
                val current = _callState.value
                if (current.phase == CallPhase.OUTGOING_RINGING) {
                    val prefs = preferences.value
                    _callState.update {
                        it.copy(
                            phase = CallPhase.ACTIVE,
                            startedAtMs = System.currentTimeMillis(),
                            isPeerCameraOn = event.isVideo
                        )
                    }
                    SnopxCallService.startCall(
                        context = app,
                        peerName = current.peerName,
                        peerIp = current.peerIp,
                        isVideo = current.isVideoCall,
                        speakerOn = current.isSpeakerOn,
                        profile = prefs.performanceProfile
                    )
                    pushCallStateToPeer()
                }
            }

            is LanIncomingEvent.CallReject -> {
                _toastEvent.tryEmit(R.string.live_call_declined)
                resetCallState()
            }

            is LanIncomingEvent.CallEnd -> {
                SnopxCallService.stopCall(app)
                _toastEvent.tryEmit(R.string.live_call_ended)
                resetCallState()
            }

            is LanIncomingEvent.CallStateUpdate -> {
                _callState.update {
                    if (it.peerId == event.senderId || it.isInSession) {
                        it.copy(
                            isPeerMuted = event.isMuted,
                            isPeerCameraOn = event.isCameraOn,
                            isPeerSharingScreen = event.isSharingScreen
                        )
                    } else it
                }
            }
        }
    }

    private fun resetCallState() {
        _callScreenOpen.value = false
        _callState.value = CallSessionState()
        SnopxMediaHub.clearFrames()
    }

    private data class ResolvedPeer(val peerId: String, val name: String, val ip: String)

    private fun resolvePeerInfo(peerId: String): ResolvedPeer? {
        peersMap.value[peerId]?.let {
            return ResolvedPeer(it.deviceId, it.name, it.ipAddress)
        }
        conversations.value.firstOrNull { it.peerId == peerId }?.let {
            return ResolvedPeer(it.peerId, it.peerName, it.peerIp)
        }
        return null
    }

    override fun onCleared() {
        super.onCleared()
        webPortalServer.stop()
        if (!_callState.value.isInSession) {
            lanEngine.stop()
        }
    }
}
