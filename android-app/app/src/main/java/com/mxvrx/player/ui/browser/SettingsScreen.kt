package com.mxvrx.player.ui.browser

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mxvrx.player.BuildConfig
import com.mxvrx.player.core.AppThemeId
import com.mxvrx.player.core.DecoderChoice
import com.mxvrx.player.core.FabAction
import com.mxvrx.player.core.MxvRxNative
import com.mxvrx.player.core.OrientationMode
import com.mxvrx.player.core.PlayerLayoutPreset
import com.mxvrx.player.core.SubtitleFontStyle
import com.mxvrx.player.core.ThemeMode
import com.mxvrx.player.core.UserSettings
import com.mxvrx.player.ui.theme.liquidGlass
import java.io.File
import kotlin.math.roundToInt

private enum class SettingsSection(val label: String, val icon: ImageVector) {
    UI("Appearance & UI", Icons.Rounded.Palette),
    GESTURES("Gesture Controls", Icons.Rounded.TouchApp),
    LIBRARY("Files & Library", Icons.Rounded.Folder),
    PLAYBACK("Decoder, Subs & Audio", Icons.Rounded.ClosedCaption),
    SKIP("Skip Intro / Outro", Icons.Rounded.FastForward),
    FAB("FAB & Backup", Icons.Rounded.Backup),
    ABOUT("About MXG", Icons.Rounded.Info)
}

