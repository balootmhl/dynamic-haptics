package com.dynamicpulse.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.dynamicpulse.app.DynamicPulseApp
import com.dynamicpulse.app.LiveBatteryTelemetry
import com.dynamicpulse.app.MainActivity
import com.dynamicpulse.app.PillBurstEvent
import com.dynamicpulse.app.data.AppConfigState
import com.dynamicpulse.app.engine.FlipTransition
import com.dynamicpulse.app.engine.HapticUsage
import com.dynamicpulse.app.engine.MotionGestureDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

class PulseGuardianService : Service(), SensorEventListener {

    companion object {
        private const val SERVICE_CHANNEL_ID = "pulse_guardian_service"
        private const val ALARM_CHANNEL_ID = "charge_guardian_alarm"
        private const val SERVICE_NOTIFICATION_ID = 5010
        private const val CHARGE_ALARM_NOTIFICATION_ID = 5011

        private const val ACTION_DISMISS_CHARGE_ALARM = "com.dynamicpulse.app.action.DISMISS_CHARGE_ALARM"
        private const val ACTION_SNOOZE_CHARGE_ALARM = "com.dynamicpulse.app.action.SNOOZE_CHARGE_ALARM"
        private const val ACTION_REFRESH_STATE = "com.dynamicpulse.app.action.REFRESH_GUARDIAN"

        fun shouldRun(config: AppConfigState): Boolean {
            val g = config.gesturePowerSettings
            val p = config.pillSettings
            return g.magSafeChargeHapticEnabled ||
                g.unlockHapticEnabled ||
                g.chargeGuardianEnabled ||
                g.chopFlashlightEnabled ||
                g.flipToShushEnabled ||
                p.enabled
        }

        fun syncWithConfig(context: Context, config: AppConfigState) {
            if (shouldRun(config)) {
                val intent = Intent(context, PulseGuardianService::class.java).setAction(ACTION_REFRESH_STATE)
                runCatching { ContextCompat.startForegroundService(context, intent) }
            } else {
                context.stopService(Intent(context, PulseGuardianService::class.java))
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val gestureDetector = MotionGestureDetector()

    private var sensorManager: SensorManager? = null
    private var cameraManager: CameraManager? = null
    private var torchCameraId: String? = null
    private var isTorchOn = false

    private var isScreenInteractive = true
    private var sensorsRegistered = false
    private var pillController: DynamicPillOverlayController? = null

    private var snoozedUntilPercent = -1
    private var chargeAlarmTriggered = false
    private var dndFlippedByUs = false
    private var isProximityNear = false
    private var hasGravitySensor = false

    // Gravity low-pass state when falling back to raw TYPE_ACCELEROMETER
    private val gravityFallback = FloatArray(3)
    private var gravityInitialized = false

    private var configObserverJob: Job? = null

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId) {
                isTorchOn = enabled
                (application as? DynamicPulseApp)?.updateTorchState(enabled)
            }
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val app = application as? DynamicPulseApp ?: return
            val config = app.repository.configState.value
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    chargeAlarmTriggered = false
                    snoozedUntilPercent = -1
                    val telemetry = readBatteryTelemetry(intent)
                    app.updateBatteryTelemetry(telemetry)
                    if (config.gesturePowerSettings.magSafeChargeHapticEnabled) {
                        val pattern = config.resolvePattern(config.gesturePowerSettings.magSafePatternId)
                        app.hapticEngine.playPattern(pattern, config.calibration, HapticUsage.NOTIFICATION)
                    }
                    if (config.pillSettings.enabled && config.pillSettings.showChargingBurst) {
                        app.emitPillBurst(
                            PillBurstEvent.ChargingConnected(
                                percent = telemetry.levelPercent,
                                watts = telemetry.watts
                            )
                        )
                    }
                }

                Intent.ACTION_POWER_DISCONNECTED -> {
                    chargeAlarmTriggered = false
                    snoozedUntilPercent = -1
                    cancelChargeAlarm()
                    app.updateBatteryTelemetry(readBatteryTelemetry(null))
                }

                Intent.ACTION_BATTERY_CHANGED -> {
                    val telemetry = readBatteryTelemetry(intent)
                    handleChargeGuardian(telemetry, config, app)
                }

                Intent.ACTION_USER_PRESENT -> {
                    if (config.gesturePowerSettings.unlockHapticEnabled) {
                        val pattern = config.resolvePattern(config.gesturePowerSettings.unlockPatternId)
                        app.hapticEngine.playPattern(pattern, config.calibration, HapticUsage.TOUCH)
                    }
                }

                Intent.ACTION_SCREEN_ON -> {
                    isScreenInteractive = true
                    updateSensorsRegistration(config)
                    pillController?.setScreenAndOrientation(screenOn = true, landscape = isLandscape())
                }

                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    updateSensorsRegistration(config)
                    pillController?.setScreenAndOrientation(screenOn = false, landscape = isLandscape())
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels()
        startForegroundCompat()

        val app = application as? DynamicPulseApp ?: return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = pm?.isInteractive ?: true

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        hasGravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY) != null

