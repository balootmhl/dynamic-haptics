package com.dynamichaptics.app.service

import android.app.Notification
import android.content.Context
import android.media.AudioManager
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.dynamichaptics.app.DynamicHapticsApp
import com.dynamichaptics.app.engine.HapticUsage
import java.util.concurrent.ConcurrentHashMap

class HapticNotificationListener : NotificationListenerService() {

    private var callMonitor: CallHapticMonitor? = null
    private val lastTriggeredByPkg = ConcurrentHashMap<String, Long>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        val app = application as? DynamicHapticsApp ?: return
        if (callMonitor == null) {
            callMonitor = CallHapticMonitor(this, app.repository, app.hapticEngine)
        }
        callMonitor?.start()
    }

    override fun onListenerDisconnected() {
        callMonitor?.stop()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        callMonitor?.stop()
        callMonitor = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val notification = sbn.notification ?: return
        val flags = notification.flags
        // Skip ongoing media/foreground notifications and group summaries
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0 && sbn.postTime < System.currentTimeMillis() - 3000L) {
            return
        }

        val app = application as? DynamicHapticsApp ?: return
        val config = app.repository.configState.value
        val settings = config.notificationSettings
        if (!settings.enabled) return

        // Refresh call monitor in case READ_PHONE_STATE was granted after service connected
        callMonitor?.start()

        if (settings.onlyWhenScreenOff) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (powerManager?.isInteractive == true) return
        }

        if (settings.respectSilentMode) {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        }

        if (settings.respectDnd) {
            val filter = runCatching { currentInterruptionFilter }.getOrDefault(INTERRUPTION_FILTER_ALL)
            if (filter == INTERRUPTION_FILTER_NONE || filter == INTERRUPTION_FILTER_ALARMS) {
                return
            }
        }

        val rule = config.appRules.firstOrNull { it.packageName == pkg }
        if (rule != null && !rule.enabled) return

        val now = System.currentTimeMillis()
        val last = lastTriggeredByPkg[pkg] ?: 0L
        if (now - last < settings.perAppCooldownMs) return
        lastTriggeredByPkg[pkg] = now

        val patternId = rule?.patternId ?: settings.defaultPatternId
        val pattern = config.resolvePattern(patternId)
        app.hapticEngine.playPattern(
            pattern = pattern,
            calibration = config.calibration,
            usage = HapticUsage.NOTIFICATION
        )
    }
}
