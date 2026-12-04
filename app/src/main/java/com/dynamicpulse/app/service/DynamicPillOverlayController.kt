package com.dynamicpulse.app.service

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.dynamicpulse.app.DynamicPulseApp
import com.dynamicpulse.app.PillBurstEvent
import com.dynamicpulse.app.engine.HapticUsage
import com.dynamicpulse.app.model.DynamicPillSettings
import com.dynamicpulse.app.ui.theme.DynamicPulseTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class MediaPillState(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val art: Bitmap?,
    val packageName: String
)

private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun onAttach() {
        savedStateController.performRestore(Bundle())
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDetach() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}

class DynamicPillOverlayController(
    private val context: Context,
    private val app: DynamicPulseApp
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mediaSessionManager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val listenerComponent = ComponentName(context, HapticNotificationListener::class.java)

    private var scope: CoroutineScope? = null
    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private val pillSettings = MutableStateFlow(DynamicPillSettings())
    private val activeMedia = MutableStateFlow<MediaPillState?>(null)
    private val activeBurst = MutableStateFlow<PillBurstEvent?>(null)
    private val isExpanded = MutableStateFlow(false)
    private val isVisibleByContext = MutableStateFlow(true)

    private var currentController: MediaController? = null
    private var burstClearJob: Job? = null
    private var mediaSessionListenerRegistered = false

    private var isScreenOn = true
    private var isLandscape = false

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            syncMediaFromController(currentController)
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            syncMediaFromController(currentController)
        }
    }

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindBestController(controllers.orEmpty())
    }

    fun attachOrUpdate(settings: DynamicPillSettings) {
        pillSettings.value = settings
        if (composeView == null) {
            attachInternal(settings)
        } else {
            updateWindowParams(settings)
        }
        updateVisibility()
    }

    fun setScreenAndOrientation(screenOn: Boolean, landscape: Boolean) {
        isScreenOn = screenOn
        isLandscape = landscape
        if (!screenOn) isExpanded.value = false
        updateVisibility()
    }

    private fun updateVisibility() {
        val cfg = pillSettings.value
        val hiddenByContext = !isScreenOn || (cfg.hideInLandscape && isLandscape)
        val nothingToShow = cfg.hideWhenIdle && activeBurst.value == null && activeMedia.value == null
        val shouldShow = !hiddenByContext && !nothingToShow
        isVisibleByContext.value = shouldShow
        composeView?.visibility = if (shouldShow) View.VISIBLE else View.GONE
    }

    private fun attachInternal(settings: DynamicPillSettings) {
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = newScope

        val owner = OverlayLifecycleOwner()
        owner.onAttach()
        lifecycleOwner = owner

        val params = buildLayoutParams(settings)
        layoutParams = params

        val view = ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                DynamicPulseTheme {
                    val cfg by pillSettings.collectAsState()
                    val media by activeMedia.collectAsState()
                    val burst by activeBurst.collectAsState()
                    val expanded by isExpanded.collectAsState()

                    DynamicPillSurface(
                        settings = cfg,
                        media = if (cfg.showMediaControls) media else null,
                        burst = burst,
                        expanded = expanded,
                        onTap = {
                            playTouchHaptic("taptic_tap")
                            if (media != null || burst != null) {
                                isExpanded.value = !isExpanded.value
                            }
                        },
                        onLongPress = {
                            playTouchHaptic("taptic_thud")
                            runCatching { currentController?.sessionActivity?.send() }
                        },
                        onPlayPause = {
                            playTouchHaptic("soft_tick")
                            val controls = currentController?.transportControls ?: return@DynamicPillSurface
                            if (media?.isPlaying == true) controls.pause() else controls.play()
                        },
                        onNext = {
                            playTouchHaptic("soft_tick")
                            currentController?.transportControls?.skipToNext()
                        },
                        onPrevious = {
                            playTouchHaptic("soft_tick")
                            currentController?.transportControls?.skipToPrevious()
                        }
                    )
                }
            }
        }

        runCatching {
            windowManager.addView(view, params)
            composeView = view
        }.onFailure {
            owner.onDetach()
            lifecycleOwner = null
            newScope.cancel()
            scope = null
            return
        }

        registerMediaSessionTracking()

        newScope.launch {
            app.pillBursts.collect { burst ->
                activeBurst.value = burst
                updateVisibility()
                burstClearJob?.cancel()
                burstClearJob = newScope.launch {
                    delay(3500L)
                    activeBurst.value = null
                    updateVisibility()
                }
            }
        }
    }

    private fun buildLayoutParams(settings: DynamicPillSettings): WindowManager.LayoutParams {
        val density = context.resources.displayMetrics.density
        val yPx = (settings.offsetYDp * density).toInt()
        val xPx = (settings.offsetXDp * density).toInt()
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = xPx
            y = yPx
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun updateWindowParams(settings: DynamicPillSettings) {
        val view = composeView ?: return
        val params = layoutParams ?: return
        val density = context.resources.displayMetrics.density
        params.x = (settings.offsetXDp * density).toInt()
        params.y = (settings.offsetYDp * density).toInt()
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun registerMediaSessionTracking() {
        val msm = mediaSessionManager ?: return
        runCatching {
            val active = msm.getActiveSessions(listenerComponent)
            bindBestController(active)
            msm.addOnActiveSessionsChangedListener(sessionsChangedListener, listenerComponent)
            mediaSessionListenerRegistered = true
        }
    }

    private fun bindBestController(controllers: List<MediaController>) {
        val best = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull()

        if (currentController?.sessionToken != best?.sessionToken) {
            runCatching { currentController?.unregisterCallback(controllerCallback) }
            currentController = best
            runCatching { best?.registerCallback(controllerCallback) }
        }
        syncMediaFromController(best)
    }

    private fun syncMediaFromController(controller: MediaController?) {
        if (controller == null) {
            activeMedia.value = null
            isExpanded.value = false
            updateVisibility()
            return
        }
        val state = controller.playbackState?.state
        if (state == PlaybackState.STATE_NONE || state == PlaybackState.STATE_STOPPED) {
            activeMedia.value = null
            isExpanded.value = false
            updateVisibility()
            return
        }
        val meta = controller.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().ifBlank { "Playing Media" }
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        activeMedia.value = MediaPillState(
            title = title,
            artist = artist,
            isPlaying = state == PlaybackState.STATE_PLAYING,
            art = art,
            packageName = controller.packageName
        )
        updateVisibility()
    }

    private fun playTouchHaptic(patternId: String) {
        val cfg = app.repository.configState.value
        app.hapticEngine.playPattern(cfg.resolvePattern(patternId), cfg.calibration, HapticUsage.TOUCH)
    }

    fun detach() {
        burstClearJob?.cancel()
        if (mediaSessionListenerRegistered) {
            runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
            mediaSessionListenerRegistered = false
        }
        runCatching { currentController?.unregisterCallback(controllerCallback) }
        currentController = null

        composeView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        composeView = null
        lifecycleOwner?.onDetach()
        lifecycleOwner = null
        scope?.cancel()
        scope = null
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DynamicPillSurface(
    settings: DynamicPillSettings,
    media: MediaPillState?,
    burst: PillBurstEvent?,
    expanded: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    val pillBg = Color(0xF00B0E14)
    val borderColor = when {
        burst is PillBurstEvent.ChargingConnected -> Color(0xFF34D399)
        burst is PillBurstEvent.NotificationGlance -> Color(0xFF38BDF8)
        media?.isPlaying == true -> Color(0xFF818CF8)
        else -> Color(0xFF232B3A)
    }

    Box(
        modifier = Modifier
            .animateContentSize()
            .widthIn(min = settings.pillWidthDp.dp, max = 328.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(pillBg)
            .border(1.dp, borderColor.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            )
            .padding(
                horizontal = if (expanded) 14.dp else 10.dp,
                vertical = if (expanded) 10.dp else 4.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            burst != null -> {
                BurstPillContent(burst)
            }

            media != null && expanded -> {
                ExpandedMediaPillContent(
                    media = media,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious
                )
            }

            media != null -> {
                CompactMediaPillContent(media, settings.pillHeightDp)
            }

            else -> {
                // Idle subtle notch capsule
                Box(
                    modifier = Modifier
                        .width((settings.pillWidthDp - 20).coerceAtLeast(64).dp)
                        .height((settings.pillHeightDp - 8).coerceAtLeast(18).dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF38BDF8).copy(alpha = 0.55f))
                    )
                }
            }
        }
    }
}

@Composable
private fun BurstPillContent(burst: PillBurstEvent) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        when (burst) {
            is PillBurstEvent.ChargingConnected -> {
                Icon(
                    imageVector = Icons.Rounded.BatteryChargingFull,
                    contentDescription = null,
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "${burst.percent}% • ${"%.1f".format(burst.watts)}W",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            is PillBurstEvent.NotificationGlance -> {
                Icon(
                    imageVector = Icons.Rounded.Notifications,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(16.dp)
                )
                Column(modifier = Modifier.widthIn(max = 220.dp)) {
                    Text(
                        text = "${burst.appName} • ${burst.title}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (burst.subtitle.isNotBlank()) {
                        Text(
                            text = burst.subtitle,
                            color = Color(0xFFB5C2D4),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            is PillBurstEvent.TorchToggled -> {
                Icon(
                    imageVector = Icons.Rounded.FlashlightOn,
                    contentDescription = null,
                    tint = if (burst.isOn) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (burst.isOn) "Torch ON" else "Torch OFF",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            is PillBurstEvent.DndShushToggled -> {
                Icon(
                    imageVector = Icons.Rounded.DoNotDisturbOn,
                    contentDescription = null,
                    tint = if (burst.isDndOn) Color(0xFFA78BFA) else Color(0xFF94A3B8),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (burst.isDndOn) "Shush DND ON" else "DND Restored",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun CompactMediaPillContent(media: MediaPillState, heightDp: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.height(heightDp.coerceAtLeast(24).dp)
    ) {
        if (media.art != null) {
            Image(
                bitmap = media.art.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = media.title,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 165.dp)
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (media.isPlaying) Color(0xFF34D399) else Color(0xFF64748B))
        )
    }
}

@Composable
private fun ExpandedMediaPillContent(
    media: MediaPillState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    Column(
        modifier = Modifier.width(276.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (media.art != null) {
                Image(
                    bitmap = media.art.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1A2332)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = media.title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (media.artist.isNotBlank()) {
                    Text(
                        text = media.artist,
                        color = Color(0xFF9FB0C3),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevious, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White)
            }
            IconButton(
                onClick = onPlayPause,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color(0xFF06202E)
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White)
            }
        }
    }
}
