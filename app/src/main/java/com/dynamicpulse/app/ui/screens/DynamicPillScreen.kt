package com.dynamicpulse.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dynamicpulse.app.data.AppConfigState
import com.dynamicpulse.app.model.DynamicPillSettings
import com.dynamicpulse.app.ui.components.LabeledSlider
import com.dynamicpulse.app.ui.components.SectionCard
import com.dynamicpulse.app.ui.components.SettingToggleRow
import com.dynamicpulse.app.util.SystemPermissionsStatus
import com.dynamicpulse.app.util.SystemStatusHelper
import kotlin.math.roundToInt

@Composable
fun DynamicPillScreen(
    config: AppConfigState,
    systemStatus: SystemPermissionsStatus,
    onUpdatePillSettings: ((DynamicPillSettings) -> DynamicPillSettings) -> Unit,
    onTestBurst: () -> Unit
) {
    val context = LocalContext.current
    val pill = config.pillSettings

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!systemStatus.overlayGranted) {
            item {
                SectionCard(
                    title = "Display Over Other Apps Required",
                    subtitle = "Grant overlay permission so DynamicPulse can anchor the Dynamic Pill around your Redmi Note 7 Pro waterdrop notch."
                ) {
                    Button(onClick = { SystemStatusHelper.openOverlaySettings(context) }) {
                        Text("Grant Overlay Permission")
                    }
                }
            }
        }

        if (!systemStatus.notificationListenerEnabled) {
            item {
                SectionCard(
                    title = "Media & Glance Access Recommended",
                    subtitle = "Notification Access is required by Android to display Now Playing media controls and notification glances inside the pill."
                ) {
                    FilledTonalButton(onClick = { SystemStatusHelper.openNotificationListenerSettings(context) }) {
                        Text("Enable Notification Access")
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Pixel-Style Dynamic Pill",
                subtitle = "Tap pill to expand media controls, long-press to open source app."
            ) {
                SettingToggleRow(
                    title = "Enable Dynamic Pill Overlay",
                    description = "Shows floating interactive capsule at the top notch",
                    checked = pill.enabled,
                    onCheckedChange = { v -> onUpdatePillSettings { it.copy(enabled = v) } }
                )

                if (pill.enabled && systemStatus.overlayGranted) {
                    FilledTonalButton(onClick = onTestBurst) {
                        Text("Preview Charging Burst on Notch")
                    }
                }

                HorizontalDivider()

                SettingToggleRow(
                    title = "Now Playing Media Controls",
                    description = "Shows album art, track title & Play/Pause/Skip controls",
                    checked = pill.showMediaControls,
                    onCheckedChange = { v -> onUpdatePillSettings { it.copy(showMediaControls = v) } }
                )

                SettingToggleRow(
                    title = "MagSafe Charging Burst",
                    description = "Expands briefly with battery % and wattage on plug-in",
                    checked = pill.showChargingBurst,
                    onCheckedChange = { v -> onUpdatePillSettings { it.copy(showChargingBurst = v) } }
                )

                SettingToggleRow(
                    title = "Notification Glance Preview",
                    description = "Shows sender & snippet for 3.5s when alerts arrive",
                    checked = pill.showNotificationGlance,
                    onCheckedChange = { v -> onUpdatePillSettings { it.copy(showNotificationGlance = v) } }
                )

                SettingToggleRow(
                    title = "Hide When Idle",
                    description = "Keep status bar completely clean when no media or burst is active",
                    checked = pill.hideWhenIdle,
                    onCheckedChange = { v -> onUpdatePillSettings { it.copy(hideWhenIdle = v) } }
                )

                SettingToggleRow(
                    title = "Auto-Hide in Landscape",
                    description = "Hides pill automatically in fullscreen videos and games",
                    checked = pill.hideInLandscape,
                    onCheckedChange = { v -> onUpdatePillSettings { it.copy(hideInLandscape = v) } }
                )
            }
        }

        item {
            SectionCard(
                title = "Waterdrop Notch Alignment",
                subtitle = "Fine-tune capsule dimensions and position around your screen cutout."
            ) {
                LabeledSlider(
                    label = "Pill Minimum Width",
                    valueText = "${pill.pillWidthDp} dp",
                    value = pill.pillWidthDp.toFloat(),
                    valueRange = 96f..220f,
                    onValueChange = { v -> onUpdatePillSettings { it.copy(pillWidthDp = v.roundToInt()) } }
                )
                LabeledSlider(
                    label = "Compact Pill Height",
                    valueText = "${pill.pillHeightDp} dp",
                    value = pill.pillHeightDp.toFloat(),
                    valueRange = 22f..44f,
                    onValueChange = { v -> onUpdatePillSettings { it.copy(pillHeightDp = v.roundToInt()) } }
                )
                LabeledSlider(
                    label = "Vertical Y Offset",
                    valueText = "${pill.offsetYDp} dp",
                    value = pill.offsetYDp.toFloat(),
                    valueRange = 0f..36f,
                    onValueChange = { v -> onUpdatePillSettings { it.copy(offsetYDp = v.roundToInt()) } }
                )
                LabeledSlider(
                    label = "Horizontal X Offset",
                    valueText = "${pill.offsetXDp} dp",
                    value = pill.offsetXDp.toFloat(),
                    valueRange = -40f..40f,
                    onValueChange = { v -> onUpdatePillSettings { it.copy(offsetXDp = v.roundToInt()) } }
                )
            }
        }
    }
}
