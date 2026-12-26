package com.example.service

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.PerformanceProfile
import com.example.data.SnopxPorts
import com.example.media.FrameUdpStreamer
import com.example.media.ScreenShareCapture
import com.example.media.VoiceAudioEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

sealed interface ServiceControlAction {
    data object ToggleMute : ServiceControlAction
    data object StopScreenShare : ServiceControlAction
    data object EndCall : ServiceControlAction
}

object SnopxMediaHub {
    private val _remoteVideoFrame = MutableStateFlow<Bitmap?>(null)
    val remoteVideoFrame: StateFlow<Bitmap?> = _remoteVideoFrame.asStateFlow()

    private val _remoteScreenFrame = MutableStateFlow<Bitmap?>(null)
    val remoteScreenFrame: StateFlow<Bitmap?> = _remoteScreenFrame.asStateFlow()

    private val _localScreenPreview = MutableStateFlow<Bitmap?>(null)
    val localScreenPreview: StateFlow<Bitmap?> = _localScreenPreview.asStateFlow()

    private val _localMicLevel = MutableStateFlow(0f)
    val localMicLevel: StateFlow<Float> = _localMicLevel.asStateFlow()

    private val _remoteFps = MutableStateFlow(0)
    val remoteFps: StateFlow<Int> = _remoteFps.asStateFlow()

    private val _bandwidthKbps = MutableStateFlow(0)
    val bandwidthKbps: StateFlow<Int> = _bandwidthKbps.asStateFlow()

    private val _controlActions = MutableSharedFlow<ServiceControlAction>(extraBufferCapacity = 16)
    val controlActions: SharedFlow<ServiceControlAction> = _controlActions.asSharedFlow()

    val frameCounter = AtomicInteger(0)
    val byteCounter = AtomicInteger(0)

    internal fun setRemoteVideoFrame(bmp: Bitmap?) {
        _remoteVideoFrame.value = bmp
        if (bmp != null) frameCounter.incrementAndGet()
    }

    internal fun setRemoteScreenFrame(bmp: Bitmap?) {
        _remoteScreenFrame.value = bmp
        if (bmp != null) frameCounter.incrementAndGet()
    }

    internal fun setLocalScreenPreview(bmp: Bitmap?) {
        _localScreenPreview.value = bmp
    }

    internal fun setMicLevel(level: Float) {
        _localMicLevel.value = level
    }

    internal fun setTelemetry(fps: Int, kbps: Int) {
        _remoteFps.value = fps
        _bandwidthKbps.value = kbps
    }

    internal fun emitAction(action: ServiceControlAction) {
        _controlActions.tryEmit(action)
    }

    fun clearFrames() {
        _remoteVideoFrame.value = null
        _remoteScreenFrame.value = null
        _localScreenPreview.value = null
        _localMicLevel.value = 0f
        _remoteFps.value = 0
        _bandwidthKbps.value = 0
        frameCounter.set(0)
        byteCounter.set(0)
    }
}

class SnopxCallService : Service() {

    private var voiceEngine: VoiceAudioEngine? = null
    private var videoStreamer: FrameUdpStreamer? = null
    private var screenStreamer: FrameUdpStreamer? = null
    private var screenCapture: ScreenShareCapture? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var activePeerName: String = ""
    private var activePeerIp: String = ""
    private var isVideoMode: Boolean = false
    private var isMuted: Boolean = false
    private var isSharingScreen: Boolean = false
    private var activeProfile: PerformanceProfile = PerformanceProfile.BALANCED

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        voiceEngine = VoiceAudioEngine(this).apply {
            onMicLevel = { SnopxMediaHub.setMicLevel(it) }
            onBytesTransferred = { SnopxMediaHub.byteCounter.addAndGet(it) }
        }
        videoStreamer = FrameUdpStreamer(SnopxPorts.UDP_VIDEO).apply {
            onFrameReceived = { SnopxMediaHub.setRemoteVideoFrame(it) }
            onBytesTransferred = { SnopxMediaHub.byteCounter.addAndGet(it) }
        }
        screenStreamer = FrameUdpStreamer(SnopxPorts.UDP_SCREEN).apply {
            onFrameReceived = { SnopxMediaHub.setRemoteScreenFrame(it) }
            onBytesTransferred = { SnopxMediaHub.byteCounter.addAndGet(it) }
        }
        screenCapture = ScreenShareCapture(
            context = this,
            onJpegFrame = { jpeg ->
                if (activePeerIp.isNotBlank()) {
                    screenStreamer?.sendJpegFrame(activePeerIp, jpeg)
                }
            },
            onLocalPreview = { bmp ->
                SnopxMediaHub.setLocalScreenPreview(bmp)
            },
            onProjectionStopped = {
                isSharingScreen = false
                SnopxMediaHub.setLocalScreenPreview(null)
                SnopxMediaHub.emitAction(ServiceControlAction.StopScreenShare)
                updateNotification()
            }
        )
        instance = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_CALL -> {
                activePeerName = intent.getStringExtra(EXTRA_PEER_NAME).orEmpty()
                activePeerIp = intent.getStringExtra(EXTRA_PEER_IP).orEmpty()
                isVideoMode = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
                val speakerOn = intent.getBooleanExtra(EXTRA_SPEAKER_ON, true)
                activeProfile = PerformanceProfile.fromId(
                    intent.getStringExtra(EXTRA_PROFILE_ID) ?: PerformanceProfile.BALANCED.id
                )

                promoteForeground(includeProjection = false)
                acquireWakeLock()

                voiceEngine?.start(activePeerIp, activeProfile, speakerOn)
                videoStreamer?.startReceiving()
                screenStreamer?.startReceiving()
            }

