package com.dynamicpulse.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dynamicpulse.app.ui.MainViewModel
import com.dynamicpulse.app.ui.screens.AudioReactiveScreen
import com.dynamicpulse.app.ui.screens.DashboardScreen
import com.dynamicpulse.app.ui.screens.DynamicPillScreen
import com.dynamicpulse.app.ui.screens.GesturesPowerScreen
import com.dynamicpulse.app.ui.screens.PulseModule
import com.dynamicpulse.app.ui.screens.RulesScreen
import com.dynamicpulse.app.ui.screens.StudioScreen
import com.dynamicpulse.app.ui.screens.TouchHapticsScreen
import com.dynamicpulse.app.ui.theme.DynamicPulseTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DynamicPulseTheme {
                DynamicPulseRoot(viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DynamicPulseRoot(viewModel: MainViewModel) {
    val config by viewModel.configState.collectAsStateWithLifecycle()
    val systemStatus by viewModel.systemStatus.collectAsStateWithLifecycle()
    val audioStatus by viewModel.audioReactiveStatus.collectAsStateWithLifecycle()
    val batteryTelemetry by viewModel.batteryTelemetry.collectAsStateWithLifecycle()
    val torchEnabled by viewModel.torchEnabled.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var currentModule by rememberSaveable { mutableStateOf(PulseModule.HOME) }

    BackHandler(enabled = currentModule != PulseModule.HOME) {
        currentModule = PulseModule.HOME
    }

    val topTitle = when (currentModule) {
        PulseModule.HOME -> "DynamicPulse"
        PulseModule.STUDIO -> "ERM Studio & Waveform Tuner"
        PulseModule.ALERTS -> "Alerts & VIP Contacts"
        PulseModule.TOUCH -> "UI Touch & Scroll Engine"
        PulseModule.AUDIO -> "Audio Beat Reactive"
        PulseModule.GESTURES_POWER -> "Gestures & Charge Guardian"
        PulseModule.DYNAMIC_PILL -> "Dynamic Notch Pill"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = topTitle,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    if (currentModule != PulseModule.HOME) {
                        IconButton(onClick = { currentModule = PulseModule.HOME }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Hub"
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentModule) {
                PulseModule.HOME -> DashboardScreen(
                    capabilities = viewModel.capabilities,
                    systemStatus = systemStatus,
                    config = config,
                    audioStatus = audioStatus,
                    batteryTelemetry = batteryTelemetry,
                    onOpenModule = { currentModule = it },
                    onToggleAlerts = { enabled ->
                        viewModel.updateNotificationSettings { it.copy(enabled = enabled) }
                    },
                    onToggleTouch = { enabled ->
                        viewModel.updateTouchSettings { it.copy(enabled = enabled) }
                    },
                    onTogglePill = { enabled ->
                        viewModel.updatePillSettings { it.copy(enabled = enabled) }
                    },
                    onRefreshStatus = viewModel::refreshSystemStatus,
                    onTestPattern = { viewModel.testPattern(it) },
                    onMarkGuidedMuteDone = { done ->
                        viewModel.updateNotificationSettings { it.copy(guidedMuteCompleted = done) }
                    }
                )

                PulseModule.STUDIO -> StudioScreen(
                    config = config,
                    onUpdateCalibration = viewModel::updateCalibration,
                    onTestSteps = viewModel::testSteps,
                    onTestPattern = { viewModel.testPattern(it) },
                    onStopVibration = viewModel::stopVibration,
                    onSaveCustomPattern = viewModel::saveCustomPattern,
                    onDeleteCustomPattern = viewModel::deleteCustomPattern
                )

                PulseModule.ALERTS -> RulesScreen(
                    config = config,
                    systemStatus = systemStatus,
                    installedApps = installedApps,
                    onUpdateNotificationSettings = viewModel::updateNotificationSettings,
                    onUpsertAppRule = viewModel::upsertAppRule,
                    onRemoveAppRule = viewModel::removeAppRule,
                    onUpsertContactRule = viewModel::upsertContactRule,
                    onRemoveContactRule = viewModel::removeContactRule,
                    onTestPattern = { viewModel.testPattern(it) }
                )

                PulseModule.TOUCH -> TouchHapticsScreen(
                    config = config,
                    systemStatus = systemStatus,
                    installedApps = installedApps,
                    onUpdateTouchSettings = viewModel::updateTouchSettings,
                    onTestPattern = { viewModel.testPattern(it) }
                )

                PulseModule.AUDIO -> AudioReactiveScreen(
                    config = config,
                    audioStatus = audioStatus,
                    systemStatus = systemStatus,
                    onRefreshStatus = viewModel::refreshSystemStatus,
                    onStartPlaybackCapture = viewModel::startPlaybackCapture,
                    onStartMicrophoneCapture = viewModel::startMicrophoneCapture,
                    onStopAudioReactive = viewModel::stopAudioReactive,
                    onUpdateAudioSettings = viewModel::updateAudioSettings
                )

                PulseModule.GESTURES_POWER -> GesturesPowerScreen(
                    config = config,
                    telemetry = batteryTelemetry,
                    torchEnabled = torchEnabled,
                    systemStatus = systemStatus,
                    onUpdateGesturePowerSettings = viewModel::updateGesturePowerSettings,
                    onTestPattern = { viewModel.testPattern(it) }
                )

                PulseModule.DYNAMIC_PILL -> DynamicPillScreen(
                    config = config,
                    systemStatus = systemStatus,
                    onUpdatePillSettings = viewModel::updatePillSettings,
                    onTestBurst = viewModel::triggerSamplePillBurst
                )
            }
        }
    }
}
