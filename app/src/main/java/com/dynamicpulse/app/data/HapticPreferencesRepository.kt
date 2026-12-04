package com.dynamicpulse.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dynamicpulse.app.model.AppNotificationRule
import com.dynamicpulse.app.model.AudioReactiveSettings
import com.dynamicpulse.app.model.ContactHapticRule
import com.dynamicpulse.app.model.DefaultPresets
import com.dynamicpulse.app.model.DynamicPillSettings
import com.dynamicpulse.app.model.GesturePowerSettings
import com.dynamicpulse.app.model.HapticPattern
import com.dynamicpulse.app.model.MotorCalibration
import com.dynamicpulse.app.model.NotificationSettings
import com.dynamicpulse.app.model.TouchHapticSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.pulseDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dynamic_pulse_prefs"
)

data class AppConfigState(
    val calibration: MotorCalibration = MotorCalibration(),
    val notificationSettings: NotificationSettings = NotificationSettings(),
    val touchSettings: TouchHapticSettings = TouchHapticSettings(),
    val audioSettings: AudioReactiveSettings = AudioReactiveSettings(),
    val gesturePowerSettings: GesturePowerSettings = GesturePowerSettings(),
    val pillSettings: DynamicPillSettings = DynamicPillSettings(),
    val appRules: List<AppNotificationRule> = emptyList(),
    val contactRules: List<ContactHapticRule> = emptyList(),
    val customPatterns: List<HapticPattern> = emptyList()
) {
    val allPatterns: List<HapticPattern>
        get() = DefaultPresets.all + customPatterns

    fun resolvePattern(patternId: String): HapticPattern {
        return DefaultPresets.findById(patternId, customPatterns)
    }
}

class HapticPreferencesRepository(context: Context) {

    private val dataStore = context.applicationContext.pulseDataStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val CALIBRATION = stringPreferencesKey("motor_calibration")
        val NOTIFICATION = stringPreferencesKey("notification_settings")
        val TOUCH = stringPreferencesKey("touch_settings")
        val AUDIO = stringPreferencesKey("audio_settings")
        val GESTURE_POWER = stringPreferencesKey("gesture_power_settings")
        val PILL = stringPreferencesKey("dynamic_pill_settings")
        val APP_RULES = stringPreferencesKey("app_rules")
        val CONTACT_RULES = stringPreferencesKey("contact_rules")
        val CUSTOM_PATTERNS = stringPreferencesKey("custom_patterns")
    }

    val configState: StateFlow<AppConfigState> = dataStore.data
        .map { prefs ->
            AppConfigState(
                calibration = decodeOrDefault(prefs[Keys.CALIBRATION], MotorCalibration()),
                notificationSettings = decodeOrDefault(prefs[Keys.NOTIFICATION], NotificationSettings()),
                touchSettings = decodeOrDefault(prefs[Keys.TOUCH], TouchHapticSettings()),
                audioSettings = decodeOrDefault(prefs[Keys.AUDIO], AudioReactiveSettings()),
                gesturePowerSettings = decodeOrDefault(prefs[Keys.GESTURE_POWER], GesturePowerSettings()),
                pillSettings = decodeOrDefault(prefs[Keys.PILL], DynamicPillSettings()),
                appRules = decodeOrDefault(prefs[Keys.APP_RULES], emptyList()),
                contactRules = decodeOrDefault(prefs[Keys.CONTACT_RULES], emptyList()),
                customPatterns = decodeOrDefault(prefs[Keys.CUSTOM_PATTERNS], emptyList())
            )
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = AppConfigState()
        )

    private inline fun <reified T> decodeOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { json.decodeFromString<T>(raw) }.getOrDefault(default)
    }

    suspend fun updateCalibration(transform: (MotorCalibration) -> MotorCalibration) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.CALIBRATION], MotorCalibration())
            prefs[Keys.CALIBRATION] = json.encodeToString(transform(current))
        }
    }

    suspend fun updateNotificationSettings(transform: (NotificationSettings) -> NotificationSettings) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.NOTIFICATION], NotificationSettings())
            prefs[Keys.NOTIFICATION] = json.encodeToString(transform(current))
        }
    }

    suspend fun updateTouchSettings(transform: (TouchHapticSettings) -> TouchHapticSettings) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.TOUCH], TouchHapticSettings())
            prefs[Keys.TOUCH] = json.encodeToString(transform(current))
        }
    }

    suspend fun updateAudioSettings(transform: (AudioReactiveSettings) -> AudioReactiveSettings) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.AUDIO], AudioReactiveSettings())
            prefs[Keys.AUDIO] = json.encodeToString(transform(current))
        }
    }

    suspend fun updateGesturePowerSettings(transform: (GesturePowerSettings) -> GesturePowerSettings) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.GESTURE_POWER], GesturePowerSettings())
            prefs[Keys.GESTURE_POWER] = json.encodeToString(transform(current))
        }
    }

    suspend fun updatePillSettings(transform: (DynamicPillSettings) -> DynamicPillSettings) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.PILL], DynamicPillSettings())
            prefs[Keys.PILL] = json.encodeToString(transform(current))
        }
    }

    suspend fun upsertAppRule(rule: AppNotificationRule) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<AppNotificationRule>>(prefs[Keys.APP_RULES], emptyList())
                .toMutableList()
            val idx = current.indexOfFirst { it.packageName == rule.packageName }
            if (idx >= 0) current[idx] = rule else current.add(rule)
            prefs[Keys.APP_RULES] = json.encodeToString(current)
        }
    }

    suspend fun removeAppRule(packageName: String) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<AppNotificationRule>>(prefs[Keys.APP_RULES], emptyList())
                .filterNot { it.packageName == packageName }
            prefs[Keys.APP_RULES] = json.encodeToString(current)
        }
    }

    suspend fun upsertContactRule(rule: ContactHapticRule) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<ContactHapticRule>>(prefs[Keys.CONTACT_RULES], emptyList())
                .toMutableList()
            val idx = current.indexOfFirst { it.id == rule.id }
            if (idx >= 0) current[idx] = rule else current.add(rule)
            prefs[Keys.CONTACT_RULES] = json.encodeToString(current)
        }
    }

    suspend fun removeContactRule(ruleId: String) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<ContactHapticRule>>(prefs[Keys.CONTACT_RULES], emptyList())
                .filterNot { it.id == ruleId }
            prefs[Keys.CONTACT_RULES] = json.encodeToString(current)
        }
    }

    suspend fun saveCustomPattern(pattern: HapticPattern) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<HapticPattern>>(prefs[Keys.CUSTOM_PATTERNS], emptyList())
                .toMutableList()
            val idx = current.indexOfFirst { it.id == pattern.id }
            val cleanPattern = pattern.copy(isBuiltIn = false)
            if (idx >= 0) current[idx] = cleanPattern else current.add(cleanPattern)
            prefs[Keys.CUSTOM_PATTERNS] = json.encodeToString(current)
        }
    }

    suspend fun deleteCustomPattern(patternId: String) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<HapticPattern>>(prefs[Keys.CUSTOM_PATTERNS], emptyList())
                .filterNot { it.id == patternId }
            prefs[Keys.CUSTOM_PATTERNS] = json.encodeToString(current)
        }
    }
}
