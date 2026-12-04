package com.dynamicpulse.app

import android.app.Application
import com.dynamicpulse.app.data.HapticPreferencesRepository
import com.dynamicpulse.app.engine.HapticEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PillBurstEvent {
    data class ChargingConnected(val percent: Int, val watts: Float) : PillBurstEvent
    data class NotificationGlance(
        val packageName: String,
        val appName: String,
        val title: String,
        val subtitle: String
    ) : PillBurstEvent
    data class TorchToggled(val isOn: Boolean) : PillBurstEvent
    data class DndShushToggled(val isDndOn: Boolean) : PillBurstEvent
}

data class LiveBatteryTelemetry(
    val levelPercent: Int = 0,
    val isCharging: Boolean = false,
    val currentMa: Int = 0,
    val voltageMv: Int = 0,
    val watts: Float = 0f,
    val temperatureC: Float = 0f,
    val guardianAlarmActive: Boolean = false
)

class DynamicPulseApp : Application() {

    lateinit var repository: HapticPreferencesRepository
        private set

    lateinit var hapticEngine: HapticEngine
        private set

    private val _pillBursts = MutableSharedFlow<PillBurstEvent>(extraBufferCapacity = 16)
    val pillBursts: SharedFlow<PillBurstEvent> = _pillBursts.asSharedFlow()

    private val _batteryTelemetry = MutableStateFlow(LiveBatteryTelemetry())
    val batteryTelemetry: StateFlow<LiveBatteryTelemetry> = _batteryTelemetry.asStateFlow()

    private val _torchEnabled = MutableStateFlow(false)
    val torchEnabled: StateFlow<Boolean> = _torchEnabled.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        repository = HapticPreferencesRepository(this)
        hapticEngine = HapticEngine(this)
    }

    fun emitPillBurst(event: PillBurstEvent) {
        _pillBursts.tryEmit(event)
    }

    fun updateBatteryTelemetry(telemetry: LiveBatteryTelemetry) {
        _batteryTelemetry.value = telemetry
    }

    fun updateTorchState(enabled: Boolean) {
        _torchEnabled.value = enabled
    }
}
