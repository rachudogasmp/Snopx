package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppLanguage
import com.example.data.AppPreferences
import com.example.data.PerformanceProfile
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

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    isWifiActive: Boolean,
    onSaveNickname: (String) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectPerformance: (PerformanceProfile) -> Unit,
    onToggleReduceAnimations: (Boolean) -> Unit,
    onToggleAutoPip: (Boolean) -> Unit,
    onToggleSpeakerDefault: (Boolean) -> Unit,
    onClearAllChats: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nicknameDraft by remember(preferences.nickname) { mutableStateOf(preferences.nickname) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        SnopxBrandHeader(
            title = stringResource(R.string.settings_title),
            isWifiActive = isWifiActive,
            performanceProfile = preferences.performanceProfile
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Player Profile
            item(key = "profile") {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_profile_section),
                    icon = Icons.Filled.Person
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = nicknameDraft,
                            onValueChange = { nicknameDraft = it.take(24) },
                            label = { Text(stringResource(R.string.settings_nickname_label)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CrimsonPulse,
                                unfocusedBorderColor = CarbonBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("nickname_input")
                        )
                        Button(
                            onClick = { onSaveNickname(nicknameDraft) },
                            enabled = nicknameDraft.isNotBlank() && nicknameDraft.trim() != preferences.nickname,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPulse),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("save_nickname_button")
                        ) {
                            Text(stringResource(R.string.action_save))
                        }
                    }
                    Text(
                        text = stringResource(R.string.settings_device_id, preferences.deviceId),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            // Language Selector
            item(key = "language") {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_language_section),
                    icon = Icons.Filled.Language
                ) {
                    val items = listOf(
                        AppLanguage.ARABIC to R.string.settings_lang_ar,
                        AppLanguage.ENGLISH to R.string.settings_lang_en,
                        AppLanguage.FRENCH to R.string.settings_lang_fr,
                        AppLanguage.SPANISH to R.string.settings_lang_es,
                        AppLanguage.SYSTEM to R.string.settings_lang_system
                    )
                    items.forEach { (lang, labelRes) ->
                        val selected = preferences.language == lang
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLanguage(lang) }
                                .padding(vertical = 4.dp)
                                .testTag("lang_option_${lang.code}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSelectLanguage(lang) },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = CrimsonPulse,
                                    unselectedColor = TextSecondary
                                )
                            )
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (selected) TextPrimary else TextSecondary
                            )
                        }
                    }
                }
            }

            // Low-End Device Performance Mode
            item(key = "performance") {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_perf_section),
                    subtitle = stringResource(R.string.settings_perf_subtitle),
                    icon = Icons.Filled.Speed
                ) {
                    PerformanceOptionRow(
                        title = stringResource(R.string.perf_ultra_lite_title),
                        desc = stringResource(R.string.perf_ultra_lite_desc),
                        selected = preferences.performanceProfile == PerformanceProfile.ULTRA_LITE,
                        testTag = "perf_ultra_lite",
                        onClick = { onSelectPerformance(PerformanceProfile.ULTRA_LITE) }
                    )
                    PerformanceOptionRow(
                        title = stringResource(R.string.perf_balanced_title),
                        desc = stringResource(R.string.perf_balanced_desc),
                        selected = preferences.performanceProfile == PerformanceProfile.BALANCED,
                        testTag = "perf_balanced",
                        onClick = { onSelectPerformance(PerformanceProfile.BALANCED) }
                    )
                    PerformanceOptionRow(
                        title = stringResource(R.string.perf_hd_title),
                        desc = stringResource(R.string.perf_hd_desc),
                        selected = preferences.performanceProfile == PerformanceProfile.GAMING_HD,
                        testTag = "perf_hd",
                        onClick = { onSelectPerformance(PerformanceProfile.GAMING_HD) }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_reduce_anim),
                        desc = stringResource(R.string.settings_reduce_anim_desc),
                        checked = preferences.reduceAnimations,
                        onCheckedChange = onToggleReduceAnimations,
                        testTag = "toggle_reduce_anim"
                    )
                }
            }

            // Background Gaming Mode
            item(key = "gaming") {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_gaming_section),
                    icon = Icons.Filled.SportsEsports
                ) {
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_auto_pip),
                        desc = stringResource(R.string.settings_auto_pip_desc),
                        checked = preferences.autoPip,
                        onCheckedChange = onToggleAutoPip,
                        testTag = "toggle_auto_pip"
                    )
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_speaker_default),
                        desc = stringResource(R.string.settings_speaker_default_desc),
                        checked = preferences.speakerDefault,
                        onCheckedChange = onToggleSpeakerDefault,
                        testTag = "toggle_speaker_default"
                    )
                }
            }

            // Network & Storage
            item(key = "network") {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_network_section),
                    icon = Icons.Filled.Router
                ) {
                    Text(
                        text = stringResource(R.string.settings_ports_info),
                        style = MaterialTheme.typography.labelMedium,
                        color = OnlineEmerald
                    )
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        border = BorderStroke(1.dp, CrimsonPulse),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_all_chats_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteForever,
                            contentDescription = null,
                            tint = CrimsonBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_clear_all_chats),
                            color = CrimsonBright
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = CharcoalPanel,
            title = { Text(stringResource(R.string.chat_clear_confirm_title), color = TextPrimary) },
            text = { Text(stringResource(R.string.chat_clear_confirm_body), color = TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAllChats()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = CrimsonBright)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.action_cancel), color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CrimsonPulse,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun PerformanceOptionRow(
    title: String,
    desc: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) CrimsonContainer else GraphiteCard
        ),
        border = BorderStroke(1.dp, if (selected) CrimsonPulse else CarbonBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (title.contains("Lite", ignoreCase = true) || title.contains("فائق")) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = CrimsonBright,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                }
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = CrimsonPulse,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TextPrimary,
                checkedTrackColor = CrimsonPulse,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = GraphiteCard
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
