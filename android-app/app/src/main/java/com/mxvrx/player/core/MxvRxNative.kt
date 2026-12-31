package com.mxvrx.player.core

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

data class EngineInfo(
    val name: String = "mxvrx_core",
    val version: String = "0.1.0",
    val architecture: String = "unknown",
    val ffmpegEnabled: Boolean = false,
    val eqBands: Int = 10,
    val maxBoostPercent: Int = 200,
    val nativeLoaded: Boolean = false
)

data class DecoderDecision(
    val activeMode: String,
    val requestedMode: String,
    val useCustomDemuxer: Boolean,
    val preferSoftwareAudio: Boolean,
    val preferSoftwareVideo: Boolean,
    val reason: String
)

data class FailoverEvent(
    val previousMode: String,
    val newMode: String,
    val errorCount: Int,
    val reason: String
)

data class DualSubtitleFrame(
    val primary: List<String> = emptyList(),
    val secondary: List<String> = emptyList(),
    val avoidOverlap: Boolean = false
)

data class AutoSubtitleChapter(
    val title: String,
    val startMs: Long,
    val endMs: Long,
    val kind: String
)

data class SubtitleAnalysis(
    val introStartMs: Long? = null,
    val introEndMs: Long? = null,
    val outroStartMs: Long? = null,
    val chapters: List<AutoSubtitleChapter> = emptyList()
)

data class ThermalAdvice(
    val headroom: Float = 1f,
    val dropRatio: Float = 0f,
    val shaderBudget: String = "full",
    val pollIntervalMs: Long = 160L,
    val recommendDisableFilters: Boolean = false,
    val note: String = ""
)

data class FormatBadges(
    val container: String? = null,
    val resolution: String? = null,
    val videoCodec: String? = null,
    val hdr: String? = null,
    val bitDepth: String? = null,
    val audioCodec: String? = null,
    val channels: String? = null,
    val source: String? = null
) {
    fun asOrderedList(): List<String> = listOfNotNull(
        source, container, resolution, videoCodec, hdr, bitDepth, audioCodec, channels
    ).distinct()
}

data class BookmarkEntry(
    val id: String,
    val label: String,
    val positionMs: Long
)

data class VideoHistoryEntry(
    val uri: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastPlayedEpochMs: Long,
    val bookmarks: List<BookmarkEntry> = emptyList()
)

data class PlaylistEntry(
    val title: String,
    val uri: String,
    val durationSec: Long?,
    val logoUrl: String?,
    val groupTitle: String?
)

/**
 * Thread-safe, crash-safe JNI gateway into the compiled Rust `libmxvrx_core.so` engine.
 */
object MxvRxNative {
    private const val TAG = "MxvRxNative"
    val isLoaded: Boolean

    init {
        isLoaded = try {
            System.loadLibrary("mxvrx_core")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to load libmxvrx_core.so", t)
            false
        }
    }

    private external fun nativeInit(historyFilePath: String): Boolean
    private external fun nativeGetEngineInfoJson(): String
    private external fun nativeSetPreferredDecoder(mode: String, autoFailover: Boolean)
    private external fun nativeSelectDecoderJson(probeJson: String): String
    private external fun nativeReportDecoderErrorJson(
        uri: String,
        mode: String,
        reason: String,
        fatal: Boolean
    ): String
    private external fun nativeForceDecoderSwitch(uri: String, mode: String): String
    private external fun nativeLoadSubtitle(isPrimary: Boolean, content: String, formatHint: String): Int
    private external fun nativeClearSubtitle(isPrimary: Boolean)
    private external fun nativeSetSubtitleOffset(isPrimary: Boolean, offsetMs: Long)
    private external fun nativeQueryDualSubtitlesJson(positionMs: Long): String
    private external fun nativeSeekDialogueMs(positionMs: Long, forward: Boolean): Long
    private external fun nativeAnalyzeSubtitleStructureJson(durationMs: Long): String
    private external fun nativeConfigureAudioDsp(sampleRate: Int, channels: Int)
    private external fun nativeSetVolumeBoostPercent(percent: Float)
    private external fun nativeSetEqPreset(presetName: String)
    private external fun nativeSetEqBands(bands: FloatArray)
    private external fun nativeSetNightMode(enabled: Boolean)
    private external fun nativeSetAudioBalance(balance: Float)
    private external fun nativeProcessPcm16(pcm: ShortArray, length: Int)
    private external fun nativeEvaluateThermalJson(
        headroom: Float,
        droppedFrames: Long,
        renderedFrames: Long,
        controlsVisible: Boolean
    ): String
    private external fun nativeDetectFormatBadgesJson(
        filename: String,
        containerHint: String,
        width: Int,
        height: Int,
        vcodecHint: String,
        acodecHint: String,
        channelsHint: Int
    ): String
    private external fun nativeParseEpisodeJson(filename: String): String
    private external fun nativeParseM3uJson(content: String): String
    private external fun nativeSaveProgress(
        uri: String,
        title: String,
        positionMs: Long,
        durationMs: Long,
        nowEpochMs: Long
    )
    private external fun nativeAddBookmarkJson(uri: String, label: String, positionMs: Long): String
    private external fun nativeGetRecentHistoryJson(limit: Int): String
    private external fun nativeGetVideoStateJson(uri: String): String
    private external fun nativeAbLoopAction(action: Int, posMs: Long): Long

