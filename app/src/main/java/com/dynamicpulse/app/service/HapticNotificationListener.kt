package com.dynamicpulse.app.service

import android.app.Notification
import android.content.Context
import android.media.AudioManager
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.dynamicpulse.app.DynamicPulseApp
import com.dynamicpulse.app.PillBurstEvent
import com.dynamicpulse.app.engine.HapticUsage
import com.dynamicpulse.app.engine.NotificationRuleResolver
import java.util.concurrent.ConcurrentHashMap

class HapticNotificationListener : NotificationListenerService() {

    private var callMonitor: CallHapticMonitor? = null
    private val lastTriggeredByPkg = ConcurrentHashMap<String, Long>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        val app = application as? DynamicPulseApp ?: return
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
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0 &&
            sbn.postTime < System.currentTimeMillis() - 3000L
        ) {
            return
        }

        val app = application as? DynamicPulseApp ?: return
        val config = app.repository.configState.value

        val extras = notification.extras
        val convTitle = extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString().orEmpty()
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val effectiveTitle = convTitle.ifBlank { title }

        // Forward non-sensitive glance metadata to Dynamic Pill if active
        if (config.pillSettings.enabled && config.pillSettings.showNotificationGlance && effectiveTitle.isNotBlank()) {
            val appLabel = runCatching {
                val ai = packageManager.getApplicationInfo(pkg, 0)
                packageManager.getApplicationLabel(ai).toString()
            }.getOrDefault(pkg.substringAfterLast('.'))

            app.emitPillBurst(
                PillBurstEvent.NotificationGlance(
                    packageName = pkg,
                    appName = appLabel,
                    title = effectiveTitle,
                    subtitle = text.take(64)
                )
            )
        }

        val settings = config.notificationSettings
        if (!settings.enabled) return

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

        val resolution = NotificationRuleResolver.resolve(pkg, effectiveTitle, config)
        if (!resolution.shouldVibrate || resolution.patternId == null) return

        val now = System.currentTimeMillis()
        val last = lastTriggeredByPkg[pkg] ?: 0L
        if (now - last < settings.perAppCooldownMs) return
        lastTriggeredByPkg[pkg] = now

        val pattern = config.resolvePattern(resolution.patternId)
        app.hapticEngine.playPattern(
            pattern = pattern,
            calibration = config.calibration,
            usage = HapticUsage.NOTIFICATION
        )
    }
}
