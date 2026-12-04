package com.dynamichaptics.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dynamichaptics.app.data.AppConfigState
import com.dynamichaptics.app.model.HapticPattern
import com.dynamichaptics.app.model.MotorCalibration
import com.dynamichaptics.app.model.PatternCategory
import com.dynamichaptics.app.model.WaveformStep
import com.dynamichaptics.app.ui.components.LabeledSlider
import com.dynamichaptics.app.ui.components.PatternPickerRow
import com.dynamichaptics.app.ui.components.SectionCard
import com.dynamichaptics.app.ui.components.SettingToggleRow
import com.dynamichaptics.app.ui.components.WaveformPreviewCanvas
import com.dynamichaptics.app.ui.components.formatPercent
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    config: AppConfigState,
    onUpdateCalibration: ((MotorCalibration) -> MotorCalibration) -> Unit,
    onTestSteps: (List<WaveformStep>) -> Unit,
    onTestPattern: (HapticPattern) -> Unit,
    onStopVibration: () -> Unit,
    onSaveCustomPattern: (HapticPattern) -> Unit,
    onDeleteCustomPattern: (String) -> Unit
) {
    val calibration = config.calibration
    var selectedBaseId by remember { mutableStateOf("taptic_double") }
    var draftName by remember { mutableStateOf("My Crisp Pattern") }
    val draftSteps = remember {
        mutableStateListOf(
            WaveformStep(16, 180),
            WaveformStep(45, 0),
            WaveformStep(20, 225)
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(
                title = "ERM Motor Calibration (Anti-Harshness)",
                subtitle = "Tames Redmi Note 7 Pro's harsh/long ERM motor by scaling voltage, capping pulse length, and shaping crisp spin-up kicks."
            ) {
                LabeledSlider(
                    label = "Global Intensity Scale",
                    valueText = formatPercent(calibration.globalIntensity),
                    value = calibration.globalIntensity,
                    valueRange = 0.2f..1.0f,
                    onValueChange = { v ->
                        onUpdateCalibration { it.copy(globalIntensity = v) }
                    },
                    hint = "Lower (55%–75%) removes harsh rattle on ERM motors."
                )

                LabeledSlider(
                    label = "Max Continuous Pulse Cap",
                    valueText = "${calibration.maxPulseMs} ms",
                    value = calibration.maxPulseMs.toFloat(),
                    valueRange = 20f..140f,
                    onValueChange = { v ->
                        onUpdateCalibration { it.copy(maxPulseMs = v.roundToInt().toLong()) }
                    },
                    hint = "Prevents sluggish long vibrations by breaking long pulses into crisp bursts."
                )

                LabeledSlider(
                    label = "ERM Spin-Up Floor (Min Amplitude)",
                    valueText = "${calibration.ermMinAmplitude}",
                    value = calibration.ermMinAmplitude.toFloat(),
                    valueRange = 20f..130f,
                    onValueChange = { v ->
                        onUpdateCalibration { it.copy(ermMinAmplitude = v.roundToInt()) }
                    },
                    hint = "Minimum PWM amplitude needed so the motor starts spinning reliably."
                )

                SettingToggleRow(
                    title = "Crisp Overdrive Kick",
                    description = "Adds a brief high-torque start boost on short taps for snappier iOS-like transient.",
                    checked = calibration.crispOverdriveBoost,
                    onCheckedChange = { enabled ->
                        onUpdateCalibration { it.copy(crispOverdriveBoost = enabled) }
                    }
                )

                if (calibration.crispOverdriveBoost) {
                    LabeledSlider(
                        label = "Kick Boost Duration",
                        valueText = "${calibration.crispKickMs} ms",
                        value = calibration.crispKickMs.toFloat(),
                        valueRange = 5f..18f,
                        onValueChange = { v ->
                            onUpdateCalibration { it.copy(crispKickMs = v.roundToInt().toLong()) }
                        }
                    )
                }

                SettingToggleRow(
                    title = "Tail Deceleration Taper",
                    description = "Reduces power slightly before stopping to shorten sluggish spin-down tail.",
                    checked = calibration.tailTaperEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateCalibration { it.copy(tailTaperEnabled = enabled) }
                    }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onUpdateCalibration { MotorCalibration() } }) {
                        Text("Reset Defaults")
                    }
                    FilledTonalButton(onClick = { onTestPattern(config.resolvePattern("taptic_double")) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Text("Test Feel")
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Waveform Studio",
                subtitle = "Load any preset, tweak step durations & amplitudes, test live, and save."
            ) {
                PatternPickerRow(
                    label = "Load Preset into Studio",
                    selectedPatternId = selectedBaseId,
                    patterns = config.allPatterns,
                    onSelectPattern = { id ->
                        selectedBaseId = id
                        val p = config.resolvePattern(id)
                        draftName = if (p.isBuiltIn) "${p.name} Custom" else p.name
                        draftSteps.clear()
                        draftSteps.addAll(p.steps)
                    },
                    onTestPattern = onTestPattern
                )

                WaveformPreviewCanvas(steps = draftSteps.toList())

                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = { Text("Pattern Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(onClick = { draftSteps.add(WaveformStep(16, 190)) }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Text("Pulse")
                    }
                    FilledTonalButton(onClick = { draftSteps.add(WaveformStep(45, 0)) }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Text("Pause")
                    }
                    OutlinedButton(onClick = {
                        // Shape into fade swell
                        val n = draftSteps.size.coerceAtLeast(1)
                        for (i in draftSteps.indices) {
                            val step = draftSteps[i]
                            if (step.amplitude > 0) {
                                val factor = 1f - kotlin.math.abs((i.toFloat() / (n - 1).coerceAtLeast(1)) * 2f - 1f) * 0.55f
                                draftSteps[i] = step.copy(amplitude = (230 * factor).roundToInt())
                            }
                        }
                    }) {
                        Text("Swell Curve")
                    }
                    OutlinedButton(onClick = {
                        // Make crisp short taps
                        for (i in draftSteps.indices) {
                            val step = draftSteps[i]
                            if (step.amplitude > 0) {
                                draftSteps[i] = step.copy(durationMs = step.durationMs.coerceAtMost(22L))
                            }
                        }
                    }) {
                        Text("Crisp Trim")
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    draftSteps.forEachIndexed { index, step ->
                        val isPause = step.amplitude == 0
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isPause) "Step ${index + 1}: Pause (${step.durationMs}ms)"
                                    else "Step ${index + 1}: Pulse (${step.durationMs}ms • Amp ${step.amplitude})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                if (draftSteps.size > 1) {
                                    IconButton(onClick = { draftSteps.removeAt(index) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove step")
                                    }
                                }
                            }
                            LabeledSlider(
                                label = "Duration",
                                valueText = "${step.durationMs} ms",
                                value = step.durationMs.toFloat(),
                                valueRange = 6f..300f,
                                onValueChange = { v ->
                                    draftSteps[index] = step.copy(durationMs = v.roundToInt().toLong())
                                }
                            )
                            if (!isPause) {
                                LabeledSlider(
                                    label = "Amplitude",
                                    valueText = "${step.amplitude}/255",
                                    value = step.amplitude.toFloat(),
                                    valueRange = 30f..255f,
                                    onValueChange = { v ->
                                        draftSteps[index] = step.copy(amplitude = v.roundToInt())
                                    }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onTestSteps(draftSteps.toList()) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Text("Test")
                    }
                    OutlinedButton(onClick = onStopVibration) {
                        Icon(Icons.Rounded.Stop, contentDescription = null)
                    }
                    FilledTonalButton(
                        onClick = {
                            val cleanName = draftName.trim().ifEmpty { "Custom Pattern" }
                            onSaveCustomPattern(
                                HapticPattern(
                                    id = "custom_${UUID.randomUUID().toString().take(8)}",
                                    name = cleanName,
                                    description = "User waveform (${draftSteps.sumOf { it.durationMs }}ms)",
                                    category = PatternCategory.CUSTOM,
                                    steps = draftSteps.toList(),
                                    isBuiltIn = false
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Text("Save")
                    }
                }
            }
        }

        if (config.customPatterns.isNotEmpty()) {
            item {
                SectionCard(
                    title = "Saved Custom Patterns",
                    subtitle = "Available across Notifications, Calls, and Touch Haptics."
                ) {
                    config.customPatterns.forEach { pattern ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pattern.name, fontWeight = FontWeight.Medium)
                                Text(
                                    pattern.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onTestPattern(pattern) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play")
                            }
                            IconButton(onClick = { onDeleteCustomPattern(pattern.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}
