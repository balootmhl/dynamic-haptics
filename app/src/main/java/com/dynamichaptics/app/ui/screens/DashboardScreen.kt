package com.dynamichaptics.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dynamichaptics.app.data.AppConfigState
import com.dynamichaptics.app.model.HapticPattern
import com.dynamichaptics.app.model.VibratorCapabilities
import com.dynamichaptics.app.ui.components.SectionCard
import com.dynamichaptics.app.util.SystemPermissionsStatus
import com.dynamichaptics.app.util.SystemStatusHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    capabilities: VibratorCapabilities,
    systemStatus: SystemPermissionsStatus,
    config: AppConfigState,
    onRefreshStatus: () -> Unit,
    onTestPattern: (HapticPattern) -> Unit,
    onMarkGuidedMuteDone: (Boolean) -> Unit
) {
    val context = LocalContext.current

    val phoneStateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshStatus() }

    val postNotifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshStatus() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(
                title = "Device Motor Diagnostics",
                subtitle = "${capabilities.deviceModel} • ${capabilities.androidVersion}"
            ) {
                CapabilityRow(
                    label = "Vibrator Hardware",
                    value = if (capabilities.hasVibrator) "Detected (${capabilities.vibratorCount})" else "Missing"
                )
                CapabilityRow(
                    label = "Amplitude Control (PWM/Voltage)",
                    value = if (capabilities.hasAmplitudeControl) "Supported (Dynamic Curves Active)" else "On/Off Only (Micro-Duty Fallback)"
                )
                CapabilityRow(
                    label = "Resonant Frequency / Q-Factor",
                    value = buildString {
                        append(capabilities.resonantFrequencyHz?.let { "${it.toInt()} Hz" } ?: "Not reported (typical ERM)")
                        capabilities.qFactor?.let { append(" • Q=${"%.2f".format(it)}") }
                    }
                )
                if (capabilities.supportedPrimitives.isNotEmpty()) {
                    Text(
                        text = "HAL Primitives: ${capabilities.supportedPrimitives.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                } else {
                    Text(
                        text = "HAL Primitives: None (using ERM Overdrive Kick + Taper Shaper)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SectionCard(
                title = "Guided No-Root Setup",
                subtitle = "Grant permissions and mute harsh system notification vibration so DynamicHaptics takes over cleanly."
            ) {
                SetupRow(
                    title = "Notification Listener",
                    subtitle = "Triggers custom dynamic waveforms per app",
                    ready = systemStatus.notificationListenerEnabled,
                    actionLabel = if (systemStatus.notificationListenerEnabled) "Settings" else "Enable",
                    onAction = { SystemStatusHelper.openNotificationListenerSettings(context) }
                )
                SetupRow(
                    title = "Touch Accessibility Engine",
                    subtitle = "Adds crisp tap/scroll haptics across UI",
                    ready = systemStatus.accessibilityEnabled,
                    actionLabel = if (systemStatus.accessibilityEnabled) "Settings" else "Enable",
                    onAction = { SystemStatusHelper.openAccessibilitySettings(context) }
                )
                SetupRow(
                    title = "Incoming Call Detection",
                    subtitle = "READ_PHONE_STATE for dynamic ringtone rhythm",
                    ready = systemStatus.phoneStateGranted,
                    actionLabel = if (systemStatus.phoneStateGranted) "Granted" else "Allow",
                    onAction = { phoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE) }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    SetupRow(
                        title = "Foreground Service Alerts",
                        subtitle = "Needed for Audio Reactive status notification",
                        ready = systemStatus.postNotificationsGranted,
                        actionLabel = if (systemStatus.postNotificationsGranted) "Granted" else "Allow",
                        onAction = { postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    )
                }
                SetupRow(
                    title = "Unrestricted Battery Mode",
                    subtitle = "Keeps notification & call haptics alive in PixelOS",
                    ready = systemStatus.batteryOptimizationIgnored,
                    actionLabel = if (systemStatus.batteryOptimizationIgnored) "Enabled" else "Allow",
                    onAction = { SystemStatusHelper.openBatteryOptimizationSettings(context) }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Step 6: Mute Default Harsh Vibration",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Open Sound & Vibration settings and lower or turn off default Notification/Touch vibration (or disable vibrate inside Telegram/Messenger notification channels) to avoid double buzzing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { SystemStatusHelper.openSoundSettings(context) }) {
                            Text("Open Sound Settings")
                        }
                        OutlinedButton(
                            onClick = { onMarkGuidedMuteDone(!config.notificationSettings.guidedMuteCompleted) }
                        ) {
                            Text(
                                if (config.notificationSettings.guidedMuteCompleted) "Muted ✓" else "Mark Done"
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "iPhone-Style Haptic Playground",
                subtitle = "Tap any preset below to feel how the ERM Crisp Shaper transforms it."
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    config.allPatterns.take(9).forEach { pattern ->
                        AssistChip(
                            onClick = { onTestPattern(pattern) },
                            label = { Text(pattern.name) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun SetupRow(
    title: String,
    subtitle: String,
    ready: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (ready) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (ready) {
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        } else {
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}
