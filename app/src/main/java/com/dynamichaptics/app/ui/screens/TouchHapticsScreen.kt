package com.dynamichaptics.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dynamichaptics.app.data.AppConfigState
import com.dynamichaptics.app.model.HapticPattern
import com.dynamichaptics.app.model.InstalledAppInfo
import com.dynamichaptics.app.model.TouchHapticSettings
import com.dynamichaptics.app.ui.components.LabeledSlider
import com.dynamichaptics.app.ui.components.PatternPickerRow
import com.dynamichaptics.app.ui.components.SectionCard
import com.dynamichaptics.app.ui.components.SettingToggleRow
import com.dynamichaptics.app.util.SystemPermissionsStatus
import com.dynamichaptics.app.util.SystemStatusHelper
import kotlin.math.roundToInt

@Composable
fun TouchHapticsScreen(
    config: AppConfigState,
    systemStatus: SystemPermissionsStatus,
    installedApps: List<InstalledAppInfo>,
    onUpdateTouchSettings: ((TouchHapticSettings) -> TouchHapticSettings) -> Unit,
    onTestPattern: (HapticPattern) -> Unit
) {
    val context = LocalContext.current
    val touch = config.touchSettings
    var search by remember { mutableStateOf("") }

    val filteredApps = remember(installedApps, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) installedApps.take(25)
        else installedApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }.take(25)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!systemStatus.accessibilityEnabled) {
            item {
                SectionCard(
                    title = "Accessibility Service Required",
                    subtitle = "Enable DynamicHaptics Touch Engine in Android Accessibility settings for UI click & scroll haptics."
                ) {
                    FilledTonalButton(onClick = { SystemStatusHelper.openAccessibilitySettings(context) }) {
                        Text("Open Accessibility Settings")
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "UI Touch & Scroll Engine",
                subtitle = "No-root Accessibility haptics. Tip: disable Android's default Touch Vibration in Sound settings so patterns don't double up."
            ) {
                SettingToggleRow(
                    title = "Enable Touch Haptics",
                    description = "Triggers crisp micro-pulses on clicks, long presses, and scrolling",
                    checked = touch.enabled,
                    onCheckedChange = { v -> onUpdateTouchSettings { it.copy(enabled = v) } }
                )

                PatternPickerRow(
                    label = "Tap / Button Click Pattern",
                    selectedPatternId = touch.onClickPatternId,
                    patterns = config.allPatterns,
                    onSelectPattern = { id -> onUpdateTouchSettings { it.copy(onClickPatternId = id) } },
                    onTestPattern = onTestPattern
                )

                PatternPickerRow(
                    label = "Long Press Pattern",
                    selectedPatternId = touch.onLongClickPatternId,
                    patterns = config.allPatterns,
                    onSelectPattern = { id -> onUpdateTouchSettings { it.copy(onLongClickPatternId = id) } },
                    onTestPattern = onTestPattern
                )

                HorizontalDivider()

                SettingToggleRow(
                    title = "iOS Picker-Style Scroll Ticks",
                    description = "Plays subtle throttled ticks while scrolling feeds or lists",
                    checked = touch.onScrollEnabled,
                    onCheckedChange = { v -> onUpdateTouchSettings { it.copy(onScrollEnabled = v) } }
                )

                if (touch.onScrollEnabled) {
                    PatternPickerRow(
                        label = "Scroll Tick Pattern",
                        selectedPatternId = touch.onScrollPatternId,
                        patterns = config.allPatterns,
                        onSelectPattern = { id -> onUpdateTouchSettings { it.copy(onScrollPatternId = id) } },
                        onTestPattern = onTestPattern
                    )
                    LabeledSlider(
                        label = "Scroll Tick Cooldown",
                        valueText = "${touch.scrollCooldownMs} ms",
                        value = touch.scrollCooldownMs.toFloat(),
                        valueRange = 35f..160f,
                        onValueChange = { v ->
                            onUpdateTouchSettings { it.copy(scrollCooldownMs = v.roundToInt().toLong()) }
                        },
                        hint = "Higher cooldown keeps fast scrolling crisp instead of buzzy."
                    )
                }

                HorizontalDivider()

                SettingToggleRow(
                    title = "App Switch Micro-Tick",
                    description = "Subtle feedback when switching between apps",
                    checked = touch.onWindowChangeEnabled,
                    onCheckedChange = { v -> onUpdateTouchSettings { it.copy(onWindowChangeEnabled = v) } }
                )

                if (touch.onWindowChangeEnabled) {
                    PatternPickerRow(
                        label = "App Transition Pattern",
                        selectedPatternId = touch.onWindowChangePatternId,
                        patterns = config.allPatterns,
                        onSelectPattern = { id -> onUpdateTouchSettings { it.copy(onWindowChangePatternId = id) } },
                        onTestPattern = onTestPattern
                    )
                }
            }
        }

        item {
            SectionCard(
                title = "Excluded Apps",
                subtitle = "Check apps (like keyboards or games) where Accessibility touch haptics should stay silent."
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    label = { Text("Filter apps to exclude") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        items(filteredApps, key = { it.packageName }) { appInfo ->
            val excluded = appInfo.packageName in touch.excludedPackages
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = appInfo.label,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Checkbox(
                    checked = excluded,
                    onCheckedChange = { checked ->
                        onUpdateTouchSettings { current ->
                            val next = current.excludedPackages.toMutableSet()
                            if (checked) next.add(appInfo.packageName) else next.remove(appInfo.packageName)
                            current.copy(excludedPackages = next)
                        }
                    }
                )
            }
        }
    }
}
