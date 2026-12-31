package com.mxvrx.player.ui.player

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import com.mxvrx.player.core.AudioDelayProcessor
import com.mxvrx.player.core.ChapterLoader
import com.mxvrx.player.core.DecoderChoice
import com.mxvrx.player.core.FormatBadges
import com.mxvrx.player.core.LanguageMatcher
import com.mxvrx.player.core.MxvRxNative
import com.mxvrx.player.core.RustDspAudioProcessor
import com.mxvrx.player.core.SubtitleAnalysis
import com.mxvrx.player.core.ThermalAdvice
import com.mxvrx.player.core.TrackLabelFormatter
import com.mxvrx.player.core.VideoChapter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val selected: Boolean,
    val mimeType: String,
    val trackGroup: Tracks.Group
)

/**
 * Owns the live Media3 ExoPlayer instance + Rust HW/HW+/SW supervisor + FFmpeg audio renderer +
 * AudioDelayProcessor + Rust DSP AudioProcessor. Exposes [playerFlow] as a StateFlow so Compose/PlayerView ALWAYS
 * stays bound to the active ExoPlayer (fixing the stale released-player black screen bug!).
 */
@OptIn(UnstableApi::class)
class PlayerEngineHolder(
    private val context: Context,
    private val onFailover: (from: String, to: String, reason: String) -> Unit,
    private val onVideoSizeChanged: (width: Int, height: Int) -> Unit,
    private val onTracksChanged: (audio: List<TrackOption>, subs: List<TrackOption>) -> Unit,
    private val onEnded: () -> Unit,
    private val onError: (String) -> Unit
) {
    private val tag = "MXGEngine"
    private val dspBypassed = java.util.concurrent.atomic.AtomicBoolean(true)
    private val audioDelayMsRef = java.util.concurrent.atomic.AtomicLong(0L)
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    fun setAudioDelayMs(delayMs: Long) {
        audioDelayMsRef.set(delayMs.coerceIn(-3_000L, 3_000L))
    }

    val isDspBypassed: Boolean
        get() = dspBypassed.get()

    var activeMode: DecoderChoice = DecoderChoice.HW
        private set
    var activeUri: Uri? = null
        private set
    var activeTitle: String = ""
        private set
    var activeReason: String = "Zero-copy MediaCodec"
        private set
    private var activeMimeHint: String? = null

    private var released = false
    private var failoverAttempts = 0

    private var videoWidth = 0
    private var videoHeight = 0
    private var currentVideoMime = ""
    private var currentAudioMime = ""
    private var currentChannels = 2
    private var preferredAudioLang: String = ""
    private var preferredSubLang: String = ""
    private var appliedAudioPrefForVideo = false
    private var appliedSubPrefForVideo = false
    private var hwAccelEnabled: Boolean = true
    private var passthroughEnabled: Boolean = false
    private var currentSpeed: Float = 1f
    private var currentPitch: Float = 1f

    private var embeddedChapters: List<VideoChapter> = emptyList()
    private var sidecarChapters: List<VideoChapter> = emptyList()
    private var subtitleChapters: List<VideoChapter> = emptyList()

    private val _chaptersFlow = MutableStateFlow<List<VideoChapter>>(emptyList())
    val chaptersFlow: StateFlow<List<VideoChapter>> = _chaptersFlow.asStateFlow()

    private val _introRangeFlow = MutableStateFlow<Pair<Long, Long>?>(null)
    val introRangeFlow: StateFlow<Pair<Long, Long>?> = _introRangeFlow.asStateFlow()

    private val _outroStartMsFlow = MutableStateFlow<Long?>(null)
    val outroStartMsFlow: StateFlow<Long?> = _outroStartMsFlow.asStateFlow()

    private fun refreshMergedChapters() {
        val merged = when {
            embeddedChapters.isNotEmpty() -> embeddedChapters
            sidecarChapters.isNotEmpty() -> sidecarChapters
            subtitleChapters.isNotEmpty() -> subtitleChapters
            else -> emptyList()
        }
        _chaptersFlow.value = merged
        // Update intro/outro from embedded/sidecar chapters if available
        val introCh = merged.firstOrNull { it.kind == "intro" }
        if (introCh != null && _introRangeFlow.value == null) {
            val end = if (introCh.endMs > introCh.startMs) introCh.endMs else (introCh.startMs + 85_000L)
            _introRangeFlow.value = introCh.startMs to end
        }
        val outroCh = merged.firstOrNull { it.kind == "outro" }
        if (outroCh != null && _outroStartMsFlow.value == null) {
            _outroStartMsFlow.value = outroCh.startMs
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onVideoSizeChanged(size: VideoSize) {
            if (size.width > 0 && size.height > 0) {
                videoWidth = size.width
                videoHeight = size.height
                onVideoSizeChanged(size.width, size.height)
            }
        }

        override fun onMetadata(metadata: androidx.media3.common.Metadata) {
            val found = ChapterLoader.fromMedia3Metadata(metadata)
            if (found.isNotEmpty() && embeddedChapters.isEmpty()) {
                embeddedChapters = found
                refreshMergedChapters()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            data class PendingTrack(
                val gIdx: Int,
                val tIdx: Int,
                val lang: String,
                val selected: Boolean,
                val mime: String,
                val group: Tracks.Group,
                val meta: TrackLabelFormatter.RawTrackMeta
            )
            val pendingAudio = mutableListOf<PendingTrack>()
            val pendingSubs = mutableListOf<PendingTrack>()
            tracks.groups.forEachIndexed { gIdx, group ->
                val type = group.type
                if (type == C.TRACK_TYPE_VIDEO && group.isSelected && group.length > 0) {
                    val fmt = group.getTrackFormat(0)
                    currentVideoMime = fmt.sampleMimeType ?: ""
                }
                if (type == C.TRACK_TYPE_AUDIO) {
                    for (tIdx in 0 until group.length) {
                        val fmt = group.getTrackFormat(tIdx)
                        if (group.isTrackSelected(tIdx)) {
                            currentAudioMime = fmt.sampleMimeType ?: ""
                            currentChannels = fmt.channelCount.coerceAtLeast(1)
                        }
                        val lang = fmt.language ?: "und"
                        pendingAudio.add(
                            PendingTrack(
                                gIdx = gIdx,
                                tIdx = tIdx,
                                lang = lang,
                                selected = group.isTrackSelected(tIdx),
                                mime = fmt.sampleMimeType ?: "",
                                group = group,
                                meta = TrackLabelFormatter.RawTrackMeta(
                                    label = fmt.label,
                                    language = fmt.language,
                                    mimeType = fmt.sampleMimeType,
                                    channelCount = fmt.channelCount
                                )
                            )
                        )
                    }
                } else if (type == C.TRACK_TYPE_TEXT) {
                    for (tIdx in 0 until group.length) {
                        val fmt = group.getTrackFormat(tIdx)
                        val lang = fmt.language ?: "und"
                        pendingSubs.add(
                            PendingTrack(
                                gIdx = gIdx,
                                tIdx = tIdx,
                                lang = lang,
                                selected = group.isTrackSelected(tIdx),
                                mime = fmt.sampleMimeType ?: "",
                                group = group,
                                meta = TrackLabelFormatter.RawTrackMeta(
                                    label = fmt.label,
                                    language = fmt.language,
                                    mimeType = fmt.sampleMimeType
                                )
                            )
                        )
                    }
                }
            }

            val audioLabels = TrackLabelFormatter.formatAudioLabels(pendingAudio.map { it.meta })
            val audioOpts = pendingAudio.mapIndexed { i, p ->
                TrackOption(
                    groupIndex = p.gIdx,
                    trackIndex = p.tIdx,
                    label = audioLabels[i],
                    language = p.lang,
                    selected = p.selected,
                    mimeType = p.mime,
                    trackGroup = p.group
                )
            }.toMutableList()

            val subLabels = TrackLabelFormatter.formatSubtitleLabels(pendingSubs.map { it.meta })
            val subOpts = pendingSubs.mapIndexed { i, p ->
                TrackOption(
                    groupIndex = p.gIdx,
                    trackIndex = p.tIdx,
                    label = subLabels[i],
                    language = p.lang,
                    selected = p.selected,
                    mimeType = p.mime,
                    trackGroup = p.group
                )
            }.toMutableList()

            // Deterministic audio language priority: explicitly override when container DEFAULT picked wrong language (e.g. Hindi instead of English)
            if (!appliedAudioPrefForVideo && audioOpts.isNotEmpty() && preferredAudioLang.isNotBlank()) {
                val matchIdx = LanguageMatcher.findBestTrackIndex(
                    preferredAudioLang,
                    audioOpts.map { it.language to it.label }
                )
                if (matchIdx >= 0) {
                    appliedAudioPrefForVideo = true
                    val target = audioOpts[matchIdx]
                    if (!target.selected) {
                        Log.i(tag, "Applying preferred audio '$preferredAudioLang' -> ${target.label} (${target.language})")
                        selectTrack(target)
                        return
                    }
                } else {
                    appliedAudioPrefForVideo = true
                }
            }

            // Deterministic embedded subtitle language priority (only when user specified one)
            if (!appliedSubPrefForVideo && subOpts.isNotEmpty() && preferredSubLang.isNotBlank()) {
                val matchIdx = LanguageMatcher.findBestTrackIndex(
                    preferredSubLang,
                    subOpts.map { it.language to it.label }
                )
                appliedSubPrefForVideo = true
                if (matchIdx >= 0) {
                    val target = subOpts[matchIdx]
                    if (!target.selected) {
                        Log.i(tag, "Applying preferred subtitle '$preferredSubLang' -> ${target.label} (${target.language})")
                        selectTrack(target)
                        return
                    }
                }
            }

            onTracksChanged(audioOpts, subOpts)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                failoverAttempts = 0
            } else if (playbackState == Player.STATE_ENDED) {
                onEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (released) return
            Log.e(tag, "Playback error in ${activeMode.label}: ${error.errorCodeName}", error)
            val uri = activeUri ?: run {
                onError(error.message ?: "Playback error")
                return
            }
            if (failoverAttempts >= 3) {
                onError("${error.errorCodeName}: ${error.message ?: "Unable to play this file"}")
                return
            }
            val failover = MxvRxNative.reportDecoderError(
                uri = uri.toString(),
                mode = activeMode.id,
                reason = error.errorCodeName,
                fatal = true
            )
            if (failover != null) {
                val nextMode = DecoderChoice.fromId(failover.newMode)
                if (nextMode != activeMode) {
                    failoverAttempts++
                    val pos = runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                    val pp = runCatching { exoPlayer.playbackParameters }.getOrDefault(PlaybackParameters(currentSpeed, currentPitch))
                    switchDecoderLive(
                        newMode = nextMode,
                        resumePosMs = pos,
                        speed = pp.speed,
                        pitch = pp.pitch,
                        notifyFailoverFrom = activeMode.label
                    )
                    return
                }
            }
            onError("${error.errorCodeName}: ${error.message ?: "Unable to play this file"}")
        }
    }

    private val _autoSwitchedFlow = MutableStateFlow(false)
    val autoSwitchedFlow: StateFlow<Boolean> = _autoSwitchedFlow.asStateFlow()

    private val _actualDecoderNameFlow = MutableStateFlow("")
    val actualDecoderNameFlow: StateFlow<String> = _actualDecoderNameFlow.asStateFlow()

    private val _activeModeFlow = MutableStateFlow(activeMode)
    val activeModeFlow: StateFlow<DecoderChoice> = _activeModeFlow.asStateFlow()

    private val analyticsListener = object : androidx.media3.exoplayer.analytics.AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            _actualDecoderNameFlow.value = decoderName
            val lower = decoderName.lowercase(Locale.ROOT)
            val isSw = lower.startsWith("omx.google.") || lower.startsWith("c2.android.") ||
                lower.contains(".sw.") || lower.contains("ffmpeg")
            if (isSw && activeMode != DecoderChoice.SW) {
                Log.w(tag, "Media3 fell back internally to SW video decoder: $decoderName")
                activeMode = DecoderChoice.SW
                _activeModeFlow.value = DecoderChoice.SW
                _autoSwitchedFlow.value = true
                activeReason = "SW fallback ($decoderName)"
            }
        }
    }

    // MUST be initialized AFTER `playerListener` and `analyticsListener` so neither is ever null!
    private val _playerFlow = MutableStateFlow(buildPlayerSafe(DecoderChoice.HW))
    val playerFlow: StateFlow<ExoPlayer> = _playerFlow.asStateFlow()

    val exoPlayer: ExoPlayer
        get() = _playerFlow.value

    fun setEmbeddedChapters(chapters: List<VideoChapter>) {
        embeddedChapters = chapters
        refreshMergedChapters()
    }

    fun setSidecarChapters(chapters: List<VideoChapter>) {
        sidecarChapters = chapters
        refreshMergedChapters()
    }

    fun applySubtitleAnalysis(analysis: SubtitleAnalysis) {
        if (analysis.introStartMs != null && analysis.introEndMs != null && analysis.introEndMs > analysis.introStartMs) {
            _introRangeFlow.value = analysis.introStartMs to analysis.introEndMs
        }
        if (analysis.outroStartMs != null) {
            _outroStartMsFlow.value = analysis.outroStartMs
        }
        subtitleChapters = ChapterLoader.fromSubtitleAnalysis(analysis)
        refreshMergedChapters()
    }

    fun setChapters(chapters: List<VideoChapter>) {
        embeddedChapters = chapters
        refreshMergedChapters()
    }

    fun setPlaybackSpeedAndPitch(speed: Float, pitch: Float) {
        val s = speed.coerceIn(0.25f, 4.0f)
        val p = pitch.coerceIn(0.50f, 2.00f)
        currentSpeed = s
        currentPitch = p
        runCatching {
            exoPlayer.playbackParameters = PlaybackParameters(s, p)
        }
    }

    fun setFastSeek(fast: Boolean) {
        runCatching {
            exoPlayer.setSeekParameters(if (fast) SeekParameters.CLOSEST_SYNC else SeekParameters.EXACT)
        }
    }

    fun applyTrackPreferences(audioLang: String, subLang: String, hwAccel: Boolean, passthrough: Boolean) {
        preferredAudioLang = audioLang.trim()
        preferredSubLang = subLang.trim()
        hwAccelEnabled = hwAccel
        passthroughEnabled = passthrough
        runCatching {
            val builder = exoPlayer.trackSelectionParameters.buildUpon()
            val canonAudio = LanguageMatcher.canonicalize(preferredAudioLang)
            if (!canonAudio.isNullOrBlank()) {
                builder.setPreferredAudioLanguages(canonAudio, preferredAudioLang.lowercase(Locale.ROOT))
            }
            val canonSub = LanguageMatcher.canonicalize(preferredSubLang)
            if (!canonSub.isNullOrBlank()) {
                builder.setPreferredTextLanguages(canonSub, preferredSubLang.lowercase(Locale.ROOT))
            }
            exoPlayer.trackSelectionParameters = builder.build()
        }
    }

    fun updateDspBypass(
        eqPreset: String,
        nightMode: Boolean,
        boostPercent: Float,
        balance: Float,
        customEqActive: Boolean = false
    ) {
        val neutral = !customEqActive &&
            eqPreset == "flat" &&
            !nightMode &&
            kotlin.math.abs(boostPercent - 100f) < 1f &&
            kotlin.math.abs(balance) < 0.02f
        dspBypassed.set(neutral || !MxvRxNative.isLoaded)
    }

    private fun isCodecHardware(info: MediaCodecInfo): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return info.hardwareAccelerated && !isSoftwareCodec(info)
        }
        return !isSoftwareCodec(info)
    }

    private fun buildSelectorForMode(mode: DecoderChoice): MediaCodecSelector =
        MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
            val all = runCatching {
                MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
            }.getOrDefault(emptyList())
            val effectiveMode = if (!hwAccelEnabled && mode == DecoderChoice.HW) DecoderChoice.SW else mode
            when (effectiveMode) {
                DecoderChoice.HW -> {
                    // Prioritize truly hardware-accelerated decoders (fixes flaky HEVC/x265 vendor ordering)
                    // while keeping SW decoders available as last resort in the list.
                    all.sortedWith(
                        compareBy<MediaCodecInfo> { if (isCodecHardware(it)) 0 else 1 }
                            .thenBy { if (isSoftwareCodec(it)) 1 else 0 }
                    )
                }
                DecoderChoice.HW_PLUS -> {
                    if (mimeType.startsWith("audio/")) {
                        all.sortedBy { if (isSoftwareCodec(it)) 0 else 1 }
                    } else {
                        all.sortedWith(
                            compareBy<MediaCodecInfo> { if (isCodecHardware(it)) 0 else 1 }
                                .thenBy { if (isSoftwareCodec(it)) 1 else 0 }
                        )
                    }
                }
                DecoderChoice.SW -> all.sortedBy { if (isSoftwareCodec(it)) 0 else 1 }
                DecoderChoice.AUTO -> all
            }
        }

    private fun isSoftwareCodec(info: MediaCodecInfo): Boolean {
        val name = info.name.lowercase(Locale.ROOT)
        return name.startsWith("omx.google.") ||
            name.startsWith("c2.android.") ||
            name.contains(".sw.") ||
            name.contains("ffmpeg")
    }

    private fun buildPlayerSafe(mode: DecoderChoice): ExoPlayer =
        runCatching { buildPlayer(mode) }.getOrElse { err ->
            Log.e(tag, "Custom ExoPlayer build failed in ${mode.label}, falling back to stock ExoPlayer", err)
            activeReason = "Stock fallback (${err.javaClass.simpleName})"
            ExoPlayer.Builder(context).build().apply {
                setHandleAudioBecomingNoisy(true)
                addListener(playerListener)
                runCatching { addAnalyticsListener(analyticsListener) }
            }
        }

    private fun buildPlayer(mode: DecoderChoice): ExoPlayer {
        val selector = buildSelectorForMode(mode)
        val perPlayerDelayProcessor = AudioDelayProcessor(delayMsRef = audioDelayMsRef)
        val perPlayerProcessor = RustDspAudioProcessor(bypassFlag = dspBypassed)
        // CRITICAL FIX: HW previously used EXTENSION_RENDERER_MODE_OFF which disabled FFmpeg audio,
        // causing almost all MKV/HEVC files with AC3/EAC3/DTS/TrueHD/Opus audio to fail on HW!
        // With EXTENSION_RENDERER_MODE_ON, MediaCodec handles supported HW video & audio first,
        // and FFmpeg seamlessly steps in ONLY for unsupported audio formats.
        val extensionMode = when (mode) {
            DecoderChoice.HW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            DecoderChoice.HW_PLUS -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            DecoderChoice.SW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            DecoderChoice.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        }

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                // Force Media3 SonicAudioProcessor instead of platform AudioTrack.setPlaybackParams
                // so 2x+ playback preserves natural pitch with zero distortion and manual pitch works cleanly!
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf<AudioProcessor>(perPlayerDelayProcessor, perPlayerProcessor))
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(false)
                    .build()
            }
        }.apply {
            setExtensionRendererMode(extensionMode)
            setEnableDecoderFallback(true)
            setMediaCodecSelector(selector)
        }

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 12_000,
                /* maxBufferMs = */ 60_000,
                /* bufferForPlaybackMs = */ 800,
                /* bufferForPlaybackAfterRebufferMs = */ 2_000
            )
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context, extractorsFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekParameters(SeekParameters.EXACT)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build().apply {
                setHandleAudioBecomingNoisy(true)
                addListener(playerListener)
                runCatching { addAnalyticsListener(analyticsListener) }
            }
    }

    private fun buildMediaItem(uri: Uri, mimeHint: String?): MediaItem {
        val builder = MediaItem.Builder().setUri(uri)
        val specific = mimeHint?.takeIf {
            it.isNotBlank() && it != "video/*" && it != "*/*" && !it.endsWith("/*")
        }
        if (specific != null) {
            builder.setMimeType(specific)
        }
        return builder.build()
    }

    fun openMedia(
        uri: Uri,
        title: String,
        mimeHint: String? = null,
        preferredMode: DecoderChoice,
        resumePositionMs: Long,
        autoFailover: Boolean,
        repeatMode: Int = 0,
        initialPitch: Float = 1f
    ) {
        if (released) return
        // Reset per-video state so old codec/chapter/track state never leaks into the next video.
        activeUri = uri
        activeTitle = title
        activeMimeHint = mimeHint
        videoWidth = 0
        videoHeight = 0
        currentVideoMime = ""
        currentAudioMime = ""
        currentChannels = 2
        failoverAttempts = 0
        appliedAudioPrefForVideo = false
        appliedSubPrefForVideo = false
        embeddedChapters = emptyList()
        sidecarChapters = emptyList()
        subtitleChapters = emptyList()
        _chaptersFlow.value = emptyList()
        _introRangeFlow.value = null
        _outroStartMsFlow.value = null
        _autoSwitchedFlow.value = false
        _actualDecoderNameFlow.value = ""
        currentPitch = initialPitch.coerceIn(0.50f, 2.00f)
        currentSpeed = 1f

        MxvRxNative.setPreferredDecoder(preferredMode.id, autoFailover)

        val lowerName = title.lowercase(Locale.ROOT)
        val ext = title.substringAfterLast('.', uri.lastPathSegment?.substringAfterLast('.') ?: "mp4")
        val guessedVcodec = when {
            "x265" in lowerName || "hevc" in lowerName || "h265" in lowerName || "h.265" in lowerName -> "hevc"
            "av1" in lowerName -> "av1"
            "vp9" in lowerName -> "vp9"
            "x264" in lowerName || "h264" in lowerName || "h.264" in lowerName || "avc" in lowerName -> "h264"
            else -> ""
        }
        val guessedAcodec = when {
            "truehd" in lowerName -> "truehd"
            "dts" in lowerName -> "dts"
            "eac3" in lowerName || "ddp" in lowerName || "ec-3" in lowerName -> "eac3"
            "ac3" in lowerName || "dd5" in lowerName -> "ac3"
            "opus" in lowerName -> "opus"
            "flac" in lowerName -> "flac"
            else -> ""
        }
        val guessedBitDepth = if ("10bit" in lowerName || "10-bit" in lowerName || "hi10p" in lowerName || "main10" in lowerName || "hdr" in lowerName) 10 else 8
        val decision = MxvRxNative.selectDecoder(
            uri = uri.toString(),
            container = ext,
            videoCodec = guessedVcodec,
            audioCodec = guessedAcodec,
            width = 0,
            height = 0,
            bitDepth = guessedBitDepth
        )
        val targetMode = if (preferredMode == DecoderChoice.AUTO) {
            DecoderChoice.fromId(decision.activeMode)
        } else {
            preferredMode
        }
        activeReason = decision.reason

        if (targetMode != activeMode) {
            rebuildPlayer(targetMode)
        } else {
            _activeModeFlow.value = targetMode
        }
        val p = exoPlayer
        runCatching {
            p.repeatMode = when (repeatMode) {
                1 -> Player.REPEAT_MODE_ONE
                2 -> Player.REPEAT_MODE_ALL
                else -> Player.REPEAT_MODE_OFF
            }
            p.playbackParameters = PlaybackParameters(currentSpeed, currentPitch)
            val tb = p.trackSelectionParameters.buildUpon().clearOverrides()
            val canonAudio = LanguageMatcher.canonicalize(preferredAudioLang)
            if (!canonAudio.isNullOrBlank()) {
                tb.setPreferredAudioLanguages(canonAudio, preferredAudioLang.lowercase(Locale.ROOT))
            }
            val canonSub = LanguageMatcher.canonicalize(preferredSubLang)
            if (!canonSub.isNullOrBlank()) {
                tb.setPreferredTextLanguages(canonSub, preferredSubLang.lowercase(Locale.ROOT))
            }
            p.trackSelectionParameters = tb.build()
            p.setMediaItem(buildMediaItem(uri, mimeHint), resumePositionMs.coerceAtLeast(0L))
            p.prepare()
            p.playWhenReady = true
            Log.i(tag, "Opened $title in ${activeMode.label} (v=$guessedVcodec, a=$guessedAcodec, ${guessedBitDepth}b, resume=${resumePositionMs}ms)")
        }.onFailure { err ->
            Log.e(tag, "Failed to prepare media $title", err)
            onError("${err.javaClass.simpleName}: ${err.message ?: "Unable to open media"}")
        }
    }

    fun switchDecoderLive(
        newMode: DecoderChoice,
        resumePosMs: Long = runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L),
        speed: Float = runCatching { exoPlayer.playbackParameters.speed }.getOrDefault(currentSpeed),
        pitch: Float = runCatching { exoPlayer.playbackParameters.pitch }.getOrDefault(currentPitch),
        notifyFailoverFrom: String? = null
    ) {
        if (released) return
        val uri = activeUri ?: return
        val wasPlaying = runCatching { exoPlayer.playWhenReady }.getOrDefault(true)
        val curRepeat = runCatching { exoPlayer.repeatMode }.getOrDefault(Player.REPEAT_MODE_OFF)
        val target = if (newMode == DecoderChoice.AUTO) {
            val d = MxvRxNative.selectDecoder(
                uri.toString(),
                activeTitle.substringAfterLast('.', ""),
                currentVideoMime,
                currentAudioMime,
                videoWidth,
                videoHeight
            )
            DecoderChoice.fromId(d.activeMode)
        } else {
            MxvRxNative.forceDecoderSwitch(uri.toString(), newMode.id)
            newMode
        }

        val oldLabel = activeMode.label
        appliedAudioPrefForVideo = false
        appliedSubPrefForVideo = false
        _autoSwitchedFlow.value = (notifyFailoverFrom != null)
        rebuildPlayer(target)
        activeReason = if (notifyFailoverFrom != null) {
            "Auto-switched from $notifyFailoverFrom after codec error"
        } else {
            "Active mode: ${target.label}"
        }
        val p = exoPlayer
        runCatching {
            p.repeatMode = curRepeat
            p.setMediaItem(buildMediaItem(uri, activeMimeHint), resumePosMs.coerceAtLeast(0L))
            p.playbackParameters = PlaybackParameters(speed.coerceIn(0.25f, 4f), pitch.coerceIn(0.5f, 2f))
            p.prepare()
            p.playWhenReady = wasPlaying
        }.onFailure { err ->
            Log.e(tag, "Failed switching decoder to ${target.label}", err)
            onError("${err.javaClass.simpleName}: ${err.message ?: "Decoder switch failed"}")
        }

        if (notifyFailoverFrom != null) {
            onFailover(oldLabel, target.label, activeReason)
        }
    }

    private fun rebuildPlayer(newMode: DecoderChoice) {
        val old = _playerFlow.value
        val next = buildPlayerSafe(newMode)
        // Swap observable reference FIRST so Compose/PlayerView immediately moves off `old`.
        activeMode = newMode
        _activeModeFlow.value = newMode
        _playerFlow.value = next
        // Then safely stop & release the previous player.
        runCatching {
            old.removeListener(playerListener)
            old.removeAnalyticsListener(analyticsListener)
            old.stop()
            old.release()
        }
    }

    fun setRepeatMode(repeatMode: Int) {
        exoPlayer.repeatMode = when (repeatMode) {
            1 -> Player.REPEAT_MODE_ONE
            2 -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun selectTrack(option: TrackOption) {
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(TrackSelectionOverride(option.trackGroup.mediaTrackGroup, option.trackIndex))
            .setTrackTypeDisabled(option.trackGroup.type, false)
            .build()
    }

    fun disableSubtitles() {
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    fun currentFormatBadges(): FormatBadges = MxvRxNative.detectFormatBadges(
        filename = activeTitle,
        width = videoWidth,
        height = videoHeight,
        vcodecHint = currentVideoMime,
        acodecHint = currentAudioMime,
        channelsHint = currentChannels
    )

    fun evaluateThermal(controlsVisible: Boolean): ThermalAdvice {
        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { powerManager?.getThermalHeadroom(10) ?: 1f }
                .getOrDefault(1f)
                .takeIf { it.isFinite() && it >= 0f } ?: 1f
        } else 1f
        val counters = exoPlayer.videoDecoderCounters
        val dropped = counters?.droppedBufferCount?.toLong() ?: 0L
        val rendered = counters?.renderedOutputBufferCount?.toLong() ?: 1L
        val remaining = (1.1f - headroom).coerceIn(0f, 1f)
        return MxvRxNative.evaluateThermal(remaining, dropped, rendered, controlsVisible)
    }

    fun droppedFrames(): Int = exoPlayer.videoDecoderCounters?.droppedBufferCount ?: 0

    fun saveCurrentProgress() {
        if (released) return
        val uri = activeUri ?: return
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        if (dur > 0 && pos > 1000) {
            MxvRxNative.saveProgress(uri.toString(), activeTitle, pos, dur)
        }
    }

    fun release() {
        if (released) return
        saveCurrentProgress()
        released = true
        val p = _playerFlow.value
        p.removeListener(playerListener)
        runCatching { p.removeAnalyticsListener(analyticsListener) }
        p.release()
    }
}