    fun init(historyFilePath: String): Boolean = if (isLoaded) {
        runCatching { nativeInit(historyFilePath) }.getOrDefault(false)
    } else false

    fun getEngineInfo(): EngineInfo {
        if (!isLoaded) return EngineInfo(nativeLoaded = false)
        return runCatching {
            val o = JSONObject(nativeGetEngineInfoJson())
            EngineInfo(
                name = o.optString("name", "mxvrx_core"),
                version = o.optString("version", "0.1.0"),
                architecture = o.optString("architecture", "arm64"),
                ffmpegEnabled = o.optBoolean("ffmpeg_feature_enabled", false),
                eqBands = o.optInt("eq_bands", 10),
                maxBoostPercent = o.optInt("max_volume_boost_percent", 200),
                nativeLoaded = true
            )
        }.getOrDefault(EngineInfo(nativeLoaded = true))
    }

    fun setPreferredDecoder(mode: String, autoFailover: Boolean) {
        if (isLoaded) runCatching { nativeSetPreferredDecoder(mode, autoFailover) }
    }

    fun selectDecoder(
        uri: String,
        container: String,
        videoCodec: String,
        audioCodec: String,
        width: Int,
        height: Int,
        bitDepth: Int = 8,
        fps: Float = 24f,
        hasAssSubtitles: Boolean = false,
        audioChannels: Int = 2
    ): DecoderDecision {
        if (!isLoaded) {
            return DecoderDecision("hw", "auto", false, false, false, "Rust fallback")
        }
        return runCatching {
            val payload = JSONObject().apply {
                put("uri", uri)
                put("container", container)
                put("video_codec", videoCodec)
                put("audio_codec", audioCodec)
                put("width", width)
                put("height", height)
                put("bit_depth", bitDepth)
                put("fps", fps)
                put("hdr_format", JSONObject.NULL)
                put("has_ass_subtitles", hasAssSubtitles)
                put("audio_channels", audioChannels)
            }.toString()
            val o = JSONObject(nativeSelectDecoderJson(payload))
            DecoderDecision(
                activeMode = o.optString("active_mode", "hw"),
                requestedMode = o.optString("requested_mode", "auto"),
                useCustomDemuxer = o.optBoolean("use_custom_demuxer", false),
                preferSoftwareAudio = o.optBoolean("prefer_software_audio", false),
                preferSoftwareVideo = o.optBoolean("prefer_software_video", false),
                reason = o.optString("reason", "")
            )
        }.getOrDefault(DecoderDecision("hw", "auto", false, false, false, "Default HW"))
    }

    fun reportDecoderError(uri: String, mode: String, reason: String, fatal: Boolean): FailoverEvent? {
        if (!isLoaded) return null
        return runCatching {
            val raw = nativeReportDecoderErrorJson(uri, mode, reason, fatal)
            if (raw.isBlank()) return null
            val o = JSONObject(raw)
            FailoverEvent(
                previousMode = o.optString("previous_mode", mode),
                newMode = o.optString("new_mode", "sw"),
                errorCount = o.optInt("error_count", 1),
                reason = o.optString("reason", reason)
            )
        }.getOrNull()
    }

    fun forceDecoderSwitch(uri: String, mode: String): String {
        if (!isLoaded) return mode.uppercase()
        return runCatching { nativeForceDecoderSwitch(uri, mode) }.getOrDefault(mode.uppercase())
    }

    fun loadSubtitle(isPrimary: Boolean, content: String, formatHint: String): Int {
        if (!isLoaded) return 0
        return runCatching { nativeLoadSubtitle(isPrimary, content, formatHint) }.getOrDefault(0)
    }

