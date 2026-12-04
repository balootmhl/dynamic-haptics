package com.dynamichaptics.app.engine

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.dynamichaptics.app.model.HapticPattern
import com.dynamichaptics.app.model.MotorCalibration
import com.dynamichaptics.app.model.VibratorCapabilities
import com.dynamichaptics.app.model.WaveformStep
import kotlin.math.roundToInt

enum class HapticUsage {
    TOUCH,
    NOTIFICATION,
    RINGTONE,
    MEDIA
}

class HapticEngine(context: Context) {

    private val appContext = context.applicationContext

    private val vibratorManager: VibratorManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        } else {
            null
        }

    @Suppress("DEPRECATION")
    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && vibratorManager != null) {
            vibratorManager.defaultVibrator
        } else {
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    fun getCapabilities(): VibratorCapabilities {
        val primitiveNames = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val candidates = listOf(
                VibrationEffect.Composition.PRIMITIVE_CLICK to "CLICK",
                VibrationEffect.Composition.PRIMITIVE_TICK to "TICK",
                VibrationEffect.Composition.PRIMITIVE_THUD to "THUD",
                VibrationEffect.Composition.PRIMITIVE_SPIN to "SPIN",
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE to "QUICK_RISE",
                VibrationEffect.Composition.PRIMITIVE_QUICK_FALL to "QUICK_FALL",
                VibrationEffect.Composition.PRIMITIVE_SLOW_RISE to "SLOW_RISE",
                VibrationEffect.Composition.PRIMITIVE_LOW_TICK to "LOW_TICK"
            )
            candidates.forEach { (id, label) ->
                val supported = runCatching { vibrator.areAllPrimitivesSupported(id) }.getOrDefault(false)
                if (supported) primitiveNames.add(label)
            }
        }

        val resonantFreq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { vibrator.resonantFrequency }.getOrNull()?.takeIf { !it.isNaN() && it > 0f }
        } else {
            null
        }

        val qFactor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { vibrator.qFactor }.getOrNull()?.takeIf { !it.isNaN() && it > 0f }
        } else {
            null
        }

        val count = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && vibratorManager != null) {
            vibratorManager.vibratorIds.size
        } else if (vibrator.hasVibrator()) 1 else 0

        return VibratorCapabilities(
            hasVibrator = vibrator.hasVibrator(),
            hasAmplitudeControl = vibrator.hasAmplitudeControl(),
            vibratorCount = count,
            resonantFrequencyHz = resonantFreq,
            qFactor = qFactor,
            supportedPrimitives = primitiveNames,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
    }

    fun playPattern(
        pattern: HapticPattern,
        calibration: MotorCalibration,
        usage: HapticUsage = HapticUsage.NOTIFICATION,
        repeatIndex: Int = -1
    ) {
        playSteps(pattern.steps, calibration, usage, repeatIndex)
    }

    fun playSteps(
        steps: List<WaveformStep>,
        calibration: MotorCalibration,
        usage: HapticUsage = HapticUsage.NOTIFICATION,
        repeatIndex: Int = -1
    ) {
        if (!vibrator.hasVibrator() || steps.isEmpty()) return

        val hasAmp = vibrator.hasAmplitudeControl()
        val shaped = WaveformShaper.shape(steps, calibration, hasAmp)
        if (shaped.timings.isEmpty()) return

        val effect = if (shaped.supportsAmplitude) {
            VibrationEffect.createWaveform(shaped.timings, shaped.amplitudes, repeatIndex)
        } else {
            // Convert amplitude > 0 steps into alternating 0/non-zero pattern for legacy createWaveform
            val fallbackTimings = convertToLegacyTimings(shaped.timings, shaped.amplitudes)
            if (fallbackTimings.isEmpty()) return
            VibrationEffect.createWaveform(fallbackTimings, repeatIndex)
        }

        dispatchEffect(effect, usage)
    }

    fun playCrispPulse(
        durationMs: Long,
        amplitude: Int,
        calibration: MotorCalibration,
        usage: HapticUsage = HapticUsage.MEDIA
    ) {
        if (!vibrator.hasVibrator()) return
        val dur = durationMs.coerceIn(6L, calibration.maxPulseMs.coerceAtLeast(12L))
        val amp = amplitude.coerceIn(1, 255)
        if (vibrator.hasAmplitudeControl()) {
            val scaled = (amp * calibration.globalIntensity.coerceIn(0.15f, 1.0f))
                .roundToInt()
                .coerceIn(calibration.ermMinAmplitude.coerceIn(1, 220), 255)
            val effect = VibrationEffect.createOneShot(dur, scaled)
            dispatchEffect(effect, usage)
        } else {
            val effect = VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE)
            dispatchEffect(effect, usage)
        }
    }

    fun stop() {
        runCatching { vibrator.cancel() }
    }

    private fun dispatchEffect(effect: VibrationEffect, usage: HapticUsage) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrUsage = when (usage) {
                    HapticUsage.TOUCH -> VibrationAttributes.USAGE_TOUCH
                    HapticUsage.NOTIFICATION -> VibrationAttributes.USAGE_NOTIFICATION
                    HapticUsage.RINGTONE -> VibrationAttributes.USAGE_RINGTONE
                    HapticUsage.MEDIA -> VibrationAttributes.USAGE_MEDIA
                }
                val attrs = VibrationAttributes.Builder()
                    .setUsage(attrUsage)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(
                        when (usage) {
                            HapticUsage.TOUCH -> AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
                            HapticUsage.NOTIFICATION -> AudioAttributes.USAGE_NOTIFICATION
                            HapticUsage.RINGTONE -> AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                            HapticUsage.MEDIA -> AudioAttributes.USAGE_MEDIA
                        }
                    )
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, audioAttrs)
            }
        }
    }

    /**
     * `VibrationEffect.createWaveform(long[] timings, int repeat)` expects alternating
     * [off, on, off, on...] durations starting with an initial wait.
     */
    private fun convertToLegacyTimings(timings: LongArray, amplitudes: IntArray): LongArray {
        val out = mutableListOf<Long>()
        var expectingOff = true
        for (i in timings.indices) {
            val isOn = amplitudes[i] > 0
            val dur = timings[i].coerceAtLeast(1L)
            if (expectingOff) {
                if (!isOn) {
                    out.add(dur)
                    expectingOff = false
                } else {
                    out.add(0L)
                    out.add(dur)
                    expectingOff = true
                }
            } else {
                if (isOn) {
                    out.add(dur)
                    expectingOff = true
                } else {
                    out[out.lastIndex] = out.last() + dur
                }
            }
        }
        return out.toLongArray()
    }
}