        cameraManager = getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        torchCameraId = findBackFlashCameraId()
        runCatching { cameraManager?.registerTorchCallback(torchCallback, null) }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, systemReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        // Initial battery snapshot
        val stickyBattery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        app.updateBatteryTelemetry(readBatteryTelemetry(stickyBattery))

        pillController = DynamicPillOverlayController(this, app)

        configObserverJob = serviceScope.launch {
            app.repository.configState
                .map { it.gesturePowerSettings to it.pillSettings }
                .distinctUntilChanged()
                .collect {
                    val cfg = app.repository.configState.value
                    if (!shouldRun(cfg)) {
                        stopSelf()
                        return@collect
                    }
                    updateSensorsRegistration(cfg)
                    syncPillOverlay(cfg)
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS_CHARGE_ALARM -> {
                chargeAlarmTriggered = true
                snoozedUntilPercent = 101
                cancelChargeAlarm()
                (application as? DynamicPulseApp)?.hapticEngine?.stop()
            }

            ACTION_SNOOZE_CHARGE_ALARM -> {
                val app = application as? DynamicPulseApp
                val cur = app?.batteryTelemetry?.value?.levelPercent ?: 80
                snoozedUntilPercent = (cur + 5).coerceAtMost(100)
                chargeAlarmTriggered = false
                cancelChargeAlarm()
                app?.hapticEngine?.stop()
            }
        }
        val app = application as? DynamicPulseApp
        if (app != null) {
            val cfg = app.repository.configState.value
            updateSensorsRegistration(cfg)
            syncPillOverlay(cfg)
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        pillController?.setScreenAndOrientation(
            screenOn = isScreenInteractive,
            landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        )
    }

    private fun isLandscape(): Boolean {
        return resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    private fun syncPillOverlay(config: AppConfigState) {
        val pill = config.pillSettings
        if (pill.enabled && Settings.canDrawOverlays(this)) {
            pillController?.attachOrUpdate(pill)
            pillController?.setScreenAndOrientation(isScreenInteractive, isLandscape())
        } else {
            pillController?.detach()
        }
    }

    private fun updateSensorsRegistration(config: AppConfigState) {
        val g = config.gesturePowerSettings
        val needChop = g.chopFlashlightEnabled && (isScreenInteractive || g.chopScreenOffEnabled)
        val needFlip = g.flipToShushEnabled && isScreenInteractive
        val shouldListen = needChop || needFlip

        if (shouldListen && !sensorsRegistered) {
            val sm = sensorManager ?: return
            gestureDetector.reset()
            gravityInitialized = false
            val accel = sm.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
                ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val grav = sm.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: if (accel?.type == Sensor.TYPE_ACCELEROMETER) null else sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val prox = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY)

            accel?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
            grav?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            prox?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            sensorsRegistered = true
        } else if (!shouldListen && sensorsRegistered) {
            sensorManager?.unregisterListener(this)
            sensorsRegistered = false
            gestureDetector.reset()
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val app = application as? DynamicPulseApp ?: return
        val config = app.repository.configState.value
        val g = config.gesturePowerSettings
        val now = System.currentTimeMillis()

        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                val maxRange = event.sensor.maximumRange
                isProximityNear = event.values[0] < maxRange.coerceAtMost(5f)
            }

            Sensor.TYPE_LINEAR_ACCELERATION -> {
                if (!g.chopFlashlightEnabled) return
                val triggered = gestureDetector.onLinearAcceleration(
                    x = event.values[0],
                    y = event.values[1],
                    z = event.values[2],
                    timestampMs = now,
                    sensitivity = g.chopSensitivity,
                    isProximityNear = isProximityNear
                )
                if (triggered) toggleFlashlight(app, config)
            }

            Sensor.TYPE_GRAVITY -> {
                if (!g.flipToShushEnabled) return
                handleFlipTransition(
                    gestureDetector.onGravitySample(event.values[2], now, isProximityNear),
                    app,
                    config
                )
            }

            Sensor.TYPE_ACCELEROMETER -> {
                // Fallback when LINEAR_ACCELERATION or GRAVITY sensor is absent
                val alpha = 0.8f
                if (!gravityInitialized) {
                    gravityFallback[0] = event.values[0]
                    gravityFallback[1] = event.values[1]
                    gravityFallback[2] = event.values[2]
                    gravityInitialized = true
                } else {
                    gravityFallback[0] = alpha * gravityFallback[0] + (1 - alpha) * event.values[0]
                    gravityFallback[1] = alpha * gravityFallback[1] + (1 - alpha) * event.values[1]
                    gravityFallback[2] = alpha * gravityFallback[2] + (1 - alpha) * event.values[2]
                }

                if (g.chopFlashlightEnabled) {
                    val lx = event.values[0] - gravityFallback[0]
                    val ly = event.values[1] - gravityFallback[1]
                    val lz = event.values[2] - gravityFallback[2]
                    if (gestureDetector.onLinearAcceleration(lx, ly, lz, now, g.chopSensitivity, isProximityNear)) {
                        toggleFlashlight(app, config)
                    }
                }
                if (g.flipToShushEnabled && !hasGravitySensor) {
                    handleFlipTransition(
                        gestureDetector.onGravitySample(gravityFallback[2], now, isProximityNear),
                        app,
                        config
                    )
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op
    }

    private fun toggleFlashlight(app: DynamicPulseApp, config: AppConfigState) {
        val camId = torchCameraId ?: return
        val next = !isTorchOn
        val ok = runCatching {
            cameraManager?.setTorchMode(camId, next)
            true
        }.getOrDefault(false)
        if (ok) {
            isTorchOn = next
            app.updateTorchState(next)
            app.hapticEngine.playPattern(
                config.resolvePattern("taptic_double"),
                config.calibration,
                HapticUsage.TOUCH
            )
            if (config.pillSettings.enabled) {
                app.emitPillBurst(PillBurstEvent.TorchToggled(next))
            }
        }
    }

    private fun handleFlipTransition(
        transition: FlipTransition,
        app: DynamicPulseApp,
        config: AppConfigState
    ) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (!nm.isNotificationPolicyAccessGranted) return

        when (transition) {
            FlipTransition.ENTERED_FACE_DOWN -> {
                if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    dndFlippedByUs = true
                    app.hapticEngine.playPattern(
                        config.resolvePattern("soft_tick"),
                        config.calibration,
                        HapticUsage.TOUCH
                    )
                    if (config.pillSettings.enabled) {
                        app.emitPillBurst(PillBurstEvent.DndShushToggled(true))
                    }
                }
            }

            FlipTransition.PICKED_UP -> {
                if (dndFlippedByUs && config.gesturePowerSettings.flipRestoreOnPickup) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    dndFlippedByUs = false
                    if (config.pillSettings.enabled) {
                        app.emitPillBurst(PillBurstEvent.DndShushToggled(false))
                    }
                }
            }

            FlipTransition.NONE -> Unit
        }
    }

