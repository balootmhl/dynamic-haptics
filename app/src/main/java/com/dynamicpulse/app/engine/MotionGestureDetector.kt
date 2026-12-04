package com.dynamicpulse.app.engine

import kotlin.math.abs

enum class FlipTransition {
    NONE,
    ENTERED_FACE_DOWN,
    PICKED_UP
}

/**
 * Pure Kotlin state machine for Moto-style Chop-Chop flashlight and Flip-to-Shush DND.
 * Designed to reject walking cadence, pocket jostles, and single accidental bumps.
 */
class MotionGestureDetector {

    private var firstPeakAtMs = 0L
    private var sawDipBetweenPeaks = false
    private var lastChopTriggeredAtMs = 0L

    private var faceDownSinceMs = 0L
    private var isCurrentlyFaceDown = false

    fun reset() {
        firstPeakAtMs = 0L
        sawDipBetweenPeaks = false
        faceDownSinceMs = 0L
        isCurrentlyFaceDown = false
    }

    fun onLinearAcceleration(
        x: Float,
        y: Float,
        z: Float,
        timestampMs: Long,
        sensitivity: Float,
        isProximityNear: Boolean
    ): Boolean {
        if (isProximityNear) {
            firstPeakAtMs = 0L
            sawDipBetweenPeaks = false
            return false
        }
        if (lastChopTriggeredAtMs > 0L && timestampMs - lastChopTriggeredAtMs < 1200L) {
            return false
        }

        val sens = sensitivity.coerceIn(0.15f, 1.0f)
        val peakThreshold = 22.0f - (sens * 8.5f) // 13.5 .. 20.7 m/s^2
        val dipThreshold = peakThreshold * 0.55f

        val lateralMagnitude = abs(x) + (abs(z) * 0.65f) + (abs(y) * 0.2f)

        if (firstPeakAtMs == 0L) {
            if (lateralMagnitude >= peakThreshold) {
                firstPeakAtMs = timestampMs
                sawDipBetweenPeaks = false
            }
            return false
        }

        val elapsed = timestampMs - firstPeakAtMs
        if (elapsed > 650L) {
            firstPeakAtMs = if (lateralMagnitude >= peakThreshold) timestampMs else 0L
            sawDipBetweenPeaks = false
            return false
        }

        if (!sawDipBetweenPeaks) {
            if (lateralMagnitude < dipThreshold) {
                sawDipBetweenPeaks = true
            }
            return false
        }

        if (elapsed >= 110L && lateralMagnitude >= peakThreshold) {
            firstPeakAtMs = 0L
            sawDipBetweenPeaks = false
            lastChopTriggeredAtMs = timestampMs
            return true
        }

        return false
    }

    fun onGravitySample(
        z: Float,
        timestampMs: Long,
        isProximityNear: Boolean
    ): FlipTransition {
        val faceDownNow = z < -8.2f && isProximityNear
        if (!isCurrentlyFaceDown) {
            if (faceDownNow) {
                if (faceDownSinceMs == 0L) {
                    faceDownSinceMs = timestampMs
                } else if (timestampMs - faceDownSinceMs >= 650L) {
                    isCurrentlyFaceDown = true
                    return FlipTransition.ENTERED_FACE_DOWN
                }
            } else {
                faceDownSinceMs = 0L
            }
            return FlipTransition.NONE
        } else {
            if (z > -5.5f || !isProximityNear) {
                isCurrentlyFaceDown = false
                faceDownSinceMs = 0L
                return FlipTransition.PICKED_UP
            }
            return FlipTransition.NONE
        }
    }
}