            ACTION_UPDATE_CALL -> {
                isMuted = intent.getBooleanExtra(EXTRA_IS_MUTED, isMuted)
                val speakerOn = intent.getBooleanExtra(EXTRA_SPEAKER_ON, true)
                isVideoMode = intent.getBooleanExtra(EXTRA_IS_VIDEO, isVideoMode)
                activeProfile = PerformanceProfile.fromId(
                    intent.getStringExtra(EXTRA_PROFILE_ID) ?: activeProfile.id
                )
                voiceEngine?.setMuted(isMuted)
                voiceEngine?.setSpeakerphone(speakerOn)
                screenCapture?.updateProfile(activeProfile)
                updateNotification()
            }

            ACTION_START_SCREEN_SHARE -> {
                val resultCode = intent.getIntExtra(EXTRA_PROJECTION_CODE, Activity.RESULT_CANCELED)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                }
                val peerIp = intent.getStringExtra(EXTRA_PEER_IP).orEmpty()
                if (peerIp.isNotBlank()) activePeerIp = peerIp
                activePeerName = intent.getStringExtra(EXTRA_PEER_NAME) ?: activePeerName
                activeProfile = PerformanceProfile.fromId(
                    intent.getStringExtra(EXTRA_PROFILE_ID) ?: activeProfile.id
                )

                // Promote with MEDIA_PROJECTION before calling getMediaProjection (Android 14+ rule)
                promoteForeground(includeProjection = true)

