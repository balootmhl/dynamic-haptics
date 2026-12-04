package com.dynamichaptics.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dynamichaptics.app.data.AppConfigState
import com.dynamichaptics.app.model.AudioReactiveSettings
import com.dynamichaptics.app.service.AudioCaptureMode
import com.dynamichaptics.app.service.AudioReactiveStatus
import com.dynamichaptics.app.ui.components.LabeledSlider
import com.dynamichaptics.app.ui.components.SectionCard
import com.dynamichaptics.app.ui.components.formatPercent
import com.dynamichaptics.app.util.SystemPermissionsStatus
import kotlin.math.roundToInt

@Composable
fun AudioReactiveScreen(
    config: AppConfigState,
    audioStatus: AudioReactiveStatus,
    systemStatus: SystemPermissionsStatus,
    onRefreshStatus: () -> Unit,
    onStartPlaybackCapture: (Int, Intent) -> Unit,
    onStartMicrophoneCapture: () -> Unit,
    onStopAudioReactive: () -> Unit,
    onUpdateAudioSettings: ((AudioReactiveSettings) -> AudioReactiveSettings) -> Unit
) {
    val context = LocalContext.current
    val audioCfg = config.audioSettings

    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            onStartPlaybackCapture(result.resultCode, data)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshStatus()
        if (granted) {
            onStartMicrophoneCapture()
        }
    }

    val beatRecentlyFired = System.currentTimeMillis() - audioStatus.peakTriggeredAt < 180L

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(
                title = "Audio & Beat Reactive Haptics",
                subtitle = "Captures internal music/game audio via AudioPlaybackCapture (or Mic fallback) and fires crisp beat-synced pulses."
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = if (audioStatus.isRunning) {
                                when (audioStatus.mode) {
                                    AudioCaptureMode.PLAYBACK_CAPTURE -> "Active: Internal Playback Capture"
                                    AudioCaptureMode.MICROPHONE -> "Active: Microphone Beat Capture"
                                    AudioCaptureMode.NONE -> "Idle"
                                }
                            } else "Engine Idle",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (audioStatus.isRunning) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Real-time bass & transient energy meter",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(
                                if (beatRecentlyFired && audioStatus.isRunning)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                    )
                }

                val barColor = if (beatRecentlyFired) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.primary

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0E141B))
                        .padding(4.dp)
                ) {
                    val fillW = (size.width * audioStatus.currentEnergy.coerceIn(0f, 1f))
                    drawRoundRect(
                        color = barColor,
                        size = Size(fillW, size.height),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                }

                if (!audioStatus.errorMessage.isNullOrBlank()) {
                    Text(
                        text = audioStatus.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            projectionLauncher.launch(mgr.createScreenCaptureIntent())
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                        Text(" Start Internal Audio Capture (MediaProjection)")
                    }

                    FilledTonalButton(
                        onClick = {
                            if (systemStatus.recordAudioGranted) {
                                onStartMicrophoneCapture()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null)
                        Text(" Start Microphone Fallback")
                    }

                    if (audioStatus.isRunning) {
                        OutlinedButton(
                            onClick = onStopAudioReactive,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null)
                            Text(" Stop Audio Reactive")
                        }
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Live Beat Detector Tuning",
                subtitle = "Adjust how aggressively bass hits trigger ERM pulses while playing music."
            ) {
                LabeledSlider(
                    label = "Beat Sensitivity",
                    valueText = formatPercent(audioCfg.sensitivity),
                    value = audioCfg.sensitivity,
                    valueRange = 0.15f..1.0f,
                    onValueChange = { v -> onUpdateAudioSettings { it.copy(sensitivity = v) } }
                )

                LabeledSlider(
                    label = "Bass Focus (Low-Pass Weight)",
                    valueText = formatPercent(audioCfg.bassFocus),
                    value = audioCfg.bassFocus,
                    valueRange = 0.0f..1.0f,
                    onValueChange = { v -> onUpdateAudioSettings { it.copy(bassFocus = v) } },
                    hint = "Higher values react mainly to kick drums and sub-bass instead of vocals."
                )

                LabeledSlider(
                    label = "Peak Pulse Strength",
                    valueText = "${audioCfg.maxAmplitude}/255",
                    value = audioCfg.maxAmplitude.toFloat(),
                    valueRange = 70f..255f,
                    onValueChange = { v -> onUpdateAudioSettings { it.copy(maxAmplitude = v.roundToInt()) } }
                )

                LabeledSlider(
                    label = "Minimum Beat Interval",
                    valueText = "${audioCfg.minIntervalMs} ms",
                    value = audioCfg.minIntervalMs.toFloat(),
                    valueRange = 45f..220f,
                    onValueChange = { v ->
                        onUpdateAudioSettings { it.copy(minIntervalMs = v.roundToInt().toLong()) }
                    },
                    hint = "Keeps rapid hi-hats from turning the ERM motor into a muddy buzz."
                )

                LabeledSlider(
                    label = "Beat Pulse Duration",
                    valueText = "${audioCfg.pulseDurationMs} ms",
                    value = audioCfg.pulseDurationMs.toFloat(),
                    valueRange = 10f..45f,
                    onValueChange = { v ->
                        onUpdateAudioSettings { it.copy(pulseDurationMs = v.roundToInt().toLong()) }
                    }
                )
            }
        }
    }
}
