package com.dynamichaptics.app

import android.app.Application
import com.dynamichaptics.app.data.HapticPreferencesRepository
import com.dynamichaptics.app.engine.HapticEngine

class DynamicHapticsApp : Application() {

    lateinit var repository: HapticPreferencesRepository
        private set

    lateinit var hapticEngine: HapticEngine
        private set

    override fun onCreate() {
        super.onCreate()
        repository = HapticPreferencesRepository(this)
        hapticEngine = HapticEngine(this)
    }
}