    fun clearSubtitle(isPrimary: Boolean) {
        if (isLoaded) runCatching { nativeClearSubtitle(isPrimary) }
    }

    fun setSubtitleOffset(isPrimary: Boolean, offsetMs: Long) {
        if (isLoaded) runCatching { nativeSetSubtitleOffset(isPrimary, offsetMs) }
    }

    fun queryDualSubtitles(positionMs: Long): DualSubtitleFrame {
        if (!isLoaded) return DualSubtitleFrame()
        return runCatching {
            val o = JSONObject(nativeQueryDualSubtitlesJson(positionMs))
            DualSubtitleFrame(
                primary = o.optJSONArray("primary").toStringList(),
                secondary = o.optJSONArray("secondary").toStringList(),
                avoidOverlap = o.optBoolean("avoid_overlap", false)
            )
        }.getOrDefault(DualSubtitleFrame())
    }

    fun seekDialogueMs(positionMs: Long, forward: Boolean): Long {
        if (!isLoaded) return -1L
        return runCatching { nativeSeekDialogueMs(positionMs, forward) }.getOrDefault(-1L)
    }

    fun analyzeSubtitleStructure(durationMs: Long): SubtitleAnalysis {
        if (!isLoaded) return SubtitleAnalysis()
        return runCatching {
            val o = JSONObject(nativeAnalyzeSubtitleStructureJson(durationMs))
            val introStart = if (o.isNull("intro_start_ms")) null else o.optLong("intro_start_ms")
            val introEnd = if (o.isNull("intro_end_ms")) null else o.optLong("intro_end_ms")
            val outroStart = if (o.isNull("outro_start_ms")) null else o.optLong("outro_start_ms")
            val chArr = o.optJSONArray("chapters")
            val chapters = buildList {
                if (chArr != null) {
                    for (i in 0 until chArr.length()) {
                        val c = chArr.getJSONObject(i)
                        add(
                            AutoSubtitleChapter(
                                title = c.optString("title", "Chapter ${i + 1}"),
                                startMs = c.optLong("start_ms", 0L),
                                endMs = c.optLong("end_ms", 0L),
                                kind = c.optString("kind", "scene")
                            )
                        )
                    }
                }
            }
            SubtitleAnalysis(introStart, introEnd, outroStart, chapters)
        }.getOrDefault(SubtitleAnalysis())
    }

    fun configureAudioDsp(sampleRate: Int, channels: Int) {
        if (isLoaded) runCatching { nativeConfigureAudioDsp(sampleRate, channels) }
    }

    fun setVolumeBoostPercent(percent: Float) {
        if (isLoaded) runCatching { nativeSetVolumeBoostPercent(percent) }
    }

    fun setEqPreset(presetName: String) {
        if (isLoaded) runCatching { nativeSetEqPreset(presetName) }
    }

    fun setEqBands(bands: FloatArray) {
        if (isLoaded && bands.size == 10) runCatching { nativeSetEqBands(bands) }
    }

    fun setNightMode(enabled: Boolean) {
        if (isLoaded) runCatching { nativeSetNightMode(enabled) }
    }

    fun setAudioBalance(balance: Float) {
        if (isLoaded) runCatching { nativeSetAudioBalance(balance) }
    }

    fun processPcm16(pcm: ShortArray, length: Int) {
        if (isLoaded && length > 0) nativeProcessPcm16(pcm, length)
    }

    fun evaluateThermal(
        headroom: Float,
        droppedFrames: Long,
        renderedFrames: Long,
        controlsVisible: Boolean
    ): ThermalAdvice {
        if (!isLoaded) return ThermalAdvice()
        return runCatching {
            val o = JSONObject(
                nativeEvaluateThermalJson(headroom, droppedFrames, renderedFrames, controlsVisible)
            )
            ThermalAdvice(
                headroom = o.optDouble("headroom", 1.0).toFloat(),
                dropRatio = o.optDouble("drop_ratio", 0.0).toFloat(),
                shaderBudget = o.optString("shader_budget", "full"),
                pollIntervalMs = o.optLong("poll_interval_ms", 160L),
                recommendDisableFilters = o.optBoolean("recommend_disable_filters", false),
                note = o.optString("note", "")
            )
        }.getOrDefault(ThermalAdvice())
    }

