package com.dynamicpulse.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionGestureDetectorTest {

    @Test
    fun `double chop triggers torch toggle and respects cooldown`() {
        val detector = MotionGestureDetector()

        // First peak
        assertFalse(detector.onLinearAcceleration(18f, 0f, 5f, 1000L, 0.7f, false))
        // Dip between chops
        assertFalse(detector.onLinearAcceleration(2f, 0f, 1f, 1120L, 0.7f, false))
        // Second peak -> triggers
        assertTrue(detector.onLinearAcceleration(19f, 0f, 4f, 1260L, 0.7f, false))

        // Immediate third chop blocked by 1200ms cooldown
        assertFalse(detector.onLinearAcceleration(20f, 0f, 4f, 1500L, 0.7f, false))
        assertFalse(detector.onLinearAcceleration(1f, 0f, 0f, 1600L, 0.7f, false))
        assertFalse(detector.onLinearAcceleration(20f, 0f, 4f, 1750L, 0.7f, false))
    }

    @Test
    fun `chop does not trigger when proximity is near (in pocket)`() {
        val detector = MotionGestureDetector()
        assertFalse(detector.onLinearAcceleration(22f, 0f, 5f, 1000L, 0.9f, true))
        assertFalse(detector.onLinearAcceleration(1f, 0f, 0f, 1120L, 0.9f, true))
        assertFalse(detector.onLinearAcceleration(22f, 0f, 5f, 1260L, 0.9f, true))
    }

    @Test
    fun `flip to shush requires sustained face down with proximity`() {
        val detector = MotionGestureDetector()

        assertEquals(FlipTransition.NONE, detector.onGravitySample(-9.2f, 1000L, true))
        assertEquals(FlipTransition.NONE, detector.onGravitySample(-9.1f, 1400L, true))
        assertEquals(FlipTransition.ENTERED_FACE_DOWN, detector.onGravitySample(-9.3f, 1700L, true))
        assertEquals(FlipTransition.PICKED_UP, detector.onGravitySample(2.0f, 2500L, false))
    }
}
