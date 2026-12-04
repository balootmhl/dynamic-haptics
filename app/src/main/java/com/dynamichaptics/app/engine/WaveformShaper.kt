package com.dynamichaptics.app.engine

import com.dynamichaptics.app.model.MotorCalibration
import com.dynamichaptics.app.model.WaveformStep
import kotlin.math.roundToInt

data class ShapedWaveform(
    val timings: LongArray,
    val amplitudes: IntArray,
    val supportsAmplitude: Boolean
)

/**
 * Compensates for ERM (Eccentric Rotating Mass) inertia and harshness by:
 * 1. Scaling overall intensity down from harsh 255 saturation.
 * 2. Applying a short high-torque kick on brief taps so the rotor spins up quickly.
 * 3. Capping long continuous vibrations and tapering tails to eliminate sluggish buzzing.
 * 4. Falling back to micro duty-cycles if the kernel HAL lacks amplitude control.
 */
object WaveformShaper {

    fun shape(
        steps: List<WaveformStep>,
        calibration: MotorCalibration,
        hasAmplitudeControl: Boolean
    ): ShapedWaveform {
        if (steps.isEmpty()) {
            return ShapedWaveform(longArrayOf(), intArrayOf(), hasAmplitudeControl)
        }

        val shapedSteps = mutableListOf<WaveformStep>()

        for (step in steps) {
            val dur = step.durationMs.coerceAtLeast(1L)
            if (step.amplitude <= 0) {
                shapedSteps.add(WaveformStep(dur, 0))
                continue
            }

            if (!hasAmplitudeControl) {
                appendDutyCycleFallback(shapedSteps, dur, step.amplitude, calibration)
                continue
            }

            val scaled = scaleAmplitude(step.amplitude, calibration)
            val maxPulse = calibration.maxPulseMs.coerceAtLeast(15L)

            if (dur <= maxPulse) {
                if (calibration.crispOverdriveBoost && dur in 10L..35L && calibration.kickIsValid(dur)) {
                    val kickMs = calibration.crispKickMs.coerceIn(5L, dur - 4L)
                    val kickAmp = (scaled * 1.28f).roundToInt().coerceIn(scaled, 255)
                    val bodyAmp = (scaled * 0.72f).roundToInt().coerceIn(calibration.ermMinAmplitude, 255)
                    shapedSteps.add(WaveformStep(kickMs, kickAmp))
                    shapedSteps.add(WaveformStep(dur - kickMs, bodyAmp))
                } else {
                    shapedSteps.add(WaveformStep(dur, scaled))
                }
            } else {
                // Break overly long sluggish pulses into capped bursts with optional taper
                var remaining = dur
                while (remaining > 0L) {
                    val chunk = remaining.coerceAtMost(maxPulse)
                    if (calibration.tailTaperEnabled && chunk >= 20L) {
                        val mainDur = (chunk * 0.75f).roundToInt().toLong().coerceAtLeast(10L)
                        val taperDur = chunk - mainDur
                        val taperAmp = (scaled * 0.55f).roundToInt().coerceIn(calibration.ermMinAmplitude, 255)
                        shapedSteps.add(WaveformStep(mainDur, scaled))
                        if (taperDur > 0L) {
                            shapedSteps.add(WaveformStep(taperDur, taperAmp))
                        }
                    } else {
                        shapedSteps.add(WaveformStep(chunk, scaled))
                    }
                    remaining -= chunk
                    if (remaining > 0L) {
                        // Brief silence break prevents continuous ERM drone
                        shapedSteps.add(WaveformStep(18L, 0))
                    }
                }
            }
        }

        val merged = mergeAdjacentZeroes(shapedSteps)
        val timings = LongArray(merged.size) { merged[it].durationMs }
        val amplitudes = IntArray(merged.size) { merged[it].amplitude }
        return ShapedWaveform(timings, amplitudes, hasAmplitudeControl)
    }

    private fun MotorCalibration.kickIsValid(dur: Long): Boolean {
        return crispKickMs in 4L until dur
    }

    private fun scaleAmplitude(rawAmplitude: Int, calibration: MotorCalibration): Int {
        val clampedRaw = rawAmplitude.coerceIn(1, 255)
        val minAmp = calibration.ermMinAmplitude.coerceIn(1, 220)
        val scaled = (clampedRaw * calibration.globalIntensity.coerceIn(0.15f, 1.0f)).roundToInt()
        return scaled.coerceIn(minAmp, 255)
    }

    private fun appendDutyCycleFallback(
        out: MutableList<WaveformStep>,
        dur: Long,
        rawAmplitude: Int,
        calibration: MotorCalibration
    ) {
        val intensity = (rawAmplitude / 255f) * calibration.globalIntensity
        val capped = dur.coerceAtMost(calibration.maxPulseMs.coerceAtLeast(18L))
        if (intensity >= 0.7f || capped <= 22L) {
            out.add(WaveformStep(capped, 255))
        } else {
            val onMs = (capped * intensity.coerceIn(0.35f, 0.85f)).roundToInt().toLong().coerceAtLeast(8L)
            val offMs = (capped - onMs).coerceAtLeast(6L)
            out.add(WaveformStep(onMs, 255))
            out.add(WaveformStep(offMs, 0))
        }
    }

    private fun mergeAdjacentZeroes(steps: List<WaveformStep>): List<WaveformStep> {
        val result = mutableListOf<WaveformStep>()
        for (step in steps) {
            val last = result.lastOrNull()
            if (last != null && last.amplitude == 0 && step.amplitude == 0) {
                result[result.lastIndex] = WaveformStep(last.durationMs + step.durationMs, 0)
            } else {
                result.add(step)
            }
        }
        return result
    }
}