    fun detectFormatBadges(
        filename: String,
        containerHint: String = "",
        width: Int = 0,
        height: Int = 0,
        vcodecHint: String = "",
        acodecHint: String = "",
        channelsHint: Int = 0
    ): FormatBadges {
        if (!isLoaded) return FormatBadges()
        return runCatching {
            val o = JSONObject(
                nativeDetectFormatBadgesJson(
                    filename, containerHint, width, height, vcodecHint, acodecHint, channelsHint
                )
            )
            FormatBadges(
                container = o.optNullableString("container"),
                resolution = o.optNullableString("resolution"),
                videoCodec = o.optNullableString("video_codec"),
                hdr = o.optNullableString("hdr"),
                bitDepth = o.optNullableString("bit_depth"),
                audioCodec = o.optNullableString("audio_codec"),
                channels = o.optNullableString("channels"),
                source = o.optNullableString("source")
            )
        }.getOrDefault(FormatBadges())
    }

    fun parseEpisodeDisplayTitle(filename: String): String {
        if (!isLoaded) return filename.substringBeforeLast('.')
        return runCatching {
            JSONObject(nativeParseEpisodeJson(filename)).optString("display_title", filename)
        }.getOrDefault(filename)
    }

    fun parseM3uPlaylist(content: String): List<PlaylistEntry> {
        if (!isLoaded) return emptyList()
        return runCatching {
            val arr = JSONArray(nativeParseM3uJson(content))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        PlaylistEntry(
                            title = o.optString("title", "Stream"),
                            uri = o.optString("uri", ""),
                            durationSec = if (o.isNull("duration_sec")) null else o.optLong("duration_sec"),
                            logoUrl = o.optNullableString("logo_url"),
                            groupTitle = o.optNullableString("group_title")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveProgress(uri: String, title: String, positionMs: Long, durationMs: Long) {
        if (isLoaded) {
            runCatching { nativeSaveProgress(uri, title, positionMs, durationMs, System.currentTimeMillis()) }
        }
    }

    fun addBookmark(uri: String, label: String, positionMs: Long): BookmarkEntry? {
        if (!isLoaded) return null
        return runCatching {
            val raw = nativeAddBookmarkJson(uri, label, positionMs)
            if (raw.isBlank()) return null
            val o = JSONObject(raw)
            BookmarkEntry(
                id = o.optString("id"),
                label = o.optString("label"),
                positionMs = o.optLong("position_ms")
            )
        }.getOrNull()
    }

    fun getRecentHistory(limit: Int = 30): List<VideoHistoryEntry> {
        if (!isLoaded) return emptyList()
        return runCatching {
            val arr = JSONArray(nativeGetRecentHistoryJson(limit))
            buildList {
                for (i in 0 until arr.length()) {
                    add(arr.getJSONObject(i).toHistoryEntry())
                }
            }
        }.getOrDefault(emptyList())
    }

    fun getVideoState(uri: String): VideoHistoryEntry? {
        if (!isLoaded) return null
        return runCatching {
            val raw = nativeGetVideoStateJson(uri)
            if (raw.isBlank()) null else JSONObject(raw).toHistoryEntry()
        }.getOrNull()
    }

    fun clearAbLoop(): Long = if (isLoaded) runCatching { nativeAbLoopAction(0, 0) }.getOrDefault(-1L) else -1L
    fun setAbLoopA(posMs: Long): Long = if (isLoaded) runCatching { nativeAbLoopAction(1, posMs) }.getOrDefault(-1L) else -1L
    fun setAbLoopB(posMs: Long): Long = if (isLoaded) runCatching { nativeAbLoopAction(2, posMs) }.getOrDefault(-1L) else -1L
    fun checkAbLoopWrap(posMs: Long): Long = if (isLoaded) runCatching { nativeAbLoopAction(3, posMs) }.getOrDefault(-1L) else -1L

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) add(optString(i))
        }
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.toHistoryEntry(): VideoHistoryEntry {
        val bms = optJSONArray("bookmarks")?.let { arr ->
            buildList {
                for (j in 0 until arr.length()) {
                    val bo = arr.getJSONObject(j)
                    add(
                        BookmarkEntry(
                            id = bo.optString("id"),
                            label = bo.optString("label"),
                            positionMs = bo.optLong("position_ms")
                        )
                    )
                }
            }
        } ?: emptyList()
        return VideoHistoryEntry(
            uri = optString("uri"),
            title = optString("title"),
            positionMs = optLong("position_ms"),
            durationMs = optLong("duration_ms"),
            lastPlayedEpochMs = optLong("last_played_epoch_ms"),
            bookmarks = bms
        )
    }
}
