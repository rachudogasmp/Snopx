package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.CallPhase
import com.example.data.CallSessionState
import com.example.data.PerformanceProfile
import com.example.media.CameraFrameEncoder
import com.example.service.SnopxCallService
import com.example.ui.components.PeerAvatar
import com.example.ui.components.PingBadge
import com.example.ui.components.SnopxDrawableImage
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonPulse
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.concurrent.Executors

@Composable
fun ActiveCallScreen(
    callState: CallSessionState,
    performanceProfile: PerformanceProfile,
    remoteVideoFrame: Bitmap?,
    remoteScreenFrame: Bitmap?,
    localScreenPreview: Bitmap?,
    isInPipMode: Boolean,
    hasCameraPermission: Boolean,
    onMinimize: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onEndCall: () -> Unit
) {
    // Back button minimizes call so it keeps running live in background!
    BackHandler(onBack = onMinimize)

    var elapsedSeconds by remember(callState.startedAtMs) { mutableLongStateOf(0L) }
    LaunchedEffect(callState.phase, callState.startedAtMs) {
        if (callState.phase == CallPhase.ACTIVE && callState.startedAtMs > 0L) {
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - callState.startedAtMs) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        }
    }

    val activeRemoteBitmap = when {
        callState.isPeerSharingScreen && remoteScreenFrame != null -> remoteScreenFrame
        remoteVideoFrame != null -> remoteVideoFrame
        callState.isSharingScreen && localScreenPreview != null -> localScreenPreview
        else -> null
    }
    val remoteImageBitmap = remember(activeRemoteBitmap) { activeRemoteBitmap?.asImageBitmap() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
    ) {
        // Atmospheric matte carbon-fiber & crimson backdrop
        SnopxDrawableImage(
            drawableRes = R.drawable.img_live_standby,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (remoteImageBitmap != null) 0.25f else 0.9f)
        )

        // Main remote video or live screen share canvas
        if (remoteImageBitmap != null) {
            Image(
                bitmap = remoteImageBitmap,
                contentDescription = stringResource(R.string.live_quick_screen),
                contentScale = if (callState.isPeerSharingScreen || callState.isSharingScreen) {
                    ContentScale.Fit
                } else {
                    ContentScale.Crop
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Centered audio-only / waiting card
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PeerAvatar(
                    name = callState.peerName.ifBlank { callState.peerIp },
                    isOnline = true,
                    size = if (isInPipMode) 56.dp else 104.dp
                )
                if (!isInPipMode) {
                    Text(
                        text = callState.peerName.ifBlank { callState.peerIp },
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = when (callState.phase) {
                            CallPhase.OUTGOING_RINGING -> stringResource(R.string.live_call_ringing, callState.peerName)
                            CallPhase.INCOMING_RINGING -> stringResource(R.string.live_call_incoming)
                            CallPhase.ACTIVE -> if (callState.isPeerCameraOn) {
                                stringResource(R.string.live_cam_waiting)
                            } else {
                                stringResource(R.string.live_voice_active)
                            }
                            CallPhase.IDLE -> ""
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        // Local CameraX preview + UDP JPEG encoder (runs smoothly in corner when camera is ON)
        if (callState.isLocalCameraOn && hasCameraPermission && callState.phase == CallPhase.ACTIVE && !isInPipMode) {
            LocalCameraPreviewTile(
                isFrontCamera = callState.isFrontCamera,
                profile = performanceProfile,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 72.dp, end = 14.dp)
                    .size(width = 104.dp, height = 142.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, CrimsonPulse, RoundedCornerShape(16.dp))
            )
        }

        // Hide chrome overlays when inside compact Picture-in-Picture mode during gaming
        if (!isInPipMode) {
            // Top Telemetry Bar
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(VoidBlack.copy(alpha = 0.85f), Color.Transparent))
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onMinimize,
                        modifier = Modifier.testTag("call_minimize_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.action_back),
                            tint = TextPrimary
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = callState.peerName.ifBlank { callState.peerIp },
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = formatDuration(elapsedSeconds),
                                style = MaterialTheme.typography.labelSmall,
                                color = OnlineEmerald
                            )
                            PingBadge(latencyMs = callState.latencyMs)
                            Text(
                                text = stringResource(R.string.live_fps_badge, callState.remoteFps),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Text(
                                text = stringResource(R.string.live_kbps_badge, callState.bandwidthKbps),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onEnterPip,
                        modifier = Modifier.testTag("call_pip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureInPictureAlt,
                            contentDescription = stringResource(R.string.action_pip_mode),
                            tint = CrimsonBright
                        )
                    }
                }
            }

            // Live Sharing Status Pill
            if (callState.isSharingScreen || callState.isPeerSharingScreen) {
                Surface(
                    color = CrimsonContainer,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, CrimsonPulse),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 108.dp)
                ) {
                    Text(
                        text = if (callState.isSharingScreen) {
                            stringResource(R.string.live_sharing_you)
                        } else {
                            stringResource(R.string.live_viewing_peer, callState.peerName)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Bottom Control Dock
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, VoidBlack.copy(alpha = 0.94f)))
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = CharcoalPanel.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, CrimsonPulse.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleMute,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = if (callState.isMuted) CrimsonContainer else Color.Transparent,
                                contentColor = if (callState.isMuted) CrimsonBright else TextPrimary
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("call_mute_button")
                        ) {
                            Icon(
                                imageVector = if (callState.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = stringResource(if (callState.isMuted) R.string.action_unmute else R.string.action_mute)
                            )
                        }

                        IconButton(
                            onClick = onToggleCamera,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = if (callState.isLocalCameraOn) CrimsonContainer else Color.Transparent,
                                contentColor = if (callState.isLocalCameraOn) CrimsonBright else TextPrimary
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("call_camera_button")
                        ) {
                            Icon(
                                imageVector = if (callState.isLocalCameraOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                                contentDescription = stringResource(if (callState.isLocalCameraOn) R.string.action_camera_off else R.string.action_camera_on)
                            )
                        }

                        if (callState.isLocalCameraOn) {
                            IconButton(
                                onClick = onFlipCamera,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("call_flip_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Cameraswitch,
                                    contentDescription = stringResource(R.string.action_flip_camera),
                                    tint = TextPrimary
                                )
                            }
                        }

                        IconButton(
                            onClick = onToggleScreenShare,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = if (callState.isSharingScreen) CrimsonPulse else Color.Transparent,
                                contentColor = TextPrimary
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("call_screen_share_button")
                        ) {
                            Icon(
                                imageVector = if (callState.isSharingScreen) Icons.Filled.StopScreenShare else Icons.Filled.ScreenShare,
                                contentDescription = stringResource(
                                    if (callState.isSharingScreen) R.string.action_stop_share else R.string.action_share_screen
                                )
                            )
                        }

                        IconButton(
                            onClick = onToggleSpeaker,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = if (callState.isSpeakerOn) OnlineEmerald.copy(alpha = 0.2f) else Color.Transparent,
                                contentColor = if (callState.isSpeakerOn) OnlineEmerald else TextPrimary
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("call_speaker_button")
                        ) {
                            Icon(
                                imageVector = if (callState.isSpeakerOn) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                                contentDescription = stringResource(
                                    if (callState.isSpeakerOn) R.string.action_speaker else R.string.action_earpiece
                                )
                            )
                        }

                        IconButton(
                            onClick = onEndCall,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = CrimsonPulse,
                                contentColor = TextPrimary
                            ),
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .testTag("call_end_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CallEnd,
                                contentDescription = stringResource(R.string.action_end_call)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalCameraPreviewTile(
    isFrontCamera: Boolean,
    profile: PerformanceProfile,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context) }

    DisposableEffect(isFrontCamera, profile) {
        val future = ProcessCameraProvider.getInstance(context)
        var lastSent = 0L
        val minInterval = (1000L / profile.videoFps.coerceAtLeast(1))

        val listener = Runnable {
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build().apply {
                        setAnalyzer(analysisExecutor) { proxy ->
                            try {
                                val now = System.currentTimeMillis()
                                if (now - lastSent >= minInterval) {
                                    lastSent = now
                                    val jpeg = CameraFrameEncoder.encodeToJpeg(
                                        image = proxy,
                                        profile = profile,
                                        mirrorHorizontal = isFrontCamera
                                    )
                                    if (jpeg != null) {
                                        SnopxCallService.instance?.sendCameraFrame(jpeg)
                                    }
                                }
                            } finally {
                                proxy.close()
                            }
                        }
                    }
                val selector = if (isFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            }
        }
        future.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            if (future.isDone) {
                runCatching { future.get().unbindAll() }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

private fun formatDuration(totalSec: Long): String {
    val mins = totalSec / 60
    val secs = totalSec % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
