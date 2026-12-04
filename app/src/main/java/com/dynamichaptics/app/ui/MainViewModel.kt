package com.dynamichaptics.app.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dynamichaptics.app.DynamicHapticsApp
import com.dynamichaptics.app.data.AppConfigState
import com.dynamichaptics.app.engine.HapticUsage
import com.dynamichaptics.app.model.AppNotificationRule
import com.dynamichaptics.app.model.AudioReactiveSettings
import com.dynamichaptics.app.model.HapticPattern
import com.dynamichaptics.app.model.InstalledAppInfo
import com.dynamichaptics.app.model.MotorCalibration
import com.dynamichaptics.app.model.NotificationSettings
import com.dynamichaptics.app.model.TouchHapticSettings
import com.dynamichaptics.app.model.VibratorCapabilities
import com.dynamichaptics.app.model.WaveformStep
import com.dynamichaptics.app.service.AudioReactiveService
import com.dynamichaptics.app.service.AudioReactiveStatus
import com.dynamichaptics.app.util.SystemPermissionsStatus
import com.dynamichaptics.app.util.SystemStatusHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DynamicHapticsApp
    private val repository = app.repository
    private val hapticEngine = app.hapticEngine

    val configState: StateFlow<AppConfigState> = repository.configState
    val audioReactiveStatus: StateFlow<AudioReactiveStatus> = AudioReactiveService.status

    val capabilities: VibratorCapabilities = hapticEngine.getCapabilities()

    private val _systemStatus = MutableStateFlow(SystemStatusHelper.getStatus(application))
    val systemStatus: StateFlow<SystemPermissionsStatus> = _systemStatus.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    init {
        loadInstalledApps()
    }

    fun refreshSystemStatus() {
        _systemStatus.value = SystemStatusHelper.getStatus(app)
    }

    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _installedApps.value = SystemStatusHelper.getLaunchableApps(app)
        }
    }

    fun testPattern(pattern: HapticPattern, usage: HapticUsage = HapticUsage.NOTIFICATION) {
        hapticEngine.playPattern(pattern, configState.value.calibration, usage)
    }

    fun testPatternById(patternId: String, usage: HapticUsage = HapticUsage.NOTIFICATION) {
        val pattern = configState.value.resolvePattern(patternId)
        testPattern(pattern, usage)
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

    fun upsertAppRule(rule: AppNotificationRule) {
        viewModelScope.launch { repository.upsertAppRule(rule) }
    }

    fun removeAppRule(packageName: String) {
        viewModelScope.launch { repository.removeAppRule(packageName) }
    }

    fun saveCustomPattern(pattern: HapticPattern) {
        viewModelScope.launch { repository.saveCustomPattern(pattern) }
    }

    fun deleteCustomPattern(patternId: String) {
        viewModelScope.launch { repository.deleteCustomPattern(patternId) }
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
