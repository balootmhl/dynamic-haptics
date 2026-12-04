package com.dynamichaptics.app.engine

import com.dynamichaptics.app.model.MotorCalibration
import com.dynamichaptics.app.model.WaveformStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformShaperTest {

    @Test
    fun `short tap applies crisp overdrive kick when enabled`() {
        val steps = listOf(WaveformStep(durationMs = 16L, amplitude = 180))
        val calibration = MotorCalibration(
            globalIntensity = 0.7f,
            maxPulseMs = 55L,
            ermMinAmplitude = 55,
            crispOverdriveBoost = true,
            crispKickMs = 10L
        )

        val shaped = WaveformShaper.shape(steps, calibration, hasAmplitudeControl = true)

        assertEquals(2, shaped.timings.size)
        assertEquals(10L, shaped.timings[0])
        assertEquals(6L, shaped.timings[1])
        assertTrue(shaped.amplitudes[0] > shaped.amplitudes[1])
    }

    @Test
    fun `long pulse is split and capped to prevent sluggish ERM drone`() {
        val steps = listOf(WaveformStep(durationMs = 140L, amplitude = 240))
        val calibration = MotorCalibration(
            globalIntensity = 0.65f,
            maxPulseMs = 50L,
            ermMinAmplitude = 50,
            tailTaperEnabled = true
        )

        val shaped = WaveformShaper.shape(steps, calibration, hasAmplitudeControl = true)

        assertTrue(shaped.timings.all { it <= 50L })
        assertTrue(shaped.amplitudes.any { it == 0 })
    }

    @Test
    fun `no amplitude control falls back to micro duty cycle`() {
        val steps = listOf(WaveformStep(durationMs = 100L, amplitude = 120))
        val calibration = MotorCalibration(maxPulseMs = 40L)

        val shaped = WaveformShaper.shape(steps, calibration, hasAmplitudeControl = false)

        assertTrue(shaped.timings.isNotEmpty())
        assertTrue(shaped.timings.all { it <= 40L })
    }
}
