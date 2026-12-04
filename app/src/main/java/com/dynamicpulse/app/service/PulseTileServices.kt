package com.dynamicpulse.app.service

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.dynamicpulse.app.DynamicPulseApp
import com.dynamicpulse.app.engine.HapticUsage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TouchHapticsTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val app = application as? DynamicPulseApp ?: return
        val next = !app.repository.configState.value.touchSettings.enabled
        scope.launch {
            app.repository.updateTouchSettings { it.copy(enabled = next) }
            val cfg = app.repository.configState.value
            app.hapticEngine.playPattern(
                cfg.resolvePattern("taptic_tap"),
                cfg.calibration,
                HapticUsage.TOUCH
            )
            refreshTile(next)
        }
    }

    private fun refreshTile(forcedEnabled: Boolean? = null) {
        val app = application as? DynamicPulseApp ?: return
        val enabled = forcedEnabled ?: app.repository.configState.value.touchSettings.enabled
        qsTile?.apply {
            state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            subtitle = if (enabled) "Active" else "Off"
            updateTile()
        }
    }
}

class AudioReactiveTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val running = AudioReactiveService.status.value.isRunning
        if (running) {
            AudioReactiveService.stopService(this)
            refreshTile(false)
            return
        }

        val app = application as? DynamicPulseApp ?: return
        val preferPlayback = app.repository.configState.value.audioSettings.preferPlaybackCapture
        val micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (preferPlayback) {
            val intent = MediaProjectionPromptActivity.createIntent(this)
            launchActivityCompat(intent)
        } else if (micGranted) {
            AudioReactiveService.startMicrophoneCapture(this)
            refreshTile(true)
        } else {
            val intent = MediaProjectionPromptActivity.createIntent(this)
            launchActivityCompat(intent)
        }
    }

    private fun launchActivityCompat(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                3021,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refreshTile(forcedActive: Boolean? = null) {
        val active = forcedActive ?: AudioReactiveService.status.value.isRunning
        qsTile?.apply {
            state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            subtitle = if (active) "Capturing" else "Off"
            updateTile()
        }
    }
}

class DynamicPillTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(this, com.dynamicpulse.app.MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(
                    this,
                    3022,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            return
        }

        val app = application as? DynamicPulseApp ?: return
        val next = !app.repository.configState.value.pillSettings.enabled
        scope.launch {
            app.repository.updatePillSettings { it.copy(enabled = next) }
            PulseGuardianService.syncWithConfig(this@DynamicPillTileService, app.repository.configState.value)
            refreshTile(next)
        }
    }

    private fun refreshTile(forcedEnabled: Boolean? = null) {
        val app = application as? DynamicPulseApp ?: return
        val enabled = forcedEnabled ?: app.repository.configState.value.pillSettings.enabled
        qsTile?.apply {
            state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            subtitle = if (enabled) "Visible" else "Off"
            updateTile()
        }
    }
}
