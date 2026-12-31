package com.mxvrx.player.core

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "mxvrx_settings")

enum class AppThemeId(val label: String) {
    PURPLE("mpvRx Purple"),
    DYNAMIC("Material You"),
    CATPPUCCIN("Catppuccin Mocha"),
    NORD("Nord"),
    TOKYO_NIGHT("Tokyo Night"),
    ROSE_PINE("Rosé Pine"),
    GRUVBOX("Gruvbox"),
    DRACULA("Dracula")
}

enum class OrientationMode(val label: String) {
    VIDEO("Video Auto"),
    FREE("Free Sensor"),
    LANDSCAPE("Landscape"),
    SENSOR_LANDSCAPE("Sensor Landscape"),
    REVERSE_LANDSCAPE("Reverse Landscape"),
    PORTRAIT("Portrait"),
    SENSOR_PORTRAIT("Sensor Portrait"),
    REVERSE_PORTRAIT("Reverse Portrait")
}

enum class DecoderChoice(val id: String, val label: String) {
    AUTO("auto", "AUTO"),
    HW("hw", "HW"),
    HW_PLUS("hw+", "HW+"),
    SW("sw", "SW");

    companion object {
        fun fromId(raw: String?): DecoderChoice = when (raw?.trim()?.lowercase()) {
            "hw" -> HW
            "hw+", "hw_plus", "hwplus" -> HW_PLUS
            "sw" -> SW
            else -> AUTO
        }
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("Follow System"),
    DARK("Dark"),
    LIGHT("Light")
}

enum class VideoFilterPreset(
    val label: String,
    val brightness: Float = 1f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val rGain: Float = 1f,
    val gGain: Float = 1f,
    val bGain: Float = 1f
) {
    NORMAL("Standard", 1f, 1f, 1f),
    CARTOON("Cartoon / Anime", 1.04f, 1.24f, 1.48f),
    CINEMA("Cinema / Movie", 0.96f, 1.14f, 1.06f, rGain = 1.04f, gGain = 1.00f, bGain = 0.94f),
    VIVID("Vivid", 1.05f, 1.18f, 1.35f),
    WARM("Warm", 1.02f, 1.04f, 1.08f, rGain = 1.10f, gGain = 1.02f, bGain = 0.86f),
    COOL("Cool", 1.01f, 1.05f, 1.04f, rGain = 0.90f, gGain = 1.00f, bGain = 1.12f),
    NIGHT("Night / Eye Comfort", 0.88f, 0.94f, 0.88f, rGain = 1.06f, gGain = 0.94f, bGain = 0.72f),
    MONOCHROME("Monochrome / B&W", 1.0f, 1.15f, 0.0f)
}

enum class SubtitleFontStyle(val label: String) {
    DEFAULT("Sans-Serif"),
    MEDIUM("Roboto Medium"),
    BOLD("Bold"),
    CONDENSED("Condensed"),
    ROUNDED("Rounded"),
    SERIF("Serif"),
    MONOSPACE("Monospace"),
    CASUAL("Casual"),
    CUSTOM("Custom Font")
}

enum class FabAction(val label: String) {
    PLAY_LAST("Play Last Video"),
    STREAM_URL("Stream URL"),
    IMPORT_M3U("Import M3U"),
    REFRESH("Refresh Library")
}

enum class FolderSortOrder(val label: String) {
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    COUNT_DESC("Most Videos"),
    SIZE_DESC("Largest"),
    DATE_DESC("Newest")
}

enum class PlayerLayoutPreset(val label: String) {
    COMPACT("Compact"),
    BALANCED("Balanced"),
    FULL("Full Shortcuts")
}

enum class SeekbarStyle(val label: String) {
    CLASSIC("Classic"),
    PILL("Pill"),
    WAVE("Wave")
}

enum class SortOrder(val label: String) {
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    DATE_DESC("Newest"),
    DATE_ASC("Oldest"),
    SIZE_DESC("Largest"),
    SIZE_ASC("Smallest"),
    DURATION_DESC("Longest"),
    DURATION_ASC("Shortest")
}

data class UserSettings(
    // Appearance & Theme
    val themeId: AppThemeId = AppThemeId.PURPLE,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val amoledDark: Boolean = false,
    val darkMode: Boolean = true,
    val alwaysDarkPlayer: Boolean = true,
    val showFormatBadges: Boolean = true,
    val playerOverlayOpacity: Float = 0.62f, // 0f..1f (0%..100%)
    val hideStatusBarInPlayer: Boolean = true,
    val controlsAutoHideSec: Int = 4,
    val ambientModeEnabled: Boolean = false,
    val ambientGlowIntensity: Float = 0.50f, // 0.20f..0.85f
    val seekbarStyle: SeekbarStyle = SeekbarStyle.WAVE,
    val playerLayoutPreset: PlayerLayoutPreset = PlayerLayoutPreset.BALANCED,
    val playerDockCompactness: Int = 1, // 0=Compact, 1=Balanced, 2=Spacious
    val interactiveSubtitles: Boolean = true,

    // Customizable Player Overlay Controls & Shortcuts
    val showDecoderPill: Boolean = true,
    val showPipButton: Boolean = true,
    val showLockButton: Boolean = true,
    val showAspectButton: Boolean = true,
    val showRotateButton: Boolean = true,
    val showSpeedButton: Boolean = true,
    val showPrevNextButtons: Boolean = true,
    val showChaptersButton: Boolean = true,
    val showScreenshotButton: Boolean = true,
    val showBgPlayShortcut: Boolean = true,
    val showRepeatShortcut: Boolean = true,
    val showAmbientShortcut: Boolean = true,

    // Skip Intro / Outro
    val skipIntroEnabled: Boolean = true,
    val skipIntroSeconds: Int = 85,
    val skipOutroThresholdSeconds: Int = 90,
    val autoSkipIntro: Boolean = false,

    // Decoder & Playback
    val defaultDecoder: DecoderChoice = DecoderChoice.AUTO,
    val hardwareAcceleration: Boolean = true,
    val autoFailover: Boolean = true,
    val thermalGuard: Boolean = true,
    val useTextureView: Boolean = true,
    val autoPlayNext: Boolean = true,
    val repeatMode: Int = 0, // 0=Off, 1=One, 2=All
    val rememberPosition: Boolean = true,
    val autoPip: Boolean = true,
    val backgroundPlayback: Boolean = false,
    val defaultOrientation: OrientationMode = OrientationMode.VIDEO,
    val defaultPitch: Float = 1.0f, // 0.50f..2.00f manual pitch control

    // Gestures (granular toggles + dp-normalized sensitivity)
    val gestureVolumeEnabled: Boolean = true,
    val gestureBrightnessEnabled: Boolean = true,
    val gestureSeekEnabled: Boolean = true,
    val gestureLongPressSpeedEnabled: Boolean = true,
    val gestureDoubleTapEnabled: Boolean = true,
    val gesturePinchZoomEnabled: Boolean = true,
    val volumeSwipeSensitivity: Float = 1.0f,
    val brightnessSwipeSensitivity: Float = 1.0f,
    val seekSwipeSensitivity: Float = 1.0f,
    val speedSlideSensitivity: Float = 1.0f,
    val doubleTapSeekSeconds: Int = 10,
    val longPressSpeed: Float = 2.0f,
    val swapVolumeBrightness: Boolean = false,
    val strictDoubleTap: Boolean = false,
    val rememberBrightness: Boolean = true,
    val lastBrightness: Float = -1f,

    // Subtitles
    val subtitleFontStyle: SubtitleFontStyle = SubtitleFontStyle.DEFAULT,
    val subtitleCustomFontPath: String = "",
    val subtitleFontSizeSp: Float = 20f,
    val subtitleBgOpacity: Float = 0.45f,
    val subtitleBackgroundRemoved: Boolean = false,
    val subtitleBgColorHex: Long = 0xFF000000L,
    val subtitleColorHex: Long = 0xFFFFFFFFL,
    val secondarySubtitleColorHex: Long = 0xFFFFEB3BL,
    val subtitleOutlineEnabled: Boolean = true,
    val subtitleBottomMarginDp: Int = 36,
    val subtitleDefaultLang: String = "en",
    val subtitleAutoLoadLocal: Boolean = true,

    // Audio
    val defaultAudioLang: String = "",
    val audioPassthrough: Boolean = false,
    val maxVolumeBoostPercent: Int = 200,
    val eqPreset: String = "flat",
    val nightMode: Boolean = false,
    val defaultAudioDelayMs: Long = 0L,

    // Files & Library
    val gridView: Boolean = true,
    val folderGridView: Boolean = false,
    val nestedFoldersMode: Boolean = false,
    val folderSortOrder: FolderSortOrder = FolderSortOrder.NAME_ASC,
    val fileSortOrder: SortOrder = SortOrder.NAME_ASC,
    val pinnedFolders: Set<String> = emptySet(),
    val hiddenFolders: Set<String> = emptySet(),
    val newBadgeHours: Int = 168, // 7 days default, configurable in hours/days
    val respectNoMedia: Boolean = true,
    val showHiddenFiles: Boolean = false,
    val minVideoDurationSec: Int = 0,
    val minVideoSizeMb: Int = 0,
    val allowedExtensions: Set<String> = emptySet(), // empty = all supported video extensions
    val showThumbnails: Boolean = true,

    // Visible metadata fields
    val showFieldDuration: Boolean = true,
    val showFieldSize: Boolean = true,
    val showFieldResolution: Boolean = true,
    val showFieldDate: Boolean = false,
    val showFieldProgress: Boolean = true,
    val showFieldNewBadge: Boolean = true,

    // FAB Customization
    val showFab: Boolean = true,
    val fabSingleTapAction: FabAction = FabAction.PLAY_LAST,
    val fabLongPressAction: FabAction = FabAction.STREAM_URL
) {
    val newBadgeDays: Int get() = (newBadgeHours / 24).coerceAtLeast(1)

    fun toJson(): JSONObject = JSONObject().apply {
        put("version", 4)
        put("themeId", themeId.name)
        put("themeMode", themeMode.name)
        put("amoledDark", amoledDark)
        put("darkMode", themeMode != ThemeMode.LIGHT)
        put("alwaysDarkPlayer", alwaysDarkPlayer)
        put("showFormatBadges", showFormatBadges)
        put("playerOverlayOpacity", playerOverlayOpacity.toDouble())
        put("hideStatusBarInPlayer", hideStatusBarInPlayer)
        put("controlsAutoHideSec", controlsAutoHideSec)
        put("ambientModeEnabled", ambientModeEnabled)
        put("ambientGlowIntensity", ambientGlowIntensity.toDouble())
        put("seekbarStyle", seekbarStyle.name)
        put("playerLayoutPreset", playerLayoutPreset.name)
        put("playerDockCompactness", playerDockCompactness)
        put("interactiveSubtitles", interactiveSubtitles)
        put("showDecoderPill", showDecoderPill)
        put("showPipButton", showPipButton)
        put("showLockButton", showLockButton)
        put("showAspectButton", showAspectButton)
        put("showRotateButton", showRotateButton)
        put("showSpeedButton", showSpeedButton)
        put("showPrevNextButtons", showPrevNextButtons)
        put("showChaptersButton", showChaptersButton)
        put("showScreenshotButton", showScreenshotButton)
        put("showBgPlayShortcut", showBgPlayShortcut)
        put("showRepeatShortcut", showRepeatShortcut)
        put("showAmbientShortcut", showAmbientShortcut)
        put("skipIntroEnabled", skipIntroEnabled)
        put("skipIntroSeconds", skipIntroSeconds)
        put("skipOutroThresholdSeconds", skipOutroThresholdSeconds)
        put("autoSkipIntro", autoSkipIntro)
        put("defaultDecoder", defaultDecoder.id)
        put("hardwareAcceleration", hardwareAcceleration)
        put("autoFailover", autoFailover)
        put("thermalGuard", thermalGuard)
        put("useTextureView", useTextureView)
        put("autoPlayNext", autoPlayNext)
        put("repeatMode", repeatMode)
        put("rememberPosition", rememberPosition)
        put("autoPip", autoPip)
        put("backgroundPlayback", backgroundPlayback)
        put("defaultOrientation", defaultOrientation.name)
        put("defaultPitch", defaultPitch.toDouble())
        put("gestureVolumeEnabled", gestureVolumeEnabled)
        put("gestureBrightnessEnabled", gestureBrightnessEnabled)
        put("gestureSeekEnabled", gestureSeekEnabled)
        put("gestureLongPressSpeedEnabled", gestureLongPressSpeedEnabled)
        put("gestureDoubleTapEnabled", gestureDoubleTapEnabled)
        put("gesturePinchZoomEnabled", gesturePinchZoomEnabled)
        put("volumeSwipeSensitivity", volumeSwipeSensitivity.toDouble())
        put("brightnessSwipeSensitivity", brightnessSwipeSensitivity.toDouble())
        put("seekSwipeSensitivity", seekSwipeSensitivity.toDouble())
        put("speedSlideSensitivity", speedSlideSensitivity.toDouble())
        put("doubleTapSeekSeconds", doubleTapSeekSeconds)
        put("longPressSpeed", longPressSpeed.toDouble())
        put("swapVolumeBrightness", swapVolumeBrightness)
        put("strictDoubleTap", strictDoubleTap)
        put("rememberBrightness", rememberBrightness)
        put("lastBrightness", lastBrightness.toDouble())
        put("subtitleFontStyle", subtitleFontStyle.name)
        put("subtitleCustomFontPath", subtitleCustomFontPath)
        put("subtitleFontSizeSp", subtitleFontSizeSp.toDouble())
        put("subtitleBgOpacity", subtitleBgOpacity.toDouble())
        put("subtitleBackgroundRemoved", subtitleBackgroundRemoved)
        put("subtitleBgColorHex", subtitleBgColorHex)
        put("subtitleColorHex", subtitleColorHex)
        put("secondarySubtitleColorHex", secondarySubtitleColorHex)
        put("subtitleOutlineEnabled", subtitleOutlineEnabled)
        put("subtitleBottomMarginDp", subtitleBottomMarginDp)
        put("subtitleDefaultLang", subtitleDefaultLang)
        put("subtitleAutoLoadLocal", subtitleAutoLoadLocal)
        put("defaultAudioLang", defaultAudioLang)
        put("audioPassthrough", audioPassthrough)
        put("maxVolumeBoostPercent", maxVolumeBoostPercent)
        put("eqPreset", eqPreset)
        put("nightMode", nightMode)
        put("defaultAudioDelayMs", defaultAudioDelayMs)
        put("gridView", gridView)
        put("folderGridView", folderGridView)
        put("nestedFoldersMode", nestedFoldersMode)
        put("folderSortOrder", folderSortOrder.name)
        put("fileSortOrder", fileSortOrder.name)
        put("pinnedFolders", JSONArray(pinnedFolders.toList()))
        put("hiddenFolders", JSONArray(hiddenFolders.toList()))
        put("newBadgeHours", newBadgeHours)
        put("respectNoMedia", respectNoMedia)
        put("showHiddenFiles", showHiddenFiles)
        put("minVideoDurationSec", minVideoDurationSec)
        put("minVideoSizeMb", minVideoSizeMb)
        put("allowedExtensions", JSONArray(allowedExtensions.toList()))
        put("showThumbnails", showThumbnails)
        put("showFieldDuration", showFieldDuration)
        put("showFieldSize", showFieldSize)
        put("showFieldResolution", showFieldResolution)
        put("showFieldDate", showFieldDate)
        put("showFieldProgress", showFieldProgress)
        put("showFieldNewBadge", showFieldNewBadge)
        put("showFab", showFab)
        put("fabSingleTapAction", fabSingleTapAction.name)
        put("fabLongPressAction", fabLongPressAction.name)
    }

    companion object {
        fun fromJson(raw: String): UserSettings {
            val o = JSONObject(raw)
            val d = UserSettings()
            fun JSONObject.optStringSet(key: String, fallback: Set<String>): Set<String> {
                val arr = optJSONArray(key) ?: return fallback
                return buildSet {
                    for (i in 0 until arr.length()) arr.optString(i)?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            val legacyDark = o.optBoolean("darkMode", d.darkMode)
            val parsedThemeMode = runCatching {
                val rawMode = o.optString("themeMode", "")
                if (rawMode.isNotBlank()) ThemeMode.valueOf(rawMode)
                else if (legacyDark) ThemeMode.DARK else ThemeMode.LIGHT
            }.getOrDefault(if (legacyDark) ThemeMode.DARK else ThemeMode.LIGHT)
            return UserSettings(
                themeId = runCatching { AppThemeId.valueOf(o.optString("themeId", d.themeId.name)) }.getOrDefault(d.themeId),
                themeMode = parsedThemeMode,
                amoledDark = o.optBoolean("amoledDark", d.amoledDark),
                darkMode = parsedThemeMode != ThemeMode.LIGHT,
                alwaysDarkPlayer = o.optBoolean("alwaysDarkPlayer", d.alwaysDarkPlayer),
                showFormatBadges = o.optBoolean("showFormatBadges", d.showFormatBadges),
                playerOverlayOpacity = o.optDouble("playerOverlayOpacity", d.playerOverlayOpacity.toDouble()).toFloat().coerceIn(0.0f, 1.0f),
                hideStatusBarInPlayer = o.optBoolean("hideStatusBarInPlayer", d.hideStatusBarInPlayer),
                controlsAutoHideSec = o.optInt("controlsAutoHideSec", d.controlsAutoHideSec).coerceIn(2, 12),
                ambientModeEnabled = o.optBoolean("ambientModeEnabled", d.ambientModeEnabled),
                ambientGlowIntensity = o.optDouble("ambientGlowIntensity", d.ambientGlowIntensity.toDouble()).toFloat().coerceIn(0.20f, 0.85f),
                seekbarStyle = runCatching { SeekbarStyle.valueOf(o.optString("seekbarStyle", d.seekbarStyle.name)) }.getOrDefault(d.seekbarStyle),
                playerLayoutPreset = runCatching { PlayerLayoutPreset.valueOf(o.optString("playerLayoutPreset", d.playerLayoutPreset.name)) }.getOrDefault(d.playerLayoutPreset),
                playerDockCompactness = o.optInt("playerDockCompactness", d.playerDockCompactness).coerceIn(0, 2),
                interactiveSubtitles = o.optBoolean("interactiveSubtitles", d.interactiveSubtitles),
                showDecoderPill = o.optBoolean("showDecoderPill", d.showDecoderPill),
                showPipButton = o.optBoolean("showPipButton", d.showPipButton),
                showLockButton = o.optBoolean("showLockButton", d.showLockButton),
                showAspectButton = o.optBoolean("showAspectButton", d.showAspectButton),
                showRotateButton = o.optBoolean("showRotateButton", d.showRotateButton),
                showSpeedButton = o.optBoolean("showSpeedButton", d.showSpeedButton),
                showPrevNextButtons = o.optBoolean("showPrevNextButtons", d.showPrevNextButtons),
                showChaptersButton = o.optBoolean("showChaptersButton", d.showChaptersButton),
                showScreenshotButton = o.optBoolean("showScreenshotButton", d.showScreenshotButton),
                showBgPlayShortcut = o.optBoolean("showBgPlayShortcut", d.showBgPlayShortcut),
                showRepeatShortcut = o.optBoolean("showRepeatShortcut", d.showRepeatShortcut),
                showAmbientShortcut = o.optBoolean("showAmbientShortcut", d.showAmbientShortcut),
                skipIntroEnabled = o.optBoolean("skipIntroEnabled", d.skipIntroEnabled),
                skipIntroSeconds = o.optInt("skipIntroSeconds", d.skipIntroSeconds).coerceIn(10, 300),
                skipOutroThresholdSeconds = o.optInt("skipOutroThresholdSeconds", d.skipOutroThresholdSeconds).coerceIn(15, 300),
                autoSkipIntro = o.optBoolean("autoSkipIntro", d.autoSkipIntro),
                defaultDecoder = DecoderChoice.fromId(o.optString("defaultDecoder", d.defaultDecoder.id)),
                hardwareAcceleration = o.optBoolean("hardwareAcceleration", d.hardwareAcceleration),
                autoFailover = o.optBoolean("autoFailover", d.autoFailover),
                thermalGuard = o.optBoolean("thermalGuard", d.thermalGuard),
                useTextureView = o.optBoolean("useTextureView", d.useTextureView),
                autoPlayNext = o.optBoolean("autoPlayNext", d.autoPlayNext),
                repeatMode = o.optInt("repeatMode", d.repeatMode).coerceIn(0, 2),
                rememberPosition = o.optBoolean("rememberPosition", d.rememberPosition),
                autoPip = o.optBoolean("autoPip", d.autoPip),
                backgroundPlayback = o.optBoolean("backgroundPlayback", d.backgroundPlayback),
                defaultOrientation = runCatching { OrientationMode.valueOf(o.optString("defaultOrientation", d.defaultOrientation.name)) }.getOrDefault(d.defaultOrientation),
                defaultPitch = o.optDouble("defaultPitch", d.defaultPitch.toDouble()).toFloat().coerceIn(0.5f, 2.0f),
                gestureVolumeEnabled = o.optBoolean("gestureVolumeEnabled", d.gestureVolumeEnabled),
                gestureBrightnessEnabled = o.optBoolean("gestureBrightnessEnabled", d.gestureBrightnessEnabled),
                gestureSeekEnabled = o.optBoolean("gestureSeekEnabled", d.gestureSeekEnabled),
                gestureLongPressSpeedEnabled = o.optBoolean("gestureLongPressSpeedEnabled", d.gestureLongPressSpeedEnabled),
                gestureDoubleTapEnabled = o.optBoolean("gestureDoubleTapEnabled", d.gestureDoubleTapEnabled),
                gesturePinchZoomEnabled = o.optBoolean("gesturePinchZoomEnabled", d.gesturePinchZoomEnabled),
                volumeSwipeSensitivity = o.optDouble("volumeSwipeSensitivity", d.volumeSwipeSensitivity.toDouble()).toFloat().coerceIn(0.4f, 2.5f),
                brightnessSwipeSensitivity = o.optDouble("brightnessSwipeSensitivity", d.brightnessSwipeSensitivity.toDouble()).toFloat().coerceIn(0.4f, 2.5f),
                seekSwipeSensitivity = o.optDouble("seekSwipeSensitivity", d.seekSwipeSensitivity.toDouble()).toFloat().coerceIn(0.3f, 3.0f),
                speedSlideSensitivity = o.optDouble("speedSlideSensitivity", d.speedSlideSensitivity.toDouble()).toFloat().coerceIn(0.4f, 2.5f),
                doubleTapSeekSeconds = o.optInt("doubleTapSeekSeconds", d.doubleTapSeekSeconds).coerceIn(3, 60),
                longPressSpeed = o.optDouble("longPressSpeed", d.longPressSpeed.toDouble()).toFloat().coerceIn(1.25f, 4.0f),
                swapVolumeBrightness = o.optBoolean("swapVolumeBrightness", d.swapVolumeBrightness),
                strictDoubleTap = o.optBoolean("strictDoubleTap", d.strictDoubleTap),
                rememberBrightness = o.optBoolean("rememberBrightness", d.rememberBrightness),
                lastBrightness = o.optDouble("lastBrightness", d.lastBrightness.toDouble()).toFloat(),
                subtitleFontStyle = runCatching { SubtitleFontStyle.valueOf(o.optString("subtitleFontStyle", d.subtitleFontStyle.name)) }.getOrDefault(d.subtitleFontStyle),
                subtitleCustomFontPath = o.optString("subtitleCustomFontPath", d.subtitleCustomFontPath),
                subtitleFontSizeSp = o.optDouble("subtitleFontSizeSp", d.subtitleFontSizeSp.toDouble()).toFloat().coerceIn(12f, 38f),
                subtitleBgOpacity = o.optDouble("subtitleBgOpacity", d.subtitleBgOpacity.toDouble()).toFloat().coerceIn(0f, 1.0f),
                subtitleBackgroundRemoved = o.optBoolean("subtitleBackgroundRemoved", d.subtitleBackgroundRemoved),
                subtitleBgColorHex = o.optLong("subtitleBgColorHex", d.subtitleBgColorHex),
                subtitleColorHex = o.optLong("subtitleColorHex", d.subtitleColorHex),
                secondarySubtitleColorHex = o.optLong("secondarySubtitleColorHex", d.secondarySubtitleColorHex),
                subtitleOutlineEnabled = o.optBoolean("subtitleOutlineEnabled", d.subtitleOutlineEnabled),
                subtitleBottomMarginDp = o.optInt("subtitleBottomMarginDp", d.subtitleBottomMarginDp).coerceIn(8, 220),
                subtitleDefaultLang = o.optString("subtitleDefaultLang", d.subtitleDefaultLang),
                subtitleAutoLoadLocal = o.optBoolean("subtitleAutoLoadLocal", d.subtitleAutoLoadLocal),
                defaultAudioLang = o.optString("defaultAudioLang", d.defaultAudioLang),
                audioPassthrough = o.optBoolean("audioPassthrough", d.audioPassthrough),
                maxVolumeBoostPercent = o.optInt("maxVolumeBoostPercent", d.maxVolumeBoostPercent).coerceIn(100, 200),
                eqPreset = o.optString("eqPreset", d.eqPreset),
                nightMode = o.optBoolean("nightMode", d.nightMode),
                defaultAudioDelayMs = o.optLong("defaultAudioDelayMs", d.defaultAudioDelayMs).coerceIn(-2000L, 2000L),
                gridView = o.optBoolean("gridView", d.gridView),
                folderGridView = o.optBoolean("folderGridView", d.folderGridView),
                nestedFoldersMode = o.optBoolean("nestedFoldersMode", d.nestedFoldersMode),
                folderSortOrder = runCatching { FolderSortOrder.valueOf(o.optString("folderSortOrder", d.folderSortOrder.name)) }.getOrDefault(d.folderSortOrder),
                fileSortOrder = runCatching { SortOrder.valueOf(o.optString("fileSortOrder", d.fileSortOrder.name)) }.getOrDefault(d.fileSortOrder),
                pinnedFolders = o.optStringSet("pinnedFolders", d.pinnedFolders),
                hiddenFolders = o.optStringSet("hiddenFolders", d.hiddenFolders),
                newBadgeHours = o.optInt("newBadgeHours", d.newBadgeHours).coerceIn(1, 720),
                respectNoMedia = o.optBoolean("respectNoMedia", d.respectNoMedia),
                showHiddenFiles = o.optBoolean("showHiddenFiles", d.showHiddenFiles),
                minVideoDurationSec = o.optInt("minVideoDurationSec", d.minVideoDurationSec).coerceIn(0, 600),
                minVideoSizeMb = o.optInt("minVideoSizeMb", d.minVideoSizeMb).coerceIn(0, 1000),
                allowedExtensions = o.optStringSet("allowedExtensions", d.allowedExtensions),
                showThumbnails = o.optBoolean("showThumbnails", d.showThumbnails),
                showFieldDuration = o.optBoolean("showFieldDuration", d.showFieldDuration),
                showFieldSize = o.optBoolean("showFieldSize", d.showFieldSize),
                showFieldResolution = o.optBoolean("showFieldResolution", d.showFieldResolution),
                showFieldDate = o.optBoolean("showFieldDate", d.showFieldDate),
                showFieldProgress = o.optBoolean("showFieldProgress", d.showFieldProgress),
                showFieldNewBadge = o.optBoolean("showFieldNewBadge", d.showFieldNewBadge),
                showFab = o.optBoolean("showFab", d.showFab),
                fabSingleTapAction = runCatching { FabAction.valueOf(o.optString("fabSingleTapAction", d.fabSingleTapAction.name)) }.getOrDefault(d.fabSingleTapAction),
                fabLongPressAction = runCatching { FabAction.valueOf(o.optString("fabLongPressAction", d.fabLongPressAction.name)) }.getOrDefault(d.fabLongPressAction)
            )
        }
    }
}

class SettingsStore(private val context: Context) {
    private object Keys {
        // Store full settings blob cleanly as JSON so backup/restore and schema evolution stay atomic & bug-free.
        val BLOB = stringPreferencesKey("settings_json_v2")

        // Legacy v1 keys for seamless migration without losing existing user choices
        val THEME = stringPreferencesKey("theme_id")
        val AMOLED = booleanPreferencesKey("amoled_dark")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val DECODER = stringPreferencesKey("default_decoder")
        val GRID_VIEW = booleanPreferencesKey("grid_view")
        val PINNED_FOLDERS = stringSetPreferencesKey("pinned_folders")
        val SEEK_SECONDS = intPreferencesKey("double_tap_seek_s")
        val MAX_BOOST = intPreferencesKey("max_boost_percent")
        val SUB_SIZE = floatPreferencesKey("sub_font_size")
        val SUB_BG = floatPreferencesKey("sub_bg_opacity")
        val LAST_BRIGHT = floatPreferencesKey("last_brightness")
    }

    private fun readFrom(p: Preferences): UserSettings {
        val blob = p[Keys.BLOB]
        if (!blob.isNullOrBlank()) {
            return runCatching { UserSettings.fromJson(blob) }.getOrDefault(UserSettings())
        }
        // Migrate legacy v1 keys gracefully on first launch after upgrade
        return UserSettings(
            themeId = runCatching { AppThemeId.valueOf(p[Keys.THEME] ?: "") }.getOrDefault(AppThemeId.PURPLE),
            amoledDark = p[Keys.AMOLED] ?: false,
            darkMode = p[Keys.DARK_MODE] ?: true,
            defaultDecoder = DecoderChoice.fromId(p[Keys.DECODER]),
            gridView = p[Keys.GRID_VIEW] ?: true,
            pinnedFolders = p[Keys.PINNED_FOLDERS] ?: emptySet(),
            doubleTapSeekSeconds = p[Keys.SEEK_SECONDS] ?: 10,
            maxVolumeBoostPercent = p[Keys.MAX_BOOST] ?: 200,
            subtitleFontSizeSp = p[Keys.SUB_SIZE] ?: 20f,
            subtitleBgOpacity = p[Keys.SUB_BG] ?: 0.45f,
            lastBrightness = p[Keys.LAST_BRIGHT] ?: -1f
        )
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map(::readFrom)

    suspend fun update(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { p ->
            val next = transform(readFrom(p))
            p[Keys.BLOB] = next.toJson().toString()
        }
    }

    suspend fun replaceAll(newSettings: UserSettings) {
        context.dataStore.edit { p ->
            p[Keys.BLOB] = newSettings.toJson().toString()
        }
    }
}
