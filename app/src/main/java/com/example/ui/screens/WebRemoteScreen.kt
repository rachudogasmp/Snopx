package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppPreferences
import com.example.data.SnopxPorts
import com.example.network.RemoteInvite
import com.example.network.RemoteInviteCodec
import com.example.network.WebPortalState
import com.example.ui.components.SnopxBrandHeader
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonPulse
import com.example.ui.theme.GraphiteCard
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningAmber

@Composable
fun WebRemoteScreen(
    preferences: AppPreferences,
    localIp: String?,
    isWifiActive: Boolean,
    webState: WebPortalState,
    onToggleWebPortal: (Boolean) -> Unit,
    onToggleRequirePin: (Boolean) -> Unit,
    onRegeneratePin: () -> Unit,
    onJoinRemoteInvite: (RemoteInvite) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val baseHost = localIp?.takeIf { it.isNotBlank() } ?: "127.0.0.1"
    val portalUrl = remember(baseHost, webState.port, webState.requirePin, webState.pin) {
        if (webState.requirePin) "http://$baseHost:${webState.port}/?pin=${webState.pin}"
        else "http://$baseHost:${webState.port}"
    }

    var customRemoteHost by remember(localIp) { mutableStateOf(localIp.orEmpty()) }
    var joinInput by remember { mutableStateOf("") }
    var joinError by remember { mutableStateOf(false) }

    val myInviteCode = remember(customRemoteHost, preferences.nickname, webState.port) {
        val host = customRemoteHost.trim().ifBlank { baseHost }
        RemoteInviteCodec.encode(
            RemoteInvite(
                host = host,
                tcpPort = SnopxPorts.TCP_CONTROL,
                webPort = webState.port,
                name = preferences.nickname
            )
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        SnopxBrandHeader(
            title = stringResource(R.string.web_title),
            isWifiActive = isWifiActive,
            performanceProfile = preferences.performanceProfile
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Embedded Browser Web Portal Card
            item(key = "web_portal_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = CharcoalPanel),
                    border = BorderStroke(
                        1.dp,
                        if (webState.isRunning) OnlineEmerald.copy(alpha = 0.6f) else CrimsonPulse.copy(alpha = 0.35f)
                    )
                ) {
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
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (webState.isRunning) OnlineEmerald.copy(alpha = 0.16f) else CrimsonContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Language,
                                        contentDescription = null,
                                        tint = if (webState.isRunning) OnlineEmerald else CrimsonBright
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.web_portal_section),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = stringResource(
                                            if (webState.isRunning) R.string.web_portal_running
                                            else R.string.web_portal_stopped
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (webState.isRunning) OnlineEmerald else TextSecondary
                                    )
                                }
                            }
                            if (webState.isRunning) {
                                Surface(
                                    color = OnlineEmerald.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.web_portal_visitors, webState.activeVisitors),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OnlineEmerald,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.web_portal_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        // URL Box
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = VoidBlack,
                            border = BorderStroke(1.dp, CarbonBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = portalUrl,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (webState.isRunning) OnlineEmerald else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        copyToClipboard(context, "SnOpX Web", portalUrl)
                                        Toast.makeText(context, R.string.web_url_copied, Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.testTag("web_copy_url_button")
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

                        // Primary Start/Stop + Open/Share buttons
                        Button(
                            onClick = { onToggleWebPortal(!webState.isRunning) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (webState.isRunning) GraphiteCard else CrimsonPulse
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("web_toggle_server_button")
                        ) {
                            Text(
                                text = stringResource(
                                    if (webState.isRunning) R.string.web_portal_stop
                                    else R.string.web_portal_start
                                )
                            )
                        }

                        if (webState.isRunning) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        val openUrl = if (webState.requirePin) {
                                            "http://127.0.0.1:${webState.port}/?pin=${webState.pin}"
                                        } else {
                                            "http://127.0.0.1:${webState.port}"
                                        }
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(openUrl)))
                                        }
                                    },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = GraphiteCard,
                                        contentColor = TextPrimary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("web_open_browser_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.OpenInBrowser,
                                        contentDescription = null,
                                        tint = OnlineEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.web_portal_open))
                                }

                                FilledTonalButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "SnOpX Chat Web: $portalUrl")
                                        }
                                        runCatching { context.startActivity(Intent.createChooser(share, "SnOpX Chat")) }
                                    },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = GraphiteCard,
                                        contentColor = TextPrimary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("web_share_url_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = null,
                                        tint = CrimsonBright,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.web_portal_share))
                                }
                            }
                        }

                        // PIN Security Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = CrimsonBright,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.web_portal_pin_toggle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                            }
                            Switch(
                                checked = webState.requirePin,
                                onCheckedChange = onToggleRequirePin,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = TextPrimary,
                                    checkedTrackColor = CrimsonPulse,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = GraphiteCard
                                ),
                                modifier = Modifier.testTag("web_pin_switch")
                            )
                        }

                        if (webState.requirePin) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.web_portal_pin_label, webState.pin),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = WarningAmber
                                )
                                FilledTonalButton(
                                    onClick = onRegeneratePin,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = CrimsonContainer,
                                        contentColor = CrimsonBright
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("web_regen_pin_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.web_portal_new_pin))
                                }
                            }
                        }
                    }
                }
            }

            // Join Remote Friend Card
            item(key = "remote_join_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = CharcoalPanel),
                    border = BorderStroke(1.dp, CarbonBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Public,
                                contentDescription = null,
                                tint = CrimsonPulse,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.remote_join_section),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = stringResource(R.string.remote_join_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = joinInput,
                            onValueChange = {
                                joinInput = it
                                joinError = false
                            },
                            label = { Text(stringResource(R.string.remote_join_input_label)) },
                            singleLine = true,
                            isError = joinError,
                            supportingText = if (joinError) {
                                { Text(stringResource(R.string.remote_invalid_code), color = CrimsonBright) }
                            } else null,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CrimsonPulse,
                                unfocusedBorderColor = CarbonBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("remote_join_input")
                        )
                        Button(
                            onClick = {
                                val decoded = RemoteInviteCodec.decode(joinInput)
                                if (decoded != null) {
                                    onJoinRemoteInvite(decoded)
                                    joinInput = ""
                                } else {
                                    joinError = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPulse),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("remote_join_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Link,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.remote_join_button))
                        }
                    }
                }
            }

            // My Remote Invite Code Card
            item(key = "remote_my_code_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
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
                            text = stringResource(R.string.remote_my_code_section),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.remote_my_code_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = customRemoteHost,
                            onValueChange = { customRemoteHost = it.take(100) },
                            label = { Text(stringResource(R.string.remote_host_label)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CrimsonPulse,
                                unfocusedBorderColor = CarbonBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("remote_host_input")
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = VoidBlack,
                            border = BorderStroke(1.dp, CarbonBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = myInviteCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CrimsonBright,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        copyToClipboard(context, "SnOpX Code", myInviteCode)
                                        Toast.makeText(context, R.string.remote_code_copied, Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.testTag("copy_invite_code_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = stringResource(R.string.action_copy),
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, myInviteCode)
                                        }
                                        runCatching { context.startActivity(Intent.createChooser(share, "SnOpX Code")) }
                                    },
                                    modifier = Modifier.testTag("share_invite_code_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = stringResource(R.string.web_portal_share),
                                        tint = CrimsonBright,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Honest direct-connection info note
            item(key = "remote_note") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CrimsonContainer.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, CrimsonPulse.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = CrimsonBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.remote_no_cloud_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}
