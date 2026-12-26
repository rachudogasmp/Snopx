package com.example.data

enum class PerformanceProfile(
    val id: String,
    val audioSampleRate: Int,
    val videoWidth: Int,
    val videoHeight: Int,
    val videoFps: Int,
    val videoJpegQuality: Int,
    val screenMaxWidth: Int,
    val screenFps: Int,
    val screenJpegQuality: Int
) {
    ULTRA_LITE(
        id = "ultra_lite",
        audioSampleRate = 8000,
        videoWidth = 160,
        videoHeight = 120,
        videoFps = 8,
        videoJpegQuality = 35,
        screenMaxWidth = 360,
        screenFps = 5,
        screenJpegQuality = 35
    ),
    BALANCED(
        id = "balanced",
        audioSampleRate = 16000,
        videoWidth = 320,
        videoHeight = 240,
        videoFps = 15,
        videoJpegQuality = 50,
        screenMaxWidth = 480,
        screenFps = 10,
        screenJpegQuality = 50
    ),
    GAMING_HD(
        id = "gaming_hd",
        audioSampleRate = 24000,
        videoWidth = 480,
        videoHeight = 360,
        videoFps = 22,
        videoJpegQuality = 65,
        screenMaxWidth = 720,
        screenFps = 15,
        screenJpegQuality = 65
    );

    companion object {
        fun fromId(id: String): PerformanceProfile =
            entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

enum class AppLanguage(val code: String, val isRtl: Boolean) {
    SYSTEM("system", false),
    ARABIC("ar", true),
    ENGLISH("en", false),
    FRENCH("fr", false),
    SPANISH("es", false);

    companion object {
        fun fromCode(code: String): AppLanguage =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

data class AppPreferences(
    val deviceId: String = "",
    val nickname: String = "",
    val language: AppLanguage = AppLanguage.SYSTEM,
    val performanceProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val reduceAnimations: Boolean = false,
    val autoPip: Boolean = true,
    val speakerDefault: Boolean = true
)

data class PeerDevice(
    val deviceId: String,
    val name: String,
    val ipAddress: String,
    val tcpPort: Int = SnopxPorts.TCP_CONTROL,
    val latencyMs: Int = 0,
    val isLowEndMode: Boolean = false,
    val isInCall: Boolean = false,
    val isSharingScreen: Boolean = false,
    val isOnline: Boolean = true,
    val isDirectManual: Boolean = false,
    val lastSeenMs: Long = System.currentTimeMillis()
)

data class ConversationSummary(
    val peerId: String,
    val peerName: String,
    val lastMessage: String,
    val lastTimestamp: Long,
    val peerIp: String,
    val unreadCount: Int,
    val isOnline: Boolean
)

enum class CallPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    ACTIVE
}

data class CallSessionState(
    val phase: CallPhase = CallPhase.IDLE,
    val peerId: String = "",
    val peerName: String = "",
    val peerIp: String = "",
    val isVideoCall: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val isLocalCameraOn: Boolean = false,
    val isFrontCamera: Boolean = true,
    val isSharingScreen: Boolean = false,
    val isPeerSharingScreen: Boolean = false,
    val isPeerCameraOn: Boolean = false,
    val isPeerMuted: Boolean = false,
    val startedAtMs: Long = 0L,
    val localMicLevel: Float = 0f,
    val remoteFps: Int = 0,
    val bandwidthKbps: Int = 0,
    val latencyMs: Int = 0,
    val statusNotice: String? = null
) {
    val isInSession: Boolean get() = phase != CallPhase.IDLE
}

object SnopxPorts {
    const val UDP_DISCOVERY = 45678
    const val TCP_CONTROL = 45679
    const val UDP_AUDIO = 45680
    const val UDP_VIDEO = 45681
    const val UDP_SCREEN = 45682
}
