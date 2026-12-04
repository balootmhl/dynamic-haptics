package com.dynamicpulse.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dynamicpulse.app.LiveBatteryTelemetry
import com.dynamicpulse.app.data.AppConfigState
import com.dynamicpulse.app.model.GesturePowerSettings
import com.dynamicpulse.app.model.HapticPattern
import com.dynamicpulse.app.ui.components.LabeledSlider
import com.dynamicpulse.app.ui.components.PatternPickerRow
import com.dynamicpulse.app.ui.components.SectionCard
import com.dynamicpulse.app.ui.components.SettingToggleRow
import com.dynamicpulse.app.ui.components.formatPercent
import com.dynamicpulse.app.util.SystemPermissionsStatus
import com.dynamicpulse.app.util.SystemStatusHelper
import kotlin.math.roundToInt

@Composable
fun GesturesPowerScreen(
    config: AppConfigState,
    telemetry: LiveBatteryTelemetry,
    torchEnabled: Boolean,
    systemStatus: SystemPermissionsStatus,
    onUpdateGesturePowerSettings: ((GesturePowerSettings) -> GesturePowerSettings) -> Unit,
    onTestPattern: (HapticPattern) -> Unit
) {
    val context = LocalContext.current
    val settings = config.gesturePowerSettings

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(
                title = "Live Battery & Power Telemetry",
                subtitle = if (telemetry.isCharging) "Charging active" else "On battery"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricItem("Level", "${telemetry.levelPercent}%")
                    MetricItem("Power", "${"%.1f".format(telemetry.watts)} W")
                    MetricItem("Current", "${telemetry.currentMa} mA")
                    MetricItem("Temp", "${"%.1f".format(telemetry.temperatureC)}°C")
                }
            }
        }

        item {
            SectionCard(
                title = "MagSafe Charge Feel & Unlock Haptic",
                subtitle = "Plays crisp iPhone-like tactile feedback on charger snap and screen unlock."
            ) {
                SettingToggleRow(
                    title = "MagSafe Plug-In Haptic",
                    description = "Plays magnetic swell pulse when charger connects",
                    checked = settings.magSafeChargeHapticEnabled,
                    onCheckedChange = { v -> onUpdateGesturePowerSettings { it.copy(magSafeChargeHapticEnabled = v) } }
                )

                if (settings.magSafeChargeHapticEnabled) {
                    PatternPickerRow(
                        label = "Plug-In Pattern",
                        selectedPatternId = settings.magSafePatternId,
                        patterns = config.allPatterns,
                        onSelectPattern = { id -> onUpdateGesturePowerSettings { it.copy(magSafePatternId = id) } },
                        onTestPattern = onTestPattern
                    )
                }

                HorizontalDivider()

                SettingToggleRow(
                    title = "Screen Unlock Tick",
                    description = "Subtle micro-tick when unlocking your phone",
                    checked = settings.unlockHapticEnabled,
                    onCheckedChange = { v -> onUpdateGesturePowerSettings { it.copy(unlockHapticEnabled = v) } }
                )

                if (settings.unlockHapticEnabled) {
                    PatternPickerRow(
                        label = "Unlock Pattern",
                        selectedPatternId = settings.unlockPatternId,
                        patterns = config.allPatterns,
                        onSelectPattern = { id -> onUpdateGesturePowerSettings { it.copy(unlockPatternId = id) } },
                        onTestPattern = onTestPattern
                    )
                }
            }
        }

        item {
            SectionCard(
                title = "Charge Guardian (Battery Health)",
                subtitle = "Alerts you to unplug when reaching your target % to protect RN7 Pro battery longevity."
            ) {
                SettingToggleRow(
                    title = "Enable Charge Limit Alarm",
                    description = "Fires high-priority alert + haptic when target % is reached",
                    checked = settings.chargeGuardianEnabled,
                    onCheckedChange = { v -> onUpdateGesturePowerSettings { it.copy(chargeGuardianEnabled = v) } }
                )

                LabeledSlider(
                    label = "Target Charge Level",
                    valueText = "${settings.chargeTargetPercent}%",
                    value = settings.chargeTargetPercent.toFloat(),
                    valueRange = 70f..95f,
                    onValueChange = { v ->
                        onUpdateGesturePowerSettings { it.copy(chargeTargetPercent = v.roundToInt()) }
                    }
                )

                if (settings.chargeGuardianEnabled) {
                    PatternPickerRow(
                        label = "Target Reached Haptic",
                        selectedPatternId = settings.chargeAlarmPatternId,
                        patterns = config.allPatterns,
                        onSelectPattern = { id -> onUpdateGesturePowerSettings { it.copy(chargeAlarmPatternId = id) } },
                        onTestPattern = onTestPattern
                    )
                }
            }
        }

        item {
            SectionCard(
                title = "Moto-Style Smart Gestures",
                subtitle = "Pocket-safe hardware sensor shortcuts powered by DynamicPulse."
            ) {
                SettingToggleRow(
                    title = "Chop-Chop Flashlight",
                    description = "Two quick wrist chops toggle torch (current: ${if (torchEnabled) "ON" else "OFF"})",
                    checked = settings.chopFlashlightEnabled,
                    onCheckedChange = { v -> onUpdateGesturePowerSettings { it.copy(chopFlashlightEnabled = v) } }
                )

                if (settings.chopFlashlightEnabled) {
                    LabeledSlider(
                        label = "Chop Sensitivity",
                        valueText = formatPercent(settings.chopSensitivity),
                        value = settings.chopSensitivity,
                        valueRange = 0.2f..1.0f,
                        onValueChange = { v -> onUpdateGesturePowerSettings { it.copy(chopSensitivity = v) } }
                    )
                    SettingToggleRow(
                        title = "Allow Chop While Screen Is Off",
                        description = "Keeps accelerometer awake with screen off (uses slightly more battery)",
                        checked = settings.chopScreenOffEnabled,
                        onCheckedChange = { v -> onUpdateGesturePowerSettings { it.copy(chopScreenOffEnabled = v) } }
                    )
                }

                HorizontalDivider()

                SettingToggleRow(
                    title = "Flip-to-Shush (Face-Down DND)",
                    description = "Place phone face-down on a flat surface to enable Do Not Disturb",
                    checked = settings.flipToShushEnabled,
                    onCheckedChange = { v -> onUpdateGesturePowerSettings { it.copy(flipToShushEnabled = v) } }
                )

                if (settings.flipToShushEnabled) {
                    if (!systemStatus.dndPolicyGranted) {
                        FilledTonalButton(onClick = { SystemStatusHelper.openDndPolicySettings(context) }) {
                            Text("Grant Do Not Disturb Access")
                        }
                    }
                    SettingToggleRow(
                        title = "Restore DND on Pick-Up",
                        description = "Automatically exits DND when you pick the phone back up",
                        checked = settings.flipRestoreOnPickup,
                        onCheckedChange = { v -> onUpdateGesturePowerSettings { it.copy(flipRestoreOnPickup = v) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricItem(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
