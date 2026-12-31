package com.mxvrx.player.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ContentValues
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Rational
import android.view.LayoutInflater
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.mxvrx.player.R
import com.mxvrx.player.core.BookmarkEntry
import com.mxvrx.player.core.ChapterLoader
import com.mxvrx.player.core.DecoderChoice
import com.mxvrx.player.core.DualSubtitleFrame
import com.mxvrx.player.core.MediaRepository
import com.mxvrx.player.core.MxgMediaService
import com.mxvrx.player.core.MxvRxNative
import com.mxvrx.player.core.OrientationMode
import com.mxvrx.player.core.PlayerLayoutPreset
import com.mxvrx.player.core.SeekPhysics
import com.mxvrx.player.core.SeekPreviewManager
import com.mxvrx.player.core.SubtitleFontProvider
import com.mxvrx.player.core.SubtitleFontStyle
import com.mxvrx.player.core.ThermalAdvice
import com.mxvrx.player.core.UserSettings
import com.mxvrx.player.core.VideoFilterPreset
import com.mxvrx.player.core.VideoItem
import com.mxvrx.player.ui.theme.liquidGlassActiveChip
import com.mxvrx.player.ui.theme.liquidGlassCapsule
import com.mxvrx.player.ui.theme.liquidGlassOverlayPill
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private val SPEED_STEPS = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f, 4.0f)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    video: VideoItem,
    playlist: List<VideoItem>,
    settings: UserSettings,
    onSettingsUpdate: ((UserSettings) -> UserSettings) -> Unit,
    onExit: () -> Unit,
    onSwitchVideo: (VideoItem) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxSystemVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val repo = remember { MediaRepository(context) }

    val currentVideoState by rememberUpdatedState(video)
    val currentPlaylistState by rememberUpdatedState(playlist)
    val currentSettingsState by rememberUpdatedState(settings)

    var activeReason by remember { mutableStateOf("Initializing...") }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var videoW by remember { mutableIntStateOf(video.width) }
    var videoH by remember { mutableIntStateOf(video.height) }

    val audioTracks = remember { mutableStateListOf<TrackOption>() }
    val subTracks = remember { mutableStateListOf<TrackOption>() }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(video.durationMs.coerceAtLeast(1L)) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var lastLockBackMs by remember { mutableLongStateOf(0L) }
    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }
    var autoSkippedIntroThisVideo by remember { mutableStateOf(false) }

    var speed by remember { mutableFloatStateOf(1.0f) }
    var pitch by remember { mutableFloatStateOf(settings.defaultPitch.coerceIn(0.50f, 2.00f)) }
    var aspectOption by remember { mutableStateOf(AspectRatioOption.FIT) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var zoomHudVisible by remember { mutableStateOf(false) }
    var mirrored by remember { mutableStateOf(false) }
    var flippedVertical by remember { mutableStateOf(false) }
    var filterPreset by remember { mutableStateOf(VideoFilterPreset.NORMAL) }
    var orientationMode by remember { mutableStateOf(settings.defaultOrientation) }
    var statsVisible by remember { mutableStateOf(false) }
    var thermalAdvice by remember { mutableStateOf(ThermalAdvice()) }

    // Spatially accurate edge-matched Ambient Mode (EMA luminance + crop hysteresis + 420ms crossfade)
    val isLargeScreenDevice = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    var ambientPrevBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var ambientCurrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var ambientLuminance by remember { mutableFloatStateOf(0f) }
    var ambientCropFractions by remember { mutableStateOf(SeekPhysics.ActivePictureFractions()) }
    val ambientLumSmoother = remember { SeekPhysics.AmbientLuminanceSmoother(alpha = 0.16f) }
    val ambientCropHysteresis = remember { SeekPhysics.CropHysteresis(deadband = 0.035f, confirmFrames = 5) }
    val ambientFadeAnim = remember { Animatable(1f) }
    val ambientSaturationFilter = remember {
        val cm = ColorMatrix().apply { setToSaturation(1.38f) }
        ColorFilter.colorMatrix(cm)
    }

    // Background-cached Seek Preview (higher-res on tablets 640x360, phones 480x270)
    val seekPreviewManager = remember(context) { SeekPreviewManager(context) }
    val seekCachedCount by seekPreviewManager.cachedCountFlow.collectAsState()
    val seekTotalSlots by seekPreviewManager.totalSlotsFlow.collectAsState()
    var continuousPlayedMs by remember { mutableLongStateOf(0L) }
    var previewVisible by remember { mutableStateOf(false) }
    var previewPosMs by remember { mutableLongStateOf(0L) }
    var previewStartMs by remember { mutableLongStateOf(0L) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lastLiveSeekFallbackMs by remember { mutableLongStateOf(0L) }
    var subAdjustHud by remember { mutableStateOf<String?>(null) }

    // Audio DSP state + live Audio Delay
    var volumeBoostPercent by remember { mutableFloatStateOf(100f) }
    var eqPreset by remember { mutableStateOf(settings.eqPreset) }
    val eqBands = remember { FloatArray(10) { 0f } }
    var nightMode by remember { mutableStateOf(settings.nightMode) }
    var audioBalance by remember { mutableFloatStateOf(0f) }
    var audioDelayMs by remember { mutableLongStateOf(settings.defaultAudioDelayMs) }
    var customEqActive by remember { mutableStateOf(false) }

    // Dual subtitle state
    var primarySubName by remember { mutableStateOf<String?>(null) }
    var secondarySubName by remember { mutableStateOf<String?>(null) }
    var primaryOffsetMs by remember { mutableLongStateOf(0L) }
    var secondaryOffsetMs by remember { mutableLongStateOf(0L) }
    var dualSubFrame by remember { mutableStateOf(DualSubtitleFrame()) }

    // A-B loop, bookmarks, sleep timer
    var abA by remember { mutableStateOf<Long?>(null) }
    var abB by remember { mutableStateOf<Long?>(null) }
    var bookmarks by remember { mutableStateOf<List<BookmarkEntry>>(emptyList()) }
    var sleepTargetEpochMs by remember { mutableStateOf<Long?>(null) }
    var sleepRemainingMin by remember { mutableStateOf<Int?>(null) }
    var sleepAtEndOfVideo by remember { mutableStateOf(false) }
    val sleepAtEndState by rememberUpdatedState(sleepAtEndOfVideo)

    // HUD overlays
    var hudText by remember { mutableStateOf<String?>(null) }
    var hudIcon by remember { mutableStateOf<String?>(null) }
    var hudProgress by remember { mutableFloatStateOf(-1f) }
    var longPressSpeedActive by remember { mutableStateOf(false) }
    var seekAccumMs by remember { mutableLongStateOf(0L) }
    var seekAccumLastMs by remember { mutableLongStateOf(0L) }
    var brightnessLevel by remember {
        mutableFloatStateOf(
            if (settings.rememberBrightness && settings.lastBrightness in 0.02f..1f) settings.lastBrightness
            else 0.5f
        )
    }

    // Active sheet / inline Liquid Glass popovers
    var showDecoderSheet by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    var showSubSheet by remember { mutableStateOf(false) }
    var showOnlineSubSheet by remember { mutableStateOf(false) }
    var showWatchPartySheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showFolderSheet by remember { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var showAspectSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showMediaInfoPopover by remember { mutableStateOf(false) }
    var showSpeedPopover by remember { mutableStateOf(false) }
    var showAspectPopover by remember { mutableStateOf(false) }

    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var exitingExplicitly by remember { mutableStateOf(false) }

    val engine = remember {
        PlayerEngineHolder(
            context = context,
            onFailover = { from, to, reason ->
                errorMsg = null
                isBuffering = true
                toastMsg = "Auto-switched $from → $to ($reason)"
                activeReason = reason
            },
            onVideoSizeChanged = { w, h ->
                videoW = w
                videoH = h
            },
            onTracksChanged = { a, s ->
                audioTracks.clear(); audioTracks.addAll(a)
                subTracks.clear(); subTracks.addAll(s)
            },
            onEnded = {
                if (sleepAtEndState) {
                    sleepAtEndOfVideo = false
                    controlsVisible = true
                    toastMsg = "Sleep timer paused at end of video"
                } else if (currentSettingsState.autoPlayNext && currentSettingsState.repeatMode != 1) {
                    val list = currentPlaylistState
                    val idx = list.indexOfFirst { it.uri == currentVideoState.uri }
                    if (idx >= 0 && idx + 1 < list.size) {
                        onSwitchVideo(list[idx + 1])
                    } else if (currentSettingsState.repeatMode == 2 && list.isNotEmpty()) {
                        onSwitchVideo(list.first())
                    } else {
                        controlsVisible = true
                    }
                } else {
                    controlsVisible = true
                }
            },
            onError = { msg ->
                isBuffering = false
                errorMsg = msg
            }
        )
    }

    val livePlayer by engine.playerFlow.collectAsState()
    val activeMode by engine.activeModeFlow.collectAsState()
    val chapters by engine.chaptersFlow.collectAsState()
    val detectedIntroRange by engine.introRangeFlow.collectAsState()
    val detectedOutroStartMs by engine.outroStartMsFlow.collectAsState()

    val watchPartyManager = remember {
        com.mxvrx.player.core.WatchPartyManager(
            onRemoteSync = { payload, targetPosMs, correction ->
                scope.launch(Dispatchers.Main) {
                    val p = engine.exoPlayer
                    when (payload.action) {
                        com.mxvrx.player.core.WatchPartyAction.PLAY -> {
                            runCatching { p.play() }
                        }
                        com.mxvrx.player.core.WatchPartyAction.PAUSE -> {
                            runCatching { p.pause() }
                        }
                        com.mxvrx.player.core.WatchPartyAction.SPEED -> {
                            speed = payload.playbackSpeed
                            engine.setPlaybackSpeedAndPitch(speed, pitch)
                        }
                        else -> {}
                    }
                    when (correction) {
                        is com.mxvrx.player.core.DriftCorrection.DirectSeek -> {
                            runCatching { p.seekTo(correction.targetPosMs.coerceIn(0L, durationMs)) }
                            positionMs = correction.targetPosMs.coerceIn(0L, durationMs)
                            if (payload.action == com.mxvrx.player.core.WatchPartyAction.SEEK) {
                                toastMsg = "Watch Party synced → ${MediaRepository.formatDuration(positionMs)}"
                            }
                        }
                        is com.mxvrx.player.core.DriftCorrection.SpeedNudge -> {
                            engine.setPlaybackSpeedAndPitch(correction.temporarySpeed, pitch)
                        }
                        com.mxvrx.player.core.DriftCorrection.None -> {
                            if (payload.isPlaying && abs(p.playbackParameters.speed - payload.playbackSpeed) > 0.01f) {
                                engine.setPlaybackSpeedAndPitch(payload.playbackSpeed, pitch)
                            }
                        }
                    }
                }
            },
            currentPlaybackState = {
                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                    val p = runCatching { engine.exoPlayer }.getOrNull()
                    Triple(
                        p?.currentPosition?.coerceAtLeast(0L) ?: positionMs,
                        p?.isPlaying ?: isPlaying,
                        speed
                    )
                } else {
                    Triple(positionMs.coerceAtLeast(0L), isPlaying, speed)
                }
            }
        )
    }
    val watchPartyState by watchPartyManager.state.collectAsState()

    val openSubFile = { targetUri: Uri, isPrimary: Boolean ->
        runCatching {
            val content = context.contentResolver.openInputStream(targetUri)?.bufferedReader()?.use { it.readText() }
                ?: return@runCatching
            val name = targetUri.lastPathSegment?.substringAfterLast('/') ?: "Subtitle"
            val fmt = name.substringAfterLast('.', "srt")
            val count = MxvRxNative.loadSubtitle(isPrimary, content, fmt)
            if (isPrimary) {
                primarySubName = name
                val analysis = MxvRxNative.analyzeSubtitleStructure(durationMs)
                engine.applySubtitleAnalysis(analysis)
            } else {
                secondarySubName = name
            }
            toastMsg = "Loaded $count lines (${if (isPrimary) "Primary" else "Secondary"})"
        }.onFailure {
            toastMsg = "Could not read subtitle file"
        }
    }

    val primarySubPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { openSubFile(it, true) }
    }
    val secondarySubPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { openSubFile(it, false) }
    }
    val customFontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val savedPath = SubtitleFontProvider.importFontFromUri(context, it)
            if (savedPath != null) {
                onSettingsUpdate { s -> s.copy(subtitleFontStyle = SubtitleFontStyle.CUSTOM, subtitleCustomFontPath = savedPath) }
                toastMsg = "Custom subtitle font imported!"
            } else {
                toastMsg = "Could not load font (.ttf/.otf)"
            }
        }
    }

    // Open media + restore position/bookmarks + embedded MKV/MP4 chapters + sidecar/subtitle analysis
    LaunchedEffect(video.uri) {
        engine.saveCurrentProgress()
        errorMsg = null
        isBuffering = true
        autoSkippedIntroThisVideo = false
        videoW = video.width
        videoH = video.height
        positionMs = 0L
        durationMs = video.durationMs.coerceAtLeast(1L)
        zoomScale = 1f; panX = 0f; panY = 0f
        abA = null; abB = null
        primarySubName = null; secondarySubName = null
        dualSubFrame = DualSubtitleFrame()
        audioTracks.clear(); subTracks.clear()
        previewBitmap = null
        speed = 1f
        pitch = settings.defaultPitch.coerceIn(0.50f, 2.00f)

        val saved = MxvRxNative.getVideoState(video.uri.toString())
        val resumePos = if (settings.rememberPosition && saved != null &&
            saved.durationMs > 0 && saved.positionMs in 2_000L..(saved.durationMs - 5_000L)
        ) saved.positionMs else 0L
        bookmarks = saved?.bookmarks ?: emptyList()

        MxvRxNative.clearAbLoop()
        MxvRxNative.clearSubtitle(true)
        MxvRxNative.clearSubtitle(false)
        MxvRxNative.setEqPreset(eqPreset)
        MxvRxNative.setNightMode(nightMode)
        MxvRxNative.setVolumeBoostPercent(volumeBoostPercent)
        engine.updateDspBypass(eqPreset, nightMode, volumeBoostPercent, audioBalance, customEqActive)
        engine.applyTrackPreferences(
            audioLang = settings.defaultAudioLang,
            subLang = settings.subtitleDefaultLang,
            hwAccel = settings.hardwareAcceleration,
            passthrough = settings.audioPassthrough
        )

        engine.openMedia(
            uri = video.uri,
            title = video.displayName,
            mimeHint = video.mimeType,
            preferredMode = settings.defaultDecoder,
            resumePositionMs = resumePos,
            autoFailover = settings.autoFailover,
            repeatMode = settings.repeatMode,
            initialPitch = pitch
        )
        activeReason = engine.activeReason
        if (resumePos > 2_000L) {
            toastMsg = "Resumed from ${MediaRepository.formatDuration(resumePos)}"
        }

        // Reset seek preview cache for this video & load embedded/sidecar chapters + subtitles async
        audioDelayMs = settings.defaultAudioDelayMs
        engine.setAudioDelayMs(audioDelayMs)
        seekPreviewManager.resetForVideo(video.uri, video.durationMs, isLargeScreen = isLargeScreenDevice)
        continuousPlayedMs = 0L
        ambientPrevBitmap = null
        ambientCurrBitmap = null
        ambientLuminance = 0f
        ambientLumSmoother.reset()
        ambientCropHysteresis.reset()
        ambientCropFractions = SeekPhysics.ActivePictureFractions()

        launch(Dispatchers.IO) {
            val embedded = ChapterLoader.loadAllEmbedded(context, video.uri, video.filePath)
            val sidecar = ChapterLoader.loadSidecarChapters(video.filePath)
            withContext(Dispatchers.Main) {
                if (embedded.isNotEmpty()) engine.setEmbeddedChapters(embedded)
                if (sidecar.isNotEmpty()) engine.setSidecarChapters(sidecar)
            }
            if (settings.subtitleAutoLoadLocal) {
                val matches = repo.findMatchingLocalSubtitles(video)
                matches.firstOrNull()?.let { f ->
                    runCatching {
                        val count = MxvRxNative.loadSubtitle(true, f.readText(), f.extension)
                        if (count > 0) {
                            val analysis = MxvRxNative.analyzeSubtitleStructure(video.durationMs.coerceAtLeast(durationMs))
                            withContext(Dispatchers.Main) {
                                primarySubName = f.name
                                engine.applySubtitleAnalysis(analysis)
                            }
                        }
                    }
                }
                matches.getOrNull(1)?.let { f ->
                    runCatching {
                        val count = MxvRxNative.loadSubtitle(false, f.readText(), f.extension)
                        if (count > 0) {
                            withContext(Dispatchers.Main) { secondarySubName = f.name }
                        }
                    }
                }
            }
        }
    }

    // Re-analyze subtitle structure once actual player duration arrives
    LaunchedEffect(durationMs, primarySubName) {
        seekPreviewManager.updateDurationIfKnown(durationMs)
        if (primarySubName != null && durationMs > 10_000L) {
            val analysis = withContext(Dispatchers.IO) { MxvRxNative.analyzeSubtitleStructure(durationMs) }
            engine.applySubtitleAnalysis(analysis)
        }
    }

    // Start background seek preview caching ONLY after continuous playback reaches ~1% of video duration
    val previewThresholdMs = remember(durationMs) {
        if (durationMs < 5_000L) Long.MAX_VALUE
        else (durationMs * 0.01).toLong().coerceIn(2_000L, 25_000L)
    }
    LaunchedEffect(video.uri, continuousPlayedMs >= previewThresholdMs, durationMs, isLargeScreenDevice) {
        if (durationMs >= 5_000L && continuousPlayedMs >= previewThresholdMs && !seekPreviewManager.isCachingStarted) {
            seekPreviewManager.startBackgroundCachingIfReady(
                uri = video.uri,
                currentDurationMs = durationMs,
                anchorPositionMs = positionMs,
                isLargeScreen = isLargeScreenDevice
            )
        }
    }

    // Instant cached preview frame lookup during scrubbing (with throttled live keyframe seek fallback)
    LaunchedEffect(previewVisible, previewPosMs) {
        if (previewVisible) {
            val cached = seekPreviewManager.getNearestCachedFrame(previewPosMs)
            previewBitmap = cached
            if (cached == null) {
                val now = System.currentTimeMillis()
                if (now - lastLiveSeekFallbackMs > 180L) {
                    lastLiveSeekFallbackMs = now
                    runCatching { livePlayer.seekTo(previewPosMs) }
                }
            }
        }
    }

    // Anti-flicker spatially accurate Ambient Mode (~7 fps, EMA luminance + crop hysteresis + 420ms crossfade)
    LaunchedEffect(settings.ambientModeEnabled, settings.useTextureView, isPlaying, playerViewRef) {
        if (!settings.ambientModeEnabled || !settings.useTextureView) {
            ambientPrevBitmap = null
            ambientCurrBitmap = null
            ambientLuminance = 0f
            ambientLumSmoother.reset()
            ambientCropHysteresis.reset()
            ambientCropFractions = SeekPhysics.ActivePictureFractions()
            return@LaunchedEffect
        }
        while (true) {
            val tv = playerViewRef?.videoSurfaceView as? TextureView
            if (tv != null && isPlaying) {
                val sampled = runCatching { tv.getBitmap(48, 27) }.getOrNull()
                if (sampled != null) {
                    val rawBounds = SeekPhysics.detectActivePictureBounds(sampled)
                    val stableBounds = ambientCropHysteresis.update(rawBounds)
                    val activeFrame = if (stableBounds.hasAnyBars) {
                        val r = stableBounds.toRect(sampled.width, sampled.height)
                        runCatching {
                            Bitmap.createBitmap(sampled, r.left, r.top, r.width().coerceAtLeast(2), r.height().coerceAtLeast(2))
                        }.getOrDefault(sampled)
                    } else sampled
                    val rawLum = computeMeanLuminance(activeFrame)
                    val smoothLum = ambientLumSmoother.update(rawLum)
                    val blurred = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        boxBlurBitmap(activeFrame, radius = 2, passes = 1)
                    } else {
                        boxBlurBitmap(activeFrame, radius = 3, passes = 3)
                    }
                    if (activeFrame !== sampled && activeFrame !== blurred) activeFrame.recycle()
                    if (blurred !== sampled) sampled.recycle()
                    ambientPrevBitmap = ambientCurrBitmap
                    ambientCurrBitmap = blurred
                    ambientLuminance = smoothLum
                    ambientCropFractions = stableBounds
                    ambientFadeAnim.snapTo(0f)
                    launch {
                        ambientFadeAnim.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
                    }
                }
            }
            delay(140) // Calm ~7 fps sampling paired with 420ms crossfade eliminates flickering!
        }
    }

    // Background Playback lifecycle wiring (MxgMediaService + MediaStyle notification controls)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, engine, settings.backgroundPlayback) {
        MxgMediaService.activeCallbacks = object : MxgMediaService.Callbacks {
            override fun onTogglePlayPause(play: Boolean) {
                runCatching {
                    if (play) engine.exoPlayer.play() else engine.exoPlayer.pause()
                }
                MxgMediaService.startOrUpdate(context, currentVideoState.title, play)
            }

            override fun onSeekDelta(deltaMs: Long) {
                runCatching {
                    val next = (engine.exoPlayer.currentPosition + deltaMs).coerceIn(0L, durationMs)
                    engine.exoPlayer.seekTo(next)
                }
            }

            override fun onStopBackground() {
                runCatching { engine.exoPlayer.pause() }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    engine.saveCurrentProgress()
                    if (currentSettingsState.backgroundPlayback) {
                        val playingNow = runCatching { engine.exoPlayer.isPlaying }.getOrDefault(false)
                        if (playingNow) {
                            MxgMediaService.startOrUpdate(context, currentVideoState.title, true)
                        }
                    } else if (activity?.isInPictureInPictureMode != true) {
                        runCatching { engine.exoPlayer.pause() }
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (!currentSettingsState.backgroundPlayback) {
                        MxgMediaService.stop(context)
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Apply orientation mode safely (Android 16/17 large screens ignore fixed orientations gracefully)
    LaunchedEffect(orientationMode, videoW, videoH) {
        activity ?: return@LaunchedEffect
        runCatching {
            activity.requestedOrientation = when (orientationMode) {
                OrientationMode.VIDEO -> if (videoH > videoW && videoW > 0) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                OrientationMode.FREE -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                OrientationMode.SENSOR_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                OrientationMode.REVERSE_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                OrientationMode.SENSOR_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                OrientationMode.REVERSE_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
            }
        }
    }

    // Hide/show system notification/status bar cleanly based on setting
    LaunchedEffect(settings.hideStatusBarInPlayer) {
        val window = activity?.window ?: return@LaunchedEffect
        runCatching {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (settings.hideStatusBarInPlayer) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.statusBars())
                controller.hide(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }

    DisposableEffect(Unit) {
        val window = activity?.window
        if (window != null) {
            runCatching {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (settings.rememberBrightness && settings.lastBrightness in 0.02f..1f) {
                    val lp = window.attributes
                    lp.screenBrightness = settings.lastBrightness
                    window.attributes = lp
                }
            }
        }
        onDispose {
            watchPartyManager.release()
            seekPreviewManager.release()
            MxgMediaService.activeCallbacks = null
            if (exitingExplicitly || !currentSettingsState.backgroundPlayback) {
                MxgMediaService.stop(context)
            }
            engine.release()
            if (window != null) {
                runCatching {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    val lp = window.attributes
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    window.attributes = lp
                    WindowCompat.getInsetsController(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
            runCatching {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // Smooth Predictive Back Gesture (Player -> exact preserved folder!)
    PredictiveBackHandler(enabled = !isLocked) { progress ->
        try {
            progress.collect { backEvent ->
                predictiveBackProgress = backEvent.progress
            }
            predictiveBackProgress = 0f
            exitingExplicitly = true
            engine.saveCurrentProgress()
            onExit()
        } catch (_: CancellationException) {
            predictiveBackProgress = 0f
        }
    }

    // Double-back unlock safety when locked
    BackHandler(enabled = isLocked) {
        val now = System.currentTimeMillis()
        if (now - lastLockBackMs < 1_800) {
            isLocked = false
            controlsVisible = true
            toastMsg = "Controls unlocked"
        } else {
            lastLockBackMs = now
            toastMsg = "Press Back again to unlock"
        }
    }

    // Adaptive polling loop bound to livePlayer
    LaunchedEffect(livePlayer, controlsVisible, primarySubName, secondarySubName) {
        var tick = 0
        while (true) {
            val p = livePlayer
            runCatching {
                isPlaying = p.isPlaying
                isBuffering = p.playbackState == Player.STATE_BUFFERING
                if (!isScrubbing) {
                    positionMs = p.currentPosition.coerceAtLeast(0L)
                }
                val d = p.duration
                if (d > 0 && d < Long.MAX_VALUE / 2) durationMs = d

                val wrap = MxvRxNative.checkAbLoopWrap(positionMs)
                if (wrap >= 0L) p.seekTo(wrap)

                // Strictly conditional auto-skip: ONLY when real chapter/subtitle intro markers exist!
                val introRange = detectedIntroRange
                if (currentSettingsState.skipIntroEnabled &&
                    currentSettingsState.autoSkipIntro &&
                    !autoSkippedIntroThisVideo &&
                    introRange != null &&
                    positionMs in introRange.first..(introRange.first + 5_000L) &&
                    introRange.second > introRange.first + 8_000L
                ) {
                    autoSkippedIntroThisVideo = true
                    p.seekTo(introRange.second)
                    toastMsg = "Auto-skipped intro"
                }
            }

            if (isPlaying && !isBuffering && !isScrubbing) {
                continuousPlayedMs += thermalAdvice.pollIntervalMs.coerceIn(100L, 450L)
            }

            if (primarySubName != null || secondarySubName != null) {
                dualSubFrame = MxvRxNative.queryDualSubtitles(positionMs)
            }

            sleepTargetEpochMs?.let { target ->
                val remMs = target - System.currentTimeMillis()
                if (remMs <= 0L) {
                    runCatching { p.pause() }
                    sleepTargetEpochMs = null
                    sleepRemainingMin = null
                    toastMsg = "Sleep timer paused playback"
                } else {
                    sleepRemainingMin = ((remMs + 59_999) / 60_000).toInt()
                }
            }

            if (tick % 20 == 0) {
                thermalAdvice = engine.evaluateThermal(controlsVisible)
                if (isPlaying) engine.saveCurrentProgress()
            }
            tick++
            delay(thermalAdvice.pollIntervalMs.coerceIn(100L, 450L))
        }
    }

    LaunchedEffect(
        controlsVisible,
        isPlaying,
        isScrubbing,
        showDecoderSheet,
        showAudioSheet,
        showSubSheet,
        showOnlineSubSheet,
        showWatchPartySheet,
        showMoreSheet,
        showFolderSheet,
        showChaptersSheet,
        showAspectSheet,
        showSpeedSheet,
        showMediaInfoPopover,
        showSpeedPopover,
        showAspectPopover,
        settings.controlsAutoHideSec
    ) {
        if (controlsVisible && isPlaying && !isScrubbing &&
            !showDecoderSheet && !showAudioSheet && !showSubSheet &&
            !showOnlineSubSheet && !showWatchPartySheet && !showMoreSheet && !showFolderSheet &&
            !showChaptersSheet && !showAspectSheet && !showSpeedSheet &&
            !showMediaInfoPopover && !showSpeedPopover && !showAspectPopover
        ) {
            delay(settings.controlsAutoHideSec.coerceIn(2, 12) * 1_000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(2_400)
            toastMsg = null
        }
    }
    LaunchedEffect(seekAccumLastMs) {
        if (seekAccumMs != 0L) {
            delay(1_200)
            seekAccumMs = 0L
        }
    }

    val badges = remember(videoW, videoH, audioTracks.size, activeMode) {
        engine.currentFormatBadges().asOrderedList()
    }
    val autoSwitched by engine.autoSwitchedFlow.collectAsState()
    val actualDecoderName by engine.actualDecoderNameFlow.collectAsState()

    // Full 0%..100% translucent UI opacity range!
    val overlayOpacity = settings.playerOverlayOpacity.coerceIn(0.0f, 1.0f)
    val glassBg = Color(0xFF100E1B).copy(alpha = overlayOpacity)
    val glassBorder = Color.White.copy(alpha = (overlayOpacity * 0.36f).coerceIn(0.08f, 0.30f))

    // STRICTLY CONDITIONAL Skip Intro & Outro: ONLY show when real markers exist in chapters/subtitles!
    val effectiveIntroRange = detectedIntroRange
    val effectiveOutroStart = detectedOutroStartMs

    val showSkipIntro = settings.skipIntroEnabled &&
        effectiveIntroRange != null &&
        positionMs in effectiveIntroRange.first until (effectiveIntroRange.second - 2_000L)
    val showSkipOutro = settings.skipIntroEnabled &&
        effectiveOutroStart != null &&
        positionMs in effectiveOutroStart..durationMs

    // Apply live customization to embedded Media3 SubtitleView AND lift up when controls are visible
    val animatedSubMarginDp by animateDpAsState(
        targetValue = if (controlsVisible && !isLocked) (settings.subtitleBottomMarginDp + 120).dp else settings.subtitleBottomMarginDp.dp,
        animationSpec = tween(220),
        label = "subBottomMargin"
    )
    LaunchedEffect(
        playerViewRef,
        settings.subtitleFontSizeSp,
        settings.subtitleColorHex,
        settings.subtitleBgColorHex,
        settings.subtitleBgOpacity,
        settings.subtitleBackgroundRemoved,
        settings.subtitleFontStyle,
        settings.subtitleCustomFontPath,
        settings.subtitleOutlineEnabled,
        animatedSubMarginDp
    ) {
        val sv = playerViewRef?.subtitleView ?: return@LaunchedEffect
        val typeface = SubtitleFontProvider.resolveTypeface(settings.subtitleFontStyle, settings.subtitleCustomFontPath)
        val fgColor = settings.subtitleColorHex.toInt()
        val bgColorRaw = settings.subtitleBgColorHex.toInt()
        val bgColorWithAlpha = if (settings.subtitleBackgroundRemoved) {
            AndroidColor.TRANSPARENT
        } else {
            val bgAlpha = (settings.subtitleBgOpacity.coerceIn(0f, 1f) * 255).toInt()
            AndroidColor.argb(
                bgAlpha,
                AndroidColor.red(bgColorRaw),
                AndroidColor.green(bgColorRaw),
                AndroidColor.blue(bgColorRaw)
            )
        }
        val edgeType = if (settings.subtitleOutlineEnabled) CaptionStyleCompat.EDGE_TYPE_OUTLINE else CaptionStyleCompat.EDGE_TYPE_NONE
        val style = CaptionStyleCompat(
            fgColor,
            bgColorWithAlpha,
            AndroidColor.TRANSPARENT,
            edgeType,
            AndroidColor.BLACK,
            typeface
        )
        sv.setStyle(style)
        sv.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, settings.subtitleFontSizeSp)
        // Convert dp margin cleanly to fraction of viewport height
        val hPx = (playerViewRef?.height ?: 0).coerceAtLeast(720)
        val marginPx = animatedSubMarginDp.value * density
        sv.setBottomPaddingFraction((marginPx / hPx).coerceIn(0.02f, 0.55f))
    }

    // DP-NORMALIZED unified gesture handler (tuned for BOTH phones AND 12.4"+ tablets!)
    val gestureModifier = if (isLocked) Modifier else Modifier.pointerInput(
        livePlayer,
        density,
        settings.gestureVolumeEnabled,
        settings.gestureBrightnessEnabled,
        settings.gestureSeekEnabled,
        settings.gestureLongPressSpeedEnabled,
        settings.gestureDoubleTapEnabled,
        settings.gesturePinchZoomEnabled,
        settings.volumeSwipeSensitivity,
        settings.brightnessSwipeSensitivity,
        settings.seekSwipeSensitivity,
        settings.speedSlideSensitivity,
        settings.doubleTapSeekSeconds,
        settings.swapVolumeBrightness,
        settings.longPressSpeed,
        settings.maxVolumeBoostPercent
    ) {
        var lastTapTime = 0L
        var lastTapX = 0f
        var singleTapJob: kotlinx.coroutines.Job? = null
        val fullTravelDp = 260f // consistent physical finger travel on phones AND tablets!
        val speedStepDp = 42f
        val xdpi = context.resources.displayMetrics.xdpi

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val primaryPointerId = down.id
            val downTime = System.currentTimeMillis()
            val downX = down.position.x
            var mode = 0 // 0=undecided, 1=vertical, 2=horizontal, 3=pinch, 4=longPressSpeed
            var totalDragDpX = 0f
            var totalDragDpY = 0f
            var seekDragStartPxX = downX
            var lastSeekPxX = downX
            val slopDp = if (isLargeScreenDevice) 10f else 12f

            // Continuous float accumulators initialized ONCE per drag (fixes stuck/jumpy tablet volume!)
            val startSysRatio = runCatching {
                audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxSystemVolume
            }.getOrDefault(0.5f)
            var volumeAccum = if (volumeBoostPercent > 100f) volumeBoostPercent / 100f else startSysRatio
            var lastAppliedSysVol = (startSysRatio * maxSystemVolume).roundToInt()
            var brightnessAccum = brightnessLevel
            val maxTotalVol = settings.maxVolumeBoostPercent / 100f

            var scrubStart = runCatching { livePlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
            var scrubTarget = scrubStart
            var speedBeforeLp = speed
            var speedSlideAccumDp = 0f

            val lpJob = if (settings.gestureLongPressSpeedEnabled) {
                scope.launch {
                    delay(380)
                    if (mode == 0) {
                        mode = 4
                        speedBeforeLp = speed
                        speed = settings.longPressSpeed
                        longPressSpeedActive = true
                        engine.setPlaybackSpeedAndPitch(speed, pitch)
                    }
                }
            } else null

            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break

                    if (pressed.size >= 2 && settings.gesturePinchZoomEnabled) {
                        lpJob?.cancel()
                        // Once strictly locked to horizontal seek (mode 2), ignore stray edge palms/fingers on phones
                        if (mode == 2) {
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        mode = 3
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (settings.useTextureView) {
                            // Full MX-Player-style zoom-out (35%) and zoom-in (400%)!
                            zoomScale = (zoomScale * zoom).coerceIn(0.35f, 4.0f)
                            zoomHudVisible = true
                            if (zoomScale <= 1.02f) {
                                panX = 0f; panY = 0f
                            } else {
                                panX += pan.x
                                panY += pan.y
                            }
                        }
                        event.changes.forEach { it.consume() }
                        continue
                    }

                    // Always follow the original pointer ID so lifting/touching a second finger never causes a jump!
                    val change = pressed.firstOrNull { it.id == primaryPointerId } ?: break
                    val dxPx = change.position.x - change.previousPosition.x
                    val dyPx = change.position.y - change.previousPosition.y
                    val dxDp = dxPx / density
                    val dyDp = dyPx / density
                    totalDragDpX += dxDp
                    totalDragDpY += dyDp

                    if (mode == 0 && (abs(totalDragDpX) > slopDp || abs(totalDragDpY) > slopDp)) {
                        lpJob?.cancel()
                        val isClearHorizontal = abs(totalDragDpX) > abs(totalDragDpY) * 1.25f
                        val isClearVertical = abs(totalDragDpY) > abs(totalDragDpX) * 1.15f
                        when {
                            isClearHorizontal && settings.gestureSeekEnabled -> {
                                mode = 2
                                seekDragStartPxX = change.position.x
                                lastSeekPxX = change.position.x
                                scrubStart = runCatching { livePlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                                scrubTarget = scrubStart
                                previewStartMs = scrubStart
                                previewPosMs = scrubStart
                                positionMs = scrubStart
                                isScrubbing = true
                                previewVisible = true
                                engine.setFastSeek(true)
                            }
                            isClearVertical -> mode = 1
                            !isClearHorizontal && !isClearVertical -> {
                                // Ambiguous diagonal — wait a few more dp before locking
                            }
                            else -> break
                        }
                    }

                    when (mode) {
                        1 -> {
                            val isLeft = downX < size.width / 2f
                            val adjustBrightness = if (settings.swapVolumeBrightness) !isLeft else isLeft
                            if (adjustBrightness) {
                                if (!settings.gestureBrightnessEnabled) continue
                                change.consume()
                                val delta = (-dyDp / fullTravelDp) * settings.brightnessSwipeSensitivity
                                brightnessAccum = (brightnessAccum + delta).coerceIn(0.02f, 1f)
                                brightnessLevel = brightnessAccum
                                activity?.window?.let { w ->
                                    runCatching {
                                        val lp = w.attributes
                                        lp.screenBrightness = brightnessLevel
                                        w.attributes = lp
                                    }
                                }
                                if (settings.rememberBrightness) {
                                    onSettingsUpdate { it.copy(lastBrightness = brightnessLevel) }
                                }
                                hudIcon = "brightness"
                                hudProgress = brightnessLevel
                                hudText = "${(brightnessLevel * 100).roundToInt()}%"
                            } else {
                                if (!settings.gestureVolumeEnabled) continue
                                change.consume()
                                val delta = (-dyDp / fullTravelDp) * settings.volumeSwipeSensitivity
                                volumeAccum = (volumeAccum + delta).coerceIn(0f, maxTotalVol)
                                if (volumeAccum <= 1f) {
                                    val targetSys = (volumeAccum * maxSystemVolume).roundToInt().coerceIn(0, maxSystemVolume)
                                    if (targetSys != lastAppliedSysVol) {
                                        runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetSys, 0) }
                                        lastAppliedSysVol = targetSys
                                    }
                                    if (volumeBoostPercent != 100f) {
                                        volumeBoostPercent = 100f
                                        MxvRxNative.setVolumeBoostPercent(100f)
                                    }
                                } else {
                                    if (lastAppliedSysVol != maxSystemVolume) {
                                        runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxSystemVolume, 0) }
                                        lastAppliedSysVol = maxSystemVolume
                                    }
                                    volumeBoostPercent = volumeAccum * 100f
                                    MxvRxNative.setVolumeBoostPercent(volumeBoostPercent)
                                }
                                engine.updateDspBypass(eqPreset, nightMode, volumeBoostPercent, audioBalance, customEqActive)
                                hudIcon = "volume"
                                hudProgress = (volumeAccum / maxTotalVol).coerceIn(0f, 1f)
                                hudText = "${(volumeAccum * 100).roundToInt()}%"
                            }
                        }
                        2 -> {
                            change.consume()
                            val stepPx = change.position.x - lastSeekPxX
                            lastSeekPxX = change.position.x
                            // Guard against spurious single-frame jumps (> 40% of screen width in one tick)
                            if (abs(stepPx) < size.width * 0.4f) {
                                val dxPxFromStart = change.position.x - seekDragStartPxX
                                val dxCm = SeekPhysics.pixelsToCm(dxPxFromStart, xdpi, density)
                                val deltaMs = SeekPhysics.computeSeekDeltaMs(dxCm, settings.seekSwipeSensitivity)
                                scrubTarget = (scrubStart + deltaMs).coerceIn(0L, durationMs)
                                previewPosMs = scrubTarget
                                positionMs = scrubTarget // Live-sync bottom seekbar thumb, progress & timestamp!
                                previewVisible = true
                            }
                        }
                        4 -> {
                            change.consume()
                            speedSlideAccumDp += dxDp * settings.speedSlideSensitivity
                            val stepDelta = (speedSlideAccumDp / speedStepDp).toInt()
                            if (stepDelta != 0) {
                                speedSlideAccumDp -= stepDelta * speedStepDp
                                val curIdx = SPEED_STEPS.indexOfFirst { it >= speed }.takeIf { it >= 0 } ?: 3
                                val next = SPEED_STEPS[(curIdx + stepDelta).coerceIn(0, SPEED_STEPS.lastIndex)]
                                speed = next
                                engine.setPlaybackSpeedAndPitch(speed, pitch)
                            }
                        }
                    }
                }
            } finally {
                lpJob?.cancel()
                when (mode) {
                    2 -> {
                        isScrubbing = false
                        previewVisible = false
                        engine.setFastSeek(false)
                        if (abs(scrubTarget - scrubStart) > 100L) {
                            runCatching { livePlayer.seekTo(scrubTarget) }
                            positionMs = scrubTarget
                            watchPartyManager.publishLocalAction(
                                com.mxvrx.player.core.WatchPartyAction.SEEK,
                                scrubTarget,
                                isPlaying,
                                speed
                            )
                        }
                    }
                    3 -> {
                        zoomHudVisible = false
                    }
                    1 -> {
                        hudText = null; hudProgress = -1f
                    }
                    4 -> {
                        longPressSpeedActive = false
                        speed = speedBeforeLp
                        engine.setPlaybackSpeedAndPitch(speed, pitch)
                    }
                    0 -> {
                        val now = System.currentTimeMillis()
                        if (now - downTime < 350L) {
                            if (settings.gestureDoubleTapEnabled &&
                                now - lastTapTime < 280L &&
                                abs(downX - lastTapX) < size.width * 0.28f
                            ) {
                                singleTapJob?.cancel()
                                lastTapTime = 0L
                                val third = size.width / 3f
                                when {
                                    downX < third -> {
                                        val delta = -settings.doubleTapSeekSeconds * 1000L
                                        val nextPos = (livePlayer.currentPosition + delta).coerceAtLeast(0L)
                                        runCatching { livePlayer.seekTo(nextPos) }
                                        positionMs = nextPos
                                        seekAccumMs += delta
                                        seekAccumLastMs = now
                                        watchPartyManager.publishLocalAction(com.mxvrx.player.core.WatchPartyAction.SEEK, nextPos, isPlaying, speed)
                                    }
                                    downX > third * 2f -> {
                                        val delta = settings.doubleTapSeekSeconds * 1000L
                                        val nextPos = (livePlayer.currentPosition + delta).coerceAtMost(durationMs)
                                        runCatching { livePlayer.seekTo(nextPos) }
                                        positionMs = nextPos
                                        seekAccumMs += delta
                                        seekAccumLastMs = now
                                        watchPartyManager.publishLocalAction(com.mxvrx.player.core.WatchPartyAction.SEEK, nextPos, isPlaying, speed)
                                    }
                                    else -> {
                                        val willPlay = !livePlayer.isPlaying
                                        runCatching { if (willPlay) livePlayer.play() else livePlayer.pause() }
                                        watchPartyManager.publishLocalAction(
                                            if (willPlay) com.mxvrx.player.core.WatchPartyAction.PLAY else com.mxvrx.player.core.WatchPartyAction.PAUSE,
                                            positionMs,
                                            willPlay,
                                            speed
                                        )
                                    }
                                }
                            } else {
                                lastTapTime = now
                                lastTapX = downX
                                singleTapJob?.cancel()
                                singleTapJob = scope.launch {
                                    delay(if (settings.gestureDoubleTapEnabled) 220 else 0)
                                    controlsVisible = !controlsVisible
                                    if (!controlsVisible) {
                                        showMediaInfoPopover = false
                                        showSpeedPopover = false
                                        showAspectPopover = false
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .graphicsLayer {
                val p = FastOutSlowInEasing.transform(predictiveBackProgress.coerceIn(0f, 1f))
                if (p > 0f) {
                    val s = 1f - (p * 0.11f)
                    scaleX = s; scaleY = s
                    translationX = p * 92f
                    alpha = 1f - (p * 0.22f)
                    shape = RoundedCornerShape((p * 28f).dp)
                    clip = true
                }
            }
    ) {
        val isTabletWidth = maxWidth >= 700.dp
        val screenAspect = (maxWidth.value / maxHeight.value.coerceAtLeast(1f)).coerceIn(0.3f, 4f)

        // LAYER 1: Ambient Glow + Video Surface + Gesture Catcher (underneath interactive subtitles!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier)
        ) {
            // Spatially accurate, edge-matched live Ambient Mode behind video (fills top/bottom strips seamlessly!)
            if (settings.ambientModeEnabled && settings.useTextureView && (ambientCurrBitmap != null || ambientPrevBitmap != null)) {
                val darkFade = ((ambientLuminance - 0.04f) / 0.16f).coerceIn(0f, 1f)
                val glowAlpha = (settings.ambientGlowIntensity.coerceIn(0.20f, 0.85f) * darkFade)
                val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.graphicsLayer {
                        scaleX = 1.28f
                        scaleY = 1.28f
                        renderEffect = AndroidRenderEffect.createBlurEffect(
                            56f, 56f, Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }
                } else {
                    Modifier.graphicsLayer {
                        scaleX = 1.28f
                        scaleY = 1.28f
                    }
                }

                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    ambientPrevBitmap?.takeIf { !it.isRecycled }?.let { prev ->
                        Image(
                            bitmap = prev.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            colorFilter = ambientSaturationFilter,
                            alpha = glowAlpha * (1f - ambientFadeAnim.value),
                            modifier = Modifier.fillMaxSize().then(blurModifier)
                        )
                    }
                    ambientCurrBitmap?.takeIf { !it.isRecycled }?.let { curr ->
                        Image(
                            bitmap = curr.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            colorFilter = ambientSaturationFilter,
                            alpha = glowAlpha * ambientFadeAnim.value,
                            modifier = Modifier.fillMaxSize().then(blurModifier)
                        )
                    }
                    // Softening darkening scrim so glow stays rich yet softer than the video
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = (1f - glowAlpha).coerceIn(0.28f, 0.90f)))
                    )
                }
            }

            // Real Video Surface (TRANSPARENT background/shutter + baked-in black bar mask when Ambient ON!)
            val activeBarCrop = if (settings.ambientModeEnabled && settings.useTextureView && ambientCropFractions.hasTopOrBottomBars) {
                ambientCropFractions
            } else null
            val videoAspectRatio = if (videoW > 0 && videoH > 0) (videoW.toFloat() / videoH.toFloat()).coerceIn(0.4f, 4f) else null
            val surfaceContainerModifier = when {
                aspectOption.customRatio != null -> Modifier.align(Alignment.Center).aspectRatio(aspectOption.customRatio!!).fillMaxSize()
                settings.ambientModeEnabled && videoAspectRatio != null && aspectOption == AspectRatioOption.FIT ->
                    Modifier.align(Alignment.Center).aspectRatio(
                        ratio = videoAspectRatio,
                        matchHeightConstraintsFirst = videoAspectRatio < screenAspect
                    )
                else -> Modifier.fillMaxSize()
            }
            val bakedBarClipShape = remember(activeBarCrop) {
                if (activeBarCrop == null) null
                else GenericShape { sz, _ ->
                    val l = (activeBarCrop.left * sz.width).coerceIn(0f, sz.width * 0.28f)
                    val t = (activeBarCrop.top * sz.height).coerceIn(0f, sz.height * 0.28f)
                    val r = (activeBarCrop.right * sz.width).coerceIn(sz.width * 0.72f, sz.width)
                    val b = (activeBarCrop.bottom * sz.height).coerceIn(sz.height * 0.72f, sz.height)
                    moveTo(l, t)
                    lineTo(r, t)
                    lineTo(r, b)
                    lineTo(l, b)
                    close()
                }
            }

            Box(modifier = surfaceContainerModifier, contentAlignment = Alignment.Center) {
                AndroidView(
                    factory = { ctx ->
                        val layoutId = if (settings.useTextureView) R.layout.mxvrx_player_view
                        else R.layout.mxvrx_player_surface_view
                        (LayoutInflater.from(ctx).inflate(layoutId, null, false) as PlayerView).apply {
                            setBackgroundColor(AndroidColor.TRANSPARENT)
                            setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                            player = livePlayer
                            this.resizeMode = aspectOption.resizeMode
                            playerViewRef = this
                        }
                    },
                    update = { view ->
                        view.setBackgroundColor(AndroidColor.TRANSPARENT)
                        view.setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                        if (view.player !== livePlayer) {
                            view.player = livePlayer
                        }
                        view.resizeMode = aspectOption.resizeMode
                        playerViewRef = view
                    },
                    modifier = if (settings.useTextureView) {
                        val colorFilterEffect = remember(filterPreset) {
                            if (filterPreset != VideoFilterPreset.NORMAL && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                AndroidRenderEffect.createColorFilterEffect(
                                    android.graphics.ColorMatrixColorFilter(buildVideoColorMatrix(filterPreset))
                                ).asComposeRenderEffect()
                            } else null
                        }
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = if (mirrored) -zoomScale else zoomScale
                                scaleY = if (flippedVertical) -zoomScale else zoomScale
                                translationX = panX
                                translationY = panY
                                alpha = filterPreset.brightness.coerceIn(0.75f, 1f)
                                if (colorFilterEffect != null) {
                                    renderEffect = colorFilterEffect
                                }
                                if (bakedBarClipShape != null) {
                                    shape = bakedBarClipShape
                                    clip = true
                                }
                            }
                    } else {
                        Modifier.fillMaxSize()
                    }
                )
            }

            // Fallback subtle overlay tint for pre-API 31 devices or SurfaceView mode
            if (filterPreset != VideoFilterPreset.NORMAL && (!settings.useTextureView || Build.VERSION.SDK_INT < Build.VERSION_CODES.S)) {
                val tint = when (filterPreset) {
                    VideoFilterPreset.CARTOON -> Color(0x14EC4899)
                    VideoFilterPreset.CINEMA -> Color(0x16FF9800)
                    VideoFilterPreset.VIVID -> Color(0x127C3AED)
                    VideoFilterPreset.WARM -> Color(0x1AFF8A00)
                    VideoFilterPreset.COOL -> Color(0x180EA5E9)
                    VideoFilterPreset.NIGHT -> Color(0x28F59E0B)
                    VideoFilterPreset.MONOCHROME -> Color(0x33000000)
                    else -> Color.Transparent
                }
                Box(Modifier.fillMaxSize().background(tint))
            }
        }

        // LAYER 2: Interactive Dual Subtitles (SIBLING ABOVE gesture layer -> consumes touches cleanly!)
        if (dualSubFrame.primary.isNotEmpty() || dualSubFrame.secondary.isNotEmpty()) {
            val interactiveSubMod = if (settings.interactiveSubtitles && !isLocked) {
                Modifier.pointerInput(density) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume() // Immediately shield subtitle touches from parent video gestures!
                        var currentSize = currentSettingsState.subtitleFontSizeSp
                        var currentMargin = currentSettingsState.subtitleBottomMarginDp.toFloat()
                        var gestureMode = 0 // 0=idle, 1=holdDrag, 2=pinch
                        val holdJob = scope.launch {
                            delay(200)
                            if (gestureMode == 0) {
                                gestureMode = 1
                                subAdjustHud = "Move Subtitle (${currentMargin.roundToInt()} dp)"
                            }
                        }
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                if (pressed.size >= 2) {
                                    holdJob.cancel()
                                    gestureMode = 2
                                    val zoom = event.calculateZoom()
                                    if (abs(zoom - 1f) > 0.008f) {
                                        currentSize = (currentSize * zoom).coerceIn(12f, 40f)
                                        onSettingsUpdate { it.copy(subtitleFontSizeSp = currentSize) }
                                        subAdjustHud = "Subtitle Size ${currentSize.roundToInt()} sp"
                                    }
                                    event.changes.forEach { it.consume() }
                                } else {
                                    val c = pressed.first()
                                    val dyDp = (c.position.y - c.previousPosition.y) / density
                                    if (gestureMode == 1 && abs(dyDp) > 0.15f) {
                                        currentMargin = (currentMargin - dyDp).coerceIn(8f, 220f)
                                        onSettingsUpdate { it.copy(subtitleBottomMarginDp = currentMargin.roundToInt()) }
                                        subAdjustHud = "Subtitle Position ${currentMargin.roundToInt()} dp"
                                    }
                                    c.consume()
                                }
                            }
                        } finally {
                            holdJob.cancel()
                            subAdjustHud = null
                        }
                    }
                }
            } else Modifier

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = animatedSubMarginDp, start = 24.dp, end = 24.dp)
                    .then(interactiveSubMod),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (dualSubFrame.avoidOverlap) 6.dp else 2.dp)
            ) {
                subAdjustHud?.let { label ->
                    Box(
                        modifier = Modifier
                            .padding(bottom = 6.dp)
                            .liquidGlassCapsule(0.80f)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(label, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (dualSubFrame.secondary.isNotEmpty()) {
                    SubtitlePill(
                        text = dualSubFrame.secondary.joinToString("\n"),
                        color = Color(settings.secondarySubtitleColorHex),
                        bgColor = Color(settings.subtitleBgColorHex),
                        fontSizeSp = (settings.subtitleFontSizeSp * 0.88f).coerceAtLeast(12f),
                        bgOpacity = settings.subtitleBgOpacity,
                        backgroundRemoved = settings.subtitleBackgroundRemoved,
                        fontStyle = settings.subtitleFontStyle,
                        customFontPath = settings.subtitleCustomFontPath,
                        outline = settings.subtitleOutlineEnabled
                    )
                }
                if (dualSubFrame.primary.isNotEmpty()) {
                    SubtitlePill(
                        text = dualSubFrame.primary.joinToString("\n"),
                        color = Color(settings.subtitleColorHex),
                        bgColor = Color(settings.subtitleBgColorHex),
                        fontSizeSp = settings.subtitleFontSizeSp,
                        bgOpacity = settings.subtitleBgOpacity,
                        backgroundRemoved = settings.subtitleBackgroundRemoved,
                        fontStyle = settings.subtitleFontStyle,
                        customFontPath = settings.subtitleCustomFontPath,
                        outline = settings.subtitleOutlineEnabled
                    )
                }
            }
        }

        // Skip Intro / Outro translucent floating pill (chapter/subtitle-aware)
        AnimatedVisibility(
            visible = (showSkipIntro || showSkipOutro) && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .systemBarsPadding()
                .padding(end = 20.dp, bottom = if (controlsVisible) 152.dp else 44.dp)
        ) {
            Surface(
                onClick = {
                    if (showSkipIntro && effectiveIntroRange != null) {
                        val target = effectiveIntroRange.second.coerceAtMost(durationMs)
                        runCatching { livePlayer.seekTo(target) }
                        positionMs = target
                        toastMsg = "Skipped intro → ${MediaRepository.formatDuration(target)}"
                    } else {
                        val curIdx = playlist.indexOfFirst { it.uri == video.uri }
                        if (curIdx >= 0 && curIdx + 1 < playlist.size) {
                            onSwitchVideo(playlist[curIdx + 1])
                        } else {
                            runCatching { livePlayer.seekTo(durationMs) }
                        }
                    }
                },
                shape = RoundedCornerShape(24.dp),
                color = glassBg,
                modifier = Modifier.border(1.dp, glassBorder, RoundedCornerShape(24.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (showSkipIntro) "Skip Intro" else "Skip Outro",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.SkipNext, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        if (isBuffering && errorMsg == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(48.dp),
                color = MaterialTheme.colorScheme.primary
            )
        }

        errorMsg?.let { err ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .liquidGlassOverlayPill(overlayOpacity.coerceAtLeast(0.55f), RoundedCornerShape(20.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Playback Error", style = MaterialTheme.typography.titleMedium, color = Color(0xFFFCA5A5))
                Spacer(Modifier.height(6.dp))
                Text(err, color = Color.White.copy(0.85f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        errorMsg = null; isBuffering = true
                        engine.switchDecoderLive(DecoderChoice.HW_PLUS)
                        activeReason = engine.activeReason
                    }) { Text("Try HW+") }
                    Surface(
                        onClick = {
                            errorMsg = null; isBuffering = true
                            engine.switchDecoderLive(DecoderChoice.SW)
                            activeReason = engine.activeReason
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            "Retry SW",
                            color = Color(0xFF140D24),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        // Compact Translucent Long-Press Fast-Forward Pill positioned cleanly at TOP CENTER
        AnimatedVisibility(
            visible = longPressSpeedActive,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .systemBarsPadding()
                .padding(top = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .liquidGlassOverlayPill(overlayOpacity.coerceIn(0.32f, 0.85f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.FastForward, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(
                    "${String.format("%.2f", speed)}×",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // Zoom percentage pill when pinching in/out (35%–400%)
        AnimatedVisibility(
            visible = zoomHudVisible,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .systemBarsPadding()
                .padding(top = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .liquidGlassOverlayPill(overlayOpacity.coerceIn(0.32f, 0.85f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    "Zoom ${(zoomScale * 100).roundToInt()}%",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // FULL-SCREEN Instant Cached Seek Preview overlay (falls back smoothly to live keyframe seek if uncached)
        AnimatedVisibility(
            visible = previewVisible,
            enter = fadeIn(tween(90)),
            exit = fadeOut(tween(130)),
            modifier = Modifier.fillMaxSize()
        ) {
            val diffSec = (previewPosMs - previewStartMs) / 1000L
            val sign = if (diffSec >= 0) "+" else ""
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (previewBitmap != null) Color.Black else Color.Black.copy(alpha = 0.25f))
            ) {
                previewBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Full-screen seek preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                // Sleek floating timestamp & delta pill above seekbar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .systemBarsPadding()
                        .padding(bottom = if (controlsVisible) 168.dp else 96.dp)
                        .liquidGlassOverlayPill(overlayOpacity.coerceIn(0.55f, 0.90f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            MediaRepository.formatDuration(previewPosMs),
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            "(${sign}${diffSec}s)",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (seekTotalSlots > 0) {
                        val pct = ((seekCachedCount * 100f) / seekTotalSlots).roundToInt().coerceIn(0, 100)
                        Text(
                            if (previewBitmap != null) "Cached preview • $pct% ready" else "Live keyframe seek • Caching $pct%",
                            color = Color.White.copy(0.68f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Double-tap seek pill
        AnimatedVisibility(
            visible = seekAccumMs != 0L,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (seekAccumMs < 0) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 42.dp)
        ) {
            Row(
                modifier = Modifier
                    .liquidGlassOverlayPill(overlayOpacity.coerceIn(0.3f, 0.9f))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (seekAccumMs < 0) Icons.Rounded.FastRewind else Icons.Rounded.FastForward,
                    null,
                    tint = Color.White
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "${if (seekAccumMs > 0) "+" else ""}${seekAccumMs / 1000L}s",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Translucent Gesture HUD (Volume / Brightness)
        hudText?.let { txt ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .liquidGlassOverlayPill(overlayOpacity.coerceIn(0.3f, 0.92f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (hudIcon) {
                        "volume" -> Icon(
                            Icons.AutoMirrored.Rounded.VolumeUp,
                            null,
                            tint = if (volumeBoostPercent > 100f) Color(0xFFFBBF24) else Color.White
                        )
                        "brightness" -> Icon(Icons.Rounded.BrightnessHigh, null, tint = Color.White)
                        else -> {}
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(txt, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                if (hudProgress >= 0f) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { hudProgress },
                        modifier = Modifier.width(150.dp).height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = if (hudIcon == "volume" && volumeBoostPercent > 100f) Color(0xFFFBBF24)
                            else MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(0.22f)
                    )
                }
            }
        }

        // Translucent Toast pill
        AnimatedVisibility(
            visible = toastMsg != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 80.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = glassBg,
                modifier = Modifier.border(1.dp, glassBorder, RoundedCornerShape(24.dp))
            ) {
                Text(
                    toastMsg.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // Stats HUD overlay
        if (statsVisible) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .systemBarsPadding()
                    .padding(start = 16.dp, top = 80.dp)
                    .liquidGlassOverlayPill(overlayOpacity.coerceIn(0.35f, 0.92f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("MXG Engine Stats", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Decoder: ${activeMode.label}${if (autoSwitched) " (auto)" else ""} • ${actualDecoderName.ifBlank { "init" }}", color = Color.White, fontSize = 11.sp)
                    Text("Res: ${videoW}×${videoH} • Drop: ${engine.droppedFrames()} • ${String.format("%.2f", speed)}× (P ${String.format("%.2f", pitch)}×)", color = Color.White, fontSize = 11.sp)
                    Text("Boost: ${volumeBoostPercent.toInt()}% • Ch: ${chapters.size} • Preview: $seekCachedCount/$seekTotalSlots", color = Color.White, fontSize = 11.sp)
                    Text("Zoom: ${(zoomScale * 100).roundToInt()}% • Thermal: ${(thermalAdvice.headroom * 100).toInt()}% • ${thermalAdvice.shaderBudget}", color = Color.White.copy(0.75f), fontSize = 10.sp)
                }
            }
        }

        if (isLocked) {
            Surface(
                onClick = { isLocked = false; controlsVisible = true },
                shape = CircleShape,
                color = glassBg,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .systemBarsPadding()
                    .padding(18.dp)
                    .border(1.dp, glassBorder, CircleShape)
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LockOpen, "Unlock", tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text("Unlock", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Liquid Glass 2.0 Split-Capsule Playback Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible && !isLocked,
            enter = fadeIn(tween(170)),
            exit = fadeOut(tween(170)),
            modifier = Modifier.fillMaxSize()
        ) {
            val activeChapter = remember(chapters, positionMs) {
                chapters.lastOrNull { it.startMs <= positionMs } ?: chapters.firstOrNull()
            }
            val sleepActive = sleepRemainingMin != null || sleepAtEndOfVideo
            val abActive = abA != null || abB != null
            val speedLabel = "${if (speed % 1f == 0f) speed.toInt() else String.format("%.2f", speed).trimEnd('0').trimEnd('.')}×"
            val dockScrollState = rememberScrollState()
            val dockVPad = when (settings.playerDockCompactness) {
                0 -> 6.dp
                2 -> 12.dp
                else -> 9.dp
            }
            val curIdx = playlist.indexOfFirst { it.uri == video.uri }
            val hasPrev = curIdx > 0
            val hasNext = curIdx >= 0 && curIdx + 1 < playlist.size

            Box(Modifier.fillMaxSize()) {
                // Soft vignette gradient only behind top & bottom chrome so video center stays crystal clear
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = (overlayOpacity * 0.62f).coerceIn(0f, 0.68f)), Color.Transparent)
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = (overlayOpacity * 0.72f).coerceIn(0f, 0.78f)))
                            )
                        )
                )

                // ================= TOP ROW: 2 SPLIT CAPSULES =================
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .systemBarsPadding()
                        .padding(horizontal = if (isTabletWidth) 20.dp else 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left Capsule: Back Arrow + clean single-line video title (tap -> inline Media Info popover)
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .padding(end = 10.dp)
                                .liquidGlassCapsule(opacity = overlayOpacity.coerceAtLeast(0.45f))
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    exitingExplicitly = true
                                    engine.saveCurrentProgress()
                                    onExit()
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(21.dp))
                            }
                            Text(
                                text = video.title,
                                color = Color.White,
                                fontSize = if (isTabletWidth) 15.5.sp else 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        showMediaInfoPopover = !showMediaInfoPopover
                                        showSpeedPopover = false
                                        showAspectPopover = false
                                    }
                                    .padding(start = 2.dp, end = 14.dp, top = 8.dp, bottom = 8.dp)
                            )
                        }

                        // Right Capsule: Live Chapter badge + Decoder + Audio + Subtitles + 3-dot Menu
                        Row(
                            modifier = Modifier
                                .liquidGlassCapsule(opacity = overlayOpacity.coerceAtLeast(0.45f))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (settings.showChaptersButton && activeChapter != null && chapters.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .clickable { showChaptersSheet = true }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (isTabletWidth) {
                                        Text(
                                            MediaRepository.formatDuration(positionMs),
                                            color = Color.White.copy(0.76f),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text("•", color = Color.White.copy(0.45f), fontSize = 11.sp)
                                    }
                                    Text(
                                        activeChapter.title.ifBlank { "Chapter" }.take(18),
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (settings.showDecoderPill) {
                                val decTint = if (autoSwitched) Color(0xFFFBBF24) else Color.White
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .liquidGlassActiveChip(autoSwitched, Color(0xFFFBBF24))
                                        .clickable { showDecoderSheet = true }
                                        .padding(horizontal = 9.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (autoSwitched) "${activeMode.label}*" else activeMode.label,
                                        color = decTint,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            IconButton(onClick = { showWatchPartySheet = true }, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    Icons.Rounded.Groups,
                                    "Watch Party",
                                    tint = if (watchPartyState.active) Color(0xFF34D399) else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { showAudioSheet = true }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Rounded.GraphicEq, "Audio Tracks & EQ", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { showSubSheet = true }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Rounded.ClosedCaption, "Subtitles", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { showMoreSheet = true }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Rounded.MoreVert, "More Tools", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    if (watchPartyState.active) {
                        Box(Modifier.fillMaxWidth()) {
                            WatchPartyStatusPill(
                                state = watchPartyState,
                                overlayOpacity = overlayOpacity,
                                onClick = { showWatchPartySheet = true },
                                modifier = Modifier.align(Alignment.CenterEnd)
                            )
                        }
                    }

                    // Inline Media Info Popover anchored directly beneath the Title capsule
                    AnimatedVisibility(visible = showMediaInfoPopover, enter = fadeIn(tween(120)), exit = fadeOut(tween(120))) {
                        InlineMediaInfoPopover(
                            title = video.title,
                            fileName = video.displayName,
                            resolution = if (videoW > 0 && videoH > 0) "${videoW}×${videoH}" else "Auto",
                            decoderLabel = "${activeMode.label}${if (autoSwitched) " (auto)" else ""}",
                            codecInfo = badges.joinToString(" • "),
                            sizeBytes = video.sizeBytes,
                            durationMs = durationMs,
                            chaptersCount = chapters.size,
                            overlayOpacity = overlayOpacity,
                            onOpenFolderList = { showFolderSheet = true },
                            onDismiss = { showMediaInfoPopover = false }
                        )
                    }
                }

                // ================= BOTTOM: SEEKBAR + 3 SPLIT CAPSULES =================
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .systemBarsPadding()
                        .padding(horizontal = if (isTabletWidth) 20.dp else 12.dp, vertical = dockVPad),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Anchored inline glass popovers (Speed/Pitch above left dock, Aspect above right capsule)
                    Box(Modifier.fillMaxWidth()) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showSpeedPopover,
                            enter = fadeIn(tween(120)),
                            exit = fadeOut(tween(120)),
                            modifier = Modifier.align(Alignment.BottomStart)
                        ) {
                            InlineSpeedPitchPopover(
                                speed = speed,
                                pitch = pitch,
                                overlayOpacity = overlayOpacity,
                                onSpeedChange = { s ->
                                    speed = s
                                    engine.setPlaybackSpeedAndPitch(speed, pitch)
                                    watchPartyManager.publishLocalAction(
                                        com.mxvrx.player.core.WatchPartyAction.SPEED,
                                        positionMs,
                                        isPlaying,
                                        s
                                    )
                                },
                                onPitchChange = { p ->
                                    pitch = p
                                    engine.setPlaybackSpeedAndPitch(speed, pitch)
                                    onSettingsUpdate { it.copy(defaultPitch = p) }
                                },
                                onDismiss = { showSpeedPopover = false }
                            )
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showAspectPopover,
                            enter = fadeIn(tween(120)),
                            exit = fadeOut(tween(120)),
                            modifier = Modifier.align(Alignment.BottomEnd)
                        ) {
                            InlineAspectPopover(
                                current = aspectOption,
                                currentZoom = zoomScale,
                                overlayOpacity = overlayOpacity,
                                onSelect = { opt ->
                                    aspectOption = opt
                                    zoomScale = 1f; panX = 0f; panY = 0f
                                    toastMsg = "Aspect: ${opt.label}"
                                },
                                onResetZoom = {
                                    zoomScale = 1f; panX = 0f; panY = 0f
                                    toastMsg = "Zoom reset to 100%"
                                },
                                onDismiss = { showAspectPopover = false }
                            )
                        }
                    }

                    // Middle Seekbar Row: Bold high-contrast timestamps flanking sleek seekbar
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            MediaRepository.formatDuration(positionMs),
                            color = Color.White,
                            fontSize = if (isTabletWidth) 14.5.sp else 13.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(
                                fontFeatureSettings = "tnum",
                                shadow = Shadow(Color.Black.copy(0.7f), Offset(0f, 1f), 4f)
                            )
                        )
                        MxgSeekbar(
                            valueMs = positionMs,
                            durationMs = durationMs,
                            style = settings.seekbarStyle,
                            isPlaying = isPlaying,
                            chapters = chapters,
                            abStartMs = abA,
                            abEndMs = abB,
                            activeColor = Color.White,
                            inactiveColor = Color.White.copy(0.32f),
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            onSeekStart = {
                                previewStartMs = positionMs
                                isScrubbing = true
                                engine.setFastSeek(true)
                                previewVisible = true
                            },
                            onSeekChange = { target ->
                                positionMs = target
                                previewPosMs = target
                                previewVisible = true
                            },
                            onSeekFinish = { target ->
                                isScrubbing = false
                                previewVisible = false
                                engine.setFastSeek(false)
                                positionMs = target
                                runCatching { livePlayer.seekTo(target) }
                                watchPartyManager.publishLocalAction(
                                    com.mxvrx.player.core.WatchPartyAction.SEEK,
                                    target,
                                    isPlaying,
                                    speed
                                )
                            }
                        )
                        Text(
                            MediaRepository.formatDuration(durationMs),
                            color = Color.White.copy(0.92f),
                            fontSize = if (isTabletWidth) 14.5.sp else 13.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(
                                fontFeatureSettings = "tnum",
                                shadow = Shadow(Color.Black.copy(0.7f), Offset(0f, 1f), 4f)
                            )
                        )
                    }

                    // Bottom Row: 3 Split Liquid Glass Capsules — Center Play/Pause STRICTLY centered!
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val centerEstWidth = if (settings.showPrevNextButtons) {
                            if (isTabletWidth) 150.dp else 132.dp
                        } else {
                            if (isTabletWidth) 62.dp else 56.dp
                        }
                        val sideMaxWidth = ((maxWidth - centerEstWidth) / 2f - 8.dp).coerceAtLeast(72.dp)

                        // CAPSULE 1 (LEFT): Utility Dock (constrained to left half, horizontally scrollable when narrow!)
                        val dockContent: @Composable () -> Unit = {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(dockScrollState)
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (settings.showLockButton) {
                                    DockIconButton(
                                        icon = Icons.Rounded.Lock,
                                        contentDescription = "Lock",
                                        active = false,
                                        onClick = { isLocked = true; controlsVisible = false }
                                    )
                                }
                                if (settings.showBgPlayShortcut) {
                                    DockIconButton(
                                        icon = Icons.Rounded.Headphones,
                                        contentDescription = "Background Play",
                                        active = settings.backgroundPlayback,
                                        onClick = {
                                            val next = !settings.backgroundPlayback
                                            onSettingsUpdate { it.copy(backgroundPlayback = next) }
                                            toastMsg = if (next) "Background Play ON" else "Background Play OFF"
                                        }
                                    )
                                }
                                if (settings.showRotateButton) {
                                    DockIconButton(
                                        icon = Icons.Rounded.ScreenRotation,
                                        contentDescription = "Rotate",
                                        active = orientationMode != OrientationMode.VIDEO,
                                        onClick = {
                                            val entries = OrientationMode.entries
                                            orientationMode = entries[(orientationMode.ordinal + 1) % entries.size]
                                            toastMsg = "Orientation: ${orientationMode.label}"
                                        }
                                    )
                                }
                                if (settings.showSpeedButton) {
                                    Box(
                                        modifier = Modifier
                                            .height(36.dp)
                                            .liquidGlassActiveChip(abs(speed - 1f) > 0.02f || abs(pitch - 1f) > 0.02f, Color.White)
                                            .clip(RoundedCornerShape(999.dp))
                                            .combinedClickable(
                                                onClick = {
                                                    showSpeedPopover = !showSpeedPopover
                                                    showAspectPopover = false
                                                    showMediaInfoPopover = false
                                                },
                                                onLongClick = { showSpeedSheet = true }
                                            )
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            speedLabel,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (settings.showRepeatShortcut) {
                                    DockIconButton(
                                        icon = Icons.Rounded.Repeat,
                                        contentDescription = "Repeat",
                                        active = settings.repeatMode != 0,
                                        onClick = {
                                            val next = (settings.repeatMode + 1) % 3
                                            engine.setRepeatMode(next)
                                            onSettingsUpdate { it.copy(repeatMode = next) }
                                            toastMsg = when (next) { 1 -> "Repeat: One"; 2 -> "Repeat: All"; else -> "Repeat: Off" }
                                        }
                                    )
                                }
                                // A-B Loop quick cycle: Set A -> Set B -> Clear
                                Box(
                                    modifier = Modifier
                                        .height(36.dp)
                                        .liquidGlassActiveChip(abActive, Color.White)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            when {
                                                abA == null -> {
                                                    val res = MxvRxNative.setAbLoopA(positionMs)
                                                    if (res >= 0) { abA = res; toastMsg = "A-B Loop: A set" }
                                                }
                                                abB == null -> {
                                                    val res = MxvRxNative.setAbLoopB(positionMs)
                                                    if (res >= 0) { abB = res; toastMsg = "A-B Loop: Active" }
                                                }
                                                else -> {
                                                    MxvRxNative.clearAbLoop()
                                                    abA = null; abB = null
                                                    toastMsg = "A-B Loop cleared"
                                                }
                                            }
                                        }
                                        .padding(horizontal = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        when {
                                            abA != null && abB == null -> "A→"
                                            abA != null && abB != null -> "A-B"
                                            else -> "AB"
                                        },
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (settings.showAmbientShortcut && settings.useTextureView) {
                                    DockIconButton(
                                        icon = Icons.Rounded.AutoAwesome,
                                        contentDescription = "Ambient Mode",
                                        active = settings.ambientModeEnabled,
                                        onClick = {
                                            val next = !settings.ambientModeEnabled
                                            onSettingsUpdate { it.copy(ambientModeEnabled = next) }
                                            toastMsg = if (next) "Ambient Glow ON" else "Ambient Glow OFF"
                                        }
                                    )
                                }
                                // Sleep Timer quick cycle: Off -> 15m -> 30m -> 60m -> End of video -> Off
                                DockIconButton(
                                    icon = Icons.Rounded.Bedtime,
                                    contentDescription = "Sleep Timer",
                                    active = sleepActive,
                                    onClick = {
                                        when {
                                            !sleepActive -> {
                                                sleepTargetEpochMs = System.currentTimeMillis() + 15 * 60_000L
                                                sleepRemainingMin = 15
                                                toastMsg = "Sleep Timer: 15 min"
                                            }
                                            sleepRemainingMin != null && sleepRemainingMin!! <= 20 -> {
                                                sleepTargetEpochMs = System.currentTimeMillis() + 30 * 60_000L
                                                sleepRemainingMin = 30
                                                toastMsg = "Sleep Timer: 30 min"
                                            }
                                            sleepRemainingMin != null && sleepRemainingMin!! <= 45 -> {
                                                sleepTargetEpochMs = System.currentTimeMillis() + 60 * 60_000L
                                                sleepRemainingMin = 60
                                                toastMsg = "Sleep Timer: 60 min"
                                            }
                                            !sleepAtEndOfVideo -> {
                                                sleepTargetEpochMs = null
                                                sleepRemainingMin = null
                                                sleepAtEndOfVideo = true
                                                toastMsg = "Sleep Timer: End of video"
                                            }
                                            else -> {
                                                sleepTargetEpochMs = null
                                                sleepRemainingMin = null
                                                sleepAtEndOfVideo = false
                                                toastMsg = "Sleep Timer: Off"
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .widthIn(max = sideMaxWidth)
                                .liquidGlassCapsule(opacity = overlayOpacity.coerceAtLeast(0.45f))
                        ) {
                            dockContent()
                            if (dockScrollState.canScrollForward) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(20.dp)
                                        .height(44.dp)
                                        .background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xCC141720))))
                                )
                            }
                            if (dockScrollState.canScrollBackward) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(20.dp)
                                        .height(44.dp)
                                        .background(Brush.horizontalGradient(listOf(Color(0xCC141720), Color.Transparent)))
                                )
                            }
                        }

                        // CAPSULE 2 (CENTER): Prev / Play-Pause STRICTLY centered!
                        Row(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .liquidGlassCapsule(opacity = overlayOpacity.coerceAtLeast(0.48f))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (settings.showPrevNextButtons) {
                                IconButton(
                                    onClick = { if (hasPrev) onSwitchVideo(playlist[curIdx - 1]) },
                                    enabled = hasPrev,
                                    modifier = Modifier.size(if (isTabletWidth) 42.dp else 36.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.SkipPrevious,
                                        "Previous",
                                        tint = if (hasPrev) Color.White else Color.White.copy(0.32f),
                                        modifier = Modifier.size(if (isTabletWidth) 26.dp else 22.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(if (isTabletWidth) 46.dp else 40.dp)
                                    .liquidGlassActiveChip(active = true, accent = Color.White, shape = CircleShape)
                                    .clickable {
                                        val willPlay = !livePlayer.isPlaying
                                        runCatching { if (willPlay) livePlayer.play() else livePlayer.pause() }
                                        watchPartyManager.publishLocalAction(
                                            if (willPlay) com.mxvrx.player.core.WatchPartyAction.PLAY else com.mxvrx.player.core.WatchPartyAction.PAUSE,
                                            positionMs,
                                            willPlay,
                                            speed
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    "Play/Pause",
                                    tint = Color.White,
                                    modifier = Modifier.size(if (isTabletWidth) 28.dp else 24.dp)
                                )
                            }
                            if (settings.showPrevNextButtons) {
                                IconButton(
                                    onClick = { if (hasNext) onSwitchVideo(playlist[curIdx + 1]) },
                                    enabled = hasNext,
                                    modifier = Modifier.size(if (isTabletWidth) 42.dp else 36.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.SkipNext,
                                        "Next",
                                        tint = if (hasNext) Color.White else Color.White.copy(0.32f),
                                        modifier = Modifier.size(if (isTabletWidth) 26.dp else 22.dp)
                                    )
                                }
                            }
                        }

                        // CAPSULE 3 (RIGHT): PiP + Aspect Ratio / Zoom
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .widthIn(max = sideMaxWidth)
                                .liquidGlassCapsule(opacity = overlayOpacity.coerceAtLeast(0.45f))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (settings.showPipButton && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                DockIconButton(
                                    icon = Icons.Rounded.PictureInPictureAlt,
                                    contentDescription = "PiP",
                                    active = false,
                                    onClick = {
                                        val params = PictureInPictureParams.Builder().apply {
                                            if (videoW > 0 && videoH > 0) {
                                                val ratio = (videoW.toFloat() / videoH.coerceAtLeast(1)).coerceIn(0.42f, 2.38f)
                                                setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
                                            }
                                        }.build()
                                        runCatching { activity?.enterPictureInPictureMode(params) }
                                    }
                                )
                            }
                            if (settings.showAspectButton) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .liquidGlassActiveChip(
                                            active = aspectOption != AspectRatioOption.FIT || abs(zoomScale - 1f) > 0.03f,
                                            accent = Color.White,
                                            shape = CircleShape
                                        )
                                        .clip(CircleShape)
                                        .combinedClickable(
                                            onClick = {
                                                showAspectPopover = !showAspectPopover
                                                showSpeedPopover = false
                                                showMediaInfoPopover = false
                                            },
                                            onLongClick = { showAspectSheet = true }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.AspectRatio, "Aspect Ratio", tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal Bottom Sheets
    if (showAspectSheet) {
        AspectRatioSheet(
            current = aspectOption,
            currentZoom = zoomScale,
            onSelect = { opt ->
                aspectOption = opt
                zoomScale = 1f; panX = 0f; panY = 0f
                toastMsg = "Aspect: ${opt.label}"
            },
            onResetZoom = {
                zoomScale = 1f; panX = 0f; panY = 0f
                toastMsg = "Zoom reset to 100%"
            },
            onDismiss = { showAspectSheet = false }
        )
    }
    if (showSpeedSheet) {
        SpeedPitchSheet(
            speed = speed,
            pitch = pitch,
            onSpeedChange = { s ->
                speed = s
                engine.setPlaybackSpeedAndPitch(speed, pitch)
                watchPartyManager.publishLocalAction(
                    com.mxvrx.player.core.WatchPartyAction.SPEED,
                    positionMs,
                    isPlaying,
                    speed
                )
            },
            onPitchChange = { p ->
                pitch = p
                engine.setPlaybackSpeedAndPitch(speed, pitch)
                onSettingsUpdate { it.copy(defaultPitch = p) }
            },
            onDismiss = { showSpeedSheet = false }
        )
    }
    if (showFolderSheet) {
        FolderContentsSheet(
            folderName = video.folderName,
            videos = playlist,
            currentUri = video.uri,
            onSelectVideo = onSwitchVideo,
            onDismiss = { showFolderSheet = false }
        )
    }
    if (showChaptersSheet) {
        ChaptersSheet(
            chapters = chapters,
            positionMs = positionMs,
            onJumpChapter = { target ->
                runCatching { livePlayer.seekTo(target) }
                positionMs = target
                watchPartyManager.publishLocalAction(
                    com.mxvrx.player.core.WatchPartyAction.SEEK,
                    target,
                    isPlaying,
                    speed
                )
            },
            onDismiss = { showChaptersSheet = false }
        )
    }
    if (showDecoderSheet) {
        DecoderSheet(
            activeMode = activeMode,
            reason = activeReason,
            droppedFrames = engine.droppedFrames(),
            onSelect = { mode ->
                errorMsg = null; isBuffering = true
                engine.switchDecoderLive(mode)
                activeReason = engine.activeReason
                toastMsg = "Switched to ${engine.activeMode.label}"
            },
            onDismiss = { showDecoderSheet = false }
        )
    }
    if (showAudioSheet) {
        AudioEqSheet(
            audioTracks = audioTracks,
            volumeBoostPercent = volumeBoostPercent,
            maxBoostPercent = settings.maxVolumeBoostPercent,
            eqPreset = eqPreset,
            eqBands = eqBands,
            nightMode = nightMode,
            audioBalance = audioBalance,
            pitch = pitch,
            audioDelayMs = audioDelayMs,
            onSelectAudioTrack = { engine.selectTrack(it) },
            onBoostChange = {
                volumeBoostPercent = it
                MxvRxNative.setVolumeBoostPercent(it)
                engine.updateDspBypass(eqPreset, nightMode, volumeBoostPercent, audioBalance, customEqActive)
            },
            onPresetSelect = { p ->
                eqPreset = p; customEqActive = false
                MxvRxNative.setEqPreset(p)
                engine.updateDspBypass(eqPreset, nightMode, volumeBoostPercent, audioBalance, customEqActive)
                onSettingsUpdate { it.copy(eqPreset = p) }
            },
            onBandChange = { idx, db ->
                eqBands[idx] = db; eqPreset = "custom"; customEqActive = true
                MxvRxNative.setEqBands(eqBands)
                engine.updateDspBypass(eqPreset, nightMode, volumeBoostPercent, audioBalance, customEqActive)
            },
            onNightModeChange = {
                nightMode = it
                MxvRxNative.setNightMode(it)
                engine.updateDspBypass(eqPreset, nightMode, volumeBoostPercent, audioBalance, customEqActive)
                onSettingsUpdate { s -> s.copy(nightMode = it) }
            },
            onBalanceChange = {
                audioBalance = it
                MxvRxNative.setAudioBalance(it)
                engine.updateDspBypass(eqPreset, nightMode, volumeBoostPercent, audioBalance, customEqActive)
            },
            onPitchChange = { p ->
                pitch = p
                engine.setPlaybackSpeedAndPitch(speed, pitch)
                onSettingsUpdate { it.copy(defaultPitch = p) }
            },
            onAudioDelayChange = { ms ->
                audioDelayMs = ms
                engine.setAudioDelayMs(ms)
                onSettingsUpdate { it.copy(defaultAudioDelayMs = ms) }
            },
            onDismiss = { showAudioSheet = false }
        )
    }
    if (showWatchPartySheet) {
        WatchPartyModalSheet(
            state = watchPartyState,
            onHostRoom = { nick, shared -> watchPartyManager.hostRoom(nick, shared) },
            onJoinRoom = { code, nick -> watchPartyManager.joinRoom(code, nick) },
            onToggleSharedControl = { watchPartyManager.setSharedControl(it) },
            onForceResync = { watchPartyManager.requestResync() },
            onLeaveRoom = { watchPartyManager.leaveRoom() },
            onMessage = { toastMsg = it },
            onDismiss = { showWatchPartySheet = false }
        )
    }
    if (showSubSheet) {
        SubtitleSheet(
            embeddedTracks = subTracks,
            primaryExternalName = primarySubName,
            secondaryExternalName = secondarySubName,
            primaryOffsetMs = primaryOffsetMs,
            secondaryOffsetMs = secondaryOffsetMs,
            fontSizeSp = settings.subtitleFontSizeSp,
            bgOpacity = settings.subtitleBgOpacity,
            bottomMarginDp = settings.subtitleBottomMarginDp,
            textColorHex = settings.subtitleColorHex,
            bgColorHex = settings.subtitleBgColorHex,
            fontStyle = settings.subtitleFontStyle,
            backgroundRemoved = settings.subtitleBackgroundRemoved,
            customFontPath = settings.subtitleCustomFontPath,
            outlineEnabled = settings.subtitleOutlineEnabled,
            onSelectEmbedded = { engine.selectTrack(it) },
            onDisableEmbedded = { engine.disableSubtitles() },
            onPickExternalPrimary = { primarySubPicker.launch(arrayOf("*/*")) },
            onPickExternalSecondary = { secondarySubPicker.launch(arrayOf("*/*")) },
            onOpenOnlineSearch = { showOnlineSubSheet = true },
            onClearExternalPrimary = {
                primarySubName = null
                MxvRxNative.clearSubtitle(true)
                dualSubFrame = MxvRxNative.queryDualSubtitles(positionMs)
            },
            onClearExternalSecondary = {
                secondarySubName = null
                MxvRxNative.clearSubtitle(false)
                dualSubFrame = MxvRxNative.queryDualSubtitles(positionMs)
            },
            onPrimaryOffsetChange = {
                primaryOffsetMs = it
                MxvRxNative.setSubtitleOffset(true, it)
            },
            onSecondaryOffsetChange = {
                secondaryOffsetMs = it
                MxvRxNative.setSubtitleOffset(false, it)
            },
            onFontSizeChange = { sp -> onSettingsUpdate { it.copy(subtitleFontSizeSp = sp) } },
            onBgOpacityChange = { op -> onSettingsUpdate { it.copy(subtitleBgOpacity = op) } },
            onBackgroundRemovedChange = { rm -> onSettingsUpdate { it.copy(subtitleBackgroundRemoved = rm) } },
            onBottomMarginChange = { dp -> onSettingsUpdate { it.copy(subtitleBottomMarginDp = dp) } },
            onTextColorChange = { hex -> onSettingsUpdate { it.copy(subtitleColorHex = hex) } },
            onBgColorChange = { hex -> onSettingsUpdate { it.copy(subtitleBgColorHex = hex) } },
            onFontStyleChange = { st -> onSettingsUpdate { it.copy(subtitleFontStyle = st) } },
            onPickCustomFont = { customFontPicker.launch(arrayOf("*/*")) },
            onOutlineChange = { en -> onSettingsUpdate { it.copy(subtitleOutlineEnabled = en) } },
            onDialogueSeek = { fwd ->
                val target = MxvRxNative.seekDialogueMs(positionMs, fwd)
                if (target >= 0L) runCatching { livePlayer.seekTo(target) }
            },
            onDismiss = { showSubSheet = false }
        )
    }
    if (showOnlineSubSheet) {
        OnlineSubtitleSearchSheet(
            videoFileName = video.displayName,
            videoFilePath = video.filePath,
            preferredLang = settings.subtitleDefaultLang,
            onLoadedSubtitle = { name, fmt, content ->
                val count = MxvRxNative.loadSubtitle(true, content, fmt)
                if (count > 0) {
                    primarySubName = name
                    val analysis = MxvRxNative.analyzeSubtitleStructure(durationMs)
                    engine.applySubtitleAnalysis(analysis)
                    dualSubFrame = MxvRxNative.queryDualSubtitles(positionMs)
                    toastMsg = "Loaded online subtitle ($count lines)"
                } else {
                    toastMsg = "Downloaded file had no readable subtitle cues"
                }
            },
            onDismiss = { showOnlineSubSheet = false }
        )
    }
    if (showMoreSheet) {
        val info = buildString {
            appendLine("File: ${video.displayName}")
            appendLine("Folder: ${video.folderName}")
            appendLine("Size: ${MediaRepository.formatSize(video.sizeBytes)} • Duration: ${MediaRepository.formatDuration(durationMs)}")
            appendLine("Resolution: ${videoW}×${videoH} • Decoder: ${activeMode.label}")
            appendLine("Speed: ${String.format("%.2f", speed)}× • Pitch: ${String.format("%.2f", pitch)}×")
            appendLine("Chapters: ${chapters.size} • Audio: FFmpeg bundled")
            append("MXG Rust Core: ${MxvRxNative.getEngineInfo().version} (${MxvRxNative.getEngineInfo().architecture})")
        }
        MoreToolsSheet(
            abLoopA = abA,
            abLoopB = abB,
            bookmarks = bookmarks,
            filterPreset = filterPreset,
            mirrored = mirrored,
            flippedVertical = flippedVertical,
            repeatMode = settings.repeatMode,
            autoPlayNext = settings.autoPlayNext,
            ambientMode = settings.ambientModeEnabled,
            backgroundPlay = settings.backgroundPlayback,
            statsVisible = statsVisible,
            sleepRemainingMin = sleepRemainingMin,
            sleepAtEndOfVideo = sleepAtEndOfVideo,
            canScreenshot = settings.useTextureView && settings.showScreenshotButton,
            infoText = info,
            onSetA = {
                val res = MxvRxNative.setAbLoopA(positionMs)
                if (res >= 0) abA = res
            },
            onSetB = {
                val res = MxvRxNative.setAbLoopB(positionMs)
                if (res >= 0) abB = res
            },
            onClearAb = {
                MxvRxNative.clearAbLoop()
                abA = null; abB = null
            },
            onAddBookmark = {
                val bm = MxvRxNative.addBookmark(video.uri.toString(), "Mark ${bookmarks.size + 1}", positionMs)
                if (bm != null) {
                    bookmarks = (bookmarks + bm).sortedBy { it.positionMs }
                    toastMsg = "Bookmarked at ${MediaRepository.formatDuration(bm.positionMs)}"
                } else {
                    engine.saveCurrentProgress()
                    MxvRxNative.addBookmark(video.uri.toString(), "Mark ${bookmarks.size + 1}", positionMs)?.let { created ->
                        bookmarks = (bookmarks + created).sortedBy { it.positionMs }
                        toastMsg = "Bookmarked at ${MediaRepository.formatDuration(created.positionMs)}"
                    }
                }
            },
            onSeekBookmark = { runCatching { livePlayer.seekTo(it) } },
            onFilterChange = { filterPreset = it },
            onToggleMirror = { mirrored = !mirrored },
            onToggleFlipVertical = { flippedVertical = !flippedVertical },
            onCycleRepeat = {
                val next = (settings.repeatMode + 1) % 3
                engine.setRepeatMode(next)
                onSettingsUpdate { it.copy(repeatMode = next) }
                toastMsg = when (next) { 1 -> "Repeat: One"; 2 -> "Repeat: All"; else -> "Repeat: Off" }
            },
            onToggleAutoNext = { onSettingsUpdate { it.copy(autoPlayNext = !it.autoPlayNext) } },
            onToggleAmbient = {
                val next = !settings.ambientModeEnabled
                onSettingsUpdate { it.copy(ambientModeEnabled = next) }
                toastMsg = if (next) "Ambient Glow ON" else "Ambient Glow OFF"
            },
            onToggleBackgroundPlay = {
                val next = !settings.backgroundPlayback
                onSettingsUpdate { it.copy(backgroundPlayback = next) }
                toastMsg = if (next) "Background Playback ON" else "Background Playback OFF"
            },
            onToggleStats = { statsVisible = !statsVisible },
            onScreenshot = {
                val saved = captureFrameScreenshot(context, playerViewRef, video.title, positionMs)
                toastMsg = if (saved) "Screenshot saved to Pictures/MXG" else "Could not capture frame"
            },
            onSetSleepMinutes = { mins ->
                sleepTargetEpochMs = mins?.let { System.currentTimeMillis() + it * 60_000L }
                sleepRemainingMin = mins
            },
            onSetSleepEndOfVideo = { enabled ->
                sleepAtEndOfVideo = enabled
                if (enabled) toastMsg = "Playback will stop at end of video"
            },
            onDismiss = { showMoreSheet = false }
        )
    }
}

@Composable
private fun DockIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .liquidGlassActiveChip(active = active, accent = Color.White, shape = CircleShape)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) Color.White else Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(19.dp)
        )
    }
}

private fun computeMeanLuminance(bitmap: Bitmap): Float {
    val w = bitmap.width
    val h = bitmap.height
    var sum = 0.0
    var count = 0
    for (y in 0 until h step 2) {
        for (x in 0 until w step 2) {
            val px = bitmap.getPixel(x, y)
            val r = AndroidColor.red(px) / 255.0
            val g = AndroidColor.green(px) / 255.0
            val b = AndroidColor.blue(px) / 255.0
            sum += (0.2126 * r + 0.7152 * g + 0.0722 * b)
            count++
        }
    }
    return if (count > 0) (sum / count).toFloat() else 0f
}

private fun boxBlurBitmap(src: Bitmap, radius: Int, passes: Int): Bitmap {
    if (radius <= 0 || passes <= 0) return src
    val w = src.width
    val h = src.height
    val pixels = IntArray(w * h)
    val temp = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)

    repeat(passes) {
        // Horizontal pass
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                var r = 0; var g = 0; var b = 0; var c = 0
                val x0 = (x - radius).coerceAtLeast(0)
                val x1 = (x + radius).coerceAtMost(w - 1)
                for (nx in x0..x1) {
                    val p = pixels[rowOff + nx]
                    r += (p ushr 16) and 0xFF
                    g += (p ushr 8) and 0xFF
                    b += p and 0xFF
                    c++
                }
                temp[rowOff + x] = (0xFF shl 24) or ((r / c) shl 16) or ((g / c) shl 8) or (b / c)
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            for (y in 0 until h) {
                var r = 0; var g = 0; var b = 0; var c = 0
                val y0 = (y - radius).coerceAtLeast(0)
                val y1 = (y + radius).coerceAtMost(h - 1)
                for (ny in y0..y1) {
                    val p = temp[ny * w + x]
                    r += (p ushr 16) and 0xFF
                    g += (p ushr 8) and 0xFF
                    b += p and 0xFF
                    c++
                }
                pixels[y * w + x] = (0xFF shl 24) or ((r / c) shl 16) or ((g / c) shl 8) or (b / c)
            }
        }
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}

private fun captureFrameScreenshot(
    context: Context,
    playerView: PlayerView?,
    title: String,
    posMs: Long
): Boolean {
    val tv = playerView?.videoSurfaceView as? TextureView ?: return false
    val bmp = tv.bitmap ?: return false
    return runCatching {
        val safeTitle = title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        val fileName = "MXG_${safeTitle}_${posMs / 1000}s.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MXG")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@runCatching false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bmp.recycle()
        true
    }.getOrDefault(false)
}

@Composable
private fun SubtitlePill(
    text: String,
    color: Color,
    bgColor: Color,
    fontSizeSp: Float,
    bgOpacity: Float,
    backgroundRemoved: Boolean,
    fontStyle: SubtitleFontStyle,
    customFontPath: String,
    outline: Boolean
) {
    val (family, weight) = remember(fontStyle, customFontPath) {
        SubtitleFontProvider.resolveComposeFont(fontStyle, customFontPath)
    }
    val style = TextStyle(
        color = color,
        fontSize = fontSizeSp.sp,
        fontFamily = family,
        fontWeight = weight,
        textAlign = TextAlign.Center,
        lineHeight = (fontSizeSp * 1.25f).sp,
        shadow = if (outline || backgroundRemoved) Shadow(color = Color.Black, offset = Offset(1.5f, 1.5f), blurRadius = 5f) else null
    )
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (backgroundRemoved) Color.Transparent else bgColor.copy(alpha = bgOpacity))
            .padding(horizontal = if (backgroundRemoved) 6.dp else 12.dp, vertical = if (backgroundRemoved) 2.dp else 4.dp)
    ) {
        Text(text = text, style = style)
    }
}

private fun buildVideoColorMatrix(preset: VideoFilterPreset): android.graphics.ColorMatrix {
    val sat = android.graphics.ColorMatrix().apply { setSaturation(preset.saturation) }
    val c = preset.contrast
    val t = 128f * (1f - c)
    val b = (preset.brightness - 1f) * 255f
    val tone = android.graphics.ColorMatrix(
        floatArrayOf(
            c * preset.rGain, 0f, 0f, 0f, t + b,
            0f, c * preset.gGain, 0f, 0f, t + b,
            0f, 0f, c * preset.bGain, 0f, t + b,
            0f, 0f, 0f, 1f, 0f
        )
    )
    tone.postConcat(sat)
    return tone
}
