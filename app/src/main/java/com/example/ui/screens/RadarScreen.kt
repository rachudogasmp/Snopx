package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppPreferences
import com.example.data.PeerDevice
import com.example.network.NetworkUtils
import com.example.ui.components.PeerAvatar
import com.example.ui.components.PingBadge
import com.example.ui.components.SnopxBrandHeader
import com.example.ui.components.SnopxDrawableImage
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonPulse
import com.example.ui.theme.GraphiteCard
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningAmber

@Composable
fun RadarScreen(
    preferences: AppPreferences,
    localIp: String?,
    isWifiActive: Boolean,
    isScanning: Boolean,
    peers: List<PeerDevice>,
    onScan: () -> Unit,
    onAddManualPeer: (ip: String, name: String) -> Unit,
    onOpenChat: (peerId: String) -> Unit,
    onVoiceCall: (peerId: String) -> Unit,
    onVideoCall: (peerId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showConnectDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        SnopxBrandHeader(
            title = stringResource(R.string.radar_title),
            isWifiActive = isWifiActive,
            performanceProfile = preferences.performanceProfile,
            trailing = {
                IconButton(
                    onClick = onScan,
                    modifier = Modifier.testTag("radar_refresh_icon_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.radar_scan_now),
                        tint = if (isScanning) CrimsonPulse else TextPrimary
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "radar_hero") {
                RadarHeroCard(
                    localIp = localIp,
                    isWifiActive = isWifiActive,
                    isScanning = isScanning,
                    reduceAnimations = preferences.reduceAnimations,
                    onCopyIp = {
                        if (!localIp.isNullOrBlank()) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("SnOpX IP", localIp))
                            Toast.makeText(context, R.string.radar_copied_ip, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onScan = onScan,
                    onDirectConnect = { showConnectDialog = true }
                )
            }

            item(key = "peers_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.radar_nearby_friends, peers.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    if (isScanning) {
                        Text(
                            text = stringResource(R.string.radar_scanning),
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonBright
                        )
                    }
                }
            }

            if (peers.isEmpty()) {
                item(key = "radar_empty") {
                    EmptyRadarCard(
                        onDirectConnect = { showConnectDialog = true }
                    )
                }
            } else {
                items(items = peers, key = { it.deviceId }) { peer ->
                    PeerCard(
                        peer = peer,
                        onChat = { onOpenChat(peer.deviceId) },
                        onVoiceCall = { onVoiceCall(peer.deviceId) },
                        onVideoCall = { onVideoCall(peer.deviceId) }
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showConnectDialog) {
        DirectConnectDialog(
            onDismiss = { showConnectDialog = false },
            onConnect = { ip, name ->
                onAddManualPeer(ip, name)
                showConnectDialog = false
            }
        )
    }
}

@Composable
private fun RadarHeroCard(
    localIp: String?,
    isWifiActive: Boolean,
    isScanning: Boolean,
    reduceAnimations: Boolean,
    onCopyIp: () -> Unit,
    onScan: () -> Unit,
    onDirectConnect: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CharcoalPanel),
        border = BorderStroke(1.dp, CrimsonPulse.copy(alpha = 0.35f))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            SnopxDrawableImage(
                drawableRes = R.drawable.img_radar_banner,
                contentDescription = stringResource(R.string.radar_title),
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.58f)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                VoidBlack.copy(alpha = 0.55f),
                                VoidBlack.copy(alpha = 0.88f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        PulsingRadarIcon(
                            isWifiActive = isWifiActive,
                            reduceAnimations = reduceAnimations
                        )
                        Column {
                            Text(
                                text = stringResource(
                                    if (isWifiActive) R.string.radar_wifi_connected else R.string.radar_wifi_waiting
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isWifiActive) OnlineEmerald else WarningAmber
                            )
                            Text(
                                text = stringResource(R.string.radar_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = VoidBlack.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, CarbonBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isWifiActive) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                                contentDescription = null,
                                tint = CrimsonBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.radar_your_ip),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                Text(
                                    text = localIp ?: "—",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary
                                )
                            }
                        }
                        IconButton(
                            onClick = onCopyIp,
                            enabled = !localIp.isNullOrBlank(),
                            modifier = Modifier.testTag("copy_ip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = stringResource(R.string.action_copy),
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onScan,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("radar_scan_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CrimsonPulse,
                            contentColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Radar,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (isScanning) R.string.radar_scanning else R.string.radar_scan_now),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(
                        onClick = onDirectConnect,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("radar_direct_ip_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = GraphiteCard,
                            contentColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddLink,
                            contentDescription = null,
                            tint = CrimsonBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.radar_direct_connect),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PulsingRadarIcon(
    isWifiActive: Boolean,
    reduceAnimations: Boolean
) {
    val pulseScale = if (reduceAnimations || !isWifiActive) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "radarPulse")
        val v by transition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "radarScale"
        )
        v
    }

    Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        if (!reduceAnimations && isWifiActive) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .border(1.5.dp, CrimsonPulse.copy(alpha = (1.3f - pulseScale).coerceIn(0f, 0.7f)), CircleShape)
            )
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(CrimsonContainer)
                .border(1.dp, CrimsonPulse.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Radar,
                contentDescription = null,
                tint = CrimsonBright,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PeerCard(
    peer: PeerDevice,
    onChat: () -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("peer_card_${peer.deviceId}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CharcoalPanel),
        border = BorderStroke(1.dp, if (peer.isSharingScreen) CrimsonPulse else CarbonBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PeerAvatar(name = peer.name, isOnline = peer.isOnline)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = peer.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (peer.isLowEndMode) {
                        Surface(
                            color = CrimsonContainer,
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.radar_lite_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonBright,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = peer.ipAddress,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    PingBadge(latencyMs = peer.latencyMs)
                }
                if (peer.isInCall || peer.isSharingScreen) {
                    Text(
                        text = stringResource(
                            if (peer.isSharingScreen) R.string.radar_status_sharing else R.string.radar_status_in_call
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonBright,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onChat,
                    modifier = Modifier.testTag("peer_chat_button_${peer.deviceId}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = stringResource(R.string.action_chat),
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onVoiceCall,
                    modifier = Modifier.testTag("peer_voice_button_${peer.deviceId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = stringResource(R.string.action_voice_call),
                        tint = OnlineEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onVideoCall,
                    modifier = Modifier.testTag("peer_video_button_${peer.deviceId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = stringResource(R.string.action_video_call),
                        tint = CrimsonPulse,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyRadarCard(onDirectConnect: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CharcoalPanel),
        border = BorderStroke(1.dp, CarbonBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SnopxDrawableImage(
                drawableRes = R.drawable.img_empty_radar,
                contentDescription = stringResource(R.string.radar_empty_title),
                modifier = Modifier
                    .size(132.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
            Text(
                text = stringResource(R.string.radar_empty_title),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.radar_empty_body),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            OutlinedButton(
                onClick = onDirectConnect,
                border = BorderStroke(1.dp, CrimsonPulse),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("empty_direct_connect_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.AddLink,
                    contentDescription = null,
                    tint = CrimsonBright,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.radar_direct_connect),
                    color = CrimsonBright
                )
            }
        }
    }
}

@Composable
private fun DirectConnectDialog(
    onDismiss: () -> Unit,
    onConnect: (ip: String, name: String) -> Unit
) {
    var ip by remember { mutableStateOf("192.168.") }
    var name by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalPanel,
        title = {
            Text(
                text = stringResource(R.string.radar_connect_dialog_title),
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = ip,
                    onValueChange = {
                        ip = it
                        showError = false
                    },
                    label = { Text(stringResource(R.string.radar_connect_ip_label)) },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.radar_invalid_ip), color = CrimsonBright) }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_ip_input")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.radar_connect_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (NetworkUtils.isValidIpv4(ip)) {
                        onConnect(ip.trim(), name.trim())
                    } else {
                        showError = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPulse),
                modifier = Modifier.testTag("direct_connect_confirm_button")
            ) {
                Text(stringResource(R.string.radar_connect_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = TextSecondary)
            }
        }
    )
}
