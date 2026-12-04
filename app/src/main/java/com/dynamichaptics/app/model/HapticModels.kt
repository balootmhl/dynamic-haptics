package com.dynamichaptics.app.model

import kotlinx.serialization.Serializable

@Serializable
data class WaveformStep(
    val durationMs: Long,
    val amplitude: Int // 0 = silence, 1..255 = vibration strength
)

@Serializable
enum class PatternCategory {
    TAP,
    NOTIFICATION,
    CALL,
    CREATIVE,
    CUSTOM
}

@Serializable
data class HapticPattern(
    val id: String,
    val name: String,
    val description: String,
    val category: PatternCategory,
    val steps: List<WaveformStep>,
    val isBuiltIn: Boolean = false
)

/**
 * Tuning parameters specifically designed to tame harsh, sluggish ERM motors
 * (such as Redmi Note 7 Pro's coin/cylindrical ERM) into crisper, softer transients.
 */
@Serializable
data class MotorCalibration(
    val globalIntensity: Float = 0.68f,
    val maxPulseMs: Long = 55L,
    val ermMinAmplitude: Int = 55,
    val crispOverdriveBoost: Boolean = true,
    val crispKickMs: Long = 10L,
    val tailTaperEnabled: Boolean = true
)

@Serializable
data class AppNotificationRule(
    val packageName: String,
    val appLabel: String,
    val patternId: String,
    val enabled: Boolean = true
)

@Serializable
data class NotificationSettings(
    val enabled: Boolean = true,
    val defaultPatternId: String = "taptic_double",
    val callEnabled: Boolean = true,
    val callPatternId: String = "call_pulse",
    val respectSilentMode: Boolean = true,
    val respectDnd: Boolean = true,
    val onlyWhenScreenOff: Boolean = false,
    val perAppCooldownMs: Long = 1500L,
    val guidedMuteCompleted: Boolean = false
)

@Serializable
data class TouchHapticSettings(
    val enabled: Boolean = false,
    val onClickPatternId: String = "taptic_tap",
    val onLongClickPatternId: String = "taptic_thud",
    val onScrollEnabled: Boolean = true,
    val onScrollPatternId: String = "scroll_tick",
    val scrollCooldownMs: Long = 65L,
    val onWindowChangeEnabled: Boolean = false,
    val onWindowChangePatternId: String = "soft_tick",
    val excludedPackages: Set<String> = setOf(
        "com.google.android.inputmethod.latin",
        "com.dynamichaptics.app"
    )
)

@Serializable
data class AudioReactiveSettings(
    val sensitivity: Float = 0.65f,
    val bassFocus: Float = 0.78f,
    val maxAmplitude: Int = 185,
    val minIntervalMs: Long = 80L,
    val pulseDurationMs: Long = 22L,
    val preferPlaybackCapture: Boolean = true
)

data class VibratorCapabilities(
    val hasVibrator: Boolean,
    val hasAmplitudeControl: Boolean,
    val vibratorCount: Int,
    val resonantFrequencyHz: Float?,
    val qFactor: Float?,
    val supportedPrimitives: List<String>,
    val deviceModel: String,
    val androidVersion: String
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)
