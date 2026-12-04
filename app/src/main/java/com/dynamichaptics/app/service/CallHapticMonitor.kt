package com.dynamichaptics.app.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.dynamichaptics.app.data.HapticPreferencesRepository
import com.dynamichaptics.app.engine.HapticEngine
import com.dynamichaptics.app.engine.HapticUsage

class CallHapticMonitor(
    private val context: Context,
    private val repository: HapticPreferencesRepository,
    private val hapticEngine: HapticEngine
) {
    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var isRegistered = false
    private var isRingingHapticActive = false

    private var telephonyCallback: Any? = null
    @Suppress("DEPRECATION")
    private var legacyListener: PhoneStateListener? = null

    fun start() {
        if (isRegistered || telephonyManager == null) return
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                registerModernCallback()
            } else {
                registerLegacyListener()
            }
            isRegistered = true
        }
    }

    fun stop() {
        if (!isRegistered || telephonyManager == null) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val cb = telephonyCallback as? TelephonyCallback
                if (cb != null) {
                    telephonyManager.unregisterTelephonyCallback(cb)
                }
                telephonyCallback = null
            } else {
                @Suppress("DEPRECATION")
                legacyListener?.let {
                    telephonyManager.listen(it, PhoneStateListener.LISTEN_NONE)
                }
                legacyListener = null
            }
        }
        if (isRingingHapticActive) {
            hapticEngine.stop()
            isRingingHapticActive = false
        }
        isRegistered = false
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun registerModernCallback() {
        val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) {
                handleCallState(state)
            }
        }
        telephonyCallback = cb
        telephonyManager?.registerTelephonyCallback(context.mainExecutor, cb)
    }

    @Suppress("DEPRECATION")
    private fun registerLegacyListener() {
        val listener = object : PhoneStateListener() {
            @Deprecated("Deprecated in Java")
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                handleCallState(state)
            }
        }
        legacyListener = listener
        telephonyManager?.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
    }

    private fun handleCallState(state: Int) {
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                val config = repository.configState.value
                val settings = config.notificationSettings
                if (!settings.callEnabled) return
                if (settings.respectSilentMode &&
                    audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT
                ) {
                    return
                }
                val pattern = config.resolvePattern(settings.callPatternId)
                hapticEngine.playPattern(
                    pattern = pattern,
                    calibration = config.calibration,
                    usage = HapticUsage.RINGTONE,
                    repeatIndex = 0
                )
                isRingingHapticActive = true
            }

            TelephonyManager.CALL_STATE_OFFHOOK,
            TelephonyManager.CALL_STATE_IDLE -> {
                if (isRingingHapticActive) {
                    hapticEngine.stop()
                    isRingingHapticActive = false
                }
            }
        }
    }
}