    private fun handleChargeGuardian(
        telemetry: LiveBatteryTelemetry,
        config: AppConfigState,
        app: DynamicPulseApp
    ) {
        val g = config.gesturePowerSettings
        val shouldAlarm = g.chargeGuardianEnabled &&
            telemetry.isCharging &&
            telemetry.levelPercent >= g.chargeTargetPercent &&
            telemetry.levelPercent >= snoozedUntilPercent

        if (shouldAlarm && !chargeAlarmTriggered) {
            chargeAlarmTriggered = true
            showChargeAlarmNotification(telemetry.levelPercent)
            app.hapticEngine.playPattern(
                config.resolvePattern(g.chargeAlarmPatternId),
                config.calibration,
                HapticUsage.NOTIFICATION
            )
        }

        app.updateBatteryTelemetry(telemetry.copy(guardianAlarmActive = shouldAlarm))
    }

    private fun readBatteryTelemetry(intent: Intent?): LiveBatteryTelemetry {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) {
            (level * 100) / scale
        } else {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0
        }

        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val rawCurrentUa = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        val currentMa = abs(rawCurrentUa / 1000)
        val watts = (voltageMv / 1000f) * (currentMa / 1000f)

        return LiveBatteryTelemetry(
            levelPercent = pct.coerceIn(0, 100),
            isCharging = isCharging,
            currentMa = currentMa,
            voltageMv = voltageMv,
            watts = watts,
            temperatureC = tempTenths / 10f
        )
    }

    private fun findBackFlashCameraId(): String? {
        val cm = cameraManager ?: return null
        return runCatching {
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            }
        }.getOrNull()
    }

    private fun showChargeAlarmNotification(percent: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val dismissPi = PendingIntent.getService(
            this,
            51,
            Intent(this, PulseGuardianService::class.java).setAction(ACTION_DISMISS_CHARGE_ALARM),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val snoozePi = PendingIntent.getService(
            this,
            52,
            Intent(this, PulseGuardianService::class.java).setAction(ACTION_SNOOZE_CHARGE_ALARM),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif = NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle("Charge Guardian: $percent% Reached")
            .setContentText("Unplug your charger to preserve battery lifespan.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .addAction(0, "Dismiss", dismissPi)
            .addAction(0, "Snooze +5%", snoozePi)
            .build()

        nm.notify(CHARGE_ALARM_NOTIFICATION_ID, notif)
    }

    private fun cancelChargeAlarm() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(CHARGE_ALARM_NOTIFICATION_ID)
    }

    private fun startForegroundCompat() {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("DynamicPulse Active")
            .setContentText("Monitoring gestures, battery guardian & notch pill")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                SERVICE_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(SERVICE_NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(SERVICE_CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    SERVICE_CHANNEL_ID,
                    "DynamicPulse Background Engine",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        if (nm.getNotificationChannel(ALARM_CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    ALARM_CHANNEL_ID,
                    "Charge Guardian Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
    }

    override fun onDestroy() {
        configObserverJob?.cancel()
        runCatching { unregisterReceiver(systemReceiver) }
        runCatching { sensorManager?.unregisterListener(this) }
        runCatching { cameraManager?.unregisterTorchCallback(torchCallback) }
        pillController?.detach()
        pillController = null
        serviceScope.cancel()
        super.onDestroy()
    }
}
