package com.dynamicpulse.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dynamicpulse.app.LiveBatteryTelemetry
import com.dynamicpulse.app.data.AppConfigState
import com.dynamicpulse.app.model.HapticPattern
import com.dynamicpulse.app.model.VibratorCapabilities
import com.dynamicpulse.app.service.AudioReactiveStatus
import com.dynamicpulse.app.ui.components.SectionCard
import com.dynamicpulse.app.ui.components.formatPercent
import com.dynamicpulse.app.util.SystemPermissionsStatus
import com.dynamicpulse.app.util.SystemStatusHelper

enum class PulseModule {
    HOME,
    STUDIO,
    ALERTS,
    TOUCH,
    AUDIO,
    GESTURES_POWER,
    DYNAMIC_PILL
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    capabilities: VibratorCapabilities,
    systemStatus: SystemPermissionsStatus,
    config: AppConfigState,
    audioStatus: AudioReactiveStatus,
    batteryTelemetry: LiveBatteryTelemetry,
    onOpenModule: (PulseModule) -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onToggleTouch: (Boolean) -> Unit,
    onTogglePill: (Boolean) -> Unit,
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
                title = "DynamicPulse Hub",
                subtitle = "${capabilities.deviceModel} • ${capabilities.androidVersion}"
            ) {
                CapabilityRow(
                    label = "Amplitude Control",
                    value = if (capabilities.hasAmplitudeControl) "Supported (Dynamic Curves)" else "On/Off Duty Fallback"
                )
                CapabilityRow(
                    label = "Motor Resonant / HAL",
                    value = buildString {
                        append(capabilities.resonantFrequencyHz?.let { "${it.toInt()} Hz" } ?: "ERM Motor")
                        if (capabilities.supportedPrimitives.isNotEmpty()) {
                            append(" • ${capabilities.supportedPrimitives.size} primitives")
                        }
                    }
                )
            }
        }

        item {
            Text(
                text = "Modules",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleCard(
                        title = "ERM Studio",
                        status = "${formatPercent(config.calibration.globalIntensity)} • ${config.calibration.maxPulseMs}ms",
                        icon = Icons.Rounded.Tune,
                        checked = null,
                        onCheckedChange = null,
                        onClick = { onOpenModule(PulseModule.STUDIO) },
                        modifier = Modifier.weight(1f)
                    )
                    ModuleCard(
                        title = "Alerts & VIP",
                        status = "${config.contactRules.size} VIP • ${config.appRules.size} apps",
                        icon = Icons.Rounded.NotificationsActive,
                        checked = config.notificationSettings.enabled,
                        onCheckedChange = onToggleAlerts,
                        onClick = { onOpenModule(PulseModule.ALERTS) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleCard(
                        title = "UI Touch",
                        status = if (systemStatus.accessibilityEnabled) "Service Ready" else "Needs Access",
                        icon = Icons.Rounded.TouchApp,
                        checked = config.touchSettings.enabled,
                        onCheckedChange = onToggleTouch,
                        onClick = { onOpenModule(PulseModule.TOUCH) },
                        modifier = Modifier.weight(1f)
                    )
                    ModuleCard(
                        title = "Audio Beat",
                        status = if (audioStatus.isRunning) "Capturing Live" else "Tap to start",
                        icon = Icons.Rounded.GraphicEq,
                        checked = null,
                        onCheckedChange = null,
                        onClick = { onOpenModule(PulseModule.AUDIO) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleCard(
                        title = "Gestures & Power",
                        status = "${batteryTelemetry.levelPercent}% • ${"%.1f".format(batteryTelemetry.watts)}W",
                        icon = Icons.Rounded.BatteryChargingFull,
                        checked = null,
                        onCheckedChange = null,
                        onClick = { onOpenModule(PulseModule.GESTURES_POWER) },
                        modifier = Modifier.weight(1f)
                    )
                    ModuleCard(
                        title = "Notch Pill",
                        status = if (systemStatus.overlayGranted) "Waterdrop Hub" else "Needs Overlay",
                        icon = Icons.Rounded.SmartButton,
                        checked = config.pillSettings.enabled,
                        onCheckedChange = onTogglePill,
                        onClick = { onOpenModule(PulseModule.DYNAMIC_PILL) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            SectionCard(
                title = "iPhone-Style Haptic Playground",
                subtitle = "Tap any preset below to test your current ERM calibration."
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    config.allPatterns.take(10).forEach { pattern ->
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

        item {
            SectionCard(
                title = "No-Root Permissions & Setup",
                subtitle = "Enable permissions only for the modules you want to use."
            ) {
                SetupRow(
                    title = "Notification & Media Listener",
                    subtitle = "Alerts, VIP contacts, and Dynamic Pill media info",
                    ready = systemStatus.notificationListenerEnabled,
                    actionLabel = if (systemStatus.notificationListenerEnabled) "Settings" else "Enable",
                    onAction = { SystemStatusHelper.openNotificationListenerSettings(context) }
                )
                SetupRow(
                    title = "Touch Accessibility Engine",
                    subtitle = "UI tap, long press, and scroll ticks",
                    ready = systemStatus.accessibilityEnabled,
                    actionLabel = if (systemStatus.accessibilityEnabled) "Settings" else "Enable",
                    onAction = { SystemStatusHelper.openAccessibilitySettings(context) }
                )
                SetupRow(
                    title = "Display Over Other Apps",
                    subtitle = "Required for Dynamic Notch Pill overlay",
                    ready = systemStatus.overlayGranted,
                    actionLabel = if (systemStatus.overlayGranted) "Granted" else "Allow",
                    onAction = { SystemStatusHelper.openOverlaySettings(context) }
                )
                SetupRow(
                    title = "Do Not Disturb Access",
                    subtitle = "Required for Flip-to-Shush face-down DND",
                    ready = systemStatus.dndPolicyGranted,
                    actionLabel = if (systemStatus.dndPolicyGranted) "Granted" else "Allow",
                    onAction = { SystemStatusHelper.openDndPolicySettings(context) }
                )
                SetupRow(
                    title = "Incoming Call Detection",
                    subtitle = "READ_PHONE_STATE for ringtone rhythms",
                    ready = systemStatus.phoneStateGranted,
                    actionLabel = if (systemStatus.phoneStateGranted) "Granted" else "Allow",
                    onAction = { phoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE) }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    SetupRow(
                        title = "Notification Alerts",
                        subtitle = "Needed for Charge Guardian & foreground controls",
                        ready = systemStatus.postNotificationsGranted,
                        actionLabel = if (systemStatus.postNotificationsGranted) "Granted" else "Allow",
                        onAction = { postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    )
                }
                SetupRow(
                    title = "Unrestricted Battery Mode",
                    subtitle = "Prevents PixelOS from sleeping background listeners",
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
                        text = "Mute Default Harsh System Vibration",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Lower or disable default Notification & Touch vibration in Sound settings so DynamicPulse waveforms don't overlap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { SystemStatusHelper.openSoundSettings(context) }) {
                            Text("Sound Settings")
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
    }
}

@Composable
private fun ModuleCard(
    title: String,
    status: String,
    icon: ImageVector,
    checked: Boolean?,
    onCheckedChange: ((Boolean) -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                if (checked != null && onCheckedChange != null) {
                    Switch(checked = checked, onCheckedChange = onCheckedChange)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.58f)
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
