package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppPreferences
import com.example.data.CallSessionState
import com.example.data.PeerDevice
import com.example.ui.components.PingBadge
import com.example.ui.components.SnopxBrandHeader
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

@Composable
fun LiveHubScreen(
    preferences: AppPreferences,
    isWifiActive: Boolean,
    peers: List<PeerDevice>,
    selectedPeerId: String?,
    callState: CallSessionState,
    localScreenPreview: Bitmap?,
    remoteScreenFrame: Bitmap?,
    onSelectPeer: (String) -> Unit,
    onStartVoiceCall: (peerId: String) -> Unit,
    onStartVideoCall: (peerId: String) -> Unit,
    onStartScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onOpenActiveCall: () -> Unit,
    onOpenRadar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTarget = peers.firstOrNull { it.deviceId == selectedPeerId } ?: peers.firstOrNull()

    Column(modifier = modifier.fillMaxSize()) {
        SnopxBrandHeader(
            title = stringResource(R.string.live_title),
            isWifiActive = isWifiActive,
            performanceProfile = preferences.performanceProfile
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (callState.isInSession) {
                item(key = "active_live_banner") {
                    ActiveSessionMonitorCard(
                        callState = callState,
                        preview = remoteScreenFrame ?: localScreenPreview,
                        onOpenCall = onOpenActiveCall,
                        onStopShare = onStopScreenShare
                    )
                }
            }

            item(key = "peer_selector") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CharcoalPanel),
                    border = BorderStroke(1.dp, CarbonBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.live_select_peer),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        if (peers.isEmpty()) {
                            Text(
                                text = stringResource(R.string.live_no_peer_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Button(
                                onClick = onOpenRadar,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPulse),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("live_open_radar_button")
                            ) {
                                Text(stringResource(R.string.nav_radar))
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                peers.forEach { peer ->
                                    val isSelected = activeTarget?.deviceId == peer.deviceId
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { onSelectPeer(peer.deviceId) },
                                        label = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = peer.name,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                PingBadge(latencyMs = peer.latencyMs)
                                            }
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = TextPrimary,
                                            containerColor = GraphiteCard,
                                            labelColor = TextSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSelected,
                                            borderColor = CarbonBorder,
                                            selectedBorderColor = CrimsonPulse
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "quick_actions") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveActionCard(
                        title = stringResource(R.string.live_quick_screen),
                        subtitle = stringResource(R.string.live_subtitle),
                        icon = if (callState.isSharingScreen) Icons.Filled.StopScreenShare else Icons.Filled.ScreenShare,
                        accent = CrimsonPulse,
                        enabled = activeTarget != null || callState.isInSession,
                        testTag = "live_screen_share_card",
                        onClick = {
                            if (callState.isSharingScreen) onStopScreenShare()
                            else onStartScreenShare()
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiveCompactActionTile(
                            title = stringResource(R.string.live_quick_voice),
                            icon = Icons.Filled.Call,
                            accent = OnlineEmerald,
                            enabled = activeTarget != null,
                            testTag = "live_voice_call_card",
                            modifier = Modifier.weight(1f),
                            onClick = { activeTarget?.let { onStartVoiceCall(it.deviceId) } }
                        )
                        LiveCompactActionTile(
                            title = stringResource(R.string.live_quick_video),
                            icon = Icons.Filled.Videocam,
                            accent = CrimsonBright,
                            enabled = activeTarget != null,
                            testTag = "live_video_call_card",
                            modifier = Modifier.weight(1f),
                            onClick = { activeTarget?.let { onStartVideoCall(it.deviceId) } }
                        )
                    }
                }
            }

            item(key = "gaming_bg_info") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CharcoalPanel),
                    border = BorderStroke(1.dp, CrimsonPulse.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CrimsonContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SportsEsports,
                                contentDescription = null,
                                tint = CrimsonBright,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.live_bg_mode_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.live_bg_mode_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PictureInPictureAlt,
                                    contentDescription = null,
                                    tint = OnlineEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(
                                        if (preferences.autoPip) R.string.settings_auto_pip
                                        else R.string.action_pip_mode
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnlineEmerald
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ActiveSessionMonitorCard(
    callState: CallSessionState,
    preview: Bitmap?,
    onOpenCall: () -> Unit,
    onStopShare: () -> Unit
) {
    val imageBitmap = remember(preview) { preview?.asImageBitmap() }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenCall),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CrimsonContainer),
        border = BorderStroke(1.dp, CrimsonPulse)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = CrimsonPulse,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.live_active_banner),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.live_fps_badge, callState.remoteFps),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary
                )
            }
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = stringResource(R.string.live_quick_screen),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = callState.peerName.ifBlank { callState.peerIp },
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (callState.isSharingScreen) {
                        Button(
                            onClick = onStopShare,
                            colors = ButtonDefaults.buttonColors(containerColor = GraphiteCard),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(stringResource(R.string.action_stop_share))
                        }
                    }
                    Button(
                        onClick = onOpenCall,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPulse),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(stringResource(R.string.action_return_call))
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) CharcoalPanel else CharcoalPanel.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, if (enabled) accent.copy(alpha = 0.65f) else CarbonBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            accent.copy(alpha = if (enabled) 0.22f else 0.05f),
                            Color.Transparent
                        )
                    )
                )
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (enabled) 1f else 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = TextPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) TextPrimary else TextSecondary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LiveCompactActionTile(
    title: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) CharcoalPanel else CharcoalPanel.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, if (enabled) accent.copy(alpha = 0.55f) else CarbonBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (enabled) 0.18f else 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (enabled) accent else TextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
