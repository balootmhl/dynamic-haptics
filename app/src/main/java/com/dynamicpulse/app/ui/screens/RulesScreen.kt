package com.dynamicpulse.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dynamicpulse.app.data.AppConfigState
import com.dynamicpulse.app.model.AppNotificationRule
import com.dynamicpulse.app.model.ContactHapticRule
import com.dynamicpulse.app.model.ContactMatchMode
import com.dynamicpulse.app.model.HapticPattern
import com.dynamicpulse.app.model.InstalledAppInfo
import com.dynamicpulse.app.model.NotificationSettings
import com.dynamicpulse.app.ui.components.LabeledSlider
import com.dynamicpulse.app.ui.components.PatternPickerRow
import com.dynamicpulse.app.ui.components.SectionCard
import com.dynamicpulse.app.ui.components.SettingToggleRow
import com.dynamicpulse.app.util.SystemPermissionsStatus
import com.dynamicpulse.app.util.SystemStatusHelper
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun RulesScreen(
    config: AppConfigState,
    systemStatus: SystemPermissionsStatus,
    installedApps: List<InstalledAppInfo>,
    onUpdateNotificationSettings: ((NotificationSettings) -> NotificationSettings) -> Unit,
    onUpsertAppRule: (AppNotificationRule) -> Unit,
    onRemoveAppRule: (String) -> Unit,
    onUpsertContactRule: (ContactHapticRule) -> Unit,
    onRemoveContactRule: (String) -> Unit,
    onTestPattern: (HapticPattern) -> Unit
) {
    val context = LocalContext.current
    val settings = config.notificationSettings
    var searchQuery by remember { mutableStateOf("") }

    var newContactQuery by remember { mutableStateOf("") }
    var newContactPatternId by remember { mutableStateOf("vip_chime") }

    val filteredApps = remember(installedApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) installedApps.take(40)
        else installedApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }.take(40)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!systemStatus.notificationListenerEnabled) {
            item {
                SectionCard(
                    title = "Notification Listener Required",
                    subtitle = "Enable Notification Access so DynamicPulse can play custom patterns for incoming alerts."
                ) {
                    FilledTonalButton(onClick = { SystemStatusHelper.openNotificationListenerSettings(context) }) {
                        Text("Open Notification Access Settings")
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Notification & Call Engine",
                subtitle = "Guided override mode: disable harsh system vibration per app and let DynamicPulse play crisp waveforms."
            ) {
                SettingToggleRow(
                    title = "Dynamic Notification Haptics",
                    description = "Play custom dynamic waveforms for notifications",
                    checked = settings.enabled,
                    onCheckedChange = { v -> onUpdateNotificationSettings { it.copy(enabled = v) } }
                )

                PatternPickerRow(
                    label = "Default Notification Pattern",
                    selectedPatternId = settings.defaultPatternId,
                    patterns = config.allPatterns,
                    onSelectPattern = { id -> onUpdateNotificationSettings { it.copy(defaultPatternId = id) } },
                    onTestPattern = onTestPattern
                )

                HorizontalDivider()

                SettingToggleRow(
                    title = "Incoming Call Dynamic Rhythm",
                    description = "Replaces flat ringtone buzz with rhythmic dynamic pulses (requires Phone permission)",
                    checked = settings.callEnabled,
                    onCheckedChange = { v -> onUpdateNotificationSettings { it.copy(callEnabled = v) } }
                )

                PatternPickerRow(
                    label = "Incoming Call Pattern",
                    selectedPatternId = settings.callPatternId,
                    patterns = config.allPatterns,
                    onSelectPattern = { id -> onUpdateNotificationSettings { it.copy(callPatternId = id) } },
                    onTestPattern = onTestPattern
                )

                HorizontalDivider()

                SettingToggleRow(
                    title = "Respect Silent Mode",
                    checked = settings.respectSilentMode,
                    onCheckedChange = { v -> onUpdateNotificationSettings { it.copy(respectSilentMode = v) } }
                )
                SettingToggleRow(
                    title = "Respect Do Not Disturb",
                    checked = settings.respectDnd,
                    onCheckedChange = { v -> onUpdateNotificationSettings { it.copy(respectDnd = v) } }
                )
                SettingToggleRow(
                    title = "Only When Screen Is Off",
                    description = "Avoid distracting buzz while actively using phone",
                    checked = settings.onlyWhenScreenOff,
                    onCheckedChange = { v -> onUpdateNotificationSettings { it.copy(onlyWhenScreenOff = v) } }
                )

                LabeledSlider(
                    label = "Anti-Flood Cooldown (per app)",
                    valueText = "${settings.perAppCooldownMs} ms",
                    value = settings.perAppCooldownMs.toFloat(),
                    valueRange = 300f..5000f,
                    onValueChange = { v ->
                        onUpdateNotificationSettings { it.copy(perAppCooldownMs = v.roundToInt().toLong()) }
                    },
                    hint = "Prevents group chat spam from buzzing nonstop."
                )
            }
        }

        item {
            SectionCard(
                title = "VIP Contact Haptics",
                subtitle = "Match sender/title keywords (e.g. Mom, Boss, VIP) in-memory to trigger unique patterns across messaging apps."
            ) {
                OutlinedTextField(
                    value = newContactQuery,
                    onValueChange = { newContactQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                    label = { Text("Sender name or keyword") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                PatternPickerRow(
                    label = "VIP Contact Pattern",
                    selectedPatternId = newContactPatternId,
                    patterns = config.allPatterns,
                    onSelectPattern = { newContactPatternId = it },
                    onTestPattern = onTestPattern
                )

                Button(
                    onClick = {
                        val trimmed = newContactQuery.trim()
                        if (trimmed.isNotEmpty()) {
                            onUpsertContactRule(
                                ContactHapticRule(
                                    id = "contact_${UUID.randomUUID().toString().take(8)}",
                                    matchQuery = trimmed,
                                    patternId = newContactPatternId,
                                    matchMode = ContactMatchMode.CONTAINS,
                                    enabled = true
                                )
                            )
                            newContactQuery = ""
                        }
                    },
                    enabled = newContactQuery.isNotBlank()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text(" Add VIP Contact Rule")
                }

                if (config.contactRules.isNotEmpty()) {
                    HorizontalDivider()
                    config.contactRules.forEach { rule ->
                        val pat = config.resolvePattern(rule.patternId)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.matchQuery, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = pat.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(onClick = { onTestPattern(pat) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Test")
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { checked ->
                                    onUpsertContactRule(rule.copy(enabled = checked))
                                }
                            )
                            IconButton(onClick = { onRemoveContactRule(rule.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Per-App Custom Rules",
                subtitle = "Assign unique patterns per app, or tap the bell icon to jump straight to that app's notification channel settings to mute its default vibration."
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    label = { Text("Search apps (Telegram, Messenger...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        items(filteredApps, key = { it.packageName }) { appInfo ->
            val existingRule = config.appRules.firstOrNull { it.packageName == appInfo.packageName }
            val isEnabled = existingRule?.enabled ?: true
            val selectedPatternId = existingRule?.patternId ?: settings.defaultPatternId

            SectionCard(
                title = appInfo.label,
                subtitle = appInfo.packageName
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = when {
                            existingRule == null -> "Using Default Pattern"
                            !existingRule.enabled -> "Haptics Muted for App"
                            else -> "Custom Rule Active"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (existingRule != null && existingRule.enabled)
                            MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { SystemStatusHelper.openAppNotificationSettings(context, appInfo.packageName) }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = "Mute system app vibration"
                            )
                        }
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { checked ->
                                onUpsertAppRule(
                                    AppNotificationRule(
                                        packageName = appInfo.packageName,
                                        appLabel = appInfo.label,
                                        patternId = selectedPatternId,
                                        enabled = checked
                                    )
                                )
                            }
                        )
                    }
                }

                if (isEnabled) {
                    PatternPickerRow(
                        label = "App Pattern",
                        selectedPatternId = selectedPatternId,
                        patterns = config.allPatterns,
                        onSelectPattern = { newId ->
                            onUpsertAppRule(
                                AppNotificationRule(
                                    packageName = appInfo.packageName,
                                    appLabel = appInfo.label,
                                    patternId = newId,
                                    enabled = true
                                )
                            )
                        },
                        onTestPattern = onTestPattern
                    )
                    if (existingRule != null) {
                        FilledTonalButton(
                            onClick = { onRemoveAppRule(appInfo.packageName) }
                        ) {
                            Text("Reset to Default")
                        }
                    }
                }
            }
        }
    }
}
