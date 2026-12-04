package com.dynamichaptics.app.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.dynamichaptics.app.DynamicHapticsApp
import com.dynamichaptics.app.MainActivity
import com.dynamichaptics.app.engine.HapticUsage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class AudioCaptureMode {
    NONE,
    PLAYBACK_CAPTURE,
    MICROPHONE
}

data class AudioReactiveStatus(
    val isRunning: Boolean = false,
    val mode: AudioCaptureMode = AudioCaptureMode.NONE,
    val currentEnergy: Float = 0f,
    val peakTriggeredAt: Long = 0L,
    val errorMessage: String? = null
)

class AudioReactiveService : Service() {

    companion object {
        const val ACTION_START_PLAYBACK = "com.dynamichaptics.app.action.START_PLAYBACK"
        const val ACTION_START_MIC = "com.dynamichaptics.app.action.START_MIC"
        const val ACTION_STOP = "com.dynamichaptics.app.action.STOP_AUDIO_REACTIVE"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        private const val CHANNEL_ID = "audio_reactive_haptics"
        private const val NOTIFICATION_ID = 4012

        private val _status = MutableStateFlow(AudioReactiveStatus())
        val status: StateFlow<AudioReactiveStatus> = _status.asStateFlow()

        fun startPlaybackCapture(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, AudioReactiveService::class.java).apply {
                action = ACTION_START_PLAYBACK
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startMicrophoneCapture(context: Context) {
            val intent = Intent(context, AudioReactiveService::class.java).apply {
                action = ACTION_START_MIC
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopService(context: Context) {
            val intent = Intent(context, AudioReactiveService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var captureJob: Job? = null
    private var mediaProjection: MediaProjection? = null
    private var audioRecord: AudioRecord? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCapture()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START_PLAYBACK -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != Activity.RESULT_OK || data == null) {
                    _status.value = AudioReactiveStatus(errorMessage = "Media projection permission denied.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat(
                    modeLabel = "Internal Audio Playback",
                    serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    } else 0
                )
                startPlaybackLoop(resultCode, data)
            }

            ACTION_START_MIC -> {
                val granted = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    _status.value = AudioReactiveStatus(errorMessage = "Microphone permission is required.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat(
                    modeLabel = "Microphone Beat Reactive",
                    serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    } else 0
                )
                startMicrophoneLoop()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(modeLabel: String, serviceType: Int) {
        ensureNotificationChannel()
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AudioReactiveService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("DynamicHaptics Audio Reactive")
            .setContentText(modeLabel)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && serviceType != 0) {
            startForeground(NOTIFICATION_ID, notification, serviceType)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Audio Reactive Haptics",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startPlaybackLoop(resultCode: Int, data: Intent) {
        stopCaptureOnly()
        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching { projectionManager.getMediaProjection(resultCode, data) }.getOrNull()
        if (projection == null) {
            _status.value = AudioReactiveStatus(errorMessage = "Could not initialize MediaProjection.")
            stopSelf()
            return
        }
        mediaProjection = projection
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopCapture()
                stopSelf()
            }
        }, Handler(Looper.getMainLooper()))

        val sampleRate = 16000
        val config = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val record = runCatching {
            AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBuf * 2)
                .setAudioPlaybackCaptureConfig(config)
                .build()
        }.getOrNull()

        if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
            record?.release()
            projection.stop()
            _status.value = AudioReactiveStatus(
                errorMessage = "AudioPlaybackCapture unavailable on this stream. Try Microphone fallback."
            )
            stopSelf()
            return
        }

        audioRecord = record
        runAnalysisLoop(record, AudioCaptureMode.PLAYBACK_CAPTURE)
    }

    @SuppressLint("MissingPermission")
    private fun startMicrophoneLoop() {
        stopCaptureOnly()
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val record = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        }.getOrNull()

        if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
            record?.release()
            _status.value = AudioReactiveStatus(errorMessage = "Unable to open microphone stream.")
            stopSelf()
            return
        }

        audioRecord = record
        runAnalysisLoop(record, AudioCaptureMode.MICROPHONE)
    }

    private fun runAnalysisLoop(record: AudioRecord, mode: AudioCaptureMode) {
        val app = application as? DynamicHapticsApp ?: return
        _status.value = AudioReactiveStatus(isRunning = true, mode = mode)

        captureJob = serviceScope.launch {
            val buffer = ShortArray(512)
            var lpSample = 0f
            var avgEnergy = 0.02f
            var lastPulseAt = 0L

            runCatching { record.startRecording() }.onFailure {
                _status.value = AudioReactiveStatus(errorMessage = "Failed to start audio capture: ${it.message}")
                stopSelf()
                return@launch
            }

            while (isActive) {
                val readCount = record.read(buffer, 0, buffer.size)
                if (readCount <= 0) continue

                val config = app.repository.configState.value
                val audioCfg = config.audioSettings

                var sumFullSq = 0.0
                var sumLowSq = 0.0
                val lpAlpha = 0.14f

                for (i in 0 until readCount) {
                    val sample = buffer[i] / 32768f
                    lpSample += lpAlpha * (sample - lpSample)
                    sumFullSq += sample * sample
                    sumLowSq += lpSample * lpSample
                }

                val rmsFull = sqrt(sumFullSq / readCount).toFloat()
                val rmsBass = sqrt(sumLowSq / readCount).toFloat()
                val bassWeight = audioCfg.bassFocus.coerceIn(0f, 1f)
                val combined = (rmsBass * bassWeight) + (rmsFull * (1f - bassWeight))
                val normalized = (combined * 3.2f).coerceIn(0f, 1f)

                avgEnergy = avgEnergy * 0.90f + normalized * 0.10f
                val thresholdMultiplier = 1.65f - (audioCfg.sensitivity.coerceIn(0.1f, 1f) * 0.50f)
                val noiseFloor = 0.045f - (audioCfg.sensitivity * 0.02f)

                val now = System.currentTimeMillis()
                val cooldown = audioCfg.minIntervalMs.coerceAtLeast(40L)
                var triggeredAt = _status.value.peakTriggeredAt

                if (normalized > noiseFloor &&
                    normalized > avgEnergy * thresholdMultiplier &&
                    now - lastPulseAt >= cooldown
                ) {
                    lastPulseAt = now
                    triggeredAt = now
                    val strengthRatio = ((normalized - avgEnergy) / (1f - avgEnergy).coerceAtLeast(0.15f))
                        .coerceIn(0.2f, 1f)
                    val targetAmp = (audioCfg.maxAmplitude * strengthRatio)
                        .roundToInt()
                        .coerceIn(config.calibration.ermMinAmplitude, 255)

                    app.hapticEngine.playCrispPulse(
                        durationMs = audioCfg.pulseDurationMs,
                        amplitude = targetAmp,
                        calibration = config.calibration,
                        usage = HapticUsage.MEDIA
                    )
                }

                _status.value = AudioReactiveStatus(
                    isRunning = true,
                    mode = mode,
                    currentEnergy = normalized,
                    peakTriggeredAt = triggeredAt,
                    errorMessage = null
                )
            }
        }
    }

    private fun stopCaptureOnly() {
        captureJob?.cancel()
        captureJob = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }

    private fun stopCapture() {
        stopCaptureOnly()
        _status.value = AudioReactiveStatus(isRunning = false, mode = AudioCaptureMode.NONE)
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopCaptureOnly()
        _status.value = AudioReactiveStatus(isRunning = false, mode = AudioCaptureMode.NONE)
        serviceScope.cancel()
        super.onDestroy()
    }
}
