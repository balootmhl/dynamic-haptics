package com.dynamichaptics.app.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.dynamichaptics.app.DynamicHapticsApp
import com.dynamichaptics.app.engine.HapticUsage

class HapticAccessibilityService : AccessibilityService() {

    private var lastClickAt = 0L
    private var lastLongClickAt = 0L
    private var lastScrollAt = 0L
    private var lastWindowAt = 0L
    private var lastWindowPackage: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val app = application as? DynamicHapticsApp ?: return
        val config = app.repository.configState.value
        val touch = config.touchSettings
        if (!touch.enabled) return

        val pkg = event.packageName?.toString()
        if (pkg != null && pkg in touch.excludedPackages) return

        val now = System.currentTimeMillis()
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                if (now - lastClickAt < 35L) return
                lastClickAt = now
                val pattern = config.resolvePattern(touch.onClickPatternId)
                app.hapticEngine.playPattern(pattern, config.calibration, HapticUsage.TOUCH)
            }

            AccessibilityEvent.TYPE_VIEW_LONG_CLICKED -> {
                if (now - lastLongClickAt < 80L) return
                lastLongClickAt = now
                val pattern = config.resolvePattern(touch.onLongClickPatternId)
                app.hapticEngine.playPattern(pattern, config.calibration, HapticUsage.TOUCH)
            }

            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                if (!touch.onScrollEnabled) return
                val cooldown = touch.scrollCooldownMs.coerceAtLeast(30L)
                if (now - lastScrollAt < cooldown) return
                lastScrollAt = now
                val pattern = config.resolvePattern(touch.onScrollPatternId)
                app.hapticEngine.playPattern(pattern, config.calibration, HapticUsage.TOUCH)
            }

            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (!touch.onWindowChangeEnabled) return
                if (pkg == null || pkg == lastWindowPackage) return
                if (now - lastWindowAt < 240L) return
                lastWindowPackage = pkg
                lastWindowAt = now
                val pattern = config.resolvePattern(touch.onWindowChangePatternId)
                app.hapticEngine.playPattern(pattern, config.calibration, HapticUsage.TOUCH)
            }
        }
    }

    override fun onInterrupt() {
        // No-op
    }
}
