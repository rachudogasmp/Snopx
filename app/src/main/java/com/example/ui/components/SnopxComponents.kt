package com.example.ui.components

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CallSessionState
import com.example.data.PerformanceProfile
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonPulse
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun SnopxBrandHeader(
    title: String,
    isWifiActive: Boolean,
    performanceProfile: PerformanceProfile,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.linearGradient(listOf(CrimsonPulse, CrimsonDeep))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "SX",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = TextPrimary
                )
            }
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = DisplayFontFamily
                        ),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isWifiActive) OnlineEmerald else WarningAmber)
                    )
                }
                if (performanceProfile == PerformanceProfile.ULTRA_LITE) {
                    Text(
                        text = stringResource(R.string.perf_ultra_lite_title),
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonBright
                    )
                }
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun PeerAvatar(
    name: String,
    isOnline: Boolean,
    size: Dp = 46.dp,
    modifier: Modifier = Modifier
) {
    val initials = name
        .replace("SnOpX-", "")
        .trim()
        .take(2)
        .uppercase()
        .ifBlank { "SX" }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(CrimsonContainer, CharcoalPanel)
                    )
                )
                .border(
                    width = 1.5.dp,
                    color = if (isOnline) CrimsonPulse else CarbonBorder,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = TextPrimary
            )
        }
        if (isOnline) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(OnlineEmerald)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
            )
        }
    }
}

@Composable
fun PingBadge(latencyMs: Int, modifier: Modifier = Modifier) {
    if (latencyMs <= 0) return
    val color = when {
        latencyMs < 25 -> OnlineEmerald
        latencyMs < 80 -> WarningAmber
        else -> CrimsonBright
    }
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(0.8.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = stringResource(R.string.radar_ping_ms, latencyMs),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun MiniActiveCallBar(
    callState: CallSessionState,
    reduceAnimations: Boolean,
    onOpenCall: () -> Unit,
    onToggleMute: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dotColor: Color = if (reduceAnimations) {
        CrimsonPulse
    } else {
        val transition = rememberInfiniteTransition(label = "liveDot")
        val animated by transition.animateColor(
            initialValue = CrimsonPulse,
            targetValue = CrimsonBright.copy(alpha = 0.35f),
            animationSpec = infiniteRepeatable(
                animation = tween(750, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "liveDotColor"
        )
        animated
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable(onClick = onOpenCall)
            .testTag("mini_call_bar"),
        shape = RoundedCornerShape(16.dp),
        color = CrimsonContainer,
        border = BorderStroke(1.dp, CrimsonPulse.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (callState.isSharingScreen) Icons.Filled.ScreenShare else Icons.Filled.FiberManualRecord,
                contentDescription = stringResource(R.string.live_call_live),
                tint = dotColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = callState.peerName.ifBlank { callState.peerIp },
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        callState.isSharingScreen -> stringResource(R.string.live_sharing_you)
                        else -> stringResource(R.string.live_voice_active)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("mini_call_mute_button")
            ) {
                Icon(
                    imageVector = if (callState.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = stringResource(if (callState.isMuted) R.string.action_unmute else R.string.action_mute),
                    tint = if (callState.isMuted) CrimsonBright else TextPrimary
                )
            }
            IconButton(
                onClick = onEndCall,
                modifier = Modifier.testTag("mini_call_end_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CallEnd,
                    contentDescription = stringResource(R.string.action_end_call),
                    tint = CrimsonPulse
                )
            }
        }
    }
}

@Composable
fun SnopxDrawableImage(
    drawableRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(drawableRes)
    } else {
        null
    }
    AsyncImage(
        model = drawableRes,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = previewPainter,
        contentScale = contentScale,
        modifier = modifier
    )
}
