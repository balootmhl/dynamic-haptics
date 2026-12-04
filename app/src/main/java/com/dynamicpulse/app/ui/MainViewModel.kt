package com.dynamicpulse.app.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dynamicpulse.app.DynamicPulseApp
import com.dynamicpulse.app.LiveBatteryTelemetry
import com.dynamicpulse.app.PillBurstEvent
import com.dynamicpulse.app.data.AppConfigState
import com.dynamicpulse.app.engine.HapticUsage
import com.dynamicpulse.app.model.AppNotificationRule
import com.dynamicpulse.app.model.AudioReactiveSettings
import com.dynamicpulse.app.model.ContactHapticRule
import com.dynamicpulse.app.model.DynamicPillSettings
import com.dynamicpulse.app.model.GesturePowerSettings
import com.dynamicpulse.app.model.HapticPattern
import com.dynamicpulse.app.model.InstalledAppInfo
import com.dynamicpulse.app.model.MotorCalibration
import com.dynamicpulse.app.model.NotificationSettings
import com.dynamicpulse.app.model.TouchHapticSettings
import com.dynamicpulse.app.model.VibratorCapabilities
import com.dynamicpulse.app.model.WaveformStep
import com.dynamicpulse.app.service.AudioReactiveService
import com.dynamicpulse.app.service.AudioReactiveStatus
import com.dynamicpulse.app.service.PulseGuardianService
import com.dynamicpulse.app.util.SystemPermissionsStatus
import com.dynamicpulse.app.util.SystemStatusHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DynamicPulseApp
    private val repository = app.repository
    private val hapticEngine = app.hapticEngine

    val configState: StateFlow<AppConfigState> = repository.configState
    val audioReactiveStatus: StateFlow<AudioReactiveStatus> = AudioReactiveService.status
    val batteryTelemetry: StateFlow<LiveBatteryTelemetry> = app.batteryTelemetry
    val torchEnabled: StateFlow<Boolean> = app.torchEnabled

    val capabilities: VibratorCapabilities = hapticEngine.getCapabilities()

    private val _systemStatus = MutableStateFlow(SystemStatusHelper.getStatus(application))
    val systemStatus: StateFlow<SystemPermissionsStatus> = _systemStatus.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    init {
        loadInstalledApps()
        syncGuardianService()
    }

    fun refreshSystemStatus() {
        _systemStatus.value = SystemStatusHelper.getStatus(app)
        syncGuardianService()
    }

    fun syncGuardianService() {
        PulseGuardianService.syncWithConfig(app, configState.value)
    }

    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _installedApps.value = SystemStatusHelper.getLaunchableApps(app)
        }
    }

    fun testPattern(pattern: HapticPattern, usage: HapticUsage = HapticUsage.NOTIFICATION) {
        hapticEngine.playPattern(pattern, configState.value.calibration, usage)
    }

    fun testSteps(steps: List<WaveformStep>) {
        hapticEngine.playSteps(steps, configState.value.calibration, HapticUsage.NOTIFICATION)
    }

    fun stopVibration() {
        hapticEngine.stop()
    }

    fun updateCalibration(transform: (MotorCalibration) -> MotorCalibration) {
        viewModelScope.launch { repository.updateCalibration(transform) }
    }

    fun updateNotificationSettings(transform: (NotificationSettings) -> NotificationSettings) {
        viewModelScope.launch { repository.updateNotificationSettings(transform) }
    }

    fun updateTouchSettings(transform: (TouchHapticSettings) -> TouchHapticSettings) {
        viewModelScope.launch { repository.updateTouchSettings(transform) }
    }

    fun updateAudioSettings(transform: (AudioReactiveSettings) -> AudioReactiveSettings) {
        viewModelScope.launch { repository.updateAudioSettings(transform) }
    }

    fun updateGesturePowerSettings(transform: (GesturePowerSettings) -> GesturePowerSettings) {
        viewModelScope.launch {
            repository.updateGesturePowerSettings(transform)
            PulseGuardianService.syncWithConfig(app, repository.configState.value)
        }
    }

    fun updatePillSettings(transform: (DynamicPillSettings) -> DynamicPillSettings) {
        viewModelScope.launch {
            repository.updatePillSettings(transform)
            PulseGuardianService.syncWithConfig(app, repository.configState.value)
        }
    }

    fun upsertAppRule(rule: AppNotificationRule) {
        viewModelScope.launch { repository.upsertAppRule(rule) }
    }

    fun removeAppRule(packageName: String) {
        viewModelScope.launch { repository.removeAppRule(packageName) }
    }

    fun upsertContactRule(rule: ContactHapticRule) {
        viewModelScope.launch { repository.upsertContactRule(rule) }
    }

    fun removeContactRule(ruleId: String) {
        viewModelScope.launch { repository.removeContactRule(ruleId) }
    }

    fun saveCustomPattern(pattern: HapticPattern) {
        viewModelScope.launch { repository.saveCustomPattern(pattern) }
    }

    fun deleteCustomPattern(patternId: String) {
        viewModelScope.launch { repository.deleteCustomPattern(patternId) }
    }

    fun triggerSamplePillBurst() {
        val tel = batteryTelemetry.value
        app.emitPillBurst(
            PillBurstEvent.ChargingConnected(
                percent = tel.levelPercent.takeIf { it > 0 } ?: 78,
                watts = tel.watts.takeIf { it > 0.1f } ?: 14.5f
            )
        )
    }

    fun startPlaybackCapture(resultCode: Int, data: Intent) {
        AudioReactiveService.startPlaybackCapture(app, resultCode, data)
    }

    fun startMicrophoneCapture() {
        AudioReactiveService.startMicrophoneCapture(app)
    }

    fun stopAudioReactive() {
        AudioReactiveService.stopService(app)
    }
}