@Composable
fun SettingsScreen(
    settings: UserSettings,
    isTablet: Boolean,
    onUpdate: ((UserSettings) -> UserSettings) -> Unit,
    onReplaceAll: (UserSettings) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var activeSection by remember { mutableStateOf(SettingsSection.UI) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(settings.toJson().toString(2).toByteArray())
            }
            onMessage("Settings exported successfully")
        }.onFailure {
            onMessage("Export failed: ${it.message}")
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Empty file")
            val restored = UserSettings.fromJson(raw)
            onReplaceAll(restored)
            onMessage("Settings restored!")
        }.onFailure {
            onMessage("Import failed: invalid backup file")
        }
    }

    if (isTablet) {
        // Dual-pane tablet settings!
        Row(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(0.32f)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "MXG Settings",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
                SettingsSection.entries.forEach { sec ->
                    val selected = sec == activeSection
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(RoundedCornerShape(14.dp), emphasized = selected)
                            .clickable { activeSection = sec }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            sec.icon,
                            null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            sec.label,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline.copy(0.4f)))
            Column(
                modifier = Modifier
                    .weight(0.68f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                RenderSection(
                    section = activeSection,
                    settings = settings,
                    onUpdate = onUpdate,
                    onExport = { exportLauncher.launch("mxg-settings-backup.json") },
                    onImport = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    onReset = { onReplaceAll(UserSettings()); onMessage("Reset to defaults") },
                    onMessage = onMessage
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Polished mobile horizontal section switcher pill strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(18.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SettingsSection.entries.forEach { sec ->
                    val selected = sec == activeSection
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f) else Color.Transparent)
                            .clickable { activeSection = sec }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            sec.icon,
                            null,
                            modifier = Modifier.size(16.dp),
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            sec.label.substringBefore(" &").substringBefore(" /"),
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            SettingsGlassCard {
                RenderSection(
                    section = activeSection,
                    settings = settings,
                    onUpdate = onUpdate,
                    onExport = { exportLauncher.launch("mxg-settings-backup.json") },
                    onImport = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    onReset = { onReplaceAll(UserSettings()); onMessage("Reset to defaults") },
                    onMessage = onMessage
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsGlassCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun RenderSection(
    section: SettingsSection,
    settings: UserSettings,
    onUpdate: ((UserSettings) -> UserSettings) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onReset: () -> Unit,
    onMessage: (String) -> Unit
) {
    when (section) {
        SettingsSection.UI -> AppearanceUiSection(settings, onUpdate)
        SettingsSection.GESTURES -> GestureControlsSection(settings, onUpdate)
        SettingsSection.LIBRARY -> FilesLibrarySection(settings, onUpdate)
        SettingsSection.PLAYBACK -> DecoderSubsAudioSection(settings, onUpdate)
        SettingsSection.SKIP -> SkipIntroSection(settings, onUpdate)
        SettingsSection.FAB -> FabAndBackupSection(settings, onUpdate, onExport, onImport, onReset)
        SettingsSection.ABOUT -> AboutSection(onMessage)
    }
}

@Composable
private fun AppearanceUiSection(
    settings: UserSettings,
    onUpdate: ((UserSettings) -> UserSettings) -> Unit
) {
    SectionHeader("Theme Mode")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeMode.entries.forEach { mode ->
            FilterChip(
                selected = settings.themeMode == mode,
                onClick = { onUpdate { it.copy(themeMode = mode, darkMode = mode != ThemeMode.LIGHT) } },
                label = { Text(mode.label) }
            )
        }
    }
    SectionHeader("Color Palette")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppThemeId.entries.forEach { t ->
            FilterChip(
                selected = settings.themeId == t,
                onClick = { onUpdate { it.copy(themeId = t) } },
                label = { Text(t.label) }
            )
        }
    }
    SettingToggle("AMOLED Pure Black", "True black backgrounds for OLED", settings.amoledDark) { v ->
        onUpdate { it.copy(amoledDark = v) }
    }
    SettingToggle("Always Dark Player", "Keep player controls dark even on light theme", settings.alwaysDarkPlayer) { v ->
        onUpdate { it.copy(alwaysDarkPlayer = v) }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SectionHeader("Translucent Playback UI & Ambient Glow")
    Text("Overlay Opacity: ${(settings.playerOverlayOpacity * 100).roundToInt()}%")
    Slider(
        value = settings.playerOverlayOpacity.coerceIn(0f, 1f),
        onValueChange = { v -> onUpdate { it.copy(playerOverlayOpacity = v.coerceIn(0f, 1f)) } },
        valueRange = 0.0f..1.0f
    )
    SettingToggle("Dynamic Ambient Mode", "Edge-matched live blurred video glow replacing black bars (TextureView)", settings.ambientModeEnabled) { v ->
        onUpdate { it.copy(ambientModeEnabled = v) }
    }
    if (settings.ambientModeEnabled) {
        Text("Ambient Glow Intensity: ${(settings.ambientGlowIntensity * 100).roundToInt()}%")
        Slider(
            value = settings.ambientGlowIntensity.coerceIn(0.20f, 0.85f),
            onValueChange = { v -> onUpdate { it.copy(ambientGlowIntensity = v.coerceIn(0.20f, 0.85f)) } },
            valueRange = 0.20f..0.85f
        )
    }
    SettingToggle("Hide Notification Bar in Player", "Full immersive playback hiding system status bar", settings.hideStatusBarInPlayer) { v ->
        onUpdate { it.copy(hideStatusBarInPlayer = v) }
    }
    Text("Auto-Hide Controls Delay: ${settings.controlsAutoHideSec}s")
    Slider(
        value = settings.controlsAutoHideSec.toFloat(),
        onValueChange = { v -> onUpdate { it.copy(controlsAutoHideSec = v.toInt()) } },
        valueRange = 2f..12f
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SectionHeader("Seekbar Style")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.mxvrx.player.core.SeekbarStyle.entries.forEach { st ->
            FilterChip(
                selected = settings.seekbarStyle == st,
                onClick = { onUpdate { it.copy(seekbarStyle = st) } },
                label = { Text(st.label) }
            )
        }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SectionHeader("Player UI Layout & Quick Shortcuts")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlayerLayoutPreset.entries.forEach { preset ->
            FilterChip(
                selected = settings.playerLayoutPreset == preset,
                onClick = { onUpdate { it.copy(playerLayoutPreset = preset) } },
                label = { Text(preset.label) }
            )
        }
    }
    Text("Bottom Dock Spacing")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0 to "Compact", 1 to "Balanced", 2 to "Spacious").forEach { (idx, lbl) ->
            FilterChip(
                selected = settings.playerDockCompactness == idx,
                onClick = { onUpdate { it.copy(playerDockCompactness = idx) } },
                label = { Text(lbl) }
            )
        }
    }
    SettingToggle("Interactive Subtitles (MX Style)", "Pinch directly on subtitles to resize, hold & drag to move vertically", settings.interactiveSubtitles) { v ->
        onUpdate { it.copy(interactiveSubtitles = v) }
    }
    SettingToggle("Background Play Shortcut", "Quick toggle chip in player dock", settings.showBgPlayShortcut) { v ->
        onUpdate { it.copy(showBgPlayShortcut = v) }
    }
    SettingToggle("Repeat Shortcut", "Quick repeat cycle chip in player dock", settings.showRepeatShortcut) { v ->
        onUpdate { it.copy(showRepeatShortcut = v) }
    }
    SettingToggle("Ambient Glow Shortcut", "Quick ambient mode chip in player dock", settings.showAmbientShortcut) { v ->
        onUpdate { it.copy(showAmbientShortcut = v) }
    }
    SettingToggle("Format Badges", "4K / HEVC / HDR / EAC3 chips below title", settings.showFormatBadges) { v ->
        onUpdate { it.copy(showFormatBadges = v) }
    }
    SettingToggle("Decoder Pill (HW/HW+/SW)", "Quick decoder switch button in top bar", settings.showDecoderPill) { v ->
        onUpdate { it.copy(showDecoderPill = v) }
    }
    SettingToggle("Chapters Button", "Show chapter list icon when chapters exist", settings.showChaptersButton) { v ->
        onUpdate { it.copy(showChaptersButton = v) }
    }
    SettingToggle("PiP Button", "Picture-in-Picture button in top bar", settings.showPipButton) { v ->
        onUpdate { it.copy(showPipButton = v) }
    }
    SettingToggle("Lock Button", "Control lock button in bottom dock", settings.showLockButton) { v ->
        onUpdate { it.copy(showLockButton = v) }
    }
    SettingToggle("Aspect Ratio Button", "Tap to cycle, long-press for full MX menu", settings.showAspectButton) { v ->
        onUpdate { it.copy(showAspectButton = v) }
    }
    SettingToggle("Rotate Button", "Orientation mode toggle", settings.showRotateButton) { v ->
        onUpdate { it.copy(showRotateButton = v) }
    }
    SettingToggle("Prev / Next Buttons", "Playlist skip buttons around Play/Pause", settings.showPrevNextButtons) { v ->
        onUpdate { it.copy(showPrevNextButtons = v) }
    }
    SettingToggle("Speed Pill", "Tap to cycle, long-press for 0.05× slider & pitch", settings.showSpeedButton) { v ->
        onUpdate { it.copy(showSpeedButton = v) }
    }
    SettingToggle("Screenshot Button", "Allow frame capture in More Tools (TextureView)", settings.showScreenshotButton) { v ->
        onUpdate { it.copy(showScreenshotButton = v) }
    }
}

@Composable
private fun GestureControlsSection(
    settings: UserSettings,
    onUpdate: ((UserSettings) -> UserSettings) -> Unit
) {
    SectionHeader("Enable / Disable Individual Gestures")
    SettingToggle("Volume Swipe", "Vertical drag for smooth volume + boost", settings.gestureVolumeEnabled) { v ->
        onUpdate { it.copy(gestureVolumeEnabled = v) }
    }
    SettingToggle("Brightness Swipe", "Vertical drag for screen brightness", settings.gestureBrightnessEnabled) { v ->
        onUpdate { it.copy(gestureBrightnessEnabled = v) }
    }
    SettingToggle("Horizontal Seek Swipe", "Swipe left/right anywhere to scrub video", settings.gestureSeekEnabled) { v ->
        onUpdate { it.copy(gestureSeekEnabled = v) }
    }
    SettingToggle("Press-and-Hold Speed Boost", "Hold to fast-forward & slide to adjust speed", settings.gestureLongPressSpeedEnabled) { v ->
        onUpdate { it.copy(gestureLongPressSpeedEnabled = v) }
    }
    SettingToggle("Double-Tap Seek / Play-Pause", "Left/right seek zones, center play/pause", settings.gestureDoubleTapEnabled) { v ->
        onUpdate { it.copy(gestureDoubleTapEnabled = v) }
    }
    SettingToggle("Pinch-to-Zoom & Pan", "Two-finger zoom up to 4× (TextureView)", settings.gesturePinchZoomEnabled) { v ->
        onUpdate { it.copy(gesturePinchZoomEnabled = v) }
    }
    SettingToggle("Swap Volume & Brightness Sides", "Left = Volume, Right = Brightness", settings.swapVolumeBrightness) { v ->
        onUpdate { it.copy(swapVolumeBrightness = v) }
    }
    SettingToggle("Remember Brightness", "Restore last video brightness automatically", settings.rememberBrightness) { v ->
        onUpdate { it.copy(rememberBrightness = v) }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SectionHeader("Tablet-Calibrated Sensitivity (dp-based)")
    Text("Volume Swipe Sensitivity: ${String.format("%.2f×", settings.volumeSwipeSensitivity)}")
    Slider(
        value = settings.volumeSwipeSensitivity,
        onValueChange = { v -> onUpdate { it.copy(volumeSwipeSensitivity = v) } },
        valueRange = 0.4f..2.2f
    )
    Text("Brightness Swipe Sensitivity: ${String.format("%.2f×", settings.brightnessSwipeSensitivity)}")
    Slider(
        value = settings.brightnessSwipeSensitivity,
        onValueChange = { v -> onUpdate { it.copy(brightnessSwipeSensitivity = v) } },
        valueRange = 0.4f..2.2f
    )
    Text("Seek Swipe Sensitivity: ${String.format("%.2f×", settings.seekSwipeSensitivity)}")
    Slider(
        value = settings.seekSwipeSensitivity,
        onValueChange = { v -> onUpdate { it.copy(seekSwipeSensitivity = v) } },
        valueRange = 0.3f..2.5f
    )
    Text("Speed Slide Sensitivity: ${String.format("%.2f×", settings.speedSlideSensitivity)}")
    Slider(
        value = settings.speedSlideSensitivity,
        onValueChange = { v -> onUpdate { it.copy(speedSlideSensitivity = v) } },
        valueRange = 0.4f..2.2f
    )
    Text("Double-Tap Seek Interval: ${settings.doubleTapSeekSeconds}s")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(5, 10, 15, 20, 30).forEach { sec ->
            FilterChip(
                selected = settings.doubleTapSeekSeconds == sec,
                onClick = { onUpdate { it.copy(doubleTapSeekSeconds = sec) } },
                label = { Text("${sec}s") }
            )
        }
    }
    Text("Press-and-Hold Default Speed: ${String.format("%.2f×", settings.longPressSpeed)}")
    Slider(
        value = settings.longPressSpeed,
        onValueChange = { v -> onUpdate { it.copy(longPressSpeed = v) } },
        valueRange = 1.25f..4.0f
    )
}

@Composable
private fun FilesLibrarySection(
    settings: UserSettings,
    onUpdate: ((UserSettings) -> UserSettings) -> Unit
) {
    var extInput by remember(settings.allowedExtensions) {
        mutableStateOf(settings.allowedExtensions.joinToString(", "))
    }

    SectionHeader("Library Scanning & Filtering")
    SettingToggle("Nested Folders Tree View", "Browse folders inside folders like MX Player", settings.nestedFoldersMode) { v ->
        onUpdate { it.copy(nestedFoldersMode = v) }
    }
    SettingToggle("Respect .nomedia Files", "Ignore folders containing a .nomedia file", settings.respectNoMedia) { v ->
        onUpdate { it.copy(respectNoMedia = v) }
    }
    SettingToggle("Show Hidden Files & Folders", "Include names starting with a dot (.)", settings.showHiddenFiles) { v ->
        onUpdate { it.copy(showHiddenFiles = v) }
    }
    SettingToggle("Show Video Thumbnails", "Turn off for ultra-fast scanning on huge libraries", settings.showThumbnails) { v ->
        onUpdate { it.copy(showThumbnails = v) }
    }

    val newLabelText = if (settings.newBadgeHours < 48) "${settings.newBadgeHours} hours"
    else "${settings.newBadgeHours / 24} days"
    Text("\"NEW\" Badge Threshold: $newLabelText")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(12 to "12h", 24 to "1d", 72 to "3d", 168 to "7d", 336 to "14d", 720 to "30d").forEach { (hrs, lbl) ->
            FilterChip(
                selected = settings.newBadgeHours == hrs,
                onClick = { onUpdate { it.copy(newBadgeHours = hrs) } },
                label = { Text(lbl) }
            )
        }
    }

    Text("Minimum Video Duration: ${settings.minVideoDurationSec}s")
    Slider(
        value = settings.minVideoDurationSec.toFloat(),
        onValueChange = { v -> onUpdate { it.copy(minVideoDurationSec = v.toInt()) } },
        valueRange = 0f..180f
    )
    Text("Minimum Video Size: ${settings.minVideoSizeMb} MB")
    Slider(
        value = settings.minVideoSizeMb.toFloat(),
        onValueChange = { v -> onUpdate { it.copy(minVideoSizeMb = v.toInt()) } },
        valueRange = 0f..100f
    )

    OutlinedTextField(
        value = extInput,
        onValueChange = { extInput = it },
        label = { Text("Allowed Extensions (empty = all)") },
        placeholder = { Text("mp4, mkv, webm, avi") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        trailingIcon = {
            TextButton(onClick = {
                val parsed = extInput.split(',').map { it.trim().lowercase().trimStart('.') }.filter { it.isNotEmpty() }.toSet()
                onUpdate { it.copy(allowedExtensions = parsed) }
            }) { Text("Apply") }
        }
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SectionHeader("Visible Metadata Fields")
    SettingToggle("Duration", "Show video length", settings.showFieldDuration) { v -> onUpdate { it.copy(showFieldDuration = v) } }
    SettingToggle("File Size", "Show MB / GB size", settings.showFieldSize) { v -> onUpdate { it.copy(showFieldSize = v) } }
    SettingToggle("Resolution & Format Badges", "Show 4K / HEVC / HDR chips", settings.showFieldResolution) { v -> onUpdate { it.copy(showFieldResolution = v) } }
    SettingToggle("Date Added", "Show import date on cards", settings.showFieldDate) { v -> onUpdate { it.copy(showFieldDate = v) } }
    SettingToggle("Progress Bar", "Show resume bar on watched videos", settings.showFieldProgress) { v -> onUpdate { it.copy(showFieldProgress = v) } }
    SettingToggle("\"NEW\" Badge", "Highlight recently added videos", settings.showFieldNewBadge) { v -> onUpdate { it.copy(showFieldNewBadge = v) } }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SectionHeader("Hidden Directories (${settings.hiddenFolders.size})")
    if (settings.hiddenFolders.isEmpty()) {
        Text(
            "Long-press any folder in the browser and choose \"Hide Folder\" to exclude it here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        settings.hiddenFolders.sorted().forEach { path ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(File(path).name.ifBlank { path }, fontWeight = FontWeight.SemiBold)
                    Text(path, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onUpdate { it.copy(hiddenFolders = it.hiddenFolders - path) } }) {
                    Icon(Icons.Rounded.Delete, "Unhide")
                }
            }
        }
    }
}

@Composable
private fun DecoderSubsAudioSection(
    settings: UserSettings,
    onUpdate: ((UserSettings) -> UserSettings) -> Unit
) {
    val info = remember { MxvRxNative.getEngineInfo() }

    SectionHeader("Decoder & Playback")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DecoderChoice.entries.forEach { d ->
            FilterChip(
                selected = settings.defaultDecoder == d,
                onClick = { onUpdate { it.copy(defaultDecoder = d) } },
                label = { Text(d.label) }
            )
        }
    }
    SettingToggle("Background Playback", "Keep audio playing with lock-screen media controls when leaving MXG", settings.backgroundPlayback) { v ->
        onUpdate { it.copy(backgroundPlayback = v) }
    }
    SettingToggle("Hardware Acceleration", "Use MediaCodec HW decoding when available", settings.hardwareAcceleration) { v ->
        onUpdate { it.copy(hardwareAcceleration = v) }
    }
    SettingToggle("Automatic Decoder Failover", "Cascade HW → HW+ → SW on errors", settings.autoFailover) { v ->
        onUpdate { it.copy(autoFailover = v) }
    }
    SettingToggle("Thermal & Battery Governor", "Adaptive poll backoff and throttling", settings.thermalGuard) { v ->
        onUpdate { it.copy(thermalGuard = v) }
    }
    SettingToggle("TextureView Renderer", "On: zoom, flip, ambient glow & screenshots • Off: HDR SurfaceView", settings.useTextureView) { v ->
        onUpdate { it.copy(useTextureView = v) }
    }
    SettingToggle("Auto-Play Next Video", "Advance through folder automatically", settings.autoPlayNext) { v ->
        onUpdate { it.copy(autoPlayNext = v) }
    }
    SettingToggle("Resume Last Position", "Continue videos where you left off", settings.rememberPosition) { v ->
        onUpdate { it.copy(rememberPosition = v) }
    }
    Text("Default Orientation")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OrientationMode.entries.forEach { m ->
            FilterChip(
                selected = settings.defaultOrientation == m,
                onClick = { onUpdate { it.copy(defaultOrientation = m) } },
                label = { Text(m.label) }
            )
        }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SectionHeader("Subtitles (Embedded & External)")
    val fontCtx = LocalContext.current
    val customFontLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val savedPath = com.mxvrx.player.core.SubtitleFontProvider.importFontFromUri(fontCtx, it)
            if (savedPath != null) {
                onUpdate { s -> s.copy(subtitleFontStyle = SubtitleFontStyle.CUSTOM, subtitleCustomFontPath = savedPath) }
            }
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SubtitleFontStyle.entries.forEach { st ->
            FilterChip(
                selected = settings.subtitleFontStyle == st,
                onClick = { onUpdate { it.copy(subtitleFontStyle = st) } },
                label = { Text(st.label) }
            )
        }
    }
    OutlinedButton(
        onClick = { customFontLauncher.launch(arrayOf("*/*")) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            if (settings.subtitleCustomFontPath.isNotBlank()) "Replace Custom Font (.ttf/.otf)"
            else "Import Custom Font (.ttf/.otf)"
        )
    }
    Text("Text Color")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0xFFFFFFFFL to "White", 0xFFFFEB3BL to "Yellow", 0xFF67E8F9L to "Cyan", 0xFF86EFACL to "Green", 0xFFFDA4AFL to "Rose").forEach { (hex, lbl) ->
            FilterChip(
                selected = settings.subtitleColorHex == hex,
                onClick = { onUpdate { it.copy(subtitleColorHex = hex) } },
                label = { Text(lbl) }
            )
        }
    }
    SettingToggle("Remove Subtitle Background Box", "Transparent behind text for a clean cinema look", settings.subtitleBackgroundRemoved) { v ->
        onUpdate { it.copy(subtitleBackgroundRemoved = v) }
    }
    if (!settings.subtitleBackgroundRemoved) {
        Text("Background Color")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0xFF000000L to "Black", 0xFF1E1B4BL to "Indigo", 0xFF18181BL to "Charcoal", 0xFF0F172AL to "Slate", 0xFF3F3F46L to "Gray").forEach { (hex, lbl) ->
                FilterChip(
                    selected = settings.subtitleBgColorHex == hex,
                    onClick = { onUpdate { it.copy(subtitleBgColorHex = hex) } },
                    label = { Text(lbl) }
                )
            }
        }
        Text("Background Opacity: ${(settings.subtitleBgOpacity * 100).roundToInt()}%")
        Slider(value = settings.subtitleBgOpacity, onValueChange = { v -> onUpdate { it.copy(subtitleBgOpacity = v) } }, valueRange = 0f..1.0f)
    }
    Text("Font Size: ${settings.subtitleFontSizeSp.toInt()} sp")
    Slider(value = settings.subtitleFontSizeSp, onValueChange = { v -> onUpdate { it.copy(subtitleFontSizeSp = v) } }, valueRange = 12f..38f)
    Text("Vertical Position (Bottom Margin): ${settings.subtitleBottomMarginDp} dp")
    Slider(value = settings.subtitleBottomMarginDp.toFloat(), onValueChange = { v -> onUpdate { it.copy(subtitleBottomMarginDp = v.toInt()) } }, valueRange = 8f..220f)
    SettingToggle("Text Outline / Drop Shadow", "Improves readability on bright scenes", settings.subtitleOutlineEnabled) { v ->
        onUpdate { it.copy(subtitleOutlineEnabled = v) }
    }
    SettingToggle("Auto-Load Local Subtitles", "Auto-loads matching .srt/.ass/.vtt and derives chapters/intro/outro", settings.subtitleAutoLoadLocal) { v ->
        onUpdate { it.copy(subtitleAutoLoadLocal = v) }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SectionHeader("Audio & Pitch")
    var audioLangInput by remember(settings.defaultAudioLang) { mutableStateOf(settings.defaultAudioLang) }
    OutlinedTextField(
        value = audioLangInput,
        onValueChange = { audioLangInput = it; onUpdate { s -> s.copy(defaultAudioLang = it.trim()) } },
        label = { Text("Preferred Audio Language (e.g. en, eng, hi, ja)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    var subLangInput by remember(settings.subtitleDefaultLang) { mutableStateOf(settings.subtitleDefaultLang) }
    OutlinedTextField(
        value = subLangInput,
        onValueChange = { subLangInput = it; onUpdate { s -> s.copy(subtitleDefaultLang = it.trim()) } },
        label = { Text("Preferred Subtitle Language (e.g. en)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Text("Default Audio Pitch: ${String.format("%.2f×", settings.defaultPitch)}")
    Slider(
        value = settings.defaultPitch.coerceIn(0.50f, 2.00f),
        onValueChange = { raw ->
            val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.50f, 2.00f)
            onUpdate { it.copy(defaultPitch = snapped) }
        },
        valueRange = 0.50f..2.00f,
        steps = 29
    )
    SettingToggle("Audio Passthrough Preference", "Prefer direct bitstream output when supported", settings.audioPassthrough) { v ->
        onUpdate { it.copy(audioPassthrough = v) }
    }
    SettingToggle("Night Mode Compression", "Boost quiet dialogue & tame loud peaks", settings.nightMode) { v ->
        onUpdate { it.copy(nightMode = v) }
    }
    Text("Max Software Volume Boost: ${settings.maxVolumeBoostPercent}%")
    Slider(
        value = settings.maxVolumeBoostPercent.toFloat(),
        onValueChange = { v -> onUpdate { it.copy(maxVolumeBoostPercent = v.toInt()) } },
        valueRange = 100f..200f
    )
    Text("Default Audio Sync Offset: ${settings.defaultAudioDelayMs} ms")
    Slider(
        value = settings.defaultAudioDelayMs.toFloat(),
        onValueChange = { v -> onUpdate { it.copy(defaultAudioDelayMs = (v / 50f).toLong() * 50L) } },
        valueRange = -1000f..1000f
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Row(
        Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(18.dp), emphasized = true)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Memory, null, tint = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("MXG v${BuildConfig.VERSION_NAME} • Rust Core v${info.version}", fontWeight = FontWeight.Bold)
            Text("Native loaded: ${info.nativeLoaded} • ABI: ${info.architecture}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Watch Party • Keyless Subs • Light/System Mode • Audio Delay", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
    val thumbCtx = LocalContext.current
    OutlinedButton(
        onClick = { com.mxvrx.player.core.ThumbnailCache.clearAll(thumbCtx) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(String.format("Clear Persistent Thumbnail Cache (%.1f MB)", com.mxvrx.player.core.ThumbnailCache.cacheSizeMb(thumbCtx)))
    }
}

@Composable
private fun SkipIntroSection(
    settings: UserSettings,
    onUpdate: ((UserSettings) -> UserSettings) -> Unit
) {
    SectionHeader("Skip Intro / Outro")
    SettingToggle("Show Skip Intro / Outro Pill", "Display translucent skip button near start & end", settings.skipIntroEnabled) { v ->
        onUpdate { it.copy(skipIntroEnabled = v) }
    }
    SettingToggle("Auto-Skip Intro", "Automatically jump past the intro duration once per video", settings.autoSkipIntro) { v ->
        onUpdate { it.copy(autoSkipIntro = v) }
    }
    Text("Intro Skip Duration: ${settings.skipIntroSeconds}s")
    Slider(
        value = settings.skipIntroSeconds.toFloat(),
        onValueChange = { v -> onUpdate { it.copy(skipIntroSeconds = v.toInt()) } },
        valueRange = 15f..180f
    )
    Text("Outro Trigger (before end): ${settings.skipOutroThresholdSeconds}s")
    Slider(
        value = settings.skipOutroThresholdSeconds.toFloat(),
        onValueChange = { v -> onUpdate { it.copy(skipOutroThresholdSeconds = v.toInt()) } },
        valueRange = 20f..180f
    )
}

@Composable
private fun FabAndBackupSection(
    settings: UserSettings,
    onUpdate: ((UserSettings) -> UserSettings) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onReset: () -> Unit
) {
    SectionHeader("Floating Action Button (FAB)")
    SettingToggle("Show FAB", "Floating quick-action button in library", settings.showFab) { v ->
        onUpdate { it.copy(showFab = v) }
    }
    Text("Single-Tap Action")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FabAction.entries.forEach { act ->
            FilterChip(
                selected = settings.fabSingleTapAction == act,
                onClick = { onUpdate { it.copy(fabSingleTapAction = act) } },
                label = { Text(act.label) }
            )
        }
    }
    Text("Long-Press Action")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FabAction.entries.forEach { act ->
            FilterChip(
                selected = settings.fabLongPressAction == act,
                onClick = { onUpdate { it.copy(fabLongPressAction = act) } },
                label = { Text(act.label) }
            )
        }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SectionHeader("Backup & Restore Settings")
    Text(
        "Export every theme, gesture sensitivity, subtitle style, library filter, and FAB preference to a local JSON file, or restore anytime.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = onExport, modifier = Modifier.weight(1f)) { Text("Export Backup") }
        OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) { Text("Import Backup") }
    }
    TextButton(onClick = onReset) { Text("Reset All Settings to Default", color = Color(0xFFFCA5A5)) }
}

@Composable
private fun AboutSection(onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val info = remember { MxvRxNative.getEngineInfo() }
    var versionTaps by remember { mutableIntStateOf(0) }
    var showEasterEgg by remember { mutableStateOf(false) }

    SectionHeader("About")
    // Clickable MXG app card -> opens GitHub repo
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(18.dp), emphasized = true)
            .clickable {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/SCY7/mxvrx")))
                }.onFailure {
                    onMessage("Could not open browser")
                }
            }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Memory, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("MXG", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Icon(
                    Icons.Rounded.OpenInNew,
                    contentDescription = "Open GitHub repository",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                "Clean-room Rust + Liquid Glass video player",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "github.com/SCY7/mxvrx",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    // Version row with 7-tap hidden Easter egg
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(16.dp))
            .clickable {
                versionTaps++
                val remaining = 7 - versionTaps
                when {
                    remaining <= 0 -> {
                        versionTaps = 0
                        showEasterEgg = true
                    }
                    remaining in 1..3 -> {
                        onMessage("$remaining tap${if (remaining == 1) "" else "s"} away…")
                    }
                }
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("Version", fontWeight = FontWeight.SemiBold)
            Text(
                "Rust Core v${info.version} (${info.architecture})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "v${BuildConfig.VERSION_NAME}",
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }

    // Credits card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("Credits", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text("Made by: Antigravity, Nova (Gemini)", fontWeight = FontWeight.Medium)
        Text(
            "UI/UX inspired by Riteshp2001/mpvRx • Licensed under GNU AGPL-3.0",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showEasterEgg) {
        AlertDialog(
            onDismissRequest = { showEasterEgg = false },
            icon = {
                Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            },
            title = { Text("MXG Secret", fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center) },
            text = {
                Text(
                    "Modified by Ajeet and Deepak",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { showEasterEgg = false }) {
                    Text("Awesome")
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun SettingToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