                if (resultCode == Activity.RESULT_OK && resultData != null) {
                    runCatching {
                        val mpm = getSystemService(MediaProjectionManager::class.java)
                        val projection = mpm?.getMediaProjection(resultCode, resultData)
                        if (projection != null) {
                            isSharingScreen = true
                            screenCapture?.start(projection, activeProfile)
                            updateNotification()
                        }
                    }.onFailure {
                        Log.e(TAG, "Failed to start MediaProjection: ${it.message}")
                        isSharingScreen = false
                    }
                }
            }

            ACTION_STOP_SCREEN_SHARE -> {
                isSharingScreen = false
                screenCapture?.stop()
                SnopxMediaHub.setLocalScreenPreview(null)
                promoteForeground(includeProjection = false)
                updateNotification()
            }

            ACTION_NOTIF_TOGGLE_MUTE -> {
                SnopxMediaHub.emitAction(ServiceControlAction.ToggleMute)
            }

            ACTION_NOTIF_STOP_SHARE -> {
                isSharingScreen = false
                screenCapture?.stop()
                SnopxMediaHub.setLocalScreenPreview(null)
                SnopxMediaHub.emitAction(ServiceControlAction.StopScreenShare)
                updateNotification()
            }

            ACTION_NOTIF_END_CALL -> {
                SnopxMediaHub.emitAction(ServiceControlAction.EndCall)
                shutdownAndStop()
            }

            ACTION_STOP_CALL -> {
                shutdownAndStop()
            }
        }
        return START_NOT_STICKY
    }

    fun sendCameraFrame(jpegBytes: ByteArray) {
        if (activePeerIp.isNotBlank()) {
            videoStreamer?.sendJpegFrame(activePeerIp, jpegBytes)
        }
    }

    private fun shutdownAndStop() {
        isSharingScreen = false
        screenCapture?.stop()
        voiceEngine?.stop()
        videoStreamer?.stop()
        screenStreamer?.stop()
        SnopxMediaHub.clearFrames()
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        screenCapture?.stop()
        voiceEngine?.stop()
        videoStreamer?.stop()
        screenStreamer?.stop()
        releaseWakeLock()
        instance = null
        super.onDestroy()
    }

    private fun promoteForeground(includeProjection: Boolean) {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var type = 0
            val hasMic = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val hasCam = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED

            if (hasMic) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (isVideoMode && hasCam) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            if (includeProjection) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (type == 0) type = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC

            runCatching {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
            }.onFailure {
                // Fallback safely if OS rejects a specific type flag
                Log.w(TAG, "Retrying startForeground with DATA_SYNC: ${it.message}")
                runCatching {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                }
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muteIntent = Intent(this, SnopxCallService::class.java).apply {
            action = ACTION_NOTIF_TOGGLE_MUTE
        }
        val mutePending = PendingIntent.getService(
            this,
            1,
            muteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endIntent = Intent(this, SnopxCallService::class.java).apply {
            action = ACTION_NOTIF_END_CALL
        }
        val endPending = PendingIntent.getService(
            this,
            2,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = getString(
            R.string.notif_call_title,
            activePeerName.ifBlank { activePeerIp.ifBlank { "Wi-Fi" } }
        )
        val body = when {
            isSharingScreen -> getString(R.string.notif_call_screen_text)
            isVideoMode -> getString(R.string.notif_call_video_text)
            activePeerIp.isNotBlank() -> getString(R.string.notif_call_voice_text)
            else -> getString(R.string.notif_standby_text)
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_snopx)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setColor(0xFFFF1F3D.toInt())
            .addAction(
                0,
                getString(if (isMuted) R.string.action_unmute else R.string.action_mute),
                mutePending
            )

        if (isSharingScreen) {
            val stopShareIntent = Intent(this, SnopxCallService::class.java).apply {
                action = ACTION_NOTIF_STOP_SHARE
            }
            val stopSharePending = PendingIntent.getService(
                this,
                3,
                stopShareIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, getString(R.string.action_stop_share), stopSharePending)
        }

        builder.addAction(0, getString(R.string.action_end_call), endPending)
        return builder.build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            nm?.createNotificationChannel(channel)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SnOpX:LiveCallWakeLock")?.apply {
                acquire(4 * 60 * 60 * 1000L) // Safe 4-hour max cap
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
            wakeLock = null
        }
    }

    companion object {
        private const val TAG = "SnopxCallService"
        private const val CHANNEL_ID = "snopx_live_call"
        private const val NOTIFICATION_ID = 4560

        const val ACTION_START_CALL = "com.example.action.START_CALL"
        const val ACTION_UPDATE_CALL = "com.example.action.UPDATE_CALL"
        const val ACTION_STOP_CALL = "com.example.action.STOP_CALL"
        const val ACTION_START_SCREEN_SHARE = "com.example.action.START_SCREEN_SHARE"
        const val ACTION_STOP_SCREEN_SHARE = "com.example.action.STOP_SCREEN_SHARE"
        const val ACTION_NOTIF_TOGGLE_MUTE = "com.example.action.NOTIF_MUTE"
        const val ACTION_NOTIF_STOP_SHARE = "com.example.action.NOTIF_STOP_SHARE"
        const val ACTION_NOTIF_END_CALL = "com.example.action.NOTIF_END_CALL"

        const val EXTRA_PEER_NAME = "extra_peer_name"
        const val EXTRA_PEER_IP = "extra_peer_ip"
        const val EXTRA_IS_VIDEO = "extra_is_video"
        const val EXTRA_IS_MUTED = "extra_is_muted"
        const val EXTRA_SPEAKER_ON = "extra_speaker_on"
        const val EXTRA_PROFILE_ID = "extra_profile_id"
        const val EXTRA_PROJECTION_CODE = "extra_projection_code"
        const val EXTRA_PROJECTION_DATA = "extra_projection_data"

        @Volatile
        var instance: SnopxCallService? = null
            private set

        fun startCall(
            context: Context,
            peerName: String,
            peerIp: String,
            isVideo: Boolean,
            speakerOn: Boolean,
            profile: PerformanceProfile
        ) {
            val intent = Intent(context, SnopxCallService::class.java).apply {
                action = ACTION_START_CALL
                putExtra(EXTRA_PEER_NAME, peerName)
                putExtra(EXTRA_PEER_IP, peerIp)
                putExtra(EXTRA_IS_VIDEO, isVideo)
                putExtra(EXTRA_SPEAKER_ON, speakerOn)
                putExtra(EXTRA_PROFILE_ID, profile.id)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun updateCall(
            context: Context,
            isMuted: Boolean,
            speakerOn: Boolean,
            isVideo: Boolean,
            profile: PerformanceProfile
        ) {
            val intent = Intent(context, SnopxCallService::class.java).apply {
                action = ACTION_UPDATE_CALL
                putExtra(EXTRA_IS_MUTED, isMuted)
                putExtra(EXTRA_SPEAKER_ON, speakerOn)
                putExtra(EXTRA_IS_VIDEO, isVideo)
                putExtra(EXTRA_PROFILE_ID, profile.id)
            }
            runCatching { context.startService(intent) }
        }

        fun startScreenShare(
            context: Context,
            resultCode: Int,
            data: Intent,
            peerName: String,
            peerIp: String,
            profile: PerformanceProfile
        ) {
            val intent = Intent(context, SnopxCallService::class.java).apply {
                action = ACTION_START_SCREEN_SHARE
                putExtra(EXTRA_PROJECTION_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, data)
                putExtra(EXTRA_PEER_NAME, peerName)
                putExtra(EXTRA_PEER_IP, peerIp)
                putExtra(EXTRA_PROFILE_ID, profile.id)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopScreenShare(context: Context) {
            val intent = Intent(context, SnopxCallService::class.java).apply {
                action = ACTION_STOP_SCREEN_SHARE
            }
            runCatching { context.startService(intent) }
        }

        fun stopCall(context: Context) {
            val intent = Intent(context, SnopxCallService::class.java).apply {
                action = ACTION_STOP_CALL
            }
            runCatching { context.startService(intent) }
        }
    }
}
