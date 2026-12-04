package com.dynamichaptics.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dynamichaptics.app.ui.MainViewModel
import com.dynamichaptics.app.ui.screens.AudioReactiveScreen
import com.dynamichaptics.app.ui.screens.DashboardScreen
import com.dynamichaptics.app.ui.screens.RulesScreen
import com.dynamichaptics.app.ui.screens.StudioScreen
import com.dynamichaptics.app.ui.screens.TouchHapticsScreen
import com.dynamichaptics.app.ui.theme.DynamicHapticsTheme

private data class NavTab(
    val label: String,
    val title: String,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DynamicHapticsTheme {
                DynamicHapticsRoot(viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DynamicHapticsRoot(viewModel: MainViewModel) {
    val config by viewModel.configState.collectAsStateWithLifecycle()
    val systemStatus by viewModel.systemStatus.collectAsStateWithLifecycle()
    val audioStatus by viewModel.audioReactiveStatus.collectAsStateWithLifecycle()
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

    val tabs = listOf(
        NavTab("Home", "DynamicHaptics", Icons.Rounded.Home),
        NavTab("Studio", "Waveform Studio & ERM Tuner", Icons.Rounded.Tune),
        NavTab("Alerts", "Notifications & Calls", Icons.Rounded.NotificationsActive),
        NavTab("Touch", "UI Touch Haptics", Icons.Rounded.TouchApp),
        NavTab("Audio", "Audio Reactive", Icons.Rounded.GraphicEq)
    )
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = tabs[selectedTab].title,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        androidx.compose.foundation.layout.Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> DashboardScreen(
                    capabilities = viewModel.capabilities,
                    systemStatus = systemStatus,
                    config = config,
                    onRefreshStatus = viewModel::refreshSystemStatus,
                    onTestPattern = { viewModel.testPattern(it) },
                    onMarkGuidedMuteDone = { done ->
                        viewModel.updateNotificationSettings { it.copy(guidedMuteCompleted = done) }
                    }
                )

                1 -> StudioScreen(
                    config = config,
                    onUpdateCalibration = viewModel::updateCalibration,
                    onTestSteps = viewModel::testSteps,
                    onTestPattern = { viewModel.testPattern(it) },
                    onStopVibration = viewModel::stopVibration,
                    onSaveCustomPattern = viewModel::saveCustomPattern,
                    onDeleteCustomPattern = viewModel::deleteCustomPattern
                )

                2 -> RulesScreen(
                    config = config,
                    systemStatus = systemStatus,
                    installedApps = installedApps,
                    onUpdateNotificationSettings = viewModel::updateNotificationSettings,
                    onUpsertAppRule = viewModel::upsertAppRule,
                    onRemoveAppRule = viewModel::removeAppRule,
                    onTestPattern = { viewModel.testPattern(it) }
                )

                3 -> TouchHapticsScreen(
                    config = config,
                    systemStatus = systemStatus,
                    installedApps = installedApps,
                    onUpdateTouchSettings = viewModel::updateTouchSettings,
                    onTestPattern = { viewModel.testPattern(it) }
                )

                4 -> AudioReactiveScreen(
                    config = config,
                    audioStatus = audioStatus,
                    systemStatus = systemStatus,
                    onRefreshStatus = viewModel::refreshSystemStatus,
                    onStartPlaybackCapture = viewModel::startPlaybackCapture,
                    onStartMicrophoneCapture = viewModel::startMicrophoneCapture,
                    onStopAudioReactive = viewModel::stopAudioReactive,
                    onUpdateAudioSettings = viewModel::updateAudioSettings
                )
            }
        }
    }
}
