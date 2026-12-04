package com.dynamichaptics.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dynamichaptics.app.model.AppNotificationRule
import com.dynamichaptics.app.model.AudioReactiveSettings
import com.dynamichaptics.app.model.DefaultPresets
import com.dynamichaptics.app.model.HapticPattern
import com.dynamichaptics.app.model.MotorCalibration
import com.dynamichaptics.app.model.NotificationSettings
import com.dynamichaptics.app.model.TouchHapticSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.hapticDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dynamic_haptics_prefs"
)

data class AppConfigState(
    val calibration: MotorCalibration = MotorCalibration(),
    val notificationSettings: NotificationSettings = NotificationSettings(),
    val touchSettings: TouchHapticSettings = TouchHapticSettings(),
    val audioSettings: AudioReactiveSettings = AudioReactiveSettings(),
    val appRules: List<AppNotificationRule> = emptyList(),
    val customPatterns: List<HapticPattern> = emptyList()
) {
    val allPatterns: List<HapticPattern>
        get() = DefaultPresets.all + customPatterns

    fun resolvePattern(patternId: String): HapticPattern {
        return DefaultPresets.findById(patternId, customPatterns)
    }
}

class HapticPreferencesRepository(context: Context) {

    private val dataStore = context.applicationContext.hapticDataStore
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
        val APP_RULES = stringPreferencesKey("app_rules")
        val CUSTOM_PATTERNS = stringPreferencesKey("custom_patterns")
    }

    val configState: StateFlow<AppConfigState> = dataStore.data
        .map { prefs ->
            AppConfigState(
                calibration = decodeOrDefault(prefs[Keys.CALIBRATION], MotorCalibration()),
                notificationSettings = decodeOrDefault(prefs[Keys.NOTIFICATION], NotificationSettings()),
                touchSettings = decodeOrDefault(prefs[Keys.TOUCH], TouchHapticSettings()),
                audioSettings = decodeOrDefault(prefs[Keys.AUDIO], AudioReactiveSettings()),
                appRules = decodeOrDefault(prefs[Keys.APP_RULES], emptyList()),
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
